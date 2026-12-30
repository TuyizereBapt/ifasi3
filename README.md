# Ifasi 3

Standalone Android application for the seven Kigali groups. Open this folder as a project in Android Studio. The app uses Kotlin, Jetpack Compose, Material 3, Navigation 3, coroutines and Room. The package is `rw.ifasi3`. The interface is composed in Kotlin. The manifest and launcher drawable are Android resources.

## Documentation

- [Compact Compose design](docs/compact-design.md) describes the Android interface. The [standalone prototype](docs/ifasi-compact.html) uses the same seven-zone map and fictional records.
- [Android Journeys](app/src/journeysTest/README.md) lists thirteen reusable flows. See the [compact app review](docs/reviews/2026-12-23/compact-compose/README.md) and the [earlier baseline](docs/reviews/2026-12-23/compact-baseline/README.md).
- [How Ifasi 3 works](docs/how-it-works.md) covers finding and navigating to a territory, managing publishers and assignments, and exporting reports in the current Android app.
- [Original HTML prototype](docs/ifasi-prototype.html) opens in a browser. It uses an earlier Bibare map and sample data. Some prototype features are still design ideas.
- [Compact phone map](docs/compact-phone.png) shows the installed app with all seven zones.

## Run

Use an Android SDK with platform 36, JDK 17 or 21, and an API 24+ device. Set the SDK location in Android Studio or through ANDROID_HOME. The offline map works without a key. You can run the app configuration in Android Studio or build and test from the project root.

```sh
./gradlew testDebugUnitTest assembleDebug
./gradlew connectedDebugAndroidTest
```

Run the second command on a disposable emulator. Connected tests install and remove the app, which can remove existing local data on that device.

### Emulator startup

Open the **Ifasi3** folder in Android Studio and run **app**. The launcher belongs to `rw.ifasi3`. On a PIN- or pattern-protected emulator, unlock Android once after each cold boot before pressing Run.

If Android Studio reports `Error type 3` or says that `rw.ifasi3.MainActivity` does not exist, check the emulator user state with `adb -e shell am get-started-user-state 0` when only one emulator is running. If it shows `RUNNING_LOCKED`, unlock the device in the emulator window. Once it reports `RUNNING_UNLOCKED`, retry Run. The app uses credential-protected local storage. Clearing app data and wiping the emulator are unnecessary for this issue.

## Google Maps layers

To enable the optional **Google roads** and **Satellite** layers, set `MAPS_API_KEY` in this project's ignored `local.properties` or supply the Gradle property of the same name. Keep credentials out of source control. Rebuild after configuration. The test package can run without this property.

Use [Google's Maps SDK setup](https://developers.google.com/maps/documentation/android-sdk/config) and [key restrictions](https://developers.google.com/maps/api-security-best-practices). Enable Maps SDK for Android, restrict the key to that API and authorize package `rw.ifasi3` with the SHA-1 of the signing certificate for the installed build. Use `./gradlew :app:signingReport` for local fingerprints. A key restricted to the old package alone will not authorize this app. Google Play services and internet access are required. The app starts with the offline data even on configured devices.

See the [publisher and map verification notes](docs/reviews/2026-12-23/publishers-and-layers/README.md) for the current emulator result.

## Compact controls

On a phone, tap the territory count to collapse or expand the summary. **Full map** hides the header, chips, summary and navigation. **Restore controls** or Back brings them back at the same location. The three-dot menu on Territories switches between System, Light and Dark. Wider windows use a navigation rail. The largest layouts add a side panel and zoom buttons.

**Publishers → Available** filters the search results. Tap a publisher to see their current territory and returned assignments together. Filter past assignments by start date, open a territory on the map, or assign an available territory with that publisher preselected. Returns and permanent deletions require confirmation. Delete unused publishers or archive people with history. Room migration 1 → 2 adds an archive flag. Migration 2 → 3 links publishers to shared assignments and preserves existing history and walking starts. Migration 3 → 4 adds an optional phone number. Migration 4 → 5 adds optional publisher details. The Publishers header menu imports and exports UTF-8 CSV files with Name, Phone number and Other details columns. Missing or disabled fields stay blank. Import skips existing names, including archived publishers, and keeps only the first valid entry per name. On **Dashboard**, tap a count or a zone to see matching territories. **Reports** keeps the period selector and CSV download together above the history.

## Field use

- The opening map shows all seven groups. Pan or pinch to explore the full map freely. Hold a territory or its number to open full details, even on the overview. Dismiss the sheet to keep your position, or tap its focus icon to zoom in. Hold a zone name to zoom straight to its numbered map. Zone chips, directory results and walking pin placement still use a single tap. **Browse** searches the current zone by number, group name or publisher. Choose **Search all zones** or open the search icon on the map to look across groups. **All statuses** clears the status filter.
- Each numbered section is one assignable territory. The map is north-up and the scale bar follows zoom. The number's anchor is a display position only. When available, the nearby street is the closest named road within 500 m of that anchor. It may lie outside the territory. Tap **Set start** and choose a known, publicly accessible walking start inside the selected boundary. Confirm the location before saving. To change or clear it, open Details.
- Navigate opens walking directions in Google Maps or a browser using that saved point. The external service may require a connection. The app doesn't calculate pedestrian routes. The road lines alone don't establish access.
- Location is optional and foreground-only. The blue position and accuracy circle are temporary. The app compares the reported accuracy with distance to the selected boundary. The distances shown are approximate, straight-line distances. Phone GPS cannot guarantee that you are on the correct side of a boundary.
- Add a publisher, open a territory and choose Details to assign, release or reassign. Search and select one or more publishers. They share one assignment, due date and return. New assignments start today and default to four months. Overdue assignments stay open until returned or reassigned. Reports can export assignment history to CSV.
- This edition starts empty. It does not read or migrate Ifasi2 data. Never join old history to these sections by number alone. For example, the older territory 1 maps geographically to new section 6. Local records and walking starts belong to this installation. CSV reports are not a restorable backup.

## Offline map

The bundled `app/src/main/assets/kigali.tsv` comes from the QGIS GeoPackage. It contains zone outlines, section polygons and nearby road lines with available road names. The PDF annotation layer is excluded. Road data © OpenStreetMap contributors (https://www.openstreetmap.org/copyright). No satellite imagery or external map tiles are bundled.

To regenerate, install Python 3 and the native PROJ library and run the export from the project root.

```sh
python3 tools/export_map.py /path/to/kigali_zones.gpkg
```

Export opens the GeoPackage read-only and converts the current EPSG:32735 data to longitude and latitude. A zone row contains the group number and group name. A territory row contains the area number and group number. Both have a label point and a closed outline. Road rows contain feature ID, type, name and path. Review any renumbering or boundary changes against existing assignments and saved starts before shipping an updated map.

## Verification

[Emulator review follow-up](docs/reviews/2026-12-23/fixes.md) lists the corrected cases and remaining field checks.

Local JUnit tests use the bundled dataset, including the four polygons where vertex averaging previously put a pin in a different section. Instrumented tests exercise the search and details flow, walking start validation on both sides of a boundary and a transactional handover against an isolated in-memory Room database. They also verify immediate refresh after writes, walking destinations after a move, removal of a pin, cross-zone searches, map gestures, direct access to details by long press and return navigation. A failed handover must preserve the original assignment. Compact layout checks cover restoring the map, appearance, status filters and switching between wide and narrow windows with enlarged text. No example publisher data is seeded.
