# Production Lab by Kyle Denver

Counts donuts and crates for a production station, offline, on one phone. Coating first.

- Kotlin, Jetpack Compose, Room, Hilt, Navigation 3, DataStore. One module, one activity.
- `domain/` counting rules and work hours in plain Kotlin. Start here to understand the app.
- `data/` Room database, settings, photos and the backup file.
- `ui/` one folder per screen, `navigation/` how they connect.

## Build

Open the folder in Android Studio, or run:

    ./gradlew :app:testDebugUnitTest            # all tests
    ./gradlew :app:testDebugUnitTest -Pscreens  # also saves a picture of each screen in app/build/screens
    ./gradlew :app:assembleRelease              # installable file in app/build/outputs/apk/release

The release build needs `keystore.properties` and `production-lab.jks` in this folder. They are not in git.
Keep a safe copy: Android only accepts an update signed with the same key, and without it the app must be
uninstalled first, which deletes its data unless there is a backup file.

The product photos are not in git either. Without them the app shows a drawn donut. To use your own, put
`product_<name>.webp` files in `app/src/main/res/drawable-nodpi`.

## Rules worth knowing

- Percent is rounded down, so 100% means everything is done.
- Undo adds a reversing entry. Counts are never edited, and only "Clear this day" deletes them: one station,
  today. The app keeps a copy, so it can be undone until the day ends.
- Each station counts separately. Stations are never added together.
- While timed in, the workday stays on the day the shift started, for up to 18 hours.
- The forecast is one total per flavor. Store notes are off by default and nothing is calculated from them.
- Rack check: still to cook = left to coat minus good pieces on the rack, per size of choco cake. Pieces coated after
  the check came off the rack, so they do not change that number. Screens use the average of the counted ones, rounded up.
- Products and stores are hidden, not deleted, so past days keep their numbers.
- When the database changes, raise the version in `AppDatabase` and add a Room migration.
