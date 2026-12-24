//! Daybook core: everything that decides what a note means and what is stored.

mod ai;
mod life;
mod memo;
mod parser;

use std::sync::Mutex;

use chrono::{DateTime, Datelike, NaiveDateTime};
use rusqlite::{params, Connection, OptionalExtension, Row};
use serde::{Deserialize, Serialize};

uniffi::setup_scaffolding!();

#[derive(Debug, thiserror::Error, uniffi::Error)]
#[uniffi(flat_error)]
pub enum CoreError {
    #[error("database: {0}")]
    Db(#[from] rusqlite::Error),
    #[error("backup file is not valid: {0}")]
    Backup(#[from] serde_json::Error),
}

type Result<T> = std::result::Result<T, CoreError>;

/// The phone's clock: UTC epoch seconds and the current zone offset.
#[derive(Debug, Clone, Copy, uniffi::Record)]
pub struct Clock {
    pub now: i64,
    pub offset: i32,
}

impl Clock {
    fn local(&self) -> NaiveDateTime {
        DateTime::from_timestamp(self.now + self.offset as i64, 0).unwrap_or_default().naive_utc()
    }
    fn epoch(&self, local: NaiveDateTime) -> i64 {
        local.and_utc().timestamp() - self.offset as i64
    }
    /// Days since 1970 in local time.
    fn day(&self, epoch: i64) -> i64 {
        (epoch + self.offset as i64).div_euclid(86_400)
    }
    fn day_start(&self, day: i64) -> i64 {
        day * 86_400 - self.offset as i64
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, uniffi::Record)]
pub struct Entry {
    pub id: i64,
    pub note_id: i64,
    /// expense, income, work, event, goal, task or note
    pub kind: String,
    pub title: String,
    pub amount: i64,
    pub category: String,
    pub at: i64,
    pub due: Option<i64>,
    pub done: bool,
    pub progress: i64,
    pub source: String,
    /// The first payment of an expense that was added to later; 0 otherwise.
    #[serde(default)]
    pub parent_id: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, uniffi::Record)]
pub struct Note {
    pub id: i64,
    pub text: String,
    pub audio: Option<String>,
    pub at: i64,
    pub source: String,
    /// new (waiting for AI), filed or review
    pub status: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Category {
    pub name: String,
    pub total: i64,
    pub count: u32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Snapshot {
    pub steps: i64,
    pub walk_m: i64,
    pub walk_goal_m: i64,
    pub spent_today: i64,
    pub daily_budget: i64,
    pub spent_month: i64,
    pub monthly_budget: i64,
    pub tasks_done: u32,
    pub tasks_total: u32,
    pub streak: u32,
    /// Last seven days, oldest first.
    pub week_spend: Vec<i64>,
    pub week_walk_m: Vec<i64>,
    /// Running total for each day of this month so far.
    pub month_trend: Vec<i64>,
    pub categories: Vec<Category>,
    /// This month's money plus what was left before it, once the monthly amount is set.
    pub left: Option<i64>,
    /// Money received this month.
    pub income: Vec<Entry>,
    pub timeline: Vec<Entry>,
    pub upcoming: Vec<Entry>,
    pub expenses: Vec<Entry>,
    pub work: Vec<Entry>,
    pub goals: Vec<Entry>,
    pub pending: Vec<Note>,
    /// Open tasks, plus the ones added today.
    pub tasks: Vec<Entry>,
    /// Loose thoughts waiting to be sorted.
    pub inbox: Vec<Entry>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Captured {
    pub note_id: i64,
    pub filed: u32,
    pub needs_ai: bool,
}

#[derive(Serialize, Deserialize)]
struct Backup {
    version: u32,
    notes: Vec<Note>,
    entries: Vec<Entry>,
    walks: Vec<(i64, i64, i64)>,
    settings: Vec<(String, String)>,
    #[serde(default)]
    habits: Vec<(i64, String, Option<i64>)>,
    #[serde(default)]
    habit_days: Vec<(i64, i64)>,
    #[serde(default)]
    subscriptions: Vec<life::Subscription>,
    #[serde(default)]
    documents: Vec<life::Document>,
    #[serde(default)]
    cards: Vec<life::Card>,
    /// Habits that ask for a photo.
    #[serde(default)]
    photo_habits: Vec<i64>,
    #[serde(default)]
    posts: Vec<life::HabitPost>,
    #[serde(default)]
    memos: Vec<memo::Memo>,
    #[serde(default)]
    memo_labels: Vec<String>,
}

const SCHEMA: &str = "
CREATE TABLE IF NOT EXISTS note(id INTEGER PRIMARY KEY, text TEXT NOT NULL, audio TEXT, at INTEGER NOT NULL,
  source TEXT NOT NULL, status TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS entry(id INTEGER PRIMARY KEY, note_id INTEGER NOT NULL, kind TEXT NOT NULL,
  title TEXT NOT NULL, amount INTEGER NOT NULL DEFAULT 0, category TEXT NOT NULL DEFAULT '', at INTEGER NOT NULL,
  due INTEGER, done INTEGER NOT NULL DEFAULT 0, progress INTEGER NOT NULL DEFAULT 0, source TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS walk(day INTEGER PRIMARY KEY, steps INTEGER NOT NULL DEFAULT 0, extra_m INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS setting(key TEXT PRIMARY KEY, value TEXT NOT NULL);
";

const ENTRY_COLS: &str = "id,note_id,kind,title,amount,category,at,due,done,progress,source,parent_id";

fn entry(r: &Row) -> rusqlite::Result<Entry> {
    Ok(Entry {
        id: r.get(0)?,
        note_id: r.get(1)?,
        kind: r.get(2)?,
        title: r.get(3)?,
        amount: r.get(4)?,
        category: r.get(5)?,
        at: r.get(6)?,
        due: r.get(7)?,
        done: r.get(8)?,
        progress: r.get(9)?,
        source: r.get(10)?,
        parent_id: r.get(11)?,
    })
}

fn note(r: &Row) -> rusqlite::Result<Note> {
    Ok(Note { id: r.get(0)?, text: r.get(1)?, audio: r.get(2)?, at: r.get(3)?, source: r.get(4)?, status: r.get(5)? })
}

/// Money in minus money out, for payments from `from` up to `to`.
fn flow(db: &Connection, from: i64, to: i64) -> Result<i64> {
    Ok(db.query_row(
        "SELECT COALESCE(SUM(CASE kind WHEN 'income' THEN amount ELSE -amount END),0) FROM entry
         WHERE kind IN ('income','expense') AND at>=?1 AND at<?2",
        [from, to],
        |r| r.get(0),
    )?)
}

/// Calendar months from the one starting at `start` to the current one, counting both.
fn months(start: i64, clock: Clock) -> i64 {
    let month = |epoch: i64| {
        let d = chrono::DateTime::from_timestamp(epoch + clock.offset as i64, 0).unwrap_or_default();
        d.year() as i64 * 12 + d.month0() as i64
    };
    (month(clock.now) - month(start) + 1).max(1)
}

/// What is left: each month adds the monthly amount, and leftovers carry over.
fn left(db: &Connection, month_start: i64, clock: Clock) -> Result<Option<i64>> {
    let monthly = setting_i64(db, "monthly_budget", 1_800_000)?;
    let mut start = setting_i64(db, "money_start", 0)?;
    if start == 0 {
        // An amount chosen before this existed starts counting from this month.
        if monthly == 1_800_000 {
            return Ok(None);
        }
        start = month_start;
        db.execute("INSERT OR REPLACE INTO setting(key,value) VALUES('money_start',?1)", [start.to_string()])?;
    }
    let carry = setting_i64(db, "money_carry", 0)?;
    Ok(Some(carry + monthly * months(start, clock) + flow(db, start, i64::MAX)?))
}

/// When the current month began, in local time.
fn month_start(clock: Clock) -> i64 {
    let today = chrono::DateTime::from_timestamp(clock.now + clock.offset as i64, 0).unwrap_or_default();
    clock.day_start(clock.day(clock.now) - today.day0() as i64)
}

fn entries(db: &Connection, tail: &str, p: impl rusqlite::Params) -> Result<Vec<Entry>> {
    let mut s = db.prepare(&format!("SELECT {ENTRY_COLS} FROM entry {tail}"))?;
    let out = s.query_map(p, entry)?.collect::<rusqlite::Result<Vec<_>>>()?;
    Ok(out)
}

fn setting_i64(db: &Connection, key: &str, default: i64) -> Result<i64> {
    let v: Option<String> = db.query_row("SELECT value FROM setting WHERE key=?1", [key], |r| r.get(0)).optional()?;
    Ok(v.and_then(|v| v.parse().ok()).unwrap_or(default))
}

fn file_items(db: &Connection, note_id: i64, items: &[parser::Item], clock: Clock, source: &str) -> Result<()> {
    for i in items {
        if i.kind == "walk" {
            db.execute(
                "INSERT INTO walk(day,extra_m) VALUES(?1,?2) ON CONFLICT(day) DO UPDATE SET extra_m=extra_m+?2",
                params![clock.day(clock.now), i.amount],
            )?;
        }
        // The app has no goals page, so a goal becomes a to-do rather than disappearing.
        let (kind, amount) = if i.kind == "goal" { ("task", 0) } else { (i.kind, i.amount) };
        db.execute(
            "INSERT INTO entry(note_id,kind,title,amount,category,at,due,source) VALUES(?1,?2,?3,?4,?5,?6,?7,?8)",
            params![note_id, kind, i.title, amount, i.category, clock.now, i.due.map(|d| clock.epoch(d)), source],
        )?;
    }
    Ok(())
}

#[derive(uniffi::Object)]
pub struct Daybook {
    db: Mutex<Connection>,
}

#[uniffi::export]
impl Daybook {
    /// Opens (or creates) the database. Use ":memory:" in tests.
    #[uniffi::constructor]
    pub fn open(path: String) -> Result<Self> {
        let db = Connection::open(path)?;
        db.execute_batch(SCHEMA)?;
        db.execute_batch(life::SCHEMA)?;
        db.execute_batch(memo::SCHEMA)?;
        let has_photo: i64 =
            db.query_row("SELECT COUNT(*) FROM pragma_table_info('habit') WHERE name='photo'", [], |r| r.get(0))?;
        if has_photo == 0 {
            db.execute_batch("ALTER TABLE habit ADD COLUMN photo INTEGER NOT NULL DEFAULT 0")?;
        }
        let has_parent: i64 =
            db.query_row("SELECT COUNT(*) FROM pragma_table_info('entry') WHERE name='parent_id'", [], |r| r.get(0))?;
        if has_parent == 0 {
            db.execute_batch("ALTER TABLE entry ADD COLUMN parent_id INTEGER NOT NULL DEFAULT 0")?;
        }
        // Expenses saved before the family category existed.
        let other: Vec<(i64, String)> = db
            .prepare("SELECT id,title FROM entry WHERE kind='expense' AND category='other'")?
            .query_map([], |r| Ok((r.get(0)?, r.get(1)?)))?
            .collect::<rusqlite::Result<_>>()?;
        for (id, title) in other {
            if parser::category_of(&title) == "family" {
                db.execute("UPDATE entry SET category='family' WHERE id=?1", [id])?;
            }
        }
        Ok(Daybook { db: Mutex::new(db) })
    }

    /// Saves the note first, then files whatever the offline rules understand.
    pub fn capture(&self, text: String, source: String, clock: Clock) -> Result<Captured> {
        let db = self.db.lock().unwrap();
        db.execute(
            "INSERT INTO note(text,at,source,status) VALUES(?1,?2,?3,'new')",
            params![text, clock.now, source],
        )?;
        let note_id = db.last_insert_rowid();
        Ok(self.try_rules(&db, note_id, &text, &source, clock)?)
    }

    /// A recording that still has to be transcribed.
    pub fn capture_audio(&self, path: String, clock: Clock) -> Result<i64> {
        let db = self.db.lock().unwrap();
        db.execute(
            "INSERT INTO note(text,audio,at,source,status) VALUES('',?1,?2,'voice','new')",
            params![path, clock.now],
        )?;
        Ok(db.last_insert_rowid())
    }

    pub fn transcribed(&self, note_id: i64, text: String, clock: Clock) -> Result<Captured> {
        let db = self.db.lock().unwrap();
        let at: i64 = db.query_row("SELECT at FROM note WHERE id=?1", [note_id], |r| r.get(0))?;
        db.execute("UPDATE note SET text=?2, audio=NULL WHERE id=?1", params![note_id, text])?;
        // Dates like "tomorrow" are relative to when the note was spoken.
        Ok(self.try_rules(&db, note_id, &text, "voice", Clock { now: at, ..clock })?)
    }

    /// Files the AI's answer. Returns false if the response could not be read.
    pub fn ai_response(&self, note_id: i64, body: String, clock: Clock) -> Result<bool> {
        let Some(items) = ai::reply_text(&body).and_then(|t| ai::items(&t)) else { return Ok(false) };
        let mut db = self.db.lock().unwrap();
        let tx = db.transaction()?;
        let found: Option<(i64, String)> = tx
            .query_row("SELECT at,source FROM note WHERE id=?1 AND status!='filed'", [note_id], |r| Ok((r.get(0)?, r.get(1)?)))
            .optional()?;
        if let Some((at, source)) = found {
            tx.execute("DELETE FROM entry WHERE note_id=?1", [note_id])?;
            file_items(&tx, note_id, &items, Clock { now: at, ..clock }, &source)?;
            tx.execute("UPDATE note SET status='filed' WHERE id=?1", [note_id])?;
        }
        tx.commit()?;
        Ok(true)
    }

    /// The AI could not help, so the person decides.
    pub fn needs_review(&self, note_id: i64) -> Result<()> {
        self.db.lock().unwrap().execute("UPDATE note SET status='review' WHERE id=?1", [note_id])?;
        Ok(())
    }

    /// File a note by hand as the chosen kind.
    pub fn file_as(&self, note_id: i64, kind: String, amount: i64, clock: Clock) -> Result<()> {
        let db = self.db.lock().unwrap();
        let (text, at, source): (String, i64, String) = db.query_row(
            "SELECT text,at,source FROM note WHERE id=?1",
            [note_id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )?;
        let title = if text.is_empty() { "Voice note".to_string() } else { text };
        db.execute(
            "INSERT INTO entry(note_id,kind,title,amount,category,at,due,source) VALUES(?1,?2,?3,?4,?5,?6,?7,?8)",
            params![
                note_id,
                kind,
                title,
                amount,
                if kind == "expense" { parser::category_of(&title) } else { "" },
                at,
                (kind == "event").then(|| clock.now + 3600),
                source
            ],
        )?;
        db.execute("UPDATE note SET status='filed' WHERE id=?1", [note_id])?;
        Ok(())
    }

    /// Records money going out from a bank or UPI notification. Returns the amount if new.
    pub fn payment(&self, text: String, sms: bool, clock: Clock) -> Result<Option<i64>> {
        let Some((paise, who)) = parser::parse_payment(&text, sms) else { return Ok(None) };
        let db = self.db.lock().unwrap();
        // Banks and UPI apps often both notify about one payment.
        let seen: Option<(i64, String)> = db
            .query_row(
                "SELECT id,title FROM entry WHERE source='payment' AND amount=?1 AND ABS(at-?2)<180",
                params![paise, clock.now],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()?;
        if let Some((id, title)) = seen {
            // The second message may be the one that names who was paid.
            if title == parser::UNKNOWN_PAYEE && who != title {
                db.execute("UPDATE entry SET title=?2, category=?3 WHERE id=?1", params![id, who, parser::category_of(&who)])?;
            }
            return Ok(None);
        }
        db.execute(
            "INSERT INTO entry(note_id,kind,title,amount,category,at,source) VALUES(0,'expense',?1,?2,?3,?4,'payment')",
            params![who, paise, parser::category_of(&who), clock.now],
        )?;
        Ok(Some(paise))
    }

    pub fn update_entry(&self, e: Entry) -> Result<()> {
        let db = self.db.lock().unwrap();
        let old: String = db.query_row("SELECT title FROM entry WHERE id=?1", [e.id], |r| r.get(0)).optional()?.unwrap_or_default();
        db.execute(
            "UPDATE entry SET title=?2,amount=?3,category=?4,due=?5,done=?6,progress=?7,kind=?8,at=?9 WHERE id=?1",
            params![e.id, e.title, e.amount, e.category, e.due, e.done, e.progress, e.kind, e.at],
        )?;
        if e.kind == "expense" {
            let root = if e.parent_id > 0 { e.parent_id } else { e.id };
            // Each payment keeps its own note after the shared name.
            let base = |t: &str| t.split(" · ").next().unwrap_or(t).to_string();
            let (from, to) = (base(&old), base(&e.title));
            db.execute(
                "UPDATE entry SET category=?3, title=CASE WHEN title=?4 OR substr(title,1,length(?4)+3)=?4||' · '
                 THEN ?5||substr(title,length(?4)+1) ELSE title END
                 WHERE (id=?1 OR parent_id=?1) AND id!=?2",
                params![root, e.id, e.category, from, to],
            )?;
        }
        Ok(())
    }

    pub fn delete_entry(&self, id: i64, clock: Clock) -> Result<()> {
        let mut db = self.db.lock().unwrap();
        let tx = db.transaction()?;
        let walk: Option<(i64, i64)> = tx
            .query_row("SELECT amount,at FROM entry WHERE id=?1 AND kind='walk'", [id], |r| Ok((r.get(0)?, r.get(1)?)))
            .optional()?;
        if let Some((metres, at)) = walk {
            tx.execute("UPDATE walk SET extra_m=MAX(extra_m-?2,0) WHERE day=?1", params![clock.day(at), metres])?;
        }
        // Deleting the first payment hands the others to the next oldest.
        let next: Option<i64> = tx
            .query_row("SELECT id FROM entry WHERE parent_id=?1 ORDER BY at,id LIMIT 1", [id], |r| r.get(0))
            .optional()?;
        if let Some(next) = next {
            tx.execute("UPDATE entry SET parent_id=?2 WHERE parent_id=?1", [id, next])?;
            tx.execute("UPDATE entry SET parent_id=0 WHERE id=?1", [next])?;
            tx.execute("UPDATE document SET entry_id=?2 WHERE entry_id=?1", [id, next])?;
        }
        tx.execute("DELETE FROM entry WHERE id=?1", [id])?;
        tx.commit()?;
        Ok(())
    }

    /// True on a fresh install, when a cloud backup can be restored without asking.
    pub fn is_empty(&self) -> Result<bool> {
        let n: i64 = self.db.lock().unwrap().query_row(
            "SELECT (SELECT COUNT(*) FROM note)+(SELECT COUNT(*) FROM entry)+(SELECT COUNT(*) FROM walk)
             +(SELECT COUNT(*) FROM habit)+(SELECT COUNT(*) FROM subscription)+(SELECT COUNT(*) FROM document)+(SELECT COUNT(*) FROM card)
             +(SELECT COUNT(*) FROM memo)+(SELECT COUNT(*) FROM memo_label)
             +(SELECT COUNT(*) FROM setting WHERE key LIKE 'profile_%' AND value!='')",
            [],
            |r| r.get(0),
        )?;
        Ok(n == 0)
    }

    pub fn delete_note(&self, id: i64) -> Result<()> {
        self.db.lock().unwrap().execute("DELETE FROM note WHERE id=?1", [id])?;
        Ok(())
    }

    pub fn search(&self, query: String) -> Result<Vec<Entry>> {
        let like = format!("%{}%", query.trim());
        entries(
            &self.db.lock().unwrap(),
            "WHERE title LIKE ?1 OR category LIKE ?1 ORDER BY at DESC LIMIT 100",
            [like],
        )
    }

    /// Adds newly counted steps to today.
    pub fn add_steps(&self, steps: i64, clock: Clock) -> Result<()> {
        self.db.lock().unwrap().execute(
            "INSERT INTO walk(day,steps) VALUES(?1,?2) ON CONFLICT(day) DO UPDATE SET steps=steps+?2",
            params![clock.day(clock.now), steps.max(0)],
        )?;
        Ok(())
    }

    pub fn set_setting(&self, key: String, value: String) -> Result<()> {
        self.db.lock().unwrap().execute(
            "INSERT INTO setting(key,value) VALUES(?1,?2) ON CONFLICT(key) DO UPDATE SET value=?2",
            params![key, value],
        )?;
        Ok(())
    }

    pub fn setting(&self, key: String) -> Result<Option<String>> {
        Ok(self
            .db
            .lock()
            .unwrap()
            .query_row("SELECT value FROM setting WHERE key=?1", [key], |r| r.get(0))
            .optional()?)
    }

    pub fn snapshot(&self, clock: Clock) -> Result<Snapshot> {
        let db = self.db.lock().unwrap();
        let today = clock.day(clock.now);
        let start = clock.day_start(today);
        let local = clock.local();
        let month_day = local.day() as i64;
        let month_start = clock.day_start(today - month_day + 1);
        let stride_cm = setting_i64(&db, "stride_cm", 74)?;
        let walk_goal_m = setting_i64(&db, "walk_goal_m", 4000)?;

        let walk_of = |day: i64| -> Result<(i64, i64)> {
            let row: Option<(i64, i64)> = db
                .query_row("SELECT steps,extra_m FROM walk WHERE day=?1", [day], |r| Ok((r.get(0)?, r.get(1)?)))
                .optional()?;
            let (steps, extra) = row.unwrap_or((0, 0));
            Ok((steps, steps * stride_cm / 100 + extra))
        };
        let spent_between = |a: i64, b: i64| -> Result<i64> {
            Ok(db.query_row(
                "SELECT COALESCE(SUM(amount),0) FROM entry WHERE kind='expense' AND at>=?1 AND at<?2",
                [a, b],
                |r| r.get(0),
            )?)
        };

        let (steps, walk_m) = walk_of(today)?;
        let mut week_spend = Vec::new();
        let mut week_walk_m = Vec::new();
        for d in (today - 6)..=today {
            week_spend.push(spent_between(clock.day_start(d), clock.day_start(d + 1))?);
            week_walk_m.push(walk_of(d)?.1);
        }
        let mut month_trend = Vec::new();
        let mut running = 0;
        for d in (today - month_day + 1)..=today {
            running += spent_between(clock.day_start(d), clock.day_start(d + 1))?;
            month_trend.push(running);
        }
        // Days in a row that reached the walk goal; today counts once reached.
        let mut streak = 0;
        let mut d = if walk_m >= walk_goal_m { today } else { today - 1 };
        while streak < 3650 && walk_of(d)?.1 >= walk_goal_m && walk_goal_m > 0 {
            streak += 1;
            d -= 1;
        }

        let mut s = db.prepare(
            "SELECT category,SUM(amount),COUNT(*) FROM entry WHERE kind='expense' AND at>=?1 GROUP BY category ORDER BY 2 DESC",
        )?;
        let categories = s
            .query_map([month_start], |r| Ok(Category { name: r.get(0)?, total: r.get(1)?, count: r.get(2)? }))?
            .collect::<rusqlite::Result<Vec<_>>>()?;

        let (tasks_done, tasks_total): (u32, u32) = db.query_row(
            "SELECT COALESCE(SUM(kind='work' OR done),0), COUNT(*) FROM entry
             WHERE (kind='work' AND at>=?1 AND at<?2) OR (kind='event' AND due>=?1 AND due<?2)
               OR (kind='task' AND (done=0 OR at>=?1))",
            [start, start + 86_400],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )?;

        let mut p = db.prepare("SELECT id,text,audio,at,source,status FROM note WHERE status!='filed' ORDER BY at DESC")?;
        let pending = p.query_map([], note)?.collect::<rusqlite::Result<Vec<_>>>()?;

        Ok(Snapshot {
            steps,
            walk_m,
            walk_goal_m,
            spent_today: spent_between(start, start + 86_400)?,
            daily_budget: setting_i64(&db, "daily_budget", 60_000)?,
            spent_month: running,
            monthly_budget: setting_i64(&db, "monthly_budget", 1_800_000)?,
            tasks_done,
            tasks_total,
            streak,
            week_spend,
            week_walk_m,
            month_trend,
            categories,
            left: left(&db, month_start, clock)?,
            income: entries(&db, "WHERE kind='income' AND at>=?1 ORDER BY at DESC", [month_start])?,
            timeline: entries(&db, "WHERE at>=?1 AND kind!='goal' ORDER BY at", [start])?,
            upcoming: entries(&db, "WHERE kind='event' AND done=0 AND due>=?1 ORDER BY due LIMIT 50", [start])?,
            expenses: entries(&db, "WHERE kind='expense' AND at>=?1 ORDER BY at DESC", [month_start])?,
            work: entries(&db, "WHERE kind='work' ORDER BY at DESC LIMIT 100", [])?,
            goals: entries(&db, "WHERE kind='goal' ORDER BY at", [])?,
            pending,
            tasks: entries(&db, "WHERE kind='task' AND (done=0 OR at>=?1) ORDER BY done, at DESC", [start])?,
            inbox: entries(&db, "WHERE kind='note' ORDER BY at DESC LIMIT 100", [])?,
        })
    }

    /// Everything as JSON. API keys are not stored here, so they are never exported.
    pub fn export_json(&self) -> Result<String> {
        let db = self.db.lock().unwrap();
        let mut n = db.prepare("SELECT id,text,audio,at,source,status FROM note")?;
        let mut w = db.prepare("SELECT day,steps,extra_m FROM walk")?;
        let mut s = db.prepare("SELECT key,value FROM setting")?;
        let backup = Backup {
            version: 1,
            notes: n.query_map([], note)?.collect::<rusqlite::Result<_>>()?,
            entries: entries(&db, "", [])?,
            walks: w.query_map([], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))?.collect::<rusqlite::Result<_>>()?,
            settings: s.query_map([], |r| Ok((r.get(0)?, r.get(1)?)))?.collect::<rusqlite::Result<_>>()?,
            habits: db
                .prepare("SELECT id,name,remind_minute FROM habit")?
                .query_map([], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))?
                .collect::<rusqlite::Result<_>>()?,
            habit_days: db
                .prepare("SELECT habit_id,day FROM habit_day ORDER BY habit_id,day")?
                .query_map([], |r| Ok((r.get(0)?, r.get(1)?)))?
                .collect::<rusqlite::Result<_>>()?,
            // Fixed clock: values that depend on today are recalculated on reading.
            subscriptions: life::subscriptions(&db, Clock { now: 0, offset: 0 })?,
            documents: life::documents(&db)?,
            cards: life::cards(&db)?,
            photo_habits: db.prepare("SELECT id FROM habit WHERE photo")?.query_map([], |r| r.get(0))?.collect::<rusqlite::Result<_>>()?,
            posts: life::posts(&db)?,
            memos: memo::memos(&db)?,
            memo_labels: memo::labels(&db)?,
        };
        Ok(serde_json::to_string_pretty(&backup)?)
    }

    /// Replaces all data with the backup, or changes nothing if it is invalid.
    pub fn import_json(&self, json: String) -> Result<()> {
        let b: Backup = serde_json::from_str(&json)?;
        let mut db = self.db.lock().unwrap();
        let tx = db.transaction()?;
        tx.execute_batch("DELETE FROM note; DELETE FROM entry; DELETE FROM walk; DELETE FROM setting; DELETE FROM habit; DELETE FROM habit_day; DELETE FROM subscription; DELETE FROM document; DELETE FROM card; DELETE FROM habit_post; DELETE FROM memo; DELETE FROM memo_label;")?;
        for n in b.notes {
            tx.execute(
                "INSERT INTO note(id,text,audio,at,source,status) VALUES(?1,?2,?3,?4,?5,?6)",
                params![n.id, n.text, n.audio, n.at, n.source, n.status],
            )?;
        }
        for e in b.entries {
            tx.execute(
                &format!("INSERT INTO entry({ENTRY_COLS}) VALUES(?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12)"),
                params![e.id, e.note_id, e.kind, e.title, e.amount, e.category, e.at, e.due, e.done, e.progress, e.source, e.parent_id],
            )?;
        }
        for (day, steps, extra) in b.walks {
            tx.execute("INSERT INTO walk(day,steps,extra_m) VALUES(?1,?2,?3)", params![day, steps, extra])?;
        }
        for (k, v) in b.settings {
            tx.execute("INSERT INTO setting(key,value) VALUES(?1,?2)", params![k, v])?;
        }
        for (id, name, remind) in b.habits {
            tx.execute("INSERT INTO habit(id,name,remind_minute) VALUES(?1,?2,?3)", params![id, name, remind])?;
        }
        for (habit, day) in b.habit_days {
            tx.execute("INSERT INTO habit_day(habit_id,day) VALUES(?1,?2)", [habit, day])?;
        }
        for s in b.subscriptions {
            tx.execute(
                "INSERT INTO subscription(id,name,amount,cycle,next_due,anchor,remind_days) VALUES(?1,?2,?3,?4,?5,?6,?7)",
                params![s.id, s.name, s.amount, s.cycle, s.next_due, s.anchor, s.remind_days],
            )?;
        }
        for d in b.documents {
            tx.execute(
                "INSERT INTO document(id,name,mime,size,added,drive_id,path,entry_id) VALUES(?1,?2,?3,?4,?5,?6,?7,?8)",
                params![d.id, d.name, d.mime, d.size, d.added, d.drive_id, d.path, d.entry_id],
            )?;
        }
        for c in b.cards {
            tx.execute(
                "INSERT INTO card(id,name,kind,holder,number,expiry,color,front,back) VALUES(?1,?2,?3,?4,?5,?6,?7,?8,?9)",
                params![c.id, c.name, c.kind, c.holder, c.number, c.expiry, c.color, c.front, c.back],
            )?;
        }
        for id in b.photo_habits {
            tx.execute("UPDATE habit SET photo=1 WHERE id=?1", [id])?;
        }
        for p in &b.posts {
            life::put_post(&tx, p)?;
        }
        for m in &b.memos {
            memo::put(&tx, m)?;
        }
        for name in b.memo_labels {
            tx.execute("INSERT OR IGNORE INTO memo_label(name) VALUES(?1)", [name])?;
        }
        tx.commit()?;
        Ok(())
    }
}

impl Daybook {
    fn try_rules(&self, db: &Connection, note_id: i64, text: &str, source: &str, clock: Clock) -> Result<Captured> {
        let parts = parser::clauses(text);
        let items: Vec<_> = parts.iter().filter_map(|c| parser::parse_clause(c, clock.local())).collect();
        let complete = !parts.is_empty() && items.len() == parts.len();
        // Partly understood notes go to the AI whole, so nothing is filed twice.
        if complete {
            file_items(db, note_id, &items, clock, source)?;
            db.execute("UPDATE note SET status='filed' WHERE id=?1", [note_id])?;
        }
        Ok(Captured { note_id, filed: if complete { items.len() as u32 } else { 0 }, needs_ai: !complete })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    // 2026-12-22 11:00 IST
    const CLOCK: Clock = Clock { now: 1_797_917_400, offset: 19_800 };

    fn book() -> Daybook {
        Daybook::open(":memory:".into()).unwrap()
    }

    #[test]
    fn capture_shows_up_and_survives_reopening() {
        let path = std::env::temp_dir().join(format!("daybook-test-{}.db", std::process::id()));
        let p = path.to_str().unwrap().to_string();
        Daybook::open(p.clone()).unwrap().capture("spent 120 on tea".into(), "typed".into(), CLOCK).unwrap();
        let s = Daybook::open(p).unwrap().snapshot(CLOCK).unwrap();
        std::fs::remove_file(path).ok();
        assert_eq!((s.spent_today, s.spent_month, s.categories[0].name.as_str()), (12000, 12000, "food"));
    }

    #[test]
    fn unknown_notes_wait_for_ai_then_file_once() {
        let b = book();
        let c = b.capture("the client call went long".into(), "typed".into(), CLOCK).unwrap();
        assert!(c.needs_ai);
        let body = r#"{"choices":[{"message":{"content":"{\"items\":[{\"kind\":\"work\",\"title\":\"Client call\"}]}"}}]}"#;
        assert!(b.ai_response(c.note_id, body.into(), CLOCK).unwrap());
        assert!(b.ai_response(c.note_id, body.into(), CLOCK).unwrap());
        let s = b.snapshot(CLOCK).unwrap();
        assert_eq!((s.work.len(), s.pending.len()), (1, 0));
    }

    #[test]
    fn walks_steps_and_streak() {
        let b = book();
        b.add_steps(6000, CLOCK).unwrap();
        b.capture("walked 1 km".into(), "typed".into(), CLOCK).unwrap();
        let s = b.snapshot(CLOCK).unwrap();
        assert_eq!((s.steps, s.walk_m, s.streak), (6000, 5440, 1));
    }

    #[test]
    fn duplicate_payment_notifications_count_once() {
        let b = book();
        assert!(b.payment("Rs 250 debited to SWIGGY".into(), false, CLOCK).unwrap().is_some());
        assert!(b.payment("You paid ₹250 to Swiggy".into(), false, CLOCK).unwrap().is_none());
        assert!(b.payment("Rs 75 debited from A/c XX00".into(), true, CLOCK).unwrap().is_some());
        assert!(b.payment("You paid ₹75 to Ravi Stores".into(), false, CLOCK).unwrap().is_none());
        assert!(b.snapshot(CLOCK).unwrap().timeline.iter().any(|e| e.title == "Ravi Stores" && e.amount == 7500));
        assert_eq!(b.snapshot(CLOCK).unwrap().spent_today, 25000 + 7500);
    }

    #[test]
    fn backup_restores_and_bad_files_change_nothing() {
        let a = book();
        a.capture("goal: save 50000".into(), "typed".into(), CLOCK).unwrap();
        let json = a.export_json().unwrap();
        let b = book();
        b.import_json(json).unwrap();
        assert!(b.import_json("{broken".into()).is_err());
        assert_eq!(b.snapshot(CLOCK).unwrap().tasks.len(), 1);
    }

    #[test]
    fn deleting_a_walk_removes_its_distance() {
        let b = book();
        b.capture("walked 4 km".into(), "typed".into(), CLOCK).unwrap();
        let id = b.snapshot(CLOCK).unwrap().timeline[0].id;
        assert!(!b.is_empty().unwrap());
        b.delete_entry(id, CLOCK).unwrap();
        assert_eq!(b.snapshot(CLOCK).unwrap().walk_m, 0);
    }
}
