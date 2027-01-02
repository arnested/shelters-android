# Instructions for agents

This file has the decisions behind the app and the rules for a change. Read
[README.md](README.md) first. It tells what the app does, how the modules fit
together, and how to build, run and upload the app.

If a request goes against a decision in this file, tell the owner before you
change the code. If the owner makes a new decision, update this file in the same
change.

## Work with the owner

* Answer in the language that the owner writes in, which is usually Danish.
* Commit, push, build the packages for Google Play, and install on a real phone
  only when the owner asks for it.
* Push a version tag only when the owner asks for a release. The tag publishes a
  release on GitHub.
* Fix the cause of a problem, and add a test that fails without the fix.
* Tell the owner what you tested, and what you did not test.

## Keep private things out of the repository

The repository is public.

* Never read, show or commit the upload key, its password, or the values in
  `~/.gradle/gradle.properties`.
* Do not write serial numbers, addresses or other personal data in code, commits
  or pictures.
* A real phone is personal. Use only this app on it. Delete the screenshots after
  the test, because a map can show where the owner lives.

## Before you finish a change

Correct the formatting, and then run all checks:

```bash
./gradlew spotlessApply
./gradlew --parallel --continue spotlessCheck lint test assembleRelease
```

* Warnings from Kotlin and Lint stop the build. Correct the cause. Do not turn a
  rule off to make the build pass.
* Look at each change of a screen in an emulator. Use a phone emulator for
  `mobile`, and a car emulator for `car`.
* If you change `car`, remember that the same screens run in Android Auto. Only
  a real phone with the Desktop Head Unit can show them there.
* If you change a text, a color or a layout, look at Danish and English, and at
  light and dark mode.

## Language

* Write code, comments, commit messages and documents in plain English. Use short
  sentences and active voice. Use the same word for the same thing each time.
* A comment tells why the code is there. The code tells what it does.
* The subject of a commit tells what the user gets, for example "Let the user
  copy the name of a shelter". The body tells why.
* End the message of a commit that an agent made with a line such as
  `Assisted-by: Claude`.
* Each text in the app is in Danish (`values-da`) and English (`values`). A text
  that both apps use is in `core`.
* On the phone, say "phone". In a car with built-in Android, say "car". `mobile`
  replaces the texts of `car` that are wrong in Android Auto.

## Decisions for the product

* The app uses what each platform is good at. In a car, that is the built-in
  navigation and the range. On a phone, that is calls, email and websites.
* The app is free and needs no account and no key. It has no ads, and it does not
  collect data about the user.
* The app works without a network connection. It always has a copy of the data,
  and it replaces the copy only with a file that is complete.
* The two apps are one app on Google Play. They have the same package name, icon
  and feature graphic, and different version codes.
* Shelters that are close to each other are one site. Without this, one campsite
  fills the whole list in a car.
* During a search, the map on the phone shows only the results and moves to them.
  When the user clears the search, the map goes back.
* The car shows an estimate of the distance on the road, and sorts the shelters
  by it. A straight line is wrong in a country with fjords and belts. The phone
  shows the straight line, because its user can also walk or ride a bicycle.
* Ferries are not roads. If only a ferry goes to a place, the car shows the
  straight line with 30 percent more.
* The app does not guide the user on foot from the car to the shelter. The owner
  decided against that.

## Decisions for the code

* `data` does not use Android, so its tests are fast. Keep logic about shelters
  there.
* `car` has all screens for cars. `automotive` and `mobile` add only what is
  different between Android Automotive OS and Android Auto.
* `RoadDistances.kt` and `tools/road-distances/make_roads.py` have the same
  calculation. The script measures the error, so change both together.
* Do not ask a server for the road distance. The app works without a network
  connection, and it does not send the position.
* The map on the phone uses MapLibre and OpenFreeMap. Use the OpenGL version of
  MapLibre, because some older phones do not have Vulkan.
* `DarkMap.kt` makes the dark map from the light map. The dark maps of
  OpenFreeMap show forests, lakes and roads in almost the same color.
* Add a new library only if the code is much simpler with it. Each library adds
  a license and updates.
* The versions are in `gradle/libs.versions.toml`, and Dependabot updates them.

## Rules for the screens in cars

Google sets most of these limits. A car can close an app that breaks them.

* A driver can take five steps in a row. The way from the start to the full
  description must fit in five steps, also through the permission screen.
* A change of the rows in a list can count as a step. New distances do not. That
  is why the list of nearest shelters stays the same while the car moves, until
  the driver refreshes it.
* All cars show at least four rows on a page with facts, and two lines in a
  message. Put the most important information there.
* Use `LongMessageTemplate` for long text. The car shows it only when it is
  parked.
* Limit the number of rows yourself. A parked car can allow more rows than
  Android can send to the screen.
* The keyboard does not close by itself. Close it before you show another screen.
* The app needs Car API level 5. Code for a higher level needs another way for
  older cars.

Permissions have rules too:

* Ask for a permission only after an explanation, and only when the user needs
  it.
* The app works without each permission. A user who says no can still search.
* The range is an extra. If the car does not tell it, show nothing.
* The app does not save the position, and it does not save or send the range.
* If the app starts to save or send something new, change the privacy policy in
  the same change. It is in `PRIVACY.md` and `PRIVACY.da.md`, with copies in the
  `raw` folders of `core`.

## Data

* The data comes from [arnested/shelters](https://github.com/arnested/shelters),
  and never directly from GeoFA. If the file needs a change, make it there.
* That project leaves out the contact field from GeoFA, because it has email
  addresses and telephone numbers of private persons. Do not add it here.
* People write the data by hand. Expect missing names, wrong links, HTML, and
  numbers in text fields. One bad shelter must not hide the others.
* Some tests open all shelters in the real file. Keep them, because they find
  problems that examples do not show.
* Do not copy names, phone numbers or email addresses of real persons from the
  data into the code. Use invented ones in the tests.

## Website

* The `site` folder has one page in Danish and one in English. If you change one
  of them, change the other too.
* The pages do not load anything from other servers, and they have no cookies and
  no statistics. The app promises privacy, so its website does the same.
* The pages say that the app is not on Google Play yet. Change that text when the
  owner publishes the app.
* If a function of the app changes, make sure that the pages and the texts in
  `play-store` are still true.

## Licenses

* The About page must show which license belongs to the app, the data and the
  map. The code has MIT, the data has CC BY 4.0, and the map data has ODbL. In
  the car, the road distances also have ODbL.
* Keep the credit on the map of the phone.
* Do not mix data from GeoFA and OpenStreetMap in one database. ODbL has rules
  for a database that contains data from OpenStreetMap. That is why no shelter
  has a part in the choice of points for `roads.json`.
* If you add a library, add its license to `assets/licenses` in `core` or
  `mobile`. `./gradlew lint` fails if a library is not there.
* Do not use logos, names or exact copies of cars and other brands in the
  pictures for Google Play.
