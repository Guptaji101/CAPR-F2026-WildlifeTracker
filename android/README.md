# WildTrack for Android

An Android Studio project that shows the WildTrack website as a phone app.
The app opens https://wildtrack-lq88.onrender.com full-screen in a WebView, so it always
matches the website: there is no second copy of the map or the Encyclopedia to keep up to date.

## What the app adds
- App icon (green paw) and a splash screen.
- A loading screen. After 6 seconds it explains that the free server is waking up
  (the first visit can take up to a minute).
- **Locate Me** uses the phone's GPS. Android asks for location access the first time.
- The phone's **Back** button goes to the previous page, then closes the app.
- Links to GBIF, Wikipedia and other sites open in the phone's browser.
- An offline screen with a **Try again** button when the website can't be reached.
- Pull down to refresh on the Encyclopedia (not on the map, where dragging moves the map).

## Open and run it
1. Install [Android Studio](https://developer.android.com/studio) (Ladybug or newer).
2. **File → Open…** and choose this `android` folder (not the whole repository).
3. Wait for Gradle sync to finish. Android Studio downloads what it needs the first time.
4. Make a phone in **Device Manager** (for example Pixel 8, Android 14), or plug in a phone
   with USB debugging on.
5. Press **Run ▶**.

To test Locate Me in the emulator: **⋮ (Extended controls) → Location**, put in a place
in South Korea (for example Seoul: 37.5665, 126.9780) and press **Set location**.

## Use your own computer's website (XAMPP)
In `gradle.properties`, change `wildtrack.url` to
`http://10.0.2.2/CAPR-F2026-WildlifeTracker/public/` and run again.
(10.0.2.2 is your computer, as the emulator sees it.) Locate Me only works on the
live HTTPS website, because WebView gives the location only to secure sites.

## Build an APK to share
**Build → Build App Bundle(s) / APK(s) → Build APK(s)**. Android Studio shows a link to
`app/build/outputs/apk/debug/app-debug.apk`, which you can copy to an Android phone.

## Files
| File | What it does |
|------|-------------|
| `app/src/main/java/com/wildtrack/app/MainActivity.kt` | The WebView, GPS permission, Back button, loading and offline screens |
| `app/src/main/res/layout/activity_main.xml` | The screen layout |
| `app/src/main/AndroidManifest.xml` | App name, icon, permissions (internet, location) |
| `app/build.gradle.kts` | Android versions (min Android 8.0, target Android 15) and libraries |
| `gradle.properties` | `wildtrack.url`, the website the app opens |
