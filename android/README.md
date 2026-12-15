# WildTrack for Android

A native Android app (Kotlin + Jetpack Compose) that shows which animals have been recorded near
a place in South Korea. It reads live data over the internet from the WildTrack API (the PHP
endpoints in `public/api/` of the website), which gets its records from GBIF and Wikipedia.

## Screens
- **Nearby:** sightings around a place, with place search, Use my location (GPS), quick locations,
  distance (5–100 km) and animal-group filters. Each record opens its Species Profile or a map app.
- **Encyclopedia:** the 12 most-recorded animals of each group in South Korea.
- **Species Profile:** photo, Wikipedia description, IUCN conservation status, classification,
  links to Wikipedia and GBIF.

## Architecture
```
UI layer (Compose screens)  ──events──▶  ViewModel (StateFlow)  ──▶  Data layer  ──HTTPS──▶  WildTrack API
            ◀────────────── UI state ───────────┘                (repository + Retrofit)
```
| Package | What is in it |
|---------|---------------|
| `data/remote` | `WildTrackApiService` (Retrofit) and the JSON DTOs |
| `data/model` | App models: `Sighting`, `Species`, `Place`, `AnimalGroup` |
| `data` | `WildTrackRepository` (interface + network version) and `AppContainer` |
| `ui/sightings`, `ui/encyclopedia`, `ui/species` | One screen and its ViewModel each |
| `ui/components`, `ui/theme` | Shared composables and the Material 3 theme |

## Open and run it
1. Install [Android Studio](https://developer.android.com/studio) (Meerkat or newer).
2. **File → Open…** and choose this `android` folder (not the whole repository).
3. Wait for Gradle sync. Android Studio downloads what it needs the first time.
4. Make a phone in **Device Manager** (for example Pixel 8, Android 14), then press **Run ▶**.

The first search can take up to a minute: the free server sleeps when nobody uses it.
To test **Use my location** in the emulator: **⋮ (Extended controls) → Location**, enter Seoul
(37.5665, 126.9780) and press **Set location**.

## Tests
`./gradlew testDebugUnitTest` runs 14 unit tests (ViewModels with a fake repository, the
repository with a fake API). GitHub Actions runs them and builds the APK on every change
to this folder (Actions tab → "Android app" → Artifacts → `wildtrack-app`).

## Use your own computer's API (XAMPP)
In `gradle.properties`, set
`wildtrack.apiUrl=http://10.0.2.2/CAPR-F2026-WildlifeTracker/public/api/` and run again.

## Submitting the project as a ZIP
Close Android Studio, delete the `build`, `app/build` and `.gradle` folders (they are rebuilt
automatically and make the ZIP large), then compress the `android` folder.
