# LUS 0.9.0 · SkyDiao targeted port

Target: Minecraft 26.1.2, Fabric Loader >=0.19.5, Fabric API >=0.155.3, Java 25.
Reference: https://github.com/SuperShadiao/skydiao/tree/7a0776fb219f200852f15da0d6796b8ca574e02e (26.1.2).
The targeted downloaded files' Git blob hashes match the tree at that commit (13/13).
No interrupted full clone was used, and no Oringo code was investigated.

## Implemented and source mapping

| Feature | Reference files | LUS implementation |
|---|---|---|
| Auto fishing | AutoFishListener, AbstractFishingListener, InputSimulator | FishingHelper, FishingCycle, FishingSignals, FishingPacketMixin |
| Hotspots / sea creatures / Lotus | FishingHotSpotListener, FishingBigMobRenderListener, LotusAtollHelper, E2AMappingListener | FishingHelper's bounded tick observations and name/entity associations |
| Crystal Hollows | CrystalHollowHelperListener | HollowsPatterns, HollowsScan, HollowsScanner |
| Mineshaft | MineshaftHelperListener | CorpseIdentity, CorpseObservations, MineshaftCorpses |
| Location / item data | StatusManager, BasicListener's location/disconnect/world callbacks, ToolList.tryGetSkyblockItemId | AdventureLocation (official Mod API), AdventureFeatures.itemId |
| Integration | Existing LUS events, config, UI, notification and ESP pipeline | OrbHudClient, OrbConfig, LusScreen, SettingsSearch, NotificationHud, LocalWaypoint, WaypointRenderer |

All three master switches default off. Existing files/settings are additive and retained. Names and keybinds are present in both languages and both UI styles; bindings use existing inline capture and native options persistence. Structure/corpse colours use the existing palette. World markers use coordinate records, never fake entities, and do not depend on Custom ESP.

## Fishing behavior and intentional differences

- The own hook is `player.fishing`, additionally requiring the same world, live object and player owner. Bite signals remain nearby `!!!` armor stands (<2 blocks), with UUID deduplication and rejection when another hook is equally close or closer. Vanilla `DATA_BITING` is not used.
- Hooked sea creatures retain the reference's name/entity association (`❤`) or very high maximum-health criterion. Water and lava fluid probes check the hook and 0.3 blocks below it. Soul Whip, Flaming Flay and Carnival rods are excluded; Kuudra disables operations.
- The source's minimum reel interval is measured from the observed new cast; it is not presented as a configurable bite-reaction delay. Recast retains 200–479 ms random delay plus the configured 0–5000 ms addition. Actions run on the next client tick (normally 50 ms granularity); sub-tick random click jitter and occasional 150 ms hesitation are not copied.
- Reeling waits for server removal of the old hook before casting, with a 2-second timeout. Missing new hooks get at most two retries at one-second intervals. A >2-second client stall cancels a pending sequence. The original unbounded `ensureHookSummoned/Unsummoned` loops are not copied.
- Opening a GUI/overlay, item or slot change, death, disabling, server position adjustment, world/instance change or disconnect invalidates pending actions and releases only LUS-owned key presses. Closing a GUI never resumes an old cast: cast manually again. Physical keyboard/mouse holds are preserved when simulated presses release.
- Repeated ground hits stop after the source's >60-tick intervals and >3 failures. The source's cloned/invisible fishhook trajectory simulation and global macro manager are **not** copied: an unresolved armor-stand carrier outside water/lava for >60 ticks causes a conservative stop. This may stop more often than SkyDiao; no attempt is made to diagnose why the server moved a hook.
- Optional jumps, alternating sneaking side steps and small rotations retain the source's random scheduling/amplitudes; each is off by default. A turn uses the player's view at execution and will not restore the old view if the player has moved it by 15 degrees. Lotus continuous jump is a separate default-off option. No combat, gear switching or server switching was added.
- Mythical-fish handling is explicitly **outside SkyBlock** in the reference: title/subtitle `mythical fish`/`神话鱼`, nearby `[|||...]` armour-stand coloured components, green/red response every 100 ms. That branch remains outside SkyBlock; it is not falsely advertised as a Hypixel mechanic. It has a 30-second stop timeout. The source's non-SkyBlock rising-then-downward relative movement signal (>0 then <-300 packet units) is retained. Live mythical-server verification is unavailable.
- Hotspot uses exact `HOTSPOT`; the nearest hotspot within 8 blocks of the own hook is tracked, and disappearance near the player produces a notice. Since unload and movement cannot be distinguished reliably, the notice says “moved or unloaded”. Display stays visible at short range rather than using the source's 8–20-block transparency ramp.
- Big-creature water name thresholds (`/` and `M❤`/`k❤`), lava max-health range 10M–500M, remote-player exclusion and the source's 20-block admission rule are retained. Large-creature display and notices are independent. Lotus `Frog` + associated `Jumper` name is retained. Entity caches use UUID/object identity rather than reusable numeric IDs. Association/display updates every five ticks rather than every tick.

## Crystal Hollows rules and scanning

The exact inclusive bounds from the fixed SkyDiao file are used. Hollows: (201,30,201)–(824,189,824); excluded Nucleus: (462,63,461)–(564,181,565). Zone ranges, expanded by 32 except worm spots, retain the reference's integer sampling origin and parity. Precursor City first shrinks its region by 48 before expanding by 32. NEU's upstream floating-point boundaries differ at Y=63/64; **SkyDiao's fixed integer version** is the port's source of truth.

| Target | Match |
|---|---|
| Lost Precursor City | Barrier; source Precursor region; Y121–130 |
| Jungle Temple | Barrier; Jungle; Y72–81 |
| Khazad-dûm | Barrier; Magma; Y0–63 intersected with Hollows bounds |
| Goblin Queen's Den | Barrier; Goblin; Y125–140 |
| Mines of Divan | Barrier; Mithril; Y97–102 |
| Goblin King / King Yolkar | 5×5 stone bricks and exactly 6 red wool above; Y82–168 |
| Dragon's Lair | At least 8 smooth sandstone in 5×5 and at least 8 red terracotta above |
| Corleone | At least 20 cyan terracotta in 5×5, plus the source's ±1…4 axial stone-brick score of 99 |
| Fairy Grotto | Magenta glass/pane, `(x+z) % 5 == 0`; four source zone regions |
| Worm fishing spot | Lava within unexpanded Precursor region, Y64–189 |
| Bear structure | At least 15 oak planks in 5×5; exactly 2 fires and 2 cobblestone walls in the 7×7 above |

King/Dragon candidates found on red wool/terracotta move down one block before reporting. This same coordinate is now used for delayed chunk matches (the source's retry branch could inconsistently return the unadjusted position).

No server/world APIs are accessed from background threads. Per tick, scanning stops at 4,096 candidate positions or a 2 ms work budget, whichever comes first; a pattern already in progress can finish. Each chunk has a resumable cursor, with missing chunks/neighbours retried later. Job metadata scheduling/sorting and UI status generation are separate from this budget. It is a scheduling bound, **not an FPS benchmark**.

Version 0.9.2 keeps source predicates but separates loaded jobs from waiting jobs. Loaded section palettes skip impossible anchor blocks. Client chunk load/unload and single/block-section update packets invalidate the affected chunk and its neighbours; completed empty jobs restart, while in-progress jobs finish before a dirty rescan so continuous mining cannot starve them. Confirmed discoveries persist until disable/world/lobby reset. This repairs local scheduler/reload failures, not a claim that every live-server structure is detectable.

One result per target, as in the source; Fairy Grotto stops the remaining region searches for that target. Turning a category off discards its jobs/results. Disabling, changing world/lobby/mode, and disconnect clear current results. The authoritative location packet itself survives ClientLevel replacement, as in the reference: it can arrive before the new world; disconnect clears it. Completed loaded sections, waiting for unloaded sections, and exhausted source search space with no match are distinct. A no-match result is not proof that a structure cannot exist outside or beyond the source heuristic. No unloaded whole-map data is available, and no Skyblocker command is sent. Repeat-lobby notices are optional and limited to session-local history.

## Mineshaft evidence boundaries

The source has no coordinate template. It scans loaded armor stands and reads `CUSTOM_DATA.id` on their helmet: LAPIS_ARMOR_HELMET, ARMOR_OF_YOG_HELMET, MINERAL_HELMET, VANGUARD_HELMET. Other helmet IDs are not classified as corpses. There is no name-only substitute.

Observed corpse coordinates persist within the current shaft, labelled separately as currently observed, chunk unloaded, or entity no longer observed in a loaded chunk. The original click-to-hide `claimedCorpse` behavior is omitted: a click does not establish successful looting. Claim status remains unknown. An empty scan says “not observed; unloaded areas unknown”; the implementation never claims “confirmed no corpses” because the source supplies no complete-coverage or expected-count evidence. Changing shaft/server/mode/world or disconnect clears these observations. No Littlefoot page, sharing, party actions, teleport, looting or broadcast was imported.

## Reference corpus

AGENTS.md was followed: README and manifest read, local English-term searches and exact-page reads performed. Snapshot generated 2026-10-13 16:51 UTC, selected namespaces complete. Used only for terminology and scope, not to invent detection algorithms or current economic/rule claims:

- [Fishing, revision 852498](https://hypixelskyblock.minecraft.wiki/?oldid=852498)
- [Crystal Hollows, revision 847255](https://hypixelskyblock.minecraft.wiki/?oldid=847255)
- [Crystal Hollows/Special Locations, revision 813005](https://hypixelskyblock.minecraft.wiki/?oldid=813005)
- [Glacite Mineshafts, revision 856757](https://hypixelskyblock.minecraft.wiki/?oldid=856757), following the Mineshaft redirect
- [Frozen Corpses, revision 856747](https://hypixelskyblock.minecraft.wiki/?oldid=856747)
- [Lotus Atoll, revision 851938](https://hypixelskyblock.minecraft.wiki/?oldid=851938)
- [Puddle Jumper, revision 852899](https://hypixelskyblock.minecraft.wiki/?oldid=852899); only the source's Frog/name recognition is ported, not the Wiki's additional mechanics

Raw template values were not treated as expanded output. The wiki corpus is not shipped in runtime or source archives. No live-server equivalence is claimed.

## Build and use

`gradlew.bat build` with Java 25. Open `/lus` or the existing ClickGUI key, then one of the three new pages. Enable the wanted master, select categories/options and bind an optional key. For auto fishing, close settings and manually cast the rod; after a pause or emergency stop, manually cast again. No automatic initial cast is performed.

The runtime JAR contains official Hypixel Mod API `1.0.2+build.1+mc26.1` (Modrinth version SlqCF6Or, SHA1 88726ef6465e41d6f5bce83b7575bdf0a279b800), compatible with 26.1.2. The API's location event supplies game/mode/server identity; an unavailable location keeps Hollows/Mineshaft inactive. No extra mod installation or API account/key is needed. Existing API installations are resolved by Fabric's nested dependency mechanism.

See VALIDATION.md and `output/lus-0.9.0/validation` for tests and captures. The artifact is delivered in output only; the normal mods/config/options directories are not modified.
