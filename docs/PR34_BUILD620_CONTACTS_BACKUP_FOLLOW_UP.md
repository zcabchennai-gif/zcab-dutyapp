# PR #34 — Build #620 follow-up: selected contacts and customer backup

Updated 2026-12-23 on the existing Draft PR #34 branch.

## Saved source changes
- Added **IMPORT FROM GOOGLE CONTACTS** beside the Step 2 approved parent/student picker and on the All Groups & Students management page.
- Uses Android's one-contact picker. It reads only the contact selected by the owner; the app does not scan or upload the complete phonebook and does not ask for broad contact permission.
- Selected contact name and phone are checked against existing student roster phone numbers across the eight standard Morning/Afternoon groups before a new customer row is added.
- The Admin chooses the target school/college and Morning/Afternoon shift. If the signed-in owner profile has a driver ID, the group is linked to that same account as the default driver.
- Added customer roster backup and restore through Android's file picker. The owner can choose a local file or a connected Google Drive location. Restore adds missing phone-number records only; it does not replace or delete existing records.
- Dark mode now applies bright status-bar icons; Light mode applies dark status-bar icons when each native screen is opened.
- Driver duty OFF appearance is gray; ON remains green.
- App version is raised to 9.9.0 / version code 99 for a new APK.

## Kept
- Existing approved-parent/student picker, owner-driver assignment behavior, bell artwork, four workspace order, menu, crown logo resource, login, GPS and live tracking code, account records and Firestore security rules are unchanged by this update.
- No account deletion or account migration was added.
- No separate HTML file or website was added.

## Not yet proven
- The new Android build must finish with a green check before this update is called build-successful.
- Contact import, duplicate detection against real customer records, backup/restore using Google Drive, logo appearance, four-school Driver list, parent arrival notification delivery and one-hour GPS auto-stop need owner phone testing.
- A successful APK build does not prove that parent alerts arrive when the Parent app is closed or offline. The one-hour timer also needs a full real-device run.
- Mohamed Ziaulhaq's default driver assignment still depends on the live owner profile and existing approved driver fields being present.

**Safety gate:** PR #34 stays open, Draft and unmerged. No real customer account is deleted.
