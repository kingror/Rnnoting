//! The timeline as the phone editor shows it, read from the engine's sequence.
//!
//! The phone model is a simple one laid over the engine's tracks:
//!
//! - **V1 is the main track.** It has no gaps: inserts, deletes, trims and speed changes ripple
//!   the clips after them.
//! - **V2 and up are overlay lanes** (text, pictures over the main video), drawn above the main
//!   track, the highest on top.
//! - **A1 holds the sound of the main track's clips.** Each video clip's audio is its linked
//!   partner there, shown inside the video clip (its waveform lane), never as a clip of its own.
//!   The same goes for the linked audio of overlay clips, wherever it sits.
//! - **A2 and up are audio lanes** for sound that stands alone: music, voice-overs and extracted
//!   audio, drawn under the main track.

use rorn_engine::Session;
use rorn_project::graphic::TEXT_LAYER;
use rorn_project::{ClipId, ItemId, ItemKind, MediaRef, ParamValue, Sequence, Track, TrackItem, TrackKind};
use rorn_time::Tick;

use crate::MobileError;
use crate::presets;
use crate::speed_ramp::SpeedRampKnot;

/// What a lane holds.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum LaneKind {
    /// V1: the main video track.
    Main,
    /// V2 and up: overlays and text.
    Overlay,
    /// A2 and up: music, voice-overs, extracted audio.
    Audio,
}

/// What a clip is, for how it is drawn and which tools it offers.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum ClipKind {
    Video,
    Image,
    Text,
    Audio,
    Blank,
    /// Its media file is gone.
    Missing,
}

/// One clip on the timeline. Times are in ticks; volumes and opacities are fractions (1.0 =
/// 100 %).
#[derive(Debug, Clone, uniffi::Record)]
pub struct ClipInfo {
    pub id: u64,
    /// The project item it plays.
    pub item: u64,
    pub kind: ClipKind,
    /// Where it sits on the timeline.
    pub start: i64,
    pub duration: i64,
    /// Where it starts in its media.
    pub source_in: i64,
    /// The media's own length; 0 for stills, text and blanks (which have none).
    pub media_duration: i64,
    /// Playback speed (1.0 = normal).
    pub speed: f64,
    /// The clip is played from its source out point toward its in point.
    pub is_reversed: bool,
    pub speed_ramp: Vec<SpeedRampKnot>,
    pub speed_ramp_source_duration: i64,
    pub name: String,
    /// A text clip's text, or what a speech clip says.
    pub text: String,
    /// The media file, empty for text and blanks.
    pub path: String,
    /// The picture's size, 0 when it has none.
    pub media_width: u32,
    pub media_height: u32,
    /// Source video codec identifier (empty for audio-only items and graphics).
    pub video_codec: String,
    /// It plays sound (a video with an audio stream, or an audio clip).
    pub has_audio: bool,
    /// The imported source itself contains an audio stream, even if the timeline audio is stripped.
    pub source_has_audio: bool,
    /// The source has audio but its linked timeline audio clip was removed.
    pub audio_stripped: bool,
    /// A video's linked audio is on a standalone lane rather than the attached A1 lane.
    pub audio_detached: bool,
    pub muted: bool,
    /// 0.0 to 2.0.
    pub volume: f64,
    pub fade_in: i64,
    pub fade_out: i64,
    /// 0.0 to 1.0.
    pub opacity: f64,
    pub mirrored: bool,
    pub flipped: bool,
    /// The filter's id, empty for none; its intensity 0 to 200.
    pub filter: String,
    pub filter_amount: f64,
    /// The effect's id, empty for none; its intensity 0 to 100.
    pub effect: String,
    pub effect_amount: f64,
    /// A recorded voice-over.
    pub voiceover: bool,
    /// Speech made from text (it can be said again differently).
    pub speech: bool,
    /// The linked audio clip that carries a video clip's sound.
    pub audio_clip: Option<u64>,
    /// The linked clip on the opposite media lane, when this clip is part of an A/V pair.
    pub linked_clip: Option<u64>,
    /// The pair identity shared by linked video and audio clips.
    pub link_id: Option<u64>,
}

/// A row of the timeline.
#[derive(Debug, Clone, uniffi::Record)]
pub struct LaneInfo {
    /// The engine track.
    pub track: u64,
    pub kind: LaneKind,
    /// 0 for the main track, 1, 2… for overlays (higher draws on top), -1, -2… for audio lanes.
    pub index: i32,
    pub enabled: bool,
    pub locked: bool,
    pub muted: bool,
    pub solo: bool,
    pub volume: f64,
    pub pan: f64,
    pub opacity: f64,
    pub z_index: i32,
    pub blend_mode: String,
    pub clips: Vec<ClipInfo>,
}

/// Semantic role of a track, independent of its mutable display name.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum TrackRole {
    PrimaryVideo,
    OverlayVideo,
    AttachedAudio,
    LinkedAudio,
    StandaloneAudio,
    MixedAudio,
}

impl TrackRole {
    pub const fn localization_key(self) -> &'static str {
        match self {
            Self::PrimaryVideo => "track_role_primary_video",
            Self::OverlayVideo => "track_role_overlay_video",
            Self::AttachedAudio => "track_role_attached_audio",
            Self::LinkedAudio => "track_role_linked_audio",
            Self::StandaloneAudio => "track_role_standalone_audio",
            Self::MixedAudio => "track_role_mixed_audio",
        }
    }
}

/// Track identity and state for the timeline's track header/badge.
#[derive(Debug, Clone, uniffi::Record)]
pub struct TrackIdentity {
    pub id: u64,
    pub kind: LaneKind,
    pub role: TrackRole,
    /// One-based V1/A1-style lane number.
    pub lane_number: u32,
    pub display_label: String,
    pub name: String,
    pub role_key: String,
    pub locked: bool,
    pub visible: bool,
    pub muted: bool,
    pub solo: bool,
    pub volume_db: f64,
    pub clip_count: u32,
}

/// Ownership and link information for one timeline clip.
#[derive(Debug, Clone, uniffi::Record)]
pub struct ClipOwnership {
    pub clip_id: u64,
    pub source_item_id: u64,
    pub track_id: u64,
    pub track_label: String,
    pub track_kind: LaneKind,
    pub role: ClipRole,
    /// Set for a linked audio clip to identify the video clip it came from.
    pub owner_clip_id: Option<u64>,
    pub owner_source_item_id: Option<u64>,
    pub linked_clip_id: Option<u64>,
    pub link_id: Option<u64>,
}

impl ClipOwnership {
    pub fn summary(&self) -> String {
        match (self.owner_clip_id, self.owner_source_item_id) {
            (Some(owner), Some(source_item)) => {
                format!("{} {} clip {} belongs to video clip {} (source item {})", self.track_label, self.role.label(), self.clip_id, owner, source_item,)
            }
            (None, _) => format!("{} {} clip {} (source item {})", self.track_label, self.role.label(), self.clip_id, self.source_item_id),
            (Some(_), None) => format!("{} {} clip {} (source item {})", self.track_label, self.role.label(), self.clip_id, self.source_item_id),
        }
    }
}

/// A resolvable linked video/audio pair. The link ID persists if audio is detached to another lane.
#[derive(Debug, Clone, Copy, uniffi::Record)]
pub struct LinkedVideoAudio {
    pub video_clip_id: u64,
    pub video_track_id: u64,
    pub audio_clip_id: u64,
    pub audio_track_id: u64,
    pub link_id: u64,
    pub audio_detached: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum ClipRole {
    PrimaryVideo,
    OverlayVideo,
    AttachedAudio,
    DetachedAudio,
    StandaloneAudio,
}

impl ClipRole {
    const fn label(self) -> &'static str {
        match self {
            Self::PrimaryVideo => "primary video",
            Self::OverlayVideo => "video overlay",
            Self::AttachedAudio => "attached audio",
            Self::DetachedAudio => "detached audio",
            Self::StandaloneAudio => "standalone audio",
        }
    }
}

/// A transition on a video track: between two adjacent clips, or at a clip's start (`from`
/// empty) or end (`to` empty).
#[derive(Debug, Clone, uniffi::Record)]
pub struct TransitionInfo {
    pub id: u64,
    /// The video track that owns this transition.
    pub track: u64,
    /// The preset's id ([`presets::transitions`]), or the engine effect's id when it is not one
    /// of the phone's.
    pub preset: String,
    pub from: Option<u64>,
    pub to: Option<u64>,
    pub start: i64,
    pub duration: i64,
}

/// A caption: words shown over the picture for a while.
#[derive(Debug, Clone, uniffi::Record)]
pub struct CaptionInfo {
    pub id: u64,
    pub start: i64,
    pub duration: i64,
    pub text: String,
}

/// A point or range marker on the sequence timeline.
#[derive(Debug, Clone, uniffi::Record)]
pub struct MarkerInfo {
    pub id: u64,
    pub start: i64,
    pub duration: i64,
    pub name: String,
    pub comment: String,
    pub kind: String,
    pub color: String,
}

/// The whole timeline.
#[derive(Debug, Clone, uniffi::Record)]
pub struct TimelineInfo {
    /// Changes with every edit, undo and redo.
    pub revision: u64,
    pub width: u32,
    pub height: u32,
    pub rate_num: i64,
    pub rate_den: i64,
    pub duration: i64,
    pub playhead: i64,
    /// Top to bottom: overlays (highest first), the main track, audio lanes.
    pub lanes: Vec<LaneInfo>,
    /// Video-track transitions.
    pub transitions: Vec<TransitionInfo>,
    /// Sequence markers in timeline order.
    pub markers: Vec<MarkerInfo>,
    /// The selected clip (a video clip rather than its hidden audio), if any.
    pub selected: Option<u64>,
    /// The selected transition, if any.
    pub selected_transition: Option<u64>,
    /// The captions, in time order (shown in their own lane above the others).
    pub captions: Vec<CaptionInfo>,
}

/// The open sequence.
pub(crate) fn sequence(s: &Session) -> Result<(ItemId, &Sequence), MobileError> {
    let id = s.state.active_sequence.ok_or(MobileError::NoSequence)?;
    let seq = s.active_sequence().ok_or(MobileError::NoSequence)?;
    Ok((id, seq))
}

/// Where a clip sits: its track's kind and index, and the clip.
#[derive(Clone, Copy)]
pub(crate) struct Found<'a> {
    pub kind: TrackKind,
    pub track: usize,
    pub clip: &'a TrackItem,
}

pub(crate) fn find(seq: &Sequence, id: ClipId) -> Option<Found<'_>> {
    for (kind, tracks) in [(TrackKind::Video, &seq.video_tracks), (TrackKind::Audio, &seq.audio_tracks)] {
        for (i, t) in tracks.iter().enumerate() {
            if let Some(c) = t.items.iter().find(|c| c.id == id) {
                return Some(Found { kind, track: i, clip: c });
            }
        }
    }
    None
}

/// A clip's linked partner of the other kind (a video clip's audio, an audio clip's video).
pub(crate) fn partner<'a>(seq: &'a Sequence, clip: &TrackItem, kind: TrackKind) -> Option<Found<'a>> {
    let link = clip.link?;
    let tracks = if kind == TrackKind::Video { &seq.video_tracks } else { &seq.audio_tracks };
    for (i, t) in tracks.iter().enumerate() {
        if let Some(c) = t.items.iter().find(|c| c.link == Some(link) && c.id != clip.id) {
            return Some(Found { kind, track: i, clip: c });
        }
    }
    None
}

fn track_label(kind: TrackKind, zero_based_index: usize) -> String {
    let prefix = if kind == TrackKind::Video { "V" } else { "A" };
    let lane_number = u32::try_from(zero_based_index).unwrap_or(u32::MAX).saturating_add(1);
    format!("{prefix}{lane_number}")
}

fn track_role(seq: &Sequence, kind: TrackKind, index: usize, track: &Track) -> TrackRole {
    if kind == TrackKind::Video {
        return if index == 0 { TrackRole::PrimaryVideo } else { TrackRole::OverlayVideo };
    }
    let linked = track.items.iter().filter(|clip| partner(seq, clip, TrackKind::Video).is_some()).count();
    let standalone = track.items.len().saturating_sub(linked);
    match (index, linked > 0, standalone > 0) {
        (0, true, true) => TrackRole::MixedAudio,
        (0, _, _) => TrackRole::AttachedAudio,
        (_, true, true) => TrackRole::MixedAudio,
        (_, true, false) => TrackRole::LinkedAudio,
        _ => TrackRole::StandaloneAudio,
    }
}

/// Enumerate the sequence's stable track IDs with semantic roles and current header state.
pub(crate) fn track_identities(seq: &Sequence) -> Vec<TrackIdentity> {
    let mut identities = Vec::with_capacity(seq.video_tracks.len().saturating_add(seq.audio_tracks.len()));
    for (kind, tracks) in [(TrackKind::Video, &seq.video_tracks), (TrackKind::Audio, &seq.audio_tracks)] {
        for (index, track) in tracks.iter().enumerate() {
            let role = track_role(seq, kind, index, track);
            identities.push(TrackIdentity {
                id: track.id.0,
                kind: if kind == TrackKind::Video { if index == 0 { LaneKind::Main } else { LaneKind::Overlay } } else { LaneKind::Audio },
                role,
                lane_number: u32::try_from(index).unwrap_or(u32::MAX).saturating_add(1),
                display_label: track_label(kind, index),
                name: track.name.clone(),
                role_key: role.localization_key().to_owned(),
                locked: track.locked,
                visible: track.enabled,
                muted: track.muted,
                solo: track.solo,
                volume_db: track.volume_db,
                clip_count: u32::try_from(track.items.len()).unwrap_or(u32::MAX),
            });
        }
    }
    identities
}

/// Resolve one clip to its owning track and, for linked audio, the video clip/source it belongs to.
pub(crate) fn clip_ownership(seq: &Sequence, clip_id: ClipId) -> Option<ClipOwnership> {
    let found = find(seq, clip_id)?;
    let track_id = if found.kind == TrackKind::Video { seq.video_tracks.get(found.track)?.id.0 } else { seq.audio_tracks.get(found.track)?.id.0 };
    let linked = partner(seq, found.clip, if found.kind == TrackKind::Video { TrackKind::Audio } else { TrackKind::Video });
    let owner = if found.kind == TrackKind::Audio { linked } else { None };
    let role = match found.kind {
        TrackKind::Video if found.track == 0 => ClipRole::PrimaryVideo,
        TrackKind::Video => ClipRole::OverlayVideo,
        TrackKind::Audio if owner.is_some() && found.track == 0 => ClipRole::AttachedAudio,
        TrackKind::Audio if owner.is_some() => ClipRole::DetachedAudio,
        TrackKind::Audio => ClipRole::StandaloneAudio,
    };
    Some(ClipOwnership {
        clip_id: found.clip.id.0,
        source_item_id: found.clip.item.0,
        track_id,
        track_label: track_label(found.kind, found.track),
        track_kind: match found.kind {
            TrackKind::Video if found.track == 0 => LaneKind::Main,
            TrackKind::Video => LaneKind::Overlay,
            TrackKind::Audio => LaneKind::Audio,
        },
        role,
        owner_clip_id: owner.map(|clip| clip.clip.id.0),
        owner_source_item_id: owner.map(|clip| clip.clip.item.0),
        linked_clip_id: linked.map(|clip| clip.clip.id.0),
        link_id: found.clip.link,
    })
}

/// Resolve either member of a linked A/V pair to the same explicit pair record.
pub(crate) fn linked_video_audio(seq: &Sequence, clip_id: ClipId) -> Option<LinkedVideoAudio> {
    let found = find(seq, clip_id)?;
    let (video, audio) = if found.kind == TrackKind::Video {
        (found, partner(seq, found.clip, TrackKind::Audio)?)
    } else {
        let video = partner(seq, found.clip, TrackKind::Video)?;
        (video, found)
    };
    let link_id = video.clip.link?;
    if audio.clip.link != Some(link_id) {
        return None;
    }
    let video_track_id = seq.video_tracks.get(video.track)?.id.0;
    let audio_track_id = seq.audio_tracks.get(audio.track)?.id.0;
    Some(LinkedVideoAudio {
        video_clip_id: video.clip.id.0,
        video_track_id,
        audio_clip_id: audio.clip.id.0,
        audio_track_id,
        link_id,
        audio_detached: audio.track != 0,
    })
}

/// Describe the video clip's source and current linked-audio state without changing project data.
pub(crate) fn video_audio_state(s: &Session, seq: &Sequence, video: &Found<'_>) -> Result<crate::VideoAudioState, MobileError> {
    if video.kind != TrackKind::Video {
        return Err(MobileError::Command("Audio ownership requires a video clip.".into()));
    }
    let source_has_audio = s.project.item(video.clip.item).is_some_and(|item| item.has_audio());
    let audio = sound_of(seq, video);
    let audio_clip_id = audio.map(|found| found.clip.id.0);
    let link_id = audio.and_then(|found| found.clip.link);
    let audio_track_id = audio.and_then(|found| seq.audio_tracks.get(found.track).map(|track| track.id.0));
    crate::VideoAudioState::new(
        video.clip.id.0,
        source_has_audio,
        audio_clip_id,
        link_id,
        audio_track_id,
        audio.is_some_and(|found| found.track == 0),
        audio.is_some_and(|found| !found.clip.enabled),
    )
    .map_err(|error| MobileError::Command(error.to_string()))
}

/// An audio clip that belongs to a video clip (and so is shown inside it, not as a clip).
pub(crate) fn is_hidden_audio(seq: &Sequence, clip: &TrackItem) -> bool {
    find(seq, clip.id).is_some_and(|found| found.kind == TrackKind::Audio && found.track == 0) && partner(seq, clip, TrackKind::Video).is_some()
}

/// The clip the phone means by `id`: an audio partner stands for its video clip.
pub(crate) fn shown_clip(seq: &Sequence, id: ClipId) -> ClipId {
    match find(seq, id) {
        Some(f) if f.kind == TrackKind::Audio && f.track == 0 => partner(seq, f.clip, TrackKind::Video).map(|p| p.clip.id).unwrap_or(id),
        _ => id,
    }
}

/// The clip that carries a clip's sound: a video clip's linked audio, or an audio clip itself.
pub(crate) fn sound_of<'a>(seq: &'a Sequence, f: &Found<'a>) -> Option<Found<'a>> {
    if f.kind == TrackKind::Audio {
        return Some(Found { kind: f.kind, track: f.track, clip: f.clip });
    }
    partner(seq, f.clip, TrackKind::Audio)
}

fn file_missing(path: &str) -> bool {
    !path.is_empty() && !std::path::Path::new(path).exists()
}

fn float(e: &rorn_project::EffectInstance, id: &str) -> Option<f64> {
    match &e.param(id)?.value {
        ParamValue::Float(v) => Some(*v),
        _ => None,
    }
}

/// The level of a clip's Volume effect, as a fraction (0 dB = 1.0).
pub(crate) fn volume_of(c: &TrackItem) -> f64 {
    let db = c.effects.iter().find(|e| e.effect == "volume").and_then(|e| float(e, "level")).unwrap_or(0.0);
    if db <= crate::edits::SILENT_DB + 0.5 { 0.0 } else { 10f64.powf(db / 20.0) }
}

/// The text of a text clip's first text layer.
pub(crate) fn text_of(c: &TrackItem) -> String {
    c.effects
        .iter()
        .filter(|e| e.effect == TEXT_LAYER)
        .find_map(|e| match &e.param("text")?.value {
            ParamValue::Text(t) => Some(t.clone()),
            _ => None,
        })
        .unwrap_or_default()
}

/// The fade-in and fade-out lengths on a clip's own track: one-sided transitions at its edges.
fn fades(track: &Track, id: ClipId) -> (i64, i64) {
    let mut fade_in = 0;
    let mut fade_out = 0;
    for t in &track.transitions {
        match (t.from, t.to) {
            (None, Some(to)) if to == id => fade_in = t.duration.0,
            (Some(from), None) if from == id => fade_out = t.duration.0,
            _ => {}
        }
    }
    (fade_in, fade_out)
}

fn clip_info(s: &Session, seq: &Sequence, f: &Found<'_>) -> ClipInfo {
    let c = f.clip;
    let pi = s.project.item(c.item);
    let mut kind = if f.kind == TrackKind::Audio { ClipKind::Audio } else { ClipKind::Video };
    let (mut path, mut media_duration, mut w, mut h, mut media_audio, mut video_codec) = (String::new(), 0, 0, 0, false, String::new());
    match pi.map(|p| &p.kind) {
        Some(ItemKind::Media(m)) => {
            if let MediaRef::File { path: p } = &m.media {
                path.clone_from(p);
            }
            match &m.media {
                MediaRef::Generator(rorn_media::Generator::BlackVideo) => kind = ClipKind::Blank,
                MediaRef::Generator(_) => {}
                MediaRef::File { .. } => {
                    if f.kind == TrackKind::Video && m.info.kind == rorn_media::MediaKind::Still {
                        kind = ClipKind::Image;
                    }
                }
            }
            if m.info.kind != rorn_media::MediaKind::Still {
                media_duration = m.info.duration.0;
            }
            if let Some(v) = &m.info.video {
                (w, h) = (v.width, v.height);
                if m.info.kind == rorn_media::MediaKind::Movie {
                    video_codec.clone_from(&v.codec);
                }
            }
            media_audio = m.info.has_audio();
            if m.offline || file_missing(&path) {
                kind = ClipKind::Missing;
            }
        }
        Some(ItemKind::Graphic { .. }) => kind = ClipKind::Text,
        _ => {}
    }
    let sound = sound_of(seq, f);
    let has_audio = sound.is_some() && (media_audio || f.kind == TrackKind::Audio);
    let linked = partner(seq, c, if f.kind == TrackKind::Video { TrackKind::Audio } else { TrackKind::Video });
    let audio_detached = if f.kind == TrackKind::Video { sound.is_some_and(|audio| audio.track != 0) } else { f.track != 0 && linked.is_some() };
    let (volume, muted, (fade_in, fade_out)) = match &sound {
        Some(a) => {
            let track = seq.audio_tracks.get(a.track);
            (volume_of(a.clip), !a.clip.enabled, track.map(|t| fades(t, a.clip.id)).unwrap_or((0, 0)))
        }
        None => (1.0, false, (0, 0)),
    };
    let opacity = c.effects.iter().find(|e| e.effect == "opacity").and_then(|e| float(e, "opacity")).unwrap_or(100.0) / 100.0;
    let has = |id: &str| c.effects.iter().any(|e| e.effect == id && e.enabled);
    let (filter, filter_amount) = presets::filter_of(c).unwrap_or_default();
    let (effect, effect_amount) = presets::effect_of(c).unwrap_or_default();
    let name = if c.name.is_empty() { pi.map(|p| p.name.clone()).unwrap_or_default() } else { c.name.clone() };
    ClipInfo {
        id: c.id.0,
        item: c.item.0,
        kind,
        start: c.start.0,
        duration: c.duration.0,
        source_in: c.source_in.0,
        media_duration,
        speed: c.speed.abs(),
        is_reversed: c.reverse,
        speed_ramp: c
            .speed_ramp
            .as_ref()
            .map(|r| r.points.iter().map(|p| SpeedRampKnot { position: p.position, speed: p.speed }).collect())
            .unwrap_or_default(),
        speed_ramp_source_duration: c.speed_ramp.as_ref().map(|r| r.source_duration.0).unwrap_or(0),
        voiceover: f.kind == TrackKind::Audio && name.starts_with(crate::edits::VOICEOVER_PREFIX),
        speech: f.kind == TrackKind::Audio && s.project.narrations.contains_key(&c.item),
        name,
        text: match kind {
            ClipKind::Text => text_of(c),
            // what a speech clip says
            ClipKind::Audio => s.project.narrations.get(&c.item).map(|n| n.text.clone()).unwrap_or_default(),
            _ => String::new(),
        },
        path,
        media_width: w,
        media_height: h,
        video_codec,
        has_audio,
        source_has_audio: media_audio,
        audio_stripped: f.kind == TrackKind::Video && media_audio && sound.is_none(),
        audio_detached,
        muted,
        volume,
        fade_in,
        fade_out,
        opacity,
        mirrored: has("horizontal_flip"),
        flipped: has("vertical_flip"),
        filter,
        filter_amount,
        effect,
        effect_amount,
        audio_clip: if f.kind == TrackKind::Video { sound.map(|a| a.clip.id.0) } else { None },
        linked_clip: linked.map(|clip| clip.clip.id.0),
        link_id: c.link,
    }
}

/// The timeline of the open sequence.
pub(crate) fn timeline(s: &Session) -> Result<TimelineInfo, MobileError> {
    let (_, seq) = sequence(s)?;
    let rate = s.sequence_rate();
    let mut lanes = Vec::new();
    for (i, t) in seq.video_tracks.iter().enumerate().rev() {
        let clips = t.items.iter().map(|c| clip_info(s, seq, &Found { kind: TrackKind::Video, track: i, clip: c })).collect();
        let kind = if i == 0 { LaneKind::Main } else { LaneKind::Overlay };
        lanes.push(LaneInfo {
            track: t.id.0,
            kind,
            index: i32::try_from(i).unwrap_or(i32::MAX),
            enabled: t.enabled,
            locked: t.locked,
            muted: t.muted,
            solo: t.solo,
            volume: t.volume_db,
            pan: t.pan,
            opacity: t.opacity,
            z_index: t.z_index,
            blend_mode: format!("{:?}", t.blend_mode).to_lowercase(),
            clips,
        });
    }
    for (i, t) in seq.audio_tracks.iter().enumerate().skip(1) {
        let clips: Vec<ClipInfo> =
            t.items.iter().filter(|c| !is_hidden_audio(seq, c)).map(|c| clip_info(s, seq, &Found { kind: TrackKind::Audio, track: i, clip: c })).collect();
        // a lane only once something stands alone on it
        if clips.is_empty() {
            continue;
        }
        let index = -i32::try_from(i).unwrap_or(i32::MAX);
        lanes.push(LaneInfo {
            track: t.id.0,
            kind: LaneKind::Audio,
            index,
            enabled: t.enabled,
            locked: t.locked,
            muted: t.muted,
            solo: t.solo,
            volume: t.volume_db,
            pan: t.pan,
            opacity: t.opacity,
            z_index: t.z_index,
            blend_mode: format!("{:?}", t.blend_mode).to_lowercase(),
            clips,
        });
    }
    let transitions = seq
        .video_tracks
        .iter()
        .flat_map(|t| {
            t.transitions.iter().map(|tr| TransitionInfo {
                id: tr.id.0,
                track: t.id.0,
                preset: presets::transition_of(&tr.effect),
                from: tr.from.map(|c| c.0),
                to: tr.to.map(|c| c.0),
                start: tr.start.0,
                duration: tr.duration.0,
            })
        })
        .collect();
    let mut markers: Vec<_> = seq
        .markers
        .iter()
        .map(|marker| MarkerInfo {
            id: marker.id.0,
            start: marker.start.0,
            duration: marker.duration.0,
            name: marker.name.clone(),
            comment: marker.comment.clone(),
            kind: format!("{:?}", marker.kind),
            color: marker.color.name().to_owned(),
        })
        .collect();
    markers.sort_by_key(|marker| (marker.start, marker.id));
    let selected = s.state.selection.first().map(|&c| shown_clip(seq, c).0);
    Ok(TimelineInfo {
        revision: s.revision,
        width: seq.settings.width,
        height: seq.settings.height,
        rate_num: rate.num,
        rate_den: rate.den,
        duration: seq.duration().0,
        playhead: s.playhead().0,
        lanes,
        transitions,
        markers,
        selected,
        selected_transition: s.state.transition_selection.first().map(|t| t.0),
        captions: seq
            .caption_tracks
            .first()
            .map(|t| {
                t.captions.iter().map(|c| CaptionInfo { id: c.id.0, start: c.start.0, duration: c.duration.0, text: c.plain_lines().join("\n") }).collect()
            })
            .unwrap_or_default(),
    })
}

/// The main track's clips in order (start, end, id).
pub(crate) fn main_clips(seq: &Sequence) -> Vec<(Tick, Tick, ClipId)> {
    seq.video_tracks.first().map(|t| t.items.iter().map(|c| (c.start, c.end(), c.id)).collect()).unwrap_or_default()
}
