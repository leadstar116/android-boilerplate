# Everyday Shop — Android + Node.js boilerplate

Native Java catalog starter with a Node.js 20 Express API and SQLite. Run the server locally and install one APK. The project intentionally keeps reusable screens, repositories, models, and platform services independent.

## What is included

- Android 7.0+ (minSdk 24); Java 17 source compiled for Android, compile/target SDK 35; Gradle 8.9, AGP 8.7.3.
- Native catalog, detail, account (login/register/logout), settings, and API-driven Explore screens.
- Cursor pagination, title/category search, debounce, loading skeletons, empty/error/retry states.
- Glide memory and disk image cache, sampled list thumbnails, recycled views.
- SQLite category cache with snapshot and per-record SHA-256 hashes, transactional insert/update/delete, last-known categories for offline access.
- Persistent primary color including custom hexadecimal input; changes apply across Activities.
- User accounts, scrypt password hashing, opaque expiring sessions, hashed server-side session tokens, encrypted Android Keystore session persistence.
- Server-driven remote pages: safe native headings, text, images, buttons, and navigation actions. ETag revalidation, schema validation, last-known-good offline fallback. Add or change screen IDs through JSON without repackaging the app.
- 120 seeded demonstration products and four category images (illustrative placeholders rather than actual product photography).
- APK build via Gradle; no XAPK, APKX, or AAB is required.

## Project structure

```text
android-boilerplate/
  app/src/main/java/com/example/shop/
    ShopApplication.java
    model/          # Category, Product, ProductPage
    data/           # Repositories, SQLite store, preferences, secure sessions
    network/        # API transport
    update/         # Validated server-driven screen schema
    ui/             # Activities, recycled adapter, bounded task scope
  app/src/test/     # JVM tests for screen validation and category merge
  app/src/debug/    # Debug-only cleartext HTTP support
  gradle/wrapper/   # Pinned Gradle wrapper
server/
  src/              # Express, schema, authentication, bootstrap
  config/screens.json
  public/images/
  test/
  package.json
  package-lock.json
docs/
  ARCHITECTURE.md
  ACCEPTANCE.md
```

## 1. Start the API

Install Node.js **20.20.0** (Node 20 is enforced by the project's engine constraint). SQLite is provided by better-sqlite3; no external database service is needed. If npm cannot use a prebuilt native binary, install a supported compiler toolchain and Python for node-gyp.

Linux/macOS:

```bash
cd server
node --version
npm ci
SEED_DEMO=1 npm start
```

Windows PowerShell:

```powershell
cd server
node --version
npm ci
$env:SEED_DEMO = "1"
npm start
```

By default the API listens on `127.0.0.1:3000`. It creates `server/shop.sqlite` and seeds demo content once if enabled. Test it at:

```text
GET http://localhost:3000/api/v1/health
GET http://localhost:3000/api/v1/categories
GET http://localhost:3000/api/v1/products?limit=20
GET http://localhost:3000/api/v1/screens
```

Run the integration tests (in-memory SQLite, ephemeral port):

```bash
npm test
```

For physical-device development, set `HOST=0.0.0.0` on the server, make the development computer's port reachable from your device, and only use a trusted LAN. Never expose development HTTP to the Internet.

## 2. Build the Android APK

Install Android Studio or the Android command-line toolchain, JDK 17, Android SDK Platform 35, and Build Tools 35.0.0. Open the `android-boilerplate` directory (not the server folder). Set ANDROID_HOME or Android Studio's SDK location.

Linux/macOS:
```bash
cd android-boilerplate
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Windows:
```powershell
cd android-boilerplate
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

Debug APK location: `android-boilerplate/app/build/outputs/apk/debug/app-debug.apk`.

The default debug API address is `http://10.0.2.2:3000` for the Android emulator. Use a device on the same LAN by overriding the URL when building, for example:

```bash
./gradlew :app:assembleDebug -PSHOP_API_URL=http://192.168.1.100:3000
```

Replace the example IP with the computer's actual address. The emulator can use the default address. You can also install with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

### Production APK

Use an HTTPS API endpoint:
```bash
./gradlew :app:assembleRelease -PSHOP_API_URL=https://api.example.com
```
The placeholder default release endpoint is intentionally nonfunctional. Release builds disable cleartext HTTP and enable R8 shrinking. Configure your private signing key separately in Android Studio or local secure signing configuration. Use **Generate Signed Bundle / APK → APK**. Keep signing keys outside source control. The unsigned release artifact is not distributable until signed.

## 3. Update screens without replacing the APK

Open **Explore**. The app caches and renders the latest valid manifest fetched from `GET /api/v1/screens`.

Edit `server/config/screens.json`, changing `revision` and adding the following page to its `pages` array:
```json
{
  "id": "new-arrivals",
  "title": "New arrivals",
  "blocks": [
    { "type": "heading", "text": "Explore new arrivals" },
    { "type": "text", "text": "This page was added by the server." },
    { "type": "button", "text": "Browse products", "action": { "type": "catalog" } }
  ]
}
```
Set `revision` to `2.0`. The API reads the manifest from disk on demand; no server restart is necessary. Reopen Explore to fetch the revision. The new page appears immediately after a successful API response, using the same installed APK. ETag matching returns HTTP 304 to avoid downloading unchanged config.

Supported blocks: `heading`, `text`, `image` (path under /images/), `button`. Supported actions: `screen` (screenId), `catalog` (optional categoryId), `product` (productId), `settings`, `account`.

A remote page behaves like an Activity through the reusable RemoteActivity renderer. **It is not downloaded Java bytecode.** Layout/content/navigation and existing functionality can change without APK updates; adding new native component types, permissions, SDKs, or changing the actual Java Activity implementation still requires a new APK. Unsupported manifests never replace the last-known-good cached manifest. For rollback, restore an earlier compatible manifest (use a new revision label to track the rollback).

## Scope and production notes

This is a working starter catalog, not a completed retail platform. Checkout, cart, payments, inventory reservation, order management, admin CRUD, email verification/password reset, and live product images are not included. The Android SQLite cache stores categories (not the full catalog); cached images remain usable through Glide when the corresponding requests/cache entries are available.

The user-requested Node.js 20 line has reached end of life: https://nodejs.org/en/about/eol. Keep the requested version for this starter, but assess runtime support, patched dependencies, TLS, shared rate limiting, account recovery, privacy, monitoring, migrations and backup/restore before production. The debug APK is for development rather than store distribution. Android 7 is the declared minimum API level; verify behavior on an API 24 device before shipping.
