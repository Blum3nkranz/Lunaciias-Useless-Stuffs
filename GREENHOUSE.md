# Greenhouse planting editor (local LUS 0.9.12)

## Use

Both editions: 综合 / SkyBlock → 温室模拟 / Greenhouse. The LUS page now only edits
planting layouts: Plants and Ground. Older target placements are retained as crops. Growth cycles, stock,
simulation settings and results pages were removed, along with the GraalJS runtime.

- Open the editor directly with `/lus greenhouse` or `/lus gh`; `/lus esp` opens
  ESP settings. `/lus toggle` and `/lus preview` are removed, including under the
  legacy `/orbhud` alias. `/lus`, `/lus reload` and `/lus status` remain available.
- Set shortcut at the bottom of the editor records a keyboard key or mouse button
  directly in LUS. Escape cancels; Delete/Backspace unbinds. It defaults unbound and
  persists in the normal key mappings. The shortcut opens the editor only during
  focused gameplay, not while typing or operating another screen.

- Crop cards show the original icons, footprint size and source rarity name colors.
  Search filters names/IDs; scroll over the cards to browse. The UI follows the
  current ClickGUI theme with native rounded panels and buttons.
- Ground uses the game's block textures (including resource-pack replacements).
  Auto-place matching ground defaults on. Turning it off retains existing ground,
  including empty cells. Ground mode edits the soil independently under plants.
  Right click in Plants removes the crop and soil across its full footprint; on a
  soil-only cell it clears that cell. Right click in Ground removes only the soil.
- The preset-name button opens Local presets. Rename, Save as and New blank are
  available. Selecting a preset saves the outgoing draft and restores the selected
  layout; returning/closing saves it too. The active ID, named presets and auto-ground
  preference persist in `config/lus-greenhouse/presets.json`. Existing `current.json`
  is migrated without deleting it. Names never become filenames.
- Import accepts LUS layout JSON and SkyShards raw/share URL codes. Copy preset and
  Export file preserve all custom ground in JSON. Earlier settings/stock fields in
  existing layouts remain intact but are no longer exposed or executed.
- Rotation rotates both crops and soil. Projection uses the loaded Garden grid or
  manual northwest-ground calibration. Crop and soil previews are depth-tested:
  soil/icons use green correct, red wrong, blue missing, yellow unknown/unloaded.
  All crop wireframes stay white. Switching presets stops the
  previous projection. No automatic placement, commands or inventory operations.
- Mutation crops automatically use a 1.5-block-high, thicker wireframe over their entire footprint.
  Upper corners pulse gently; a larger crop icon and a "Target" label sit above the
  frame. Material crops retain the 0.25-block outline. Both use white wireframes with depth testing; status colors remain on the soil,
  icons and labels. The separate target-category control has been removed.

## Website

- Public path: http://121.43.113.139/greenhouse/ . Calculator, designer, growth simulator, guide and crop wiki retain upstream behavior with Chinese interface text; proper names remain English.
- Site source: `web/greenhouse`. Build with `npm ci --ignore-scripts --legacy-peer-deps` then `npm run build`; run `npm test` and `node --test scripts/server.test.mjs` there. `node scripts/build-lus.mjs` refreshes the native catalog; `node scripts/source-crops.mjs` regenerates the recorded crop assets from the pinned reference files.
- Static release lives under `/opt/greenhouse/releases/`; `/opt/greenhouse/current` selects it. Existing HTTP/HTTPS entry points dispatch only `/greenhouse` and `/greenhouse/*` to `server.mjs`; all other routes retain their original handler. Existing application/data directories are not replaced.
- Original entry backups: `/opt/greenhouse/backup-20261018-https.mjs` and `/opt/greenhouse/backup-20261018-http-redirect.mjs`. Reverting the static symlink restores a prior site version. Restoring an entry backup requires restarting only its corresponding existing service.
- The remote optimizer remains the upstream `api.skyshards.com` service, forwarded through a fixed route allowlist. It receives layout/target parameters only when a solve is requested. Local growth simulation stays in-browser. No upstream advertising/Google Analytics is loaded. This is not a self-hosted copy of the external optimization backend.
- `lunaciia.top` did not resolve on the development machine during verification; the required public IP URL was tested successfully. HTTPS routing was checked on the server with its existing domain certificate.

## Sources and implementation

- SkyShards-Greenhouse, Campion, MIT, commit
  `78240b5fe76d2d8f898544f10b3a3f3e16cf4890`: crop PNGs, ground and rarity data,
  stable layout-code mappings/encoding. GreenhouseCode ports the raw-DEFLATE/base64
  format to Java; no JavaScript VM is loaded by LUS. The website retains its full model.
- Ground mapping cross-checked with the local Wiki: Greenhouse revision 857525 and
  Mutations revision 857527 (2026-10-13 snapshot, WIP 0.27.2). For example Ashwreath
  uses Soul Sand and Veilshroom uses Mycelium. Auto-ground chooses the catalog's
  primary ground where the Wiki lists alternatives; it does not infer server state.
- Skyblocker `64fd061b9eee19cdd2392d3baf96ef780acc6435`, LGPL-3.0: crop evidence,
  head identities, Garden origin and large crop offsets. One bounded entity query
  and loaded-ground sampling every five ticks. Litematica verifier categories are
  a conceptual reference; no Litematica code is bundled.

## Validation

Java tests cover old-layout migration, named presets/reload/draft saving, copy
independence, ground on/off and manual overrides, full-footprint rotation, code/JSON
round trips, rarity, invalid data and projection categories. Silent native tests
cover texture availability, rendered grid, real ground toggle interaction, preset
buttons, both ClickGUI entry paths and a local-world crop/soil projection.

Hypixel real-server entity interpretation and placement calibration across all
plots remain unverified. See `work/greenhouse-editor-*.log`, corresponding screenshots,
and VALIDATION.md. No GitHub push, Release or changelog is produced.
