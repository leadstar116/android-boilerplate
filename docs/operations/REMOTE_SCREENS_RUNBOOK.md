# Remote screen publication and rollback

Use the pinned Node 20 runtime and the existing SQLite file. This is a **local operator** procedure; the API exposes no publication route. Back up the SQLite database under the existing operational policy before publication. Do not edit `config/screens.json` as a live update: it is imported only when a variant has no publication.

```powershell
$env:PATH='C:\Users\com\AppData\Local\nvm\v20.20.0;'+$env:PATH
node server/tools/screens-cli.js validate --variant v2/core-v1 --file server/examples/screens/new-page.v2.json
node server/tools/screens-cli.js dry-run --variant v2/core-v1 --file server/examples/screens/new-page.v2.json
node server/tools/screens-cli.js current --variant v2/core-v1 --db server/shop.sqlite
node server/tools/screens-cli.js publish --variant v2/core-v1 --file server/examples/screens/new-page.v2.json --db server/shop.sqlite
node server/tools/screens-cli.js list --variant v2/core-v1 --db server/shop.sqlite
node server/tools/screens-cli.js rollback --variant v2/core-v1 --revision-id <retained-id> --db server/shop.sqlite
```

Run commands from the repository root. `validate` and `dry-run` do not open the database. A publish validates the complete document before the SQLite transaction; invalid or unsupported fields fail without moving the pointer. `incompatible.v2.json` is an intentional rejection example. The v1 route has independent history and requires `--variant v1` with a valid v1 file. A rollback references a revision ID returned by `list`; it produces a new generation even when the content digest was served before. Ten publication events per variant are retained. Older unreferenced revisions cannot be rolled back and need a new validated publication. If a candidate introduces a new block or action capability, issue a reviewed APK before serving it; do not bypass validation.

## Device install-once verification (pending)

On API 24 and a current device, use a stable test signing key and a reachable development endpoint. Record the installed APK SHA-256, package version and signing certificate. Install it **once**. Open Explore and capture the baseline, then publish `new-page.v2.json` and refresh without reinstalling. Confirm the new directory row, its catalog action, and that no arbitrary external URL opens. Disconnect the network, relaunch and confirm the last valid page remains available. Publish `modified-page.v2.json` and verify the updated text; publish `incompatible.v2.json` and verify publication is rejected and the last page remains. Roll back to a retained baseline revision ID and verify the higher generation restores old content. Corrupt the newest isolated cache slot in instrumentation, relaunch, and confirm prior fallback. Record installed APK hash/version/certificate again; they must match the initial values. The independent online build gate and device execution are separate; this sequence has not been run locally.
