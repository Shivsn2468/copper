# Decisions

- **D-001: The app is called Copper; its application ID is `com.copper.tracker`.** Android treats a
  changed ID as a different app with its own data, so it must not change once real data is in use.
- **D-002: compileSdk is 37, targetSdk and minSdk stay 35.** Current AndroidX libraries refuse to
  compile against anything older than 37. compileSdk does not change how the app behaves on the phone.
- **D-003: Kotlin 2.4.21, not 2.5.0.** Hilt 2.61 (needed from Phase 1) is built against Kotlin 2.3.
- **D-004: `FeatureEntry` lives in its own module, `core/feature`.** The plan's module list had no place
  for it, and features may depend only on `core`.
- **D-005: Modules, libraries and `FeatureEntry` members are added in the phase that first uses them.**
  Hilt, Room, Glance, Vico and the rest are not in the build yet.
- **D-006: The Android SDK is in `C:\Android\Sdk`.** Android Studio must be pointed there on first run.
- **D-007: Money is whole paise in a `Long`, wrapped in the `Money` value class.** Overflow throws
  instead of wrapping.
- **D-008: Default accounts and categories have fixed ids.** Accounts 1–3 (Kotak, Jupiter, Cash),
  spending categories 1–18, income 101–105. Categories you add start at 1000, so a default is never
  confused with yours.
- **D-009: Default category names live in strings.xml, not the database.** A category row stores
  either a `DefaultCategory` or a custom name. Account names ("Kotak", "Cash") are stored as data,
  because you may rename them.
- **D-010: A transaction's amount is always positive; `Direction` says debit or credit.** No
  category means it waits in the review inbox.
- **D-011: Fields for later phases are in `Transaction` from the start** (`upiReference`,
  `isTransfer`, `isIgnored`, `source`), so Phases 4 and 5 need no database migration for them.
  Transfers and ignored entries never count towards spent or received.
- **D-012: Timestamps are `Instant`s; months are cut in the phone's time zone** (`MonthRange`).
- **D-013: The database passphrase is 32 random bytes, wrapped with AES-256-GCM by a Keystore key.**
  The wrapped copy is in `noBackupFilesDir/copper_db_key.bin`. The Keystore key does not require the
  phone to be unlocked, because bank SMS arrive while it is locked; the app lock (task 3) guards the
  screens.
- **D-014: If the database exists but its key file is missing, the app refuses to open** rather than
  making a new key and showing an empty app. Nothing is deleted.
- **D-015: No SQL foreign keys.** Accounts and categories are archived, never deleted, so references
  stay valid; this also avoids enabling `PRAGMA foreign_keys` on every SQLCipher connection.
- **D-016: Defaults are seeded with `INSERT OR IGNORE` each time the database opens,** so a new
  default reaches existing installs and your renames are kept.
- **D-017: No destructive migration fallback.** Every schema version is exported to
  `core/database/schemas` and committed; each schema change ships with a tested migration.
- **D-018: Database unit tests run on Robolectric with plain SQLite** (schema, queries, mapping).
  Encryption itself is checked by on-device tests, since SQLCipher's native library cannot run on the JVM.
- **D-019: `LedgerRepository` in `core/database` is the only way features touch the ledger.**
- **D-020: The app lock is optional and starts off.** You switch it on in Settings; when it is on,
  the app asks for your fingerprint or phone PIN. With it off, anyone using your unlocked phone can open
  Copper, but the data on disk stays encrypted either way.
- **D-021: Screenshots stay allowed.** No `FLAG_SECURE`, so screenshots and the recent-apps preview work
  normally. The "hide amounts" switch is still planned.
- **D-022: Small settings live in a new `core/settings` module, stored with DataStore.** The first
  settings are the app lock switch and its delay; feature switches will join them.
- **D-023: Lock rules.** Lock on a fresh start and after the chosen time in the background
  (Immediately, 30 s, 1 min (default), 5 min, 15 min). Time is measured with a clock the phone's time
  setting cannot change. Time spent in the phone's PIN screen during a check does not count, and turning
  the phone sideways is not leaving the app.
- **D-024: Turning the lock on asks for your fingerprint or PIN first,** so you cannot switch on a lock
  that doesn't work. Fingerprints must be Android's "strong" class; the phone PIN is the fallback.
- **D-025: If the phone loses its screen lock, the lock screen says so and offers to turn the app lock
  off,** instead of leaving you stuck. Nobody can remove a screen lock without knowing it.
- **D-026: The app stays underneath the lock screen** so you return to the same screen; while covered it
  takes no taps and is hidden from TalkBack.
- **D-027: Data-extraction rules exclude everything from cloud backup and device-to-device transfer.**
  `allowBackup="false"` alone doesn't stop transfer to a new phone on Android 12 and later.
- **D-028: Permissions: `USE_BIOMETRIC` only.** The biometric library also adds `USE_FINGERPRINT`, used
  only before Android 9; the manifest removes it. Neither asks you anything.
- **D-029: Biometric 1.4.0's Compose launcher (`rememberAuthenticationLauncher`), no FragmentActivity.**
- **D-030: Settings is part of the app shell and cannot be switched off,** unlike other features.
- **D-031: Install Copper from Android Studio or this laptop, not from GitHub's APKs.** Each GitHub build
  is signed with a throwaway key, so it can't update a copy from the laptop and vice versa.
- **D-032: Features link to each other only through `AppNavigator` and `SharedRoutes` in `core/feature`.**
  Home's + button and recent list open the editor that lives in `feature/transactions` without depending on it.
- **D-033: The database opens on first use, on a background thread.** `LedgerRepository` takes a
  `dagger.Lazy<CopperDatabase>` and runs every read and write on `Dispatchers.IO`, so reading the key from the
  Keystore never freezes a screen.
- **D-034: The add/edit form keeps what you type as text until you save** (`TransactionForm`), and
  `Money.parse` decides what counts as an amount: digits, commas, one point, at most two decimals, more than
  zero and at most ₹10 crore.
- **D-035: New hand-typed entries start as cash spending, now, to the minute.** Editing keeps the exact
  original time, the source and fields the screen doesn't show (UPI reference, transfer, ignored).
- **D-036: A manual entry may be saved without a category;** it shows as "Not sorted yet" and will go to the
  review inbox in Phase 5.
- **D-037: Deleting asks first and removes the entry for good.** No silent deletes anywhere.
- **D-038: Transactions shows one month at a time, grouped by day in the phone's time zone; you can't move past
  the current month.** Home shows this month's totals, the top 5 spending categories and the last 5 entries.
  Search and filters come in Phase 6.
- **D-039: The bottom bar shows on each tab's main screen and hides on the editor.**
- **D-040: The widget uses Jetpack Glance 1.2.0** (newest stable on 21 Dec 2026; 1.3 is alpha) and lives in
  `feature/widget`. Glance brings WorkManager, whose manifest adds `WAKE_LOCK`, `ACCESS_NETWORK_STATE`,
  `RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE`. None asks you anything, there is still no `INTERNET`,
  and Copper never starts a foreground service. Kept for now; Phase 11 checks whether the foreground-service
  and network-state ones can be removed safely.
- **D-041: The widget updates on events only.** `updatePeriodMillis="0"`. `LedgerRepository` tells every
  `LedgerListener` (a Hilt `@IntoSet` set, empty by default) after each save or real delete; the widget's
  listener calls `updateAll`. While Glance keeps a widget live (~45 s after a redraw), it watches the ledger's
  flows directly, because `update` does not rerun `provideGlance` then. A failing listener never undoes a save.
- **D-042: "Today" resets with one alarm just after midnight:** `AlarmManager.set(RTC, …)`, inexact and not a
  wake-up alarm, so it fires the next time the phone is in use. Set again on each redraw; cancelled when the
  widget is switched off or the last one is removed. No permission needed.
- **D-043: Widget numbers.** "Cash today" is cash-account spending that counts in totals, today in the phone's
  time zone. The 4 buttons are your most-used cash spending categories in the last 60 days (by how often, ties
  to the one used last), filled with Food, Groceries, Transport, Shopping, then other spending categories.
- **D-044: A widget button opens the add screen with Cash and its category picked,** until the quick-add sheet
  (Phase 2 task 2) replaces it. The intent carries `AppLinks` extras to `MainActivity` (clear-top, single-top,
  so an open Copper is reused) and the shell opens `SharedRoutes.newTransaction(account, category)`. The app
  lock still applies.
- **D-045: Features can be switched off.** `FeatureEntry` gained `canSwitchOff`, `description` and
  `onSwitched`, and `startRoute` may be null (no tab). `SettingsRepository.switchedOffFeatures` stores only the
  ids you turned off. Settings lists them under "Features" from a `FeatureCatalog` the app provides. Home,
  Transactions and Settings can't be switched off (other features rely on the editor route). A switched-off
  widget shows "Cash widget is off" and doesn't open the ledger.
- **D-046: The widget shows today's cash total on the home screen even when the app lock is on.** Agreed by the
  owner on 21 Dec 2026.
- **D-047: Widget buttons open a quick-add sheet** (replaces D-044's route into the editor). `QuickAddActivity`
  in `feature/widget`: a translucent, non-exported activity with its own task (`taskAffinity=""`,
  `excludeFromRecents`), `stateAlwaysVisible|adjustResize`. Compose draws the scrim and the sheet itself (no
  `ModalBottomSheet`). A category button opens a compact sheet (category, amount, Save); **+** opens it with
  Spent/Received, every active category of that kind, and a note. The keyboard's Done key saves. It gets the
  ledger through the `WidgetDependencies` entry point and a plain `ViewModel` (no Hilt plugin in the module).
- **D-048: The quick-add sheet asks for no fingerprint, even with the app lock on.** It shows only category
  names, no entries or totals. Trade-off: someone holding the unlocked phone could add an entry. "More" goes
  through `MainActivity` and the lock as usual. The owner's choice, 21 Dec 2026.
- **D-049: Leaving the sheet cancels it.** `onStop` (not a rotation) finishes the activity, so no half-typed
  entry waits in a background task, and a later tap always starts a fresh sheet.
- **D-050: Sheet entries are cash, timed now to the minute, `TransactionSource.WIDGET`.** "More" passes the
  amount (paise), spent/received and note through `AppLinks` extras → `NewEntryRequest` →
  `SharedRoutes.newTransaction(...)` (new optional nav args `amount`, `received`, `note`; the note is
  `Uri.encode`d) → `TransactionForm.new`.
- **D-051: Cash in hand is every Cash entry ever that isn't ignored: money in adds, money out takes away.**
  Transfers count (an ATM withdrawal puts cash in your wallet) although they never count as spent or
  received. It may go below zero, which means something wasn't added. `balanceOf(accountId)` in `core/model`
  (`Cash.kt`, tested); the ledger reads it with a new query, `observeAccountTransactions(accountId)`
  (`TransactionDao.observeForAccount`), so the database layout didn't change (still version 1).
- **D-052: ATM withdrawals are added by hand from the widget's + sheet until Phase 3.** A third choice
  (Spent · Received · **ATM**) saves a cash credit with `isTransfer = true`, no category, source WIDGET, and
  the note "ATM withdrawal" unless you typed one. "More" is hidden for ATM, because the full add screen can't
  mark a transfer. Only the cash side is saved; the bank side arrives with SMS capture in Phase 3.
- **D-053: The starting balance is a cash count.** Tapping "In hand" on the widget opens the sheet as "Cash in
  hand": you type what is in your wallet (₹0 allowed) and `cashCountEntry()` saves one transfer for the
  difference, note "Cash count" (nothing if it already matches). The same tap fixes drift later. It lives in
  the encrypted database, not in settings, so the amount stays encrypted and Phase 10's backups carry it.
- **D-054: Cash in hand shows on the widget and on Home** (the owner's choice, 21 Dec 2026). Home's line is
  read-only and hides while the cash widget is switched off. The shared id is `FeatureIds.CASH_WIDGET` in
  `core/feature`, so Home needn't depend on `feature/widget`; `feature/home` now uses `core/settings`.
  `cashAccountId()` moved to `core/model` for both.
- **D-055: A transfer with no category reads "Transfer" in lists,** not "Not sorted yet" (`TransactionRow`).
- **D-056: Sample SMS are copied over USB with adb, and OTPs are filtered out on the phone.**
  `tools/samples/pull-sms.sh` runs `content query` on the phone's SMS inbox for senders `…-KOTAKB` and
  `…-FEDBNK` only. Its `--where` clause drops any message containing OTP, "one time", "verification code",
  "passcode" or "do not share", so those never reach the laptop. The result goes to `samples/raw/all.txt`
  (git-ignored) and the script prints counts only. Android 15 allowed this over adb without any app.
- **D-057: Masking keeps the shape and fakes the values, the same fake every time.** `tools/samples/mask.awk`
  (run with `classify.awk`) picks up to 3 of each message type per bank, plus differently worded ones, and
  fakes: account and card digits (`X1111`, `XX2222`, `XX3333`, `XX4444`; also Federal's "SMS NO 1234"),
  UPI IDs (`user1@ibl`, bank handle kept), phone numbers (`90000…`), references of 9+ digits and
  letter-and-digit UTRs (same length, `9000…`), balances (`12,345.67`), the owner's first name, every capitals
  name after "to/from/by/beneficiary", and every Federal UPI payee (`PERSON A`, `PERSON B` …, shops too,
  because names can't be told from shops). Amounts after Rs/INR/₹ are faked too (the owner's choice: no
  real spending on GitHub): same number of rupee digits, commas kept, `.00` kept,
  other paise become `.50`, and the same real amount always gets the same fake. Card merchants
  (`at SPOTIFY`, `spent@ ZEPTO`) and mixed-case merchants (`to Spotify`) stay. `fake_dates.py` then gives every
  message made-up dates and times. The real-to-fake key is
  `samples/raw/mask-key.txt`.
  A leak check compares the key with the masked files.
- **D-058: Jupiter's SMS come from Federal Bank's senders (`…-FEDBNK`, with `-S`/`-T` endings); none says
  "Jupiter".** Federal's OTPs come from `…-FEDOTP` and are never read. Kotak uses `…-KOTAKB` (OTPs included,
  filtered by text). Four `…-KOTAKD` messages were left out (not sure what they are). To be confirmed by
  the owner in Phase 3 task 2. **Confirmed by the owner on 2026-12-21** (see D-059).
- **D-059: The SMS readers know a bank by the middle of the sender name only.** Kotak = senders ending
  `-KOTAKB`, Jupiter = `-FEDBNK`, each with an optional `-S`/`-T`/`-P`/`-G` ending (Indian sender-type
  suffixes); the two-letter start (`AX-`, `VM-`, `JD-` …) is a telecom code and changes, so it is ignored.
  `-FEDOTP` is never read. `-KOTAKD` (Kotak app alerts: wrong MPIN, eKYC, UPI ID created; no payments)
  is left out for now, so it can't clutter the "Unrecognised messages" screen; easy to add later.
  Every `-FEDBNK` message is treated as Jupiter.
- **D-060: Bank SMS readers live in `capture/sms`** (Android library, depends only on `core/model`), as in
  PLAN.md's module layout. `SmsReader.read(sender, body)` returns `BankSms(bank, reading)` or null for other
  senders; a reading is `SmsReading.Payment` (direction, `Money`, `PaymentMethod` UPI/CARD/ATM/NEFT/IMPS/OTHER,
  counterparty, `upiReference`, `reference`, `isReversal`), `Skipped(SkipReason)` or `Unrecognised`. One
  `BankSmsParser` object per bank (`KotakParser`, `JupiterParser`), each a list of `PaymentPattern`s, behind
  shared `SmsRules`. Named `BankSmsParser`, not PLAN.md's `TransactionParser`, because notification parsers
  (Phase 4) take different input.
- **D-061: Order of checks: OTP → failed → mandate → advance notice → bank patterns → unrecognised/not money.**
  OTPs first, so one can never land in the "Unrecognised" list. Failed = failed/declined/unsuccessful/rejected
  unless the SMS says "credited". "Unrecognised" = an amount (Rs/INR/₹) plus a money verb, but no pattern.
  Parsers don't read the date inside the SMS: the payment's time will be the SMS's arrival time (task 4).
- **D-062: A reversal's 12-digit reference goes in `reference`, not `upiReference`,** because it is the
  original payment's; Phase 4's duplicate check would otherwise merge the two. Card "Ref" numbers from Federal
  Bank also go in `reference`.
- **D-063: Sample tests read `samples/*.txt` through the `copper.samples` system property** set in
  `capture/sms/build.gradle.kts`; `KotakSamplesTest`/`JupiterSamplesTest` hold one expected reading per sample
  id and fail if a sample has no expectation. The masker now keeps `ECOM`/`POS` (bank words, not names).
- **D-064: Bank SMS is a switchable feature (`BankSmsFeature`, id `bank_sms`) in `capture/sms`,** registered in
  the app like the widget. `FeatureEntry` gained `requiredPermissions` (Settings shows the switch as on only while
  they're granted, asks when switched on, and offers "Open Android settings" if refused) and `onAppOpened`
  (called from `MainActivity.onStart` for switched-on features with their permissions). Permissions
  `RECEIVE_SMS` and `READ_SMS`; Copper never sends SMS and still has no INTERNET. Installed over adb, Android
  marks them `RESTRICTION_INSTALLER_EXEMPT`, so no extra unlock step was needed.
- **D-065: Saving runs only on events: the SMS arriving (`SmsReceiver`, `goAsync`), switching on, and opening
  Copper (catch-up).** Catch-up reads the inbox from the "read up to" mark minus 10 minutes, or from the 1st of the
  month the first time; only catch-up moves the mark, so an SMS missed during a restart is still found. The phone
  is asked only for `-KOTAKB`/`-FEDBNK` messages. A payment's time is the SMS's sent time (`date_sent`, the same
  as the receiver's `timestampMillis`). Saves run one at a time; `LedgerRepository.addAll` tells listeners once.
- **D-066: Doubles: same account, direction and amount, and either the same UPI number or (without one) within
  2 minutes.** Different UPI numbers are different payments. An entry you added by hand moments earlier counts.
  An ATM SMS adds a bank debit and a cash credit, both transfers with the note "ATM withdrawal"; the cash side is
  skipped if a transfer of the same amount is already in Cash that day (e.g. added from the widget, D-052).
  Reversals get the note "Reversal". SMS entries have no category until Phase 5.
- **D-067: "Unrecognised messages" are read from the inbox each time, never stored.** `Unrecognised.load` asks
  the phone for `-KOTAKB`/`-FEDBNK` SMS from the last 60 days and keeps those `SmsReader` calls `Unrecognised`
  (OTPs are skipped first, so they never appear). No database table, no migration, no copy or share button
  (clipboards can be kept or synced by keyboards); to add samples, the owner connects the phone and the laptop
  scripts pull and mask them (D-056, D-057). Linked from Settings through `FeatureEntry.settingsLinks`
  (`FeatureLink(title, route, count)`, shown while the feature is on, counted on each visit) and
  `AppNavigator.open(route)`. The only wording left unrecognised is an older
  Federal Bank one.
- **D-068: Payment-app notifications are read by `capture/notifications` (`PaymentNotificationsFeature`, id
  `payment_notifications`),** listening only to six exact package names: PhonePe `com.phonepe.app`, Google Pay `com.google.android.apps.nbu.paisa.user`, Paytm
  `net.one97.paytm`, Amazon Pay = the Amazon shopping app `in.amazon.mShop.android.shopping` (there is no separate
  Amazon Pay app; its shopping notifications pass the filter and are for the parsers to ignore), BHIM
  `in.org.npci.upiapp`, MobiKwik `com.mobikwik_new`. The bank apps (Kotak 811, Jupiter) are not listened to.
  `PaymentNotificationListener.onNotificationPosted` checks the package first; `PaymentNotifications.accept`
  (pure, tested) then drops empty ones and any with OTP-like text in title, text or big text, and prefers
  `EXTRA_BIG_TEXT` over `EXTRA_TEXT`. Task 1 saves nothing. The listener is bound by the system: no foreground
  service, timer or wakelock.
- **D-069: `FeatureEntry.specialAccess` (`SpecialAccess`: `isGranted`, `settingsIntent`, `fallbackIntent`) for
  access granted on an Android settings page;** `FeatureEntry.hasAccess(context)` = permissions and special access,
  used by Settings (switch shows on only with access) and `MainActivity.onAppOpened`. Switching on stores "on"
  and calls `onSwitched` first (which enables the listener component, so Android lists it), then opens
  `ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS` for Copper's component (fallback: the full list). Switching off
  in Copper disables the listener component (`setComponentEnabledSetting`), which unbinds it; switching on again
  re-enables it and calls `requestRebind`. Access revoked in Android → Copper's switch shows off. Note: while the
  switch is off in Copper, Copper isn't listed on Android's notification access page.
- **D-070: The OTP word check moved from `SmsRules` to `core/model` `Otp.looksLikeOtp`,** shared by SMS and
  notifications; same words as before, SMS behaviour unchanged.
- **D-071: UPI Lite and wallet balances get separate accounts (owner's choice, 2026-12-21),** one
  per wallet or Lite balance in use. Their payments usually send no bank SMS, so the app notification is the only record. Topping
  one up is a transfer from the bank account (like an ATM withdrawal into Cash, D-052), so each balance stays
  right. Built when notification payments are first saved (Phase 4 tasks 3–4), not in the parser task.
- **D-072: Categories first; the notification parsers are paused (owner's choice, 2026-12-25).** The owner's main
  need is spending per category, and payment notifications appear only sometimes (none in the shade on two tries).
  Bank SMS name the payee for nearly every payment, so part of Phase 5 is built on `phase-4-upi` before Phase 4
  tasks 2-4. The listener stays in place and saves nothing.
- **D-073: Sorting is a switchable feature (`feature/sorting`, id `sorting`).** `Sorting.choose` (core/model):
  your remembered payees, then `KnownShops`, else it waits. Runs in `LedgerRepository.sortUnsorted()` after SMS are
  saved, on opening Copper and on switching on; it only touches entries with no category. A category you clear by
  hand can therefore be filled again. Rules match the payee's name (case and spaces ignored) and never put money
  received into a spending category or the reverse. The existing `rules` table is used, so no database migration.
- **D-074: Moves between own accounts are left out of spending** in two ways: the same UPI number leaving one
  account and arriving in another for the same amount, or a payee you mark "My own account". Jupiter sends no SMS
  for money received, so Kotak to Jupiter can only be caught the second way. That choice is stored as a rule with
  category id 0 (`Rule.OWN_TRANSFER`). The add/edit screen has a "Between my own accounts" switch to undo it.
- **D-075: Until notifications prove reliable, a UPI Lite or wallet top-up counts as spending** (changes D-071's
  "top-up is a transfer" for now). Otherwise that money would vanish from the totals. No wallet accounts yet.
- **D-076: Changing an entry's category asks "All of them" or "Just this one".** "All of them" remembers the payee
  and moves its earlier entries from the old category, so one wrong tap is put right in one go.
- **D-077: "Family and friends" added as a default category both ways (owner's choice, 2026-12-25):** `FAMILY`
  (19, spending) and `FAMILY_INCOME` (106, income), same name, different icon and colour. Seeding on open adds them
  to existing databases; no migration. Two records because a category is either spending or income. Money lent and
  returned can use "My own account" (not counted) until Phase 9.
- **D-078: Older bank SMS are added on request (owner asked for the whole year, 2026-12-25).** Settings, under Bank SMS,
  "Add older payments": 1 January to the end of last month (in January, the whole year before). It shows the count
  first and adds only on a tap. Same doubles check as every SMS, so a second go adds nothing. An old ATM withdrawal
  adds only the bank's side, so today's "Cash in hand" stays right. The catch-up mark isn't moved.
- **D-079: Spending by category for any month or year is its own switchable feature (`feature/insights`, id
  `insights`), part of Phase 6 brought forward (owner's choice, 2026-12-25).** No tab: Home's "Where it went" opens
  it with "By month and year", also while the month is still empty. Categories show money spent only; own transfers
  and ignored entries are left out, and refunds don't reduce a category (same rule as Home). Tapping a category lists
  its payments; tapping a month in the year view opens that month.
- **D-080: The public GitHub repository holds only checked snapshots, never the working history (owner, 2026-12-25).**
  *(The private repository mentioned here is gone: see D-088.)*
  Daily work stays on the laptop and in a private repository (remote `origin`). `tools/privacy/publish.sh` makes one
  commit of the current files for the public one (remote `public`) with GitHub's no-reply address. First
  `tools/privacy/check.py` compares it with the real SMS in `samples/raw`, printing only kinds and places. The sample
  masker also hides AutoPay codes, bank prefixes in references and short-link codes, and dates are made up.
- **D-081: A month is compared with the month before it, day for day while it is still running (2026-12-25).** On
  the 10th, 1–10 December is set against 1–10 November; a finished month against the whole month before. No
  comparison when nothing is saved for that month, and none in the year view. Categories that fell to nothing stay
  listed at ₹0, so the changes add up to the total's. No red or green: "more" isn't always bad.
- **D-082: Budgets live in the encrypted database: version 2, with the first migration (2026-12-25).** `MIGRATIONS` in
  `core/database` adds two tables, `budgets` and `budget_alerts`; the five existing ones aren't touched. Tested from the
  saved version 1 schema on the laptop and, encrypted with SQLCipher, on the phone. Still no destructive fallback.
- **D-083: A limit is stored with the month it starts in,** and holds until a later one replaces it. Changing a limit
  never rewrites earlier months, so money carried over uses the limit of its own month. Category id 0
  (`Budget.OVERALL`) is all spending. Spending counts as on Home: refunds, own transfers and ignored entries are out.
- **D-084: Each threshold (80%, 100%) alerts once per budget per month.** What was given is written in `budget_alerts`.
  Only the current month is checked, after each save, so older payments are quiet. A payment past both gives only the
  100% alert, and several budgets passed in one save share one notification. Setting a limit that is already passed is
  quiet (it's on the screen); a different limit starts that budget's alerts afresh.
- **D-085: Carrying over is a switch per budget, off at first.** What's left at the end of a month is added to the next,
  and adds up month after month. Overspending isn't carried. It starts with the month it is switched on in.
- **D-086: Alerts name the budget and the percentage, never an amount,** because a notification can be read without
  passing the app lock. If the phone hides sensitive notifications when locked, only "Budget alert" shows. A tap opens
  Budgets, behind the app lock as usual; only screens in `AppLinks.SCREENS` can be opened from outside.
- **D-087: Budgets needs `POST_NOTIFICATIONS` as a `requiredPermissions` entry,** like Bank SMS: the switch shows off, and
  Home shows no "Budgets" card, until it is allowed. Switched off, nothing is checked and the limits are kept.
- **D-088: The public repository is the only one (owner, 2026-12-25; changes D-080).** The owner deleted the private
  repository. The laptop's remote `origin`, which pointed to it, is removed; every commit it held is also on the laptop.
  The working history, branches and tags are now on the laptop only, because older versions hold personal details and
  can't go to a public place. Publishing is unchanged: `tools/privacy/publish.sh`, only when the owner asks. A phase is
  merged into `main` on the laptop once the owner agrees, not through a pull request.
- **D-089: "Spending by category" can add up three months: the chosen month and the two before it (2026-12-25).** Whole
  months, as everywhere, so with this month still running the total keeps growing. It answers the phase's question in 2
  taps from Home. The arrows move by three months and never past this month. No comparison with earlier months.
- **D-090: "Paid most to" adds up spending by payee name (2026-12-25).** Same key as sorting (`Sorting.payeeKey`): capitals
  and spaces are ignored, but two names a bank uses for one shop stay two lines. Payments without a name are left out
  here. People count as well as shops. Top 5, with "Show all". It follows the month, three months or year on screen.
- **D-091: Search looks through all entries in memory; the database doesn't change (2026-12-25).** One person's payments are
  few enough, so SQLite's full-text tables and a migration aren't worth the risk to real entries. New module
  `feature/search` (id `search`), opened from Transactions. Every word typed must be in the name, note or category, or be
  the amount ("250" also finds 250.40). "Spent" and "Received" leave own transfers and ignored entries out.
- **D-092: A searched list can be saved as a CSV file through Android's own "save" screen (2026-12-25).** No storage
  permission: Copper may write only the file the owner picks. A warning that the file isn't encrypted shows every time. The
  file holds exactly the list on the screen; if Android closed Copper meanwhile, it saves nothing rather than the wrong
  list. "Spent" and "Received" are separate columns that add up to the screen's totals, with own transfers and ignored
  entries under "Not counted". UPI reference numbers are left out, and text that looks like a formula is made harmless.
- **D-093: Copper listens only to the Jupiter app (`money.jupiter`), not to payment apps (owner, 2026-12-25; replaces
  D-068's list, and D-071 and D-072 for Phase 4).** A payment from a bank account also sends a bank SMS, and an app's
  notification can't be relied on. Money received in Jupiter was the real gap: no bank SMS for it. The Kotak 811 app isn't read,
  because the Kotak SMS covers it. What is missed: payments from UPI Lite or a wallet, which can be added by hand,
  but the top-up already counts as spending (D-075), so count one or the other. The feature's id stays
  `payment_notifications`; its name in Settings is "Jupiter notifications".
- **D-094: Money out of Kotak and a Jupiter notification for the same amount within 5 minutes are your own transfer
  (owner, 2026-12-25).** The notification has no UPI number and no name, so D-074's match can't work. `OwnTransfers.match`
  (core/model) runs inside `LedgerRepository.addAll`, in either order of arrival; the nearest in time wins and each
  payment has one other half. Both lines are kept, marked as transfers, like an ATM withdrawal. Never matched: a payment
  with a category, to a known shop or to a payee you sorted, or an ATM withdrawal. A coincidence is still possible.
  Only pairs with a newly added entry are looked at, so turning off "Between my own accounts" sticks.
  Until the notification comes, the Kotak side counts as spending, so a budget alert could come first.
- **D-095: One notification, one entry.** Same amount into Jupiter within 2 minutes is the same money, or within 10 minutes
  when one record is a bank SMS and the other a notification (`Doubles.closeInTime`). So two real credits of the same
  amount within 2 minutes count as one. The time saved is the notification's own (`when`), which stays put if the app posts it
  again, unless it is missing, in the future or over a day old. Only the sampled wording is read; others are ignored.
- **D-096: What counts as a repeat (owner agreed the plan, 2026-12-25).** `RepeatFinder` (feature/bills): the same payee name,
  each amount within 20% of the run's middle one, every gap 26 to 35 days (monthly) or 350 to 380 (yearly). Two payments are
  enough, three in Food, Groceries, Transport, Fuel and Shopping. A name also paid at other times needs three payments of
  exactly one amount. Stopped repeats aren't suggested. Own transfers, ignored entries and nameless payments are left out;
  wallet top-ups can't be told apart (D-075), so a regular one may be suggested. Worked out when the screen opens, never stored.
- **D-097: A bill keeps its due day (1 to 31); a month without it uses the last day.** What happened is kept per due month
  (`bill_months`), so changing the day never loses what is paid. Each due date owns the days from 10 before it until 10 before
  the next one, so early and late payments both count and no day belongs to two.
- **D-098: A bill is ticked by a payment with its payee's name, within 20% of its amount.** A bill marked "the amount changes"
  takes any amount. Only the due date now and the one before are looked at, so older payments are quiet. The bill then expects
  the new amount. A single payment of a very different amount is asked about; several aren't, because that name is paid for
  other things too. A typed bill learns its payee from the payment you pick. "Not this payment" puts amount and name back and
  is remembered; deleting the payment, or making it a transfer, opens the bill again. Payments themselves are never changed.
- **D-099: Database version 3 adds four tables:** `bills`, `bill_months`, `bill_rejections`, `dismissed_repeats`. The seven
  existing ones aren't touched. Tested from the saved version 1 and 2 schemas, on the laptop and encrypted on the phone.
- **D-100: Copper's one daily job is a WorkManager job at about 9 in the morning (owner agreed, changes PLAN's "while the phone
  is idle").** Idle usually means night, and reminders are for reading. It lives in `app` (`DailyCheckSchedule`); features join
  through `FeatureEntry.needsDailyCheck` and `onDailyCheck`, and call `DailyChecks.refresh()`. No bills, no job. Each run sets
  the next morning itself, because a plain 24 hours drifts later. No constraints and no exact alarm, so Android may run it
  late. WorkManager is now named in the version catalog, 2.12.0 instead of the 2.7.1 Glance brings: `setNextScheduleTimeOverride`
  needs 2.9. Same four permissions as D-040.
- **D-101: A reminder shows the bill's name and date, never the amount (owner's choice, 2026-12-25).** A locked phone that hides
  sensitive notifications shows only "Bill reminder". Once per due date, and it checks whether the day has come, not whether it
  is today, so a phone that was off is reminded at the next check. "Check reminders now" runs the same check by hand.
- **D-102: Bills is its own feature (`feature/bills`, id `bills`; PLAN calls it `feature/subscriptions`)** and needs
  `POST_NOTIFICATIONS`, like Budgets (D-087). Home shows the next bill and its date, behind the app lock as usual.
- **D-103: Money lent, borrowed or paid back is neither spending nor income, and of a split bill only your share counts (owner agreed the
  plan, 2026-12-25).** The mark lives in its own table (`debts`), one row per person, next to the payment and not in it, so taking it off
  puts the payment back as it was, "Between my own accounts" included (`wasTransfer`). Every query for payments also reads the marks
  (`Transaction.loan`), so `Transaction.counted` keeps Home, budgets, categories, search, the CSV file and the widget in step. Cash in hand
  still changes by the whole amount. A marked payment is never an own transfer; one that is all lent never ticks a bill, a split one does,
  with its full amount. Changing a payment's amount rescales its mark; deleting it takes its part of the balance along.
- **D-104: When someone else pays, you type your share, and it counts as spending when you pay them back (owner's choice, 2026-12-25).**
  Paying back borrowed money isn't spending, so the two are kept apart (`isSpending`) and a switch lets you decide. If they already owe you,
  the share only comes off that, and what is set off this way is never counted; the screen says so.
- **D-105: Copper asks whether a payment settles a balance and never decides (owner's choice, 2026-12-25).** It asks when the payment goes the
  right way, is newer than the debt, isn't sorted into something else, and its name is one linked to the person or holds the person's name
  as a whole word. Money without a name (Jupiter) is asked about only if exactly one person owes exactly that. Marking a payment that is all
  one person's links its name; a split bill or a known shop doesn't. No notification: the question is on Home and in "Lend and borrow".
- **D-106: The reminder to settle up shows no name and no amount (owner's choice, 2026-12-25),** because that person may be looking on. One
  day per person, once, from the same daily job (D-100). `POST_NOTIFICATIONS` is asked for only at the first reminder, so unlike Budgets and
  Bills it isn't a required permission. Settling up takes the reminder away.
- **D-107: Database version 4 adds four tables:** `debts`, `person_settings`, `person_payees`, `loan_rejections`. The eleven existing ones
  aren't touched; `people` has been there, empty, since version 1. Tested from the saved version 1, 2 and 3 schemas.
- **D-108: Lend and borrow is its own feature (`feature/lending`, id `lending`).** Switched off, its screens, questions and reminders go, but
  marked payments stay out of spending; otherwise totals would jump. Someone with history is hidden, not deleted, for the same reason.
  The CSV file says "Lent or borrowed" and never names the person, because the file isn't encrypted.
- **D-109: A backup is one file holding every table and two settings: which features are off, and how far bank SMS were read (owner agreed the
  plan, 2026-12-25).** Left out: the app lock (it depends on the phone), Android's permissions, and SMS texts, which Copper never keeps.
  `feature/backup` (id `backup`) needs no permission: you pick the file on Android's own screen. Every new file is opened once in memory
  and, after saving, read back from where you put it; only then does Copper say it is saved.
- **D-110: Argon2id comes from Bouncy Castle 1.87 (`bcprov-jdk18on`), changing the password into an AES-256-GCM key.** It is plain Java: no
  permission, no native code, and the same code runs in the laptop's tests, one of which is the example printed in RFC 9106. Cost: 64 MiB,
  3 passes, 4 lanes, the RFC's option for devices with less memory. The cost is written in each file, so it can go up later without
  making old files unreadable. A checksum tells a damaged file from a wrong password. Passwords need 10 characters and are never kept.
- **D-111: A restore replaces everything, in one database transaction, and can be undone (owner's choice, 2026-12-25).** Before committing, all
  tables are read back and compared with the backup; any difference cancels it. The data from before is kept in private storage,
  encrypted with the phone's own key, until you undo or restore again. Without room for that copy there is no restore. The SMS mark may
  move back, so bank SMS that came after the backup are read again. The backup feature itself always stays on.
- **D-112: A backup carries the SQL of its own tables.** One from an older version is rebuilt in a database that exists only in memory and
  updated there with the app's own migrations, so nothing unencrypted is written to disk. One from a newer version is refused.
  So every future migration must also work there: SQL on the given database only.
- **D-113: The backup reminder comes when the last backup is a month old, and then once a month,** from the daily job (D-100). Never backed up
  counts as due. No reminder for an empty Copper. Allowing notifications is asked for on the backup screen and isn't required.
- **D-114: "Copper Test" (build type `trial`, `com.copper.tracker.trial`) proves a restore onto a freshly installed app (owner agreed,
  2026-12-25).** It is a second app with its own key and an empty database, so the real one isn't touched. Only it contains `TrialActivity`,
  which adds made-up data and writes a fingerprint per table, to compare two databases without showing what is in them.
- **D-115: Statement import starts with Kotak's CSV; Jupiter can follow (2026-12-25).** Jupiter's app doesn't open while Android's
  developer options are on, and its payments already come by SMS and notification. `feature/statements` (id `statements`) has a
  switch and a link in Settings. The file is chosen on Android's own screen, read in memory and never kept.
- **D-116: The UPI number is the one inside the description** (`UPI/name/bank/number/note`). The last column holds another 12-digit
  number that never matches the SMS. The real file showed: oldest first, with times, names cut off after 14 letters.
- **D-117: Every balance must follow from the one before, and the closing line must match, or the whole file is refused.** So a
  misread, changed or cut-off file adds nothing. The first row has no balance before it to check against.
- **D-118: Three groups before anything is saved.** Already there: same UPI number and direction (even if you changed the amount or
  account), else the same amount within 2 minutes (10 when both records come from the bank), else the same amount and name within a
  day. Not sure, unticked: the same amount within a day, or a wording Copper doesn't know. New, ticked: the rest. One entry stands
  for one row. Adding compares once more, so a second tap or an SMS arriving meanwhile adds nothing twice.
- **D-119: Names stay as the statement prints them.** Copper doesn't guess the full name, because two people can share the first 14
  letters; so a payee you taught Copper may ask for a category again. Numbers of 9 digits or more keep only their last four.
