use rorn_engine::Session;
use rorn_project::TrackItem;
use rorn_time::Tick;
use serde_json::json;

use crate::model;
use crate::{MobileError, edits};

pub(crate) fn generate_ducking(s: &mut Session, clip: u64) -> Result<String, MobileError> {
    let result = edits::ex(s, "essentialSound.generateDucking", json!({"clips": [clip]}))?;
    Ok(result.to_string())
}

pub(crate) fn set_audio_type(s: &mut Session, clip: u64, kind: &str) -> Result<(), MobileError> {
    edits::ex(s, "essentialSound.setType", json!({"clips": [clip], "type": kind}))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn snap_grid(s: &Session, num: i64, den: i64) -> Result<Vec<i64>, MobileError> {
    let (_, seq) = model::sequence(s)?;
    let frame = if num > 0 && den > 0 {
        seq.settings.frame_rate.frame_duration().0
    } else {
        254_016_000_000 / 30
    };
    let duration = seq.duration().0;
    let mut points = Vec::new();
    let mut t = 0i64;
    while t <= duration {
        points.push(t);
        t = t.saturating_add(frame);
    }
    Ok(points)
}

pub(crate) fn nearest_snap(s: &Session, time: i64) -> i64 {
    let rate = s.sequence_rate();
    rate.snap(Tick(time)).0
}

pub(crate) fn waveform_peaks(s: &Session, clip: u64, buckets: u32) -> Result<Vec<f32>, MobileError> {
    let (_, seq) = model::sequence(s)?;
    let cid = rorn_project::ClipId(clip);
    let found = model::find(seq, cid).ok_or_else(|| MobileError::Command("That clip is gone.".into()))?;
    let c: &TrackItem = &found.clip;
    let renderer = crate::render::Renderer::of(s).map_err(MobileError::from)?;
    Ok(renderer.peaks(c.item.0, c.source_in.0, c.source_out().0, buckets))
}
