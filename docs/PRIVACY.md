# Daybook privacy

Draft. Have it checked before offering the app to other people.

**On your phone:** your journal, notes, habits, check-ins, subscriptions, card, profile photo and document list. Saved card numbers are encrypted with a key that stays on the phone. The database is not encrypted by the app. An app lock is on when your phone has a screen lock. The home screen widget shows steps, spending and your next item even when the app is locked.

**On our server (Vercel, with a Neon database in Singapore):** your email, a hashed password, and backups of your journal, including the text of your notes, check-in captions, your card, profile photo and document names. Backups are not end-to-end encrypted.

**Sent to AI providers:** notes the on-phone rules cannot read, and voice recordings, go to Groq. If Groq fails, a note with no numbers or money words may go to Google Gemini. This is about what you capture with "Say or type anything". What you write under Notes is never sent to an AI provider.

**Documents:** files, card scans, check-in photos and note pictures are saved on your phone, unencrypted, in storage other apps cannot read. They are not in the account backup and never pass through our server. If you connect Google Drive, copies go straight to your own Drive, where Daybook can see only the files it created.

**Payment notifications:** read only if you turn it on, and only from UPI, bank and SMS apps. The amount, payee and time are kept, plus which app it came from. The message itself is not.

**Deleting:** Settings, Delete account removes your account and backups from the server. Files in Drive stay until you delete them.
