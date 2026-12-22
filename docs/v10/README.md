# Z-CAB V10 — Foundation and Product Blueprint

## Purpose
Build a dependable school and college transport app using the approved WhatsApp Business-inspired HTML reference as the visual guide. This document is the first planning milestone; it does not replace the existing V9.8 app or change PR #34.

## Owner account
The business owner uses one Firebase account with combined Owner + Admin + Driver permissions. The user can switch workspaces without signing out or changing Firebase Authentication identity. Driver duties remain filtered to the driver's UID. Owner/Admin views can manage all authorized school groups.

## Home and catalog
- Z-CAB business profile with logo, service description and contact information.
- Four service cards: SIET College / Day-Evening; Anjuman Matriculation Higher Secondary School; Al Hira Model School; AHI Academy for Women Community College.
- Each card shows Two-Way Services, live student total, assigned driver and an Open Group action.
- School names, counts and driver assignments must come from Firestore; never hard-code sample values in production.

## School group
- One school group page with school name, assigned driver and shift details.
- Student duty cards show only information permitted to the signed-in role.
- One-touch actions: call parent, open WhatsApp, navigate to home and navigate to school.
- Duty lifecycle: Assigned → Pickup started → Reached pickup → En route → Arrived → Completed.
- Driver can update only duties assigned to that driver, unless the user has Owner/Admin permission.

## Communication and location
- Group text messages, voice recordings and permitted photo attachments.
- Parent and driver arrival updates.
- Share live location for a maximum of one hour; automatically expire sharing after one hour.
- Location must be available only to authorized members of the relevant duty group.
- Use Android foreground location service with clear permission and notification handling. Do not claim live tracking works until tested on two physical phones.

## Workspaces
1. Owner + Admin + Driver — combined access for the business owner.
2. Admin Workplace — schools, students, shifts, approvals, driver assignment and business-wide monitoring.
3. Parent — own child, relevant group communication, arrival updates and authorized live tracking.
4. Driver — assigned groups and assigned student duties only.

## Technical baseline
- Android: Kotlin, Jetpack Compose, Material 3.
- Authentication and data: Firebase Authentication and Cloud Firestore.
- Voice/photo media: Firebase Storage with access rules.
- Notifications: Firebase Cloud Messaging.
- GPS: Android location services and a foreground service.
- Navigation: Google Maps intents or supported Maps SDK integration.
- CI: GitHub Actions; produce debug APKs for device testing.

## Delivery gates
1. Foundation: app launches, navigation and theme are stable.
2. Authentication: role permissions are verified.
3. Catalog: four school cards show correct Firestore-backed data.
4. Group and assignment: owner/admin assigns a duty; driver sees only assigned duties.
5. Communication: messages and voice/photo permissions work.
6. GPS: one-hour sharing and expiry are verified between two phones.
7. Parent flow: arrival updates and tracking are verified.
8. Regression: login, duty lifecycle, GPS, live sync, call, WhatsApp, Maps and approval controls all pass.

## Safety and release rules
- Never weaken Firestore security rules to make a feature work.
- Do not expose student or parent contact details to unauthorized accounts.
- Do not merge or release until the owner has installed and tested the APK on the Infinix GT 30 Pro running Android 16.
- Keep PR #34 Draft and unmerged. Z-CAB V10 work is isolated on `feature/zcab-v10-foundation`.
- This branch starts from `main`; existing application code is not being overwritten in this planning milestone. A separate V10 implementation structure must be reviewed before changing production app sources.

## First implementation task
Inspect the existing app entry point, navigation, theme, Firebase models and GitHub Actions build workflow. Then propose the smallest isolated V10 foundation module and compile/test it before migrating any existing functionality.
