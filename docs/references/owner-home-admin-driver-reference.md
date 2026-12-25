# Z-CAB Owner Home + Admin / Driver Screenshot Reference

## Source screenshots
- Baseline screenshot: the supplied narrow dark-mode Z-CAB home screen.
- Target screenshot: the supplied light emerald glassmorphism Z-CAB owner home screen.
- The target screenshot is the visual source of truth for this upgrade. Example names, counts, phone numbers and duty details in the screenshot are illustrative only and must never be hardcoded as production records.

## Required screen order
1. Compact Z-CAB brand header with account greeting, Admin indicator and Light/Night toggle.
2. Workspace switcher with Driver, Admin and Assign Duties actions. Admin and Driver must remain available to the same approved owner account without changing Firebase role or creating a second login.
3. Owner Home heading and short fleet summary.
4. Today at a Glance cards: Duty Groups, Active and Pending. Values must come from live app state.
5. My Driver Duty card: Driver ID, current duty status, Start Duty, End Duty and today's schedule action.
6. Easy Assign Students panel:
   - Step 1: choose target duty group and shift.
   - Step 2: find/select students and show selected count.
   - Step 3: confirm assignment.
   - Use existing group/student data and safe Firestore operations; do not invent or hardcode sample students.
   - Where a multi-select assignment flow is not implemented, route to the existing group/student management screen and label the action honestly.
7. All Z-CAB Duty Groups on Owner Home. Render all six existing school/college shift groups using the current Firestore-backed Admin fleet renderer.
8. Duty cards show group/shift, assigned driver, student roster and count, pickup/drop-off details, progress/status, attendance and existing student actions. Keep completed duties visually distinct and preserve existing completion behavior.
9. Bottom navigation: Home, Driver and Student Duty.
10. Secure account footer with About and Sign Out.

## Behavior and security
- Admin fleet view is fleet-wide.
- Driver view must remain filtered by the signed-in Firebase UID.
- Owner's Admin role and permissions must remain intact when opening Driver workspace.
- Preserve Firebase Authentication, existing Firestore schema/rules, GPS tracking, attendance, duty history and trip lifecycle.
- Do not create duplicate duty cards or duplicate student records.
- Do not show demo screenshot values as live data.
- Preserve About navigation and Sign Out.
- Keep PR #34 Draft and unmerged until owner installs and tests the APK on Infinix GT 30 Pro / Android 16 and explicitly approves.

## Current upgrade note
- Owner Home now includes the live Admin fleet duty-group renderer below the student-management shortcut.
- The student shortcut opens the existing All Groups & Students screen. It is not yet a dedicated inline multi-select student assignment wizard; do not describe it as one until that workflow is implemented and tested.


## About screen upgrade
- Keep the About entry in the secure account footer.
- Show app name, version, build number and package identifier.
- Explain one approved account can use both Admin and Driver workspaces without changing role.
- Explain Admin fleet and roster responsibilities separately from Driver assigned-duty access.
- Explain Firebase account/duty data and when live location is shared.
- Include a short privacy reminder and support directions.
- Provide a clear Back to Z-CAB Home action.
- Do not expose credentials, private student records or sensitive account details on About.

## Validation note
The About screen content has been expanded in the app source. The full inline three-step student multi-select wizard remains a separate implementation item; the current home shortcut opens the existing group/student management screen. Do not claim that the target screenshot's full wizard is complete until implemented and tested.


## Implemented three-step assignment workflow
- Step 1 selects one of six institution/shift duty groups and an approved driver.
- Step 2 loads monthly schedule records for the selected group, filters by student name, displays selectable checkboxes and selected count.
- Step 3 assigns the selected schedule students and driver in one Firestore batch.
- The workflow checks the maximum of 10 students per group and excludes schedule records already imported into that target group.
- Group Management remains available for manual student records, editing, attendance and existing roster operations.
- This is not a cross-group student-transfer tool; it uses available monthly-schedule records and target-group duplicate checks.

- Added a direct `+ GROUP` action in the Owner Home All Z-CAB Duty Groups heading; it opens the existing Admin duty-group management flow.


## Build #504 screenshot review follow-up
- The Owner Home assignment panel now falls back to unassigned Pending parent booking requests when no monthly-schedule records are available for the selected group. Booking candidates require a passenger name and linked parent UID, and are filtered to avoid entries already assigned to that group.
- Assigning a pending booking creates the group student record and updates the booking to Approved with group linkage in the same Firestore batch.
- Admin duty-group cards use live Firestore listeners for group status, assigned driver and schedule time. Dashboard totals and group assignment filters update from live dutyGroupControls snapshots.
- Student capacity summaries listen to each group's students subcollection. The Admin and Driver duty-group renderer now listens to live group changes and refreshes the roster subscriptions, so changes made on one device can appear on other signed-in devices.
- Admin duty cards use tighter spacing to reduce excessive scrolling while retaining the existing duty controls.
- Listener registrations are removed when navigating away from the screen and when the activity is destroyed.
- The About page retains the previously added app identity, workspace access, Firebase/GPS and privacy information.
