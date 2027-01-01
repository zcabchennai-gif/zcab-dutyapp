# PR #34 — Build #628 Dark Mode readability follow-up

## Saved changes
- Driver Workspace identity name now uses bright white text in Dark Mode.
- Parent Approvals pending and approved account names now use bright white text in Dark Mode. This covers parent, college student and driver name rows.
- The native four-workspace switcher now uses the same dark-green panel style as Admin + Driver in Dark Mode, with dark inactive tabs and readable pale text. Light Mode keeps the light switcher.
- Driver Select Institution panel, institution choices and Live Driver Location card now use dark surfaces and light text in Dark Mode.
- A shared system-bar update is applied after the screen is attached and whenever the theme changes. Dark Mode requests light status/navigation icons; Light Mode requests dark icons. This covers Sign in and the native workspace screens as well as the Admin + Driver switch.
- Added a transparent Dark Mode crown mark and use it in the Compose and native app headers. The existing Light Mode logo remains unchanged.
- App version is now 9.9.1 (version code 100).

## Existing features checked in source
- Google Contacts import still uses Android's single-contact picker and reads only the contact selected by the user.
- Existing duplicate check still compares normalized phone numbers across the eight standard school/college shift rosters before adding a contact.
- Customer list Backup / Restore actions remain in the Add / Manage Groups & Students area. Restore adds missing records and does not replace or delete existing rows.
- Al Hira Model School Morning and Afternoon remain in the eight standard duty-group choices and Driver assigned-group filters.
- Driver DUTY OFF remains gray and DUTY ON remains green.
- Owner / Driver Mohamed Ziaulhaq default, arrival bell buttons, and Owner-Driver note are retained.

## Not yet proven
- These checks are based on the saved app source. The contact picker, duplicate behavior against live Firestore data, backup/restore file flow, and actual Driver group visibility still need testing on the Infinix GT 30 Pro.
- Status-bar colors, logo appearance, and all screen colors need visual confirmation on the phone.
- Parent bell alert delivery to a separate parent phone and one-hour GPS auto-stop (including app-background/app-closed behavior) still need phone testing.
- Login, GPS, live tracking, permissions, Call, WhatsApp and Maps need normal regression testing.

## Safety
- No account records were deleted. Asma Siddiqa and Mohamed Ziaulhaq were not targeted or modified.
- No login, GPS service, location permissions, or Firestore security rules were changed.
- No separate HTML file or website was created.
- PR #34 stays Draft and unmerged until the owner tests and approves.
