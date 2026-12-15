use rorn_geom::Vec2;
use rorn_project::{ClipId, ParamValue};
use rorn_time::Tick;

use crate::interpolation::KeyframeCurve;
use crate::{MobileError, edits};
use crate::model;

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum KeyframeProperty {
    PositionX,
    PositionY,
    Scale,
    Rotation,
    Opacity,
    EffectIntensity,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct KeyframeInfo {
    pub time: i64,
    pub value: f64,
    pub curve: String,
}

fn param_mut(
    c: &mut rorn_project::TrackItem,
    property: KeyframeProperty,
) -> Result<&mut rorn_project::Param, MobileError> {
    match property {
        KeyframeProperty::PositionX | KeyframeProperty::PositionY | KeyframeProperty::Scale | KeyframeProperty::Rotation => {
            let effect = c.effects.iter_mut().find(|e| e.effect == "motion")
                .ok_or_else(|| MobileError::Command("This clip has no motion parameters.".into()))?;
            let id = match property {
                KeyframeProperty::PositionX | KeyframeProperty::PositionY => "position",
                KeyframeProperty::Scale => "scale",
                KeyframeProperty::Rotation => "rotation",
                _ => return Err(MobileError::Command("This property is not a motion property.".into())),
            };
            effect.param_mut(id).ok_or_else(|| MobileError::Command("This property is unavailable.".into()))
        }
        KeyframeProperty::Opacity => c.effects.iter_mut().find(|e| e.effect == "opacity")
            .and_then(|e| e.param_mut("opacity"))
            .ok_or_else(|| MobileError::Command("This clip has no opacity parameter.".into())),
        KeyframeProperty::EffectIntensity => {
            c.effects.iter_mut()
                .find_map(|e| e.param_mut("amount"))
                .ok_or_else(|| MobileError::Command("This clip has no effect intensity parameter.".into()))
        }
    }
}

fn value_for(property: KeyframeProperty, value: f64, current: &rorn_project::Param) -> ParamValue {
    match property {
        KeyframeProperty::PositionX => {
            let point = current.vec2_at(Tick(0));
            ParamValue::Vec2(Vec2::new(value, point.y))
        }
        KeyframeProperty::PositionY => {
            let point = current.vec2_at(Tick(0));
            ParamValue::Vec2(Vec2::new(point.x, value))
        }
        KeyframeProperty::Scale | KeyframeProperty::Rotation | KeyframeProperty::Opacity | KeyframeProperty::EffectIntensity =>
            ParamValue::Float(value),
    }
}

pub(crate) fn add(s: &mut rorn_engine::Session, clip: u64, property: KeyframeProperty, time: i64, value: f64, curve: KeyframeCurve) -> Result<(), MobileError> {
    let (_, seq) = model::sequence(s)?;
    let cid = model::shown_clip(seq, ClipId(clip));
    let found = model::find(seq, cid).ok_or_else(|| MobileError::Command("That clip is gone.".into()))?;
    let track = found.track;
    let clip_id = found.clip.id;
    s.edit_sequence("Add keyframe", |q, _, _| {
        let c = q.find_item_mut(clip_id).map(|x| x.1).ok_or_else(|| rorn_engine::EngineError::Other("clip gone".into()))?;
        let param = match param_mut(c, property) {
            Ok(param) => param,
            Err(error) => return Err(rorn_engine::EngineError::Other(error.to_string())),
        };
        let v = value_for(property, value, param);
        let mut key = rorn_project::Keyframe::new(Tick(time), v);
        key.interp = curve.project();
        match param.keyframes.binary_search_by_key(&Tick(time), |k| k.time) {
            Ok(i) => param.keyframes[i] = key,
            Err(i) => param.keyframes.insert(i, key),
        }
        let _ = track;
        Ok(())
    })?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn delete(s: &mut rorn_engine::Session, clip: u64, property: KeyframeProperty, time: i64) -> Result<(), MobileError> {
    let (_, seq) = model::sequence(s)?;
    let cid = model::shown_clip(seq, ClipId(clip));
    let found = model::find(seq, cid).ok_or_else(|| MobileError::Command("That clip is gone.".into()))?;
    let clip_id = found.clip.id;
    s.edit_sequence("Delete keyframe", |q, _, _| {
        let c = q.find_item_mut(clip_id).map(|x| x.1).ok_or_else(|| rorn_engine::EngineError::Other("clip gone".into()))?;
        let param = match param_mut(c, property) {
            Ok(param) => param,
            Err(error) => return Err(rorn_engine::EngineError::Other(error.to_string())),
        };
        if let Ok(i) = param.keyframes.binary_search_by_key(&Tick(time), |k| k.time) {
            param.keyframes.remove(i);
        }
        Ok(())
    })?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn set_curve(s: &mut rorn_engine::Session, clip: u64, property: KeyframeProperty, time: i64, curve: KeyframeCurve) -> Result<(), MobileError> {
    let (_, seq) = model::sequence(s)?;
    let cid = model::shown_clip(seq, ClipId(clip));
    let found = model::find(seq, cid).ok_or_else(|| MobileError::Command("That clip is gone.".into()))?;
    let clip_id = found.clip.id;
    s.edit_sequence("Set keyframe curve", |q, _, _| {
        let c = q.find_item_mut(clip_id).map(|x| x.1).ok_or_else(|| rorn_engine::EngineError::Other("clip gone".into()))?;
        let param = match param_mut(c, property) {
            Ok(param) => param,
            Err(error) => return Err(rorn_engine::EngineError::Other(error.to_string())),
        };
        if let Ok(i) = param.keyframes.binary_search_by_key(&Tick(time), |k| k.time) {
            param.keyframes[i].interp = curve.project();
        }
        Ok(())
    })?;
    edits::settle(s);
    Ok(())
}

pub(crate) fn evaluate(s: &rorn_engine::Session, clip: u64, property: KeyframeProperty, time: i64) -> Result<f64, MobileError> {
    let (_, seq) = model::sequence(s)?;
    let cid = model::shown_clip(seq, ClipId(clip));
    let found = model::find(seq, cid).ok_or_else(|| MobileError::Command("That clip is gone.".into()))?;
    let c = seq.find_item(found.clip.id).map(|x| x.1).ok_or_else(|| MobileError::Command("That clip is gone.".into()))?;
    let param = match property {
        KeyframeProperty::PositionX | KeyframeProperty::PositionY | KeyframeProperty::Scale | KeyframeProperty::Rotation => c.effects.iter().find(|e| e.effect == "motion").and_then(|e| {
            let id = match property { KeyframeProperty::PositionX | KeyframeProperty::PositionY => "position", KeyframeProperty::Scale => "scale", _ => "rotation" };
            e.param(id)
        }),
        KeyframeProperty::Opacity => c.effects.iter().find(|e| e.effect == "opacity").and_then(|e| e.param("opacity")),
        KeyframeProperty::EffectIntensity => c.effects.iter().find_map(|e| e.param("intensity").or_else(|| e.param("amount"))),
    }.ok_or_else(|| MobileError::Command("This property is unavailable.".into()))?;
    let value = param.value_at(Tick(time));
    match property {
        KeyframeProperty::PositionX => Ok(value.as_vec2().map(|v| v.x).unwrap_or(0.0)),
        KeyframeProperty::PositionY => Ok(value.as_vec2().map(|v| v.y).unwrap_or(0.0)),
        _ => Ok(value.as_f64().unwrap_or(0.0)),
    }
}
