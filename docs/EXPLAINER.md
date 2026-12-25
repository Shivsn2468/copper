# Copper, explained

*A plain-English guide to the app we are building, for someone making an app for the first time.
Claude Code updates it at the end of every session. Last updated: 25 December 2026 (Phase 10: backup and restore).*

---

## 1. What Copper is

Copper is a money tracker that runs only on your phone. When it is finished it will:

- notice every payment and refund from your Kotak and Jupiter accounts by reading the bank's SMS,
- notice money received in Jupiter from the Jupiter app's notification, because the bank sends no SMS for it,
- let you log cash spending from a home-screen widget in two taps,
- sort everything into categories (Food, Rent, Fuel, …) and show you where your money went,
- remind you before a subscription or bill is due,
- keep track of what friends owe you and what you owe them.

It has **no internet access at all**, so your data can never leave the phone unless you export it yourself.

We build it in **12 phases** (see `docs/PLAN.md`). Each phase ends with an app that works on your phone.

---

## 2. The big picture: how an Android app gets made

Think of it like baking from a recipe:

1. **We write the recipe** – text files of code, mostly in a language called **Kotlin**.
2. **A build tool follows the recipe** – a program called **Gradle** reads the code, checks it, and
   bakes it into one file: an **APK** (Android Package). An APK is to Android what a `.exe` is to Windows.
3. **The APK goes onto your phone** – Android Studio sends it over the USB cable and installs it.
4. **You tap the icon** – Android opens the app and runs our code.

Every time we change something, we repeat steps 2–4. Tests (section 7) run in step 2, so many mistakes
are caught before anything reaches your phone.

---

## 3. The tools on your laptop

| Tool | What it is, in everyday terms | Why we need it |
| --- | --- | --- |
| **Android Studio** | The workshop: an editor for code, plus buttons to build and run the app on your phone. Made by Google. | You press **Run** here to put the latest Copper on your phone. |
| **JDK** (Java Development Kit) | The engine that Kotlin and Gradle run on. Android Studio brings its own (version 25). | Without it nothing can be built. |
| **Android SDK** (Software Development Kit) | Google's parts box: the Android libraries and tools needed to make an app. Ours is in `C:\Android\Sdk`. | Gradle takes Android's building blocks from here. |
| **Gradle** | The baker that follows the recipe. It downloads libraries, compiles the code, runs the tests and produces the APK. | Turns our text files into an app. |
| **adb** (Android Debug Bridge) | The cable's translator: lets the laptop talk to your phone over USB. | Installs the app and runs tests on the phone. |
| **Git** | A time machine for the project. Every saved version (a **commit**) can be looked at or restored later. | Nothing is ever truly lost, and mistakes can be undone. |
| **GitHub** | An online copy of the project that anyone can read, at github.com/Shivsn2468/copper. It gets a clean copy of the files when you ask to publish; the full history is on your laptop only. | A copy of the latest published files, and the robot builder below. |
| **GitHub Actions** | A robot on GitHub that rebuilds and tests the app every time we upload changes. A green tick means "still works"; a red cross means "something broke". | Catches problems even if we forget to test. |
| **Claude Code** | Me: the assistant writing the code, running the builds and keeping these documents up to date. | Does the typing; you make the decisions. |

---

## 4. The language and the building blocks

**Kotlin** is the language Google recommends for Android. A tiny example from Copper:

```kotlin
val amount = Money(49_50)      // 49 rupees 50 paise, stored as 4950 paise
println(amount.format())       // prints ₹49.50
```

`val` means "a value that won't change", `Money(...)` makes a money amount, and `.format()` turns it into
text for the screen.

We don't write everything ourselves. We use **libraries**: ready-made, well-tested code from Google and
others. The exact versions are listed in one file, `gradle/libs.versions.toml`, so they never drift.

| Library | What it does for Copper |
| --- | --- |
| **Jetpack Compose** | Draws the screens. Instead of drawing pixels, we describe what should be on screen ("a title, then the amount, then a message") and Compose draws it, in light or dark mode. |
| **Material 3** | Google's design style: the shapes, fonts and colours. Copper takes its colours from your wallpaper. |
| **Room** | A filing cabinet for data. It stores transactions, accounts and categories in a database (a structured file on the phone) and lets us ask questions like "all spending in December". |
| **SQLCipher** | A lock on the filing cabinet. It encrypts the whole database file, so someone who copied it could read nothing. |
| **Android Keystore** | A safe built into the phone's hardware. It holds a key that can't be copied out, even by us. |
| **DataStore** | A small notebook for settings, such as "app lock: on, lock after 1 minute". Kept on the phone only. |
| **Biometric** | Google's library for asking "is this really you?": it shows Android's own fingerprint prompt, with your phone PIN as the fallback. Copper never sees your fingerprint; Android only says yes or no. |
| **Bouncy Castle** | A well-known collection of locks. Copper uses one of them, Argon2id, to turn your backup password into a key. |
| **ViewModel** | The helper behind a screen that holds its data and survives the phone being turned sideways. The Settings screen has one. |
| **Hilt** | An automatic assembler. When a part of the app needs the database, Hilt hands it over, so parts don't have to build each other. |
| **KSP** | A helper that writes repetitive code for Room and Hilt while the app is being built. |
| **JUnit**, **Robolectric** | Testing tools. JUnit runs checks; Robolectric pretends to be an Android phone so database checks can run on the laptop. |

---

## 5. How the project is organised

The project is split into **modules**: separate boxes of code, each with one job. A box may use the boxes
below it, never the ones beside it. That keeps each feature removable without breaking the others.

```text
                 app  (the shell: starts Copper, the lock screen, the navigation)
                  │
      ┌───────────┴──────────────┐
 feature/home  feature/transactions  feature/settings  feature/widget   (one box per feature)
      │                          │
      ├── core/designsystem      colours, fonts, category icons
      ├── core/feature           the "plug" every feature fits into
      ├── core/database          the encrypted filing cabinet
      ├── core/security          the keys that lock it, and the app lock
      ├── core/settings          the settings notebook
      └── core/model             the basic ideas: money, transaction, account, category

 feature/sorting        puts payments into categories, and remembers your choices
 feature/insights       adds up spending by category and by who you paid
 feature/budgets        monthly limits, and an alert when one is nearly used up
 feature/bills          finds subscriptions, keeps your bills, and reminds you before each one
 feature/lending        who owes whom: loans, split bills and settling up
 feature/search         finds payments, and saves a list as a file
 feature/backup         saves everything in one locked file, and brings it back
 feature/statements     adds payments Copper missed, from a Kotak statement
 capture/sms            reads bank SMS and says what each one means
 capture/notifications  reads "money received" from the Jupiter app's notification (Phase 4)
```

`core` boxes hold shared foundations; `feature` boxes hold things you see and use; `capture` boxes turn
messages from outside (bank SMS and the Jupiter app's notifications) into transactions.

---

## 6. What each file does

You never need to edit these by hand, but here is what they are when you see them.

### Project-wide files (top folder)

| File | What it does |
| --- | --- |
| `settings.gradle.kts` | The list of modules (boxes) in the project. |
| `build.gradle.kts` | Tells Gradle which plugins (build helpers) exist in the project. |
| `gradle/libs.versions.toml` | The shopping list: every library and its exact version, in one place. |
| `gradle.properties` | Gradle's settings, such as how much memory it may use. |
| `gradle/gradle-daemon-jvm.properties` | Tells Gradle to run on JDK 25. Android Studio created it. |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/` | The **Gradle wrapper**: downloads the right Gradle version automatically, so every computer builds the same way. `.bat` is the Windows version. |
| `local.properties` | Where the Android SDK is on *this* laptop. Not uploaded to GitHub. |
| `.gitignore` | Files Git must never save, such as build output, passwords, signing keys and real SMS. |
| `.gitattributes` | Tells Git how to treat line endings so Windows and Linux agree. |
| `.github/workflows/build.yml` | Instructions for the GitHub Actions robot: set up JDK 25, test, build, keep the APK for 14 days. |
| `CLAUDE.md` | Permanent rules Claude Code reads at the start of every session, e.g. "never add internet access". |
| `.claude/commands/start.md`, `wrap-up.md` | The `/start` and `/wrap-up` routines that begin and end each session. |
| `samples/kotak.txt`, `samples/jupiter.txt` | Real bank SMS with every private detail swapped for a fake one. The SMS readers of Phase 3 are tested against them. |
| `samples/raw/` | The real, unmasked messages and the real-to-fake key. Only on this laptop: Git ignores the folder, so it is never saved to GitHub. |
| `tools/samples/pull-sms.sh` | Copies bank SMS from the phone over the USB cable, leaving OTPs on the phone. Shows counts, never text. |
| `tools/samples/classify.awk`, `mask.awk` | Sort the copied messages into rough types, pick a few of each and write the masked files. `awk` is a small text-processing tool that comes with Git. |
| `tools/samples/fake_dates.py` | Gives every masked message made-up dates and times. Run after the masking scripts. |
| `tools/privacy/check.py`, `publish.sh` | Look for personal details in what is about to be made public, and upload a clean copy only if there are none. |
| `tools/samples/mask-lib.awk` | The masking rules themselves (fake UPI IDs, account digits, amounts, references, your name), shared by the SMS and notification maskers. |
| `tools/samples/pull-notifications.sh` | Copies the Jupiter app's notifications that are in your phone's pull-down shade right now. Leaves out OTPs, never shows text, and skips ones already copied, so it can be run after each payment. Android keeps no history it can read, so leave Jupiter's notifications in the shade until they're copied. |
| `tools/samples/mask-notifications.awk` | Picks a few notifications of each kind per app and writes `samples/notifications.txt`, masked like the SMS, plus every name (people and shops) swapped for "PERSON A", "PERSON B"… |

### The documents in `docs/`

| File | What it holds |
| --- | --- |
| `EXPLAINER.md` | This guide. |
| `PLAN.md` | The full plan: features, security, the 12 phases. |
| `PROGRESS.md` | Every task as a checkbox: `[x]` done, `[~]` started, `[ ]` not yet. |
| `MEMORY.md` | Where things stand right now, for Claude Code to read first. |
| `DECISIONS.md` | Every decision with its reason, numbered D-001, D-002, … |
| `GUARDRAILS.md` | Rules that stop Claude Code guessing or drifting off task. |
| `SESSION_LOG.md` | One line per working session: what was done. |

### `app` – the shell

| File | What it does |
| --- | --- |
| `app/build.gradle.kts` | Settings for the app itself: its ID (`com.copper.tracker`), version, and which boxes it uses. |
| `AndroidManifest.xml` | The app's ID card for Android: its name, icon, the screen to open first, and what it may do. It **removes** internet permission, switches off Android's cloud backup, and asks for permission to use the fingerprint prompt. (Since Phase 2, the widget's helper library adds four quiet permissions of its own; see D-040. Since Phase 3, `capture/sms` adds reading and receiving SMS, asked for only when you switch on Bank SMS.) |
| `CopperApplication.kt` | The very first thing that starts when Copper opens; it switches Hilt on. |
| `MainActivity.kt` | The window the app lives in. It applies Copper's theme, shows the app, and tells the app lock when you leave and come back. While locked, it puts the lock screen on top. When a widget button opens Copper, it notices which category was tapped and asks for the add screen. |
| `DailyCheck.kt` | Copper's one **daily job**. Android starts it at about 9 in the morning; it asks each feature that needs it to look at its dates (Bills, and Lend and borrow), plans the next morning, and ends. With no bills and no loan reminders there is no job. |
| `LockScreen.kt` | The "Copper is locked" screen with the Unlock button. It asks for your fingerprint as soon as it appears. |
| `res/xml/data_extraction_rules.xml` | Tells Android to copy **nothing** of Copper's when backing up or moving to a new phone. |
| `CopperApp.kt` | The frame around every screen: the bottom bar (Home, Transactions, Settings) and moving between screens. It builds itself from the feature list (features without a screen, like the widget, get no tab), and it carries out "open the editor" when Home or the widget asks, because features never call each other directly. |
| `FeatureRegistry.kt` | The list of features plugged into the app: Home, Transactions, Settings and the cash widget. It also hands Settings this list, so Settings can show a switch for each feature you may turn off. |
| `res/values/strings.xml` | Text shown to you: the app's name and the lock screen's words. All text lives in files like this. |
| `res/values/themes.xml`, `values-night/themes.xml` | The colours shown for a split second while the app starts (light and dark). |
| `res/drawable/ic_launcher_foreground.xml`, `res/mipmap-anydpi/ic_launcher.xml`, `res/values/colors.xml` | The temporary app icon: a copper-coloured coin with a ₹ sign. The final icon comes in Phase 11. |

### `core/model` – the basic ideas

Plain Kotlin with no Android in it, so it's quick to test.

| File | What it does |
| --- | --- |
| `Money.kt` | Money as whole **paise** (₹49.50 = 4950). Writes amounts the Indian way (₹1,23,456), and reads what you type ("1,250.5" becomes ₹1,250.50), refusing anything that isn't a sensible amount. |
| `Grouping.kt` | Sorts a month's entries into days, and adds up spending per category for Home's "Where it went". |
| `Transaction.kt` | One payment or receipt: amount, debit or credit, account, category, date and time, merchant, note, where it came from (manual, SMS, …). |
| `Account.kt` | Where money sits. Starts with Kotak, Jupiter and Cash. |
| `Category.kt` | The 18 spending and 5 income categories from the plan, plus "Family and friends" for money sent and for money received, each with a fixed number. |
| `Rule.kt` | How automatic sorting will work in Phase 5, e.g. "Swiggy → Food". |
| `Person.kt` | Someone you lend to or borrow from: a name you typed, and the day to remind you, if any. |
| `Debts.kt` | The sums behind "Lend and borrow": what someone owes, fair shares of a bill, and which new payment looks like someone settling up. Plain logic, tested. |
| `Month.kt` | What "this month" means (1st to the last day, Indian time), and how to add up spent and received. |
| `Bill.kt` | A bill: its name, amount, due day, monthly or yearly, and how early to remind you. Also works out due dates (the 31st in a short month) and which one a payment belongs to. |
| `Budget.kt` | A monthly limit: for which category (or all spending), from which month, how much, and whether leftovers carry over. |
| `Otp.kt` | Spots one-time passwords and secret codes ("OTP", "verification code", "do not share"), so bank SMS and payment notifications holding one are dropped before anything reads them. Shared by both capture boxes. Plain logic, tested. |
| `OwnTransfers.kt` | Spots your own money moving from Kotak to Jupiter: the same amount out of one and into the other within 5 minutes. Plain logic, tested. |
| `Doubles.kt` | How close in time two records of the same amount must be to count as one payment. Shared by both capture boxes. |
| `Cash.kt` | Your **cash in hand**: every cash entry ever, money in minus money out. ATM withdrawals add to it; entries you marked "ignored" never count. Also works out the one "Cash count" entry that makes it match the cash you counted. Plain logic, tested. |

### `core/designsystem` – the look

| File | What it does |
| --- | --- |
| `Theme.kt` | Copper's colours, taken from your wallpaper, in light and dark. Received money is green. |
| `Type.kt` | Fonts. Amounts use digits of equal width so columns of numbers line up. |
| `CategoryStyle.kt` | One fixed colour and icon per category, used everywhere. |
| `Ledger.kt` | Pieces Home and Transactions share: one transaction row, category names and icons ("Not sorted yet" for none, "Transfer" for an ATM withdrawal or cash count), and amounts shown green with a "+" when received. |
| `res/values/strings.xml` | The category names you see, e.g. "Food and dining". |

### `core/feature` – the plug

| File | What it does |
| --- | --- |
| `FeatureEntry.kt` | The shape every feature must have (a name, an icon, its screens if it has any, whether you may switch it off, the Android permissions it needs, and any **special access** such as notification access, which only you can grant on a page of Android's settings), so the app can plug it in or leave it out. It also lists the ways a feature may ask to go somewhere else ("open the editor", "show all transactions", "go back"), so Home can open the editor without knowing where it lives, and the message the widget's quick-add sheet sends ("More") to open Copper's add screen with what you typed already filled in. It also keeps a short list of feature names one feature checks for another (Home asks "is the cash widget switched on?"). |
| (in the same file) `DailyChecks` | How a feature says "I need the daily job" or "I don't any more". |

### `core/security` – the keys

| File | What it does |
| --- | --- |
| `AndroidKeystore.kt` | Creates and fetches Copper's key inside the phone's hardware safe. |
| `AesGcmKeyWrapper.kt` | Locks and unlocks a small secret with that key. Any change to the locked bytes is detected. |
| `DatabasePassphrase.kt` | Makes the database's password on first launch, stores it only in locked form, and refuses to make a new one if the old one is lost (see section 8). |
| `AppLockPolicy.kt` | The rules for when Copper locks (see section 8). Plain logic, fully tested. |
| `AppLockController.kt` | Applies those rules while the app runs, and tells the screen whether it is locked. |
| `BackupCipher.kt` | Locks a backup file with your password and opens it again. Tells a wrong password from a damaged file. |
| `DeviceCheck.kt` | Shows Android's fingerprint prompt (PIN as fallback) and reports yes or no. Also checks whether your phone has a screen lock at all. |

### `core/settings` – the settings notebook

| File | What it does |
| --- | --- |
| `SettingsRepository.kt` | Reads and saves settings: is the app lock on (starts off), how long before it locks again (starts at 1 minute), and which features you switched off (all start on). |
| `SettingsModule.kt` | Tells Hilt where the settings file lives. |

### `core/database` – the filing cabinet

| File | What it does |
| --- | --- |
| `Entities.kt` | The layout of each table (drawer): accounts, categories, transactions, rules, people, budgets, the budget alerts already given, bills, what happened to each bill in each month, payments you said weren't for a bill, and names you dismissed. New in Phase 9: who each loan is with, reminders to settle up, names linked to a person, and payments you said weren't a repayment. |
| `Daos.kt` | The questions we can ask the cabinet, e.g. "all transactions in this month, newest first", or "every entry ever on the Cash account" (for cash in hand). |
| `CopperDatabase.kt` | Opens the cabinet with SQLCipher's lock. |
| `Migrations.kt` | The steps that update an older database without losing anything. The first one adds the two budget tables, the second one the four bill tables, the third one the four lending tables. |
| `BudgetRepository.kt` | The front desk for budgets: reads and changes limits, and remembers which alerts you already got. It never touches payments. |
| `BillRepository.kt` | The front desk for bills: adds, changes and removes them, and notes which are paid. It never touches payments. |
| `LendingRepository.kt` | The front desk for loans: people, what is marked with them, and taking a mark off again. |
| `DatabaseDump.kt` | Takes everything out of the cabinet for a backup, and puts it back: all of it or nothing. Brings a backup from an older Copper up to date first. |
| `BackupRepository.kt` | The front desk for those two jobs. |
| `Seeding.kt` | Puts the default accounts and categories in on first open, and adds any missing ones later. |
| `Mapping.kt` | Translates between how data is stored and how the rest of the app uses it. |
| `LedgerRepository.kt` | The one front desk every feature uses to read or change your transactions. After every save or delete it rings a bell for anyone listening (see the next line). |
| `LedgerListener.kt` | The "bell": anything outside the app's screens, like the widget, can sign up to hear "the ledger just changed" and refresh itself. This is how Copper updates without checking on a timer. |
| `DatabaseModule.kt` | Tells Hilt how to unlock and open the database when something asks for it. |
| `schemas/.../1.json` to `4.json` | Snapshots of each version of the table layout, kept so changes can be tested safely. Version 2 added budgets, version 3 bills, version 4 lending. |
| `src/sharedTest/OldVersion.kt` | Builds a database of any older version for the tests, on the laptop and on the phone. |

### `feature/home` – the Home screen

| File | What it does |
| --- | --- |
| `HomeScreen.kt` | Draws Home: this month's spent and received, your **Cash in hand** (only while the cash widget is on), "Where it went" (your top 5 spending categories with bars), a "Budgets" card, a "Bills" card with the next due date and a "Lend and borrow" card with what is owed (while those are on), your last 5 entries, and the + button. |
| `HomeViewModel.kt` | The helper behind Home: reads this month's entries and works out the totals, and adds up your cash in hand. It reads the settings to see whether the cash widget is switched on. |
| `HomeFeature.kt` | Plugs Home into the app. |
| `res/values/strings.xml` | Home's text. |

### `feature/transactions` – the list and the add/edit screen

| File | What it does |
| --- | --- |
| `TransactionsScreen.kt` | The Transactions tab: one month at a time (arrows to move), its totals, and every entry grouped by day. The magnifying glass opens search. |
| `TransactionsViewModel.kt` | The helper behind it: which month you're looking at, and its entries. |
| `EditorScreen.kt` | The add/edit screen: amount, Spent or Received, account, category, date and time, who you paid, a note, Save, and Delete (with a "are you sure?" question). "Lent, borrowed or split" saves the entry and opens the marking screen. |
| `EditorViewModel.kt` | The helper behind it: loads an entry to edit, saves, deletes. A new entry can arrive already filled in: account, category, amount, spent or received, and note (from the quick-add sheet's "More"). |
| `TransactionForm.kt` | What you've typed so far, and how it becomes a saved entry. Plain logic, tested. |
| `TransactionsFeature.kt` | Plugs both screens into the app. |
| `res/values/strings.xml` | Their text. |

### `feature/settings` – the Settings screen

| File | What it does |
| --- | --- |
| `SettingsScreen.kt` | Draws Settings: the **App lock** switch and, when it's on, **Lock again after**; then **Features**, with a switch for each feature you may turn off (today: **Cash widget**, **Bank SMS**, **Payment notifications**). A feature shows on only while Android has granted what it needs; for special access it opens Android's page for it. |
| `SettingsViewModel.kt` | The helper behind the screen: reads and saves the settings, and tells a feature when you switch it off or on. |
| `SettingsFeature.kt` | Plugs Settings into the app, which is why the bar at the bottom shows a Settings tab. |
| `res/values/strings.xml` | Settings' text. |

### `feature/widget` – the cash widget on your home screen

| File | What it does |
| --- | --- |
| `CashWidget.kt` | Draws the widget: "Cash today ₹X", "In hand ₹Y", a round **+** button and four category buttons. Tapping "In hand" opens the sheet as "Cash in hand", to type what's really in your wallet. Tapping the amount opens Copper; a category button or **+** opens the quick-add sheet. When switched off, it says "Cash widget is off". |
| `CashSummary.kt` | The sums behind it: today's cash spending, and your four most-used cash categories in the last 60 days. Plain logic, tested. |
| `CashWidgetReceiver.kt` | The doorway Android uses to ask the widget to draw. Also the midnight alarm that sets "today" back to ₹0. |
| `CashWidgetFeature.kt` | Plugs the widget into the app (no tab, but a switch in Settings), and signs it up for the ledger's "something changed" bell. |
| `QuickAddActivity.kt` | The quick-add sheet's window: see-through, over your home screen, kept out of the Recent apps list. Its helper (`QuickAddViewModel`) holds what you type and saves it. Leaving the sheet closes it without saving. |
| `QuickAddScreen.kt` | Draws the sheet: the category (or "Add cash" for **+**), the amount with the number keyboard open, and Save. For **+** also Spent / Received / ATM, every category and a note. "More" opens the full add screen (not for ATM). The "Cash in hand" version shows what Copper expects and a box for what you counted. |
| `QuickAddForm.kt` | What you've typed in the sheet and how it becomes a cash entry, timed now: spending, money received, or an ATM withdrawal. Also reads a counted amount, where ₹0 is allowed. Plain logic, tested. |
| `AndroidManifest.xml` | Tells Android "Copper has a widget" and where its description is, and lists the quick-add sheet (which only Copper's own widget can open). |
| `res/values/themes.xml` | Makes the sheet's window see-through, so your home screen shows behind it. |
| `res/xml/cash_widget_info.xml` | The widget's size (4 × 2 squares, resizable) and **no timer**: `updatePeriodMillis="0"`. |
| `res/layout/cash_widget_loading.xml` | The "Loading…" shown for a moment before the numbers appear. |
| `res/values/strings.xml` | The widget's and the sheet's text. |

### `feature/sorting` – sorting payments into categories

| File | What it does |
| --- | --- |
| `SortScreen.kt` | The "Sort payments" list: each name that still needs a category, with how many payments and the total. Tapping one shows the categories, a "Do this for new payments too" switch, and each payment. |
| `SortViewModel.kt` | The helper behind the screen: groups the waiting payments and saves what you pick. |
| `SortingFeature.kt` | Plugs sorting into the app: its switch in Settings, its screen, and sorting when you open Copper. |
| `res/values/strings.xml` | The screen's words. |

The rules themselves are in `core/model/Sorting.kt` (plain logic, tested), and what you taught Copper is kept in
the encrypted database.

### `feature/insights` – spending by category

| File | What it does |
| --- | --- |
| `Spending.kt` | The sums: which days a month, three months or a year covers, what was spent in each month, and each category's share. Plain logic, tested. |
| `Comparison.kt` | Works out which days of last month to compare with, and how much was spent then in each category. Plain logic, tested. |
| `Payees.kt` | Adds up what each shop or person was paid. Plain logic, tested. |
| `SpendingViewModel.kt` | The helper behind the screen: remembers the period and the category or name you picked, and reads those payments. |
| `SpendingScreen.kt` | The "Spending by category" screen. |
| `InsightsFeature.kt` | Plugs it into the app, with its switch in Settings. |
| `res/values/strings.xml` | The screen's words. |

### `feature/search` – finding payments, and saving a list as a file

| File | What it does |
| --- | --- |
| `SearchFilters.kt` | Decides which payments match what you typed and the filters you set. Plain logic, tested. |
| `CsvFile.kt` | Turns a list of payments into the text of a CSV file. Plain logic, tested. |
| `SearchViewModel.kt` | The helper behind the screen: reads your payments, applies the filters, and writes the file to the place you chose. |
| `SearchScreen.kt` | The search screen: the box, the filter buttons, the totals, the list, and "Save as file" with its warning. |
| `SearchFeature.kt` | Plugs it into the app, with its switch in Settings. |
| `res/values/strings.xml` | The screen's words, and the column names in the file. |

### `feature/budgets` – monthly limits and alerts

| File | What it does |
| --- | --- |
| `BudgetSums.kt` | The sums: spent, left, carried over, and whether 80% or 100% is reached. Plain logic, tested. |
| `BudgetKeeper.kt` | Hears the ledger's "bell" after each save and decides whether you should be told, once per threshold per month. Also saves the limits you set. |
| `BudgetNotifications.kt` | Shows the alert, without any amounts, and only if you allowed notifications. |
| `BudgetsViewModel.kt` | The helper behind the screen. |
| `BudgetsScreen.kt` | The "Budgets" screen: a bar per budget, and the pop-ups to add, change or remove one. |
| `BudgetsFeature.kt` | Plugs it into the app, with its switch in Settings. |
| `AndroidManifest.xml` | Asks for Android's permission to show notifications. |
| `res/drawable/ic_budget_alert.xml` | The small coin icon in the status bar. |
| `res/values/strings.xml` | The screen's and the alerts' words. |

### `feature/bills` – subscriptions and bills

| File | What it does |
| --- | --- |
| `RepeatFinder.kt` | Finds payments that repeat every month or year. Plain logic, tested. |
| `BillMatching.kt` | Decides which payment pays which bill, when to ask you instead, and which reminders are due. Plain logic, tested. |
| `BillForm.kt` | Checks what you type on the add/edit screen. |
| `BillKeeper.kt` | Hears the ledger's "bell" and ticks off paid bills, and gives reminders when the daily job asks. Also carries out what you tap. |
| `BillNotifications.kt` | Shows a reminder: name and date, never the amount. |
| `BillsViewModel.kt` | The helper behind both screens. |
| `BillsScreen.kt` | The "Bills" screen: your bills, suggestions, questions and dismissed names. |
| `BillEditor.kt` | The screen to add, change or remove a bill. |
| `BillsFeature.kt` | Plugs it into the app, with its switch in Settings. |
| `AndroidManifest.xml` | Asks for Android's permission to show notifications. |
| `res/drawable/ic_bill_reminder.xml` | The small calendar icon in the status bar. |
| `res/values/strings.xml` | The screens' and the reminders' words. |

### `feature/lending` – lend and borrow

| File | What it does |
| --- | --- |
| `PeopleScreen.kt` | The "Lend and borrow" screen: questions about likely repayments, both totals, and the people. |
| `PersonScreen.kt` | One person's page: balance, history, pick a payment, cash, "they paid for me", clear, and a reminder. |
| `MarkScreen.kt`, `MarkViewModel.kt` | The screen that marks one payment as lent, borrowed or split, and the helper behind it. |
| `MarkForm.kt` | What you've chosen there, and how it is shared out to the paisa. Plain logic, tested. |
| `LendingViewModel.kt` | The helper behind the first two screens. |
| `Parts.kt` | Small pieces the three screens share. |
| `LendingKeeper.kt` | Carries out every change, and gives reminders when the daily job asks. |
| `LendingNotifications.kt` | Shows the reminder, with no name and no amount. |
| `LendingFeature.kt` | Plugs it into the app, with its switch in Settings. |
| `AndroidManifest.xml` | Asks for Android's permission to show notifications. |
| `res/drawable/ic_lending_reminder.xml` | The small icon in the status bar. |
| `res/values/strings.xml` | The screens' and the reminder's words. |

### `feature/backup` – backup and restore

| File | What it does |
| --- | --- |
| `BackupScreen.kt` | The "Backup and restore" screen and its password boxes. |
| `BackupViewModel.kt` | The helper behind it: writes the file where you chose, reads it back to check it, and opens one you pick. |
| `BackupKeeper.kt` | Makes a backup, restores one, and keeps the copy that lets you undo a restore. |
| `BackupContents.kt` | What is inside a backup: everything in the database, which features are off, and how far bank SMS were read. |
| `BackupReminder.kt` | Decides when a month has passed and shows the reminder. |
| `BackupFeature.kt` | Plugs it into the app, with its switch in Settings. |
| `AndroidManifest.xml`, `res/` | The notification permission, the small icon and the words. |

### `feature/statements` – adding from a bank statement

| File | What it does |
| --- | --- |
| `KotakStatement.kt` | Reads Kotak's statement file and checks that its balances add up. |
| `Comparison.kt` | Compares the statement with Copper: already there, new, or not sure. |
| `StatementKeeper.kt` | Adds the payments you ticked, after comparing once more. |
| `StatementsViewModel.kt`, `StatementsScreen.kt` | The screen with the list and its tick boxes, and the helper behind it. |
| `StatementsFeature.kt`, `res/` | Plugs it into the app, with its switch in Settings, and the words. |

`samples/kotak-statement.csv` is a made-up statement with the real layout; the tests read it. `tools/statements/mask.py` made it from
your real one without showing it, and `shape.py` shows only a file's layout.

### `app/src/trial` – Copper Test

A second app called **Copper Test** that sits next to the real one, with its own key and its own empty database. It proves that a
restore works on a freshly installed app without touching your Copper. It was removed from your phone after your check, and can be
built again whenever a restore needs testing. `TrialActivity.kt` exists only there: it adds made-up data
and compares two databases without showing what is in them.

### `capture/sms` – the bank SMS readers

| File | What it does |
| --- | --- |
| `SmsReading.kt` | The possible answers for one bank SMS: a **payment** (money out or in, how much, how: UPI, card, ATM, NEFT, IMPS; who with; its reference numbers; whether it's a reversal), **skipped** (with the reason: OTP, failed, mandate, advance notice, or not about money), or **unrecognised**. Also the list of banks and the shape every bank's reader must have. |
| `SmsReader.kt` | The front door: looks at the sender name, picks Kotak's or Jupiter's reader, or ignores the SMS if it's from anyone else. |
| `SmsRules.kt` | The checks both banks share, in order: OTPs out first, then failed payments, mandates and "will be debited" notices; then the bank's own wordings; anything left that mentions an amount and money moving is "unrecognised". |
| `KotakParser.kt` | Kotak's wordings: UPI sent and received, NEFT and IMPS money in, reversals, card spends, card Auto-Pay, government transfers. |
| `JupiterParser.kt` | Federal Bank's wordings for Jupiter: UPI sent, card spends ("spent@"), ATM withdrawals ("withdrawn@"), online card payments. |
| `SmsEntries.kt` | Turns a read SMS into ledger entries: one per payment, two for an ATM withdrawal (out of the bank, into Cash). Leaves out anything already saved. Plain logic, tested. |
| `SmsCapture.kt` | Does the saving, one batch at a time: for a new SMS, and when catching up from the inbox. Remembers how far it has read. |
| `SmsInbox.kt` | Asks the phone for Kotak's and Federal Bank's SMS since a given time, and only theirs. |
| `SmsReceiver.kt` | The doorway Android uses the moment an SMS arrives. Drops anything not from the two banks at once. |
| `BankSmsFeature.kt` | Plugs "Bank SMS" into the app: its switch in Settings, the SMS permission it needs, reading this month when you switch it on, catching up when you open Copper, and the "Unrecognised messages" link under the switch. |
| `OlderPayments.kt` | Works out which payments from earlier in the year aren't in Copper yet. Plain logic, tested. |
| `OlderPaymentsScreen.kt` | The "Add older payments" screen: shows how many it found, and adds them when you tap the button. |
| `Unrecognised.kt` | Picks the bank SMS from the last 60 days that mention money but no reader understood, newest first. Reads them fresh from your inbox; keeps nothing. Plain logic, tested. |
| `UnrecognisedScreen.kt` | The "Unrecognised messages" screen: each one's sender, date and text, or "None" when every SMS was read. |
| `AndroidManifest.xml` | Asks for the two SMS permissions (read and receive; never send) and lists the receiver, which only Android's SMS system can call. |
| `res/values/strings.xml` | The switch's name and description, and the "Unrecognised messages" screen's words. |
| `build.gradle.kts` | Also tells the tests where the `samples` folder is. |

### `capture/notifications` – the Jupiter notification reader (Phase 4)

| File | What it does |
| --- | --- |
| `PaymentNotification.kt` | Decides whether Copper looks at a notification: only from the Jupiter app, only if it has words, and never if anything in it looks like a one-time password. Plain logic, tested. |
| `JupiterReader.kt` | Knows Jupiter's "Money Credited" wording and picks out the amount. Any other wording is ignored. Plain logic, tested. |
| `NotificationEntries.kt` | Turns it into one "received" entry in Jupiter, unless that money is already saved. Plain logic, tested. |
| `NotificationCapture.kt` | Does the saving, one at a time, when a notification arrives. |
| `PaymentNotificationListener.kt` | The doorway Android uses when a notification arrives. Its first check is which app sent it: anything not from Jupiter is dropped before its words are read. |
| `PaymentNotificationsFeature.kt` | Plugs "Jupiter notifications" into the app: its switch in Settings, the "Notification access" page it opens, and turning the listener off completely when you switch the feature off. |
| `AndroidManifest.xml` | Lists the listener, which only Android itself can connect to. No new permission: notification access is granted on Android's own settings page. |
| `res/values/strings.xml` | The switch's name and description, and the listener's name on Android's page. |

### Test files

Every folder named `src/test` holds tests that run on the laptop; `src/androidTest` holds tests that
run on your phone. They are listed in section 7.

### Files every module has

Each module folder has its own `build.gradle.kts`, which says what kind of box it is and which libraries
and other boxes it uses.

---

## 7. How we know it works: tests

A **test** is a small program that uses the real code and checks the answer, like a calculator that checks
its own sums. If any check fails, the build stops.

| Kind | Where it runs | What ours check |
| --- | --- | --- |
| Unit tests (384) | On the laptop, and on GitHub after every upload | Money formatting and reading typed amounts; category colours are readable; month boundaries at midnight; grouping by day in Indian time; totals and "Where it went" ignore transfers and ignored entries; locking the key and spotting tampering; the database saves and reads every field; every app-lock rule; settings are saved and read back; the add/edit form keeps what it should when you edit. *New in Phase 2:* the widget's "Cash today" counts only today's cash spending; its buttons pick your most-used categories and fill gaps sensibly; the ledger rings its bell after each save and delete (and a broken listener can't spoil a save); feature switches are saved; the quick-add sheet saves cash entries timed now with the right category, refuses ₹0 and amounts over ₹10 crore, and hands what you typed to the full add screen. *New in task 3:* cash in hand adds money in and takes money out, counts ATM withdrawals and skips ignored entries and other accounts; a cash count always makes the balance exactly what you counted (₹0 included); ATM withdrawals are saved as transfers with no category. *New in Phase 3:* every one of the 57 masked bank SMS in `samples/` reads exactly as expected (amount, direction, method, who with, reference); every sample has an expected answer, so a new sample without one fails; OTPs are skipped even when they mention money; unknown money messages are "unrecognised"; only `KOTAKB` and `FEDBNK` senders are read. A payment SMS becomes one entry timed when it arrived; the same SMS seen twice, or a payment already saved (same UPI number, or same amount within 2 minutes), adds nothing; two payments with different UPI numbers both count; an ATM withdrawal adds bank-out and cash-in transfers, skipping the cash side if you added it from the widget that day; a reversal is money in; the "Unrecognised" list shows only bank SMS no reader understood, newest first, and looks back 60 days. *New in Phase 4:* only the Jupiter app gets through (not look-alikes, not the Kotak app, not payment apps); the masked Jupiter sample reads as expected and other wordings are ignored; the same notification twice, or a bank SMS for the same money, adds nothing; Kotak out and Jupiter in within 5 minutes become a transfer in either order, but not for a shop, a sorted payee or an ATM withdrawal; a match you undo stays undone; anything that looks like an OTP is dropped wherever it appears in a notification; a notification with no words is ignored; the longer expanded text is used when there is one. *New with sorting:* payments group by payee whatever the spelling; your choice beats the known shops; a spending choice never touches money received; putting a wrong choice right moves only that payee's payments; ordinary names aren't mistaken for shops; one UPI number out of one account and into another is a transfer. *New with budgets:* 80% and 100% are reached exactly there, not a paisa before; each alerts once a month, even if payments are saved at the same moment; older payments never alert and a big import gives one notification; leftovers carry over only when switched on; an alert never shows an amount; updating the old database keeps every row. *New with search:* three months are whole months, also across a new year; one name in different spellings is added together; every word you type must match; an amount is found with or without paise; the days you choose are both included; the columns in a saved file add up to the totals on the screen; commas and quotes in a name don't break the file, a name can't act as a formula, and UPI numbers stay out. *New with bills:* a weekly shop is never suggested, a real monthly payment is; the 31st falls on the last day of a short month and comes back; every day belongs to one due date only; one payment pays one bill, the closest in amount; "not this payment" is remembered; deleting a payment opens its bill again; a reminder comes once, also after a missed check; it never shows an amount; there is one daily job, at nine, and none without bills. *New with lending:* a loan is neither spending nor income, and of a split bill only your share counts; shares always add up to the payment, to the paisa; taking a mark off puts the payment back as it was; a likely repayment is asked about, never decided; a reminder comes once and names nobody. *New with backups:* a backup restored into an empty Copper gives identical data in all 15 tables; backups from every older version are brought up to date; a wrong password, a file cut short or changed anywhere, or a restore that fails halfway changes nothing; a restore can be undone; the password lock gives the exact result its published standard prints; the reminder comes once a month. *New with statements:* every row of a made-up statement is read; a statement with a row missing, changed or cut off is refused; a payment that is already there is never added twice, and two equal payments are never taken for one. |
| On-device tests (8) | On your phone over USB | The phone's hardware key works; the database file on the phone is really encrypted and the wrong key is refused; encrypted databases of every older version update without losing a payment; a backup goes from one encrypted database into another unchanged; the password lock takes about a second and a half on your phone. |
| You, on the phone | Your hands | The final check for every phase: does it look and behave right? |

---

## 8. What we have built so far, and how it works

### Phase 0 – the skeleton (done, saved as `phase-0`)

An app that opens on your phone and shows an empty Home screen, in your wallpaper's colours, in light and
dark mode. It can't use the internet, and Android's cloud backup is switched off so your data is never
copied to Google's servers.

**What happens when you tap the Copper icon:**

1. Android reads the manifest, finds `CopperApplication` and starts it. Hilt switches on.
2. Android opens `MainActivity`, the app's window.
3. `MainActivity` applies the Copper theme and shows `CopperApp`.
4. `CopperApp` reads the feature list, finds Home and Settings, puts them in the bottom bar, and shows `HomeScreen`.
5. *(Since task 3)* If you switched the app lock on, `MainActivity` covers everything with the lock screen
   until your fingerprint or PIN is accepted.

### Phase 1 – the ledger and security (done)

**Task 1: the data model (done).** The basic ideas: money, transactions, accounts, categories, rules,
people. They check themselves: a transaction of ₹0 or a wrong UPI reference number is refused straight away.

**Task 2: the encrypted database (done).** How the locking works, as an analogy:

- Your data sits in a **filing cabinet** (the database) with a strong lock (SQLCipher).
- The cabinet's **key** is a long random password, made once on first launch.
- That key is never left lying around. It is kept in a **locked box**, and the locked box's key lives in the
  phone's **hardware safe** (the Keystore), which nothing can copy out.
- To open the cabinet, Copper asks the safe to open the box, takes out the key and unlocks the cabinet.

So someone with a copy of Copper's files gets a locked cabinet and a locked box, and no way to open either.

Two choices worth knowing:

- **The safe opens even when your phone is locked.** Bank SMS often arrive while the phone is in your pocket,
  and Copper must be able to save them. The optional app lock (task 3) guards the screens instead.
- **If the key is ever lost, Copper stops instead of starting fresh.** Starting fresh would make your history
  look gone. Stopping keeps the cabinet untouched so the problem can be fixed.

**Tasks 4 and 5: default accounts and categories (done).** Kotak, Jupiter, Cash and all the categories (23 then, 25 now) are put
into the database automatically.

The screens that use the database arrived in task 6 (below).

**Task 3: the optional app lock (done, checked on your phone).** A **Settings** tab now sits next to
Home at the bottom of the screen. In it:

- **App lock** – off at first. When you switch it on, Copper first shows Android's fingerprint prompt (or asks
  for your phone PIN). Only if that works does the lock switch on, so you can't lock yourself out with a lock
  that doesn't work.
- **Lock again after** – how long Copper may sit in the background before it asks again: immediately,
  30 seconds, 1 minute (the default), 5 minutes or 15 minutes.

How it decides when to lock:

1. When you open Copper fresh (after restarting the phone, or Android closed it), it's locked.
2. When you leave Copper, it notes the time. When you come back, it locks if you were away at least as long
   as your chosen delay.
3. Time spent in the phone's own PIN screen doesn't count as "away", and nor does turning the phone sideways.
4. The time is measured with a clock that doesn't change if someone changes the phone's date or time.

While locked, a **"Copper is locked"** screen covers everything, and the app underneath can't be tapped. After
you unlock, you're back where you were. Your fingerprint never reaches Copper: Android checks it and only
says yes or no.

If your phone ever loses its screen lock, Copper can't check it's you, so the lock screen says so and offers
**Turn off app lock**. Nobody can remove your phone's screen lock without knowing it, so this isn't a way in.

Screenshots still work, as you asked.

**Task 6: adding, editing and listing transactions (done, checked on your phone).** The bottom bar now
has three tabs: **Home**, **Transactions** and **Settings**.

- **Adding:** tap **+** on Home or Transactions. The number keyboard opens for the amount. Choose Spent or
  Received, the account (Cash is picked for you, because most hand-typed entries are cash), a category, and,
  if you like, who you paid and a note. The date and time start at "now"; tap them to change. Tap **Save**.
- **Editing:** tap any entry. Change what you like and Save; anything you didn't touch, such as the exact
  time, stays as it was.
- **Deleting:** open an entry and tap the bin. Copper asks first, because a deleted entry is gone for good.
- **Category is optional.** An entry without one shows as "Not sorted yet". In Phase 5, Copper will start
  sorting these for you.
- **Transactions tab:** one month at a time, newest day first, with each day's spending. The arrows move
  between months (not past this one).
- **Home:** this month's spent and received, "Where it went" (your five biggest spending categories), and your
  last five entries, with "See all" to jump to Transactions.

**How saving works, step by step:**

1. You tap **Save**. The editor turns what you typed into a transaction. If the amount isn't valid it says so
   and saves nothing.
2. The helper hands it to the front desk (`LedgerRepository`), which writes it into the encrypted database
   on a background thread, so the screen never freezes.
3. The database tells everyone watching that something changed. Home and Transactions redraw with the new
   totals straight away; nothing needs refreshing.

**One fix behind the scenes:** opening the database means reading its key from the phone's hardware safe.
That now happens the first time it's needed, on a background thread, instead of while a screen is being
drawn.
**Also in task 3: no copies to a new phone.** Since Phase 0, Android's cloud backup has been off. On Android
12 and later, though, *moving to a new phone* could still copy app data. A new rules file now tells Android
to copy nothing of Copper's in either case. Your own encrypted backup comes in Phase 10.

### Phase 2 – the cash widget (done)

**Task 1: the home-screen widget (done, checked on your phone 21 December 2026).** A small card you can put on
your phone's home screen:

- **Cash today ₹X** – what you've spent in cash today. Money received, transfers and other accounts don't count.
- **Four category buttons** – the cash categories you use most (counted over the last 60 days). Until you have
  history, they are Food and dining, Groceries, Transport and Shopping.
- **Tap a button** to add a cash entry in that category (task 2 below).
- **Tap the amount** to open Copper.
- If the app lock is on, Copper still asks for your fingerprint before the add screen shows. The widget itself
  shows today's cash total without asking, as you agreed.

**How it stays up to date without a timer:**

1. You save or delete an entry. The front desk (`LedgerRepository`) writes it, then rings its bell.
2. The widget hears the bell and redraws with the new total. If you have no widget on your home screen,
   nothing happens.
3. Just after midnight, one alarm redraws it so "today" starts at ₹0. It doesn't wake a sleeping phone; it
   simply fires the next time you use the phone.
4. When the phone restarts, Android asks the widget to draw itself again.

Nothing else runs for the widget, so its battery use should be too small to see. Phase 11 measures it.

**Switching it off:** Settings now has a **Features** section with a **Cash widget** switch. Off: the widget
says "Cash widget is off" and stops reading your data. Nothing is deleted; switch it on and it's back.

**A new library: Glance** (version 1.2.0, the newest stable one). It lets us draw the widget with the same kind
of code as the app's screens. Glance uses another Android library, **WorkManager**, to do its drawing in the
background, and WorkManager adds four permissions: keep the phone awake while a redraw runs, check whether
you're online, run after a restart, and run a "foreground service". None of them asks you anything. Copper
still can't use the internet and never runs a foreground service. Phase 11 checks whether two of them can be
removed.

**How it was checked on the phone** (all four passed):

1. Long-press an empty spot on your home screen → **Widgets** → **Copper** → drag **Copper cash** onto the screen.
2. Tap a category button, type **50**, tap **Save**.
3. The widget shows **Cash today ₹50**.
4. In Copper → **Settings** → **Features**, switch **Cash widget** off: the widget says it's off. Switch it on again.

**Task 2: the quick-add sheet (done, checked on your phone 21 December 2026).** Adding cash no longer opens
the whole app:

- **Tap a category button** on the widget. A small sheet slides up over your home screen with that category,
  "Cash · now", and the number keyboard already open. Type the amount and press the keyboard's **✓** (or
  **Save**). The sheet closes, a short "Saved ₹20 · Food and dining" message appears, and the widget's total
  goes up. That's the plan's 3 taps: button, amount, save.
- **Tap the round + button** for the same sheet with more choices: Spent or Received, every category, and a
  note. Picking no category is fine; the entry is "unsorted".
- **"More"** opens Copper's full add screen with everything you typed already filled in, for a different
  date, time or account. That goes through the app lock as usual.
- **Tap the dimmed area or swipe the sheet down** to close it without saving. Pressing Home or switching apps
  also closes it, so a half-typed entry never waits in the background.
- **No fingerprint for the sheet**, as you chose: it shows none of your entries or totals, only category names.
  The catch: someone holding your unlocked phone could add an entry, but they couldn't see anything.
- Entries from the sheet are always **cash** and timed **now** (to the minute). They are marked as coming
  from the widget, which later phases can use (for example, to tell them apart from SMS entries).
- Copper's Home and Transactions show them at once, because they save through the same front desk.

**How it works:** the sheet is its own small window, made see-through so your home screen shows behind it.
It runs apart from Copper's main window and stays out of the Recent apps list. Only Copper's own widget can
open it. It needed no new library and no new permission.

**How it was checked on the phone** (all five passed): the widget's new **+**; button → 20 → ✓ saved and the
widget went up; Home showed it at once; **+** → Received, category, note → **More** filled in the full add
screen; tapping outside and swiping down closed the sheet without saving.

**Task 3: cash in hand (done, checked on your phone 21 December 2026).** Copper now knows how much cash you
should have:

- **What counts:** every entry ever saved to your Cash account, not just this month's. Money in adds to it and
  money out takes away. Entries you marked "ignored" never count. It can go below zero, which means some cash
  spending or an ATM withdrawal wasn't added.
- **Where you see it:** the widget shows **In hand ₹…** next to "Cash today", and Home shows **Cash in hand**
  under "Received" (your choice: both). Switching off the cash widget in Settings hides both.
- **ATM withdrawals by hand:** the widget's **+** sheet now has **Spent · Received · ATM**. An ATM withdrawal is
  saved as a **transfer**, money moving between your own pockets, so it adds to your cash but never counts as
  money received. It needs no category, and lists show it as "ATM withdrawal · Transfer". From Phase 3, Copper
  will read these from your bank's SMS instead.
- **Starting balance, and fixing it later:** tap **In hand** on the widget. The sheet says what Copper expects;
  type what's really in your wallet (₹0 is fine) and save. Copper adds one "Cash count" entry for the
  difference, also a transfer, so the balance matches. Use it again any time the number drifts.
- **Why entries and not a setting:** the count is kept in the encrypted database like everything else, so the
  amount stays private and Phase 10's backups will include it.

**How it works:** a new sum in `core/model` (`Cash.kt`) adds up the Cash account, and the front desk got one
new question: "every entry ever on this account". The database's layout didn't change, so no migration was
needed. No new library, no new permission.

**How it was checked on the phone** (all seven passed): the widget showed -₹70 from the earlier test
entries; counting ₹1,000 set it to ₹1,000; an ATM ₹500 raised it to ₹1,500 without changing "Cash today"; Food
₹100 lowered it to ₹1,400; Home showed ₹1,400 with the ATM entry as a transfer; counting ₹0 set it to ₹0; and
switching off the cash widget hid Home's line.

### Phase 3 – reading bank SMS (done, saved as `phase-3`)

Goal: payments from Kotak and Jupiter appear in Copper by themselves, seconds after the bank's SMS arrives.
Work happens on the branch `phase-3-sms`.

**Task 1 – real samples, masked.** Before writing an SMS reader we need real examples to test it against,
without putting anything private on GitHub.

- **Copying:** a script on the laptop asked the phone, over the USB cable, for messages from the banks'
  senders only. Anything that looked like an OTP stayed on the phone. The messages landed in
  `samples\raw\` on the laptop, which Git ignores.
- **Who sends what:** Kotak sends from names ending `KOTAKB` (like `AX-KOTAKB`). Jupiter's messages come
  from **Federal Bank**, its partner bank, from names ending `FEDBNK`; Federal's OTPs come from `FEDOTP`
  and were never read.
- **Masking:** a second script picked a few of each kind (UPI sent and received, card, NEFT, IMPS,
  ATM, reversal, failed, and non-payment messages the reader must ignore) and swapped every private
  detail for a fake one: account and card digits become `X1111` or `XX4444`, names become `PERSON A`,
  UPI IDs `user1@ibl`, phone numbers `90000…`, reference numbers fake digits of the same length, and every
  balance `12,345.67`. Amounts are fake too (your choice): same size and layout, so ₹110.00 might become
  ₹508.00. The same real value always gets the same fake one, so the reader can still tell your accounts
  apart. Dates and times are made up too.
- **Checking:** a final check looked for any real value still in the masked files and found none.
- **Still without a sample:** refunds, interest, Kotak ATM withdrawals, and any Jupiter money received.
  They'll be added when one arrives.

**Task 2 – which senders to read (confirmed by you).** Every bank SMS comes from a short sender name such
as `AX-KOTAKB-S`. The first two letters are a telecom code and change from message to message; the end
(`-S`, `-T`) says whether it is a service or a transaction message. Only the middle part names the bank, so
Copper looks at that:

| Sender name ends in | Copper's reaction |
| --- | --- |
| `KOTAKB` | Read as Kotak |
| `FEDBNK` | Read as Jupiter (its accounts are held at Federal Bank) |
| `FEDOTP` | Never read: Federal Bank's OTPs |
| `KOTAKD` | Left out for now: Kotak app alerts such as a wrong MPIN, never payments |

**Task 3 – one reader per bank, tested on every sample.** A new box, `capture/sms`, holds a reader for
Kotak and one for Jupiter. Each reader knows the bank's wordings ("Sent Rs.… from Kotak Bank A/c … to …",
"Rs … spent@ …") and pulls out the amount, whether money went out or came in, how (UPI, card, ATM, NEFT,
IMPS), who it was with, and the reference number. The tests were written first, one expected answer for
each of the 57 samples, and then the readers until every answer matched.

- **Skipped, never saved:** OTPs (checked first, so they can't slip through anywhere), failed payments,
  AutoPay mandates being set up or cancelled, and "will be debited on…" notices (the real debit comes later
  in its own SMS). Offers and alerts with no money moving are skipped too.
- **Unrecognised:** a bank SMS that mentions an amount and money moving but matches no known wording. Task 5
  lists these so you can send me a masked copy.
- **The time** of each payment will be when the SMS arrived, not the date written inside it. It's exact to
  the second, and the same for every bank.
- **Reversals** (money returned after a failed UPI payment) are money in, marked as a reversal. Their
  reference is the original payment's, so it's kept apart from the UPI reference Phase 4 uses to spot doubles.
- **Not yet known:** Jupiter money arriving (no samples yet) shows as unrecognised for now.

**Task 4 – saving payments from SMS (checked on your phone).** Settings › Features now has **Bank SMS**.

- **Switching on** asks Android for SMS permission (Android's popup says "send and view", but Copper only
  reads). Then it reads this month's Kotak and Federal Bank SMS, from the 1st, and adds the payments.
- **As each SMS arrives,** Android hands it to Copper, which drops it unless it's from the two banks, reads it
  and saves the payment. Home and the widget update at once. Your ₹1 test payment showed within 5 seconds.
- **When you open Copper,** it catches up on any bank SMS it missed (say, while the phone restarted). There's
  no timer: it only runs on these three events.
- **What's saved:** the amount, money out or in, the account, "paid to / received from", the time the bank
  sent the SMS, and the UPI number. No category yet (Phase 5 sorts them), and never the message text.
- **No doubles:** the same SMS seen twice, or a payment you'd already added by hand, is saved once. Two
  payments of the same amount with different UPI numbers are both kept.
- **ATM withdrawals** add two transfers: out of the bank, into Cash, so cash in hand goes up by itself. If you
  already added it from the widget that day, only the bank side is added.
- **Switching off** stops new SMS being saved; what's already saved stays. If Android's permission is refused,
  the switch stays off and Settings offers "Open Android settings".

**Task 5 – "Unrecognised messages" (checked on your phone).** Under the Bank SMS switch, a line
"Unrecognised messages (N)" opens a list of bank SMS from the last 60 days that mention money but that Copper
couldn't read, so they weren't added.

- **Nothing new is stored:** the list is read from your Messages app each time. OTPs never appear.
- **No copy button,** on purpose: keyboards such as Gboard can keep or sync what's copied. To teach Copper a
  new wording, connect the phone and ask Claude Code; the laptop scripts mask the messages first.
- **How well the readers do today:** every wording the banks use now is read. Only an older Federal Bank
  wording isn't.

**Phase 3's "Done when" passed:** every sample passes its test, and a real ₹1 payment showed in Copper within
5 seconds.

### Phase 4 – Jupiter notifications and own transfers (done; you confirmed it on your phone)

Goal: money received in Jupiter is noticed, and money you move from Kotak to Jupiter isn't counted as spending.

On 25 December you chose a smaller Phase 4. A payment from a bank account already sends a bank SMS, so Copper no longer
listens to the six payment apps. The real gap was money received in Jupiter, which sends no SMS.

- **Money received:** when the Jupiter app says "Money Credited", Copper saves it as received in Jupiter. The
  notification doesn't say who sent it, so "received from" is blank and it waits in "Sort payments".
- **Your own transfers:** if the same amount left Kotak within 5 minutes, both lines are marked "Transfer" and
  count as neither spent nor received. You see two lines, one per account, like an ATM withdrawal.
- **If it matches wrongly** (you pay someone ₹500 and get ₹500 from someone else minutes apart): open each line,
  turn off "Between my own accounts" and pick a category. It stays that way. Payments to known shops, or to
  names you've sorted, are never matched.
- **Until the notification arrives,** the Kotak side counts as spending. If the notification comes late or never,
  mark it yourself with the same switch.
- **No doubles:** the same notification twice, or an SMS for the same money, adds nothing. Two separate credits
  of the same amount within 2 minutes would count as one.
- **What Copper misses:** payments from UPI Lite or a wallet. Topping one up already counts as spending, so add
  the payments by hand only if you don't count the top-up.
- **Only one wording is known so far.** If money arrives in Jupiter and Copper misses it, leave the notification
  in the shade so its wording can be copied, masked and added.

**Task 1 – the notification listener (checked on your phone).** A new box, `capture/notifications`, and a
new switch in Settings, now called **Jupiter notifications**.

- **How access is given:** reading other apps' notifications isn't a pop-up permission. Switching it on in
  Copper opens Android's **Notification access** page, where you turn Copper on. You can turn it off there
  at any time, and Copper's switch then shows off. Switching it off in Copper turns the listener off
  completely, so Android stops passing it anything.
- **Only chosen apps:** at first the six payment apps, now only Jupiter, matched by its exact Android name. Every
  other app's notification is dropped before its words are even read.
- **OTPs:** Android 15 already hides one-time passwords from apps like Copper. On top of that, anything that
  looks like a code is dropped, using the same check the bank SMS reader uses (now shared in `core/model`).
- **Battery:** Android connects the listener and calls it only when a notification arrives. Copper runs no
  service of its own, sets no timer and never keeps the phone awake.
- **Checked on 21 December:** the switch opened Android's page, showed on after you allowed it, and turned off
  and on again; over USB, Android showed Copper's listener granted and connected.

---

### Sorting payments into categories (done; you said the amounts look right)

You said the main thing is knowing how much you spend in each category, and payment notifications come only
sometimes. So this part of Phase 5 came first, using the bank SMS, which nearly always name who was paid.

- **By itself:** payments to known shops (Swiggy, Zomato, Zepto, Amazon, Uber, IRCTC, Airtel…) go straight to
  their category when the SMS arrives.
- **The rest:** Home shows "N payments to sort". Tap it, tap a name, pick a category: all that name's payments go
  there together. With "Do this for new payments too" on, later ones follow by themselves.
- **Your own money:** pick "My own account" when money only moved between your accounts; it then isn't counted
  as spent or received. If both banks report the same UPI number, Copper spots it without asking.
- **Putting a mistake right:** open the payment and change its category. Copper asks "All of them" or "Just this one".
- **Family and friends:** a category for money you send them and one for money they send you. For a shared dinner,
  pick what it was for (Food) instead. For money lent and returned, "My own account" keeps it out of both totals.
- **UPI Lite and wallets:** the bank normally reports only the top-up, so for now the top-up counts as spending.
- **Switching it off** in Settings stops the automatic sorting; everything already sorted stays.

### Spending by category, for a month or a year (done, you confirmed it works)

On Home, next to "Where it went", tap "By month and year".

- **Month, 3 months or Year:** switch at the top; the arrows go earlier or later. "3 months" is this month and the two
  before it, so "how much did I spend on food in the last 3 months?" takes 2 taps from Home.
- **Categories:** every category, biggest first, with its amount and its share of what you spent.
- **Tap a category** to see its payments. Tap a payment to change it.
- **More or less than last month** (month view): under the total, and under each category, how much more or less you
  spent. This month is compared with the same days of last month (on the 10th, the 1st to the 10th), so it's fair.
  A finished month is compared with the whole month before. A category you didn't use this month shows ₹0.
- **Paid most to** (below the categories): the 5 shops or people you paid most, with "Show all" for the rest. Tap a name
  to see its payments. Payments saved without a name aren't listed here, but they do count in the totals.
- **Month by month** (3 months and year views, at the bottom): what you spent each month. Tap one to open it.

Only money you spent is split by category. Money between your own accounts isn't counted.

### Search, and saving a list as a file (done, you confirmed it works)

On **Transactions**, tap the magnifying glass.

- **Type** part of a name, a note, a category or an amount. With several words, all of them must match.
- **Filters** under the box: dates, category (as many as you like), account, and spent or received. Slide the row sideways
  to see them all. "Clear filters" removes them again.
- **The totals** at the top are for what was found. Money between your own accounts is listed but not added up.
- **Save as file** makes a **CSV**: a simple table that Excel and Google Sheets can open. Android's own "save" screen asks
  where to put it. The file holds exactly the list you see.

**The file is not locked.** Inside Copper your payments are encrypted; in this file anyone can read them. Copper warns you
each time. Delete the file when you no longer need it, and remember that Google Drive takes it off your phone.

Search only reads your payments. The database wasn't changed for it, and Copper needed no new permission.

### Budgets and alerts (done, you confirmed the alert arrives)

Turn it on once: Settings → Features → Budgets, and allow notifications. Home then has a "Budgets" card.

- **Add a budget:** pick a category, or "All spending", and type the limit for each month. It repeats every month.
- **The bar** shows how much is used, with what's left. It turns red only when you go over.
- **Alerts:** the moment a payment takes a budget to 80%, and again at 100%, your phone tells you. Each comes once a
  month. If you change a limit, that budget's alerts start afresh.
- **Quiet when it should be:** adding older payments never alerts. If one import passes several budgets, you get one alert.
- **On a locked phone** an alert names the budget but never an amount. Tap it to open Budgets.
- **Carry over what's left** (off at first): unspent money is added to next month's limit. Overspending isn't taken off.
- **Change or remove:** tap a budget. Your payments are never changed by any of this.

Behind the scenes, your database got two new tables, one for limits and one for alerts already given. This was Copper's
first **migration** (see the glossary). It was tested first, and Home showed the same amounts before and after.

### Subscriptions and bills (done, the reminder came by itself on your phone)

Home has a "Bills" card, which shows the next bill and its date. You can also open it from Settings.

- **Do these repeat?** Copper looks for payments to the same name, of a similar amount (within 20%), a month or a year apart.
  Tap **Add** to make it a bill, or **Dismiss** and it stays away until you bring it back. A yearly one
  is found only once Copper holds two payments a year apart, so add those yourself.
- **Add a bill** for rent, an EMI, electricity or a recharge: name, amount, due day, monthly or yearly. "The amount changes"
  suits electricity. A bill due on the 31st falls on the last day of a shorter month.
- **Reminders** come 3 days before, unless you choose another number. They show the name and date, not the amount, because
  anyone holding your phone can read a notification.
- **Paid by itself:** when a payment to the same name with a similar amount arrives, from 10 days before the due date, the bill
  is ticked and shows its next date. If the amount is very different, Copper asks. For a bill you typed, tap **Mark as paid**
  the first time and pick the payment; Copper then remembers the name. If you paid in cash, choose "Another way".
- **Wrong tick?** Open the bill and tap **Not this payment**. Copper won't use that payment for that bill again.
- **Check reminders now** at the bottom does at once what happens by itself each morning.

A plan that renews every 28 days, as many phone recharges do, isn't quite monthly: its date moves earlier each time. For now,
change the due day now and then.

**The daily job.** This is the first thing in Copper that runs without a payment arriving. Once a day, at about 9 in the
morning, Android wakes Copper for a moment, it compares today with your due dates, and it stops. It should use almost no
battery; Phase 11 measures it. If the phone is off or saving battery, the check runs later, and the reminder still comes. If you
"force stop" Copper in Android's settings, nothing runs until you open it again.

We now name the **WorkManager** library ourselves and use its newest version, 2.12.0. Before, the widget's library brought in a
version from 2021, which can't aim for a fixed time each morning. It asks for no new permission.

**Your data:** the database got four new tables (its second migration). Before the update, Claude Code made a copy inside
Copper's own private storage. Copper had exactly as many entries afterwards as before.

### Lend and borrow (done, you confirmed it works)

Home has a "Lend and borrow" card with two totals: what is owed to you and what you owe. You type people's names yourself; Copper
never reads your contacts.

- **Mark a payment:** open it, tap **Lent, borrowed or split**, and pick a person. "All of it is theirs" is a loan. "Split
  equally with me" shares the bill, and you can change each amount.
- **What counts as spending:** a loan doesn't, and getting it back isn't income. Of a split bill, only your share counts. Cash in
  hand still changes by the whole amount, because the cash really moved. Marking an older payment changes that month's totals.
- **Being paid back:** when money arrives that looks like a repayment, Copper asks. Nothing changes until you tap Yes. Paying back
  only part leaves the rest open. If they send more, you choose: is the rest income, or do you now owe it?
- **Without a payment:** on a person's page you can enter cash, or clear the balance if you've agreed to forget it.
- **They paid for me:** type your share. It counts as spending when you pay them back. If they already owe you money, your share only
  comes off that, and Copper doesn't count it as spending.
- **Remind me:** pick a day for a person. The notification says only "Lend and borrow reminder", in case they see your screen.
- **Changed your mind?** Take the mark off, and the payment is exactly as it was before.

"Family and friends" is still there for money you don't expect back. If you switch Lend and borrow off, its screens and reminders
go, but loans already marked stay out of your spending.

**Your data:** the database got four new tables (its third migration). Your payments' own table wasn't changed.
Before the update, Claude Code made a copy inside Copper's own private storage. Copper showed the same number of payments and the same
totals afterwards.

### Backup and restore (built; you've confirmed it)

Until now your entries existed only on your phone. Settings → "Backup and restore" saves everything in one file.

- **Make a backup:** choose a password (at least 10 characters), then where to save it, such as Google Drive or Downloads. Copper
  writes the file and reads it back to be sure it's good. With Google Drive, Drive's own app does the uploading; Copper still
  has no internet access.
- **The password is the only key.** Copper doesn't keep it, and nobody can open the file without it. A lock called **Argon2id**, slow
  on purpose, makes guessing hopeless for a good password.
- **Restore:** pick the file and type its password. Copper shows how much is in the backup and how much is in Copper now, then asks before
  replacing everything. A wrong password, a damaged file or a phone that dies halfway leaves your payments as they were.
- **Undo:** the data from before a restore stays on the phone, locked with the phone's own key, until you undo or restore again.
- **After a restore,** Copper reads the bank SMS that came after the backup. Cash and other entries typed after it are not in the file.
- **Reminder:** when the last backup is a month old, a notification says so, from the same daily job as your bills.
- **On a new phone:** install Copper, restore the file, then allow SMS and notifications again and put the widget back, because Android
  gives permissions per phone. Set the app lock again too.

### Adding from a bank statement (built; you've confirmed it)

An SMS can get lost. Settings → "Add from a bank statement" compares Kotak's own list with what Copper has.

- Download the statement from Kotak as a **CSV** file (a plain list) and choose it in Copper.
- **Already in Copper:** only counted. The UPI number shows that it's the same payment.
- **New:** ticked, so one tap adds them all.
- **Not sure:** unticked. Either Copper has the same amount around that day, or it doesn't know that kind of payment.
- **Safety check:** each line of a statement shows the balance after it. If one doesn't follow from the line before, Copper refuses the
  whole file, so a payment can't be missed or misread quietly.
- Your name, address and account number at the top are skipped. Delete the file when you no longer need it.
- Kotak cuts long names off after 14 letters, so Copper may ask you to sort someone again.

### Adding the rest of the year (built; you've used it)

Copper first read only the current month's bank SMS. To add earlier months: Settings → under Bank SMS → "Add older
payments". It reads from 1 January to the end of last month, tells you how many payments it found, and adds them only
when you tap the button. Nothing is added twice. Known shops and names you taught it sort themselves; the rest wait in
"Sort payments". An old ATM withdrawal doesn't change "Cash in hand", because that cash was spent long ago.

---

## 9. Decisions so far, in plain words

The full list with reasons is in `docs/DECISIONS.md`.

| No. | Decision | Why |
| --- | --- | --- |
| D-001 | The app is called Copper; its ID is `com.copper.tracker`. | Android knows an app by its ID. Changing it later would make a new, empty app. |
| D-002 | Built against Android 17's toolkit, made for Android 15. | New libraries need the newer toolkit; your phone still gets an Android 15 app. |
| D-003 | Kotlin 2.4, not the newest 2.5. | Hilt doesn't support 2.5 yet. |
| D-004 | The feature "plug" has its own box. | Features may only use core boxes. |
| D-005 | Libraries are added only when a phase needs them. | Less to go wrong, smaller app. |
| D-006 | The Android SDK is in `C:\Android\Sdk`. | So Android Studio and the terminal share one copy. |
| D-007 | Money is counted in whole paise. | Decimal numbers can make tiny rounding errors; whole paise never do. |
| D-008 | Default accounts and categories have fixed numbers. | Adding them again can never make duplicates. |
| D-009 | Category names live in text files, account names in the database. | Text belongs in text files; you may rename accounts. |
| D-010 | Amounts are always positive, with a separate "debit or credit". | Clearer than negative numbers. |
| D-011 | Fields needed in later phases are there from the start. | Changing the table layout later is risky. |
| D-012 | Times are stored exactly; months follow Indian time. | A payment at 11:59 pm on the 31st stays in that month. |
| D-013 | The database key is locked by the phone's hardware safe, and usable while the phone is locked. | Bank SMS arrive while the phone is locked. |
| D-014 | A lost key stops the app; nothing is wiped. | Never lose your history silently. |
| D-015 | Accounts and categories are archived, never deleted. | Old transactions keep pointing at them. |
| D-016 | Defaults are added on every open, without overwriting. | New defaults reach you; your renames stay. |
| D-017 | No "wipe and rebuild" when the table layout changes. | An update must never erase your data. |
| D-018 | Database tests run on the laptop; encryption tests on the phone. | The encryption part only runs on Android. |
| D-019 | One front desk (`LedgerRepository`) for all data. | One place to get it right. |
| D-020 | The app lock is optional and starts off. | Your choice: you switch it on in Settings. |
| D-021 | Screenshots are allowed. | Your choice. |
| D-022 | Settings are kept in their own box with DataStore. | Small settings need a simple notebook, not the database. |
| D-023 | Lock on a fresh start, and after your chosen time away (1 minute unless you change it). | As in the plan; PIN-screen time and turning the phone don't count. |
| D-024 | Switching the lock on asks for your fingerprint or PIN first. | So you can't switch on a lock that doesn't work. |
| D-025 | No screen lock on the phone → Copper offers to turn its lock off. | Better than being stuck outside your own app. |
| D-026 | The app waits under the lock screen. | You come back to the same screen. |
| D-027 | Nothing is copied in a backup or to a new phone. | Your data stays on this phone; Phase 10 adds your own backup. |
| D-028 | The only permission is to use the fingerprint prompt. | An older, unneeded fingerprint permission is removed. |
| D-029 | The newest Biometric library and its Compose-friendly prompt. | Less code, fits how our screens are built. |
| D-030 | Settings can't be switched off. | Something has to hold the switches. |
| D-031 | Install Copper from the laptop (Android Studio), not from GitHub's downloads. | See section 10. |
| D-032 | Features reach each other only through a shared list of "go to" requests. | Home can open the editor without depending on the Transactions box. |
| D-033 | The database opens on first use, on a background thread. | Reading the key never freezes a screen. |
| D-034 | What you type stays text until you save; only sensible amounts are accepted. | A half-typed "49." isn't lost, and typos like "12.345" are caught. |
| D-035 | New entries start as cash spending, now; editing keeps everything you didn't change. | Fewer taps; no surprises. |
| D-036 | An entry can be saved without a category. | Quick to log; Phase 5 sorts it later. |
| D-037 | Deleting asks first. | A deleted entry can't come back. |
| D-038 | Transactions shows one month, grouped by day; Home shows this month. | Matches how you think about spending. Search comes in Phase 6. |
| D-039 | The bottom bar hides while you add or edit. | More room for the form. |
| D-040 | The widget uses Glance 1.2.0; its helper WorkManager adds four quiet permissions. | Glance is Android's own widget library; Phase 11 checks if two permissions can go. |
| D-041 | The widget redraws only when the ledger changes, never on a timer. | Saves battery; matches the plan. |
| D-042 | One gentle alarm after midnight resets "today". | Otherwise the morning would show yesterday's total. |
| D-043 | "Cash today" is today's cash spending; buttons are your most-used cash categories. | The most likely taps come first. |
| D-044 | A widget button opened the add screen with Cash and the category picked. | Replaced by the quick-add sheet (D-047). |
| D-045 | Features can now be switched off in Settings; the widget is the first. | A rule of the project: every feature has an off switch. |
| D-046 | The widget shows today's cash total even when the app lock is on. | Your choice: handy at a glance. |
| D-047 | Widget buttons open a quick-add sheet over the home screen; **+** opens it with every category, received and a note. | Logging cash in under 5 seconds, the goal of Phase 2. |
| D-048 | The sheet doesn't ask for your fingerprint. | Your choice: it shows nothing private, and it's faster. |
| D-049 | Leaving the sheet closes it without saving. | Nothing half-typed waits in the background. |
| D-050 | Sheet entries are cash, timed now, marked "from the widget"; "More" carries what you typed to the full add screen. | Nothing has to be typed twice. |
| D-051 | Cash in hand = every cash entry ever, money in minus money out; ATM withdrawals count, ignored entries don't. | It's what should be in your wallet. |
| D-052 | Until Phase 3, ATM withdrawals are added by hand from the widget's **+** sheet, as transfers. | They add cash but aren't income. |
| D-053 | The starting balance is a "Cash count": you type what you have and Copper adds the difference. | One simple tap that also fixes drift later, kept encrypted. |
| D-054 | Cash in hand shows on the widget and on Home, and hides when the widget is switched off. | Your choice. |
| D-055 | Transfers with no category read "Transfer" in lists. | They aren't waiting to be sorted. |
| D-056 | Sample SMS are copied over the USB cable; OTPs never leave the phone. | Nothing goes online, and OTPs are never stored. |
| D-057 | Masking swaps each private detail, amounts included, for a fake, always the same fake; dates stay. | Safe to keep on GitHub, still useful for tests. |
| D-058 | Jupiter's SMS come from Federal Bank (`…-FEDBNK`). | Jupiter accounts are held at Federal Bank. Confirmed by you. |
| D-059 | Copper knows a bank by the middle of the sender name: `KOTAKB` = Kotak, `FEDBNK` = Jupiter; `FEDOTP` is never read; `KOTAKD` is left out. | The start of the name changes; the middle doesn't. |
| D-060 | Bank SMS readers live in a new box, `capture/sms`; each SMS is a payment, skipped (with a reason) or unrecognised. | Matches the plan's layout; the reasons make the tests and task 5's screen clear. |
| D-061 | Failed payments, mandates and "will be debited" notices are skipped; a payment's time is when the SMS arrived. | No money moved in the first three; the arrival time is exact. |
| D-062 | A reversal's reference is kept apart from the UPI reference. | Otherwise Phase 4 would merge the refund with the payment it reverses. |
| D-063 | The sample tests read the masked files in `samples/` directly. | A new sample can't be forgotten: without an expected answer the test fails. |
| D-064 | "Bank SMS" is a feature with a switch; it asks for SMS permission only when you turn it on. | Off until you choose; every feature can be switched off. |
| D-065 | Saving happens only when an SMS arrives, when you switch on, and when you open Copper. | No timers, so no battery cost, and nothing missed after a restart. |
| D-066 | Same UPI number, or same amount on the same account within 2 minutes, is one payment; ATM adds bank-out and cash-in. | No doubles, and cash in hand stays right by itself. |
| D-067 | "Unrecognised messages" are read from your inbox each time, never stored, with no copy button. | Copper keeps no message text, and nothing lands on the clipboard. |
| D-068 | Payment notifications live in a new box, `capture/notifications`, listening only to six apps by their exact Android names. Amazon Pay means the Amazon shopping app. | Matches the plan's layout; exact names can't be fooled by look-alike apps. |
| D-069 | Features can now need **special access** granted on an Android settings page. Switching on opens that page; switching off in Copper turns the listener off entirely. | Notification access has no pop-up; turning it off in Copper should really stop it. |
| D-070 | The OTP check moved to `core/model` so SMS and notifications share one. | One list of code words to keep right, not two. |
| D-071 | UPI Lite and wallets get their own accounts. Topping one up is a transfer from your bank. | Their payments send no bank SMS, so they need a home of their own, and each balance stays right. Your choice. |
| D-072 | Categories come before payment notifications. | It's what you need most, and notifications come only sometimes. |
| D-073 | Sorting is a feature you can switch off. Your choices beat the known shops, and sorted payments are never moved without you. | You stay in charge of where things go. |
| D-074 | Money between your own accounts isn't spending. | Otherwise moving money would look like spending it. |
| D-075 | For now, a UPI Lite or wallet top-up counts as spending. | Its small payments aren't reported, so the money would otherwise go missing. |
| D-076 | Changing a category asks "All of them" or "Just this one". | One wrong tap can be put right in one go. |
| D-077 | "Family and friends" is a category, once for money sent and once for money received. | You asked for it; it no longer mixes with Gifts or Other income. |
| D-078 | Earlier months are added only when you ask, after showing how many payments were found. | You see what will happen before anything changes, and cash in hand stays right. |
| D-079 | Spending by category has its own screen, opened from Home, for any month or year. | It answers your main question: how much went where. |
| D-080 | Copper's code is public on GitHub, so nothing personal may go there. | Anyone can read it. `tools/privacy/check.py` compares what is about to be uploaded with your real SMS, and says where it finds a match without showing it. `publish.sh` runs it, then uploads one clean copy. |
| D-081 | A running month is compared with the same days of last month. | Comparing 10 days with a whole month would always look like "less". |
| D-082 | Budgets are kept in the encrypted database, which got its first migration. | They are as private as your payments, and the update keeps everything. |
| D-083 | A limit is saved with the month it starts in. | Changing it now doesn't change how past months looked. |
| D-084 | Each alert comes once per budget per month; older payments never alert. | You're told when it matters, without a flood. |
| D-085 | Carrying over is a switch on each budget, off at first. | It may suit groceries but not rent. |
| D-086 | Alerts never show amounts. | Anyone can read a notification; your amounts stay behind the app lock. |
| D-087 | Budgets stays off until you allow notifications. | It works like Bank SMS: the switch tells the truth. |
| D-088 | The public GitHub repository is the only one. | You deleted the private one. Older versions hold personal details, so the full history stays on your laptop. |
| D-089 | "3 months" means the month shown and the two before it, whole months. | It answers "how much on food in the last 3 months?" in 2 taps. |
| D-090 | "Paid most to" lists people as well as shops, by name. | It shows where the money really goes. |
| D-091 | Search looks through your payments in the phone's memory and leaves the database alone. | Fast enough, and no risk to your entries. |
| D-092 | A list can be saved as a CSV file, with a warning each time. | Useful in Excel, but the file isn't locked, and you should know that before saving. |
| D-093 | Copper reads only the Jupiter app's notifications, not the payment apps'. | Bank SMS already covers payments from a bank account; money into Jupiter was the gap. |
| D-094 | The same amount out of Kotak and into Jupiter within 5 minutes is your own transfer. | The notification has no reference number or name, so time and amount are all there is. You can undo it. |
| D-095 | The same money seen twice is saved once. | Apps can show a notification again, and an SMS may follow. |
| D-096 | A repeat is the same name, a similar amount, and a month or a year between payments. | Strict enough to leave out the shops you simply visit often. |
| D-097 | A bill due on the 31st falls on the last day of shorter months. | That is how banks and landlords treat it. |
| D-098 | A matching payment ticks a bill; a very different amount is asked about first. | Less work for you, and you can undo any tick. |
| D-099 | The database got four new tables for bills. | Bills are as private as your payments, and nothing old was touched. |
| D-100 | One daily job at about 9 in the morning, only while you have bills. | The plan said "while the phone is idle", which is often at night. |
| D-101 | A reminder shows the bill's name and date, never the amount. | You chose this: useful, but private enough for a lock screen. |
| D-102 | Bills has its own switch, and stays off until notifications are allowed. | It works like Budgets. |
| D-103 | Loans are neither spending nor income, and of a split bill only your share counts. | Your totals should show what you really spent. |
| D-104 | When someone pays for you, your share counts as spending when you pay them back. | You chose this. |
| D-105 | Copper asks about a likely repayment and never decides by itself. | You chose this: a wrong guess about a friend's money is worse than a tap. |
| D-106 | The reminder shows no name and no amount. | You chose this: that friend may be looking at your phone. |
| D-107 | The database got four new tables for lending. | Your payments' own table wasn't changed. |
| D-108 | Switching lending off keeps loans out of your spending. | Otherwise your totals would suddenly jump. |
| D-109 | A backup holds everything except the app lock, Android's permissions and SMS texts. | Those belong to the phone, or were never kept. |
| D-110 | The password lock is Argon2id, from a free library called Bouncy Castle. | Well known, works offline and adds no permission. |
| D-111 | A restore replaces everything and can be undone. | You chose this: mixing two sets of data could count payments twice. |
| D-112 | A backup from an older Copper is updated first; one from a newer Copper is refused. | Old backups must keep working for years. |
| D-113 | One reminder a month, only when the last backup is a month old. | Enough to be safe without nagging. |
| D-114 | A separate Copper Test app proves that a restore works. | You agreed: your real data isn't touched. |
| D-115 | Statement import starts with Kotak; Jupiter can follow. | Jupiter's app won't open while developer mode is on, and its payments already reach Copper. |
| D-116 | The UPI number is taken from the description, not the last column. | Only that one matches your SMS. |
| D-117 | If a statement's balances don't add up, all of it is refused. | Better nothing than a wrong list. |
| D-118 | You see three groups before anything is added, and doubtful ones start unticked. | Nothing gets counted twice by accident. |
| D-119 | Copper doesn't guess the rest of a cut-off name. | Two people can share the first 14 letters. |

---

## 10. How the work is saved: Git, branches and pull requests

- A **commit** is a saved snapshot with a message saying what changed. We commit after each small step.
- A **branch** is a separate line of work. `main` is the version that always works. Each phase is built on
  its own branch (such as `phase-6-insights`) so half-finished work never breaks `main`.
- **Merging** brings a finished branch's work into `main`. I do it on the laptop when you agree. (Phases 1 to 3 used
  **pull requests** on GitHub, in a private repository you have since deleted.)
- A **tag** is a bookmark on a commit. `phase-0` to `phase-4` and `phase-6` to `phase-9` mark the finished phases, so we can always go back to them.
- Commits, branches, tags and the full history are **only on your laptop**. If it broke, GitHub would have just the last
  published files, so a backup on a USB drive is a good idea.
- **Publishing** is how work reaches GitHub, only when you ask. GitHub never gets our working history, only a clean copy of the files:
  `tools/privacy/publish.sh` checks them for personal details, makes one commit and uploads it.

### Why the app must be installed from the laptop

Every APK is **signed**: stamped with a key, like a wax seal, so Android knows who made it. Android only lets
an app be replaced by a newer version with the **same seal**, so nobody can swap your app for a fake.

- Builds on this laptop (Android Studio's **Run** button, or me) use the laptop's key, kept in
  `.android\debug.keystore` inside your Windows user folder.
- Builds on GitHub use a throwaway key that changes every time.

On 21 December your phone had a copy installed from a GitHub download, so the laptop's new version couldn't
replace it. That copy was removed (it held no data) and the laptop's version installed. From now on, install
from Android Studio or let me install over USB, and updates go on top without losing anything. GitHub's APKs
are still useful as a check that the build works.

---

## 11. Where we are and what's next

| Phase | Status |
| --- | --- |
| 0 – Setup and skeleton | Done, tagged `phase-0` |
| 1 – Core ledger and security | **Done, tagged `phase-1`.** All six tasks work on your phone, and entries survive closing and reopening Copper |
| 2 – Cash widget | **Done, tagged `phase-2`.** All three tasks work on your phone, and "button, amount, ✓" takes 3 taps with Home updating at once |
| 3 – Bank SMS capture | **Done, tagged `phase-3`**. All five tasks work on your phone, and a real ₹1 payment showed within 5 seconds |
| 4 – Jupiter notifications and own transfers | **Done, tagged `phase-4`.** Made smaller; you confirmed it on your phone |
| 5 – Categorisation | **Started early:** sorting by payee and known shops is on your phone, and you said the amounts look right |
| 6 – Insights and search | **Done, tagged `phase-6`:** spending by category, "Paid most to", 3 months, search, and saving a list as a file. You confirmed it on your phone |
| 7 – Budgets and alerts | **Done, tagged `phase-7`.** You confirmed the 80% alert on your phone |
| 8 – Subscriptions and bills | **Done, tagged `phase-8`.** A reminder came by itself on your phone. Still to see: a real payment ticking a bill |
| 9 – Lend and borrow | **Done, tagged `phase-9`.** You confirmed it on your phone. Still to see: a reminder arriving by itself |
| 10 – Backup, restore and statement import | **Done:** you restored your own backup in a test app and it matched, and you checked the Kotak statement import. Jupiter statements are left for later |
| 11 – Polish and audits | Not started |

For the exact checklist, see `docs/PROGRESS.md`.

---

## 12. Glossary

| Word | Meaning |
| --- | --- |
| **adb** | Android Debug Bridge: the laptop's tool for talking to the phone over the USB cable. |
| **APK** | The single file that installs an app on Android. |
| **Argon2id** | A way of turning a password into a key that is slow on purpose, so guessing takes forever. |
| **Backup** | A copy of everything in Copper in one locked file, kept somewhere else in case the phone is lost. |
| **Biometric** | Using a part of your body, such as a fingerprint, to prove it's you. |
| **Build** | Turning the code into an APK. "The build passes" means it worked and all tests passed. |
| **Commit** | A saved snapshot of the project in Git. |
| **Compile** | Translating code into something the phone can run. Part of the build. |
| **CSV** | A simple table saved as plain text, one line per row. Excel and Google Sheets can open it. It is not locked. |
| **Database** | A structured file for storing lots of data and searching it quickly. |
| **Daily job** | The one short task Android runs for Copper each morning, to see whether a bill is due soon or it's time to remind you about a loan. |
| **Debug build** | A version for testing, not for sharing. Ours are all debug builds until Phase 11. |
| **Dependency** | A library or box that another box needs. |
| **Encryption** | Scrambling data so only someone with the key can read it. |
| **Glance** | Android's library for drawing home-screen widgets with the same kind of code as the app's screens. |
| **Gradle** | The build tool. |
| **Kotlin** | The programming language Copper is written in. |
| **Library** | Ready-made code we reuse instead of writing ourselves. |
| **Manifest** | The app's ID card for Android (`AndroidManifest.xml`). |
| **Masking** | Swapping private details (account digits, names, numbers) for fake ones so a message can be shared safely. |
| **Sender ID** | The short name a bank's SMS comes from, like `AX-KOTAKB`. The letters before the dash change; the part after stays. |
| **Migration** | A careful step that updates the database's layout without losing data. |
| **Module** | A box of code with one job (e.g. `core/database`). |
| **Notification access** | A special Android setting that lets an app see other apps' notifications. Only you can turn it on, on Android's own settings page, and you can turn it off there at any time. |
| **Paise** | 1/100 of a rupee. Copper stores every amount in paise. |
| **Permission** | Something an app must ask Android for, such as reading SMS. Copper asks for as few as possible. |
| **Push** | Uploading to GitHub. We only do it by publishing a clean copy. |
| **Repository (repo)** | The project folder tracked by Git, and its copy on GitHub. |
| **SDK** | A kit of tools and libraries for building on a platform. |
| **Seeding** | Putting starting data (default accounts, categories) into a new database. |
| **Signing** | Stamping an APK with a key so Android knows who made it; only the same key can update an app. |
| **Navigation** | Moving between screens, such as from Home to the add/edit screen and back. |
| **ViewModel** | The helper behind a screen that holds its data. |
| **Test** | A small program that checks the real code gives the right answer. |
| **UPI reference** | The 12-digit number every UPI payment gets; Copper uses it to avoid counting a payment twice. |
| **Widget** | A small live card from an app that sits on your phone's home screen. |
| **WorkManager** | Android's library for doing short jobs in the background at a sensible moment. Glance uses it to redraw widgets, and Copper for its daily job. |
| **Alarm** | A request to Android to wake up a bit of the app at a set time. Copper's only one is the gentle one after midnight. |
