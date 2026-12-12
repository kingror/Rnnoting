use rorn_project::{ClipId, SpeedRamp, SpeedRampPoint, TrackKind};
use rorn_time::Tick;

use crate::{MobileError, edits, model};

#[derive(Debug, Clone, Copy, PartialEq, uniffi::Record)]
pub struct SpeedRampKnot {
    /// Position through the source range, from 0.0 to 1.0.
    pub position: f64,
    /// Playback speed at this point, from 0.1× to 10×.
    pub speed: f64,
}

pub(crate) fn set(s: &mut rorn_engine::Session, id: u64, knots: Vec<SpeedRampKnot>) -> Result<(), MobileError> {
    let (_, seq) = model::sequence(s)?;
    let clip_id = model::shown_clip(seq, ClipId(id));
    let found = model::find(seq, clip_id).ok_or_else(|| MobileError::Command("That clip is no longer on the timeline.".into()))?;
    if found.kind != TrackKind::Video {
        return Err(MobileError::Command("Speed ramping is available for video clips.".into()));
    }
    let clip = found.clip.clone();
    if clip.frame_hold.is_some() {
        return Err(MobileError::Command("A held frame cannot be speed-ramped.".into()));
    }
    let linked_audio = clip.link;
    if knots.len() > 16 {
        return Err(MobileError::Command("A speed curve can have at most 16 points.".into()));
    }
    let ramp = if knots.is_empty() {
        None
    } else {
        Some(
            SpeedRamp::new(
                clip.speed_ramp
                    .as_ref()
                    .map(|r| r.source_duration)
                    .unwrap_or_else(|| Tick((clip.duration.0 as f64 * clip.speed.abs()).round().clamp(1.0, i64::MAX as f64) as i64)),
                knots.into_iter().map(|p| SpeedRampPoint { position: p.position, speed: p.speed }).collect(),
            )
            .map_err(|e| MobileError::Command(e.into()))?,
        )
    };
    let rate = s.sequence_rate();
    let source_duration = ramp.as_ref().map(|r| r.source_duration).unwrap_or_else(|| {
        clip.speed_ramp
            .as_ref()
            .map(|r| r.source_duration)
            .unwrap_or_else(|| Tick((clip.duration.0 as f64 * clip.speed.abs()).round().clamp(1.0, i64::MAX as f64) as i64))
    });
    let desired = ramp.as_ref().map(|r| r.duration()).unwrap_or(source_duration).max(rate.frame_duration());
    let main = found.track == 0;
    let timeline_room = Tick(Tick::MAX.0.saturating_sub(clip.start.0.max(0)));
    if desired > timeline_room {
        return Err(MobileError::Command("This speed curve would exceed the supported timeline length.".into()));
    }
    let duration = if main {
        desired
    } else {
        let next = seq.video_tracks.get(found.track).and_then(|t| t.items.iter().filter(|i| i.id != clip_id && i.start >= clip.end()).map(|i| i.start).min());
        if let Some(next) = next {
            let available = next - clip.start;
            if available < rate.frame_duration() {
                return Err(MobileError::Command("There is not enough room for a one-frame speed-ramped clip.".into()));
            }
            if desired > available {
                return Err(MobileError::Command("This speed ramp would overlap another clip on its track.".into()));
            }
            desired
        } else {
            desired
        }
    };
    let at = clip.end();
    s.edit_group("Speed Ramp", |s| {
        let apply =
            |s: &mut rorn_engine::Session| {
                s.edit_sequence("Speed Ramp", |q, _, _| {
                    let (_, item) = q.find_item_mut(clip_id).ok_or_else(|| rorn_engine::EngineError::Other("clip gone".into()))?;
                    item.speed_ramp = ramp.clone();
                    item.speed = 1.0;
                    item.maintain_pitch = false;
                    item.duration = duration;
                    let delta = duration - clip.duration;
                    if main && delta != Tick::ZERO {
                        if let Some(track) = q.video_tracks.first_mut() {
                            for later in track.items.iter_mut().filter(|i| i.id != clip_id && i.start >= at) {
                                later.start =
                                    Tick(later.start.0.checked_add(delta.0).ok_or_else(|| {
                                        rorn_engine::EngineError::Other("the speed ramp would move a later clip past the timeline limit".into())
                                    })?);
                            }
                            for transition in &mut track.transitions {
                                if transition.from == Some(clip_id)
                                    || (transition.from != Some(clip_id) && transition.to != Some(clip_id) && transition.start >= at)
                                {
                                    transition.start += delta;
                                }
                            }
                            track.sort();
                        }
                    }
                    if let Some(link) = linked_audio {
                        if let Some(audio) = q.audio_tracks.iter_mut().flat_map(|t| t.items.iter_mut()).find(|i| i.id != clip_id && i.link == Some(link)) {
                            audio.speed_ramp = ramp.clone();
                            audio.speed = 1.0;
                            audio.maintain_pitch = false;
                            audio.duration = duration;
                        }
                    }
                    Ok(())
                })
            };
        if main {
            edits::ripple_main(s, at, apply)?;
        } else {
            apply(s)?;
        }
        Ok(())
    })?;
    edits::settle(s);
    Ok(())
}
