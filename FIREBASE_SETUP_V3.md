# Z-CAB V3 Firebase setup

## Firebase project linked
- Firebase project ID: z-cab-project
- Android package: com.zcab.app
- Android config file: app/google-services.json
- Android Firebase SDKs: Firebase Auth and Cloud Firestore
- Firebase BoM: 35.3.0
- Google Services Gradle plugin: 4.6.0

## Required one-time Firebase Console steps

### 1. Enable email/password sign-in
1. Open Firebase Console and select the `z-cab-project` project.
2. Open **Authentication** → **Sign-in method** (or **Sign-in providers**).
3. Enable **Email/Password** and save.

### 2. Create the Firestore database
1. Open **Firestore Database**.
2. Create the database in the region appropriate for your service and users.
3. Choose production mode.
4. Open the **Rules** tab.
5. Publish the rules from this repository's `firestore.rules` file.

### 3. Bootstrap the first administrator securely
The app deliberately does not let a person choose their own role during registration.

1. In Firebase Console → Authentication → Users, create the first administrator account with an email and password.
2. Copy that account's Firebase Authentication UID.
3. In Firestore, create a document in the `users` collection whose document ID is exactly that UID.
4. Add these fields:
   - `uid` (string): the same UID
   - `displayName` (string): administrator's name
   - `email` (string): the administrator's email
   - `role` (string): `admin`
   - `createdAt` (timestamp): current timestamp

Do not create an admin role from the Android app. The first admin is provisioned through the trusted Firebase Console.

## How registration works
- A user registers with name, email and password.
- Firebase Authentication creates the account.
- The app creates `users/{uid}` with role `pending`.
- Pending users cannot enter Admin, Parent or Driver workspaces.
- An administrator must verify the person and assign the appropriate role in Firestore: `admin`, `parent`, or `driver`.

## Important implementation status
- Firebase email/password sign-in and registration are wired in the Android app.
- Role lookup is performed from Firestore and the app only displays the workspace matching the assigned role.
- Firestore rules protect user profiles and role assignment from self-escalation.
- Trip assignment and checkpoint data in the current app are still local SharedPreferences data. The Firestore trip rules are a security foundation for the next integration; cloud trip sync is not yet implemented.
- Parent-child linking, trusted driver assignment, live GPS, push notifications, account recovery and production security testing remain future work.

## Build
Push to `main` or manually run the GitHub Actions workflow **Build Z-CAB Duty APK**. Download the `zcab-duty-debug-apk` artifact after the run succeeds.
