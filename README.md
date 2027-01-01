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
Google Play yet, but you can [test it in your own car](#test-in-a-real-car).

## Release

Push a tag such as `v1.0.0`. A workflow downloads the newest shelters, runs the
tests, and adds the app to a release on GitHub.

The app in the release has a temporary test signature. Google Play does not
accept it. Before you install a new release in an emulator, uninstall the old
one.

## Test in a real car

You need a car with Google Play and a developer account in the
[Play Console][play-console]. An internal test has no review of the quality rules
for cars.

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

### Build the package

```bash
./gradlew :automotive:bundleRelease -PversionName=1.0.0 -PversionCode=1
```

The package is `automotive/build/outputs/bundle/release/automotive-release.aab`.
Use a higher `versionCode` for each upload.

### Upload the package

1. In the Play Console, create an app with the package name
   `dk.arnested.shelters`.
2. Go to "Test and release", "Advanced settings", "Form factors". Add Android
   Automotive OS, and select the dedicated release track for it.
3. Go to "Test and release", "Testing", "Internal testing". Add the Google
   account that you use in the car to the list of testers.
4. Create a release for Android Automotive OS, and upload the package.
5. Open the link for testers with the same Google account, and accept the test.
   The link can take some hours to work the first time.
6. Install the app from Google Play in the car.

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
[play-console]: https://play.google.com/console
[terms]: https://www.geodanmark.dk/home/vejledninger/vilkaar-for-data-anvendelse/
[cc-by]: https://creativecommons.org/licenses/by/4.0/
