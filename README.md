# Z-CAB Duty

A basic Android starter app for Z-CAB school and college transport duty management.

## Current starter features
- Luxury black-and-gold home screen
- Admin, Parent and Driver workspace entry cards
- Local Start Duty status button
- Android application ID: `com.zcab.app`
- GitHub Actions workflow to build and upload a debug APK

## Build the APK
1. Open the **Actions** tab in this repository.
2. Select **Build Z-CAB Duty APK**.
3. Select **Run workflow** or push a commit to `main`.
4. Open the completed run and download the `zcab-duty-debug-apk` artifact.

## Current limitations
This is the basic first build. Firebase sign-in, role permissions, cloud data, parent-child linking, notifications, route management and live GPS tracking are not connected yet. The role cards are placeholders, and the duty status is stored only while the app is open.

## Requirements
- JDK 17
- Gradle 8.9
- Android Gradle Plugin 8.7.3
- Android SDK 35
