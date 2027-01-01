# Shelters for Android Automotive

This app helps a driver to find a shelter in Denmark. It runs in cars that have
Android Automotive OS with Google built in.

The app can:

* show the nearest shelters on a map and in a list
* search for shelters by name, town, road or municipality
* show facts such as the number of places, booking, payment and water
* start navigation to a shelter in the navigation app of the car

The app is in Danish and English. The descriptions of the shelters are mostly in
Danish.

## Data

The shelters come from <https://shelters.arnested.dk/shelters.geojson>. The
project [arnested/shelters] updates that file every night with data from GeoFA.

The app contains a copy of the file, so it works without a network connection.
When the app opens and the last check is more than a day old, it downloads a new
file. If the app cannot read the new file, or if the file has fewer than 1,000
shelters, the app keeps the old file.

## Modules

| Module | Content |
| --- | --- |
| `data` | Reads, groups, searches and downloads shelters, without Android |
| `car` | The screens and the position of the car |
| `automotive` | The app for Android Automotive OS |

An app for Android Auto can use the `data` and `car` modules too.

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

## Run the app

Use an emulator with a system image for Android Automotive that includes Google
Play. Install the app with this command:

```bash
./gradlew :automotive:installDebug
```

The car hides the buttons on the map after about ten seconds. To see them again,
tap the map.

A real car installs this type of app only from Google Play. The app is not on
Google Play yet.

## Release

Push a tag such as `v1.0.0`. A workflow downloads the newest shelters, runs the
tests, and adds the app to a release on GitHub.

The app in the release has a temporary test signature. Google Play does not
accept it. Before you install a new release in an emulator, uninstall the old
one.

## Maintenance

Dependabot opens pull requests every month for libraries, plugins, the Gradle
wrapper and GitHub Actions. It does not update these versions:

* `compileSdk` in `car/build.gradle.kts` and `automotive/build.gradle.kts`. If a
  new library needs a higher version, the build of the pull request fails.
* `targetSdk` in `automotive/build.gradle.kts`. Google Play has a
  [minimum version][target-sdk] that changes every year.
* The JDK version in `.github/workflows`.

## License

The code has the [MIT License](LICENSE.md).

The data is from GeoFA, [@geodanmark][terms], and has the license
[CC BY 4.0][cc-by].

[arnested/shelters]: https://github.com/arnested/shelters
[target-sdk]: https://developer.android.com/google/play/requirements/target-sdk
[terms]: https://www.geodanmark.dk/home/vejledninger/vilkaar-for-data-anvendelse/
[cc-by]: https://creativecommons.org/licenses/by/4.0/
