# Z-CAB Duty

## V3.5 live journey tracking
- Parent workspace shows the four-step journey timeline and distinguishes completed trips from active GPS tracking.
- Parent workspace displays the latest GPS update time in Asia/Kolkata and flags stale location signals.
- Parent can open the last reported vehicle coordinates in Google Maps.
- Journey event labels are formatted in India Standard Time (IST).
- Existing Firebase Authentication, Firestore authorization, driver checkpoints and foreground GPS service are retained.

Android school and college transport duty-management app with a luxury black-and-gold interface.

## Current V3 authentication work
- Firebase email/password sign-in and registration.
- Firestore user profile lookup.
- Role-gated Admin, Parent and Driver workspaces.
- New registrations receive the `pending` role and require administrator approval.
- Firestore security rules in `firestore.rules`.
- Firebase Console setup and first-admin instructions in `FIREBASE_SETUP_V3.md`.

## V2 workspace prototype
- Admin creates, views and deletes trip assignments.
- Driver records pickup, onboard, destination and completion checkpoints.
- Parent searches for a child and views the journey status.
- Duty start time is retained locally.

## Current limitations
- Firebase Authentication and Firestore profile/role lookup are wired in the app.
- Trip assignments and checkpoint updates are still stored locally. Cross-device trip synchronization is not implemented yet.
- Parent-child linking, trusted driver assignment, live GPS, push notifications and account recovery are not implemented.
- Do not use with real child data until cloud trip synchronization, parent-child authorization and production security testing are complete.

## Firebase setup
Follow [FIREBASE_SETUP_V3.md](FIREBASE_SETUP_V3.md). The Android Firebase config is stored at `app/google-services.json`.

## Build APK
1. Open the **Actions** tab.
2. Select **Build Z-CAB Duty APK**.
3. Run the workflow or push to `main`.
4. Download `zcab-duty-debug-apk` from a successful run.

## Build requirements
- JDK 17
- Gradle 8.9
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Android SDK 35
