# Daybook v2: complete implementation plan (22 December 2026)

## 1. Where we are
| Item | State |
|---|---|
| App on your phone | Old version: two themes, keys typed into the app |
| Server | Live at https://daybook-server.vercel.app (health check passes) |
| Database | Neon Postgres, free plan |
| Accounts, cloud backup, Journal-only design | Written and builds. Not installed, tested on a phone or committed |
| App lock | Written, not confirmed working |

## 2. What we are building
| Feature | What you can do |
|---|---|
| Money | Add amount, reason and date in a form, or say it. Weekly insight: this week against last, top reason, biggest day |
| Streaks | Create any habit, mark it daily, see current and best streak |
| Brain dump | Throw anything in. An inbox turns each item into a task, expense, event or note later |
| Subscriptions | Recurring payments and EMIs, next due date, monthly total, reminder before renewal |
| Digital card | Your name, contacts and links as a QR code. Works offline |
| Documents | Attach bills, receipts and IDs. Stored in your own Google Drive |

Design: Journal, in light and dark.

| Tab | Contains |
|---|---|
| Today | Summary, habits to tick, timeline, inbox |
| Money | Spending, weekly insight, subscriptions |
| Plan | Calendar, work log |
| Me | Goals, streaks, documents, digital card |

## 3. What I need from you: Google Drive access
Do this in Google Cloud Console. It takes a client ID, **not** a password or secret.
1. Create a project called `Daybook`.
2. Enable the **Google Drive API**.
3. OAuth consent screen: External, and add your own Gmail as a test user.
4. Add the scope `drive.file` (the app sees only files it created).
5. Create credentials: OAuth client ID, type **Android**.
   - Package: `com.daybook.app`
   - SHA-1: `A6:AF:CC:85:F5:C9:07:65:7A:85:79:57:59:28:CF:5A:71:4A:DE:FE`
6. Send me the client ID.

The SHA-1 is your computer's debug key. Phase 6 makes a release key, which needs a second client with its SHA-1.

## 4. Design
```
Phone (Compose + Rust core + SQLite)
  |-- Daybook server: sign-in, backup, AI
  |-- Google Drive: document files, straight from the phone
```
Files never pass through our server. It holds only the document's name and Drive id, inside the backup.

| New table | Fields |
|---|---|
| habit, habit_day | name, reminder time; one row per day done |
| subscription | name, amount, cycle, next due, remind days before, active |
| document | name, type, size, Drive id, local path until uploaded, linked expense |
| profile | name, title, phone, email, links |

Old backups must still restore: new parts of the backup are optional.

## 5. Phases
Each ends with tests, a check on your phone, and its own commit and push.

| Phase | Work | Done when |
|---|---|---|
| 0. Finish what is open | Point the app at the server, install, test sign-up, backup, restore and app lock. Remove the test copy | A backup restores on a clean install; lock appears |
| 1. Money | Add-expense form, date picker, weekly insight | Totals match the entries for two weeks of data |
| 2. Brain dump and streaks | Inbox, habits, reminders | A missed day resets the streak; an item converts from the inbox |
| 3. Subscriptions | List, due dates, monthly total, reminders | Month-end dates roll over correctly; reminder fires |
| 4. Digital card | Profile form, QR (vCard) | Another phone scans it and saves the contact |
| 5. Documents | Google sign-in, upload, list, open, delete, retry when offline | A receipt added offline appears in Drive later |
| 6. Release | "Me" tab polish, release key, full walk-through, privacy policy | You use it for a week with no blocker |

Phases 1 to 4 need nothing from you. Phase 5 waits for the client ID.

## 6. Risks
- Google keeps an app in "testing" limited to listed users. Public release needs a consent screen review.
- Deleting a document in the app deletes it from Drive, so it will ask first.
- The server has no password reset yet. It needs an email service before real customers.
- Free plans (Vercel, Neon, Groq, Gemini) have limits. Vercel's free plan is for non-commercial use.
- A friend's payment text is now ignored, but bank message formats vary; unclear ones may be missed.
- Replace the Groq and Gemini keys pasted in chat, then update them in Vercel.
