# Remote screen publication and rollback

Use the pinned Node 20 runtime and the existing SQLite file. This is a **local operator** procedure; the API exposes no publication route. Back up the SQLite database under the existing operational policy before publication. Do not edit `config/screens.json` as a live update: it is imported only when a variant has no publication.

```powershell
$env:PATH='C:\Users\com\AppData\Local\nvm\v20.20.0;'+$env:PATH
node server/tools/screens-cli.js validate --variant v2/core-v1 --file server/examples/screens/new-page.v2.json
node server/tools/screens-cli.js dry-run --variant v2/core-v1 --file server/examples/screens/new-page.v2.json
node server/tools/screens-cli.js current --variant v2/core-v1 --db server/shop.sqlite
node server/tools/screens-cli.js publish --variant v2/core-v1 --file server/examples/screens/new-page.v2.json --db server/shop.sqlite
node server/tools/screens-cli.js list --variant v2/core-v1 --db server/shop.sqlite
node server/tools/screens-cli.js rollback --variant v2/core-v1 --revision-id <retained-id> --expected-digest <listed-64-character-digest> --db server/shop.sqlite
```

Run commands from the repository root. `validate` and `dry-run` do not open the database. A publish validates the complete document before the SQLite transaction; invalid or unsupported fields, blank-only text and leading UTF-8 BOM fail without moving the pointer. `incompatible.v2.json` is an intentional rejection example. The v1 route has independent history and requires `--variant v1` with a valid v1 file; `legacy-compatible.v1.json` is tested against the frozen pre-2C parser over HTTP. A rollback uses both the revision ID and digest from the same `list` entry. Digest mismatch, an expired ID or a corrupt target refuses rollback without moving the pointer. Ten publication events per variant are retained. Older unreferenced revisions need a new validated publication. New blocks or actions still need a reviewed APK.

SQLite v3 is additive and retains the v1/v2 migration checksums and data. It seeds a never-reused revision-ID allocator from retained IDs and the sum of current variant generations. Already reused IDs in an old v2 file cannot be reconstructed; always compare the expected digest before rollback. Restoring a database backup also restores older allocator/generation state. Quiesce publishing and clients, restore the complete database and coordinate client cache reset or a newly published verified generation before resuming traffic. If a pre-remediation database already points to blank-only or BOM content, GET fails safely instead of rewriting or serving it. Use `list`, verify a known compatible revision and digest, then issue a controlled rollback to a new generation. If no compatible retained revision exists, publish a newly validated document locally.

## Device install-once verification (pending)

On API 24 and a current device, use a stable test signing key and a reachable development endpoint. Record the installed APK SHA-256, package version and signing certificate. Install it **once**. Open Explore and capture the baseline, then publish `new-page.v2.json` and refresh without reinstalling. Confirm the new directory row, its catalog action, and that no arbitrary external URL opens. Disconnect the network, relaunch and confirm the last valid page remains available. Publish `modified-page.v2.json` and verify the updated text; publish `incompatible.v2.json` and verify publication is rejected and the last page remains. Roll back using a retained baseline revision ID and its matching digest, then verify the higher generation restores old content. Corrupt the newest isolated cache slot in instrumentation, relaunch, and confirm prior fallback. Record installed APK hash/version/certificate again; they must match the initial values. The independent online build gate and device execution are separate; this sequence has not been run locally.
