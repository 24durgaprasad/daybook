//! Habits, subscriptions, documents, the digital card and the weekly insight.

use chrono::{Datelike, Months, NaiveDate};
use rusqlite::{params, Connection, OptionalExtension};
use serde::{Deserialize, Serialize};

use crate::{entries, memo, parser, Category, Clock, Daybook, Entry, Result};

pub(crate) const SCHEMA: &str = "
CREATE TABLE IF NOT EXISTS habit(id INTEGER PRIMARY KEY, name TEXT NOT NULL, remind_minute INTEGER);
CREATE TABLE IF NOT EXISTS habit_day(habit_id INTEGER NOT NULL, day INTEGER NOT NULL, PRIMARY KEY(habit_id, day));
CREATE TABLE IF NOT EXISTS habit_post(habit_id INTEGER NOT NULL, day INTEGER NOT NULL, photo INTEGER, caption TEXT NOT NULL,
  status TEXT NOT NULL, at INTEGER NOT NULL, PRIMARY KEY(habit_id, day));
CREATE TABLE IF NOT EXISTS subscription(id INTEGER PRIMARY KEY, name TEXT NOT NULL, amount INTEGER NOT NULL,
  cycle TEXT NOT NULL, next_due INTEGER NOT NULL, anchor INTEGER NOT NULL, remind_days INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS document(id INTEGER PRIMARY KEY, name TEXT NOT NULL, mime TEXT NOT NULL, size INTEGER NOT NULL,
  added INTEGER NOT NULL, drive_id TEXT, path TEXT, entry_id INTEGER);
CREATE TABLE IF NOT EXISTS card(id INTEGER PRIMARY KEY, name TEXT NOT NULL, kind TEXT NOT NULL, holder TEXT NOT NULL,
  number TEXT NOT NULL, expiry TEXT NOT NULL, color INTEGER NOT NULL, front INTEGER, back INTEGER);
";

fn date(day: i64) -> NaiveDate {
    NaiveDate::default() + chrono::Duration::days(day)
}

fn day_of(date: NaiveDate) -> i64 {
    date.signed_duration_since(NaiveDate::default()).num_days()
}

/// The same day next month (or year). The 31st becomes the month's last day, then returns to 31.
fn next_due(day: i64, cycle: &str, anchor: u32) -> i64 {
    if cycle == "weekly" {
        return day + 7;
    }
    let months = if cycle == "yearly" { 12 } else { 1 };
    let moved = date(day).checked_add_months(Months::new(months)).unwrap_or_else(|| date(day));
    let exact = (28..=anchor).rev().find_map(|d| moved.with_day(d)).or_else(|| moved.with_day(anchor));
    day_of(exact.unwrap_or(moved))
}

fn monthly_share(amount: i64, cycle: &str) -> i64 {
    match cycle {
        "weekly" => amount * 52 / 12,
        "yearly" => amount / 12,
        _ => amount,
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, uniffi::Record)]
pub struct Habit {
    pub id: i64,
    pub name: String,
    /// Minutes after midnight, if a reminder is wanted.
    pub remind_minute: Option<i64>,
    pub done_today: bool,
    pub streak: u32,
    pub best: u32,
    /// Oldest first, ending today.
    pub week: Vec<bool>,
    /// Ticking it offers a photo, caption and status.
    pub photo: bool,
}

/// What was shared on one day of a habit. Every part is optional.
#[derive(Debug, Clone, Serialize, Deserialize, uniffi::Record)]
pub struct HabitPost {
    pub habit_id: i64,
    /// Local days since 1970; 0 when saving means today.
    pub day: i64,
    /// The document holding the photo.
    pub photo: Option<i64>,
    pub caption: String,
    pub status: String,
    pub at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, uniffi::Record)]
pub struct Subscription {
    pub id: i64,
    pub name: String,
    pub amount: i64,
    /// weekly, monthly or yearly
    pub cycle: String,
    /// Local days since 1970.
    pub next_due: i64,
    pub anchor: u32,
    pub remind_days: i64,
    /// Negative once the date has passed.
    pub days_left: i64,
    /// Noon on the due date, for showing it.
    pub due_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, uniffi::Record)]
pub struct Document {
    pub id: i64,
    pub name: String,
    pub mime: String,
    pub size: i64,
    pub added: i64,
    /// Set once the file is safely in Google Drive.
    pub drive_id: Option<String>,
    /// The waiting local copy, until it is uploaded.
    pub path: Option<String>,
    pub entry_id: Option<i64>,
}

/// A saved card such as an ID or insurance. The number arrives already encrypted by the phone.
#[derive(Debug, Clone, Serialize, Deserialize, uniffi::Record)]
pub struct Card {
    /// 0 for a card not yet saved.
    pub id: i64,
    pub name: String,
    pub kind: String,
    pub holder: String,
    pub number: String,
    pub expiry: String,
    pub color: i64,
    /// Documents holding the photos.
    pub front: Option<i64>,
    pub back: Option<i64>,
}

#[derive(Debug, Clone, Default, uniffi::Record)]
pub struct Profile {
    pub name: String,
    pub title: String,
    pub phone: String,
    pub email: String,
    pub website: String,
    pub social: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct QrCode {
    pub width: u32,
    pub dark: Vec<bool>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Insight {
    pub this_week: i64,
    pub last_week: i64,
    pub top_reason: String,
    pub top_total: i64,
    pub biggest_at: Option<i64>,
    pub biggest_total: i64,
}

/// Money in and out over any stretch of time.
#[derive(Debug, Clone, uniffi::Record)]
pub struct Ledger {
    pub spent: i64,
    pub received: i64,
    pub categories: Vec<Category>,
    /// Newest first.
    pub entries: Vec<Entry>,
}

/// Totals since the first entry, for the profile page.
#[derive(Debug, Clone, uniffi::Record)]
pub struct Stats {
    pub since: Option<i64>,
    pub active_days: u32,
    pub entries: u32,
    pub spent: i64,
    pub done: u32,
    pub best_streak: u32,
    pub walk_m: i64,
    pub best_steps: i64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct Life {
    pub habits: Vec<Habit>,
    pub subscriptions: Vec<Subscription>,
    pub monthly_commitments: i64,
    pub documents: Vec<Document>,
    pub cards: Vec<Card>,
    pub insight: Insight,
    /// Newest first.
    pub posts: Vec<HabitPost>,
    pub memos: Vec<memo::Memo>,
    pub memo_labels: Vec<String>,
}

fn streaks(days: &[i64], today: i64) -> (u32, u32) {
    let (mut best, mut run, mut last) = (0, 0, None);
    for &d in days {
        run = if last == Some(d - 1) { run + 1 } else { 1 };
        best = best.max(run);
        last = Some(d);
    }
    // A streak survives until a whole day is missed.
    let current = if last.is_some_and(|l| l >= today - 1) { run } else { 0 };
    (current, best)
}

pub(crate) fn habits(db: &Connection, today: i64) -> Result<Vec<Habit>> {
    let mut s = db.prepare("SELECT id,name,remind_minute,photo FROM habit ORDER BY id")?;
    let rows = s
        .query_map([], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?, r.get::<_, Option<i64>>(2)?, r.get::<_, bool>(3)?)))?
        .collect::<rusqlite::Result<Vec<_>>>()?;
    let mut out = Vec::new();
    for (id, name, remind_minute, photo) in rows {
        let mut d = db.prepare("SELECT day FROM habit_day WHERE habit_id=?1 ORDER BY day")?;
        let days = d.query_map([id], |r| r.get(0))?.collect::<rusqlite::Result<Vec<i64>>>()?;
        let (streak, best) = streaks(&days, today);
        let week = (today - 6..=today).map(|x| days.contains(&x)).collect();
        out.push(Habit { id, name, remind_minute, done_today: days.contains(&today), streak, best, week, photo });
    }
    Ok(out)
}

pub(crate) fn posts(db: &Connection) -> Result<Vec<HabitPost>> {
    let mut s = db.prepare("SELECT habit_id,day,photo,caption,status,at FROM habit_post ORDER BY day DESC,at DESC")?;
    let out = s
        .query_map([], |r| {
            Ok(HabitPost { habit_id: r.get(0)?, day: r.get(1)?, photo: r.get(2)?, caption: r.get(3)?, status: r.get(4)?, at: r.get(5)? })
        })?
        .collect::<rusqlite::Result<_>>()?;
    Ok(out)
}

pub(crate) fn put_post(db: &Connection, p: &HabitPost) -> Result<()> {
    db.execute(
        "INSERT OR REPLACE INTO habit_post(habit_id,day,photo,caption,status,at) VALUES(?1,?2,?3,?4,?5,?6)",
        params![p.habit_id, p.day, p.photo, p.caption.trim(), p.status.trim(), p.at],
    )?;
    Ok(())
}

pub(crate) fn subscriptions(db: &Connection, clock: Clock) -> Result<Vec<Subscription>> {
    let today = clock.day(clock.now);
    let mut s = db.prepare("SELECT id,name,amount,cycle,next_due,anchor,remind_days FROM subscription ORDER BY next_due,id")?;
    let out = s
        .query_map([], |r| {
            let next_due: i64 = r.get(4)?;
            Ok(Subscription {
                id: r.get(0)?,
                name: r.get(1)?,
                amount: r.get(2)?,
                cycle: r.get(3)?,
                next_due,
                anchor: r.get(5)?,
                remind_days: r.get(6)?,
                days_left: next_due - today,
                due_at: clock.day_start(next_due) + 43_200,
            })
        })?
        .collect::<rusqlite::Result<_>>()?;
    Ok(out)
}

pub(crate) fn cards(db: &Connection) -> Result<Vec<Card>> {
    let mut s = db.prepare("SELECT id,name,kind,holder,number,expiry,color,front,back FROM card ORDER BY id")?;
    let out = s
        .query_map([], |r| {
            Ok(Card {
                id: r.get(0)?,
                name: r.get(1)?,
                kind: r.get(2)?,
                holder: r.get(3)?,
                number: r.get(4)?,
                expiry: r.get(5)?,
                color: r.get(6)?,
                front: r.get(7)?,
                back: r.get(8)?,
            })
        })?
        .collect::<rusqlite::Result<_>>()?;
    Ok(out)
}

pub(crate) fn documents(db: &Connection) -> Result<Vec<Document>> {
    let mut s = db.prepare("SELECT id,name,mime,size,added,drive_id,path,entry_id FROM document ORDER BY added DESC,id DESC")?;
    let out = s
        .query_map([], |r| {
            Ok(Document {
                id: r.get(0)?,
                name: r.get(1)?,
                mime: r.get(2)?,
                size: r.get(3)?,
                added: r.get(4)?,
                drive_id: r.get(5)?,
                path: r.get(6)?,
                entry_id: r.get(7)?,
            })
        })?
        .collect::<rusqlite::Result<_>>()?;
    Ok(out)
}

fn insight(db: &Connection, clock: Clock) -> Result<Insight> {
    let today = clock.day(clock.now);
    let from = |d: i64| clock.day_start(d);
    let total = |a: i64, b: i64| -> rusqlite::Result<i64> {
        db.query_row(
            "SELECT COALESCE(SUM(amount),0) FROM entry WHERE kind='expense' AND at>=?1 AND at<?2",
            [a, b],
            |r| r.get(0),
        )
    };
    let (start, end) = (from(today - 6), from(today + 1));
    let top: Option<(String, i64)> = db
        .query_row(
            "SELECT title,SUM(amount) FROM entry WHERE kind='expense' AND at>=?1 AND at<?2
             GROUP BY lower(title) ORDER BY 2 DESC LIMIT 1",
            [start, end],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()?;
    let (mut biggest_at, mut biggest_total) = (None, 0);
    for d in today - 6..=today {
        let t = total(from(d), from(d + 1))?;
        if t > biggest_total {
            (biggest_at, biggest_total) = (Some(from(d) + 43_200), t);
        }
    }
    let (top_reason, top_total) = top.unwrap_or_default();
    Ok(Insight {
        this_week: total(start, end)?,
        last_week: total(from(today - 13), start)?,
        top_reason,
        top_total,
        biggest_at,
        biggest_total,
    })
}

/// Escapes a value for a vCard line.
fn card_text(s: &str) -> String {
    s.trim().replace('\\', "\\\\").replace(';', "\\;").replace(',', "\\,").replace(['\r', '\n'], " ")
}

#[uniffi::export]
impl Daybook {
    pub fn life(&self, clock: Clock) -> Result<Life> {
        let db = self.db.lock().unwrap();
        let subscriptions = subscriptions(&db, clock)?;
        Ok(Life {
            habits: habits(&db, clock.day(clock.now))?,
            monthly_commitments: subscriptions.iter().map(|s| monthly_share(s.amount, &s.cycle)).sum(),
            subscriptions,
            documents: documents(&db)?,
            cards: cards(&db)?,
            insight: insight(&db, clock)?,
            posts: posts(&db)?,
            memos: memo::memos(&db)?,
            memo_labels: memo::labels(&db)?,
        })
    }

    /// Everything from `from` up to `to`: a day, a month or a year.
    pub fn ledger(&self, from: i64, to: i64) -> Result<Ledger> {
        let found = entries(
            &self.db.lock().unwrap(),
            "WHERE kind IN ('expense','income') AND at>=?1 AND at<?2 ORDER BY at DESC",
            [from, to],
        )?;
        let (mut spent, mut received) = (0, 0);
        let mut categories: Vec<Category> = Vec::new();
        for e in &found {
            if e.kind == "income" {
                received += e.amount;
                continue;
            }
            spent += e.amount;
            match categories.iter_mut().find(|c| c.name == e.category) {
                Some(c) => {
                    c.total += e.amount;
                    c.count += 1;
                }
                None => categories.push(Category { name: e.category.clone(), total: e.amount, count: 1 }),
            }
        }
        categories.sort_by(|a, b| b.total.cmp(&a.total));
        Ok(Ledger { spent, received, categories, entries: found })
    }

    pub fn stats(&self, clock: Clock) -> Result<Stats> {
        let db = self.db.lock().unwrap();
        let (since, active_days, entries, spent, done) = db.query_row(
            "SELECT MIN(at), COUNT(DISTINCT (at+?1)/86400), COUNT(*),
                    COALESCE(SUM(CASE WHEN kind='expense' THEN amount END),0),
                    COALESCE(SUM(kind='work' OR done),0) FROM entry",
            [clock.offset],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?)),
        )?;
        let stride = crate::setting_i64(&db, "stride_cm", 74)?;
        let (walk_m, best_steps) = db.query_row(
            "SELECT COALESCE(SUM(steps*?1/100+extra_m),0), COALESCE(MAX(steps),0) FROM walk",
            [stride],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )?;
        let best_streak = habits(&db, clock.day(clock.now))?.iter().map(|h| h.best).max().unwrap_or(0);
        Ok(Stats { since, active_days, entries, spent, done, best_streak, walk_m, best_steps })
    }

    /// Every event from `from` up to `to`, for showing one month of the calendar.
    pub fn events_between(&self, from: i64, to: i64) -> Result<Vec<Entry>> {
        entries(&self.db.lock().unwrap(), "WHERE kind='event' AND due>=?1 AND due<?2 ORDER BY due", [from, to])
    }

    /// An event picked by hand, on any date.
    pub fn add_event(&self, title: String, due: i64, clock: Clock) -> Result<()> {
        let title = title.trim();
        if !title.is_empty() {
            self.db.lock().unwrap().execute(
                "INSERT INTO entry(note_id,kind,title,at,due,source) VALUES(0,'event',?1,?2,?3,'typed')",
                params![title, clock.now, due],
            )?;
        }
        Ok(())
    }

    /// A to-do typed into the task list, kept exactly as written.
    pub fn add_task(&self, title: String, clock: Clock) -> Result<()> {
        let title = title.trim();
        if !title.is_empty() {
            self.db.lock().unwrap().execute(
                "INSERT INTO entry(note_id,kind,title,at,source) VALUES(0,'task',?1,?2,'typed')",
                params![title, clock.now],
            )?;
        }
        Ok(())
    }

    /// The plain form: amount, reason and date.
    pub fn add_expense(&self, paise: i64, reason: String, at: i64) -> Result<()> {
        self.add_money("expense".into(), paise, reason, at, String::new())
    }

    /// An expense or an income from the form. An empty category is worked out from the reason.
    pub fn add_money(&self, kind: String, paise: i64, reason: String, at: i64, category: String) -> Result<()> {
        let income = kind == "income";
        let reason = reason.trim();
        let title = match (reason.is_empty(), income) {
            (false, _) => reason,
            (true, true) => "Money received",
            (true, false) => "Expense",
        };
        let category = match (income, category.is_empty()) {
            (true, _) => "",
            (false, true) => parser::category_of(title),
            (false, false) => category.as_str(),
        };
        self.db.lock().unwrap().execute(
            "INSERT INTO entry(note_id,kind,title,amount,category,at,source) VALUES(0,?1,?2,?3,?4,?5,'typed')",
            params![if income { "income" } else { "expense" }, title, paise.max(0), category, at],
        )?;
        Ok(())
    }

    /// The amount that arrives every month, and optionally what is really left right now.
    pub fn set_money(&self, monthly: i64, left_now: Option<i64>, clock: Clock) -> Result<()> {
        let month_start = crate::month_start(clock);
        let db = self.db.lock().unwrap();
        let start = crate::setting_i64(&db, "money_start", 0)?;
        let old = crate::setting_i64(&db, "monthly_budget", 1_800_000)?;
        // Past months keep the amount they had, folded into what was carried over.
        let mut carry = 0;
        if start > 0 {
            carry = crate::setting_i64(&db, "money_carry", 0)?
                + old * (crate::months(start, clock) - 1)
                + crate::flow(&db, start, month_start)?;
        }
        if let Some(left) = left_now {
            carry = left - monthly - crate::flow(&db, month_start, i64::MAX)?;
        }
        for (key, value) in [("monthly_budget", monthly), ("money_carry", carry), ("money_start", month_start)] {
            db.execute("INSERT OR REPLACE INTO setting(key,value) VALUES(?1,?2)", params![key, value.to_string()])?;
        }
        Ok(())
    }

    /// Another payment towards an existing expense, such as topping up "buffer".
    pub fn add_more(&self, id: i64, paise: i64, note: String, at: i64) -> Result<()> {
        let db = self.db.lock().unwrap();
        let (root, title, category): (i64, String, String) = db.query_row(
            "SELECT r.id,r.title,r.category FROM entry e
             JOIN entry r ON r.id=CASE WHEN e.parent_id>0 THEN e.parent_id ELSE e.id END
             WHERE e.id=?1 AND e.kind='expense'",
            [id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )?;
        let base = title.split(" · ").next().unwrap_or(&title);
        let title = match note.trim() {
            "" => base.to_string(),
            note => format!("{base} · {note}"),
        };
        db.execute(
            "INSERT INTO entry(note_id,kind,title,amount,category,at,source,parent_id) VALUES(0,'expense',?1,?2,?3,?4,'typed',?5)",
            params![title, paise.max(0), category, at, root],
        )?;
        Ok(())
    }

    /// Every payment of the expense that `id` belongs to, oldest first.
    pub fn payments(&self, id: i64) -> Result<Vec<Entry>> {
        let db = self.db.lock().unwrap();
        let parent: i64 = db.query_row("SELECT parent_id FROM entry WHERE id=?1", [id], |r| r.get(0)).unwrap_or(0);
        entries(&db, "WHERE kind='expense' AND (id=?1 OR parent_id=?1) ORDER BY at,id", [if parent > 0 { parent } else { id }])
    }

    pub fn add_habit(&self, name: String, remind_minute: Option<i64>, photo: bool) -> Result<()> {
        if !name.trim().is_empty() {
            self.db
                .lock()
                .unwrap()
                .execute("INSERT INTO habit(name,remind_minute,photo) VALUES(?1,?2,?3)", params![name.trim(), remind_minute, photo])?;
        }
        Ok(())
    }

    /// Turns the daily photo on or off. Days already shared are kept.
    pub fn set_habit_photo(&self, id: i64, photo: bool) -> Result<()> {
        self.db.lock().unwrap().execute("UPDATE habit SET photo=?2 WHERE id=?1", params![id, photo])?;
        Ok(())
    }

    /// Shares a day. For today this also ticks the habit; an older day only has its words or photo changed.
    pub fn save_post(&self, post: HabitPost, clock: Clock) -> Result<()> {
        let mut db = self.db.lock().unwrap();
        let tx = db.transaction()?;
        let today = clock.day(clock.now);
        let mut p = post;
        if p.day == 0 {
            p.day = today;
        }
        let old: Option<i64> = tx
            .query_row("SELECT at FROM habit_post WHERE habit_id=?1 AND day=?2", [p.habit_id, p.day], |r| r.get(0))
            .optional()?;
        p.at = old.unwrap_or(clock.now);
        put_post(&tx, &p)?;
        if p.day == today {
            tx.execute("INSERT OR IGNORE INTO habit_day(habit_id,day) VALUES(?1,?2)", [p.habit_id, p.day])?;
        }
        tx.commit()?;
        Ok(())
    }

    /// Removes what was shared. The day stays ticked.
    pub fn delete_post(&self, habit_id: i64, day: i64) -> Result<()> {
        self.db.lock().unwrap().execute("DELETE FROM habit_post WHERE habit_id=?1 AND day=?2", [habit_id, day])?;
        Ok(())
    }

    /// Ticks or unticks today.
    pub fn toggle_habit(&self, id: i64, clock: Clock) -> Result<()> {
        let db = self.db.lock().unwrap();
        let day = clock.day(clock.now);
        if db.execute("DELETE FROM habit_day WHERE habit_id=?1 AND day=?2", [id, day])? == 0 {
            db.execute("INSERT INTO habit_day(habit_id,day) VALUES(?1,?2)", [id, day])?;
        }
        Ok(())
    }

    pub fn delete_habit(&self, id: i64) -> Result<()> {
        let db = self.db.lock().unwrap();
        db.execute("DELETE FROM habit_day WHERE habit_id=?1", [id])?;
        db.execute("DELETE FROM habit_post WHERE habit_id=?1", [id])?;
        db.execute("DELETE FROM habit WHERE id=?1", [id])?;
        Ok(())
    }

    /// Creates (id 0) or updates a recurring payment. `due_at` is any moment on the next due date.
    pub fn save_subscription(
        &self,
        id: i64,
        name: String,
        paise: i64,
        cycle: String,
        due_at: i64,
        remind_days: i64,
        clock: Clock,
    ) -> Result<()> {
        let db = self.db.lock().unwrap();
        let due = clock.day(due_at);
        // Editing other fields must not forget that this one is due on the 31st.
        let kept: Option<u32> = db
            .query_row("SELECT anchor FROM subscription WHERE id=?1 AND next_due=?2", [id, due], |r| r.get(0))
            .optional()?;
        let anchor = kept.unwrap_or_else(|| date(due).day());
        let values = params![id, name.trim(), paise.max(0), cycle, due, anchor, remind_days.clamp(0, 30)];
        db.execute(
            "INSERT INTO subscription(id,name,amount,cycle,next_due,anchor,remind_days)
             VALUES(NULLIF(?1,0),?2,?3,?4,?5,?6,?7)
             ON CONFLICT(id) DO UPDATE SET name=?2,amount=?3,cycle=?4,next_due=?5,anchor=?6,remind_days=?7",
            values,
        )?;
        Ok(())
    }

    /// Records the payment as an expense and moves to the next date.
    pub fn pay_subscription(&self, id: i64, clock: Clock) -> Result<()> {
        let mut db = self.db.lock().unwrap();
        let tx = db.transaction()?;
        let (name, amount, cycle, due, anchor): (String, i64, String, i64, u32) = tx.query_row(
            "SELECT name,amount,cycle,next_due,anchor FROM subscription WHERE id=?1",
            [id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?)),
        )?;
        tx.execute(
            "INSERT INTO entry(note_id,kind,title,amount,category,at,source) VALUES(0,'expense',?1,?2,'bills',?3,'subscription')",
            params![name, amount, clock.now],
        )?;
        tx.execute("UPDATE subscription SET next_due=?2 WHERE id=?1", [id, next_due(due, &cycle, anchor)])?;
        tx.commit()?;
        Ok(())
    }

    pub fn delete_subscription(&self, id: i64) -> Result<()> {
        self.db.lock().unwrap().execute("DELETE FROM subscription WHERE id=?1", [id])?;
        Ok(())
    }

    /// A file picked on the phone, waiting to go to Drive.
    pub fn add_document(&self, name: String, mime: String, size: i64, path: String, entry_id: Option<i64>, clock: Clock) -> Result<i64> {
        let db = self.db.lock().unwrap();
        db.execute(
            "INSERT INTO document(name,mime,size,added,path,entry_id) VALUES(?1,?2,?3,?4,?5,?6)",
            params![name, mime, size, clock.now, path, entry_id],
        )?;
        Ok(db.last_insert_rowid())
    }

    pub fn document_uploaded(&self, id: i64, drive_id: String) -> Result<()> {
        self.db
            .lock()
            .unwrap()
            .execute("UPDATE document SET drive_id=?2 WHERE id=?1", params![id, drive_id])?;
        Ok(())
    }

    pub fn delete_document(&self, id: i64) -> Result<()> {
        self.db.lock().unwrap().execute("DELETE FROM document WHERE id=?1", [id])?;
        Ok(())
    }

    pub fn save_card(&self, c: Card) -> Result<()> {
        if c.name.trim().is_empty() {
            return Ok(());
        }
        self.db.lock().unwrap().execute(
            "INSERT OR REPLACE INTO card(id,name,kind,holder,number,expiry,color,front,back)
             VALUES(NULLIF(?1,0),?2,?3,?4,?5,?6,?7,?8,?9)",
            params![c.id, c.name.trim(), c.kind, c.holder.trim(), c.number, c.expiry.trim(), c.color, c.front, c.back],
        )?;
        Ok(())
    }

    pub fn delete_card(&self, id: i64) -> Result<()> {
        self.db.lock().unwrap().execute("DELETE FROM card WHERE id=?1", [id])?;
        Ok(())
    }

    pub fn profile(&self) -> Result<Profile> {
        let get = |k: &str| -> Result<String> { Ok(self.setting(format!("profile_{k}"))?.unwrap_or_default()) };
        Ok(Profile {
            name: get("name")?,
            title: get("title")?,
            phone: get("phone")?,
            email: get("email")?,
            website: get("website")?,
            social: get("social")?,
        })
    }

    pub fn save_profile(&self, p: Profile) -> Result<()> {
        for (k, v) in [("name", p.name), ("title", p.title), ("phone", p.phone), ("email", p.email), ("website", p.website), ("social", p.social)] {
            self.set_setting(format!("profile_{k}"), v.trim().to_string())?;
        }
        Ok(())
    }

    /// The contact card a camera app can save. Empty until there is a name.
    pub fn vcard(&self) -> Result<String> {
        let p = self.profile()?;
        if p.name.is_empty() {
            return Ok(String::new());
        }
        let name = card_text(&p.name);
        let mut lines = vec!["BEGIN:VCARD".into(), "VERSION:3.0".into(), format!("N:{name};;;;"), format!("FN:{name}")];
        for (key, value) in [("TITLE", &p.title), ("TEL", &p.phone), ("EMAIL", &p.email), ("URL", &p.website), ("URL", &p.social)] {
            if !value.is_empty() {
                lines.push(format!("{key}:{}", card_text(value)));
            }
        }
        lines.push("END:VCARD".into());
        Ok(lines.join("\r\n"))
    }

    /// The card as a QR grid, or None if there is nothing to show or too much to fit.
    pub fn card_qr(&self) -> Result<Option<QrCode>> {
        let card = self.vcard()?;
        if card.is_empty() {
            return Ok(None);
        }
        Ok(qrcode::QrCode::with_error_correction_level(card.as_bytes(), qrcode::EcLevel::M).ok().map(|code| QrCode {
            width: code.width() as u32,
            dark: code.to_colors().into_iter().map(|c| c == qrcode::Color::Dark).collect(),
        }))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const CLOCK: Clock = Clock { now: 1_797_917_400, offset: 19_800 };
    fn book() -> Daybook {
        Daybook::open(":memory:".into()).unwrap()
    }
    fn later(days: i64) -> Clock {
        Clock { now: CLOCK.now + days * 86_400, ..CLOCK }
    }
    fn d(y: i32, m: u32, day: u32) -> i64 {
        day_of(NaiveDate::from_ymd_opt(y, m, day).unwrap())
    }

    #[test]
    fn month_end_dates_roll_over_and_come_back() {
        assert_eq!(next_due(d(2027, 1, 31), "monthly", 31), d(2027, 2, 28));
        assert_eq!(next_due(d(2027, 2, 28), "monthly", 31), d(2027, 3, 31));
        assert_eq!(next_due(d(2028, 2, 29), "yearly", 29), d(2029, 2, 28));
        assert_eq!(next_due(d(2026, 12, 30), "weekly", 30), d(2027, 1, 6));
    }

    #[test]
    fn a_streak_survives_today_and_breaks_after_a_missed_day() {
        let b = book();
        b.add_habit("Read".into(), None, false).unwrap();
        let id = b.life(CLOCK).unwrap().habits[0].id;
        for day in 0..3 {
            b.toggle_habit(id, later(day)).unwrap();
        }
        let h = |day| b.life(later(day)).unwrap().habits[0].clone();
        assert_eq!((h(2).streak, h(2).done_today), (3, true));
        assert_eq!((h(3).streak, h(3).done_today), (3, false));
        assert_eq!((h(4).streak, h(4).best), (0, 3));
    }

    #[test]
    fn sharing_a_day_ticks_it_and_survives_a_backup() {
        let b = book();
        b.add_habit("Run".into(), None, true).unwrap();
        let post = |day, caption: &str| HabitPost { habit_id: 1, day, photo: Some(4), caption: caption.into(), status: "Done".into(), at: 0 };
        b.save_post(post(0, "5 km"), CLOCK).unwrap();
        let life = b.life(CLOCK).unwrap();
        assert_eq!((life.habits[0].streak, life.posts[0].caption.as_str(), life.posts[0].at), (1, "5 km", CLOCK.now));
        // Editing yesterday's words later neither ticks today nor changes when it was shared.
        b.save_post(post(life.posts[0].day, "6 km"), later(1)).unwrap();
        let next = b.life(later(1)).unwrap();
        assert_eq!((next.habits[0].done_today, next.posts.len(), next.posts[0].caption.as_str(), next.posts[0].at), (false, 1, "6 km", CLOCK.now));
        let copy = book();
        copy.import_json(b.export_json().unwrap()).unwrap();
        let life = copy.life(CLOCK).unwrap();
        assert_eq!((life.habits[0].photo, life.posts[0].photo), (true, Some(4)));
        copy.delete_post(1, life.posts[0].day).unwrap();
        assert!(copy.life(CLOCK).unwrap().habits[0].done_today);
        b.delete_habit(1).unwrap();
        assert!(b.life(CLOCK).unwrap().posts.is_empty());
    }

    #[test]
    fn a_phone_with_the_older_database_keeps_its_habits() {
        let path = std::env::temp_dir().join(format!("daybook-old-{}.db", std::process::id()));
        let old = Connection::open(&path).unwrap();
        old.execute_batch(
            "CREATE TABLE habit(id INTEGER PRIMARY KEY, name TEXT NOT NULL, remind_minute INTEGER);
             INSERT INTO habit(name) VALUES('Read');",
        )
        .unwrap();
        drop(old);
        for _ in 0..2 {
            let life = Daybook::open(path.to_str().unwrap().into()).unwrap().life(CLOCK).unwrap();
            assert_eq!((life.habits[0].name.as_str(), life.habits[0].photo, life.memos.len()), ("Read", false, 0));
        }
        std::fs::remove_file(path).ok();
    }

    #[test]
    fn paying_a_subscription_records_it_and_moves_on() {
        let b = book();
        b.save_subscription(0, "Netflix".into(), 19900, "monthly".into(), CLOCK.now, 2, CLOCK).unwrap();
        b.save_subscription(0, "Domain".into(), 120000, "yearly".into(), later(40).now, 7, CLOCK).unwrap();
        let life = b.life(CLOCK).unwrap();
        assert_eq!((life.monthly_commitments, life.subscriptions[0].days_left), (29900, 0));
        b.pay_subscription(life.subscriptions[0].id, CLOCK).unwrap();
        assert_eq!(b.life(CLOCK).unwrap().subscriptions.iter().map(|s| s.days_left).collect::<Vec<_>>(), vec![31, 40]);
        assert_eq!(b.snapshot(CLOCK).unwrap().spent_today, 19900);
    }

    #[test]
    fn weekly_insight_compares_weeks() {
        let b = book();
        b.add_expense(5000, "Tea".into(), CLOCK.now).unwrap();
        b.add_expense(7000, "tea".into(), later(-1).now).unwrap();
        b.add_expense(9000, "Auto".into(), later(-1).now).unwrap();
        b.add_expense(3000, "Lunch".into(), later(-9).now).unwrap();
        let i = b.life(CLOCK).unwrap().insight;
        assert_eq!((i.this_week, i.last_week, i.top_total, i.biggest_total), (21000, 3000, 12000, 16000));
        assert_eq!(i.top_reason.to_lowercase(), "tea");
    }

    #[test]
    fn everything_new_survives_backup() {
        let a = book();
        a.add_habit("Read".into(), Some(1260), true).unwrap();
        a.toggle_habit(1, CLOCK).unwrap();
        a.save_subscription(0, "Gym".into(), 100000, "monthly".into(), CLOCK.now, 3, CLOCK).unwrap();
        a.add_document("bill.pdf".into(), "application/pdf".into(), 10, "/x".into(), None, CLOCK).unwrap();
        a.document_uploaded(1, "drive123".into()).unwrap();
        a.save_profile(Profile { name: "Asha".into(), ..Default::default() }).unwrap();
        let b = book();
        b.import_json(a.export_json().unwrap()).unwrap();
        let life = b.life(CLOCK).unwrap();
        assert_eq!((life.habits[0].streak, life.subscriptions.len(), life.documents[0].drive_id.as_deref()), (1, 1, Some("drive123")));
        assert_eq!(b.profile().unwrap().name, "Asha");
        assert!(!b.is_empty().unwrap());
        // A backup from the first version has none of these.
        b.import_json(r#"{"version":1,"notes":[],"entries":[],"walks":[],"settings":[]}"#.into()).unwrap();
        assert!(b.is_empty().unwrap() && b.life(CLOCK).unwrap().habits.is_empty());
    }

    #[test]
    fn events_can_be_added_months_ahead() {
        let b = book();
        b.add_event("Wedding".into(), later(120).now, CLOCK).unwrap();
        assert!(b.events_between(CLOCK.now, later(30).now).unwrap().is_empty());
        assert_eq!(b.events_between(later(110).now, later(130).now).unwrap()[0].title, "Wedding");
        assert_eq!(b.snapshot(CLOCK).unwrap().upcoming.len(), 1);
    }

    #[test]
    fn stats_add_up_over_all_time() {
        let b = book();
        assert_eq!(b.stats(CLOCK).unwrap().since, None);
        b.add_expense(5000, "Tea".into(), later(-40).now).unwrap();
        b.add_expense(2000, "Tea".into(), CLOCK.now).unwrap();
        b.capture("fixed the bug".into(), "typed".into(), CLOCK).unwrap();
        b.add_steps(1000, CLOCK).unwrap();
        let s = b.stats(CLOCK).unwrap();
        assert_eq!((s.active_days, s.entries, s.spent, s.done, s.walk_m, s.best_steps), (2, 3, 7000, 1, 740, 1000));
    }

    #[test]
    fn monthly_money_counts_what_comes_back_and_carries_over() {
        let b = book();
        assert_eq!(b.snapshot(CLOCK).unwrap().left, None);
        b.set_money(2_500_000, None, CLOCK).unwrap();
        b.capture("i spent 10k for family".into(), "typed".into(), CLOCK).unwrap();
        b.capture("received 2000 from Ravi".into(), "typed".into(), CLOCK).unwrap();
        let s = b.snapshot(CLOCK).unwrap();
        assert_eq!(s.left, Some(1_700_000));
        assert_eq!(s.categories.iter().find(|c| c.name == "family").unwrap().total, 1_000_000);
        assert_eq!(s.income[0].title, "Ravi");
        b.capture("ravi sharma return 2000".into(), "typed".into(), CLOCK).unwrap();
        b.capture("bus return 50".into(), "typed".into(), CLOCK).unwrap();
        let after = b.snapshot(CLOCK).unwrap();
        assert_eq!(after.income.len(), 2);
        // Turn them back so the sums below stay as they were.
        for e in after.income.iter().filter(|e| e.title != "Ravi") {
            b.delete_entry(e.id, CLOCK).unwrap();
        }
        for e in after.expenses.iter().filter(|e| e.title.starts_with("Bus")) {
            b.delete_entry(e.id, CLOCK).unwrap();
        }
        // Next month the leftover is still there, on top of the new amount.
        assert_eq!(b.snapshot(later(31)).unwrap().left, Some(4_200_000));
        // A raise applies from that month on, not to the months before it.
        b.set_money(3_000_000, None, later(31)).unwrap();
        assert_eq!(b.snapshot(later(31)).unwrap().left, Some(4_700_000));
        b.set_money(3_000_000, Some(100), later(31)).unwrap();
        assert_eq!(b.snapshot(later(31)).unwrap().left, Some(100));
    }

    #[test]
    fn an_expense_can_be_added_to() {
        let b = book();
        b.add_expense(500_000, "buffer".into(), CLOCK.now).unwrap();
        let first = b.payments(1).unwrap()[0].id;
        b.add_more(first, 150_000, "cable".into(), CLOCK.now + 60).unwrap();
        let all = b.payments(first).unwrap();
        b.add_more(all[1].id, 100, "".into(), CLOCK.now + 120).unwrap();
        let all = b.payments(all[1].id).unwrap();
        assert_eq!(all.iter().map(|e| e.amount).sum::<i64>(), 650_100);
        // Renaming one renames all, and notes stay.
        let mut e = all[0].clone();
        e.title = "Emergency".into();
        b.update_entry(e).unwrap();
        assert_eq!(b.payments(first).unwrap()[1].title, "Emergency · cable");
        // Losing the first payment keeps the rest together, also through a backup.
        b.delete_entry(first, CLOCK).unwrap();
        let copy = book();
        copy.import_json(b.export_json().unwrap()).unwrap();
        assert_eq!(copy.payments(all[1].id).unwrap().len(), 2);
    }

    #[test]
    fn any_stretch_of_past_money_can_be_read() {
        let b = book();
        b.add_expense(100, "tea".into(), later(-400).now).unwrap();
        b.add_expense(200, "tea".into(), later(-40).now).unwrap();
        b.add_expense(300, "rent".into(), CLOCK.now).unwrap();
        b.add_money("income".into(), 900, "Salary".into(), CLOCK.now, "".into()).unwrap();
        let day = b.ledger(later(-40).now, later(-39).now).unwrap();
        assert_eq!((day.spent, day.entries.len()), (200, 1));
        let all = b.ledger(0, later(1).now).unwrap();
        assert_eq!((all.spent, all.received, all.categories[0].name.as_str()), (600, 900, "bills"));
    }

    #[test]
    fn saved_cards_survive_a_backup() {
        let b = book();
        let mut c = Card { id: 0, name: "Aadhaar card".into(), kind: "Identity".into(), holder: "A".into(),
            number: "sealed".into(), expiry: "".into(), color: 1, front: None, back: None };
        b.save_card(c.clone()).unwrap();
        c.id = b.life(CLOCK).unwrap().cards[0].id;
        c.name = "Aadhaar".into();
        b.save_card(c.clone()).unwrap();
        let copy = book();
        assert!(copy.is_empty().unwrap());
        copy.import_json(b.export_json().unwrap()).unwrap();
        let cards = copy.life(CLOCK).unwrap().cards;
        assert_eq!((cards.len(), cards[0].name.as_str(), cards[0].number.as_str()), (1, "Aadhaar", "sealed"));
        assert!(!copy.is_empty().unwrap());
        copy.delete_card(c.id).unwrap();
        assert!(copy.life(CLOCK).unwrap().cards.is_empty());
    }

    #[test]
    fn the_card_escapes_and_fits_a_qr() {
        let b = book();
        assert!(b.card_qr().unwrap().is_none());
        b.save_profile(Profile { name: "Rao; Asha".into(), phone: "+91 90000 00000".into(), ..Default::default() }).unwrap();
        assert!(b.vcard().unwrap().contains("FN:Rao\\; Asha\r\n"));
        let qr = b.card_qr().unwrap().unwrap();
        assert_eq!(qr.dark.len(), (qr.width * qr.width) as usize);
    }
}

/// Lets the app keep categories right when a note is turned into an expense by hand.
#[uniffi::export]
pub fn category_for(title: String) -> String {
    parser::category_of(&title).to_string()
}
