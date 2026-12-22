# Daybook privacy

Draft. Have it checked before offering the app to other people.

**On your phone:** your journal, habits, subscriptions, card, profile photo and document list. Saved card numbers are encrypted with a key that stays on the phone. The database is not encrypted by the app. An app lock is on when your phone has a screen lock. The home screen widget shows steps, spending and your next item even when the app is locked.

**On our server (Vercel, with a Neon database in Singapore):** your email, a hashed password, and backups of your journal, including your card, profile photo and document names. Backups are not end-to-end encrypted.

**Sent to AI providers:** notes the on-phone rules cannot read, and voice recordings, go to Groq. If Groq fails, a note with no numbers or money words may go to Google Gemini.

**Documents:** files go from your phone straight to your own Google Drive. Daybook can see only the files it created. They never pass through our server.

**Payment notifications:** read only if you turn it on. Only the amount and payee are kept.

**Deleting:** Settings, Delete account removes your account and backups from the server. Files in Drive stay until you delete them.
