# PR #34 — Build #592 follow-up

Updated on 2026-12-23. This record separates code changes from checks that still require a real phone and parent account.

## Changes saved in this follow-up commit

- Parent arrival buttons now update the selected student's Firestore drop status and timestamps, as well as adding the event to duty history. The Parent app's existing student listener can recognise the new "Reached Home" status and the existing "Arrived" school status.
- Group live-location sharing now checks its stored one-hour end time during GPS updates. Expired timed shares are marked inactive and the group GPS service stops when no other assigned group remains active.
- A shared ☰ MENU is added below the workspace/navigation controls on the legacy Driver, Admin Workplace and Parent-related pages.
- The Parent Approvals workspace now opens the actual account-approval screen, rather than the read-only Parent Check preview.
- Login, Firestore rules and permission declarations are not changed by this follow-up.

## Still requires verification

- Old Home content is not certified removed on a physical device.
- The Admin + Driver Home and the three separate workspaces need visual review on Infinix GT 30 Pro / Android 16.
- Four school cards need visual review to confirm no unwanted controls remain.
- Light and Night mode readability needs device review. Legacy screens still contain fixed light surfaces and are not certified as fully dark-mode aware.
- Parent arrival notification delivery has not been tested with a separate signed-in Parent phone. The app currently creates local notifications from the Parent app's live Firestore listener; this is not proof of a push notification when the Parent app is closed or offline.
- The one-hour timer code is saved, but automatic stop needs a real-device test with GPS running for the full hour and after app/background transitions.
- Login, GPS permissions, live tracking, calls, WhatsApp and Maps require regression testing after the new APK build.

## Safety gate

Keep PR #34 open and Draft. Do not merge until the owner tests the new APK and explicitly approves.


## Build #608 screenshot follow-up — requested corrections (2026-12-23)

### Saved source changes in this PR #34 update
- Added the crown logo and full Z-CAB DUTY MANAGEMENT brand line to the Admin + Driver screen.
- Added the crown logo beside the Z-CAB DRIVER DUTY title on the Driver screen.
- Standardized the Light/Dark switch appearance and moved it directly below the menu on the legacy Driver, Admin Workplace, Parent Approvals and All Groups & Students pages. The Admin + Driver switch remains below its menu.
- Removed the extra HOME button and the extra BACK TO ADMIN HOME button from All Groups & Students. Its top header now uses the menu-only layout; PERMISSIONS remains in the menu.
- Added bottom scrolling space to the Driver screen.
- Changed student pickup/drop display to readable text instead of exposing long raw map URLs; existing map actions remain available.
- Changed the student navigation label to SCHOOL NAV.
- Existing Reached Home / Reached School controls already use bell symbols; existing reminder control is being kept as a bell-style action.
- No account deletion code, Firebase login, location permissions, GPS service or Firestore security rules are changed in this update.

### Still requires verification
- Review all four workspace screens in Light and Dark mode on the Infinix GT 30 Pro, including status-bar clock/battery contrast and the Driver footer.
- Verify all four institutions and their shift labels/times against live Firestore records; no schedule records are rewritten by this UI cleanup.
- Verify parent arrival alerts on a separate Parent phone and verify one-hour GPS auto-stop after a full hour, including background/app-closed conditions.
- Run regression tests for login, GPS/live tracking, permissions, Call, WhatsApp, Maps and account approval controls.

**PR #34 must remain Draft and unmerged. No real account, including Asma Siddiqa, may be deleted.**
