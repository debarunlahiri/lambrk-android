# Android architecture

Kotlin, Jetpack Compose (Material 3 Expressive), Hilt, Retrofit with kotlinx.serialization, OkHttp, Room, DataStore, Coil, Media3, CameraX, Firebase (auth, messaging, crash reporting). Minimum Android 7.0 (API 24), target API 37.

## Layout (`app/src/main/java/com/lambrk/android`)

| Package | Holds |
| --- | --- |
| `core/config` | Server addresses (`AppConfig.kt`) |
| `core/network` | Retrofit interfaces, DTOs, auth and rate-limit interceptors |
| `core/datastore` | Session, saved accounts, theme and other settings |
| `core/database` | Room cache for posts and recent searches |
| `core/crypto` | End-to-end encryption |
| `core/offline` | Saved chats and attachments |
| `core/location` | Current and live location |
| `core/push` | Firebase messages and notifications |
| `core/realtime` | WebSocket: nudges and live locations |
| `core/media`, `core/upload` | Playback caches and background uploads |
| `domain` | Models and repository interfaces |
| `data` | Repository implementations and DTO mapping |
| `ui/screens/<area>` | Screen composables only |
| `ui/viewmodels/<area>` | ViewModels and their UI state; `shared` for those used by shared components |
| `ui/components` | Shared composables; `ui/components/<area>` for the pieces of one area |
| `ui/navigation`, `ui/theme`, `ui/base`, `ui/util` | Routes and transitions, theme, base classes and helpers |

## Data flow

Screen, then ViewModel (`StateFlow`), then a repository interface, then Retrofit. Repository calls return `Result` through `safeCall`, which turns failures into messages a person can read.

The WebSocket mostly says that something changed; the app then asks over HTTP. Live locations are the exception: the positions themselves travel on the socket. Open screens also poll as a fallback.

## HTTP interceptors, in order

Rate limit, authentication, attachment decryption (`E2eeFiles`), offline attachment copy (`OfflineStore`), debug inspector (debug builds, API calls only), logging. The order of decryption before the offline copy is what keeps saved attachments locked.

## Theme

`ThemeStore` holds System, Light or Dark and a dark shade. Screens use `LambrkTheme`. The XML activity theme is always light, so a WebView must be given its own themed context (see `ui/components/safety/Legal.kt`).
