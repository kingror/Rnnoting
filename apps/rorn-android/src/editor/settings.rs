use serde::{Deserialize, Serialize};

/// Decoder preference. HEVC is never selected by default; enabling it is an explicit user choice.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum DecoderMode {
    #[default]
    V264,
    V264V265,
    V265,
}

pub fn decoder_mode_supports_codec(mode: DecoderMode, codec: &str) -> bool {
    let contains = |needle: &str| codec.as_bytes().windows(needle.len()).any(|window| window.eq_ignore_ascii_case(needle.as_bytes()));
    let h264 = contains("h264") || contains("h.264") || contains("avc");
    let h265 = contains("hevc") || contains("h265") || contains("h.265") || contains("hvc");
    match mode {
        DecoderMode::V264 => h264,
        DecoderMode::V264V265 => h264 || h265,
        DecoderMode::V265 => h265,
    }
}

impl DecoderMode {
    pub const fn enables_v265(self) -> bool {
        !matches!(self, Self::V264)
    }

    pub const fn is_hybrid(self) -> bool {
        matches!(self, Self::V264V265)
    }
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum SafeZonePreset {
    #[default]
    Auto,
    Portrait9x16,
    Landscape16x9,
    Square,
}

/// Extensible editor-only preferences; no project media or edit state is mutated by these flags.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct EditorSettings {
    pub decoder_mode: DecoderMode,
    pub clean_slate: bool,
    pub onion_skin: bool,
    pub safe_zones: bool,
    pub safe_zone_preset: SafeZonePreset,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn decoder_defaults_to_h264_and_hevc_modes_are_explicit() {
        let settings = EditorSettings::default();
        assert_eq!(settings.decoder_mode, DecoderMode::V264);
        assert!(!settings.decoder_mode.enables_v265());
        assert!(DecoderMode::V264V265.enables_v265());
        assert!(DecoderMode::V264V265.is_hybrid());
        assert!(DecoderMode::V265.enables_v265());
        assert!(!DecoderMode::V265.is_hybrid());
        assert!(decoder_mode_supports_codec(DecoderMode::V264, "H.264 / AVC"));
        assert!(!decoder_mode_supports_codec(DecoderMode::V264, "HEVC"));
        assert!(decoder_mode_supports_codec(DecoderMode::V264V265, "hvc1"));
        assert!(!decoder_mode_supports_codec(DecoderMode::V264V265, "AV1"));
        assert!(!decoder_mode_supports_codec(DecoderMode::V265, "avc1"));
    }
}
