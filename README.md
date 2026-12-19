# Lambrk for Android

Posts, LoopMix videos, stories, communities and end-to-end encrypted chat.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Messaging: forwarding, location, offline reading](docs/MESSAGING.md)
- [End-to-end encryption](docs/ENCRYPTION.md)
- Backend: the `lambrk-backend` project, `docs/API.md`
- Website: the `lambrk-web` project

## Setup

1. Open the project in Android Studio.
2. Put `google-services.json` in `app/`.
3. Choose the server in `app/src/main/java/com/lambrk/android/core/config/AppConfig.kt`:
   - `IS_PRODUCTION = true` uses `api.lambrk.com`.
   - Otherwise debug builds use your computer at `LOCAL_IP`, port 4400.
4. Run the backend with `./run.sh`.
5. Build and run from Android Studio.

Release builds always use production.

## Behaviour to know

- Accounts need a verified email address and an age of 18 or over.
- Deleting an account from inside the app is **not implemented yet**.
