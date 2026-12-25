# Progress

`[x]` done, `[~]` in progress, `[ ]` remaining. Task wording comes from PLAN.md.

## Phase 0 — Setup and skeleton

- [x] Install Android Studio on Windows (it includes the JDK and Android SDK) and Git
- [x] On the phone: turn on Developer options, then USB debugging or Wireless debugging
- [x] Ask Claude Code to create the multi-module project, version catalog and `CLAUDE.md`
- [x] Create a GitHub repository and push the first commit, then add the tracking files, the /start and /wrap-up commands and a GitHub Actions build (see Working with Claude Code)
- [x] Build the design system: colours, type scale, category colours and icons, light and dark themes

**Done when:** the app installs from Android Studio and shows an empty Home screen in both themes.

## Phase 1 — Core ledger and security

- [x] Data model: Transaction, Account, Category, Rule, Person
- [x] Room database encrypted with SQLCipher, key wrapped by the Android Keystore
- [x] Optional app lock with biometrics or PIN (off until switched on), no internet permission, cloud backup off
- [x] Accounts: Kotak, Jupiter and Cash
- [x] Default categories. Spending: Food and dining, Groceries, Transport, Fuel, Shopping, Bills and utilities, Recharge, Rent, Health, Entertainment, Travel, Education, Personal care, Gifts, EMI and loans, Fees, Investments, Other. Income: Salary, Refund, Cashback, Interest, Other income
- [x] Add, edit and delete transactions; Transactions list; Home summary. Months run from the 1st to the last day of the month

**Done when:** you add 10 entries, close the app, and on reopening every entry is still there, and it asks for your fingerprint if you switched the lock on. — **Passed on the phone, 21 December 2026.**

## Phase 2 — Cash widget

- [x] Glance widget showing today’s cash spend and your top category chips — confirmed on the phone, 21 December 2026
- [x] Quick-add sheet that opens over the home screen with the number pad focused — confirmed on the phone, 21 December 2026
- [x] Cash account balance: ATM withdrawals add to it, cash spending takes from it — confirmed on the phone, 21 December 2026

**Done when:** chip, amount, save takes 3 taps and the Home screen updates at once. — **Passed on the phone, 21 December 2026.**

## Phase 3 — Bank SMS capture

- [x] Collect 20 to 30 real SMS per bank and mask account numbers and names. Cover card payments, UPI debits and credits, ATM withdrawals, NEFT and IMPS, refunds, salary, interest, reversals and failed payments — 32 Kotak and 25 Jupiter samples masked (amounts too) and committed. Still without a sample: refunds, interest, Kotak ATM, Jupiter credits
- [x] Confirm each bank’s sender IDs from your own inbox. Jupiter accounts are held with a partner bank, so its SMS may come from that bank’s sender ID — Kotak `-KOTAKB`, Jupiter = Federal Bank `-FEDBNK`; confirmed by you, 21 December 2026
- [x] One parser per bank, with a unit test for every sample message — `capture/sms`: Kotak and Jupiter readers, all 57 samples pass (nothing to see on the phone until task 4)
- [x] SMS receiver plus a one-time inbox import of messages from the 1st of the current month — confirmed on the phone, 21 December 2026: this month imported, and a real ₹1 UPI payment showed within 5 seconds
- [x] “Unrecognised messages” screen listing bank SMS that failed to parse, so you can send samples to Claude Code — confirmed on the phone, 21 December 2026

**Done when:** every sample passes its test and a real payment shows up in the app within 5 seconds. — **Passed on the phone, 21 December 2026.**

## Phase 4 — Jupiter notifications and own transfers

*Made smaller with your OK, 25 December 2026 (D-093): the payment apps are no longer read, because the bank SMS already covers payments from a bank account.*

- [x] Notification listener — built for six payment apps, confirmed on the phone, 21 December 2026; since 25 December 2026 it reads only the Jupiter app (D-093)
- [x] Read the Jupiter app's "Money Credited" notification and save it as money received in Jupiter — confirmed on the phone, 25 December 2026
- [x] Duplicate check: a notification posted twice, or a bank SMS for the same money, adds nothing — tested on the laptop
- [x] Detect transfers from Kotak to Jupiter and leave them out of spending: same amount within 5 minutes (D-094) — confirmed on the phone, 25 December 2026

**Done when:** a small Kotak-to-Jupiter transfer shows as a transfer (Kotak out, Jupiter in), each side once, and doesn't change this month's spending. — **Passed on the phone, 25 December 2026.**

## Phase 5 — Categorisation engine

*Started early, on the Phase 4 branch.*

- [~] Rule types (merchant name built; the others not yet): merchant name, UPI ID contains, keyword, amount range, account
- [~] Priority order (built): your rules, then learned matches, then built-in rules, then the review inbox
- [~] (built, waiting for your check) After you recategorise one, it asks “Always put Ramesh Kirana in Groceries?”
- [x] Built-in rules for common Indian merchants such as Swiggy, Zomato, Blinkit, Zepto, Uber, Ola, Rapido, IRCTC, Amazon, Flipkart, Jio and Airtel
- [x] Review inbox and bulk recategorise — the "Sort payments" screen
- [x] Add earlier months from bank SMS ("Add older payments")

**Done when:** after 2 weeks of corrections, at least 90% of new transactions land in the right category without help.

## Phase 6 — Insights and search

- [x] Category breakdown for any month or year, with month-by-month totals
- [x] This month compared with last — on "Spending by category"; confirmed on the phone, 25 December 2026
- [x] Top merchants — "Paid most to" on "Spending by category", with a three-month view; totals checked on the phone, 25 December 2026
- [x] Full-text search and filters — `feature/search`, opened from Transactions; totals checked on the phone, 25 December 2026
- [x] CSV export of any filtered list — "Save as file" on the search screen; confirmed on the phone, 25 December 2026

**Done when:** you can answer “How much did I spend on food in the last 3 months?” in 2 taps. — **Passed on the phone, 25 December 2026** ("By month and year", then "3 months").

## Phase 7 — Budgets and alerts

- [x] Monthly limit per category, with an optional overall limit — confirmed on the phone, 25 December 2026
- [x] Notifications at 80% and 100%, checked when a transaction is saved, not on a timer — 80% alert confirmed on the phone, 25 December 2026
- [x] Optional rollover of unspent budget into the next month — off at first; tested on the laptop, first visible on the phone after a month ends

**Done when:** a payment that pushes a budget past 80% triggers a notification at once.

## Phase 8 — Subscriptions and bills

*Done 25 December 2026 (D-096 to D-102), tagged `phase-8`.*

- [x] Detect recurring payments: same merchant, similar amount, a regular monthly or yearly gap, at least 2 occurrences — works on the phone
- [x] You confirm or dismiss each detected subscription — tested on the laptop
- [x] Manual bills such as rent, EMI, electricity and phone recharge — tried on the phone with a made-up bill
- [x] Reminder a set number of days before each due date, from the daily job — came by itself on the phone, 25 December 2026, with the check planned for 2 minutes later instead of 9 am
- [x] A bill is marked paid automatically when a matching transaction arrives — tested on the laptop, not yet seen with a real payment

**Done when:** a confirmed subscription shows its next date and a reminder fires before it.

## Phase 9 — Lend and borrow

*Done 25 December 2026 (D-103 to D-108), tagged `phase-9`; the owner confirmed it on the phone.*

- [x] People list, typed by you; the app does not read your contacts — works on the phone with a test person
- [x] Mark any transaction as “lent to” or “borrowed from” someone, or split a bill — a loan tried on the phone, splitting tested on the laptop
- [x] Running balance per person, settle-up entries and optional reminders — a repayment cleared a test loan on the phone; reminders tested on the laptop

**Done when:** a UPI payment to a friend can be marked as a loan, and their repayment clears the balance.

## Phase 10 — Backup, restore and statement import

- [x] Encrypted export to a location you pick, such as Downloads or Google Drive, through Android’s file picker
- [x] Restore from a backup file with its password — you restored your own backup in a freshly installed Copper Test and confirmed it matches
- [~] (built and tested on the laptop, not seen on the phone yet) Monthly reminder to make a backup
- [x] Import CSV statements from Kotak, with duplicate checks against existing entries
- Left for later: the same for Jupiter (optional: its payments already come by SMS and notification)

**Done when:** a restore onto a freshly installed app gives identical data.

## Phase 11 — Polish and audits

- [ ] Empty states, loading states, small animations and haptics
- [ ] Accessibility: TalkBack labels, font scaling to 200%, contrast checks
- [ ] 3-day battery test, aiming for under 1%
- [ ] Security checklist (see Security and privacy) verified one item at a time
- [ ] Signed release build with R8, app icon and version 1.0

**Done when:** every checklist item is ticked and you’ve used the app daily for 2 weeks without fixing anything by hand.
