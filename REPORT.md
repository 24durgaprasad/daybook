# Daybook: report (22 December 2026)

## Summary
Daybook today is a **single-user app that stores everything on one phone**. It has no accounts, server, sync or billing. That is fine for personal use, and not enough to sell as a SaaS.

## 1. Authentication

### Today
| Item | State |
|---|---|
| Sign up / sign in | None. There is no server to sign in to. |
| App lock (fingerprint or PIN) | Code added and installed, **but it did not appear** in my test. Treat it as not working. Not committed. |
| API keys | Typed by the user, encrypted with Android Keystore |
| Database and backup file | Not encrypted by the app |

### As a SaaS
- **Sign in:** Google sign-in first, phone OTP second. No passwords to store or reset.
- **Sessions:** short-lived token plus refresh token, kept encrypted on the phone. Sign out on all devices.
- **Data separation:** every row carries a user id, enforced by the server and the database.
- **App lock:** stays as a second layer on the phone.
- **Account controls:** export my data, delete my account.
- **AI keys:** move to the server. Customers should never need their own key, and our key must never be inside the app.
- **Limits:** per-user AI quota, so one user cannot use up the budget.

A managed auth service is better than writing our own. Which one is still to be decided.

## 2. Features

| Feature | Built | Checked on your phone | SaaS plan |
|---|---|---|---|
| Typed capture with offline rules | Yes | No (rules pass unit tests) | Free |
| Journal and Activity themes | Yes | Today screen only | Free |
| Money, Plan, Goals screens | Yes | No | Free |
| Reminders and daily summaries | Yes | No | Free |
| Search, backup and restore | Yes | No (backup passes unit tests) | Free |
| Voice notes | Yes | No | Pro |
| AI sorting | Yes | No (Groq request worked from the computer; Gemini returned 503) | Pro |
| Step counting | Yes | No | Free |
| Payment notification reading | Yes | No | Pro |
| Phone calendar (read only) | Yes | No | Free |
| Cloud sync and multiple devices | No | | Pro |
| Weekly and monthly reports | No | | Pro |
| Billing and plans | No | | Needed to charge |

## 3. Testing so far
**Passed**
- 14 Rust tests, and a build from a fresh copy of the repo (before the app lock was added).
- The app installs and opens on your phone. The Today screen renders in light and dark.

**Not done**
- A full walk-through as a user. I had only started it when we stopped.

## 4. Problems found by reading the code
Not yet reproduced on the phone.

| Priority | Problem |
|---|---|
| High | App lock does not appear |
| High | A text message from a friend such as "I paid Rs 500" could be logged as your expense |
| Medium | Deleting a walk entry does not remove its distance from the total |
| Medium | Only the current month is visible in Money and the calendar |
| Medium | A savings goal does not update by itself; progress is typed by hand |
| Low | Deleting a queued voice note leaves the audio file on the phone |

## 5. Before selling it
- Google Play limits who may use exact alarms and reviews notification reading closely.
- Financial data brings legal duties, including India's DPDP Act. Get this checked.
- Sign releases with a proper key instead of the debug key.
- Publish a privacy policy that names the AI providers.

## 6. Suggested order
1. Fix the app lock and the two High/Medium data bugs.
2. Finish the full user test.
3. Use it yourself for two weeks. This shows which features matter.
4. Then add accounts, a server and sync.
5. Then billing and the Play Store.

## Housekeeping
- A test copy (`com.daybook.app.test`) is still installed on your phone.
- The app lock changes and this report are not committed or pushed.
- Replace the Groq and Gemini keys you pasted in chat.
