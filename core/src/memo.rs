//! Notes and checklists you write and keep, separate from the journal. They are never sent to an AI.

use rusqlite::{params, Connection, OptionalExtension};
use serde::{Deserialize, Serialize};

use crate::{Clock, Daybook, Result};

pub(crate) const SCHEMA: &str = "
CREATE TABLE IF NOT EXISTS memo(id INTEGER PRIMARY KEY, title TEXT NOT NULL, body TEXT NOT NULL, checklist INTEGER NOT NULL,
  items TEXT NOT NULL, color INTEGER NOT NULL, pinned INTEGER NOT NULL, archived INTEGER NOT NULL, trashed_at INTEGER,
  labels TEXT NOT NULL, images TEXT NOT NULL, remind_at INTEGER, created INTEGER NOT NULL, edited INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS memo_label(name TEXT PRIMARY KEY);
";

/// Notes in the trash are removed for good after this many seconds.
const TRASH: i64 = 7 * 86_400;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct MemoItem {
    pub text: String,
    pub done: bool,
    /// Sits under the item above it.
    pub indented: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct Memo {
    /// 0 for a note not yet saved.
    pub id: i64,
    pub title: String,
    pub body: String,
    /// Shows `items` with checkboxes instead of `body`.
    pub checklist: bool,
    pub items: Vec<MemoItem>,
    /// Position in the app's list of colours; 0 is none.
    pub color: i64,
    pub pinned: bool,
    pub archived: bool,
    pub trashed_at: Option<i64>,
    pub labels: Vec<String>,
    /// Documents holding the pictures.
    pub images: Vec<i64>,
    pub remind_at: Option<i64>,
    pub created: i64,
    pub edited: i64,
}

impl Memo {
    fn blank(&self) -> bool {
        self.title.trim().is_empty()
            && self.body.trim().is_empty()
            && self.images.is_empty()
            && self.items.iter().all(|i| i.text.trim().is_empty())
    }
}

/// Pinned first, then the most recently edited.
pub(crate) fn memos(db: &Connection) -> Result<Vec<Memo>> {
    let mut s = db.prepare(
        "SELECT id,title,body,checklist,items,color,pinned,archived,trashed_at,labels,images,remind_at,created,edited
         FROM memo ORDER BY pinned DESC, edited DESC, id DESC",
    )?;
    let out = s
        .query_map([], |r| {
            Ok(Memo {
                id: r.get(0)?,
                title: r.get(1)?,
                body: r.get(2)?,
                checklist: r.get(3)?,
                items: serde_json::from_str(&r.get::<_, String>(4)?).unwrap_or_default(),
                color: r.get(5)?,
                pinned: r.get(6)?,
                archived: r.get(7)?,
                trashed_at: r.get(8)?,
                labels: serde_json::from_str(&r.get::<_, String>(9)?).unwrap_or_default(),
                images: serde_json::from_str(&r.get::<_, String>(10)?).unwrap_or_default(),
                remind_at: r.get(11)?,
                created: r.get(12)?,
                edited: r.get(13)?,
            })
        })?
        .collect::<rusqlite::Result<_>>()?;
    Ok(out)
}

pub(crate) fn labels(db: &Connection) -> Result<Vec<String>> {
    let mut s = db.prepare("SELECT name FROM memo_label ORDER BY lower(name)")?;
    let out = s.query_map([], |r| r.get(0))?.collect::<rusqlite::Result<_>>()?;
    Ok(out)
}

pub(crate) fn put(db: &Connection, m: &Memo) -> Result<i64> {
    db.execute(
        "INSERT OR REPLACE INTO memo(id,title,body,checklist,items,color,pinned,archived,trashed_at,labels,images,remind_at,created,edited)
         VALUES(NULLIF(?1,0),?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14)",
        params![
            m.id, m.title, m.body, m.checklist, serde_json::to_string(&m.items)?, m.color, m.pinned, m.archived, m.trashed_at,
            serde_json::to_string(&m.labels)?, serde_json::to_string(&m.images)?, m.remind_at, m.created, m.edited
        ],
    )?;
    let id = if m.id == 0 { db.last_insert_rowid() } else { m.id };
    for label in &m.labels {
        db.execute("INSERT OR IGNORE INTO memo_label(name) VALUES(?1)", [label])?;
    }
    Ok(id)
}

/// Rewrites the labels of every note carrying `name`.
fn relabel(db: &Connection, name: &str, new: Option<&str>) -> Result<()> {
    for mut m in memos(db)?.into_iter().filter(|m| m.labels.iter().any(|l| l == name)) {
        m.labels.retain(|l| l != name && Some(l.as_str()) != new);
        m.labels.extend(new.map(String::from));
        put(db, &m)?;
    }
    Ok(())
}

#[uniffi::export]
impl Daybook {
    /// Creates (id 0) or updates a note and returns its id. A new note with nothing in it is not kept, and returns 0.
    /// Only a change to what it says moves it to the top; a new colour, pin or label does not.
    pub fn save_memo(&self, memo: Memo, clock: Clock) -> Result<i64> {
        let mut m = memo;
        let mut db = self.db.lock().unwrap();
        let tx = db.transaction()?;
        if m.id == 0 {
            if m.blank() {
                return Ok(0);
            }
            (m.created, m.edited) = (clock.now, clock.now);
        } else {
            let Some(old) = memos(&tx)?.into_iter().find(|o| o.id == m.id) else { return Ok(0) };
            let same = (&old.title, &old.body, old.checklist, &old.items, &old.images) == (&m.title, &m.body, m.checklist, &m.items, &m.images);
            (m.created, m.edited) = (old.created, if same { old.edited } else { clock.now });
        }
        let id = put(&tx, &m)?;
        tx.commit()?;
        Ok(id)
    }

    /// Removes a note for good.
    pub fn delete_memo(&self, id: i64) -> Result<()> {
        self.db.lock().unwrap().execute("DELETE FROM memo WHERE id=?1", [id])?;
        Ok(())
    }

    /// Removes notes that have been in the trash for a week. Returns the pictures they held.
    pub fn purge_memos(&self, clock: Clock) -> Result<Vec<i64>> {
        let db = self.db.lock().unwrap();
        let mut images = Vec::new();
        for m in memos(&db)?.into_iter().filter(|m| m.trashed_at.is_some_and(|t| clock.now - t >= TRASH)) {
            images.extend(m.images);
            db.execute("DELETE FROM memo WHERE id=?1", [m.id])?;
        }
        Ok(images)
    }

    pub fn add_memo_label(&self, name: String) -> Result<()> {
        if !name.trim().is_empty() {
            self.db.lock().unwrap().execute("INSERT OR IGNORE INTO memo_label(name) VALUES(?1)", [name.trim()])?;
        }
        Ok(())
    }

    /// Renaming to a label that exists merges the two.
    pub fn rename_memo_label(&self, name: String, new: String) -> Result<()> {
        let new = new.trim();
        if new.is_empty() || new == name {
            return Ok(());
        }
        let mut db = self.db.lock().unwrap();
        let tx = db.transaction()?;
        let known: Option<String> = tx.query_row("SELECT name FROM memo_label WHERE name=?1", [&name], |r| r.get(0)).optional()?;
        if known.is_some() {
            tx.execute("DELETE FROM memo_label WHERE name=?1", [&name])?;
            tx.execute("INSERT OR IGNORE INTO memo_label(name) VALUES(?1)", [new])?;
            relabel(&tx, &name, Some(new))?;
        }
        tx.commit()?;
        Ok(())
    }

    /// Takes the label off every note. The notes stay.
    pub fn delete_memo_label(&self, name: String) -> Result<()> {
        let mut db = self.db.lock().unwrap();
        let tx = db.transaction()?;
        tx.execute("DELETE FROM memo_label WHERE name=?1", [&name])?;
        relabel(&tx, &name, None)?;
        tx.commit()?;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const CLOCK: Clock = Clock { now: 1_797_917_400, offset: 19_800 };

    fn book() -> Daybook {
        Daybook::open(":memory:".into()).unwrap()
    }
    fn later(seconds: i64) -> Clock {
        Clock { now: CLOCK.now + seconds, ..CLOCK }
    }
    fn memo(title: &str) -> Memo {
        Memo {
            id: 0, title: title.into(), body: "".into(), checklist: false, items: vec![], color: 0, pinned: false, archived: false,
            trashed_at: None, labels: vec![], images: vec![], remind_at: None, created: 0, edited: 0,
        }
    }
    fn all(b: &Daybook) -> Vec<Memo> {
        b.life(CLOCK).unwrap().memos
    }

    #[test]
    fn only_new_words_move_a_note_up() {
        let b = book();
        assert_eq!(b.save_memo(memo("  "), CLOCK).unwrap(), 0);
        let first = b.save_memo(memo("First"), CLOCK).unwrap();
        b.save_memo(memo("Second"), later(10)).unwrap();
        let mut m = all(&b)[1].clone();
        assert_eq!(m.id, first);
        m.color = 3;
        b.save_memo(m.clone(), later(20)).unwrap();
        assert_eq!((all(&b)[1].color, all(&b)[1].edited), (3, CLOCK.now));
        m.body = "more".into();
        b.save_memo(m.clone(), later(30)).unwrap();
        assert_eq!((all(&b)[0].id, all(&b)[0].created), (first, CLOCK.now));
        // A note deleted elsewhere does not come back when an open editor saves.
        b.delete_memo(first).unwrap();
        assert_eq!(b.save_memo(m, later(40)).unwrap(), 0);
        assert_eq!(all(&b).len(), 1);
    }

    #[test]
    fn labels_can_be_renamed_merged_and_removed() {
        let b = book();
        b.save_memo(Memo { labels: vec!["Home".into(), "Work".into()], ..memo("a") }, CLOCK).unwrap();
        b.rename_memo_label("Home".into(), "Work".into()).unwrap();
        assert_eq!((all(&b)[0].labels.clone(), b.life(CLOCK).unwrap().memo_labels), (vec!["Work".to_string()], vec!["Work".to_string()]));
        b.delete_memo_label("Work".into()).unwrap();
        assert!(all(&b)[0].labels.is_empty() && b.life(CLOCK).unwrap().memo_labels.is_empty());
    }

    #[test]
    fn trash_empties_after_a_week() {
        let b = book();
        b.save_memo(Memo { trashed_at: Some(CLOCK.now), images: vec![7], ..memo("old") }, CLOCK).unwrap();
        assert!(b.purge_memos(later(TRASH - 1)).unwrap().is_empty());
        assert_eq!(b.purge_memos(later(TRASH)).unwrap(), vec![7]);
        assert!(all(&b).is_empty());
    }

    #[test]
    fn notes_survive_a_backup() {
        let a = book();
        let items = vec![MemoItem { text: "Milk".into(), done: true, indented: false }];
        a.save_memo(Memo { checklist: true, items, labels: vec!["Shop".into()], remind_at: Some(5), ..memo("List") }, CLOCK).unwrap();
        a.add_memo_label("Unused".into()).unwrap();
        let b = book();
        assert!(b.is_empty().unwrap());
        b.import_json(a.export_json().unwrap()).unwrap();
        assert_eq!(all(&a), all(&b));
        assert_eq!(b.life(CLOCK).unwrap().memo_labels, vec!["Shop", "Unused"]);
        assert!(!b.is_empty().unwrap());
        b.import_json(r#"{"version":1,"notes":[],"entries":[],"walks":[],"settings":[]}"#.into()).unwrap();
        assert!(all(&b).is_empty() && b.life(CLOCK).unwrap().memo_labels.is_empty());
    }
}
