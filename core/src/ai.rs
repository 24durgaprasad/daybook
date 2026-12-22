//! Reads the AI's reply. The server talks to the providers.

use chrono::NaiveDateTime;
use serde::Deserialize;
use serde_json::Value;

use crate::parser::{category_of, Item};

/// Finds the model's JSON inside either provider's response envelope.
pub fn reply_text(body: &str) -> Option<String> {
    fn walk(v: &Value) -> Option<String> {
        match v {
            Value::String(s) if s.contains("\"items\"") => Some(s.clone()),
            Value::Array(a) => a.iter().find_map(walk),
            Value::Object(o) => o.values().find_map(walk),
            _ => None,
        }
    }
    let v: Value = serde_json::from_str(body).ok()?;
    // Groq: only the answer, never the reasoning beside it.
    if let Some(s) = v.pointer("/choices/0/message/content").and_then(Value::as_str) {
        return Some(s.to_string());
    }
    // Gemini: the last matching text is the model's output, after any thoughts.
    match v.get("steps").and_then(Value::as_array) {
        Some(steps) => steps.iter().rev().find_map(walk),
        None => walk(&v),
    }
}

#[derive(Deserialize)]
struct Reply {
    items: Vec<Raw>,
}

#[derive(Deserialize)]
struct Raw {
    kind: String,
    title: String,
    amount: Option<f64>,
    when: Option<String>,
}

pub fn items(reply: &str) -> Option<Vec<Item>> {
    let json = &reply[reply.find('{')?..=reply.rfind('}')?];
    let parsed: Reply = serde_json::from_str(json).ok()?;
    let out: Vec<Item> = parsed
        .items
        .into_iter()
        .filter_map(|r| {
            let title = r.title.trim().to_string();
            if title.is_empty() {
                return None;
            }
            let amount = r.amount.unwrap_or(0.0).max(0.0);
            let kind = match r.kind.as_str() {
                "expense" if amount > 0.0 => "expense",
                "income" if amount > 0.0 => "income",
                "work" => "work",
                "task" => "task",
                "event" => "event",
                "goal" => "goal",
                "walk" if amount > 0.0 => "walk",
                _ => "note",
            };
            let due = r.when.and_then(|w| NaiveDateTime::parse_from_str(&w, "%Y-%m-%d %H:%M").ok());
            Some(Item {
                kind,
                category: if kind == "expense" { category_of(&title) } else { "" },
                amount: match kind {
                    "expense" | "income" => (amount * 100.0).round() as i64,
                    "walk" => (amount * 1000.0).round() as i64,
                    "goal" if amount > 0.0 => amount as i64,
                    "goal" => 100,
                    _ => 0,
                },
                due: if kind == "event" { due } else { None },
                title,
            })
        })
        .collect();
    (!out.is_empty()).then_some(out)
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn reads_both_envelopes() {
        let inner = r#"{"items":[{"kind":"expense","title":"Tea","amount":20,"when":null}]}"#;
        let groq = json!({"choices":[{"message":{"content": inner, "reasoning": "they want \"items\" {x}"}}]}).to_string();
        let gemini = json!({"steps":[{"type":"model_output","content":[{"type":"text","text": format!("```json\n{inner}\n```")}]}]}).to_string();
        for body in [groq, gemini] {
            let got = items(&reply_text(&body).unwrap()).unwrap();
            assert_eq!((got[0].kind, got[0].amount), ("expense", 2000));
        }
    }

    #[test]
    fn rejects_rubbish() {
        assert!(reply_text("{\"error\":\"rate limit\"}").is_none());
        assert!(items("no json here").is_none());
    }
}
