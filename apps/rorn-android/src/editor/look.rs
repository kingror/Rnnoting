use serde::{Deserialize, Serialize};

use super::{EditorModelError, EditorResult};

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct LookProfile {
    pub temperature: f32,
    pub tint: f32,
    pub contrast: f32,
    pub saturation: f32,
    pub grain: f32,
    pub vignette: f32,
    pub glow: f32,
}

impl Default for LookProfile {
    fn default() -> Self {
        Self { temperature: 0.0, tint: 0.0, contrast: 1.0, saturation: 1.0, grain: 0.0, vignette: 0.0, glow: 0.0 }
    }
}

impl LookProfile {
    pub fn validate(self) -> EditorResult<Self> {
        if [self.temperature, self.tint, self.contrast, self.saturation, self.grain, self.vignette, self.glow].iter().any(|value| !value.is_finite()) {
            return Err(EditorModelError::NonFinite("look parameter"));
        }
        if !(-0.12..=0.12).contains(&self.temperature)
            || !(-0.12..=0.12).contains(&self.tint)
            || !(0.85..=1.15).contains(&self.contrast)
            || !(0.85..=1.15).contains(&self.saturation)
            || !(0.0..=0.12).contains(&self.grain)
            || !(0.0..=0.18).contains(&self.vignette)
            || !(0.0..=0.10).contains(&self.glow)
        {
            return Err(EditorModelError::OutOfBounds("look parameter"));
        }
        Ok(self)
    }

    /// Return a bounded copy suitable for a UI control or a legacy preset.
    pub fn clamped(self) -> EditorResult<Self> {
        let parameters = [self.temperature, self.tint, self.contrast, self.saturation, self.grain, self.vignette, self.glow];
        if parameters.iter().any(|value| !value.is_finite()) {
            return Err(EditorModelError::NonFinite("look parameter"));
        }
        Ok(Self {
            temperature: self.temperature.clamp(-0.12, 0.12),
            tint: self.tint.clamp(-0.12, 0.12),
            contrast: self.contrast.clamp(0.85, 1.15),
            saturation: self.saturation.clamp(0.85, 1.15),
            grain: self.grain.clamp(0.0, 0.12),
            vignette: self.vignette.clamp(0.0, 0.18),
            glow: self.glow.clamp(0.0, 0.10),
        })
    }
}

/// Deterministically generate tasteful, bounded settings from an explicit seed.
pub fn generate_random_look(seed: u64) -> LookProfile {
    let mut random = SeededRandom(if seed == 0 { 0x9E37_79B9_7F4A_7C15 } else { seed });
    LookProfile {
        temperature: random.range(-0.08, 0.08),
        tint: random.range(-0.06, 0.06),
        contrast: random.range(0.92, 1.08),
        saturation: random.range(0.92, 1.08),
        grain: random.range(0.0, 0.08),
        vignette: random.range(0.0, 0.12),
        glow: random.range(0.0, 0.06),
    }
}

struct SeededRandom(u64);

impl SeededRandom {
    fn next(&mut self) -> u64 {
        let mut value = self.0;
        value ^= value << 13;
        value ^= value >> 7;
        value ^= value << 17;
        self.0 = value;
        value
    }

    fn range(&mut self, min: f32, max: f32) -> f32 {
        let unit = (self.next() >> 40) as f32 / ((1_u32 << 24) - 1) as f32;
        min + unit * (max - min)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct LookUndoState {
    before: LookProfile,
    after: LookProfile,
    applied: bool,
}

impl LookUndoState {
    pub fn new(before: LookProfile, after: LookProfile) -> EditorResult<Self> {
        Ok(Self { before: before.validate()?, after: after.validate()?, applied: true })
    }

    pub const fn current(self) -> LookProfile {
        if self.applied { self.after } else { self.before }
    }

    pub fn undo(&mut self) -> LookProfile {
        self.applied = false;
        self.before
    }

    pub fn redo(&mut self) -> LookProfile {
        self.applied = true;
        self.after
    }
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct CustomLookPreset {
    pub name: String,
    pub profile: LookProfile,
}

impl CustomLookPreset {
    pub fn new(name: String, profile: LookProfile) -> EditorResult<Self> {
        let name = name.trim();
        if name.is_empty() || name.len() > 64 {
            return Err(EditorModelError::OutOfBounds("custom look name"));
        }
        Ok(Self { name: name.to_owned(), profile: profile.validate()? })
    }

    pub fn validate(self) -> EditorResult<Self> {
        Self::new(self.name, self.profile)
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn look_generation_is_deterministic_bounded_and_reversible() {
        let first = generate_random_look(42);
        assert_eq!(first, generate_random_look(42));
        assert!(first.validate().is_ok());
        let neutral = LookProfile::default();
        let mut history = LookUndoState::new(neutral, first).expect("valid look history");
        assert_eq!(history.current(), first);
        assert_eq!(history.undo(), neutral);
        assert_eq!(history.redo(), first);
    }

    #[test]
    fn look_limits_and_custom_preset_names_are_validated() {
        assert!(LookProfile { glow: f32::INFINITY, ..LookProfile::default() }.clamped().is_err());
        let outside = LookProfile { grain: f32::MAX, ..LookProfile::default() };
        assert!(outside.validate().is_err());
        assert_eq!(outside.clamped().expect("bounded profile").grain, 0.12);
        assert!(CustomLookPreset::new("   ".to_owned(), LookProfile::default()).is_err());
        assert_eq!(CustomLookPreset::new("  Neon Night  ".to_owned(), LookProfile::default()).expect("valid preset").name, "Neon Night");
    }
}
