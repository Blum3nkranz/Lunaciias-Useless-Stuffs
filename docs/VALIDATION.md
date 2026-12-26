# 0.9.12 REI startup empty catalogue follow-up (2026-10-18)

- Normal-instance REI diagnostics showed 2 filtered entries at 14:20:19 and 8,939 at 14:20:57. LUS was clearing vanilla entries before its full catalogue was ready. The old 32-items/2-ms-per-client-tick conversion reproduced a roughly 25-second delay with 8,937 items. The normal LUS directory contained an incomplete `download-*.zip`, not a usable `repository.zip`; a complete Skyblocker item-repo directory was available. No normal cache/configuration was modified.
- Begin source loading during initialization. Convert on a background worker using captured frozen registry serialization operations and worker-owned stacks/NBT, with no worker access to Minecraft/world/screens. Publish the completed map on the client thread only if its registry still matches; retain the previous catalogue while preparing replacements. Do not remove existing REI entries when the imported map is empty. Completion requests the existing full REI reload automatically.
- Replaced the small-sample-only startup acceptance with full 8,937-item snapshot runs in an offline local SkyBlock context. Verify actual REI search results, not just registration counts; verify collapse changes, resource reload and no registry mutation when startup data is unavailable. The fixture now fails if its explicitly requested archive is missing instead of silently retaining an old sample archive.
- Final full JUnit: Cheat 348 tests (347 passed, one opt-in skip), Legit 261 (260 passed, one opt-in skip); zero failures/errors. Muted native startup checks: Cheat with Skyblocker Item List disabled, Devonian, Noamm and Inventory Buttons **141 passed**; Legit with standalone REI **141 passed**. Full conversion measured 1,463 ms and 2,221 ms respectively, versus roughly 25 seconds before the change. These are isolated measurements, not a promised live-server timing. No Hypixel login or normal-instance live acceptance.
- Output: `output/lus-0.9.12-local-rei-startup/`, including final two runtime JARs, logs and hashes. Existing AutoClicker and other uncommitted work preserved. No normal install, version bump, push or Release.

# 0.9.12 local AutoClicker credits / whitelist (2026-10-18)

- Scope: AutoClicker scheduling and independent main-hand item whitelists only. Existing uncommitted features/fixes retained. Version unchanged; no normal-instance install, push or Release.
- `AutoClickSchedule` maintains integer twentieths per button: first eligible tick clicks immediately, subsequent unique player ticks add sampled CPS, subtract 20 at threshold and retain the remainder. Fixed 8/12/15/20 CPS over 2,400 stable ticks produce 960/1,440/1,800/2,400 clicks. No elapsed-wall-time multiplication or catch-up loop. Duplicate calls in one player tick cannot inject again, including after reset.
- Existing ordinary min/max keys and 1–20 range remain. Sampling is uniform integer min..max each eligible tick. Term retains termCps 5–10 and the preexisting conditions. Pause/invalid GUI target/mismatch resets credit; world/screen changes use existing ContainerFeatures reset wiring. Toggle actions reset the corresponding button only. Switching between matched identities or ordinary/Term timing starts fresh.
- `AutoClickerConfig` adds default-off `whitelistEnabled` and a list of typed `(kind,value,name)` entries independently under leftClicker/rightClicker. Reference priority is UUID, ID, name. Empty hand is not addable; an enabled empty list blocks automation. Readable name does not replace UUID identity. Matching and suppression share the same request predicate. GUI checks main hand, not carried/hovered stack. UI includes add/delete/clear and the UUID-specific warning in both languages/styles.
- Full JUnit: Cheat 348 (347 pass, one opt-in benchmark skipped); Legit 261 (260 pass, one skipped); no failures/errors. New tests cover fixed and randomized count precision, one-per-tick, independence, Term range, reset/no catch-up, old config/save/reload, identity fallback, independent lists and bilingual search.
- Muted isolated native container/automation harness: `LUS_VISUAL_SMOKE_COMPLETE checks=532`. Verified real manual attack passes its mixin when UUID mismatches, matching suppresses manual input while allowing automatic injection, changing hand drops credit, independent left/right GUI clicks, carried-item non-bypass, empty-hand add, duplicate prevention, removal/clear in both styles/languages, and existing Storage/read-only equipment/experiment exclusions. GUI operations use synthetic local containers; no Hypixel login or real-server rate acceptance is claimed. Last UI-only reset change narrows reset to its own direction; final build/regressions cover that change.
- Legit runtime archive contains zero AutoClicker/AutoClickSchedule/config classes and zero AutoClickInputMixin/MinecraftClickAccess hooks. Normal installed Cheat SHA-256 remains `9ef3ba89a5d62a7ecaa16adb3060db8bb19f524629f5948a785aac3ac942f875` from the prior task.
- AutoClicker 0.0.2 reference source was read only, not executed. BSD-3-Clause copyright/license retained in `licenses/AutoClicker-0.0.2-BSD-3-Clause.txt`; adaptations recorded in REFERENCES.md and THIRD_PARTY_NOTICES.md. Evidence and both local artifacts: `output/lus-0.9.12-local-autoclicker/`.

---

# 0.9.12 local startup / experiment round fixes (2026-10-18)

- REI reload requests no longer overwrite an in-progress START/END sequence. The bridge waits for queued/running REI tasks and submits one complete reload; changes arriving during it remain pending. SkyBlock-context changes refresh the catalogue once. Enabled-at-startup, collapse-off tests use a persisted local repository before launch, without installing a fixture or toggling import after joining.
- Actual recorded Chronomatron/Ultrasequencer menu updates reproduced one extra round. A next-demonstration transition now acknowledges a pending final note even if its item did not change. The 3-Serum recordings stop after 45/21 submitted notes (rounds 9/6), before any extra click. Existing Serum 0–3, max-XP, incomplete-sequence and manual-pause regressions still pass. Mechanics reference: Experiments revision 847282; this correction is based on recorded server transitions, not a new Wiki-derived protocol assumption.
- Ordinary containers now hide Inventory HUD rows, equipment/Pet row and XP frame, including hover targets/exclusions; Experience returns above the hotbar. LUS-owned Storage retains linkage and read-only equipment protection. Pet/Equipment cache is untouched.
- Rare whitelist labels omit quantity suffixes/prefixes while preserving enchantment level and the stored reward identity/count used for matching.
- Full JUnit: Cheat 342 tests, Legit 261; zero failures/errors, one opt-in benchmark skipped per edition. Muted native checks: startup standalone REI Cheat 136; startup with Skyblocker (its Item List disabled), Devonian, Noamm and Inventory Buttons 136; standalone REI Legit 136; broader Cheat containers/experiments 477. Actual REI filtered entry list, resource reload and collapse changes verified. Native ordinary-container hiding, Storage, tooltips and rare-picker checks passed. All tests are isolated; no Hypixel login or new live-server acceptance claimed.
- Co-installed Skyblocker emitted independent network/unsupported PHOENIX-variant warnings; the specified LUS provider assertions passed. REI can emit an initial self-reload interruption warning when joining the integrated server; final registries and later reloads were checked, not inferred from exit code alone.
- Normal startup white-window investigation identified PackDisabler 1.1.2 synchronous pack discovery/download before resource loading; the observed graphics-to-download log interval was about 109 seconds. No third-party JAR/settings were changed, and no full-instance startup speedup is claimed. See the read-only diagnosis in `output/lus-0.9.12-local-startup-rounds/`.
- Both 0.9.12 local artifacts, logs, hashes and installation receipt are preserved there. Tested Cheat installed to the designated normal mods directory (SHA-256 `9ef3ba89a5d62a7ecaa16adb3060db8bb19f524629f5948a785aac3ac942f875`). No push, Release, version bump or user changelog edits.

---

# 0.9.12 compact history and collapsible entries (2026-10-17)

- History rows now display `[HH:mm:ss]message`, without a separate date/server/source line. Original metadata remains available in the tooltip and filtering; stored history is unchanged.
- Item list exposes the existing persisted collapse setting in both ClickGUIs and bilingual search. Changing it reloads native REI parent/variant groups; no third-party configuration is changed.
- Full JUnit: Cheat 340, Legit 261, zero failures/errors and one opt-in benchmark skipped per edition. Muted standalone-REI native client: 290 checks, including inline timestamps and actual group removal/restoration. Screenshot inspected. No Hypixel live test. Both local builds remain 0.9.12, no push or Release. Evidence: `output/lus-0.9.12-local-compact-history/`.

---

# 0.9.12 local follow-up: REI import setting and history/HUD fixes (2026-10-17)

- Item list is now a normal ClickGUI setting with one import-to-REI toggle; the independent catalogue screen was removed. Enabling loads cached data in the background without opening a LUS page. Existing public Skyblocker repository files can be read without Git, network or changing them. Disabling reloads REI without LUS entries/categories; enabled Skyblocker retains ownership and its settings are untouched.
- Chat History decodes retained Minecraft color/style codes and native styles. The date range uses year/month calendar navigation and day selection, including leap days, clearing and cancel. Logs that already discarded colors cannot recover them. Mouse focus no longer keeps action buttons highlighted after the pointer leaves; keyboard focus and selected toggle states remain visible.
- Opening native survival/creative inventory temporarily moves Experience above the hotbar, including when Experience has a manual anchor. Closing restores that anchor. Hidden item rows and Pet frame retain no hover target; Pet/Equipment caches are not cleared.
- Full JUnit suites: Cheat 340 tests (339 passed, one opt-in benchmark skipped), Legit 261 (260 passed, same benchmark skipped), no failures/errors. Muted isolated native checks: Cheat with standalone REI 281; Cheat with Skyblocker, Devonian, Noamm and Inventory Buttons 289; Legit without optional integrations 259. Coverage includes actual background catalogue import, four recipe categories, toggle removal/reimport without duplicate entries, upstream ownership changes, both ClickGUI styles/languages, date filtering, colored history, focus behavior and native inventory XP placement.
- Screenshots were inspected for the calendar and ordinary inventory REI overlay. Test logs, tested JARs and hashes are under `output/lus-0.9.12-local-library-fix/`. No Hypixel login or live-server validation; fresh network download was not exercised by these offline-cache runs. Version stays 0.9.12; no push, Release or user changelog change.

---

# 0.9.12 local Chat History, Item list and HUD visibility (2026-10-17)

- Both editions build for Minecraft 26.1.2 / Fabric / Java 25. Full JUnit regression totals: Cheat 336 (335 passed), Legit 257 (256 passed), zero failures/errors. The one conditional million-record benchmark in each normal suite is deliberately skipped there and was run separately with `LUS_CHAT_BENCHMARK=1`.
- Muted native checks: Legit without optional compatibility mods 651; final Cheat with Devonian 1.34.9, Noamm 1.3.0, Inventory Buttons 1.2.3, Skyblocker 6.10.4+26.1.2, REI 26.1.819 and Architectury 20.1.17: 779; final Legit with standalone REI: 335. A focused standalone Cheat REI run passed 47 checks before the final coinstall-only generator correction. Each successful run has an explicit `LUS_VISUAL_SMOKE_COMPLETE` marker; Gradle success alone is not accepted. The no-optional-mod run predates only the subsequent optional REI corrections, which are covered by the final two native JARs.
- Pet coverage checks ordinary and Golden/Jade/Rose Dragon maximum boundaries, reliably observed levels with unavailable XP curves, unknown progress, the ninth-slot Pet arrangement, and complete removal of max-level frame/background/hover regions. Survival and creative inventory screens hide inventory/equipment/Pet components without moving the XP bar or changing saved configuration. Chat/Storage tooltips, read-only equipment, restored visibility and component hit/exclusion bounds are exercised. No persistent Pet or Equipment observation is cleared.
- Chat History captures the final accepted native chat queue, including local-mod messages, excluding Actionbar and rejected messages; reflow does not duplicate records. The current instance's `.log` and `.log.gz` are read automatically in the background. Tests cover append/rotation deduplication while retaining real repeats, crash tails, paused periods, corrupt logs, unknown dates/sources, midnight rollover, restart, filters, short Chinese searches, bookmarks, context, copy and TXT export. The native pages and both ClickGUI styles/languages verify direct entry and restoration of search, scroll and floating settings. Historical click actions are discarded. Database/query/import work uses independent workers; no chat is uploaded.
- A separate SQLite JDBC 3.53.4.0 run inserted 1,000,000 synthetic records in 87.82 seconds. First-100 common-word FTS query: 2.02 seconds; two-character Chinese query: 2.33 ms; no-match FTS query: 1.07 ms. These are isolated background database timings, not whole-frame FPS measurements or universal latency guarantees. Detailed evidence is retained in `chat-history-validation.json`.
- Item list uses Skyblocker commit `64fd061b9eee19cdd2392d3baf96ef780acc6435` as the port reference. A complete NEU snapshot `41a999894865b4abaf10dbec700c3cd30b6cb612` parsed 8,937 items, 1,070 overlays, and 2,562 Crafting / 124 Forge / 1,104 NPC Shop / 217 Kat recipes with zero skipped items; JSON parsing took 306 ms. Native fixtures convert recorded real items using the exact 26.1.2 Legacy Item DFU, retaining heads, model components, lore and Pet/enchantment identities. They open all four real REI recipe screens, focus the native search, preserve R/U typing in chat, retain ready/offline data and keep the previous catalogue after failed refresh.
- Provider ownership is selected at reload boundaries. Native tests toggle Skyblocker's Item List in the isolated fixture, verify no duplicate LUS categories, open a LUS recipe after transfer, and restore upstream ownership. REI retains global generators across reloads: inactive Skyblocker generators are removed only during LUS provider registration, and the single retained LUS generator returns no results when not the owner. Third-party persistent settings are not changed. The initial cold Skyblocker fixture could not download its own NEU repository; that run validates ownership/API compatibility, not successful upstream online download.
- A further 58-check native coinstall run used a copy of the normal instance's public NEU cache at the same `41a999894865b4abaf10dbec700c3cd30b6cb612` revision. Only the isolated copy's Git origin pointed to that local read-only data source, eliminating remote-fetch timing; no normal configuration/cache was changed. The real upstream catalogue completed import, and REI opened Skyblocker's AOTE Crafting, Refined Diamond Forge, Bone NPC Shop and Legendary Sheep Kat pages, then successfully switched to LUS and back. Screenshots retain server-specific `hypixel_skyblock:item/...` model identities: the isolated client has no Hypixel server resource pack, so those models appear missing there. Their live resource-pack appearance is not claimed verified.
- Runtime and matching source JARs, dependency source archives, licenses, test logs, inspected screenshots and exact hashes are collected under `output/lus-0.9.12-local-library-hud/`. Packaging checks the final Cheat and Legit runtime JARs against their native-client copies and excludes Wiki corpus, smoke fixtures, REI/Skyblocker mod copies and Cheat-only classes from Legit. SQLite and the documented exact Legacy Item DFU binary are intentionally nested. No JGit, neurepoparser or price service is introduced by LUS.
- No Hypixel login or live-server acceptance test was performed. Only muted isolated clients were launched; normal game volume is unchanged. This remains a local 0.9.12 build with no push, Release or authored changelog. Source facts, requested Pet caps, offline fixtures and unverified live behavior are kept separate in `REFERENCES.md` and `LOCAL_TOOLS.md`.

---
# 0.9.12 local Pet Growth HUD (2026-10-17)

- Both editions add Pet Growth HUD under Better Health Bar / Inventory HUD. Final JUnit regressions: Cheat 317, Legit 238, with no failures/errors/skips. Muted native container/performance suites: Cheat with Devonian, Noamm and Inventory Buttons 296 checks; Legit without those providers 197 checks. Logs and exact tested JAR hashes are retained in `output/lus-0.9.12-local-pet-hud/validation-summary.json` and the accompanying logs.
- New coverage includes old configuration defaults, both language/search paths, ordinary and Dragon XP thresholds, Bingo and Tier Boost, fractional/invalid/unknown XP, Pet-only Tab parsing, matching identity, abbreviated numbers, mixed updates and transitions to maximum level. Native checks exercise real cached ItemStacks, the reordered nine slots, level toggle, ChatScreen/Storage multiline tooltips, original head/lore, third-party tooltip additions, rarity coordinates, three scales, manual movement and small windows. Group movement reserves the attached frame width at the screen edge without moving an unselected row.
- The attached frame and Pet/Equipment/Armor row remain read-only in Storage: pickup, dragging and hotbar-swap keys are intercepted without changing the carried stack. The previous Storage snapshot and Inventory Buttons fixes remain included. No persistent Pet/Equipment data is deleted or rewritten by this feature. Changing worlds invalidates only eligibility of a current Tab observation, leaving all retained ItemStacks intact.
- A 200-extraction native loop confirms unchanged `petInfo` reuses the calculated object; no per-frame NBT/JSON parsing, full-screen framebuffer, menu scan or item-repository request was introduced. Synthetic CPU extraction timings are recorded in the summary, not presented as live Hypixel FPS measurements.
- Real-client screenshots `pet-growth-hud.png` and `pet-growth-tooltip.png` were inspected in each fixture. XP tooltips explicitly split/wrap before drawing, including with Devonian installed. The runtime JAR is byte-identical to the corresponding tested fixture; both include the MIT XP-data notice and exclude smoke/wiki files and Cheat-only classes from Legit.
- No Hypixel login or actual server Pet XP session was performed. NBT data is identified as a Pets-menu snapshot; compatible Tab values are identified as potentially rounded server display values. Unknown protocols/types do not invent progress. This is a local 0.9.12 build, with no push, Release or user changelog change. Isolated startup volume is zero; normal-client volume is unchanged.

---
# 0.9.12 local Storage cache and Inventory Buttons correction (2026-10-17)

- Final full JUnit regressions: Cheat 298 / Legit 219, no failures, errors or skips. Muted native container/performance checks: Cheat with Devonian 1.34.9, Noamm 1.3.0 and Inventory Buttons 1.2.3: 228; Legit without these optional providers: 129. Logs: `work/fix1-0912-build-{cheat,legit}.log`, `work/fix1-0912-native-cheat-buttons.log`, and `work/fix1-0912-native-legit-none.log`. Both native runs reached `LUS_VISUAL_SMOKE_COMPLETE`.
- Real `MultiPlayerGameMode.handleContainerInput` and `ClientPacketListener` paths now test synchronous cache updates for pickup, insertion, shift transfer, complete content and single-slot corrections. Closing/reopening the overview before another tick retains changed contents, and a disk reload restores the latest authoritative snapshot. Uninitialized new containers cannot replace known pages with empty contents. The fixture initializes normal visible-slot geometry before input; it does not bypass read-only slot guards or substitute an input spy for these checks.
- Optional Inventory Buttons compatibility is applied after its handlers are merged into the native container class. Only the two handlers identified by source Mixin annotation and exact signature are guarded. This avoids cancelling normal container rendering, tooltips or input, and never changes the third-party enabled flag or button list. The native fixture tests Storage, Ender Chest and Backpack rendering, direct native tooltip calls and button clicks, then confirms restoration when Storage is disabled and in the ordinary inventory. Probe commands are intercepted locally and never sent to a server. Absence of the optional mod is tested by the Legit run; the common compatibility/cache classes are byte-identical in both editions.
- Existing third-party item tooltip, moved HUD slot mapping, equipment read-only, Pet/Equipment persistence, search, automation and performance regression checks remain included. The fix snapshots storage only on input/data events, with no new per-frame scan, reflection loop or change to retained Pet/Equipment data. Synthetic CPU extraction: Cheat Storage 1.740 ms / HUD 0.569 ms; Legit 1.619 / 0.504 ms. These are not whole-frame or live Hypixel FPS measurements.
- Local artifacts, checksums and installation receipt: `output/lus-0.9.12-local-storage-fix/`. Runtime archive contents are compared with the exact tested fixture JARs. Version stays 0.9.12; no push, Release change or new changelog. No Hypixel login or live server storage test was performed. Only muted isolated clients were launched; normal-client volume and third-party persistent settings are unchanged.

---
# 0.9.12 release verification (2026-10-17)

- Rebuilt both editions with all Gradle tasks rerun: Cheat 298 JUnit tests / Legit 219, zero failures, errors or skips. Logs: `work/release-0912-build-cheat.log` and `work/release-0912-build-legit.log`.
- This release promotes the final local 0.9.11 corrections and optimizations below. Packaging compares every JAR entry against the exact muted native-client artifacts (Cheat with Devonian + Noamm: 420 checks; Legit without either: 315 checks). Only `fabric.mod.json` version changes to 0.9.12; all classes, resources, bundled libraries and notices must be byte-identical. The native client was not rerun for a metadata-only version change. No new live Hypixel or FPS claim is made.
- `tools/Package-Editions.py` checks edition metadata and removal of Cheat-only classes/Mixins from Legit, excludes fixture/wiki resources, packages corresponding tracked source and retained library sources locally, and writes checksums to `output/lus-0.9.12/`.
- GitHub Release assets are exactly the Cheat and Legit runtime JARs. The release body is the user's two supplied changelog lines, unchanged. Diagnostic reports and the additional source ZIP stay local.

---
# 0.9.11 local optimization and moved Inventory HUD linkage (2026-10-17)

- Final full JUnit regressions: Cheat 298 / Legit 219; zero failures, errors or skips. Final muted native clients: Cheat with Devonian + Noamm 420 checks, Legit without either provider 315 checks. Logs: `work/fix5-0911-final-build-{cheat,legit}.log` and `work/fix5-0911-final-native-{cheat-both,legit-none}.log`. Both clients reached `LUS_VISUAL_SMOKE_COMPLETE`; Gradle success alone was not treated as a passed client fixture.
- Eight optimizations are listed in `PERFORMANCE.txt`: shared HUD geometry, ESP names/label links and conservative range bounds, unchanged Tab/menu detection, Storage geometry invalidation, search component invalidation, ordered background JSON writes, ClickGUI label/vector reuse, and paused Motion Blur target reuse. Behavior tests cover moving/new/name-changing ESP targets, AND/OR/NOT range semantics, in-place name/lore changes, resized controls, font/resource reload, GUI animation and blur reseeding. No new fullscreen GPU buffer was introduced.
- Native counters verify 100,000 unchanged HUD resolves build no new layout, 100 unchanged Storage ticks/packets retain geometry, 200 static UI frames reuse vector shapes/matrices/command lists, unchanged Tab/menu inputs avoid reparsing, and 100 menu frames retain exactly the existing blur targets. Save tests verify 150 ordered append records, coalesced final snapshots, Unicode and write-failure isolation. JSON snapshots and item codecs are captured on the client thread; the worker only serializes owned JSON and writes disk files.
- Pet / Equipment persistent observations have no new expiration, pruning, deletion or disconnect clearing. Native exact ItemStack round-trip and disconnect/reload checks still pass, including cached head profile/skin data. Ephemeral parsing snapshots are separate from retained player observations. Shutdown waits for queued writes.
- Additional requested rule: Inventory HUD away from its actual automatic default position disables Storage/HUD linkage without changing the user's interaction switch. Storage uses embedded inventory/hotbar; reset restores linkage. Other moved components and a manually saved position exactly equal to default do not disable it. Native tests verify real slot 9 mapping, pickup/return, native quick-craft, read-only equipment, no stale moved-hotbar hit map, and restored linkage; unit tests also cover default coordinates after scale/layout changes.
- Final synthetic CPU extraction (Cheat both / Legit none): Storage 2.255 / 2.036 ms; Inventory HUD 0.786 / 0.736 ms; 100,000 shared layout lookups 4.403 / 3.838 ms. These samples exclude full GPU presentation and are not before/after live FPS evidence. Current Hypixel gameplay FPS and live server acceptance remain unverified; no Hypixel login or live automation was performed. Both isolated options files contain `soundCategory_master:0.0`; normal client volume and third-party persistent settings were not changed.
- Local artifacts and installation receipt: `output/lus-0.9.11-local-optimization/`. Version remains 0.9.11; no push, Release or authored changelog.

---
# 0.9.11 local correction: Superpairs match completion, randomized exploration and Instant Find (2026-10-17)

- Full regression: Cheat 293 / Legit 214, zero failures/errors/skips. Muted native client with Devonian + Noamm: 161 checks, `work/fix4-0911-native-cheat-both.log`. Both editions build; automatic experiments remain Cheat-only. No normal-client volume or third-party settings changed.
- `src/test/resources/experiments/superpairs-matched-pair.json` preserves eight necessary menu observations from the user's server-packet snapshot record. The first successful 148k XP match leaves both rewards visible at slots 13/14 and returns other covers to `Click any button!`. There is no `Matched` display-name marker. LUS previously waited for that marker and timed out. The new handler recognizes the equal pair together with the next-turn prompt, retains its completed state on later timer/reward updates, and continues with another card. Native replay checks the actual dispatch path after these recorded observations, not only the recommendation function.
- A random permutation is sampled once per board and reused for unknown exploration and equal-priority tie-breaking. Repeated render queries do not resample it. Unit tests cover all 28 positions without repeats, stability across repeated queries, a non-row-major order and a new order after reset. Historical input replay explicitly pins its test-only order; production does not.
- Instant Find chooses the best known unmatched allowed reward even without a known mate: ultra rare, whitelisted rare, XP bottles, then direct XP. It takes precedence over an ordinary lower-priority pair. The selected card and automatic mate may arrive in separate packets; the outstanding operation compares against its submission snapshot and is retained until the match completes. Tests check no extra click between those packets, single consumption, duplicate powerup updates, excluded rewards and continuation after the completed pair. Native synthetic menus verify an actual click on a known single Protection VII ultra-rare book instead of a known XP pair, followed by normal continuation.
- Mechanic reference: [Experiments revision 847282](https://hypixelskyblock.minecraft.wiki/?oldid=847282), Instant Find on the next click; also the user's explicit requested behavior. Pair-completion protocol evidence is the user recording, not an inferred Wiki implementation. Full corrected live Hypixel playthroughs and all live powerup combinations remain unverified. The native diamond sequence is synthetic, separate from the actual ordinary-match replay.
- Local 0.9.11 artifacts and lock-aware installation receipt: `output/lus-0.9.11-local-fix4/`. No push, Release or authored changelog.

---
# 0.9.11 local correction: tooltip extensions, Serum target, Superpairs second card (2026-10-17)

- Regression suites: Cheat 289 / Legit 214, zero failures/errors/skips. Focused native Cheat runs with Devonian + Noamm and Noamm alone passed 151 checks each. The final Noamm run includes lifecycle cleanup of the read-only tooltip context. Final Legit native run without third-party mods passed 79 checks.
- The real user Superpairs observations in `src/test/resources/experiments/superpairs-second-card.json` reproduce the bug: after the first flip, remaining covered cards are renamed `Click a second button!`, previously classified as unknown. Native replay now submits slot 10, waits for acknowledgement, then submits slot 11. The observed `Next button is instantly rewarded!` label is also recognized as a covered card.
- Installed Devonian 1.34.9 `ExperimentationTable` cancels cover packets and replaces menu cells with remembered rewards. A Cheat-only packet observer now copies original container content/slot updates on the client thread before these rendering changes. Synthetic native packet tests retain remembered items in the visible menu while asserting hidden-known decision state and next unknown slot 12. This tests isolation, not a complete live Hypixel game. Experimental observations now record their data source and current pause/status key.
- Chronomatron closes after server-confirmed completion of 12/11/10/9 notes for Serum 0/1/2/3. The previous inclusive comparison closed at 8 for Serum 3. Explicit acceptance tables cover every Serum count, partial next-round updates, and maximum XP mode (still 15/20). Ultrasequencer normal thresholds are unchanged. Source comparison: OdinClient 0.3.6-r2 uses `order.size > 11 - serumCount` for Chronomatron, rather than LUS's previous inclusive `>= 11 - serumCount`. Wiki reference: Experiments revision 847282 and Metaphysical Serum revision 833515.
- Chat HUD tooltip verification now enables the installed Noamm ItemTooltip quality option temporarily in the isolated fixture. Extracted ChatScreen text must contain its actual `Quality Bonus: +50%` line exactly once alongside a Fabric-added tooltip line. Disabling Noamm's option removes that line; active screen/menu remain identical. The optional bridge uses a never-opened, read-only InventoryScreen view backed by the actual player inventory menu; no fake slot or input is created. The context is released on screen change/disconnect.
- Final artifacts and lock-aware installation receipt: `output/lus-0.9.11-local-fix3/`. Both editions remain 0.9.11; no GitHub push, release, or new changelog. Tests use only muted isolated clients; normal volume is unchanged. Complete live Hypixel playthroughs, match/Instant Find server sequences and live server timing remain unverified.

---
# 0.9.11 local correction: persistent equipment, experiment input and tooltips

- Previous correction JUnit regression suites: Cheat 289 / Legit 214, no failures/errors/skips. Native focused runs: Cheat with Devonian + Noamm 134 checks; Legit without either 79 checks. Final Cheat with Noamm alone: 134 checks. Final common fix class bytecode matches across both editions; artifact hashes and install receipt are in output/lus-0.9.11-local-fix2/.
- User capture: `src/test/resources/experiments/chronomatron-two-cell-note.json` contains only six observed Chronomatron menu snapshots, with no player/account/chat data. Both slots 15 and 24 have glint for one Aqua note. Replay now selects slot 15 once, matching Odin's first-highlighted-slot rule instead of requiring exactly one glint. This is real input data replay, not a claim that the corrected client completed a Hypixel game.
- Synthetic native menus confirm automatic Chronomatron/Ultrasequencer first input, Superpairs automatic start, manual interruption, foreground gating without false permanent manual pause, and per-click acknowledgement/no duplicate dispatch. Removed memory-only/start-key/record settings; recording is on for active experiments. User's existing removed keys are ignored. Superpairs live cover/match/Instant Find sequences remain unverified on the corrected build.
- Left AutoClicker native survival/MISS fixtures start with a nonzero vanilla miss cooldown. Each due LUS click executes, while the disabled module leaves vanilla cooldown intact. No live server click-rate claim is made.
- Equipment/Pet snapshots now round-trip through `config/lus-equipment-pets.json`, including native head profiles, skin/UUID, lore, explicit empty slots, all observed pet variants, and account/profile/realm context. Native fixture drops in-memory context maps and reloads the file, asserting a new but component-identical ItemStack. No expiry or disconnect deletion exists. An unchanged tab name preserves the exact menu-confirmed pet. Old versions wrote no file, so users must observe their menus once on the fixed build.
- Chat tooltip verification calls the actual `ChatScreen.extractRenderStateWithTooltipAndSubtitles`, checks extracted rendered text for a Fabric callback-added line, and captures `0911-fix2-chat-hud-tooltip.png`. The tooltip is inserted before deferred extraction, not into an already-consumed queue.
- Storage current-page tooltips go through native `extractTooltip`, including Noamm's container hook; cached noncurrent pages resolve the original cached ItemStack and Noamm's overlay tooltip callback. Native fixtures check rendered Fabric-added text in both paths, current slot 9 vs no cached-page slot, and no reflective failure with Noamm. Chat does not fabricate a container for Noamm's container-only event.
- Muted test directories only: `soundCategory_master:0.0`. No automatic Hypixel login, no live target clicking, no normal-client volume changes. Example synthetic CPU extraction: both providers Storage 1.616 ms / Inventory HUD 0.627 ms; Legit none 1.648 / 0.599 ms. These are not whole-frame FPS measurements.
- Mechanic references: Experiments revision 847282 and Experimentation Table/UI revision 767735; implementation evidence takes precedence over illustrative Wiki layouts. OdinClient reference remains 4df18c564c097ae630ef0eb2aa1f42837e62fdcf (BSD-3-Clause). Noamm tooltip integration is an optional bridge to the installed 1.3.0 API (CC0).
- Local build remains 0.9.11. No push, Release or authored changelog for this correction.

---

# 0.9.11 local container/performance correction (2026-10-16)

- Both editions retain 0.9.11. This correction is local; no release body or GitHub asset was changed.
- Full JUnit regressions: Cheat 287, Legit 213, all passed. Muted native focused regressions: Cheat with Noamm 97, Cheat with both Noamm and Devonian 97, Legit without either 50. The final runtime copies match the tested JAR entries.
- Real native survival inventory/recipe-book path now renders and focuses the search field, accepts Ctrl+F/Ctrl+A/typing, and releases focus on Escape. Stronger item outlines are visible in both the real inventory and HUD screenshots. Moved HUD items map to the original ItemStack for tooltip rendering; empty gaps are ignored; the equipment row retains all read-only restrictions.
- Storage tests cover unlock indicators, omission from both render and hit maps, two-column scaled packing, unchanged profile isolation/codec persistence, moved HUD pickup/dragging and embedded fallback. A 200-call hit-test loop causes no extra geometry rebuild. Page item copies are made only after content differences; viewport clipping happens before item/model extraction. Closed storage skips polling/layout; search item equality checks are reused within each tick/update.
- Final synthetic extraction timings: Cheat with both providers, Storage 1.779 ms / Inventory HUD 0.655 ms; Legit without providers, Storage 1.690 ms / Inventory HUD 0.663 ms. Earlier unchanged Noamm fixture measured 2.534 ms Storage; the correction's Noamm run measured 2.175 ms. These small controlled CPU extraction samples exclude GPU presentation and complex live items; no claim is made that live Hypixel FPS has recovered or that all causes of the reported normal-world FPS loss were identified.
- OdinClient 0.3.6-r2 AutoExperiments.kt and utils/PlayerUtils.kt were compared directly. The correction retains CLOCK/GLOWSTONE detection, glint/numeric capture and uses Odin's CLONE/button 0 input. Empty opening packets no longer latch a pause, and continuous packets no longer reset the first pending observation deadline. Native synthetic Chronomatron and Ultrasequencer each send their observed first click automatically and then wait for confirmation. Unknown-state interruptions cannot falsely acknowledge a pending operation. Superpairs memory-only and per-game manual start remain explicit.
- Server unlock evidence is taken from Noamm's Storage overview slots 9–17, with the Wiki Storage/UI revision 426749 (2023-05-24) as an old illustrative reference: https://hypixelskyblock.minecraft.wiki/?oldid=426749 . The /9 title denominator is not treated as unlocked capacity. Unknown pages are not assumed locked; visiting the actual Storage overview supplies the authoritative state.
- Still not live-server validated: current experiment packet sequences/acknowledgement rules and live gameplay frame rate. No Hypixel login or automatic live clicks were performed. Existing Pet / Equipment cached observations are unchanged.

---

# 0.9.11 Storage, Inventory Search and automation

- Target: Minecraft 26.1.2, Fabric Loader 0.19.5 / API 0.155.3+26.1.2, Java 25. Final JUnit suites: Cheat 281, Legit 210; no failures, errors or skipped tests. Existing config, HUD, font, ESP, discovery and scoreboard regressions remain included.
- Full muted native-client regressions: Cheat 281 checks with Noamm, 275 with Devonian, 287 with both; Legit 247 with Noamm and 227 without either. These exercise actual OpenGL rendering and native GUI input in isolated local worlds. Final JARs additionally pass the focused container suite after the profile-reconfirmation adjustment (Cheat 76, Legit 42); packaging compares every archive entry with the tested JAR.
- Storage checks cover current-menu slot mapping, pickup/return, native quick-craft across moved HUD slots, carried-stack rejection by the read-only equipment row, embedded fallback, profile separation and ItemStack codec persistence/reload. On world change the confirmed profile is invalidated while scoped page snapshots remain. Existing Pet / Equipment cache implementation is untouched.
- Noamm's storage screen replacement and overlay lookup are suppressed only while LUS owns a recognized storage screen. The compatibility fixture enables Noamm temporarily in memory and asserts that the feature setting remains enabled and is restored after the check. Both third-party rarity providers are tested independently, together, with hotbar settings, movement and scaling; no third-party mod is bundled.
- Inventory Search tests cover boolean precedence, parentheses/quotes, whitespace terms, case behavior, arithmetic/suffix parsing, invalid expressions/divide-by-zero, actual Ctrl+A/typing/Escape, item highlighting and the independently movable search component.
- Automation tests cover owned fishing signals, deduplication, reel/recast cancellation, sequence completeness and duplicate updates, repeated Chronomatron colors, all Serum 0–3 and maximum-XP stop targets, manual pause/recovery, reward rarity/identity/whitelist priorities, powerups, cover memory, timeout and no speculative match inference. Native synthetic menus verify board discovery, real ItemStack Lore and enchant levels, manual Superpairs start, memory-only behavior, and refusal of GUI AutoClicker in experiments. Input fixtures verify one click per scheduling window, no overdue burst, disabled state and focus-loss cancellation.
- Storage extraction averaged about 2.6–3.4 ms over 100 synthetic GUI extraction iterations in the recorded full runs. This includes item extraction and compatibility bridge work, excludes full GPU presentation, and is not a Hypixel FPS benchmark. Search compilation and extracted item text are cached; storage observation is event/tick driven, with no per-frame menu scan or added full-screen framebuffer.
- Source/attribution: NoammAddons CC0-1.0 `26f11d3b695aa11b4737bb8dc1f9b07241cd52a0`; OdinClient BSD-3-Clause `4df18c564c097ae630ef0eb2aa1f42837e62fdcf`; restored SkyDiao MIT adaptation `7a0776fb219f200852f15da0d6796b8ca574e02e`. Licenses are included in both artifacts. Superpairs itself is original LUS code, not an Odin port.
- **Not live-server validated:** storage page request/response behavior, current Hypixel experimental phase/progress updates, Superpairs cover/match/Instant Find update sequences, and automatic fishing/clicking on Hypixel. Synthetic menus and offline replays are not represented as manual live sessions. Unrecognized experiment states pause. Optional passive menu recording is available for real manual sampling, documented in `CONTAINER_FEATURES.md`.
- Only the two runtime JARs are release assets. The release body contains exactly the user's three supplied changelog lines. Source archives, hashes and diagnostic summaries remain local; source and licensing changes are in the repository.

---

# 0.9.10 movable HUD, Inventory HUD and targeted optimizations

- Final JUnit suites: Cheat 256 tests; Legit 203 tests. Zero failures, errors or skipped tests. Coverage includes component selection, independent/manual and automatic layout, opacity, themed experience bar, message offsets, equipment/pet identity separation, retained observations, HOTSPOT-only fishing, scan scheduling and notification layout caching.
- Final packaged-client runs: Cheat 216 checks with Devonian and NoammAddons; Legit 193 checks without either. The fixtures exercise actual GUI input, HUD movement, item rendering, equipment/pet snapshots, both settings layouts and languages, HOTSPOT markers, scoped ESP invalidation and notification cache refresh. Both fixture master volumes are set to zero before startup; the normal client's volume is unchanged.
- Final release JAR entries are identical to the JAR entries loaded by those fixtures. Removed automatic-fishing implementation classes, test harness classes and the wiki corpus are absent from both runtime JARs.
- Equipment and pet observations are retained for the current JVM across world changes, disconnects and account/profile/environment switches. Contexts remain isolated; actual server observations may update the selected pet or occupied equipment slots. This is not disk persistence across game restarts.
- Raster-only benchmark (300 measured samples after 100 warmup samples): static liquid with animated rim falls from 687.2 to 76.5 microseconds median; animated liquid falls from 672.8 to 522.9 microseconds median. Pixel equivalence is asserted. These timings exclude GPU upload and do not establish an in-game FPS improvement. The existing single HUD atlas remains in use.
- Crystal Hollows job creation, retries and dirty-chunk handling now share the scan tick budget. Section palette checks are cached and invalidated by chunk updates; existing source pattern fixtures still pass. Notification text layout is reused during animation, and unrelated settings no longer invalidate ESP matching.
- No Hypixel login, live-server acceptance test or multiplayer FPS benchmark was performed. The release description contains only the user's supplied changelog; detailed validation files are not uploaded as release assets.

---

# 0.9.9 shared visual modules and animated orb rims

- Cheat: 211 JUnit tests; Legit: 154. New cases cover independent date/server-ID filtering, footer-only IP replacement, unchanged unrelated components, defaults/config round trips, bilingual search, rim movement bounds, custom border colors and the existing 20 Hz cache limit.
- Existing packaged-client regression: Cheat 256 checks, Legit 102 checks. Separate new-feature fixtures pass 32 checks per edition, including Cheat with Devonian 1.34.9 and Legit without Devonian.
- Both UI layouts and both languages expose the new settings; actual pointer input toggles each module. An offline client scoreboard exercises the production sidebar Mixin and verifies that hidden header/IP strings disappear while its original server score entries remain unchanged.
- Native GPU fixture: first red frame stays red, 50% blending with a blue frame produces approximately (127,0,127); reset and resize discard history. In-world checks cover active rendering before the HUD, GUI pause/resume, zero strength, resource reload, disable and disconnect. Runtime screenshots were inspected.
- The reported HUD font-size bug was withdrawn by the user. No font-size behavior was changed; actual rendered glyph-pixel growth from 50% to 200% was confirmed both with and without Devonian.
- Rim drift reuses the existing cached raster and animation switch. No image-generation assets or extra draw calls were added. Motion Blur uses two full-resolution reusable color targets, one blend pass and a GPU copy per active frame; this is not a measured FPS/performance claim.
- Scoreboard recognition targets the supplied SkyBlock date/ID header and Hypixel address footer, not arbitrary scoreboard rows. The wiki Display disambiguation page (revision 817363, snapshot 2026-10-14) only links to the vanilla scoreboard; the concrete header format is based on the user's screenshot, not asserted as a Wiki specification.
- Tests launch with fixture master volume zero; normal client volume is untouched. No Hypixel login or live-server testing. Release notes contain only the user's two new-feature lines; the retracted font bug is omitted.

---

# 0.9.8 Cheat / Legit editions

- Cheat: 204 JUnit tests; Legit: 147 JUnit tests. No failures, errors or skipped tests. Tests specific to removed features are excluded from the Legit compilation; shared config, fonts, HUD, ESP and messaging tests remain.
- Edition regressions verify removed implementation classes, metadata/Mixin agreement, absent settings/search entries, old-config migration, retained display settings and forced depth checks after a runtime config mutation.
- Legit packaged client: 102 offline checks across Chinese/English and sidebar/dropdown layouts; real key registration, config import without rewriting Cheat settings, absence of the depth-free Custom ESP pipeline, retained fishing displays/corpse settings, a loaded-world ESP entity and disconnect cleanup. Reset is checked after the queued client-thread callback executes.
- Cheat packaged client: 254 native checks passed, including existing UI, notification, discovery, fishing and structure fixtures.
- Legit corpse and large-sea-creature visibility fixtures verify behind-camera and solid-wall rejection, first visible observation, local/network/toast deduplication, queued output cancellation on leaving view, resuming a cancelled output on reappearance, and covered GUI views. Native frustum and block-shape ray tests are used; this is not a GPU pixel-visibility query.
- All fixture launches mute the master volume before startup. No normal client options are modified; no Hypixel login or live coordinate broadcasts. This release does not claim live-server or official-rules validation. Devonian coexistence was tested in 0.9.7, not re-run for 0.9.8.
- Class/resource entries of the published JARs are compared with the tested runtime copies. Only updated attribution/documentation entries may differ.

---

# 0.9.7 paced coordinates, ESP batches and common-mob warning

- 200 JUnit tests pass with zero failures/errors/skips. Seven grouping regressions cover the two-second boundary, duplicate UUIDs, nearest valid target, independent filters, shared dispatch pacing, adding discoveries to a queued batch, invalid-member removal, per-output settings, world reset, multi-target silence, single-target exemption, and no replay of discoveries suppressed during silence. Existing command comparisons validate the appended five-letter suffix while local text remains suffix-free.
- The production runtime passes 254 native checks without Devonian and 254 with Devonian 1.34.9 (`work/native-v097-no-devonian.log`, `work/native-v097-devonian.log`). Both fixtures are muted before launch. The final build's 200-test results include one additional paired-output silence regression added after the no-Devonian launch; no production source changed between the two native runs.
- An offline ESP fixture supplies two different entities matching each of two filters. The local result is one localized count of 2 with the nearer entity's coordinates; the independently configured Party output is also one count of 2 and ends with exactly five lowercase letters in brackets. Test-only interception cancels sendCommand, so no server receives the test messages. The test advances the dispatch clock to exercise the collection window without sleeping the client thread. Existing stale-target cancellation and other-module coordinate checks still pass.
- Both UI styles contain the exact yellow warning 常见怪物慎用发送坐标！ beside Custom ESP coordinate output controls. Native assertions inspect the warning row, and screenshot 80 was visually inspected. There is no aggregation switch, per the user's final instruction.
- The shared outbound interval is 2 seconds. ESP groups collect for 2 seconds, then merge further discoveries into the same unsent filter batch. A published group of at least 2 starts a 15-second filter silence; suppressed new entities are marked consumed rather than queued. The selected batch may still finish its other enabled output. A single-target group does not start silence; the existing world-scoped entity deduplication still applies. Other modules retain individual target messages.
- No live Hypixel delivery, anti-duplicate acceptance guarantee, or FPS benchmark is claimed. Random suffixes are formatting only. The package verifies runtime entries against both tested JARs, excluding fixture classes and the wiki corpus. Existing game recognition rules and source licenses are unchanged.

Historical validation follows.

# 0.9.6 large sea creature and Mineshaft corpse coordinate outputs

- 193 JUnit tests pass with zero failures/errors/skips. New cases cover migration from configs without fishing/corpse output fields, preserved old enable/color values, default-off output and override settings, independent corpse category inheritance and saved overrides, fishing channels, and bilingual search routing.
- The production runtime passes 252 native checks without Devonian and 252 with Devonian 1.34.9 (`work/native-v096-no-devonian.log`, `work/native-v096-devonian.log`). The fixture master volume is set to zero before launch; normal client options are untouched. Packaging compares every production JAR entry to both tested runtime copies.
- Both UI styles expose working large-creature output controls, corpse module controls and category override controls. Tests click/save all three output settings, confirm child controls are hidden by default, and switch overrides off to restore inheritance while retaining saved child values. Screenshots 78 and 79 were inspected.
- Offline corpse fixtures use the existing helmet recognition: inherited Guild output and a CO-OP category override coexist, an opted-out type and a disabled type produce no coordinate messages, observed type names and integer positions match entities, repeat scans deduplicate, and disabling the module cancels pending output. Existing corpse observation-state and new-shaft clearing tests still pass.
- Offline large-creature fixtures use the existing mapped-label recognition: coordinates come from the living entity rather than the elevated label, highlighting may be off while alerts work, repeat scans deduplicate, and alert disabling or entity despawn cancels pending commands. No recognition thresholds, location restrictions, auto-fishing state-machine behavior or corpse status inference were changed.
- The test-only sendCommand mixin intercepts and cancels all outgoing commands. No Hypixel login, live message-delivery verification or FPS benchmark. Default new outputs are off, with Party as the default channel; the existing fishing master and large-creature alert toggle gate its coordinate output.
- Knowledge-source scope and snapshot were checked in the local corpus README/manifest (snapshot fetched 2026-10-13 UTC). Context pages read: [Sea Creatures, revision 822144](https://hypixelskyblock.minecraft.wiki/?oldid=822144) and [Frozen Corpses, revision 856747](https://hypixelskyblock.minecraft.wiki/?oldid=856747). These are reference context, not new detection rules or claims of current server protocol. Existing SkyDiao/Skyblocker attribution and licenses remain unchanged.

Historical validation follows.

# 0.9.5 module coordinate defaults and explicit child overrides

- 190 JUnit tests pass with zero failures/errors/skips. Added coverage checks default-off overrides, independent module values, child opt-out and opt-in, save/reload, retention of 0.9.4 child values without activating overrides, effective-setting changes while queued, channel changes, output cancellation, and bilingual search routing to visible controls.
- The production runtime passes 233 native checks without Devonian and 233 with Devonian 1.34.9 (`work/native-v095-no-devonian.log`, `work/native-v095-devonian.log`). Both isolated clients are muted before launch; normal client volume is unchanged. Production JAR entries are compared with both tested copies before packaging.
- Actual controls in both configured UI styles are clicked: module send/local/channel options, child override toggles, child send/local/channel options and saved structure values. Child controls are absent when override is off and are revealed when it is enabled. The existing detailed ESP rule editor retains its sidebar layout. Screenshots 74, 75 and 77 were inspected for the override row, module settings and removal of the local-only suffix. The first fixture attempt was corrected to scroll to the channel row after inserting the new override row; runtime code did not need a fix.
- Offline world integration verifies a structure inheriting local/Guild output, then independently using CO-OP with local output off; overlapping ESP filters exercise inherited local output alongside a Party override. Local-only messages do not call sendCommand. Test-only interception cancels outgoing commands, so no real server receives test messages. Existing deduplication, invalid-target cancellation, world clearing and notification checks still pass.
- New module outputs and override switches default off. Previously saved child values remain available but require enabling the child's override. Switching to inherited settings does not overwrite saved child values. Pending commands resolve current settings at dispatch rather than retaining a stale channel or output switch.
- No live Hypixel message delivery test or multiplayer FPS claim. Structure recognition and notification stacking are unchanged. Source/notice records remain in the package; fixture classes and the wiki corpus are excluded from the runtime.

Historical validation follows.

# 0.9.4 list contrast, per-target discovery coordinates and seven notifications

- 187 JUnit tests pass, zero failures/errors/skips. Added regressions cover old-config output defaults, independent per-filter/per-structure persistence, bilingual searches, all four channel commands, independent local/network deduplication, overlapping filters, paced delivery, stale/disabled/reset cancellation and notification limits 1 through 7 including the pinned ESP card.
- The production runtime passes 224 native checks without Devonian and 224 with Devonian 1.34.9 (`work/native-v094-no-devonian.log`, `work/native-v094-devonian.log`). Both isolated clients are muted before launch; normal client options remain untouched.
- Native UI checks click and save the coordinate settings from both configured UI styles (the existing detailed ESP rule editor uses its sidebar layout), verify independent structure settings, and verify the sidebar has no Done button. Category expand/scroll, search, dropdown drag/hitboxes, key capture, font and resource reload regressions remain covered. Screenshots 72, 74, 75 and 76 show category/row contrast, new settings and seven notifications. A fixture click was corrected to scroll the structure channel row into view before clicking; this was not a runtime change.
- An offline integrated world exercises actual HollowsScanner and CustomEsp discoveries: observed structure coordinates and rule names reach ChatComponent through the local path; local-only output never calls sendCommand. A test-only cancellable mixin intercepts all sendCommand calls, verifying Guild/Party channel selection without delivering commands to any server. Repeated scans deduplicate, overlapping filters remain independent, and an ESP target leaving range cancels its queued output.
- Notification cap 4/5 keeps the bottom two cards at base scale; cap 6/7 keeps the bottom three. The pinned ESP card counts toward this number. Existing whole-stack fitting still applies if the screen is too short. Defaults remain cap 3 and all coordinate output switches off; existing toggle/message lifetimes are unchanged.
- No live Hypixel connection or message acceptance verification. This release does not change structure recognition rules or imply access to unloaded data. Final packaging compares production JAR entries with both tested runtime copies and excludes the test harness and wiki corpus.

Historical validation follows.

# 0.9.3 experience dividers and shared categories

- 181 existing JUnit tests pass; the build targets Minecraft 26.1.2 / Fabric / Java 25.
- Experience artwork restores the original nine segments using eight one-pixel dividers over both filled and empty regions. The existing fixed texture cache and upload limit remain unchanged. Offline raster preview and the native client screenshot were inspected; existing custom-colour and hide-experience tests pass.
- Both UIs share Dungeon / SkyBlock / Visual / Client in that order; Chinese labels are 地牢 / 综合 / 显示 / 客户端. Sidebar features are indented, groups expand/collapse over 160 ms, and collapsed/clipped items cannot be clicked. A wheel-scrollable sidebar handles large fonts; the scroll indicator is drawn outside the content clip. Navigation preserves group choices without replaying the screen entrance animation.
- Initial UI runs passed 168 checks without and with Devonian. After correcting the scroll-indicator clip, the final packaged runtime passed 169 native UI checks with Devonian 1.34.9 (`work/native-v093-ui-final.log`). Final checks cover category order, translations, collapse/expand, noninteractive hidden buttons, stationary page navigation, and reaching/clicking the last feature at large font size. Screenshots 71–73 were inspected. The complete no-Devonian run predates only the scroll-indicator clip correction; it is not labelled a final-runtime run.
- Test fixtures were muted before launch. No live server was connected; this release changes UI/artwork only. The package script compares every production JAR entry to the final tested runtime. Historical live-game limitations remain unchanged.

Historical validation follows.

# 0.9.2 notification width, ESP distance, scan scheduling and Leap targets

- 181 JUnit tests pass, zero failures/errors/skips. New regressions cover immediate removal of stale ESP counts without restarting the five-second grace, old-config 40-block defaults, exact distance boundary, saved distances, bilingual search, unchanged advanced predicates, all five observed Leap class abbreviations and unknown/reset behaviour.
- Scanner tests enable all 11 source targets with only one loaded chunk, discover both an upper-layer structure and Grotto, bound actual block reads by skipping empty sections, recheck completed chunks after late updates, retry loaded chunks after waiting, cancel disabled work, and keep advancing while block updates arrive every tick. Existing source-pattern, region/parity, neighbour-unloaded and world reset cases remain covered.
- Production runtime passes 196 native checks without Devonian and 196 with Devonian 1.34.9. Logs: `work/native-v092-no-devonian.log`, `work/native-v092-devonian.log`. Test clients are muted before launch; normal options remain untouched.
- Native fixture completes an empty Grotto scan, calls the production ClientPacketListener block-update handler with a synthetic packet, then finds/counts the newly delivered sample. Three magenta panes and one full magenta glass block count as 4; a different-colour pane is excluded. Coverage is checked at a completed counting pass, rather than assuming a fixed tick falls between periodic refreshes.
- Actual client entities move from 5 blocks to beyond 40: both overlapping filter counts disappear on the next scheduled ESP scan; the empty card remains for five seconds then exits. Width checks and screenshots verify independently compact short cards and wrapped long cards. Both UI styles expose a working distance slider that saves; dropdown has a Dungeon panel containing only Quick Leap, and existing non-Leap categories retain their members.
- UI captions are inspected from `45-complete-english-labels.png` and `69-persistent-esp-counts.png`. Categories wrap when the screen cannot fit their full labels. Existing drag, hitbox, animation, resource reload and inline binding regressions remain covered.
- Leap native validation passes 29 checks (`work/native-v092-leap.log`), including actual keyboard and mouse mixins, observed Mage target text, no automatic target notification, and no duplicate notification on repeated presses. A game-mode spy intercepts fixture item uses/container clicks; no Hypixel connection or real teleport is performed. The notification records the requested click target, not server acknowledgement of a successful teleport.
- Live Hypixel structure availability, actual Leap completion and multiplayer performance remain unverified. The fixes address reproduced scheduling/update failures; a source heuristic still cannot reveal unloaded chunks or guarantee every real structure is found. Source predicates, fixed SkyDiao commit and licenses are unchanged.

Historical validation follows.

# 0.9.1 notification lifetimes, pinned ESP counts and Grotto glass counts

- 175 JUnit tests pass, zero failures/errors/skips. Added coverage for ordinary 10-second versus toggle 2-second lifetimes, custom durations, 1–3 card limits, pinned identity/order, five-second empty grace and recovery, config migration/clamping/persistence, bilingual search, overlapping ESP rule counts without changing style priority, radius-64 boundaries, changes on refresh, missing chunks and clearing.
- Final production runtime passes 186 native checks in each isolated Minecraft 26.1.2 client, without and with Devonian 1.34.9 (`work/native-v091-no-devonian.log`, `work/native-v091-devonian.log`). Both fixture directories are muted before launch; normal options are untouched. The package script requires both success markers and compares the runtime JAR entries to both tested copies.
- Native controls are clicked in both UI styles: duration changes in whole seconds, maximum count changes and saves; sidebar navigation is immediately opaque, stationary and interactive. Existing opening/closing and dropdown floating-window animations, drag, search, binding and resource-reload regressions remain covered.
- Offline ESP fixtures create two actual client entities matching two filters. Each group reports two, the persistent card retains identity, two ordinary cards sit above it, long mixed-language text wraps, a module-specific 13-second message survives beyond ten seconds, and the persistent card exits after the empty grace. Screenshots include the native notification stack and both settings styles.
- Offline Grotto fixture: three MAGENTA_STAINED_GLASS_PANE blocks plus one MAGENTA_STAINED_GLASS block report 4; a PINK_STAINED_GLASS_PANE is excluded. The marker states the 64-block scope and actual coverage state. The sample is placed at the first source search Y slice to test the adapter without waiting for the entire source search range; pure pattern tests retain range coverage. World labels scale with distance to keep the count readable. The source detection rule itself is unchanged.
- Intermediate fixture failures exposed incorrect test widget lookup/slider interaction, an insufficient fixed scan iteration allowance, and an assumption that nearby chunks must be unloaded. Those fixtures were corrected to inspect floating lists, click actual sliders, use a first-slice sample and accept the observed coverage state. Earlier pane-only verification was superseded by the user's request to count full glass too; both final runs use the revised predicate.
- This is local code, fixture and rendering verification. No Hypixel login, live Grotto equivalence claim, whole-structure boundary claim or FPS benchmark. Statistics cover only observed client data. A full normal-client installation is recorded separately in `output/lus-0.9.1/installation.json` if replacement succeeds.

Historical verification follows.

# 0.9.0 targeted SkyDiao fishing, Hollows and corpse port

- `gradlew.bat build --offline`: 166 JUnit tests pass, zero failures/errors/skips. The 16 added tests cover old-config migration and persistence, default-off masters, bilingual keys/search, own-hook bite discrimination and deduplication, reel/recast timing, GUI pause/manual restart, stalls and bounded retries, all 11 source structure fixtures, negative/unloaded neighbours, offsets and region/parity constraints, chunk scan cancellation/deduplication, four helmet IDs, corpse observation states and session invalidation.
- The production JAR passed 166 native checks in each isolated Minecraft 26.1.2 client: without Devonian and with Devonian 1.34.9. Logs: `work/native-v090-no-devonian.log` and `work/native-v090-devonian.log`. Both ended with `LUS_PIXEL_SMOKE_COMPLETE checks=166` and `BUILD SUCCESSFUL`. The test directory master volume was set to 0 before launch; its lost-focus pause was disabled to let the offline fixture finish when backgrounded. Normal client settings were not changed.
- Native checks cover all three new feature pages in Chinese/English and sidebar/dropdown layouts, actual controls and inline key capture, saved settings, independent highlight toggles and the existing UI/HUD/ESP/font regression suite. Captures include all 12 new page combinations.
- Offline world fixtures exercise the production adapters and renderer: four armor stands with the four source helmet IDs, despawn versus last-observed state, shaft reset, HOTSPOT plus an associated Frog/Jumper/large-creature label, independently switched displays and merged duplicate entity labels, and a loaded barrier sample producing a Lost Precursor City coordinate waypoint. Custom ESP is off during these waypoint tests. New-lobby clearing and a location event received before ClientLevel replacement are checked. Captures 65–67 show the resulting native world markers; fixtures are synthetic, not live server evidence.
- Targeted source provenance is checked against the fixed commit's Git blob hashes: 13/13 files match. The package script compares all runtime entries with the JARs tested in both environments, allowing only source/notice documentation differences. Test harnesses, wiki data and unrelated source-project components are excluded from the runtime JAR.
- Not verified: Hypixel live bite/armor-stand signal delivery, server reel/recast latency, actual water/lava/ground-carrier edge cases, mythical-fish servers, full real-world structure coverage, corpse loot state, or FPS impact. Pure tests validate timing/cancellation logic; offline native fixtures validate integration and rendering. Neither establishes live-server equivalence. No Hypixel connection or normal-client installation was performed.

Historical verification follows.

# 0.8.10 measured dropdown labels and UI transitions

- 150 JUnit tests pass, zero failures/errors/skips. Added deterministic motion tests for entrance/exit endpoints, monotonic fade/rise, closing during entry without discontinuity, idempotent closing, and nested opacity restoration.
- Packaged JAR passed 88 native UI checks in each isolated Minecraft 26.1.2 client, without and with Devonian 1.34.9 (`work/native-v0810-no-devonian.log`, `work/native-v0810-devonian.log`). Both clients were muted before startup.
- Native tests measure all English feature labels against allocated category widths, verify non-overlapping placement, narrow-viewport ellipsis and full-name tooltip scheduling, and the Chinese name 更好的血条. Screenshots cover normal English, narrow English and Chinese categories.
- Native timing tests open/close dropdown windows and both ClickGUI styles, verify the screen/window remains during its exit then disappears, and confirm opacity is restored outside the UI scope. Native text, both gradient endpoints and all rounded atlas slices receive alpha exactly once. Screenshots capture intermediate entrance/exit frames; these are static samples, not an FPS benchmark.
- Existing static NanoVG cache, floating-window drag/scroll, border/gap, per-rule ESP mode, keybinding and resource-reload tests also pass. The frame cache resumes normal reuse after transitions. No extra animation library or render target is used.
- The Devonian test retains the previously observed OpenGL cleanup warning after completion and stopping. Final runtime entries are matched to both tested JARs; documentation-only differences are allowed. No Hypixel session was used.

Historical verification follows.

# 0.8.9 Better Health Bar geometry and per-rule ESP modes

- 146 JUnit tests pass, zero failures/errors/skips. New coverage includes layout defaults/persistence/bounds, 0/39/80 pixel gaps at three viewport widths and three scales, direct/cached pixel equality, text alignment, invariant outer silhouette at different border widths, independent border colors and immediate cache invalidation.
- Mixed simple/advanced ESP rules are matched together; inactive names and conditions survive mode changes. Migration tests cover legacy configs without a mode, both old global modes, explicit per-rule overrides, save/reload and the absence of a serialized global mode. Search routes Simple setup to individual filters and retains the previous orb feature name as an alias.
- Packaged JAR passed 67 native UI assertions in each isolated client, with and without Devonian 1.34.9. New checks click the gap/width sliders and border palette, save/reload values, restore the theme color, verify no global ESP simple switch, switch a rule without changing its neighbor, and check the names/blocks controls and mixed-mode persistence. Existing drag/scroll/keybinding/reload checks remain passing.
- Inspected screenshots of zero gap with an eight-pixel custom border, maximum gap with automatic viewport fitting, and per-rule simple/advanced pages. Fixture resources and hotbar are illustrative; no Hypixel or FPS benchmark is claimed. The native clients were muted before launch.
- A 640x128 RGBA cache (320 KiB) accommodates the largest gap/scale; the 20 Hz cap and one artwork draw remain. Final packaged runtime entries are compared with both tested JARs, allowing documentation differences only. The Devonian client retains its previously observed OpenGL cleanup error after the success marker and stopping; the no-Devonian run has no such shutdown error.

Historical verification follows.

# 0.8.8 floating-window coordinates and ClickGUI-matched orbs

- `gradlew.bat build --offline`: 139 JUnit tests passed, zero failures/errors/skips. Updated the former connector requirement to assert a transparent gap at 65%, 100% and 125% scale. Added theme-cache invalidation, preservation of independent liquid colors, inherited opacity, and a fully transparent hotbar region when Experience is disabled.
- Packaged runtime tested in isolated Minecraft 26.1.2 / Fabric clients both without and with Devonian 1.34.9. Each passed 55 native UI checks (`work/native-v088-no-devonian.log` and `work/native-v088-devonian.log`). Both clients were muted before startup.
- New drag checks compare all entry coordinates and child-widget hitboxes before/after movement on both axes, including a scrolled window. They verify unchanged scroll offset and entry identities, position stability after rendering and an actual toggle click at its new coordinates. Existing resize, wheel, scrollbar, multiwindow, search, inline-binding and resource-reload checks also pass.
- Inspected native screenshots of the dragged and scrolled windows and the new thin circular frames/liquid. Four styles retain stable config IDs and now use ClickGUI colors. Restored liquid veining and spherical lighting are cached at the existing 20 Hz cap; no per-game-frame pixel draw loop was added. The demo hotbar and resource values are illustrative; no Hypixel session or FPS benchmark was performed.
- The Devonian fixture again logged OpenGL texture cleanup errors after the success marker and `Stopping!`, matching the prior release's shutdown behavior. The no-Devonian fixture exited without that error.
- Final runtime entries are compared with both tested JARs, permitting only artwork/license documentation differences. Superseded selected-frame PNGs, test harnesses and the wiki corpus are excluded from the runtime JAR.

Historical verification follows.

# 0.8.7 matte dropdown, inline bindings, notifications and four frames

- `gradlew.bat build --offline`: 137 JUnit tests passed, zero failures/errors/skips. Added NOAMM/DROPDOWN migration, bilingual language search ownership and independent named notification payloads. Existing tests cover configuration, four liquid palettes, independent resources, bottom alignment, hotbar connections, XP hiding and the cache update cap.
- Packaged runtime JAR tested in an isolated Minecraft 26.1.2 / Fabric client with Devonian 1.34.9: 44 native UI checks; marker `LUS_PIXEL_SMOKE_UI_COMPLETE checks=44` in `work/native-v087-matte-final.log`. Verified two-style cycling, language merged into ClickGUI, category toggles/folding, independent windows, dragging, resizing, wheel scrolling and scrollbar dragging to the bottom, bilingual search navigation, palette editing and font selector.
- Inline binding checks exercise keyboard G, native options.txt persistence, Esc cancellation, mouse side button 4 and Delete unbinding, without leaving LUS. HUD, Leap and screen-option toggles each produce exactly one named notification. Mixed notifications and the waiting-for-key state were visually inspected.
- GUI scales 2/3, increased layout metrics, native fallback and resource reload were exercised. Stationary window layers reuse the NanoVG framebuffer. New geometry uses native atlas draws; no new runtime library or per-frame texture upload.
- Final native screenshots show all four new A/B/C/D frames, scale extremes, custom colors, single-orb modes, matte windows, continuous scrollbar and notifications. The test hotbar is illustrative and resources are demo values; no Hypixel session or in-game FPS benchmark is claimed.
- A prior intermediate run intermittently failed a search fixture assertion. The final fixture addresses the screen's search field directly; final checks pass. The selected glass mockup and its reflection were superseded by the user's request to restore the original dropdown appearance.
- The isolated Devonian client logs OpenGL texture cleanup errors only after its successful completion and `Stopping!` during shutdown; no UI rendering exception or failed assertion occurred in the final run. This records the observed compatibility limit rather than hiding it.
- Final packaged runtime also passed 44 native UI checks without Devonian (`work/native-v087-final-no-devonian.log`), including resource reload. The silent fixture task was then compiled and executed; its options file contains exactly `soundCategory_master:0.0`. No additional client launch was needed for this test-only setting.
- Source artwork originals and exact built-in imagegen prompts are retained. Runtime names preserve old config IDs; internal PINK/SILVER_LACE now correspond to the selected C/D artwork.

Historical verification follows.

# 0.8.6 selected-C artwork, presets and ClickGUI

- `gradlew.bat build --offline`: 134 JUnit tests pass, zero failures/errors/skips. Includes independent Leap class presets and persistence, old-config migration, simple ESP vs condition blocks, bilingual search, ClickGUI colors, resource colors, transparent chain openings, narrow viewport alignment and the 20 Hz cache limit.
- Production JAR launched in an isolated Minecraft 26.1.2 / Fabric 0.19.5 client. `gradlew.bat build -I tools/pixel-hud-smoke/smoke.init.gradle runClient -PuiOnly --offline -x downloadAssets` passed 31 native UI assertions; marker `LUS_PIXEL_SMOKE_UI_COMPLETE checks=31`. It tests dropdown collapse/search/theme editing, class switching, simple/advanced ESP gates, Noamm toggles and independent floating windows (drag, resize, close, search), and settings persistence.
- Reviewed native screenshots of selected-C stone/iron/chain art, all four themes, narrow/large and small/static HUD, custom colors and GUI layouts. The HUD is drawn by the production renderer over an illustrative hotbar with demo values. Screenshots 13-15 from an earlier full gameplay run are excluded from this release's evidence.
- A preceding full fixture run timed out waiting for a new local world. The final focused UI run completed; it does not repeat the unchanged in-world shortcut suite and does not claim Hypixel testing or game FPS results.
- Originals are copied into the project; runtime samples four 126 x 84 sprites and composes a 512 x 128 RGBA HUD cache (256 KiB), using native GUI pixels and hard alpha. The annulus is compressed from 14 to 7 logical pixels; the selected chain and mounting clasp replace the rejected straight support.
- Packaged classes, shaders, language files and artwork are compared against the tested JAR; final documentation changes do not alter tested runtime entries. Test fixtures, corpus pages and build output are excluded from the runtime JAR.

Historical verification follows.

# 0.8.5 像素资源球与 ESP 快捷键通知

- `gradlew.bat build --offline`：127 项 JUnit 测试通过，0 失败、0 错误、0 跳过。
- HUD 回归覆盖四种风格的颜色/调色、生命球/魔力球/Overflow Mana/Vitality/Experience 独立开关、透明外缘、主体贴底、视口适配、缓存与 20 Hz 更新上限。
- 纹理缓存改为 832×256（0.8125 MiB），低于旧版 2304×512（4.5 MiB）。断言球体外没有残留侧边雕塑；旧 sculpted PNG 从运行资源移除。
- 新增通知测试：2 秒寿命、120 ms 淡入/150 ms 淡出、出现和离开均上移、新消息使旧消息平滑上移缩小、动画中再次插入不中断跳跃、队列上限、清理及中英快捷键搜索。
- 正式 JAR 在隔离 Minecraft 26.1.2 / Fabric 客户端和 Devonian 1.34.9 一起加载。原生夹具完成 19 项断言，通过标志 `LUS_PIXEL_SMOKE_COMPLETE checks=19`。
- 实际 KeyboardHandler / MouseHandler mixin 验证：默认未绑定、键盘切换、GLFW repeat/release 不重复切换、下一次 press 切回、鼠标侧键、聊天与菜单不误触发、原版 options.txt 保存绑定、LUS 状态立即保存和清除旧扫描目标。
- 实际设置控件验证：点击开关弹出中文通知、快捷键行显示绑定并打开原版按键页；中英通知、三条/四条堆叠、加大行距、游戏内通知、自动到期和断线清理。
- 15 张原生截图：四套风格、GUI 缩放 2/3、资源球 65%/100%/125%（小视口自动适配）、自定义颜色、仅 Mana/仅 Health、关闭 Experience、设置/按键页以及通知堆叠。已目视检查主要场景。
- 测试仅使用本地离线世界，资源球为演示数据；没有登录 Hypixel，没有进行 FPS 测量。通知大行距截图只检查布局度量，不替代 0.8.3 的全局字形缩放验证。
- 可复跑夹具位于 `tools/pixel-hud-smoke/`，不打包进运行 JAR。发布前对比被测包与最终包的代码和运行资源一致；只允许来源说明文本变化。

以下为历史记录：

# 0.8.4 手动快捷 Leap

- `gradlew.bat test build --offline` 成功，122 项 JUnit 测试通过（新增 15 项），0 失败、0 错误、0 跳过。
- 新测试覆盖 F7/M7 区域和优先级、边界及重叠区域、S1–S4、S5 不匹配、其他楼层 Boss 排除、开门者/Blood 选项、Predev/PY 阶段、Melody 队友筛选、完整用户名、职业重名与死亡队友、旧配置迁移/保存、双语搜索。
- 隔离 Minecraft 26.1.2 / Fabric 客户端实际加载构建后的 JAR；`tools/leap-smoke` 完成 26 项断言，日志标志 `LUS_LEAP_SMOKE_COMPLETE checks=26`。
- 实际 KeyboardHandler / MouseHandler mixin 输入验证：菜单外按键不使用物品、不排队；无关容器不受影响；阶段聊天和 tick 不触发；已有菜单内精确选中 Ann 而非 Anna；按住和重复按键不连点；未加载头像时不补点，重新按键可选中；重复目标和鼠标携带物品时拒绝点击；鼠标侧键绑定有效。
- 手持 Leap 左键和快捷键可打开菜单，待头像到达只点一次；关闭菜单、切换菜单内模式、超时和世界重置取消等待；关闭总开关后不选人。
- 夹具使用本地单人世界和拦截交互的 game-mode spy：验证调用参数与时序，未连接 Hypixel，不能证明服务器实际接受传送或当前线上 TAB/侧栏格式完全一致。未验证替换 Leap 界面的第三方模组。
- 原生中英设置页已截图目视检查。离线启动跳过资源下载；缺少资源索引、声音/窗口图标和开发账号 Realms 警告不影响本次断言。夹具不打包进运行 JAR。
- 最终 JAR 的类文件与通过原生测试的 JAR 逐项比较；测试后仅更新来源说明、使用文档和模组描述。

以下为前版记录：

# 0.8.3 英文属性名与中英文字号

- 107 项 JUnit 测试通过，0 失败、0 错误、0 跳过。覆盖旧配置升级为 100%、中英字号保存/恢复、50%–200% 范围和 1% 精度、组合音标/Emoji/其他脚本、英文属性名及中文搜索别名。
- 正式运行 JAR 在隔离 Minecraft 26.1.2 / Fabric 客户端分别测试：不安装 Devonian，以及安装 Devonian 1.34.9（含 Kotlin/Hypixel Mod API 依赖）。两次均完成 90 步流程，日志标志分别为 `LUS_V083_COMPLETE devonian=false/true`。
- 检查实际烘焙字形的宽度和像素边界、中英混排测量、GUI 字形边界及世界文字接口输出的顶点高度；检查 50%、100%、150%、200%、中文 200%/英文 50%、中文 50%/英文 200%，以及 151%/73% 的非整档组合。
- 实际控件验证：中文/英文字号滑块、方向键精确 1% 步长、应用前保持旧字号、一次应用并保存、恢复 100% 后再应用。无效字体保留上一组已应用的字号、字体与排版缓存。
- 验证留空使用默认字体时仍可缩放，配置重读、强制 Unicode、资源包重载、GUI 缩放后仍保持字号；每组字号下 1,000 次查询复用同一排版和兼容字形对象。
- 在隔离单人世界检查各档字号的聊天换行、行高、真实链接点击及建议文字插入、输入框点击定位、选择区域、滚动边界和原版多行钻石剑提示。链接测试按换行后实际字形的位置点击。
- 目视检查 LUS 200% 列表、中文别名搜索、小窗口、字体选择器、混排示例、聊天选择区、物品提示以及全局 200% 与资源球单项字号叠加。每个环境保存 26 张原生截图，共 52 张。
- 截图和日志位于交付目录 `lus-screens-v0.8.3/native-client/standalone/` 与 `devonian/`；可重跑夹具位于 `tools/font-size-smoke/`，不进入运行 JAR。运行包检查内嵌库、许可证、版本、翻译和测试类排除；源码包附对应依赖源码。
- 未连接 Hypixel，未测量 FPS。字体缓存复用检查不能代表游戏帧率。自动行距适配覆盖聊天、物品提示与 LUS 列表；其他固定布局（含原版教程提示、第三方自有控件）在极大字号下仍可能截断。

以下为前版记录：

# 0.8.2 资源球文字设置

- 新增防御值和折算减伤两个独立显示开关；默认均开启，并随生命球隐藏。
- 新增 11 项独立字号：防御、减伤、当前血量、血量上限、护盾、当前魔力、魔力上限、溢出魔力、当前 Vitality、Vitality 上限、等级。范围 50%–200%，旧配置使用 100%。
- 防御和减伤使用实际游戏字体测量并保持同一行居中；放大数值时调整上下行间距，等级保持在菱形中间。长数值受所在区域宽度限制。
- 101 项 JUnit 测试通过；新增覆盖配置升级/保存、两个显示开关组合、独立字号、四种风格下的文字行距和等级中心、双语搜索以及字号改变不使贴图缓存失效。
- 正式 0.8.2 JAR 与 Devonian 1.34.9 在隔离 Minecraft 26.1.2 客户端中验证：点击防御/减伤开关、点击真实血量/等级字号滑块、保存重载、中英搜索、缩小设置窗口均通过。
- 检查原生 HUD 的默认字号、混合字号、只显示减伤、全部隐藏和 200% 大字号截图；日志通过标志 LUS_HUD_TEXT_SMOKE_COMPLETE。
- 新设置只改变原生文字绘制，不触发资源球贴图重绘；未连接 Hypixel，未测量游戏帧率。截图与日志位于 lus-screens-v0.8.2/native-client/hud-text/。

以下为前版记录：

# 0.8.1 字体兼容性修复

- 原因：Devonian 1.34.9 的 GuiTextRenderState 包装方法直接调用 Font.prepareText，绕过排版入口；StandardFontSet 原先只遍历原始字体列表，忽略中文/英文优先字体。
- 修复：兼容字形缓存同样使用 SplitCollection 的脚本选择，优先烘焙用户字体；缺字继续回退。没有改变字体测量和全局 Mixin 优先级。
- 使用实际安装的 Devonian 1.34.9、Fabric Language Kotlin 1.13.12、Hypixel Mod API 1.0.2 与正式 LUS JAR 在隔离实例中验证。
- 0.8.0 复现：排版报告 STKaiti，但原版兼容路径的 W 仍为 Minecraft 位图，实际图集/UV/尺寸均不相符（font-compat-baseline.log）。
- 0.8.1 通过：宋体/华文楷体、华文楷体/Consolas；中文、英文、数字的实际纹理坐标和字形尺寸与所选字体相同。
- 同时覆盖 default/uniform、即时切换、保存后重读、资源包重载、强制 Unicode、符号回退、恢复默认及 1000 次缓存命中。
- 截图检查设置界面、混排示例及原生提示框；本轮未连接 Hypixel。96 项 JUnit 测试通过。
- 可重跑的原生回归夹具位于 tools/font-compat-smoke/，不打入运行 JAR。日志通过标志 LUS_FONT_COMPAT_COMPLETE。

以下为前版记录：

# 0.8.0 圆角界面与独立字体引擎

- Minecraft 26.1.2 / Fabric，Java 25；96 项 JUnit 测试，0 失败、0 错误、0 跳过。
- 字体测试实例没有安装 Modern UI 或 ForgeConfigAPIPort；全部文字由 LUS 内置移植引擎渲染。
- 真实控件验证中文 HarmonyOS Sans SC + 英文 Segoe UI，各自命中字形；无效字体保留原配置。
- 字体搜索、应用、恢复默认、保存、资源包重载、原版选项界面通过。
- 隔离单人世界验证聊天输入/草稿、中文和英文混排、原版钻石剑提示、强制 Unicode。
  同一文字 1,000 次查询复用同一排版对象。源码保留排版缓存淘汰和字形图集复用。
- 界面验证圆角、分组开关、搜索、条件 20 像素缩进、与/或/非容器折叠、拖放、独立条件、
  调色盘应用/取消/非法 HEX、中文/英文和小窗口缩放；NanoVG 默认启用，没有用户开关。
- 静态界面抽样区间复用纹理 117 帧，矢量重绘 0 次（embedded-ui-smoke.log）。
- 正式发布 JAR 单独放入测试 mods，移除开发字体库/类目录后启动成功；嵌套依赖完整。
  正式 JAR 再次通过字体选择、混排、重载和原版界面测试（packaged-font-smoke.log）。
- 原有服务器关闭/打开包处理、真实容器关闭、鼠标恢复、单人暂停菜单、服务器滚动与
  本机 IPv4 环回 MOTD 预览回归通过。测试未连接 Hypixel 或使用用户账号。
- 交付截图来自真实 Minecraft 测试客户端，见 lus-screens-v0.8.0/；日志完整保留。
- 运行包不含临时测试模组、测试世界、Modern UI 模组 JAR 或用户字体文件。
- 新版必须停用独立 Modern UI 模组，避免两套字体 Mixin；安装脚本保留 .jar.disabled 备份。
- 未测全部第三方模组、自绘字体引擎或 VulkanMod；只验证 OpenGL。没有据缓存测试推导 FPS。

以下为前版记录：

# 0.7.0 界面增强验证

- 目标 Minecraft 26.1.2，Fabric；Java 25、Gradle 9.7.1、Loom 1.18.4。
- 92 项 JUnit 测试通过，包含鼠标记忆单次恢复、到期边界、不限时与尺寸变更、清理、旧配置兼容、保存和双语搜索。
- 独立原生客户端成功加载所有新 Mixin，实际点击五个开关、搜索服务器选项，验证刷新后滚动位置保持。
- 使用本机环回状态服务器验证直接连接预览收到 MOTD；清空地址清除预览。未使用公网服务器或用户账号。
- 在隔离的单人测试世界调用实际客户端网络处理器：关闭消息保留 LUS 与聊天草稿，同时清理容器状态；打开容器消息恢复受保护界面并正常关闭新容器；关闭保护后可正常打开容器；真实容器仍可被服务器关闭。
- 实际 MouseHandler.releaseMouse 路径恢复指定坐标；断线清空鼠标记忆。单人暂停菜单不显示多人列表入口。
- 日志标志 `LUS_SCREENS_SMOKE_COMPLETE`，截图在交付目录 `lus-screens-v0.7.0/native-client/`；正式包不含临时测试模组或测试世界。
- 未连接 Hypixel，未实测从一个公网多人服务器切换到另一个服务器。状态预览测试服务器故意使用不匹配协议，截图中的版本红叉属于测试数据。
- 保留原有 HUD／ESP 实现；没有修改字体配置。

以下为前版记录：

# 0.6.1 验证记录

- 显示名称按原顺序改为“风格1 / 风格2 / 风格3 / 风格4”；英文为 Style 1–4；配置中的稳定标识保持兼容。
- 新增生命球、魔力球、溢出魔力、vitality 和经验／等级条开关。
- 新增五种液体颜色和经验条颜色，复用 HSV 调色盘；应用、取消和保存语义与 ESP 一致。
- 关闭 vitality 后魔力使用整球，关闭 overflow 后重算液面占比；隐藏资源球同时隐藏对应装饰及文字。
- 关闭经验条同时隐藏等级菱形和等级数字；选项/颜色变化立即刷新缓存。
- 材质调色仅在颜色改变时执行并缓存，不在每帧重复生成材质。
- `gradlew.bat clean build`；85 项 JUnit 测试通过，0 失败、0 错误、0 跳过。
- 新测试覆盖旧配置默认值、新配置持久化、两球独立隐藏、各主题全宽魔力、全部五种液体调色、
  框架颜色保持、静态缓存刷新、文字隐藏/居中、经验条与等级隐藏、经验颜色、编号名称和双语搜索。
- 独立 Minecraft 客户端通过实际控件点击验证：资源球开关、overflow/vitality 开关、搜索、
  HUD 调色盘应用与取消、配置重读、经验条开关/调色，以及 ESP 调色盘回归。
- 原生渲染截图保存在 `lus-hud-v0.6.1/native-client/`：自定义颜色、整球魔力、单独生命/魔力、
  两球关闭、五种颜色、经验条关闭和经验条调色。使用演示数据，没有连接 Hypixel。
- 本轮不改字体。PERFORMANCE.txt 是 0.6.0 的历史 CPU 基准，本轮不据此声称新的实机帧率。

## 历史验证

# 0.6.0 验证记录

目标：Minecraft 26.1.2 / Fabric Loader 0.19.5 / Fabric API 0.155.3+26.1.2。
本轮构建环境：Eclipse Temurin JDK 25.0.4、Gradle 9.7.1、Fabric Loom 1.18.4。

- 四套 HUD：暗黑雕塑、Minecraft 石质守卫、玫瑰金天使、银灰蕾丝。
- 五张 1536×1024 透明源图，运行时使用 4 倍细节缓存；纹理为 2304×512。
- 每帧美术层一次纹理提交，动画最多 20 Hz 重建/上传，静态且数据不变时跳过。
- 贴底定位按主题修正，小视口自动缩放，原版快捷栏位置保留。
- 75 项 JUnit 测试通过：0 失败、0 错误、0 跳过；四种主题均执行缓存/视口一致性、颜色含义与更新上限检查。
- 正式构建使用 `gradlew.bat clean build`；检查运行 JAR 无临时 smoke 测试类。
- 独立 Minecraft 26.1.2 客户端实际运行：四套主题、GUI 缩放 2/3、资源球大小 0.65/1/1.25、
  小窗口适配、静态模式、隐藏数字、纹理释放和重新创建。客户端正常自动退出。
- 原生截图位于交付目录 `lus-hud-v0.6.0/native-client/`。
  这些截图调用正式 OrbRenderer，使用演示数据与示意快捷栏；没有连接 Hypixel。
- 最终 CPU 基准每次重建中位数：暗黑 2.585 ms、原版 2.775 ms、粉色 2.887 ms、银灰蕾丝 2.757 ms。
  100,000 次静态检查全部跳过；模拟 300 帧/秒时只重建 20 次。详情见 PERFORMANCE.txt。
- CPU 基准不含驱动上传、GPU 消耗或完整世界渲染，不能推导实际 Hypixel 帧率。
  高清纹理每次完整上传约 4.5 MiB。没有重新引入逐像素 GUI 绘制。
- 没有改动用户字体设置或安装字体模组。

## 历史验证记录

### 0.5.1 验证记录

目标版本和构建环境同 0.5.0。

本轮取消默认“与”根组：新筛选条件为空，名字/距离条件可独立作为完整表达式。
添加逻辑组需用户明确选择；支持根积木删除、取反，以及移除单子项的外层与/或组。
空配置、旧独立条件和已有组合条件保持兼容。未改变字体或安装字体模组。

- `gradlew.bat build` 通过；74 项 JUnit 测试，0 失败、0 错误、0 跳过。
- 新增空工作区创建各种单项条件、显式组合保留原条件、空/独立条件保存和重读匹配验证。
- 独立客户端原生界面交互测试：空白初始状态、点击创建名字并填写、重开不套组、
  显式添加 AND、解除分组、删除根积木、拖入独立距离并填写、根条件取反/取消取反、空条件设置页。
- 未登录 Hypixel；世界渲染和字体由本轮范围之外的工作负责。

## 前版验证记录

### 0.5.0

目标：Minecraft 26.1.2 / Fabric Loader 0.19.5 / Fabric API 0.155.3+26.1.2。
构建：Microsoft OpenJDK 25.0.3、Gradle 9.7.1、Fabric Loom 1.18.4。

## 本轮改动

- 全部配置界面改为深灰底、淡紫色选中标记的侧栏布局，保留中英切换。
- 搜索功能、选项、筛选名和条件参数；结果可直接跳转至目标页并标记选项。
- HSV 调色盘：二维饱和度/明度、色相条、预设色、HEX、原色/新色、应用/取消。
- Scratch 式条件积木：模块栏、点击添加、拖入逻辑容器、嵌套分组、直接输入参数、取反及删除。
- 已有积木可整体拖入其他组；拒绝循环嵌套和向满的 NOT 槽位插入。
- 筛选的上移/下移位于自定义高亮主界面；旧配置无需手工迁移。

## 已执行验证

- 正常构建命令 `gradlew.bat build` 成功，Access Widener 验证通过。
- 71 项 JUnit 测试，0 失败、0 错误、0 跳过。
- 原 58 项测试继续覆盖 Actionbar、挂机过期/恢复、HUD 缓存、三种皮肤、双语、配置兼容和 ESP。
- 新增 13 项测试：HSV 边界和 4096 个 RGB 样本往返转换、旧单项/NOT/OR 条件迁移、空条件、
  积木移动不重复、拒绝自包含和循环、NOT 单槽限制、取反恢复、非法拖入不丢失源项、
  筛选排序影响命中优先级、双语选项搜索、筛选名和怪物名搜索。
- 独立启动 Minecraft 26.1.2 测试客户端，实际 OpenGL 界面渲染，无需用户世界或账号。
  自动调用原生输入事件，逐项断言：主界面下移改变筛选顺序；搜索“墓穴怪物 连线”唯一命中并跳转；
  调色盘点击改色、取消不保存、无效 HEX 禁用应用、应用保存正确颜色；
  从模块栏拖入空 NOT、在积木内填写名字、点击添加 OR、将已有 NOT 积木拖入 OR。
- 客户端日志确认 `LUS_UI_SMOKE_COMPLETE`；中文/英文界面及 GUI 缩放 2/3 均已截图检查。
- 调色盘色块使用缓存原生纹理，色相变化才重建渐变；关闭界面释放纹理。
- 发布包由普通 build 生成，不包含临时 smoke mod、测试规则或测试入口。

截图来自真实测试客户端，使用临时演示筛选；不是网页原型。测试运行目录与用户实例隔离，未修改用户配置。

本轮未登录 Hypixel，未验证世界中实体关联、Iris/光影组合、场景遮挡或 FPS。
保留原有扫描和世界渲染实现；不以界面测试或单元测试代替实际游戏性能数据。
## Greenhouse validation — 2026-10-18

- Cheat: 353 tests, 0 failures; Legit: 266 tests, 0 failures.
- Web: 750 passed, 1 upstream skip; TypeScript production build and prefix-host tests pass.
- Native muted fixture: packaged Graal runtime, simulation, settings return, crop footprints and colors, stop; Legit also verifies both ClickGUI direct entry paths (14 assertions).
- Public deployment: /greenhouse/ and assets match the local build, both existing services remain active; synthetic Ashwreath optimizer job completed.
- Local Cheat installation verified by SHA256 `27291ac9ad3c917fb8374a91b65a77d42b74e338a8caf51105dba46a7e58089f`.
- Previous local JAR: work/install-backups/greenhouse-before-20261018-205541/.
- Actual Hypixel crop entities/model outcomes remain unverified. The embedded app browser timed out on the public IP, while public HTTP checks and local browser rendering succeeded.
- No GitHub push or Release. Full detail: GREENHOUSE.md and work/greenhouse-validation.json.

## Greenhouse planting editor revision — 2026-10-18

- Replaces the previous LUS growth-simulation UI with a native planting editor.
- Cheat: 355 tests, 0 failures/errors, 1 skipped; Legit: 268 tests, 0 failures/errors, 1 skipped.
- Both silent isolated clients: 28 checks each. Native crop/soil resources, auto-ground
  on/off clicks, named preset Save as/New/Rename and reload, both ClickGUI entry
  paths, local-world crop and soil projection. Final native theme layering was
  visually checked in the Legit fixture (shared implementation).
- Package inspection confirms removal of Graal/JS runtime, engine.js and simulation
  page classes. Website growth simulation is retained.
- Installed Cheat 0.9.12 SHA256 D66D87E7B7C15561770B2C5B6A4F8562F7E851E0FB5F3F21E0624B1637D9E7FA.
- Previous installed JAR preserved in work/install-backups/greenhouse-editor-before-20261018/.
- No Hypixel login/live verification, GitHub push, Release or changelog.
- Evidence: work/greenhouse-editor-validation.json, work/greenhouse-editor-*.log,
  work/visual-0.9.12-legit+26.1.2-none/screenshots/greenhouse-*.png.

## Greenhouse product target wireframe — 2026-10-18

- Targets now use a 1.5-block-high frame (materials remain 0.25), thicker edges,
  gently pulsing upper corners, and an enlarged icon/Target label above the frame.
  Full footprint, depth checking and existing status colors are preserved.
- Cheat and Legit `test build` succeeded; silent Cheat isolated client passed 30
  checks and the resulting projection screenshot was visually inspected.
- Evidence: work/greenhouse-target-frame-cheat.log,
  work/greenhouse-target-frame-legit.log, and
  work/visual-0.9.12-cheat+26.1.2-none/screenshots/greenhouse-projection.png.
- Local installation was attempted but stopped at the installer's lock check;
  the running normal client owns the existing JAR. Await game exit before install.
- Previous JAR backed up in work/install-backups/greenhouse-target-frame-before-20261018/.
- Version stays 0.9.12; no release/push. Hypixel live validation not performed.
- Follow-up installation succeeded on 2026-10-18 after the user requested install.
  Installed Cheat 0.9.12 SHA256: FCE52C1A951C4E7194A68EF35F9972C7874E12C9BA701DEB5A845AB576DBD189.
  The installer verified the destination checksum; the same-version JAR was replaced.

## Planting cleanup and white crop frames — 2026-10-18

- Removed the target-category UI. Legacy target placements are retained as crops;
  mutation crops automatically retain the taller product wireframe.
- Right click in Plants clears the crop and ground across its footprint, or a
  soil-only cell. All crop frame edges stay white; soil/icons retain status colors.
- Cheat/Legit test builds passed; muted native fixture passed 33 checks including
  real right-click behavior, category removal and legacy/full-footprint handling.
- Screenshot: work/visual-0.9.12-cheat+26.1.2-none/screenshots/greenhouse-projection.png.
- Installed Cheat 0.9.12 after user exited; SHA256:
  7BAAAD931F22688A376900B01518463F71996CAB13653E8EACEBAF2F70E5479D.
- Backup: work/install-backups/greenhouse-white-frame-before-20261018/.
- No Hypixel live test, version bump or release.

## Greenhouse shortcut and direct commands — 2026-10-18

- Added unbound-by-default Greenhouse key mapping and an in-editor binding button
  with keyboard/mouse capture, Escape cancel and Delete/Backspace clearing.
  Key mappings save through Minecraft options; typing in screens cannot trigger it.
- Added /lus esp, /lus greenhouse and /lus gh, removed toggle/preview branches.
  The orbhud alias shares the revised tree; reload/status remain.
- Cheat and Legit test builds passed. Muted native fixture passed 42 checks,
  including binding/clear/cancel, gameplay shortcut triggering, removed command
  branches and all three actual command-to-screen routes.
- Installed Cheat 0.9.12; verified SHA256:
  4BB7C7D544AC2FAB602674DD0480B64E85641C05E751CCAAC2F257D7E4E3C44C.
- Backup: work/install-backups/greenhouse-commands-before-20261018/.
- Logs: work/greenhouse-commands-cheat.log and work/greenhouse-commands-legit.log.
- No Hypixel live test, release or version bump.

## Xalx locator — 2026-11-21

- Added XALX to the existing Crystal Hollows targets (Cheat only); both settings
  layouts/search inherit its toggle, color and coordinate reporting overrides.
- Observes loaded armor-stand nameplates every 10 ticks until found; exact names
  Xalx / [NPC] Xalx, ignoring formatting. No block template or remote-map claim.
  Empty results remain waiting for NPC observation. World/lobby reset and target
  disable invalidate the observation through the existing lifecycle.
- Cheat: 359 tests, 0 failures, 1 skipped; Legit: 269 tests, 0 failures, 1 skipped.
  Both test/build tasks passed; Legit runtime archive excludes Hollows classes.
- Added offline checks for exact names, duplicate observations, no block reads,
  disable/reset, old config migration, persistence and bilingual search.
- No isolated-client or Hypixel live validation for actual NPC nameplate packets.
- Installed Cheat 0.9.12 to the configured normal mods directory (same-version
  replacement); prior JAR backed up under work/install-backups/xalx-before-*.
  SHA256: 975AC357545D9E608BE9394AC6C2B5D1B97579296C9ACFDD062A4220D7DE2287.
- Logs: work/xalx-cheat.log and work/xalx-legit.log. No release or push.
