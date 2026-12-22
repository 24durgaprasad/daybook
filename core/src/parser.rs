//! Offline rules that turn a sentence into records without any network call.

use chrono::{Datelike, Duration, NaiveDate, NaiveDateTime, NaiveTime, Weekday};
use regex::Regex;
use std::sync::OnceLock;

#[derive(Debug, Clone, PartialEq)]
pub struct Item {
    pub kind: &'static str,
    pub title: String,
    /// Money in paise for expenses, rupees or percent target for goals, metres for walks.
    pub amount: i64,
    pub category: &'static str,
    pub due: Option<NaiveDateTime>,
}

impl Item {
    fn new(kind: &'static str, title: impl Into<String>) -> Self {
        Item { kind, title: title.into(), amount: 0, category: "", due: None }
    }
}

macro_rules! re {
    ($p:expr) => {{
        static R: OnceLock<Regex> = OnceLock::new();
        R.get_or_init(|| Regex::new($p).unwrap())
    }};
}

pub fn category_of(text: &str) -> &'static str {
    let t = text.to_lowercase();
    let has = |words: &[&str]| t.split(|c: char| !c.is_alphanumeric()).any(|w| words.contains(&w));
    const FAMILY: &[&str] = &["family", "mom", "mum", "mother", "dad", "father", "amma", "nanna", "parents", "wife", "husband", "brother", "sister", "kids", "son", "daughter"];
    // "for family" or "to dad" says who it was for, which beats what it was.
    let words: Vec<&str> = t.split(|c: char| !c.is_alphanumeric()).filter(|w| !w.is_empty()).collect();
    if words.windows(2).any(|w| matches!(w[0], "for" | "to") && FAMILY.contains(&w[1])) || words.first().is_some_and(|w| FAMILY.contains(w)) {
        return "family";
    }
    if has(&["tea", "coffee", "lunch", "dinner", "breakfast", "food", "snacks", "snack", "biryani", "juice", "swiggy", "zomato", "tiffin", "meals"]) {
        "food"
    } else if has(&["auto", "bus", "cab", "uber", "ola", "rapido", "metro", "petrol", "diesel", "fuel", "train", "travel", "parking"]) {
        "travel"
    } else if has(&["bill", "rent", "recharge", "electricity", "wifi", "internet", "emi", "subscription", "gas"]) {
        "bills"
    } else if has(&["shirt", "shoes", "clothes", "amazon", "flipkart", "shopping", "grocery", "groceries"]) {
        "shopping"
    } else if has(&["medicine", "doctor", "hospital", "pharmacy", "gym", "dentist"]) {
        "health"
    } else if has(FAMILY) {
        "family"
    } else {
        "other"
    }
}

fn number(s: &str) -> f64 {
    let s = s.replace(',', "").to_lowercase();
    match s.strip_suffix('k') {
        Some(n) => n.trim().parse::<f64>().unwrap_or(0.0) * 1000.0,
        None => s.parse().unwrap_or(0.0),
    }
}

fn capitalise(s: &str) -> String {
    let s = s.trim().trim_matches(|c| c == '.' || c == ',').trim();
    let mut c = s.chars();
    c.next().map(|f| f.to_uppercase().collect::<String>() + c.as_str()).unwrap_or_default()
}

/// Splits "spent 20 on tea and remind me to call mom" into two clauses.
pub fn clauses(text: &str) -> Vec<String> {
    let cut = re!(r"(?i)(?:[;\n]|\.\s+|,?\s+(?:and|then|also)\s+(?P<k>remind|spent|paid|walked|goal|finished|fixed|built|i\s+spent|i\s+paid)\b)");
    let mut out = Vec::new();
    let (mut last, mut carry) = (0, String::new());
    for m in cut.captures_iter(text) {
        let all = m.get(0).unwrap();
        out.push(format!("{carry}{}", &text[last..all.start()]));
        carry = m.name("k").map(|k| k.as_str().to_string()).unwrap_or_default();
        last = all.end();
    }
    out.push(format!("{carry}{}", &text[last..]));
    out.into_iter().map(|s| s.trim().to_string()).filter(|s| !s.is_empty()).collect()
}

fn weekday(s: &str) -> Option<Weekday> {
    s.parse::<Weekday>().ok()
}

/// Finds a date and time in the clause. Returns them with the words removed.
fn when(text: &str, now: NaiveDateTime) -> (Option<NaiveDateTime>, String) {
    let mut rest = text.to_string();
    let today = now.date();
    let mut date: Option<NaiveDate> = None;

    let rel = re!(r"(?i)\b(?:on\s+)?(today|tonight|tomorrow|day after tomorrow)\b");
    let day = re!(r"(?i)\b(?:on\s+|next\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b");
    let dm = re!(r"(?i)\b(?:on\s+)?(\d{1,2})(?:st|nd|rd|th)?\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\b");

    // "march 14" is read the same as "14 march".
    let month_first = re!(r"(?i)\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)(?:uary|ruary|ch|il|e|y|ust|tember|ober|ember)?\s+(\d{1,2})(?:st|nd|rd|th)?\b");
    rest = month_first.replace(&rest, "$2 $1").into_owned();

    if let Some(c) = rel.captures(&rest) {
        date = Some(match c[1].to_lowercase().as_str() {
            "tomorrow" => today + Duration::days(1),
            "day after tomorrow" => today + Duration::days(2),
            _ => today,
        });
        rest = rel.replace(&rest, "").into_owned();
    } else if let Some(c) = day.captures(&rest) {
        if let Some(w) = weekday(&c[1].to_lowercase()) {
            let ahead = (w.num_days_from_monday() + 7 - today.weekday().num_days_from_monday()) % 7;
            date = Some(today + Duration::days(if ahead == 0 { 7 } else { ahead as i64 }));
            rest = day.replace(&rest, "").into_owned();
        }
    } else if let Some(c) = dm.captures(&rest) {
        let month = ["jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"]
            .iter()
            .position(|m| m.eq_ignore_ascii_case(&c[2]))
            .unwrap() as u32
            + 1;
        let d: u32 = c[1].parse().unwrap_or(0);
        date = NaiveDate::from_ymd_opt(today.year(), month, d)
            .filter(|x| *x >= today)
            .or_else(|| NaiveDate::from_ymd_opt(today.year() + 1, month, d));
        if date.is_some() {
            rest = dm.replace(&rest, "").into_owned();
        }
    }

    let clock = re!(r"(?i)\b(?:at\s+(\d{1,2})(?:[:.](\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?|(\d{1,2})(?:[:.](\d{2}))?\s*(a\.?m\.?|p\.?m\.?))(?:\b|\s|$)");
    let mut time = None;
    if let Some(c) = clock.captures(&rest) {
        let g = |a: usize, b: usize| c.get(a).or_else(|| c.get(b)).map(|m| m.as_str().to_lowercase());
        let mut h: u32 = g(1, 4).and_then(|v| v.parse().ok()).unwrap_or(99);
        let min: u32 = g(2, 5).and_then(|v| v.parse().ok()).unwrap_or(0);
        match g(3, 6) {
            Some(x) if x.starts_with('p') && h < 12 => h += 12,
            Some(x) if x.starts_with('a') && h == 12 => h = 0,
            // Without am/pm, "at 4" means the afternoon.
            None if (1..=7).contains(&h) => h += 12,
            _ => {}
        }
        time = NaiveTime::from_hms_opt(h, min, 0);
        if time.is_some() {
            rest = clock.replace(&rest, " ").into_owned();
        }
    }

    let due = match (date, time) {
        (None, None) => None,
        (Some(d), t) => Some(d.and_time(t.unwrap_or_else(|| NaiveTime::from_hms_opt(9, 0, 0).unwrap()))),
        (None, Some(t)) => {
            let at = today.and_time(t);
            Some(if at <= now { at + Duration::days(1) } else { at })
        }
    };
    let rest = re!(r"\s+").replace_all(&rest, " ").trim().to_string();
    (due, rest)
}

/// Returns None when the rules are not confident, so the caller can ask the AI.
pub fn parse_clause(text: &str, now: NaiveDateTime) -> Option<Item> {
    let t = text.trim().trim_end_matches('.');

    if let Some(c) = re!(r"(?i)^(?:my\s+)?(?:goal|aim|target)\s*(?:is\s+(?:to\s+)?|[:\-]\s*)(.+)$").captures(t) {
        let title = capitalise(&c[1]);
        let amount = re!(r"(?i)\b(?:save|₹|rs\.?)\s*₹?\s*([\d,]+k?)").captures(&title).map(|m| number(&m[1]) as i64);
        let mut i = Item::new("goal", title);
        i.amount = amount.filter(|a| *a > 0).unwrap_or(100);
        return Some(i);
    }

    if let Some(c) = re!(r"(?i)\b(?:walked|walk(?:ed)? for|ran)\s+(\d+(?:\.\d+)?)\s*(km|kms|kilometers?|kilometres?|m|meters?|metres?)\b").captures(t) {
        let unit = c[2].to_lowercase();
        let v: f64 = c[1].parse().unwrap_or(0.0);
        let mut i = Item::new("walk", "Walk");
        i.amount = if unit.starts_with('k') { (v * 1000.0) as i64 } else { v as i64 };
        return Some(i);
    }

    if let Some(c) = re!(r"(?i)^(?:please\s+)?remind(?:\s+me)?(?:\s+to|\s+about)?\s+(.+)$").captures(t) {
        let (due, rest) = when(&c[1], now);
        let mut i = Item::new("event", capitalise(&rest));
        i.due = due.or_else(|| Some(now + Duration::hours(1)));
        return Some(i);
    }

    let money = r"(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d+)?k?)\s*(?:rupees|rs\.?|₹|bucks|/-)?";
    static SPENT: OnceLock<[Regex; 3]> = OnceLock::new();
    let spent = SPENT.get_or_init(|| {
        [
            // "spent 120 on tea"
            Regex::new(&format!(r"(?i)^(?:i\s+)?(?:spent|spend|paid|gave)\s+{money}(?:\s+(?:on|for|to)\s+(.+))?$")).unwrap(),
            // "bought shoes for 900"
            Regex::new(&format!(r"(?i)^(?:i\s+)?(?:bought|paid for|got)\s+(.+?)\s+(?:for|at)\s+{money}$")).unwrap(),
            // "₹90 auto"
            Regex::new(r"(?i)^(?:₹|rs\.?)\s*(\d[\d,]*(?:\.\d+)?k?)\s+(?:on\s+|for\s+)?(.+)$").unwrap(),
        ]
    });
    let expense = |amount: &str, what: &str| {
        let what = if what.trim().is_empty() { "Expense" } else { what };
        let mut i = Item::new("expense", capitalise(what));
        i.amount = (number(amount) * 100.0).round() as i64;
        i.category = category_of(what);
        i
    };
    if let Some(c) = spent[0].captures(t) {
        return Some(expense(&c[1], c.get(2).map_or("", |m| m.as_str())));
    }
    if let Some(c) = spent[1].captures(t) {
        return Some(expense(&c[2], &c[1]));
    }
    if let Some(c) = spent[2].captures(t) {
        return Some(expense(&c[1], &c[2]));
    }
    // "had tea for 20"
    if let Some(c) = re!(r"(?i)^(?:i\s+)?(?:had|ate|drank|took)\s+(.+?)\s+(?:for|of|at)\s+(?:₹|rs\.?)?\s*(\d[\d,]*)\s*(?:rupees|rs|bucks|/-)?$").captures(t) {
        return Some(expense(&c[2], &c[1]));
    }
    if let Some(c) = re!(r"(?i)^(?:(?:i\s+)?(?:got|received)\s+(?:₹|rs\.?)?\s*(\d[\d,.]*k?)\s*(?:rupees|rs)?(?:\s+(?:from|as)\s+(.+)|\s+(salary))?|(salary)(?:\s+(?:of|credited))?\s+(?:₹|rs\.?)?\s*(\d[\d,.]*k?))$").captures(t) {
        let amount = c.get(1).or(c.get(5)).map(|m| number(m.as_str())).unwrap_or(0.0);
        let from = c.get(2).or(c.get(3)).or(c.get(4)).map(|m| capitalise(m.as_str())).unwrap_or_else(|| "Money received".into());
        return Some(Item { kind: "income", title: from, amount: (amount * 100.0).round() as i64, category: "", due: None });
    }
    // "ravi return 2000": someone paying you back. "bus return 50" is still a ticket.
    if let Some(c) = re!(r"(?i)^([a-z .]{2,40}?)\s+(returned|return|gave back|paid back)\s+(?:me\s+)?(?:₹|rs\.?)?\s*(\d[\d,.]*k?)(?:\s*(?:rupees|rs))?$").captures(t) {
        if category_of(&c[1]) != "travel" {
            let amount = (number(&c[3]) * 100.0).round() as i64;
            return Some(Item { kind: "income", title: capitalise(&format!("{} {}", &c[1], &c[2])), amount, category: "", due: None });
        }
    }
    // "lunch 130": only for words we know are things people pay for.
    if let Some(c) = re!(r"(?i)^([a-z ]{2,30}?)\s+(?:₹|rs\.?)?\s*(\d[\d,]*)$").captures(t) {
        if category_of(&c[1]) != "other" {
            return Some(expense(&c[2], &c[1]));
        }
    }

    if let Some(c) = re!(r"(?i)^(\d[\d,]*)\s*(?:rupees|rs\.?|₹|bucks|/-)\s+(?:on\s+|for\s+)?(.+)$").captures(t) {
        return Some(expense(&c[1], &c[2]));
    }
    if let Some(c) = re!(r"(?i)^(\d[\d,]*)\s+(?:on\s+|for\s+)?([a-z ]{2,30})$").captures(t) {
        if category_of(&c[2]) != "other" {
            return Some(expense(&c[1], &c[2]));
        }
    }

    if let Some(c) = re!(r"(?i)^(?:(?:todo|to-do|task)\s*[:\-]\s*|(?:i\s+)?(?:need|have)\s+to\s+)(.+)$").captures(t) {
        let (due, rest) = when(&c[1], now);
        let mut i = Item::new(if due.is_some() { "event" } else { "task" }, capitalise(&rest));
        i.due = due;
        return Some(i);
    }
    if let Some(c) = re!(r"(?i)^(?:idea|note|thought)\s*[:\-]\s*(.+)$").captures(t) {
        return Some(Item::new("note", capitalise(&c[1])));
    }

    if let Some(c) = re!(r"(?i)^work\s*[:\-]\s*(.+)$").captures(t) {
        return Some(Item::new("work", capitalise(&c[1])));
    }
    if re!(r"(?i)^(?:i\s+)?(?:fixed|built|finished|completed|worked|shipped|deployed|reviewed|wrote|designed|tested|merged|implemented|debugged)\b").is_match(t) {
        let title = re!(r"(?i)^i\s+").replace(t, "");
        return Some(Item::new("work", capitalise(&title)));
    }

    // "dentist friday 5pm": a time or date with a short subject is an event.
    let (due, rest) = when(t, now);
    if due.is_some() && !rest.is_empty() && rest.split_whitespace().count() <= 8 {
        let mut i = Item::new("event", capitalise(&rest));
        i.due = due;
        return Some(i);
    }
    None
}

/// Reads a bank or UPI notification. Only money going out is recorded.
pub fn parse_payment(text: &str, sms: bool) -> Option<(i64, String)> {
    // Friends send texts too. Only a message that names an account or card counts as a bank's.
    if sms && !re!(r"(?i)\b(a/?c|acct?|account|card|upi ref|upi:|upi user)").is_match(text) {
        return None;
    }
    // Warnings such as "never share your OTP" say nothing about the payment.
    let text = re!(r"(?i)\b(?:do not|don't|never) (?:share|disclose)[^.\n]*").replace_all(text, "");
    let text = text.as_ref();
    let never = re!(r"(?i)\botp\b|\bfailed\b|\bdeclined\b|\bpending\b|\brefund|\brevers(?:ed|al)\b|\bnot (?:been )?debited\b|\b(?:paid|sent) you\b|\bto you\b|\bwill be (?:auto[- ]?)?(?:debited|deducted|paid|charged)\b|\brequest(?:ed|ing)? (?:money|payment|₹|rs|inr)");
    if never.is_match(text) {
        return None;
    }
    // A clear debit counts even if the message also mentions an offer or cashback.
    let clear = re!(r"(?i)\bdebited\b|\byou(?:'ve|’ve| have)? (?:paid|sent)\b|\b(?:paid|sent)\s*(?:₹|rs\b|rs\.|inr)|\bpaid to\b|\bpayment successful\b");
    let likely = re!(r"(?i)\b(?:paid|sent|spent|withdrawn|transferred|payment (?:of|to))\b");
    let other = re!(r"(?i)credited to your|\breceived\b|\brequest|\bdue\b|\bcashback\b|\boffers?\b|\bwill be\b");
    if !clear.is_match(text) && (!likely.is_match(text) || other.is_match(text)) {
        return None;
    }
    // Prefer the amount beside the verb over a balance or cashback. Some banks write "debited by 50.0".
    let amount = re!(r"(?i)\b(?:debited|paid|sent|spent|withdrawn)\s+(?:by|for|with|of)?\s*(?:₹|\brs\.?\s*:?|\binr\.?\s*:?)\s*([\d,]+(?:\.\d{1,2})?)").captures(text)
        .or_else(|| re!(r"(?i)\bdebited (?:by|for|with)\s*([\d,]+(?:\.\d{1,2})?)").captures(text))
        .or_else(|| re!(r"(?i)(?:₹|\brs\.?\s*:?|\binr\.?\s*:?)\s*([\d,]+(?:\.\d{1,2})?)\s*(?:has been |is |was )?(?:debited|paid|sent|spent|withdrawn)").captures(text))
        .or_else(|| re!(r"(?i)(?:₹|\brs\.?\s*:?|\binr\.?\s*:?)\s*([\d,]+(?:\.\d{1,2})?)").captures(text))?;
    let paise = (number(&amount[1]) * 100.0).round() as i64;
    let who = re!(r"(?i)\b(?:to|at)\s+([A-Za-z][A-Za-z0-9 &._'@-]{1,40}?)(?:\s+(?:on|via|using|ref|refno|upi|from|is|was|successful)\b|[.,;:(!\n]|$)")
        .captures_iter(text)
        .map(|c| c[1].trim().to_string())
        .find(|w| !w.contains('@') && !re!(r"(?i)^(?:your|block|report|a/?c|acct)\b").is_match(w))
        .or_else(|| re!(r"(?i);\s*([A-Za-z][A-Za-z0-9 &._'-]{1,30}?)\s+credited").captures(text).map(|c| c[1].trim().to_string()))
        .unwrap_or_else(|| UNKNOWN_PAYEE.into());
    (paise > 0).then_some((paise, who))
}

/// The title used when a message does not say who was paid.
pub const UNKNOWN_PAYEE: &str = "Payment";

#[cfg(test)]
mod tests {
    use super::*;

    fn now() -> NaiveDateTime {
        // A Tuesday, late morning.
        NaiveDate::from_ymd_opt(2026, 12, 22).unwrap().and_hms_opt(11, 0, 0).unwrap()
    }
    fn one(s: &str) -> Item {
        parse_clause(s, now()).unwrap_or_else(|| panic!("not parsed: {s}"))
    }

    #[test]
    fn expenses() {
        for (s, paise, cat) in [
            ("spent 120 on tea", 12000, "food"),
            ("I paid ₹90 for auto", 9000, "travel"),
            ("bought shoes for 1,500 rupees", 150000, "shopping"),
            ("lunch 130", 13000, "food"),
            ("₹2k rent", 200000, "bills"),
        ] {
            let i = one(s);
            assert_eq!((i.kind, i.amount, i.category), ("expense", paise, cat), "{s}");
        }
    }

    #[test]
    fn everyday_phrasings() {
        for (s, paise) in [("had tea for 20", 2000), ("Spend 200 rupees on auto.", 20000), ("had lunch for 90", 9000), ("20 rupees for tea", 2000), ("150 petrol", 15000)] {
            let i = one(s);
            assert_eq!((i.kind, i.amount), ("expense", paise), "{s}");
            assert!(!i.title.to_lowercase().starts_with("had"), "{s}: {}", i.title);
        }
    }

    #[test]
    fn brain_dump() {
        assert_eq!(one("todo: renew passport").kind, "task");
        assert_eq!(one("I need to call mom").title, "Call mom");
        assert_eq!(one("need to pay rent tomorrow").kind, "event");
        assert_eq!(one("idea: an app for plants").kind, "note");
    }

    #[test]
    fn reminders_and_events() {
        let i = one("remind me to call the bank at 4");
        assert_eq!((i.title.as_str(), i.due.unwrap().to_string()), ("Call the bank", "2026-12-22 16:00:00".into()));
        let i = one("dentist friday 5pm");
        assert_eq!((i.title.as_str(), i.due.unwrap().to_string()), ("Dentist", "2026-12-25 17:00:00".into()));
        for s in ["wedding 14 march", "wedding March 14", "wedding on 14th march"] {
            assert_eq!(one(s).due.unwrap().to_string(), "2027-03-14 09:00:00", "{s}");
        }
        let i = one("remind me tomorrow at 9am to pay rent");
        assert_eq!(i.due.unwrap().to_string(), "2026-12-23 09:00:00");
    }

    #[test]
    fn work_goals_walks() {
        assert_eq!(one("I fixed the login bug").title, "Fixed the login bug");
        assert_eq!(one("goal: save 50000").amount, 50000);
        assert_eq!(one("walked 4 km").amount, 4000);
    }

    #[test]
    fn splits_clauses_and_admits_doubt() {
        assert_eq!(clauses("spent 120 on tea and snacks, and remind me to call the bank at 4").len(), 2);
        assert!(parse_clause("the weather felt strange", now()).is_none());
    }

    #[test]
    fn payments() {
        let bank = "Rs.250.00 debited from A/c XX12 to SWIGGY on 22-12";
        assert_eq!(parse_payment(bank, true), Some((25000, "SWIGGY".into())));
        assert_eq!(parse_payment("You paid ₹40 to Ravi Stores", false), Some((4000, "Ravi Stores".into())));
        assert_eq!(parse_payment("₹500 received from Anil", false), None);
        assert_eq!(parse_payment("OTP for payment of Rs 900 is 1234", false), None);
        assert_eq!(parse_payment("Anil. I paid Rs 500 for the tickets", true), None);
        // Made-up messages in the shapes banks and UPI apps use.
        for (text, sms, paise, who) in [
            ("Dear UPI user A/C X0000 debited by 50.0 on date 22Dec26 trf to RAVI STORES Refno 000000. If not u? call 1800000000", true, 5000, "RAVI STORES"),
            ("Sent Rs.10.00\nFrom HDFC Bank A/C *0000\nTo RAVI STORES\nOn 22/12/26\nRef 000000", true, 1000, "RAVI STORES"),
            ("Sent Rs.75.00 from Kotak Bank AC X0000 to ravi@upi on 22-12-26.UPI Ref 000000.", true, 7500, "Payment"),
            ("ICICI Bank Acct XX000 debited for Rs 60.00 on 22-Dec-26; RAVI STORES credited. UPI:000000.", true, 6000, "RAVI STORES"),
            ("A/c *0000 Debited for Rs:90.00 on 22-12-2026 by Mob Bk. Avl Bal Rs:1000.00", true, 9000, "Payment"),
            ("INR 45.00 debited from A/c XX00. Never share your OTP with anyone.", true, 4500, "Payment"),
            ("Payment successful. ₹120 paid to Ravi Stores. You earned ₹5 cashback", false, 12000, "Ravi Stores"),
            ("You earned ₹5 cashback. You paid ₹120 to Ravi Stores", false, 12000, "Ravi Stores"),
        ] {
            assert_eq!(parse_payment(text, sms), Some((paise, who.into())), "{text}");
        }
        for text in [
            "Anil paid you ₹500", "Payment of ₹80 to Ravi Stores failed", "Get ₹50 cashback when you spend. Offer ends today",
            "Ravi has requested ₹300", "Rs 500 will be debited from A/c XX00 tomorrow", "123456 is the OTP for Rs 900 to be debited from A/c XX00",
            "A/c XX00 credited with Rs 500 received from ANIL", "Your bill of ₹900 is due",
        ] {
            assert_eq!(parse_payment(text, false), None, "{text}");
        }
    }
}
