# Z-CAB Duty

Z-CAB Duty is an Android school and college transport duty-management app with a luxury black-and-gold interface.

## V2 workspace features

### Admin
- Create trip assignments with child/passenger name, driver, route and pickup time.
- View the assignment list.
- Delete an assignment.

### Parent
- Search for a child by name.
- View the assigned route, driver, trip status and latest journey update.

### Driver
- View assigned trip cards.
- Record pickup started, child onboard, reached destination and trip completed checkpoints.
- Each checkpoint updates the shared local trip record for the Parent and Admin views.

### Home
- Start Duty and retain the duty-start time locally.
- Navigate to the Admin, Parent and Driver workspaces.

## Important V2 limitations
- Trip and duty data are stored locally on the device using Android SharedPreferences.
- This is a single-device functional prototype. It does not synchronize data between separate parent, driver or admin phones.
- Firebase authentication, role-based access control, secure parent-child linking, cloud database, push notifications and live GPS tracking are not connected.
- Do not use this prototype as a production child-transport tracking system until authentication, authorization, privacy controls and backend synchronization are implemented and tested.

## Build the APK
1. Open the **Actions** tab in this repository.
2. Select **Build Z-CAB Duty APK**.
3. Select **Run workflow** or push a commit to `main`.
4. Open the completed run and download the `zcab-duty-debug-apk` artifact.

## Build requirements
- JDK 17
- Gradle 8.9
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Android SDK 35
