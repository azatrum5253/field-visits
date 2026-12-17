# Field Visits

A small Kotlin Android app for field agents who need to keep logging visits when the network drops.

## Run

1. Open the project in Android Studio and let Gradle sync, or start an Android emulator / connect a device.
2. From the project root, run `gradlew.bat installDebug` on Windows (or `sh gradlew installDebug` on macOS/Linux).

The app launches as **Field Visits**. It targets Android 14 (API 34) and supports Android 6.0 (API 23) and newer.

## How it works

- A visit is inserted into SQLite on the device before any sync request is attempted. The visit list is filtered to the device's local calendar day.
- Pending visits keep their sync state and attempt count in the database, so a process restart does not discard them.
- `FakeVisitEndpoint` stands in for a remote service. It rejects each visit's first attempt and accepts the retry, making the waiting and retry states visible without a server or network credentials.
- `SyncManager` retries with an increasing delay, retries on app launch, and observes network availability on Android 7.0+. On older supported Android versions, it retries at launch or when another visit is saved.

## Checks

The project was reviewed for local-first insert ordering, persisted sync state, input validation, and null-safe Android service / form access. A local Gradle build could not be run in this environment because Gradle was denied access to its native cache lock under `C:\Users\Admin\.gradle`; use the wrapper command above in a normal Android development environment.

## What I would change next

Replace the fake endpoint with an authenticated API and a durable WorkManager outbox, then add instrumented tests that cover offline save, process restart, and retry transitions.
