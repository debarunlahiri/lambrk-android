# Lambrk for Android

A privacy-focused social app: posts, LoopMix videos, stories, communities and end-to-end encrypted chat.

## Features

- **Feed and posts:** photos, GIFs and videos, comments, votes, bookmarks, drafts and search.
- **LoopMix and watch:** short videos, watch progress and picture-in-picture.
- **Stories:** a built-in camera, video filters and a chosen audience.
- **Chat:** direct and group messages, attachments, live location, optional end-to-end encryption and offline reading.
- **Communities:** create, join and moderate.
- **Creator analytics:** views and audience for your own posts.
- **Accounts and safety:** email or Google sign-in, saved accounts, privacy settings, blocking and reporting.
- **Updates:** the app tells you when a newer version is available.

## Tech stack

Kotlin, Jetpack Compose (Material 3 Expressive), Hilt, Retrofit, OkHttp, kotlinx.serialization, Room, DataStore, Coil, Media3, CameraX and Firebase (Auth, Cloud Messaging, Crashlytics). Minimum Android 7.0 (API 24), target API 37.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Messaging: forwarding, location, offline reading](docs/MESSAGING.md)
- [End-to-end encryption](docs/ENCRYPTION.md)
- Backend: the `lambrk-backend` project (`docs/ARCHITECTURE.md` and `docs/API.md`)
- Website: the `lambrk-web` project

## Setup

1. Open the project in Android Studio.
2. Put `google-services.json` in `app/`.
3. Choose the server in `app/src/main/java/com/lambrk/android/core/config/AppConfig.kt`:
   - `IS_PRODUCTION = true` uses `api.lambrk.com`.
   - Otherwise debug builds use your computer: set `LOCAL_IP` to its local network address (port 4400). The emulator uses the same address.
4. Run the backend with `./run.sh` in `lambrk-backend`.
5. Build and run from Android Studio.

Release builds always use production.

Debug builds include Chucker, an in-app inspector for network requests. Release builds do not.

## Releasing an update

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Build a signed release and upload the APK to <https://appverse.bitknob.com/android/lambrk>.
3. In `lambrk-backend`, set the same `versionCode` and `versionName` in `app-release.json`. Raise `minVersionCode` only to force older versions to update.
4. Deploy the backend. With `notify` set to `true`, installed apps are told once per version.

Release builds are shrunk with R8; see `app/src/main/keepRules/rules.keep`. Test the release APK, not only the debug one.

## Behaviour to know

- Accounts need a verified email address and an age of 18 or over.
- Deleting an account from inside the app is **not implemented yet**: the Settings option only shows a message saying so.
