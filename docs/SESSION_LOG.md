# Session log

One line per session. The detailed log up to 25 December 2026 is kept privately.

- 2026-12-21: Phases 0 to 3 built, confirmed on the phone and merged: skeleton, encrypted ledger and app lock, cash widget, bank SMS capture.
- 2026-12-21: Phase 4 task 1 (payment notification listener) built and confirmed; tasks 2 to 4 paused (D-072).
- 2026-12-25: Sorting into categories, "Family and friends", older payments and "Spending by category" built (D-073 to D-079). 145 unit tests pass.
- 2026-12-25: New public repository with a fresh history and nothing personal in it (D-080, GUARDRAILS 10).
- 2026-12-25: "Spending by category" compares each month with the one before (D-081). 151 unit tests pass; confirmed by the owner on the phone.
- 2026-12-25: Phase 7 built: budgets, alerts at 80% and 100%, optional carry-over, first database migration (D-082 to D-087). 182 unit tests and 3 on-device tests pass; installed on the phone, Home's amounts unchanged. The owner confirmed the 80% alert on the phone.
- 2026-12-25: Phase 6 on branch `phase-6-insights`: "Paid most to", three months, search with filters, CSV export (D-089 to D-092). 206 unit tests pass. Totals compared on the phone at the owner's request; the owner confirmed the CSV on the phone. Phases 4 to 7 so far merged into `main` on the laptop. Notes and settings now name the public repository as the only one (D-088).
- 2026-12-25: Phase 4 made smaller on branch `phase-4-jupiter`: Jupiter credits from the app's notification, Kotak-to-Jupiter transfers matched by amount and time, the six payment apps dropped (D-093 to D-095). 224 unit tests pass; the owner confirmed it on the phone.
- 2026-12-25: Phase 8 built on branch `phase-8-bills`: repeating payments found, bills typed by hand, reminders from Copper's first daily job, bills ticked by matching payments, database version 3 (D-096 to D-102). 280 unit tests and 3 database tests on the phone pass; installed, entry count unchanged. The owner chose reminders with the name and no amount. Waiting for the owner's check.
- 2026-12-25: Phase 8 done. A temporary build planned the daily check 2 minutes ahead and the reminder came by itself; the normal 9:00 version was put back and the entry count is unchanged. The owner said to finish: tagged `phase-8`, merged into `main` on the laptop.
- 2026-12-25: Phase 9 built on branch `phase-9-lend-borrow`: people, loans, split bills, questions about repayments, reminders without a name, database version 4 (D-103 to D-108). 332 unit tests and 4 on-device tests pass; installed after a safety copy, entry count and totals unchanged. A labelled test loan and repayment worked on the phone and was removed. Waiting for the owner's check.
- 2026-12-25: Phase 9 done: the owner confirmed it on the phone. Tagged `phase-9`, merged into `main` on the laptop.
- 2026-12-25: Phase 10, first part, on branch `phase-10-backup`: password-locked backup, restore with undo, monthly reminder (D-109 to D-114). 364 unit tests and 8 on-device tests pass. In a separate test app with made-up data, a restore onto a fresh install was identical in every table; a wrong password, a damaged file and a restore killed halfway did no harm. Installed after a safety copy, entry count unchanged. Waiting for the owner's check.
- 2026-12-25: The owner made a real backup, restored it in Copper Test and confirmed it matches. Copper Test removed from the phone. Next: statement import.
- 2026-12-25: Kotak statement import built (D-115 to D-119) from a masked sample: three groups, nothing saved before a tap, refused if the balances don't add up. 384 unit tests pass; tried in Copper Test with the made-up statement. On the phone, entry count unchanged. Waiting for the owner's check. If a build hangs with an idle computer, two KSP workers are stuck: stop that build and start it again.
- 2026-12-25: The owner confirmed Kotak statement import on the phone. Phase 10 merged into `main` and tagged `phase-10`. Jupiter statements left for later.
