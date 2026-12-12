use rorn_time::Tick;
use serde::{Deserialize, Serialize};

pub const MIN_SPEED: f64 = 0.1;
pub const MAX_SPEED: f64 = 10.0;
const MAX_RAMP_POINTS: usize = 64;

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct SpeedRampPoint {
    pub position: f64,
    pub speed: f64,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct SpeedRamp {
    pub source_duration: Tick,
    pub points: Vec<SpeedRampPoint>,
}

impl SpeedRamp {
    pub fn new(source_duration: Tick, mut points: Vec<SpeedRampPoint>) -> Result<Self, &'static str> {
        if source_duration.0 <= 0 || !(2..=MAX_RAMP_POINTS).contains(&points.len()) {
            return Err("a speed curve needs a positive source duration and 2 to 64 points");
        }
        for point in &mut points {
            if !point.position.is_finite() || !point.speed.is_finite() {
                return Err("speed curve values must be finite");
            }
            point.speed = point.speed.clamp(MIN_SPEED, MAX_SPEED);
        }
        if points[0].position != 0.0 || points.last().is_none_or(|p| p.position != 1.0) {
            return Err("speed curve must start at 0 and end at 1");
        }
        if points.windows(2).any(|w| w[0].position >= w[1].position || w[1].position > 1.0) {
            return Err("speed curve positions must increase from 0 to 1");
        }
        Ok(Self { source_duration, points })
    }

    pub fn is_valid(&self) -> bool {
        self.source_duration.0 > 0
            && (2..=MAX_RAMP_POINTS).contains(&self.points.len())
            && self.points.first().is_some_and(|p| p.position == 0.0)
            && self.points.last().is_some_and(|p| p.position == 1.0)
            && self.points.iter().all(|p| p.position.is_finite() && p.speed.is_finite() && (MIN_SPEED..=MAX_SPEED).contains(&p.speed))
            && self.points.windows(2).all(|w| w[0].position < w[1].position && w[1].position <= 1.0)
    }

    fn seconds_to_phase(&self, phase: f64) -> f64 {
        let phase = phase.clamp(0.0, 1.0);
        let mut seconds = 0.0;
        for pair in self.points.windows(2) {
            let a = pair[0];
            let b = pair[1];
            if phase <= a.position {
                break;
            }
            let dx = phase.min(b.position) - a.position;
            let slope = (b.speed - a.speed) / (b.position - a.position);
            let area = if slope.abs() < 1e-12 { dx / a.speed } else { ((a.speed + slope * dx) / a.speed).ln() / slope };
            seconds += area;
            if phase <= b.position {
                break;
            }
        }
        seconds
    }

    pub fn duration(&self) -> Tick {
        if !self.is_valid() {
            return self.source_duration.max(Tick(1));
        }
        let seconds = self.seconds_to_phase(1.0) * self.source_duration.0 as f64;
        Tick(if seconds.is_finite() { seconds.round().clamp(1.0, i64::MAX as f64) as i64 } else { i64::MAX })
    }

    pub fn source_offset_at(&self, elapsed: Tick, timeline_duration: Tick) -> Tick {
        if timeline_duration.0 <= 0 || self.source_duration.0 <= 0 {
            return Tick::ZERO;
        }
        if !self.is_valid() {
            return Tick(
                (elapsed.0.clamp(0, timeline_duration.0) as f64 / timeline_duration.0 as f64 * self.source_duration.0 as f64)
                    .round()
                    .clamp(0.0, self.source_duration.0 as f64) as i64,
            );
        }
        let target = elapsed.0.clamp(0, timeline_duration.0) as f64 / timeline_duration.0 as f64 * self.seconds_to_phase(1.0);
        let mut lo = 0.0;
        let mut hi = 1.0;
        for _ in 0..48 {
            let mid = (lo + hi) * 0.5;
            if self.seconds_to_phase(mid) < target {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        Tick(((lo + hi) * 0.5 * self.source_duration.0 as f64).round().clamp(0.0, self.source_duration.0 as f64) as i64)
    }

    pub fn phase_at_elapsed(&self, elapsed: Tick, timeline_duration: Tick) -> f64 {
        if !self.is_valid() || timeline_duration.0 <= 0 {
            return (elapsed.0 as f64 / timeline_duration.0.max(1) as f64).clamp(0.0, 1.0);
        }
        let target = elapsed.0.clamp(0, timeline_duration.0) as f64 / timeline_duration.0 as f64 * self.seconds_to_phase(1.0);
        let mut lo = 0.0;
        let mut hi = 1.0;
        for _ in 0..48 {
            let mid = (lo + hi) * 0.5;
            if self.seconds_to_phase(mid) < target {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        (lo + hi) * 0.5
    }

    pub fn speed_at_phase(&self, phase: f64) -> f64 {
        if !self.is_valid() {
            return 1.0;
        }
        let phase = phase.clamp(0.0, 1.0);
        let pair = self.points.windows(2).find(|w| phase <= w[1].position).unwrap_or_else(|| {
            let len = self.points.len();
            &self.points[len - 2..]
        });
        let span = pair[1].position - pair[0].position;
        pair[0].speed + (pair[1].speed - pair[0].speed) * ((phase - pair[0].position) / span)
    }

    pub fn slice(&self, from: f64, to: f64) -> Option<Self> {
        if !self.is_valid() || !from.is_finite() || !to.is_finite() || from < 0.0 || to > 1.0 || from >= to {
            return None;
        }
        let width = to - from;
        let source_duration = Tick((self.source_duration.0 as f64 * width).round().clamp(1.0, self.source_duration.0 as f64) as i64);
        let mut points = vec![SpeedRampPoint { position: 0.0, speed: self.speed_at_phase(from) }];
        points.extend(
            self.points
                .iter()
                .filter(|p| p.position > from && p.position < to)
                .map(|p| SpeedRampPoint { position: (p.position - from) / width, speed: p.speed }),
        );
        points.push(SpeedRampPoint { position: 1.0, speed: self.speed_at_phase(to) });
        Self::new(source_duration, points).ok()
    }

    pub fn extend_start(&self, extra: Tick) -> Option<Self> {
        if !self.is_valid() || extra.0 <= 0 {
            return Some(self.clone());
        }
        let total = self.source_duration.0.saturating_add(extra.0);
        let offset = (extra.0 as f64 / total as f64).max(f64::EPSILON);
        let width = 1.0 - offset;
        let mut points =
            vec![SpeedRampPoint { position: 0.0, speed: self.endpoint_speed(false) }, SpeedRampPoint { position: offset, speed: self.endpoint_speed(false) }];
        points.extend(self.points.iter().skip(1).map(|p| SpeedRampPoint { position: offset + p.position * width, speed: p.speed }));
        if let Some(last) = points.last_mut() {
            last.position = 1.0;
        }
        Self::new(Tick(total), points).ok()
    }

    pub fn extend_end(&self, extra: Tick) -> Option<Self> {
        if !self.is_valid() || extra.0 <= 0 {
            return Some(self.clone());
        }
        let total = self.source_duration.0.saturating_add(extra.0);
        let width = (self.source_duration.0 as f64 / total as f64).min(1.0 - f64::EPSILON);
        let mut points = self.points.iter().map(|p| SpeedRampPoint { position: p.position * width, speed: p.speed }).collect::<Vec<_>>();
        points.push(SpeedRampPoint { position: 1.0, speed: self.endpoint_speed(true) });
        Self::new(Tick(total), points).ok()
    }

    pub fn endpoint_speed(&self, at_end: bool) -> f64 {
        if at_end { self.points.last().map(|p| p.speed).unwrap_or(1.0) } else { self.points.first().map(|p| p.speed).unwrap_or(1.0) }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn ramp(points: &[(f64, f64)], source_duration: i64) -> SpeedRamp {
        let points = points.iter().map(|&(position, speed)| SpeedRampPoint { position, speed }).collect();
        SpeedRamp::new(Tick(source_duration), points).unwrap()
    }

    #[test]
    fn flat_curve_matches_constant_speed_duration_and_mapping() {
        let ramp = ramp(&[(0.0, 2.0), (1.0, 2.0)], 1000);
        assert_eq!(ramp.duration(), Tick(500));
        assert_eq!(ramp.source_offset_at(Tick(250), ramp.duration()), Tick(500));
    }

    #[test]
    fn variable_curve_maps_endpoints_and_midpoint_monotonically() {
        let ramp = ramp(&[(0.0, 1.0), (0.5, 4.0), (1.0, 1.0)], 1000);
        let duration = ramp.duration();
        assert!(duration > Tick(0));
        assert_eq!(ramp.source_offset_at(Tick(0), duration), Tick(0));
        assert_eq!(ramp.source_offset_at(duration, duration), Tick(1000));
        let a = ramp.source_offset_at(Tick(duration.0 / 3), duration);
        let b = ramp.source_offset_at(Tick(duration.0 * 2 / 3), duration);
        assert!(a > Tick(0) && a < b && b < Tick(1000));
    }

    #[test]
    fn rejects_invalid_knots_and_clamps_speed() {
        assert!(SpeedRamp::new(Tick(100), vec![SpeedRampPoint { position: 0.0, speed: 1.0 }]).is_err());
        assert_eq!(ramp(&[(0.0, 0.01), (1.0, 99.0)], 100).points[0].speed, MIN_SPEED);
        assert_eq!(ramp(&[(0.0, 0.01), (1.0, 99.0)], 100).points[1].speed, MAX_SPEED);
    }

    #[test]
    fn curve_serializes_for_project_save_load() {
        let curve = ramp(&[(0.0, 0.5), (0.4, 2.0), (1.0, 1.0)], 800);
        let json = serde_json::to_string(&curve).unwrap();
        let loaded: SpeedRamp = serde_json::from_str(&json).unwrap();
        assert_eq!(loaded, curve);
    }
}
