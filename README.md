# Daybook

One Android app for walking, work, money, schedule and goals. Type or speak; it files the note.
Kotlin + Jetpack Compose for the app, Rust for the logic (connected with UniFFI). Data lives on the phone and is backed up to your account.

It also has notes with checklists, colours, labels and reminders, optional photo check-ins for daily habits, and a wallet for cards kept as photos, PDFs or any other file.

Four looks to choose from. New phones start with Pockets.

## Build and install
Needs JDK 21, the Android SDK and NDK 27.1, Rust, and:

    rustup target add aarch64-linux-android x86_64-linux-android
    cargo install cargo-ndk
    cargo test
    ./gradlew assembleRelease
    adb install -r app/build/outputs/apk/release/app-release.apk

If the checkout path contains `!`, outputs go to `~/.cache/daybook-build/` instead.
Release builds are signed with your debug key unless `DAYBOOK_KEYSTORE`, `DAYBOOK_KEYSTORE_PASSWORD`
and `DAYBOOK_KEY_ALIAS` are set.

## First run
1. Create an account with an email, and a password of 8 or more characters.
2. In Settings, pick a look: Pockets, Activity, Journal or Cards.
3. Turn on step counting, payment notifications and the phone calendar as you like.
4. Add the home screen widget from Settings.
5. Exempt the app from battery optimisation so reminders and steps keep working.

Documents stay on the phone. Backing them up to Google Drive is optional and needs a Google Cloud OAuth client of type Android for `com.daybook.app` with your signing key's SHA-1,
the Drive API enabled and the `drive.file` scope.

## Server
`server/` is Rust (axum) on Vercel with Neon Postgres. Variables: `DATABASE_URL`, `GROQ_API_KEY`,
`GEMINI_API_KEY`, optional `DAILY_AI_LIMIT`. Test with `server/test.sh` (needs podman and jq); deploy with
`cd server && vercel deploy --prod`.

## Things to say
`spent 120 on tea` · `had lunch for 90` · `remind me to call the bank at 4` · `dentist friday 5pm` ·
`todo: renew passport` · `idea: an app for plants` · `fixed the login bug` · `walked 4 km` · `goal: save 50000`

Anything else goes to Groq, then Gemini. Notes mentioning money are never sent to Gemini.

See [privacy](docs/PRIVACY.md). Not built yet: password reset, local on-device model, git work log.
