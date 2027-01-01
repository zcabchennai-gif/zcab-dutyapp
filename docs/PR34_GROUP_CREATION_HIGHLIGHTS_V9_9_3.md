# PR #34 — Student group creation and highlights (V9.9.3)

Updated 2026-12-23 on the existing Draft PR #34 branch.

## Saved changes
- Fixed the Admin Create Group save details so the new group fields match the Firestore rules.
- The create form accepts a group name, school/college name, and an optional important highlight.
- New group cards appear in the school-wise directory even when they have no students yet.
- Every group card has a direct Manage Group / Add Students action that opens the existing student-management screen.
- Admin can add or edit a highlight on an existing group. This writes only the group highlight and update metadata.
- Existing saved highlight values are loaded for both standard and custom groups.
- Group search also checks the highlight text.
- App version raised to 9.9.3 / version code 102.
- APK artifact name is `zcab-v9-9-3-debug-apk`.

## Data and access safety
- Group writes remain Admin-only.
- The Firestore allowed-field list was extended only for validated group metadata: schoolName, highlight (maximum 280 characters), createdBy and createdAt. Existing role checks and driver GPS/assignment permissions were not relaxed.
- Student subcollections are not read-modify-written by group create/highlight actions.
- No WhatsApp groups are accessed or changed.
- Morning and afternoon student rosters and schedules are not changed by these operations.
- Firebase login, driver assignments, GPS/live tracking, calls, WhatsApp launching, Maps, attendance, and trip lifecycle code were not changed by this follow-up.
- PR #34 stays open, Draft and unmerged.

## Still needs verification
- Confirm the Android tests and APK build pass for the final commit.
- Install on the owner's Infinix GT 30 Pro / Android 16 and test creating a new group, adding/editing a highlight, and reopening the group list.
- Confirm the live Firestore project accepts the validated metadata fields under the deployed rules.
- Recheck existing morning/afternoon groups and records on the phone. No test has inspected or modified live customer records.
- Full app regression testing is still required before the owner approves a merge.

## Delivery
- This is a native Android app. A standalone HTML page cannot replace its Firebase login, GPS tracking, Android permissions, calls or map actions. The test deliverable is the Android APK, not an HTML website.
