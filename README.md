# Shelters for Android

This app helps you to find a shelter in Denmark. It runs on three types of
screens:

* phones and tablets with Android 10 or newer
* cars with Android Auto, which shows the app from the phone
* cars with Android Automotive OS, which have Google built in

The app can:

* show the nearest shelters on a map and in a list
* search for shelters by name, town, road or municipality. On the phone, the map
  moves to the results and shows only them
* show facts such as the number of places, booking, payment and water
* open the website for a booking, call the number or write an email, on the phone
* start navigation to a shelter in the navigation app of the phone or the car
* tell if the car can reach a shelter on the energy that is left in the battery
  or the tank. Some cars do not give this information to apps

The app is in Danish and English. The descriptions of the shelters are mostly in
Danish.

## Data

The shelters come from <https://data.shelters.arnested.dk/shelters.geojson>. The
project [arnested/shelters] updates that file every night with data from GeoFA.

The app contains a copy of the file, so it works without a network connection.
When the app opens and the last check is more than a day old, it downloads a new
file. If the app cannot read the new file, or if the file has fewer than 1,000
shelters, the app keeps the old file.

The map on the phone comes from [OpenFreeMap], which uses data from
OpenStreetMap. It is free and needs no key. Without a network connection, the
phone shows the parts of the map that you looked at before. The shelters are
always on the map.

In the car, the distances are estimates of the distance on the road. On the
phone, they are in a straight line. The app for cars contains a file with road
distances from OpenStreetMap. That is why it needs no network connection and does
not send your position. Ferries are not roads. If only a ferry goes to a place,
the app uses the straight line and adds 30 percent. The
[guide for the file](tools/road-distances/README.md) tells how good the
estimates are.

The app reads the range of the car only after you allow it. The app compares the
range with the road distance. It also warns you when the car has less than 20
percent of the range left at the shelter. The app does not save or send the
range.

## Modules

| Module | Content |
| --- | --- |
| `data` | Reads, groups, searches and downloads shelters, without Android |
| `core` | Texts, the position and the copy of the data, for phones and cars |
| `car` | The screens in cars |
| `automotive` | The app for Android Automotive OS |
| `mobile` | The app for phones, which also has the screens for Android Auto |

## Build

You need JDK 21 and the Android SDK. Set `ANDROID_HOME` to the folder of the
Android SDK.

```bash
./gradlew spotlessCheck lint test assembleDebug
```

If the formatting is wrong, correct it with this command:

```bash
./gradlew spotlessApply
```

## Run the app on a phone

Connect a phone, or start an emulator with a system image for phones. Install
the app with this command:

```bash
./gradlew :mobile:installDebug
```

## Run the app in Android Auto

Google's [Desktop Head Unit][dhu] shows Android Auto on your computer. It needs
a real phone.

1. Install the Desktop Head Unit:

   ```bash
   "$ANDROID_HOME"/cmdline-tools/latest/bin/sdkmanager "extras;google;auto"
   ```

2. Open the settings of Android Auto on the phone. Tap the version ten times to
   turn on the developer mode.
3. In the menu of the same page, select "Start head unit server".
4. Install the app on the phone.
5. Connect the phone with a USB cable, and run these commands:

   ```bash
   adb forward tcp:5277 tcp:5277
   "$ANDROID_HOME"/extras/google/auto/desktop-head-unit
   ```

To test the range of the car:

1. Copy `extras/google/auto/config/default_720p.ini` from the Android SDK, and
   add `fuel = true` under `[sensors]` in the copy.
2. Start the Desktop Head Unit with `-c` and the path to the copy.
3. Open Shelters on the phone. Android shows the question about the permission
   only while the app is open there.
4. In Shelters in the Desktop Head Unit, tap the battery, and allow the access on
   the phone.
5. Type `range 210` in the window where you started the Desktop Head Unit. The
   number is the range in kilometers.

## Run the app for Android Automotive OS

Use an emulator with a system image for Android Automotive that includes Google
Play. Install the app with this command:

```bash
./gradlew :automotive:installDebug
```

The car hides the buttons on the map after about ten seconds. To see them again,
tap the map. The range of the car in the emulator is 50 km.

A real car installs these apps only from Google Play. The app is not on Google
Play yet, but you can [test it in your own car](#test-in-a-real-car).

## Release

Push a tag such as `v1.0.0`. A workflow downloads the newest shelters, runs the
tests, and adds the app for phones and the app for cars to a release on GitHub.

The apps in the release have a temporary test signature. Google Play does not
accept it. Before you install a new release, uninstall the old one.

## Test in a real car

You need a developer account in the [Play Console][play-console]. You also need
a car with Google Play, or a phone and a car with Android Auto. An internal test
has no review of the quality rules for cars.

### Make the upload key

Google Play accepts only packages that you sign with your own upload key. Do
these steps one time:

1. Make the key. The command asks you for a password.

   ```bash
   keytool -genkeypair -keystore ~/shelters-upload.jks -alias upload \
     -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Add these lines to `~/.gradle/gradle.properties`, and use the full path:

   ```properties
   uploadKeyFile=/home/you/shelters-upload.jks
   uploadKeyPassword=your password
   ```

3. Make sure that only you can read the file:

   ```bash
   chmod 600 ~/.gradle/gradle.properties
   ```

4. Keep a copy of the key and the password in a safe place. Never add them to
   this repository.

### Build the packages

```bash
./gradlew bundleRelease -PversionName=1.0.0 -PversionCode=1
```

The command makes two packages:

* `automotive/build/outputs/bundle/release/automotive-release.aab` for Android
  Automotive OS
* `mobile/build/outputs/bundle/release/mobile-release.aab` for phones and Android
  Auto

Use a higher `versionCode` for each upload. Google Play needs different numbers
for the two packages. That is why the build adds a digit: 0 for phones and 1 for
cars. For example, `versionCode` 3 becomes 30 and 31.

### Upload the package

1. In the Play Console, create an app with the package name
   `dk.arnested.shelters`.
2. Go to "Test and release", "Advanced settings", "Form factors". Add Android
   Automotive OS.
3. Select "Manage" for Android Automotive OS, and then "Use a dedicated release
   track for Android Automotive OS". You cannot change this later.
4. If Android Auto is in the list of form factors, add it. If it is not there,
   look again after you upload the package for phones.
5. Go to "Test and release", "Testing", "Internal testing". Make a list of
   testers with the Google account that you use in the car and on the phone.
6. Create a release, and upload the package for phones.
7. In the menu at the top of the page, change from phones to Android Automotive
   OS. Select the same list of testers, create a release, and upload the package
   for cars.
8. Open the link for testers with the same Google account, and accept the test.
   The link can take some hours to work the first time.
9. If the phone has a version that is not from Google Play, uninstall it. Google
   Play signs the app with a different key, so it cannot replace that version.
10. Install the app from Google Play in the car or on the phone.

The Play Console also asks for a store page and a closed test. An internal test
does not need them. The pictures and the texts for the store page are in the
`play-store` folder.

## Website

The website <https://shelters.arnested.dk> tells about the app in Danish and
English. The pages are in the `site` folder, and the pictures come from the
`play-store` folder. If you push a change of these folders to `main`, a workflow
publishes the website on GitHub Pages.

To see the website on your computer, run these commands, and open
<http://localhost:8000>:

```bash
site/build.sh build/site
python3 -m http.server --directory build/site
```

## Maintenance

Dependabot opens pull requests every month for libraries, plugins, the Gradle
wrapper and GitHub Actions. It does not update these versions:

* `compileSdk` in `build.gradle.kts`. If a new library needs a higher version,
  the build of the pull request fails.
* `targetSdk` in `build.gradle.kts`. Google Play has a
  [minimum version][target-sdk] that changes every year.
* The JDK version in `.github/workflows`.
* The road distances. Make the file again when Denmark gets a new bridge or an
  important new road. The [guide](tools/road-distances/README.md) tells how.

The app contains the licenses of its libraries, because those licenses require
it. The texts are in the `licenses` folders of `core` and `mobile`. If a new
library is not in these files, `./gradlew lint` fails. If Dependabot updates
MapLibre, compare `2-map.txt` with
[the license list of MapLibre][maplibre-licenses].

## Privacy

The [privacy policy](PRIVACY.md) is also in [Danish](PRIVACY.da.md). Google Play
needs the address of the policy, and the policy must be in the app. That is why
`core` has a copy of each file in the `raw` folders. If you change the policy,
change the copy too. A test fails if they are different.

## License

The code has the [MIT License](LICENSE.md).

The data about the shelters is from GeoFA, [@geodanmark][terms], and has the
license [CC BY 4.0][cc-by]. The app shows only some of the fields and corrects
some of the names.

The map in the phone app comes from [OpenFreeMap]. The map data is
© [OpenStreetMap contributors][osm] and has the license [ODbL][odbl]. The map
design is © [OpenMapTiles][omt] and has the license [CC BY 4.0][cc-by]. The app
changes the colors for dark mode.

The road distances in `car/src/main/assets/roads.json` also come from
© [OpenStreetMap contributors][osm]. The file has the license [ODbL][odbl].

[OpenFreeMap]: https://openfreemap.org
[dhu]: https://developer.android.com/training/cars/testing/dhu
[arnested/shelters]: https://github.com/arnested/shelters
[target-sdk]: https://developer.android.com/google/play/requirements/target-sdk
[play-console]: https://play.google.com/console
[terms]: https://www.geodanmark.dk/home/vejledninger/vilkaar-for-data-anvendelse/
[maplibre-licenses]: https://github.com/maplibre/maplibre-native/blob/main/LICENSES.core.md
[cc-by]: https://creativecommons.org/licenses/by/4.0/
[osm]: https://www.openstreetmap.org/copyright
[odbl]: https://opendatacommons.org/licenses/odbl/1-0/
[omt]: https://openmaptiles.org/
