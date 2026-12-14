use serde::{Deserialize, Serialize};

use super::timeline::tick_from_microseconds;
use super::{EditorModelError, EditorResult};

pub const MAX_CONTACT_SHEET_CELLS: usize = 4_096;
pub const MAX_CONTACT_SHEET_DIMENSION_PX: u32 = 16_384;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct GridLayout {
    columns: u32,
    rows: u32,
    spacing_px: u32,
    target_width_px: u32,
    target_height_px: u32,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct CellPlacement {
    pub index: usize,
    pub x_px: u32,
    pub y_px: u32,
    pub width_px: u32,
    pub height_px: u32,
}

impl GridLayout {
    pub fn new(columns: u32, rows: u32, spacing_px: u32, target_width_px: u32, target_height_px: u32) -> EditorResult<Self> {
        if columns == 0 || rows == 0 || target_width_px == 0 || target_height_px == 0 {
            return Err(EditorModelError::Invalid("contact sheet grid"));
        }
        if target_width_px > MAX_CONTACT_SHEET_DIMENSION_PX || target_height_px > MAX_CONTACT_SHEET_DIMENSION_PX || spacing_px > MAX_CONTACT_SHEET_DIMENSION_PX
        {
            return Err(EditorModelError::OutOfBounds("contact sheet dimensions"));
        }
        let cells = u64::from(columns).checked_mul(u64::from(rows)).ok_or(EditorModelError::Overflow)?;
        if cells > MAX_CONTACT_SHEET_CELLS as u64 {
            return Err(EditorModelError::OutOfBounds("contact sheet cell count"));
        }
        let width_gaps = u64::from(spacing_px) * u64::from(columns - 1);
        let height_gaps = u64::from(spacing_px) * u64::from(rows - 1);
        if width_gaps >= u64::from(target_width_px) || height_gaps >= u64::from(target_height_px) {
            return Err(EditorModelError::OutOfBounds("contact sheet spacing"));
        }
        if u64::from(target_width_px) - width_gaps < u64::from(columns) || u64::from(target_height_px) - height_gaps < u64::from(rows) {
            return Err(EditorModelError::OutOfBounds("contact sheet cell dimensions"));
        }
        Ok(Self { columns, rows, spacing_px, target_width_px, target_height_px })
    }

    pub const fn columns(self) -> u32 {
        self.columns
    }

    pub const fn rows(self) -> u32 {
        self.rows
    }

    pub const fn cell_count(self) -> usize {
        self.columns as usize * self.rows as usize
    }

    pub fn cell(self, index: usize) -> Option<CellPlacement> {
        if index >= self.cell_count() {
            return None;
        }
        let columns = self.columns;
        let rows = self.rows;
        let gaps_x = (u64::from(self.spacing_px) * u64::from(columns - 1)) as u32;
        let gaps_y = (u64::from(self.spacing_px) * u64::from(rows - 1)) as u32;
        let cell_width = (self.target_width_px - gaps_x) / columns;
        let cell_height = (self.target_height_px - gaps_y) / rows;
        let column = index as u32 % columns;
        let row = index as u32 / columns;
        let x_px = u32::try_from(u64::from(column) * (u64::from(cell_width) + u64::from(self.spacing_px))).ok()?;
        let y_px = u32::try_from(u64::from(row) * (u64::from(cell_height) + u64::from(self.spacing_px))).ok()?;
        Some(CellPlacement { index, x_px, y_px, width_px: cell_width, height_px: cell_height })
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum FrameSamplingStrategy {
    EvenIntervals { count: usize },
    Markers,
    ClipStarts,
}

/// Fill caller-owned timestamp storage with sample positions. Even intervals exclude the two
/// endpoints. Marker and clip-start timestamps beyond the duration are clamped to its end.
pub fn sample_frame_times(
    strategy: FrameSamplingStrategy,
    duration_us: i64,
    markers_us: &[i64],
    clip_starts_us: &[i64],
    output: &mut [i64],
) -> EditorResult<usize> {
    if duration_us <= 0 {
        return Err(EditorModelError::Invalid("contact sheet duration"));
    }
    tick_from_microseconds(duration_us)?;
    match strategy {
        FrameSamplingStrategy::EvenIntervals { count } => {
            if count == 0 || count > MAX_CONTACT_SHEET_CELLS {
                return Err(EditorModelError::OutOfBounds("contact sheet sample count"));
            }
            if output.len() < count {
                return Err(EditorModelError::BufferTooSmall { required: count, provided: output.len() });
            }
            let denominator = (count as u128) + 1;
            let duration = duration_us as u128;
            for (index, time) in output.iter_mut().take(count).enumerate() {
                let numerator = ((index as u128) + 1) * duration;
                *time = (numerator / denominator) as i64;
            }
            Ok(count)
        }
        FrameSamplingStrategy::Markers | FrameSamplingStrategy::ClipStarts => {
            let inputs = if strategy == FrameSamplingStrategy::Markers { markers_us } else { clip_starts_us };
            if inputs.iter().any(|time| *time < 0) {
                return Err(EditorModelError::Invalid("sample timestamp"));
            }
            if output.len() < inputs.len() {
                return Err(EditorModelError::BufferTooSmall { required: inputs.len(), provided: output.len() });
            }
            for (destination, source) in output.iter_mut().zip(inputs) {
                *destination = (*source).min(duration_us);
            }
            Ok(inputs.len())
        }
    }
}

#[cfg(test)]
#[allow(clippy::expect_used)]
mod tests {
    use super::*;

    #[test]
    fn grid_cells_cover_a_spaced_two_by_two_layout() {
        let grid = GridLayout::new(2, 2, 10, 210, 110).expect("valid grid");
        assert_eq!(grid.cell_count(), 4);
        assert_eq!(grid.cell(0), Some(CellPlacement { index: 0, x_px: 0, y_px: 0, width_px: 100, height_px: 50 }));
        assert_eq!(grid.cell(3), Some(CellPlacement { index: 3, x_px: 110, y_px: 60, width_px: 100, height_px: 50 }));
        assert_eq!(grid.cell(4), None);
    }

    #[test]
    fn sampling_fills_even_times_or_clamped_marker_times_without_allocating() {
        let mut output = [0; 4];
        let count = sample_frame_times(FrameSamplingStrategy::EvenIntervals { count: 3 }, 1_000, &[], &[], &mut output).expect("even samples");
        assert_eq!(count, 3);
        assert_eq!(&output[..count], [250, 500, 750]);

        let count = sample_frame_times(FrameSamplingStrategy::Markers, 1_000, &[0, 400, 2_000], &[], &mut output).expect("marker samples");
        assert_eq!(&output[..count], [0, 400, 1_000]);
        assert!(sample_frame_times(FrameSamplingStrategy::EvenIntervals { count: 3 }, 100, &[], &[], &mut output[..2]).is_err());
        assert!(sample_frame_times(FrameSamplingStrategy::ClipStarts, 1_000, &[], &[-1], &mut output).is_err());
    }

    #[test]
    fn excessive_grid_sizes_are_rejected() {
        assert!(GridLayout::new(0, 2, 0, 100, 100).is_err());
        assert!(GridLayout::new(100, 100, 0, 100, 100).is_err());
        assert!(GridLayout::new(1, 1, 0, MAX_CONTACT_SHEET_DIMENSION_PX + 1, 100).is_err());
    }
}
