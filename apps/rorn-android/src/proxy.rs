use rorn_engine::Session;
use serde_json::json;

use crate::{MobileError, edits};

pub(crate) fn generate(s: &mut Session, items: Vec<u64>, preset: &str) -> Result<serde_json::Value, MobileError> {
    Ok(edits::ex(s, "media.createProxies", json!({
        "items": items,
        "preset": preset,
        "attach": true,
        "wait": false,
    }))?)
}

pub(crate) fn toggle(s: &mut Session, enabled: bool) -> Result<bool, MobileError> {
    let result = edits::ex(s, "media.toggleProxies", json!({"enabled": enabled}))?;
    Ok(result.get("enabled").and_then(|v| v.as_bool()).unwrap_or(enabled))
}

pub(crate) fn detach(s: &mut Session, items: Vec<u64>) -> Result<(), MobileError> {
    edits::ex(s, "media.detachProxies", json!({"items": items}))?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn presets(s: &mut Session) -> Result<serde_json::Value, MobileError> {
    Ok(edits::ex(s, "media.proxyPresets", json!({}))?)
}

pub(crate) fn status(s: &mut Session) -> Result<serde_json::Value, MobileError> {
    Ok(edits::ex(s, "jobs.list", json!({}))?)
}

pub(crate) fn cleanup_cache(app_cache: &std::path::Path) -> Result<u64, MobileError> {
    let proxy_dir = app_cache.join("Proxies");
    let mut removed = 0u64;
    if proxy_dir.is_dir() {
        if let Ok(entries) = proxy_dir.read_dir() {
            for entry in entries.flatten() {
                let path = entry.path();
                if path.is_file() && std::fs::remove_file(&path).is_ok() {
                    removed = removed.saturating_add(1);
                }
            }
        }
    }
    Ok(removed)
}
