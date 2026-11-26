# Notes for AI assistants and new developers

- Read README.md "Hard rules" first. Never change applicationId `in.mobos.kiosk` or the signing setup.
- Pure logic goes in `logic/` (no Android imports) with a unit test. Android glue goes in `app/`.
- Run logic tests without the Android SDK: `LOGIC_ONLY=1 ./gradlew :logic:test`.
- Full build needs the Android SDK (CI has it): `./gradlew :logic:test :app:assembleRelease`.
- Every DevicePolicyManager call must be wrapped so one failure can't crash the home screen.
- New mode: docs/ADDING_A_MODE.md. New setting: Prefs.kt (+ SetupActivity, + Policy.kt/RemoteSync if remote).
- Keep docs/CODE_GUIDE.md and docs/RUNBOOK.md in sync with code changes.
- Commits: author "Eishaan Khatri <143517737+Eishaan-Khatri@users.noreply.github.com>", helpers as Co-Authored-By.
