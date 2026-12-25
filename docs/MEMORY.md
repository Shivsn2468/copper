# Memory — last updated 2026-12-25 (Phase 10 done, merged into main)
## Current phase and task
Phase 10 is done: the owner confirmed backup and restore (D-109–D-114) and Kotak statement import (D-115–D-119) on the phone.
Tagged `phase-10`. Next is Phase 11 (polish and audits).
Phases 0–4 and 6–10 are done and merged into `main` on the laptop (Phase 4 made smaller with the owner's OK, D-093–D-095).
Part of Phase 5 is built and confirmed: sorting (D-073–D-077), "Add older payments" (D-078), "Spending by category" (D-079, D-081).
## Working now
- Tools: Git 2.56, GitHub CLI 2.108, Android Studio 2026.2.3 (JDK 25 in `C:\Program Files\Android\Android Studio\jbr`).
  Android SDK in `C:\Android\Sdk`; `adb` is `C:\Android\Sdk\platform-tools\adb.exe`.
  Set `JAVA_HOME` to the Studio JDK before running `gradlew.bat` from a terminal. Python 3.13 works in Git Bash.
- Build: AGP 9.5.3, Gradle 9.9.4 (daemon on JDK 25), Kotlin 2.4.21, KSP 2.3.16, Hilt 2.61, Room 2.8.5,
  SQLCipher 4.22.0, Biometric 1.4.0, DataStore 1.3.0, Lifecycle 2.11.1, Compose BOM 2026.12.00, Glance 1.2.0, WorkManager 2.12.0;
  compileSdk 37.2, min/target 35.
- Modules: `app`, `core/model`, `core/designsystem`, `core/feature`, `core/settings`, `core/security`,
  `core/database`, `feature/home`, `feature/transactions`, `feature/settings`, `feature/widget`, `capture/sms`,
  `capture/notifications`, `feature/sorting`, `feature/insights`, `feature/budgets`, `feature/bills`, `feature/lending`, `feature/search`, `feature/backup`, `feature/statements`.
- `feature/statements` (id `statements`, route `statements`): `KotakStatement.read` (pure; refuses a file whose balances don't add up), `StatementMatch.compare` (pure: saved, new, doubtful), `StatementKeeper` (`compare`, `add`), ViewModel, screen. Sample `samples/kotak-statement.csv`, made by `tools/statements/mask.py`.
- `feature/backup` (id `backup`, route `SharedRoutes.BACKUP`): `BackupKeeper` (`make`, `check`, `open`, `restore`, `undo`; undo copy `no_backup/before_restore.bin`),
  `BackupContents` (gzip: date, features off, SMS mark, dump), `BackupReminder` (`isBackupDue`), ViewModel, screen. `core/security` `BackupCipher` (Argon2id from
  Bouncy Castle, AES-GCM, checksum), `core/database` `DatabaseDump` (all tables as rows + their SQL; `replaceWith` inside a transaction, `upgraded` runs
  `MIGRATIONS` in memory), `BackupRepository`. A new table is backed up by itself, but add it to `BackupRepositoryTest`; a new Kotlin column type needs REAL/BLOB support.
- "Copper Test" = build type `trial` (`gradlew assembleTrial`, `com.copper.tracker.trial`), `TrialActivity` (`--es do fill` / `summary`). Install with `adb install --user 0`.
- `feature/bills` (id `bills`, route `SharedRoutes.BILLS`, editor `bills/edit?id=`, needs POST_NOTIFICATIONS): pure `RepeatFinder.find`,
  `BillMatching` (`matches`, `questions`, `choices`), `remindersDue`, `BillForm`, `firstMonth`; `BillKeeper` (mutex; `ledgerChanged`,
  `checkReminders`, `save`, `confirm`, `markPaid`…), `BillNotifications` (`ReminderSender`), `BillsViewModel` shared by both screens.
  `core/model/Bill.kt`: `Bill` (`dueIn`, `monthFor`, 10 days early), `BillMonth`, `Bill.status`. `BillRepository` (`records`, `markPaid`, `markUnpaid`).
- `feature/lending` (id `lending`, routes `SharedRoutes.LENDING`, `lending/person?id=`, `SharedRoutes.lendingMark(payment, person)`): `MarkForm`
  and `paymentsToPick` (pure), `LendingKeeper` (`change { }` for every change, `checkReminders`), `LendingNotifications` (no name, no amount),
  `LendingViewModel` (people + person), `MarkViewModel`. `core/model/Debts.kt` (pure: `balance`, `suggested`, `parts`, `questions`…).
  Marks live in `debts`, never in `transactions`; queries fill `Transaction.loan`, so sums must use `Transaction.counted`, not `amount`.
  `LendingRepository` (`observe`, `observeQuestions`, `mark`, `addMarked`…). The editor's "Lent, borrowed or split" saves, then opens the mark screen.
- Daily job: `app/DailyCheck.kt` `DailyCheckSchedule` (`DailyChecks`; unique work `daily_check`, 9:00, KEEP on `refresh`, UPDATE after a
  run). Features: `needsDailyCheck`, `onDailyCheck`. Hilt entry-point method names must differ between features (`billKeeper()`).
- `feature/budgets` (id `budgets`, route `SharedRoutes.BUDGETS`, needs POST_NOTIFICATIONS): `BudgetSums.kt` (pure:
  `budgetStatuses`, `firstMonthNeeded`, `THRESHOLDS`), `BudgetKeeper` (`ledgerChanged` from a `LedgerListener`,
  `setBudget`, `startQuietly`; mutex), `BudgetNotifications` (`AlertSender`; no amounts), ViewModel, screen.
  `core/model/Budget.kt`, `BudgetRepository` (`put`, `recordAlerts` = only new ones). Home card via `showBudgetsLink`.
- `feature/insights` (id `insights`, route `SharedRoutes.SPENDING`): `Spending.kt` (pure: `SpendingPeriod` Month/ThreeMonths/Year,
  `Chosen` category or payee, `spentOn`, `spentByMonth`, `spentIn`, `percentOf`), `Payees.kt` (`spendingByPayee`, "Paid most to"), `Comparison.kt` (pure: `earlierDays`, `compare`, `withEarlier`, D-081), `SpendingViewModel`, `SpendingScreen`; Home links via `HomeState.showSpendingLink`.
- `feature/search` (id `search`, route `SharedRoutes.SEARCH`, magnifying glass on Transactions): `SearchFilters.kt` (pure: `matching`,
  `SearchDates`), `CsvFile.kt` (pure: `toCsv`), `SearchViewModel` (reads all, filters in memory; `prepareSave`, `saveTo`), `SearchScreen`.
- 25 default categories: the plan's 23 plus `FAMILY` (19) and `FAMILY_INCOME` (106), both "Family and friends" (D-077).
- Sorting: `core/model/Sorting.kt` (`payeeKey`, `groups` → `PayeeGroup`, `choose`, `replacedBy`; `KnownShops`;
  `Rule.OWN_TRANSFER` = category id 0; public `Direction.categoryKind`), `LedgerRepository.observeUnsorted`,
  `sortUnsorted`, `place(ids, target)`, `rememberPayee(payee, target, movedFrom)`, `RuleDao` (rules table).
  `feature/sorting`: `SortingFeature` (id `sorting`, route `SharedRoutes.SORT_PAYMENTS`), `SortViewModel`, `SortScreen`.
  `SmsCapture` sorts after saving; Home shows "N payments to sort"; the editor has "Between my own accounts" and
  asks "All of them / Just this one" (`TransactionForm.newPlace`, `EditorStatus.AskAll`).
- `capture/sms` (Android library; core/model, database, feature, settings; Hilt): `SmsReader.read(sender, body)` →
  `BankSms(bank, reading)` or null; `BankSenders.bankOf`; `SmsReading.Payment/Skipped(SkipReason)/Unrecognised`;
  `KotakParser`, `JupiterParser` (lists of `PaymentPattern`) over shared `SmsRules` (OTP → failed → mandate →
  advance notice → patterns, D-061). Tests read `samples/*.txt` via system property `copper.samples` (D-063).
  Saving: `SmsEntries` (pure: `newEntries`, `entriesFor`, `alreadySaved`; ATM/reversal notes, D-066),
  `SmsCapture` (@Singleton, own IO scope, mutex; `onReceived`, `catchUp` from `smsReadUpTo` − 10 min or the 1st,
  only catch-up moves the mark, D-065), `SmsInbox` (asks only `-KOTAKB`/`-FEDBNK`; time = `date_sent`),
  `SmsReceiver` (SMS_RECEIVED, BROADCAST_SMS, `goAsync`), `SmsDependencies` entry point, `BankSmsFeature`
  (id `bank_sms`, permissions RECEIVE_SMS + READ_SMS, onSwitched/onAppOpened → `catchUpInBackground`).
  `Unrecognised` (pure `among`, `since`; `load` from the inbox, 60 days, never stored, D-067) and
  `UnrecognisedScreen` (route `bank_sms/unrecognised`, linked from Settings via `settingsLinks`).
  `OlderPayments` (pure: `period(today)` = 1 Jan to end of last month, `newEntries`, no cash side for ATM) and
  `OlderPaymentsScreen` (route `bank_sms/older`), `SmsCapture.countOlder` / `addOlder` (D-078).
- `capture/notifications` (Android library; core/model, database, feature, settings; Hilt): only `JUPITER_PACKAGE` =
  `money.jupiter` (D-093). `PaymentNotifications.accept(pkg, title, text, bigText, paidAt)` → `PaymentNotification` or
  null (pure: other apps, no words, OTP-like → null), `JupiterReader.moneyReceived` (one sampled wording, else null),
  `NotificationEntries.newEntry` (pure; Jupiter credit, no payee, source NOTIFICATION; doubles D-095), `paidAt` (the
  notification's `when` if sane), `NotificationCapture` (@Singleton, IO scope, mutex), `PaymentNotificationListener`
  (package check first), `PaymentNotificationsFeature` (id `payment_notifications`, shown as "Jupiter notifications";
  `onSwitched` enables/disables the listener component, `requestRebind`). Tests read `samples/notifications.txt`.
- Own transfers (D-094): `core/model` `OwnTransfers.match` (Kotak debit + notified Jupiter credit, same amount, 5 min; never
  a categorised, known-shop or sorted payee, or an ATM withdrawal), called in `LedgerRepository.addAll` for new entries
  only, so an undo sticks. `core/model` `Doubles.closeInTime` (2 min; 10 min SMS vs notification), shared with `SmsEntries`.
- `core/model`: `Money` (+ `parse`, `toInput`, `MAX_ENTRY` ₹10 crore), `Transaction`, `Account`/`DefaultAccount`,
  `Category`/`DefaultCategory`, `Rule`, `Person`, `MonthRange`, `totals()`, `byDay()`/`DayGroup`,
  `spendingByCategory()`/`CategorySpend`; `Cash.kt`: `cashAccountId()`, `balanceOf(accountId)` (transfers count,
  ignored don't), `cashCountEntry(counted, current, …)` (D-051, D-053); `Otp.looksLikeOtp` (shared, D-070).
- `core/feature`: `FeatureIds` (`CASH_WIDGET`, `BANK_SMS`, `PAYMENT_NOTIFICATIONS`), `SpecialAccess` + `FeatureEntry.specialAccess`, `hasAccess(context)` (D-069), `FeatureEntry` (`startRoute` may be null = no tab; `addScreens`, `canSwitchOff`, `description`,
  `onSwitched(context, on)`, `requiredPermissions`, `onAppOpened(context)`, `settingsLinks` → `FeatureLink(title, route,
  count)`, D-064, D-067), `FeatureCatalog`, `AppLinks` (outside → app extras: account, category, amount paise, received, note), `AppNavigator` (open editor, open
  transactions, `open(route)`, back), `SharedRoutes` (`transactions`; editor route with optional `id`, `account`, `category`, `amount`, `received`,
  `note`; new/none = -1; `newTransaction(account, category, amountPaise, received, note)`, note `Uri.encode`d).
- `core/designsystem`: theme, `AmountType`, `CategoryStyle`, plus `Ledger.kt`: `categoryName()`,
  `CategoryIcon(category)`, `SignedAmount`, `TransactionRow`, `IndianEnglish` locale. A transfer with no category reads "Transfer" (D-055).
- `core/settings`: `SettingsRepository` (DataStore `copper_settings`): `AppLockSettings(enabled=false,
  delay=MINUTE_1)`, `LockDelay`, `switchedOffFeatures` / `setFeatureOn(id, on)` (stores only ids turned off),
  `smsReadUpTo` / `setSmsReadUpTo` (only moves forward).
- `core/security`: database key (`AesGcmKeyWrapper`, `AndroidKeystore`, `DatabasePassphrase`); app lock
  (`AppLockPolicy`, `AppLockController`, `rememberDeviceCheck`, `deviceCheckAvailability`).
- `core/database`: `CopperDatabase` v4 (`Migrations.kt`, tests build v1 to v3 from `schemas/…` with `OldVersion`), `openEncrypted()`, seeding on open, Hilt `DatabaseModule`.
  `LedgerRepository(dagger.Lazy<CopperDatabase>, Set<LedgerListener>)` runs everything on `Dispatchers.IO`
  (D-033); `observeTransactionsBetween(start, end)`, `observeAccountTransactions(accountId)`, `transactionsBetween` (one-shot), `addAll` (one notify); calls each `LedgerListener` after a save or real delete (D-041).
- `app`: `MainActivity` (lock overlay; reads `AppLinks` extras in onCreate/onNewIntent → `NewEntryRequest`),
  `CopperApp` with `ShellNavigator`; tabs = features with a `startRoute`; bar hidden off tab roots.
  `FeatureRegistry.kt` lists every feature; `FeatureCatalogModule` provides `FeatureCatalog`.
  `MainActivity.onStart` calls `onAppOpened` on switched-on features with `hasAccess`.
- `feature/home`: month totals, "Cash in hand" (hidden with the cash widget off), link cards, top 5 categories, last 5, + button.
- `feature/transactions`: month list by day, editor (`EditorViewModel`, `EditorScreen`, `TransactionForm`), save, delete with confirmation.
- `feature/settings`: App lock switch (check before turning on), "Lock again after", "Features" switches; a feature
  with `requiredPermissions` shows off until granted, asks on switch-on, "Open Android settings" if refused;
  one with `specialAccess` is stored on, `onSwitched`, then Android's page opens; shows on once granted (D-069);
  `settingsLinks` show under a switched-on feature with fresh counts; `SettingsRoute(navigator)`.
- `feature/widget`: `CashWidget` (Glance), `CashWidgetReceiver`, `MidnightRefresh` + `MidnightReceiver`,
  `CashSummaries` (today's cash, 4 most-used cash categories in 60 days), `CashWidgetFeature` (id `cash_widget`),
  `WidgetDependencies` entry point, `WidgetModule` (ledger listener). Chips and a + button open
  `QuickAddActivity` (translucent, own task, not exported; plain ViewModel; `QuickAddScreen`, `QuickAddForm`;
  saves cash, now, source WIDGET; no fingerprint, D-048; leaving cancels, D-049; "More" → full editor, D-050).
  Widget shows "In hand ₹…" (tap → `QuickAddActivity.countIntent`, "Cash in hand" count sheet, D-053); the + sheet
  has Spent · Received · ATM (cash credit transfer, no category, no "More", D-052).
- Manifest: no INTERNET, `allowBackup=false`, `dataExtractionRules` exclude everything. Permissions: `USE_BIOMETRIC`,
  plus WorkManager's `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` (D-040),
  plus `RECEIVE_SMS`, `READ_SMS` from `capture/sms` (adb install → RESTRICTION_INSTALLER_EXEMPT).
  `PaymentNotificationListener` service (BIND_NOTIFICATION_LISTENER_SERVICE). No FLAG_SECURE (screenshots allowed).
- `gradlew test assembleDebug` passes: 384 unit tests. On-device tests (`connectedDebugAndroidTest`): 8 pass.
- One GitHub repo (D-088, GUARDRAILS 10): `public` = https://github.com/Shivsn2468/copper, only via `tools/privacy/publish.sh`, when
  the owner asks. Never push a branch to it. History, branches and tags are on the laptop only. Actions build on every push (JDK 25).
- The phone's Copper is installed from this laptop (debug key in `%USERPROFILE%\.android`); GitHub APKs can't update it (D-031).
- Driving the phone: tap by text via `uiautomator dump` + `input tap`, checking first which app is in front. Never enter their PIN.
## Half-done
- The owner's real Kotak statement is `samples/raw/kotak-statement.csv` (never print it).
- Safety copies `files/safety-before-phase9`, `-phase10` and `-statements` in Copper's private storage: ask the owner before deleting them.
- Not seen on the phone yet: the monthly backup reminder, a real payment ticking a bill, a real SMS repayment, a lending reminder coming by itself.
- To test the daily job: a temporary build whose `refresh()` plans now + 2 minutes (UPDATE); WorkManager won't run it early, and keeps
  15 minutes between runs. Afterwards put the normal APK back.
- `samples/kotak.txt` (32) and `samples/jupiter.txt` (25), masked (amounts too), committed. Raw copy: `samples/raw/all.txt` (no OTPs) + key `samples/raw/mask-key.txt`, git-ignored, never
  commit. Re-run (Git Bash, repo root): `bash tools/samples/pull-sms.sh`, then
  `gawk -f tools/samples/classify.awk -f tools/samples/mask.awk samples/raw/all.txt` and `python tools/samples/fake_dates.py` (D-056, D-057).
  Never print raw text; leak check: compare mask-key values with the masked files.
- Senders (D-058, D-059, owner-confirmed): match the middle only, `^[A-Z]{2}-KOTAKB(-[A-Z])?$` = Kotak, `^[A-Z]{2}-FEDBNK(-[A-Z])?$` = Jupiter. `-FEDOTP` never read; `-KOTAKD` left out. Kotak's own OTPs come from `-KOTAKB`: the parser must drop them.
- Still without a sample: refund, interest, Kotak ATM, Kotak card spend in a shop, any Jupiter/Federal credit SMS.
- `samples/notifications.txt`: one Jupiter credit, masked. Wanted: money from another person, refund, interest, bank transfer.
  `bash tools/samples/pull-notifications.sh` (only what is in the shade now), then
  `gawk -f tools/samples/mask-notifications.awk samples/raw/notifications.txt`, then `python tools/samples/fake_dates.py`.
## Known bugs: none known.
## Next step
Phase 11 in a new session, on a new branch from `main`. Ask whether to publish, if not done. Budgets' carry-over shows after a month ends.
UPI Lite and wallet top-ups count as spending (D-075); their payments aren't seen. Never commit `samples/raw/` or the
untracked "Personal expense tracker app plan.md".
## Later (ideas, not now)
- Jupiter statements (probably Excel; its app needs Android's developer options off). A cash withdrawal in a Kotak statement has no sample yet.
- `material-icons-extended` makes the debug APK about 63 MB; R8 in release builds strips unused icons.
- Lending: a balance from before Copper, without a payment. A share set off against what they owe you isn't counted as spending (D-104).
- Bills that renew every 28 days (many phone recharges): only monthly and yearly exist, so their date drifts.
- `FeatureEntry` still needs home cards. Switching off a tab feature isn't supported yet (shared editor route).
- Custom categories must get ids from 1000 up explicitly (the categories table has no auto-increment).
- Release builds: check SQLCipher's bundled R8 rules keep working.
- Home reads "this month" when it opens; after midnight on the 1st it updates on the next fresh start.
- Phase 11: try removing WorkManager's `FOREGROUND_SERVICE` and `ACCESS_NETWORK_STATE` (D-040).
- Widget picker shows no preview picture yet (Glance 1.2: `providePreview`). If a Glance session is still live at midnight (rare), "today" updates on the next save instead.
- An SMS entry you delete can come back if it is within 10 minutes before the last catch-up's newest SMS (catch-up overlap).
- A screen listing remembered payees, to see or delete them. Rules by UPI ID, keyword, amount and account.
