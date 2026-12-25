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
10. The only GitHub repository, `copper`, is PUBLIC; there is no private one. Nothing personal may be committed or published, in files, commit messages
    or pull requests: no real names of people, email or home address, phone, account, card, UPI or reference numbers,
    real SMS or notification text, real dates or amounts of payments, balances, employer, salary, or how the owner pays.
    Such notes stay on the laptop. Publish only with `bash tools/privacy/publish.sh "message"`, which checks first; never
    push to the remote `public` any other way. The check can't judge plain-English notes, so read the changed docs too.
    Never print or search `samples/raw/`.
