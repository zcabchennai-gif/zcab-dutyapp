# Z-CAB V3.1 — Firestore Cloud Trip Management

## Firebase project
- Project: `z-cab-project`
- Android package: `com.zcab.app`
- Auth: Firebase Email/Password
- Database: Cloud Firestore

## Enable Firebase services
1. In Firebase Console, enable Authentication → Email/Password.
2. Create Firestore Database in Production mode.
3. Publish the rules from `firestore.rules`.

## First administrator
Create the first Admin in Firebase Authentication, then create `users/{AUTH_UID}` in Firestore with:
- `uid`: exact Auth UID (string)
- `displayName`: administrator name (string)
- `email`: email address (string)
- `role`: `admin` (string)
- `createdAt`: timestamp

## Approve Parent and Driver accounts
1. Parent and Driver each register in the app.
2. Each new account creates a `users/{uid}` document with role `pending`.
3. Admin verifies the person in Firebase Console.
4. Admin changes that user's `role` field to exactly `parent` or `driver`.
5. Copy each user's Authentication UID. The Admin needs the Parent UID and Driver UID when creating a trip.

Only trusted administrators should edit roles. Never allow users to choose or change their own role.

## Cloud trip workflow
1. Admin opens Admin workspace and creates a trip.
2. Enter passenger/child name, driver display name, exact Driver Firebase UID, exact Parent Firebase UID, route and pickup time.
3. Firestore rules confirm that the selected accounts have the `driver` and `parent` roles.
4. The trip is stored in the `trips` collection.
5. The assigned Driver sees only trips where `driverUid` matches their signed-in UID.
6. The assigned Parent sees only trips where `parentUid` matches their signed-in UID.
7. Driver checkpoint updates are written to Firestore and appear in the Admin and Parent views through real-time listeners.

## Firestore data
Each trip contains:
- `child`, `driverName`, `driverUid`, `parentUid`
- `route`, `pickup`
- `step`, `status`, `update`
- `createdAt`, `updatedAt`, `createdBy`

## Security notes and limitations
- Firestore rules restrict trip creation/deletion to Admin.
- Driver can only update the status/checkpoint fields of their own assigned trips.
- Parent can read only trips assigned to their UID.
- Admin can read all trips.
- Parent-child linkage is currently established by the Admin selecting a Parent UID on the trip; a separate invitation/verification flow is not yet implemented.
- Live GPS, geofencing, push notifications, offline conflict handling and production security testing are not included.
- Do not use for real child transport operations until the parent relationship and identity verification process has been validated and the complete system has undergone security testing.

## Build
Push to `main` or manually run **Build Z-CAB Duty APK** in GitHub Actions. Download `zcab-duty-debug-apk` after a successful run.
