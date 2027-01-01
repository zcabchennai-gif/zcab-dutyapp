# PR #34 — Z-CAB launcher logo update

- Added the owner-supplied crown-and-Z artwork as the Android launcher icon foreground.
- Removed the white photo background by making the logo background transparent, preserving the artwork and its soft outline/shadow.
- The adaptive launcher icon keeps the app's existing background color and uses the new transparent foreground image.
- The image is stored as a small text-encoded asset and decoded into the Android app's generated resources during the normal build. No separate website or HTML was added.
- App version advanced to 9.9.2 (version code 101).
- Existing app screen logo and all other app behavior are unchanged by this launcher-only request.
- PR #34 remains Draft and unmerged. No account records or Firestore rules were changed.

The new APK build must pass before this launcher icon can be confirmed in an installable app. Please verify the icon on the phone's home screen and app drawer after installation.
