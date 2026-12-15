use thiserror::Error;

/// A validation or bounded-calculation failure in an editor model.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Error)]
pub enum EditorModelError {
    #[error("{0} is invalid")]
    Invalid(&'static str),
    #[error("{0} is outside supported bounds")]
    OutOfBounds(&'static str),
    #[error("{0} must be finite")]
    NonFinite(&'static str),
    #[error("integer calculation exceeded the supported range")]
    Overflow,
    #[error("output buffer needs {required} entries but has {provided}")]
    BufferTooSmall { required: usize, provided: usize },
}

pub type EditorResult<T> = Result<T, EditorModelError>;
