use rorn_project::Interpolation;

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum KeyframeCurve {
    Linear,
    EaseIn,
    EaseOut,
    EaseInOut,
    CubicBezier,
}

impl KeyframeCurve {
    pub fn project(self) -> Interpolation {
        match self {
            KeyframeCurve::Linear => Interpolation::Linear,
            KeyframeCurve::EaseIn => Interpolation::EaseIn,
            KeyframeCurve::EaseOut => Interpolation::EaseOut,
            KeyframeCurve::EaseInOut => Interpolation::ContinuousBezier,
            KeyframeCurve::CubicBezier => Interpolation::Bezier,
        }
    }
}

pub fn cubic_bezier_y_for_x(x1: f64, y1: f64, x2: f64, y2: f64, x: f64) -> f64 {
    rorn_project::keyframe::cubic_bezier_y_for_x(x1, y1, x2, y2, x)
}
