# Z-CAB Duty

## V3.5 live journey tracking
- Parent workspace shows the four-step journey timeline and distinguishes completed trips from active GPS tracking.
- Parent workspace displays the latest GPS update time in Asia/Kolkata and flags stale location signals.
- Parent can open the last reported vehicle coordinates in Google Maps.
- Journey event labels are formatted in India Standard Time (IST).
- Existing Firebase Authentication, Firestore authorization, driver checkpoints and foreground GPS service are retained.

Android school and college transport duty-management app with an emerald interface.

## Current V9 workspaces
- Admin has Groups, Driver and Parent tabs; Groups is hidden from driver and parent accounts.
- Group cards retain the existing SIET College, Al Hira Model School, AHI Academy for Women and Anjuman School duties.
- Drivers see assigned schools, live-trip state and countdown, arrival actions, WhatsApp updates and Android foreground GPS sharing.
- Parents select a linked group/student and view trip progress, updates, live location and driver contact actions.
- Firebase Authentication, Firestore live listeners, role checks and notification flows remain in place.

## Authentication
- Firebase email/password sign-in and registration.
- Firestore user profile lookup.
- Role-gated Admin, Parent and Driver workspaces.
- New registrations receive the `pending` role and require administrator approval.
- Firestore security rules in `firestore.rules`.
- Firebase Console setup and first-admin instructions in `FIREBASE_SETUP_V3.md`.

## Current limitations
- GPS sharing requires Android location permission, driver duty approval and an available network connection.
- Validate Firestore security rules, parent/student links and notification permissions in the Firebase project before production use.

## Firebase setup
Follow [FIREBASE_SETUP_V3.md](FIREBASE_SETUP_V3.md). The Android Firebase config is stored at `app/google-services.json`.

Deploy the Firestore query/index changes with `firebase deploy --only firestore:indexes`. The optional **Check for Update** action in About reads the latest GitHub Release and opens its APK asset when one is published; it does not install APKs silently.

## Build APK
1. Open the **Actions** tab.
2. Select **Z-CAB V9 Phase A Android APK**.
3. Run it manually or push to the feature branch.
4. Download `zcab-v9-9-3-debug-apk` from a successful run.

## Build requirements
- JDK 17
- Gradle 8.11.1 (V9 APK workflow)
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Android SDK 36
