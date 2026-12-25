# Memory — last updated 2026-12-25 (Phases 6 and 7 done, merged into main)
## Current phase and task
Phases 0–3, 6 and 7 are done. Everything so far is merged into `main` on the laptop; start the next phase on a new
branch from `main`. Phase 4 (UPI notifications and duplicate check): task 1 (notification
listener, D-068–D-070) is built and confirmed. Tasks 2–4 are paused: the owner wants spending per category first
(D-072), so part of Phase 5 is built: sorting (D-073–D-077)
"Add older payments" (D-078) and "Spending by category" (D-079), all confirmed.
Comparing months (D-081) is confirmed too.
Phase 7 (budgets, D-082–D-087) is done: the owner confirmed the 80% alert on the phone.
Phase 6 (D-089–D-092) is done: the owner confirmed it on the phone.

## Working now
- Tools: Git 2.56, GitHub CLI 2.108, Android Studio 2026.2.3 (JDK 25 in `C:\Program Files\Android\Android Studio\jbr`).
  Android SDK in `C:\Android\Sdk`; `adb` is `C:\Android\Sdk\platform-tools\adb.exe`.
  Set `JAVA_HOME` to the Studio JDK before running `gradlew.bat` from a terminal. Python 3.13 works in Git Bash.
- Build: AGP 9.5.3, Gradle 9.9.4 (daemon on JDK 25), Kotlin 2.4.21, KSP 2.3.16, Hilt 2.61, Room 2.8.5,
  SQLCipher 4.22.0, Biometric 1.4.0, DataStore 1.3.0, Lifecycle 2.11.1, Compose BOM 2026.12.00, Glance 1.2.0;
  compileSdk 37.2, min/target 35.
- Modules: `app`, `core/model`, `core/designsystem`, `core/feature`, `core/settings`, `core/security`,
  `core/database`, `feature/home`, `feature/transactions`, `feature/settings`, `feature/widget`, `capture/sms`,
  `capture/notifications`, `feature/sorting`, `feature/insights`, `feature/budgets`, `feature/search`.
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
  Checked against the real inbox: only an older Jupiter wording is unrecognised.
- `capture/notifications` (Android library; core/model, designsystem, feature; no Hilt, no DB yet): `UpiApp` (6
  exact packages, D-068; Amazon Pay = `in.amazon.mShop.android.shopping`), `PaymentNotifications.accept(pkg, title,
  text, bigText, postedAt)` → `PaymentNotification` or null (pure: other apps, no words, OTP-like anywhere → null;
  big text preferred), `PaymentNotificationListener` (NotificationListenerService, package check first; task 1's
  `onPaymentNotification` is an empty stub for task 2), `PaymentNotificationsFeature` (id `payment_notifications`,
  `specialAccess` = notification access; `onSwitched` enables/disables the listener component, `requestRebind`).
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
- `core/database`: `CopperDatabase` v2 (`Migrations.kt`, tests build v1 from `schemas/…/1.json`), `openEncrypted()`, seeding on open, Hilt `DatabaseModule`.
  `LedgerRepository(dagger.Lazy<CopperDatabase>, Set<LedgerListener>)` runs everything on `Dispatchers.IO`
  (D-033); `observeTransactionsBetween(start, end)`, `observeAccountTransactions(accountId)`, `transactionsBetween` (one-shot), `addAll` (one notify); calls each `LedgerListener` after a save or real delete (D-041).
- `app`: `MainActivity` (lock overlay; reads `AppLinks` extras in onCreate/onNewIntent → `NewEntryRequest`),
  `CopperApp` with `ShellNavigator`; tabs = features with a `startRoute`; bar hidden off tab roots.
  `featureRegistry` = Home, Transactions, Settings, CashWidget, BankSms, PaymentNotifications; `FeatureCatalogModule` provides `FeatureCatalog`.
  `MainActivity.onStart` calls `onAppOpened` on switched-on features with `hasAccess`.
- `feature/home`: `HomeViewModel` + `HomeScreen`: month totals, "Cash in hand" (hidden when the cash widget is off; uses
  `core/settings`), top 5 categories with bars, last 5, + button.
- `feature/transactions`: month list grouped by day (`TransactionsViewModel`, prev/next month, no future
  months), editor (`EditorViewModel`, `EditorScreen`, `TransactionForm`): amount, spent/received, account
  and category chips, date and time pickers, paid to / received from, note, save, delete with confirmation.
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
- `gradlew test assembleDebug` passes: 206 unit tests. On-device tests (`connectedDebugAndroidTest`): 3 pass.
- One GitHub repo (D-088, GUARDRAILS 10): `public` = https://github.com/Shivsn2468/copper, only via `tools/privacy/publish.sh`, when
  the owner asks. Never push a branch to it. History, branches and tags are on the laptop only. Actions build on every push (JDK 25).
- The phone's Copper is installed from this laptop (debug key in `%USERPROFILE%\.android`); GitHub APKs
  can't update it (D-031).
- Driving the phone: tap by text via `uiautomator dump` + `adb shell input tap`. The phone's own screen
  lock must be unlocked by the owner; never enter their PIN.
- `docs/EXPLAINER.md` is the owner's plain-English guide; update it every session (CLAUDE.md rule).

## Half-done
- None in progress. Sample notes:
- `samples/kotak.txt` (32) and `samples/jupiter.txt` (25), masked (amounts too), committed. Raw copy: `samples/raw/all.txt` (no OTPs) + key `samples/raw/mask-key.txt`, git-ignored, never
  commit. Re-run (Git Bash, repo root): `bash tools/samples/pull-sms.sh`, then
  `gawk -f tools/samples/classify.awk -f tools/samples/mask.awk samples/raw/all.txt` and `python tools/samples/fake_dates.py` (D-056, D-057).
  Never print raw text; read only masked files. Leak check: compare mask-key values with the masked files.
- Senders (D-058, D-059, owner-confirmed): match the middle only, `^[A-Z]{2}-KOTAKB(-[A-Z])?$` = Kotak,
  `^[A-Z]{2}-FEDBNK(-[A-Z])?$` = Jupiter. `-FEDOTP` never read;
  `-KOTAKD` (app alerts, no payments) left out. Kotak's own OTPs come from `-KOTAKB`: the parser must drop them.
- Still without a sample: refund, interest, Kotak ATM, Kotak card spend in a shop, any Jupiter/Federal credit.

## Known bugs: none known.

## Next step
Phase 8 (subscriptions and bills), or back to Phase 4 task 2: the owner chooses. Ask whether to
publish if that hasn't been answered. Budgets' carry-over shows after a month ends.

Paused: Phase 4 task 2 (parsers for amount, payee, UPI reference per app), in this session (owner: one session per
phase). Samples first (GUARDRAILS 5). Tools are built: the owner pays and leaves notifications in the
shade, then `bash tools/samples/pull-notifications.sh` (adb dumpsys, six packages only, sensitive/OTP left out,
counts only; appends to git-ignored `samples/raw/notifications.txt`) and
`gawk -f tools/samples/mask-notifications.awk samples/raw/notifications.txt` → `samples/notifications.txt`
(key `samples/raw/notification-mask-key.txt`; also masks every capitalised name not on its ALLOWED list).
Shared mask functions are in `tools/samples/mask-lib.awk` (`@include`d; SMS output unchanged). No adb route to
Android's notification history was found (`dumpsys notification_history` doesn't exist): only the shade works.
Notifications come only sometimes.
Ask the owner which apps they use when collecting samples; don't write it here. Lite and wallets get separate accounts (D-071) later; until then top-ups count as spending (D-075). The Jupiter app (`money.jupiter`)
isn't one of the six; its UPI payments are already caught by Federal Bank SMS. Jupiter credits are "Unrecognised" until a sample exists. Never commit
`samples/raw/` or the untracked "Personal expense tracker app plan.md".

## Later (ideas, not now)
- `material-icons-extended` makes the debug APK about 63 MB; R8 in release builds strips unused icons.
- `FeatureEntry` still needs home cards and jobs. Switching off a tab feature isn't supported yet (shared editor route).
- Custom categories must get ids from 1000 up explicitly (the categories table has no auto-increment).
- Release builds: check SQLCipher's bundled R8 rules keep working.
- Maybe: give CI a fixed debug key (a GitHub secret) so its APKs could update the phone's copy. Home reads "this month" when it opens; after midnight on the 1st it updates on the next fresh start.
- Phase 11: try removing WorkManager's `FOREGROUND_SERVICE` and `ACCESS_NETWORK_STATE` (D-040).
- Widget picker shows no preview picture yet (Glance 1.2: `providePreview`). If a Glance session is still live at midnight (rare), "today" updates on the next save instead.
- An SMS entry you delete can come back if it is within 10 minutes before the last catch-up's newest SMS
  (catch-up overlap). Phase 5's "ignore" is the better way to hide one.
- A screen listing remembered payees, to see or delete them. Rules by UPI ID, keyword, amount and account.
