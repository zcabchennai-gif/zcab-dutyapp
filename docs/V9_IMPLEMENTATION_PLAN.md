# Z-CAB V9 Complete Implementation Plan

## Release intent
Build one integrated Android release for Admin, Driver and Parent while preserving the existing Firebase project, package ID (`com.zcab.app`), user accounts, trips, duty groups, attendance and live GPS data.

This document is the implementation and acceptance checklist. A checklist item is not considered complete until its code, security rules, automated checks and device test are verified.

## Product requirements

### Admin workspace
- Approve and manage Parent, Student and Driver accounts; enforce role separation.
- Create and edit School, College, Women Academy and custom duty groups.
- Assign approved drivers and maintain independent per-group switches and schedules.
- Review bookings, trips, attendance, duty history and fleet connection state.
- Execute a duty idempotently: duplicate taps/events must not create duplicate trip starts; starting a duty must never mark it completed.
- Upload monthly schedules and trip/student documents.

### Driver workspace
- Show only groups assigned to the signed-in driver, in configured stop order.
- Show student/parent details with safe call and WhatsApp actions.
- Provide pickup/drop navigation, attendance, trip checkpoints and next-duty reminders.
- Share live vehicle location only during an authorized active duty and with required permissions.
- Provide a clear connected/disconnected state and stop sharing when a trip ends.

### Parent workspace
- Show only linked children and their assigned group/driver.
- Show trip state and fresh/stale GPS status with last-update time.
- Receive relevant pickup, onboard, drop and delay notifications.
- Do not expose other families' student or trip information.

### Data and security
- Preserve existing `users`, `trips`, `dutyGroupControls`, `dutySchedules` and history data; use additive migrations only.
- Store uploaded bytes in Firebase Storage; keep only path, content type, size, owner, timestamps and related IDs in Firestore.
- Use server timestamps for audit events.
- Make N2N/duty history append-only for clients.
- Enforce Admin, assigned Driver and linked Parent access in Firestore and Storage rules.
- Validate trip lifecycle transitions: Assigned → Pickup started → Child onboard → Reached destination → Completed.
- Validate coordinates and reject unauthorized or stale driver updates.

### UI and accessibility
- Keep the approved white / emerald green / black palette, pale-mint surfaces and readable bold typography.
- Keep consistent Z-CAB branding and launcher icon.
- Provide working back navigation, visible button states, haptic feedback and accessible touch targets.
- Ensure text contrast on every card, switch, input, status bar and dialog.

## Required verification gates
1. Static review of all modified Kotlin, Gradle, manifest and Firebase rules.
2. Debug APK build and signature/package verification in GitHub Actions.
3. Automated tests for role access, trip state transitions, duplicate duty execution, sorting, upload metadata and GPS freshness.
4. Install and test on Infinix GT 30 Pro / Android 16:
   - sign-in and role routing
   - Admin approvals, group creation, driver assignment and independent switches
   - Driver assigned-only roster, call/WhatsApp, navigation, attendance and checkpoints
   - Parent linked-child-only view, notifications and live/stale GPS
   - upload/download permissions and failure handling
   - back navigation, haptics, text contrast and app relaunch
5. Keep PR in Draft until the device test is explicitly confirmed by the project owner. Do not merge without that confirmation.

## Implementation notes
- Existing source currently uses package ID `com.zcab.app`, compile/target SDK 35, min SDK 24 and Java 17. Preserve these unless a verified compatibility requirement demands a change.
- Existing screens contain both native Android Views and Compose UI. Avoid replacing working flows wholesale; integrate incrementally and test both navigation paths.
- Existing Firestore rules already contain role-aware user, duty-group and trip access patterns. Review the complete rules before extending them; never deploy permissive rules.
- Do not claim a feature is complete based solely on a successful APK build.
