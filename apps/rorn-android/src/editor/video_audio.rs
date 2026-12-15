use serde::Serialize;

use super::{EditorModelError, EditorResult};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub enum VideoAudioStatus {
    NoAudioStream,
    Attached,
    Muted,
    Detached,
    Stripped,
}

/// Reversible description of a video's audio relationship. `link_id` is the project pair ID,
/// distinct from the clip IDs, and is retained when the audio clip is detached to another track.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct VideoAudioState {
    video_clip_id: u64,
    source_has_audio: bool,
    audio_clip_id: Option<u64>,
    link_id: Option<u64>,
    audio_track_id: Option<u64>,
    attached: bool,
    muted: bool,
}

impl VideoAudioState {
    pub fn new(
        video_clip_id: u64,
        source_has_audio: bool,
        audio_clip_id: Option<u64>,
        link_id: Option<u64>,
        audio_track_id: Option<u64>,
        attached: bool,
        muted: bool,
    ) -> EditorResult<Self> {
        if video_clip_id == 0 {
            return Err(EditorModelError::Invalid("video clip id"));
        }
        let has_audio_reference = audio_clip_id.is_some() || link_id.is_some() || audio_track_id.is_some();
        if !source_has_audio && (has_audio_reference || attached || muted) {
            return Err(EditorModelError::Invalid("audio state for a source without audio"));
        }
        if audio_clip_id.is_some() != link_id.is_some()
            || audio_clip_id.is_some() != audio_track_id.is_some()
            || (attached && audio_clip_id.is_none())
            || (muted && audio_clip_id.is_none())
        {
            return Err(EditorModelError::Invalid("video audio relationship"));
        }
        if audio_clip_id == Some(0) || link_id == Some(0) || audio_track_id == Some(0) {
            return Err(EditorModelError::Invalid("video audio reference"));
        }
        Ok(Self { video_clip_id, source_has_audio, audio_clip_id, link_id, audio_track_id, attached, muted })
    }

    pub const fn video_clip_id(self) -> u64 {
        self.video_clip_id
    }

    pub const fn source_has_audio(self) -> bool {
        self.source_has_audio
    }

    pub const fn audio_clip_id(self) -> Option<u64> {
        self.audio_clip_id
    }

    pub const fn link_id(self) -> Option<u64> {
        self.link_id
    }

    pub const fn audio_track_id(self) -> Option<u64> {
        self.audio_track_id
    }

    pub const fn status(self) -> VideoAudioStatus {
        if !self.source_has_audio {
            VideoAudioStatus::NoAudioStream
        } else if self.audio_clip_id.is_none() {
            VideoAudioStatus::Stripped
        } else if self.muted {
            VideoAudioStatus::Muted
        } else if self.attached {
            VideoAudioStatus::Attached
        } else {
            VideoAudioStatus::Detached
        }
    }

    pub const fn plan_mute(self, muted: bool) -> EditorResult<VideoAudioEdit> {
        if !self.source_has_audio || self.audio_clip_id.is_none() {
            return Err(EditorModelError::Invalid("video has no attached audio clip"));
        }
        let mut after = self;
        after.muted = muted;
        Ok(VideoAudioEdit { before: self, after, applied: true })
    }

    pub const fn plan_detach(self, standalone_track_id: u64) -> EditorResult<VideoAudioEdit> {
        if !self.source_has_audio || self.audio_clip_id.is_none() || !self.attached {
            return Err(EditorModelError::Invalid("video audio cannot be detached"));
        }
        if standalone_track_id == 0 {
            return Err(EditorModelError::Invalid("standalone audio track id"));
        }
        let mut after = self;
        after.audio_track_id = Some(standalone_track_id);
        after.attached = false;
        Ok(VideoAudioEdit { before: self, after, applied: true })
    }

    pub const fn plan_strip(self) -> EditorResult<VideoAudioEdit> {
        if !self.source_has_audio || self.audio_clip_id.is_none() {
            return Err(EditorModelError::Invalid("video has no attached audio clip"));
        }
        let mut after = self;
        after.audio_clip_id = None;
        after.link_id = None;
        after.audio_track_id = None;
        after.attached = false;
        after.muted = false;
        Ok(VideoAudioEdit { before: self, after, applied: true })
    }
}

/// Undo/redo state for a strip, detach, or mute edit.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct VideoAudioEdit {
    before: VideoAudioState,
    after: VideoAudioState,
    applied: bool,
}

impl VideoAudioEdit {
    pub const fn before(self) -> VideoAudioState {
        self.before
    }

    pub const fn after(self) -> VideoAudioState {
        self.after
    }

    pub const fn current(self) -> VideoAudioState {
        if self.applied { self.after } else { self.before }
    }

    pub fn undo(&mut self) -> VideoAudioState {
        self.applied = false;
        self.before
    }

    pub fn redo(&mut self) -> VideoAudioState {
        self.applied = true;
        self.after
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    fn attached() -> VideoAudioState {
        VideoAudioState::new(4, true, Some(9), Some(22), Some(2), true, false).expect("attached audio")
    }

    #[test]
    fn video_audio_strip_detach_mute_and_undo_preserve_source_relationships() {
        let state = attached();
        let mut detached = state.plan_detach(7).expect("detach");
        assert_eq!(detached.current().status(), VideoAudioStatus::Detached);
        assert_eq!(detached.current().link_id(), Some(22));
        assert_eq!(detached.current().audio_clip_id(), Some(9));
        assert_eq!(detached.undo(), state);
        assert_eq!(detached.redo().audio_track_id(), Some(7));

        let mut stripped = state.plan_strip().expect("strip");
        assert_eq!(stripped.current().status(), VideoAudioStatus::Stripped);
        assert!(stripped.current().source_has_audio());
        assert_eq!(stripped.undo(), state);
        assert_eq!(stripped.redo().audio_clip_id(), None);
        assert_eq!(state.plan_mute(true).expect("mute").current().status(), VideoAudioStatus::Muted);
    }

    #[test]
    fn video_audio_rejects_missing_streams_and_invalid_references() {
        let no_audio = VideoAudioState::new(4, false, None, None, None, false, false).expect("video without audio");
        assert_eq!(no_audio.status(), VideoAudioStatus::NoAudioStream);
        assert!(no_audio.plan_strip().is_err());
        assert!(VideoAudioState::new(4, false, Some(9), Some(22), Some(2), true, false).is_err());
        assert!(attached().plan_detach(0).is_err());
    }
}
