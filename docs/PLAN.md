# Personal expense tracker app plan

December 2026

## Overview

The app is a private, fully offline Android app. It records every debit and credit from Kotak and Jupiter without you typing anything, sorts each one into a category, and lets you log cash from a home-screen widget in two taps. It is built in 12 phases, and each phase ends with a working app on your phone.

| Area | Decision |
| --- | --- |
| Device | An Android 15 phone; installed directly (sideloaded), not from the Play Store |
| Banks | Kotak Mahindra Bank and Jupiter, debit cards only, no credit cards |
| UPI apps | Not read since 25 December 2026 (D-093); their payments arrive as bank SMS |
| Capture methods | Bank SMS, Jupiter app notifications, cash widget, manual entry, bank statement import |
| Categorising | Fully offline: built-in rules plus rules learned from your corrections |
| Internet access | None: the app has no internet permission at all |
| Backup | Password-encrypted export file that you save wherever you like |
| Extra features | Budgets and alerts, subscriptions and bills, lend and borrow tracking |
| Development | Windows laptop with Android Studio and Claude Code; code on GitHub |

**Design principles**

- **Private by default.** Data never leaves the phone unless you export it yourself. The database is encrypted, and you can lock the app with your fingerprint or PIN if you want to.
- **Event-driven, not polling.** The app sleeps until Android tells it a bank SMS or payment notification has arrived, so it has no background service draining battery.
- **Every feature is a module.** Budgets, subscriptions, lending and each bank parser are separate pieces, so you can add, switch off or delete one without touching the rest.
- **You stay in charge.** Every captured entry can be edited, recategorised, split or ignored, and the app never deletes anything silently.

## Tech stack and architecture

The app is written in Kotlin with Jetpack Compose and split into small Gradle modules. All of them feed one capture pipeline and one encrypted database.

*Diagram: Every transaction flows through one pipeline into an encrypted database (app architecture · 5 ways in, 1 pipeline, 7 feature modules)*

Whatever the source, a transaction is parsed, checked for duplicates and categorised the same way, so a new bank or app only needs a new parser.

### Stack

| Layer | Choice | Why |
| --- | --- | --- |
| Language | Kotlin | Google’s main language for Android |
| UI | Jetpack Compose with Material 3 | Modern look that matches Android 15, less code |
| Database | Room with SQLCipher | Structured storage, encrypted on disk |
| Background work | SMS broadcast receiver, notification listener, WorkManager | Runs only when an event happens |
| Widget | Jetpack Glance | Home-screen widgets written like Compose screens |
| Charts | Vico | Charts built for Compose |
| Settings | DataStore | Small, safe key-value storage |
| Security | AndroidX Biometric, Android Keystore | Fingerprint or face lock; keys held in hardware |
| Dependency injection | Hilt | Keeps modules loosely connected |
| Tests | JUnit, with real anonymised SMS samples | Proves each parser reads every message format |
| Versions | targetSdk 35, minSdk 35 (both Android 15) | Only has to run on your phone |

### Module layout

```text
app/                     app shell, navigation, feature registry
core/model               Transaction, Category, Account, Rule
core/database            Room + SQLCipher, DAOs, migrations
core/designsystem        colours, type, icons, shared components
core/security            app lock, Keystore, encryption helpers
capture/pipeline         parse -> deduplicate -> categorise
capture/sms              SMS receiver, parsers/kotak, parsers/jupiter
capture/notifications    reads the Jupiter app's notifications
feature/home             feature/transactions     feature/insights
feature/budgets          feature/subscriptions    feature/lending
feature/backup           feature/widget
```

### Adding or removing a feature

- Each feature module exposes one `FeatureEntry`: its screens, its home-screen card, its settings and any background jobs. The app shell builds itself from the list of registered entries.
- **Switch a feature off:** flip its toggle in Settings. Its screens and jobs disappear, and its data is kept in case you turn it back on.
- **Remove a feature for good:** delete its line from the registry and `settings.gradle.kts`, then delete its folder.
- **Add a bank or UPI app:** add one parser file that implements `TransactionParser`, plus tests using sample messages. Nothing else changes.
- **One rule keeps this working:** a feature module may depend only on `core` modules, never on another feature.

## Security and privacy

The strongest protection is that the app cannot reach the internet. Everything else limits what someone could see if they got hold of your unlocked phone or a copy of the app’s files.

| Protection | How it works |
| --- | --- |
| No internet permission | The manifest declares no `INTERNET` permission, and a `tools:node="remove"` rule strips it if a library tries to add one. Android then blocks every network call. |
| Encrypted database | SQLCipher encrypts the database with AES-256. Its key is random, wrapped by a key in the Android Keystore, and never written down in plain form. |
| App lock (optional) | Off until you switch it on in Settings. When on, the app asks for your fingerprint or phone PIN when opened and after 1 minute in the background (you can change the delay). |
| Screen privacy | Screenshots stay allowed (your choice, 21 Dec 2026), so there is no `FLAG_SECURE`. A “hide amounts” switch shows ₹•••• until you tap. |
| No cloud copy | `allowBackup="false"` and data-extraction rules stop Android’s own cloud and device-transfer backup from copying the data. |
| Encrypted export | Backup files are encrypted with AES-256-GCM using a key derived from your backup password with Argon2id. Without the password the file is unreadable. |
| Minimum data read | Parsers act only on messages from known bank sender IDs and the Jupiter app's package. Messages containing “OTP” or similar are ignored and never stored. |
| Narrow permissions | `RECEIVE_SMS`, `READ_SMS` (one-time inbox import), notification access and `POST_NOTIFICATIONS`. No contacts, location, storage or accessibility access. |
| Signed releases | Release builds are shrunk with R8 and signed with your own key. Keep that key file and its password backed up, because updates need it. |

**What this does not protect against:** someone who knows your phone PIN and can use your unlocked phone, or malware with full control of the phone. Keep your phone updated and its screen lock strong.

## Battery strategy

The app should be close to invisible in Android’s battery stats. It runs no service of its own and does nothing while idle. It wakes for well under a second when a bank SMS or payment notification arrives, and once a day for reminders.

- **SMS:** a manifest-registered receiver for `SMS_RECEIVED`. Android starts the app only when a message arrives. The receiver checks the sender ID first and drops anything that isn’t from a bank.
- **Notifications:** the notification listener is bound by the system, not run by the app. Its first line checks the package name, so non-payment notifications cost almost nothing.
- **Quick hand-off:** parsing and saving run in a short coroutine. Nothing waits on a timer or keeps the phone awake.
- **One daily job:** a single WorkManager job, run once a day at about 9 in the morning (D-100), checks budgets, upcoming bills and lending reminders together.
- **Widget without polling:** the Glance widget has `updatePeriodMillis="0"` and refreshes only when a transaction is saved.
- **No network, no location, no sync:** these are the usual causes of battery drain, and the app has none of them.
- **Dark theme:** follows the system. Dark mode is there for comfort only.

**Check it in Phase 11:** run the app normally for 3 days, then look at *Settings → Battery → App usage*. Treat anything above 1% as a bug.

## UI design direction

The UI should answer “how much have I spent this month, and on what?” within one second of opening the app. It uses Material 3 with dynamic colour taken from your wallpaper, large readable amounts and one colour and icon per category.

**Visual rules**

- Amounts use Indian grouping (₹1,23,456) in a large, tabular-figure font so digits line up.
- Spending is shown in the normal text colour and credits in green with a “+”. Red is used only for warnings, such as a budget over its limit.
- Each category has a fixed colour and icon, used the same way in lists, charts and the widget.
- Light and dark themes are available, and every screen is checked in both.
- Touch targets are at least 48 dp, and the most-used actions sit within thumb reach at the bottom.

| Screen | What it shows |
| --- | --- |
| Home | This month’s spent and received, a category ring, budgets near their limit, bills due soon, the last 5 transactions |
| Transactions | A searchable list grouped by day, with filters for account, category, type and amount |
| Review inbox | Transactions the app could not categorise, each sorted with one tap |
| Transaction detail | Edit amount, category, note or date; split, ignore, or mark as a transfer between your own accounts |
| Insights | Month-by-month trend, category breakdown, top merchants, and this month compared with last |
| Budgets | Each category’s limit with a progress bar |
| Subscriptions and bills | Detected recurring payments and their next due dates |
| Lend and borrow | Who owes you, whom you owe, and the history with each person |
| Settings | Feature toggles, categories and rules, app lock, theme, backup and export |

**Cash widget:** a 4×2 home-screen widget shows today’s cash spending and 4 to 6 of your most-used category chips. Tapping a chip opens a small sheet over your home screen with a number pad already focused. You type the amount, tap save and you’re done. A “+” button opens the same sheet with every category, a note and the option to mark the entry as cash received. ATM withdrawals read from SMS add to your cash balance, so the widget can show how much cash you should have left.

## Phase-by-phase plan

The build runs in 12 phases grouped into 4 stages. Each phase ends with an app you install and use, so you get value from Phase 2 onward and can stop or reorder later phases at any point.

*Diagram: The app is usable every day from Phase 2; each later phase adds to it (build roadmap · 12 phases in 4 stages)*

Stages run in order. Within Money tools, Phases 6 to 9 can be built in any order or skipped.

### Phase 0 — Setup and skeleton

Goal: an empty but themed app opens on your phone from Android Studio.

- [ ] Install Android Studio on Windows (it includes the JDK and Android SDK) and Git
- [ ] On the phone: turn on Developer options, then USB debugging or Wireless debugging
- [ ] Ask Claude Code to create the multi-module project, version catalog and `CLAUDE.md`
- [ ] Create a GitHub repository and push the first commit, then add the tracking files, the /start and /wrap-up commands and a GitHub Actions build (see Working with Claude Code)
- [ ] Build the design system: colours, type scale, category colours and icons, light and dark themes

**Done when:** the app installs from Android Studio and shows an empty Home screen in both themes.

### Phase 1 — Core ledger and security

Goal: a secure, manual expense tracker you could already use every day.

- [ ] Data model: Transaction, Account, Category, Rule, Person
- [ ] Room database encrypted with SQLCipher, key wrapped by the Android Keystore
- [ ] Optional app lock with biometrics or PIN (off until switched on), no internet permission, cloud backup off
- [ ] Accounts: Kotak, Jupiter and Cash
- [ ] Default categories. Spending: Food and dining, Groceries, Transport, Fuel, Shopping, Bills and utilities, Recharge, Rent, Health, Entertainment, Travel, Education, Personal care, Gifts, EMI and loans, Fees, Investments, Other. Income: Salary, Refund, Cashback, Interest, Other income
- [ ] Add, edit and delete transactions; Transactions list; Home summary. Months run from the 1st to the last day of the month

**Done when:** you add 10 entries, close the app, and on reopening every entry is still there, and it asks for your fingerprint if you switched the lock on.

### Phase 2 — Cash widget

Goal: log a cash payment from the home screen in under 5 seconds.

- [ ] Glance widget showing today’s cash spend and your top category chips
- [ ] Quick-add sheet that opens over the home screen with the number pad focused
- [ ] Cash account balance: ATM withdrawals add to it, cash spending takes from it

**Done when:** chip, amount, save takes 3 taps and the Home screen updates at once.

### Phase 3 — Bank SMS capture

Goal: Kotak and Jupiter transactions appear automatically within seconds.

- [ ] Collect 20 to 30 real SMS per bank and mask account numbers and names. Cover card payments, UPI debits and credits, ATM withdrawals, NEFT and IMPS, refunds, salary, interest, reversals and failed payments
- [ ] Confirm each bank’s sender IDs from your own inbox. Jupiter accounts are held with a partner bank, so its SMS may come from that bank’s sender ID
- [ ] One parser per bank, with a unit test for every sample message
- [ ] SMS receiver plus a one-time inbox import of messages from the 1st of the current month
- [ ] “Unrecognised messages” screen listing bank SMS that failed to parse, so you can send samples to Claude Code

**Done when:** every sample passes its test and a real payment shows up in the app within 5 seconds.

### Phase 4 — Jupiter notifications and own transfers

*Reworded with the owner's agreement, 25 December 2026 (D-093). It used to read six payment apps.*

Goal: money received in Jupiter is noticed, and money moved from Kotak to Jupiter isn't counted as spending.

- [ ] Notification listener limited to the Jupiter app
- [ ] Read "Money Credited" and save it as money received in Jupiter
- [ ] Duplicate check: a notification posted twice, or a bank SMS for the same money, adds nothing
- [ ] Detect transfers from Kotak to Jupiter (same amount within 5 minutes) and exclude them from spending

**Done when:** a small Kotak-to-Jupiter transfer shows as a transfer, each side once, and doesn't change this month's spending.

### Phase 5 — Categorisation engine

Goal: most transactions sort themselves, and the app learns from every correction.

- [ ] Rule types: merchant name, UPI ID contains, keyword, amount range, account
- [ ] Priority order: your rules, then learned matches, then built-in rules, then the review inbox
- [ ] After you recategorise one, it asks “Always put Ramesh Kirana in Groceries?”
- [ ] Built-in rules for common Indian merchants such as Swiggy, Zomato, Blinkit, Zepto, Uber, Ola, Rapido, IRCTC, Amazon, Flipkart, Jio and Airtel
- [ ] Review inbox and bulk recategorise

**Done when:** after 2 weeks of corrections, at least 90% of new transactions land in the right category without help.

### Phase 6 — Insights and search

- [ ] Monthly trend chart, category breakdown, top merchants, this month compared with last
- [ ] Full-text search and filters
- [ ] CSV export of any filtered list

**Done when:** you can answer “How much did I spend on food in the last 3 months?” in 2 taps.

### Phase 7 — Budgets and alerts

- [ ] Monthly limit per category, with an optional overall limit
- [ ] Notifications at 80% and 100%, checked when a transaction is saved, not on a timer
- [ ] Optional rollover of unspent budget into the next month

**Done when:** a payment that pushes a budget past 80% triggers a notification at once.

### Phase 8 — Subscriptions and bills

- [ ] Detect recurring payments: same merchant, similar amount, a regular monthly or yearly gap, at least 2 occurrences
- [ ] You confirm or dismiss each detected subscription
- [ ] Manual bills such as rent, EMI, electricity and phone recharge
- [ ] Reminder a set number of days before each due date, from the daily job
- [ ] A bill is marked paid automatically when a matching transaction arrives

**Done when:** a confirmed subscription shows its next date and a reminder fires before it.

### Phase 9 — Lend and borrow

- [ ] People list, typed by you; the app does not read your contacts
- [ ] Mark any transaction as “lent to” or “borrowed from” someone, or split a bill
- [ ] Running balance per person, settle-up entries and optional reminders

**Done when:** a UPI payment to a friend can be marked as a loan, and their repayment clears the balance.

### Phase 10 — Backup, restore and statement import

- [ ] Encrypted export to a location you pick, such as Downloads or Google Drive, through Android’s file picker
- [ ] Restore from a backup file with its password
- [ ] Monthly reminder to make a backup
- [ ] Import CSV statements from Kotak and Jupiter, with duplicate checks against existing entries

**Done when:** a restore onto a freshly installed app gives identical data.

### Phase 11 — Polish and audits

- [ ] Empty states, loading states, small animations and haptics
- [ ] Accessibility: TalkBack labels, font scaling to 200%, contrast checks
- [ ] 3-day battery test, aiming for under 1%
- [ ] Security checklist (see Security and privacy) verified one item at a time
- [ ] Signed release build with R8, app icon and version 1.0

**Done when:** every checklist item is ticked and you’ve used the app daily for 2 weeks without fixing anything by hand.

## Android 15 setup notes

Install the app from Android Studio over USB or Wireless debugging. This uses ADB, which Google’s new developer-verification rules leave open for installing your own apps on your own device.

- **Developer verification:** Google now requires apps on certified devices to come from registered developers. This began in four countries on 30 September 2026 and is due to reach other countries, including India, from 2027 ([Google](https://support.google.com/android-developer-console/answer/16561738), [Android Central](https://www.androidcentral.com/apps-software/google-play-store/androids-sideloading-freedom-is-about-to-get-a-lot-more-complicated-worldwide)). ADB installs stay allowed. If you ever want to install the APK without a laptop, Google’s free limited-distribution account for hobbyists covers up to 20 devices without ID or a fee ([Android Authority](https://www.androidauthority.com/android-sideloading-changes-timeline-3679204/)).
- **Restricted settings:** if the switch for SMS or notification access is greyed out, open *App info → ⋮ menu → Allow restricted settings*, then grant the permission.
- **Private space:** install the app in your main profile, not in Android 15’s private space. An app inside private space can’t read your main profile’s SMS or notifications.
- **OTP notifications:** Android 15 and later hide one-time-password notifications from listener apps. That suits this app, which ignores OTPs anyway.
- **Missing captures:** if they happen, set the app’s battery usage to Optimised rather than Restricted and turn off “Pause app activity if unused”. No full battery-optimisation exemption should be needed.
- **Permissions to grant on first run:** SMS, notification access, “post notifications” for alerts, and, if you turn the app lock on, a fingerprint. Face unlock may not count as strong enough for app locks, so the phone PIN is the fallback.

## Working with Claude Code on Windows

Do one task per Claude Code session, and keep the project’s memory in files in the project, not in the chat history. Claude Code reads `CLAUDE.md` automatically at the start of every session, and that file points it to the tracking files below.

### Tracking and memory files

| File | What it holds | Updated by | When |
| --- | --- | --- | --- |
| `CLAUDE.md` (project root) | Permanent rules, plus imports of `docs/GUARDRAILS.md` and `docs/MEMORY.md` | You | Only when a rule changes |
| `docs/PLAN.md` | This plan, exported from this doc as Markdown | You | When you add or drop a feature |
| `docs/PROGRESS.md` | Every task of every phase as a checkbox, so done, in-progress and remaining work are all visible | Claude Code | End of every session |
| `docs/MEMORY.md` | The project’s current state: phase, what works, what’s half-done, known bugs, next step. Kept under 150 lines | Claude Code | End of every session, rewritten rather than added to |
| `docs/DECISIONS.md` | Numbered decisions and the reasons for them, e.g. “D-007: money stored as paise in a Long” | Claude Code | Whenever a decision is made |
| `docs/GUARDRAILS.md` | Rules that stop invented code and drift in long sessions | You | Rarely |
| `docs/SESSION_LOG.md` | One dated line per session: what was done and the commit hash | Claude Code | End of every session |
| `.claude/commands/start.md` and `wrap-up.md` | The `/start` and `/wrap-up` commands that run the routine below | You | Once, in Phase 0 |

Read `MEMORY.md` to see where things stand, `PROGRESS.md` for what’s left, and `SESSION_LOG.md` for the history.

### Session routine

1. Run `/start`. Claude Code reads `MEMORY.md` and `PROGRESS.md`, sums up the current phase and the next task in 5 lines, and waits. Correct it if anything is wrong.
2. Have Claude Code plan the task in plan mode, then approve the plan.
3. Build in small steps. Claude Code runs `gradlew test` and `gradlew assembleDebug` after each step.
4. Install the build on your phone and check the result yourself.
5. Run `/wrap-up`. Claude Code ticks off tasks in `PROGRESS.md`, rewrites `MEMORY.md`, logs decisions and the session, then commits on the laptop. GitHub gets a checked copy when you ask to publish (D-080, D-088). At the end of a phase, tag the commit, e.g. `git tag phase-3`.
6. Run `/clear` and start the next task in a fresh session.

### GitHub workflow

The code lives in a public GitHub repository (D-080: nothing personal goes in it), so every change is backed up, versioned and easy to undo.

- **Repository:** created in Phase 0. Sign in once with `gh auth login`, after which Claude Code can use Git and the GitHub CLI (`gh`) from your terminal.
- **One branch per phase:** for example `phase-3-sms`. When the phase works on your phone and you say so, Claude Code merges it into `main` on the laptop (D-088), so `main` always holds a working app.
- **Tags:** each merged phase gets a tag such as `phase-3`, so you can go back to any working version.
- **GitHub Actions:** every push runs `gradlew test` and builds a debug APK, and a red check means something broke. The APK can be downloaded from the run. Installing from Android Studio stays the main route, though, because installing a downloaded APK may need Google’s developer-verification steps from 2027.
- **Issues as the backlog:** each bug or new feature idea becomes a GitHub issue labelled `bug`, `feature` or `parser`. Adding or dropping a feature starts as an issue, which keeps `PLAN.md` and `PROGRESS.md` in step.
- **Never committed:** the release signing key and its passwords, `local.properties`, real SMS messages and backup files. `.gitignore` excludes them from day one. Masked samples in `/samples` are fine to commit.
- **Dependabot alerts:** turn these on in the repository settings so GitHub warns you when a library has a known security problem.

### Keeping long sessions accurate

Long chats are where AI coding tools start to guess. Older details get summarised away, and the tool may remember code that has since changed. These steps prevent that:

- **One task per session.** Use `/clear` between tasks. If a session runs long, run `/wrap-up` before Claude Code compacts the chat by itself, then start fresh.
- **Files are the memory, not the chat.** Anything worth keeping goes into `MEMORY.md` or `DECISIONS.md` before the session ends.
- **Read before editing.** Claude Code opens a file before changing it, instead of working from what it remembers.
- **The build decides.** A task is done when tests and the build pass and you’ve checked it on the phone, not when Claude Code says it is.
- **No invented APIs or versions.** Library versions come only from `libs.versions.toml`. If it’s unsure whether a function exists, it checks instead of guessing.
- **Small commits.** A wrong turn then costs one `git revert`.
- **Watch for drift.** Warning signs: it contradicts `MEMORY.md`, re-adds something you removed, refers to files that don’t exist, or “fixes” code that works. When you see one, run `/wrap-up`, then `/clear`, then `/start`.

**Windows tips:** use `gradlew.bat` (or `./gradlew` in Git Bash). Add Android SDK `platform-tools` to PATH so `adb` works in the terminal. Keep the project on a short path such as `C:\dev\expense-app`, because long Windows paths can break Gradle builds.

**Starter `CLAUDE.md`**

```markdown
# Expense tracker — rules
@docs/GUARDRAILS.md
@docs/MEMORY.md

- Read docs/PLAN.md only for the phase being worked on.
- Kotlin + Jetpack Compose + Material 3. Versions only from libs.versions.toml.
- minSdk 35, targetSdk 35 (Android 15).
- NEVER add the INTERNET permission or any networking library.
- Feature modules depend only on core modules, never on each other.
- Every new feature registers one FeatureEntry and can be switched off in Settings.
- Never log or store OTP messages, full account numbers or card numbers.
- No polling, no foreground services, no wakelocks. Work runs on events or the single daily job.
- Money is stored as Long paise, never Double.
- English only. All text lives in strings.xml; no translations for now.
- Months always run from the 1st to the last day of the month.
```

**Starter `docs/GUARDRAILS.md`**

```markdown
# Guardrails
1. Open and read a file before editing it. Never edit from memory.
2. Never invent APIs, library versions, file paths or Gradle tasks. If unsure, check or ask.
3. If docs/MEMORY.md disagrees with the code, the code wins: say so and fix MEMORY.md.
4. Work only on the task agreed at /start. Put other ideas in MEMORY.md under "Later".
5. Parsers: write tests from masked samples in /samples first, then the parser.
6. Done = gradlew test passes + gradlew assembleDebug passes + user confirmed on the phone.
7. Never delete or rewrite working code outside the task without asking.
8. Say "I'm not sure" instead of guessing.
9. When the session gets long, suggest /wrap-up and a fresh session.
```

**Starter `docs/MEMORY.md`**

```markdown
# Memory — last updated YYYY-MM-DD
## Current phase and task
## Working now
## Half-done
## Known bugs
## Next step
## Later (ideas, not now)
```

**`.claude/commands/start.md`**

```markdown
Read docs/MEMORY.md and docs/PROGRESS.md. In at most 5 lines, tell me the current
phase, what was done last, and the next task. Then wait for my OK before planning.
```

**`.claude/commands/wrap-up.md`**

```markdown
Tick finished tasks in docs/PROGRESS.md. Rewrite docs/MEMORY.md (under 150 lines).
Add new decisions to docs/DECISIONS.md and one dated line to docs/SESSION_LOG.md.
Run gradlew test, then commit with a clear message.
```

## Extra suggestions

None of these are in the 12 phases yet. Each one can be added later as its own small module.

- **Quick Settings tile:** add cash from the pull-down panel without leaving the app you’re in.
- **Tags:** label spending across categories, for example “Goa trip” or “Diwali”, and see the total.
- **Refund linking:** connect a refund to the original purchase so the purchase shows its net cost.
- **Monthly report:** a notification on the 1st of each month with last month’s total, top category and change from the month before.
- **Second widget:** a read-only “this month” widget with spent, received and the budget left.
- **Generic fallback parser:** catches common “Rs/INR … debited/credited” formats, so a new bank partly works before it has its own parser.
- **Receipt photos:** attach a photo to a transaction, stored encrypted. This needs camera permission, so it is left out by default.
- **Database migrations from day one:** every schema change ships with a tested migration, so an update never wipes your history.

## Settled questions

- [ ] Phone: answered — Android 15 (setup notes updated).
- [ ] Month: runs from the 1st.
- [ ] First SMS import: from the 1st of the current month.
- [ ] Account balances: not for now.
- [ ] Categories: keep the default list for now.
- [ ] Language: English only.

## Sources

- [Understanding Android developer verification — Google](https://support.google.com/android-developer-console/answer/16561738)
- [Android’s sideloading freedom is about to get a lot more complicated worldwide — Android Central](https://www.androidcentral.com/apps-software/google-play-store/androids-sideloading-freedom-is-about-to-get-a-lot-more-complicated-worldwide)
- [Android’s sideloading changes are getting closer — Android Authority](https://www.androidauthority.com/android-sideloading-changes-timeline-3679204/)
