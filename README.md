# Daybook

One Android app for walking, work, money, schedule and goals. Type or speak; it files the note.
Kotlin + Jetpack Compose for the app, Rust for the logic (connected with UniFFI). Data stays on the phone.

Light theme is a journal; dark theme is an activity dashboard.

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
Open Settings (gear in light theme's header, or on Summary in dark) and:
1. Paste a Groq key (and optionally Gemini). Keys are encrypted with Android Keystore and never committed.
2. Turn on step counting, payment notifications and the phone calendar as you like.
3. Exempt the app from battery optimisation so reminders and steps keep working.

## Things to say
`spent 120 on tea` · `had lunch for 90` · `remind me to call the bank at 4` · `dentist friday 5pm` ·
`fixed the login bug` · `walked 4 km` · `goal: save 50000`

Anything else goes to Groq, then Gemini. Notes mentioning money are never sent to Gemini.

## Not built yet
Local on-device model, and importing git commits into the work log.
