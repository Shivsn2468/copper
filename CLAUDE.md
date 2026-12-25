# Copper (expense tracker) — rules
@docs/GUARDRAILS.md
@docs/MEMORY.md

- Read docs/PLAN.md only for the phase being worked on.
- Kotlin + Jetpack Compose + Material 3. Versions only from gradle/libs.versions.toml.
- minSdk 35, targetSdk 35 (Android 15).
- NEVER add the INTERNET permission or any networking library.
- Feature modules depend only on core modules, never on each other.
- Every new feature registers one FeatureEntry and can be switched off in Settings.
- Never log or store OTP messages, full account numbers or card numbers.
- No polling, no foreground services, no wakelocks. Work runs on events or the single daily job.
- Money is stored as Long paise, never Double.
- English only. All text lives in strings.xml; no translations for now.
- Months always run from the 1st to the last day of the month.
- The app lock is optional and off until switched on. Never add FLAG_SECURE: screenshots stay allowed.
- The owner is building an app for the first time. Keep docs/EXPLAINER.md current in plain English:
  every new file, module, library, decision and finished task goes in it before the session ends.
