# SportPro — isolated Firebase Emulator runtime validation

Everything here targets the **local emulator only** (project `demo-sportpro`). Nothing connects to
the shared Firebase project, nothing is deployed, and the NVIDIA AI key is blank in this variant.

## How isolation works
- Gradle build type `emulator` → application id `com.example.sportprog3.emulator`, label "SportPro EMU".
  `debug` and `release` are unchanged.
- `app/src/emulator/google-services.json` is a fake config (project `demo-sportpro`, fake API key), so the
  Android Firebase project id equals the emulator project id. It is the only file the emulator variant reads.
- `FirebaseEmulator.configureIfEnabled()` (called first in `SportProApplication.onCreate`) points Auth to
  `10.0.2.2:9099` and Firestore to `10.0.2.2:8080` (memory cache), and **throws** if the project id is not
  `demo-sportpro` (fail closed, no fallback to remote).
- Cleartext HTTP is allowed only for `10.0.2.2` in this variant (network security config).
- `NVIDIA_API_KEY` is `""` → AI summary is "not configured"; no external AI request is possible.

## Start and seed (PowerShell, from the repo root)
```powershell
cd firebase
npm install                      # first time only
npm run emulators:start          # terminal 1: Auth 9099 + Firestore 8080, loads ../firebase/firestore.rules
# terminal 2:
cd firebase
npm run seed:emulator            # idempotent; npm run seed:emulator:reset wipes Auth+Firestore first
```
All seeded accounts use password `Sportpro-demo-1` (emulator only):

| Account | Role / state |
|---|---|
| admin@demo.sportpro | Administrador, approved |
| coach1@demo.sportpro | Entrenador, approved, assigned to **Los Cedros** |
| coach2@demo.sportpro | Entrenador, approved, **unassigned** |
| coachpending@demo.sportpro | Entrenador, **pending approval** |
| player1..3@demo.sportpro | Jugador, active in Los Cedros (membership id = uid) |
| player4@demo.sportpro | Jugador, active in **Halcones** |
| parent1@demo.sportpro | Padre de familia, linked to player1 |

Teams: Los Cedros (coach1), Halcones (no coach). Sessions: `seed-session-1`, `seed-session-2` (Los Cedros),
`seed-session-other-team` (Halcones, for unauthorized checks).

## Run the app
Android Studio → Build Variants → module `app` → **emulatorDebug**… (the build type is named `emulator`;
select variant `emulator`). Use an Android Virtual Device (10.0.2.2 maps to the PC). Package
`com.example.sportprog3.emulator` installs side by side with the normal app.

## Return to the normal build
Build Variants → `debug` (or `release`). Stop the emulator terminal (Ctrl+C). Optionally uninstall
`com.example.sportprog3.emulator`. No other cleanup is required.

## Manual E2E checklist (record PASS/FAIL + Logcat `PERMISSION_DENIED` lines)
After every reset run `npm run seed:emulator:reset`.

1. **Registration/login**: register a new Jugador → can log in. Register a new Entrenador → blocked as pending.
   Log in as admin, coach1, player1, parent1 (each lands in its role navigation).
2. **Coach approval/assignment**: admin approves `coachpending` (Entrenador list); log in as it → access works.
   Admin assigns `coach2` as principal of Halcones; log in as coach2 → Halcones visible. Admin ends the assignment.
3. **Team/roster access**: coach1 sees only Los Cedros with 3 players; coach2 (before assignment) sees none.
4. **Training create/edit**: coach1 creates a Los Cedros session and edits it; verify it persists after relogin.
5. **Attendance create/update**: coach1 → seed-session-1 → mark mixed states → Save succeeds (no
   PERMISSION_DENIED); change a state → Save again succeeds.
6. **Persistence**: leave the screen, kill and reopen the app, re-open the session → states preserved.
7. **Visibility**: player1 and parent1 dashboards show attendance summary for player1.
   (Known: the views match `jugadorUid`/`membresiaId` and show a blank date because `creadoEn` is not written.)
8. **Unauthorized**: as player1/parent1 no training/attendance controls are available; as coach1 the Halcones
   session is not manageable. Rules-level denials are covered by `npm run test:attendance`.
9. **Switching sessions**: coach1 opens seed-session-1, saves, switches to seed-session-2 → roster shows
   no states from session 1; save there and return to session 1 → each keeps its own states.
10. **Logout/other role**: log out, log in as player1, then admin → no stale data or role leakage.

## Rules and tests
`firestore.rules` is a **development candidate, not approved for shared Firebase deployment** (partial
TECH-005 hardening; see the known gaps in the file header).

```powershell
cd firebase
npm run test:attendance          # TAP reporter (ASCII); read the "# tests/# pass/# fail" lines
```
Tests named `KNOWN LIMITATION` pass when an insecure behavior is reproduced; they are **not** security passes.
