# Third-party notices for Selene

The combined distribution is licensed under GPL-3.0-only (LICENSE).
Existing independently authored Selene code retains its original MIT grant (LICENSE-MIT).

## HUD editor and inventory presentation (0.9.10)

NoammAddons HUD editor interaction was inspected as a behavioral reference
(Noamm9 and contributors, CC0-1.0). The installed 1.3.0+26.1.2 Cheat JAR inspected
has SHA256 4132f92993981b7791f5480136f0d8d2846534b66bb8e8031f3023b88fae15e8.
LUS implements its own normalized placements, group dragging and marquee selection;
no Noamm HUD editor source or artwork is bundled.

schrumboHUD 1.4.1+26.1, https://github.com/schrumbo/schrumboHUD (AGPL-3.0),
was an appearance/behavior reference for the three inventory rows. LUS uses its
own native GUI/item rendering implementation and does not copy or bundle
schrumboHUD's renderer, PiP implementation, schimgui or other AGPL code.

The optional rarity bridge calls the user's already-installed Devonian 1.34.9
(Synnerz and contributors, GPL-3.0) or NoammAddons 1.3.0 (CC0-1.0). Neither mod
nor any of its code/artwork is embedded in LUS. Their own configuration controls
their rarity style; LUS only selects one enabled provider per item.

## Edition scope (0.9.8)

Cheat retains the complete prior feature set. Legit omits automatic fishing input,
Quick Leap, Crystal Hollows scanning and their compiled implementation classes.
Fishing visuals, corpse identification and shared UI/text code remain. Custom ESP
is always depth-tested in Legit. These notices cover both variants and their shared
source distribution; an upstream feature mentioned below need not be present in
Legit. No upstream license or copyright notice has been removed.

## SkyDiao targeted helpers (0.9.0)

- SkyDiao, Copyright (c) 2026 Super_Shadiao, MIT.
  https://github.com/SuperShadiao/skydiao
  Fixed source commit: 7a0776fb219f200852f15da0d6796b8ca574e02e, branch 26.1.2.
  Complete notice: licenses/SkyDiao-MIT.txt. Adapted FishingHotSpotListener, CrystalHollowHelperListener and
  MineshaftHelperListener. StatusManager, BasicListener's location/lifecycle
  callbacks, InputSimulator and ToolList's item-ID
  accessor were consulted only for necessary behavior. Changes: client-tick
  scheduling, bounded cancellation/retry, UUID lifetime checks, client-chunk
  cursors, coordinate waypoints and native LUS config/UI/rendering.
- NotEnoughUpdates, Copyright (C) 2022 NotEnoughUpdates contributors,
  LGPL-3.0-or-later. CrystalWishingCompassSolver.java's zone constants are
  explicitly credited in the SkyDiao source and underlie HollowsPatterns.
  https://github.com/NotEnoughUpdates/NotEnoughUpdates/blob/master/src/main/java/io/github/moulberry/notenoughupdates/miscfeatures/CrystalWishingCompassSolver.java
  SkyDiao's inclusive integer boundaries (not newer upstream changes) are used.
  Complete LGPL notice: licenses/NotEnoughUpdates-LGPL-3.0.txt; GPL terms: LICENSE.
- Skyblocker and its contributors, LGPL-3.0. The four corpse helmet IDs and
  colour mapping in SkyDiao are explicitly attributed to Skyblocker CorpseType.
  https://github.com/SkyblockerMod/Skyblocker/blob/master/src/main/java/de/hysky/skyblocker/skyblock/dwarven/CorpseType.java
  Complete LGPL notice: licenses/Skyblocker-LGPL-3.0.txt; GPL terms: LICENSE.
  These small adapted portions are distributed in the combined GPL-3.0-only
  work as permitted by LGPL section 2(b); upstream grants/notices remain here.
- Hypixel Mod API, Copyright (c) 2024 Hypixel Inc., MIT.
  https://github.com/HypixelDev/ModAPI and https://github.com/HypixelDev/FabricModAPI
  Official Fabric 1.0.2+build.1+mc26.1 is bundled as an unchanged nested JAR
  (Modrinth version SlqCF6Or; SHA1 88726ef6465e41d6f5bce83b7575bdf0a279b800).
  Compile API: net.hypixel:mod-api:1.0.2. Notice: licenses/Hypixel-ModAPI-MIT.txt.
  Only the location event is subscribed by LUS. No account, IRC, DLL, music,
  updater, global macro manager or other SkyDiao infrastructure is bundled.

Corresponding LUS source/build scripts are in lunaciias-useless-stuffs-source-v0.9.8.zip.
Neither SkyDiao nor Skyblocker nor NEU is a runtime dependency. The Wiki corpus
is separate reference data and is excluded from both release archives.

## Passive equipment and pet HUD observations

EquipmentPetData / EquipmentPetCache adapt the menu-column and pet-observation
rules from Skyblocker and its contributors, LGPL-3.0, fixed source commit
64fd061b9eee19cdd2392d3baf96ef780acc6435 (v6.10.4+26.1.2):
SkyBlockEquipmentUpdater.java, PetCache.java, SkyblockInventoryScreen.java,
tabhud/widget/PetWidget.java and utils/Utils.java.
https://github.com/SkyblockerMod/Skyblocker/tree/64fd061b9eee19cdd2392d3baf96ef780acc6435
Complete LGPL notice: licenses/Skyblocker-LGPL-3.0.txt; GPL terms: LICENSE.
These adaptations are distributed in the combined GPL-3.0-only work as permitted
by LGPL section 2(b). Changes: passive client-tick observations, complete item
component snapshots, explicit unknown/empty states, session-only identity/realm
isolation and no optimistic menu-click selection. No Skyblocker runtime, automatic
/profileid command, NEU repository download or Networth
library are included. Missing item icons remain unknown until observed in a menu.

## Pet Growth HUD XP data

PetProgress embeds the numeric pet XP ladder and rarity offsets from
NotEnoughUpdates-REPO/constants/pets.json, MIT License,
Copyright (c) 2020 Moulberry. Inspected 2026-10-17:
https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/blob/master/constants/pets.json
Complete notice: licenses/NotEnoughUpdates-REPO-MIT.txt.
Changes: independent validated petInfo parsing and cumulative-XP calculation,
explicit unknown states, fixed level caps and overflow progress clamping.
The data was cross-checked against Wiki Module:Pet/LevelingData revision 853914;
the Wiki source itself is not distributed in this mod.

NEU PetInfoOverlay.java was additionally read to check server Pet widget text
formats. PetTabProgress is independently implemented protocol parsing, not a
copy or port of that class. No NEU runtime, repository downloader or skill-XP
extrapolation is included. Existing pet/equipment caches are retained.

## Previously integrated screen adapters

New screen-improvement adapters and cursor logic include adaptations of:

- Better Screens, Microcontrollers and contributors, GPL-3.0.
  Source: https://codeberg.org/MicrocontrollersDev/Better-Screens
  Reviewed/adapted commit: 3c6f994162b2075be2130dea96dea01075c9b878
- Firmament, nea89o and contributors, GPL-3.0-or-later.
  https://github.com/nea89o/Firmament
  Cursor restoration logic reached LUS through Better Screens' Java adaptation.
- MoulberrysTweaks, copyright (c) 2024 Moulberry, MIT.
  https://github.com/Moulberry/MoulberrysTweaks
  Original screen-protection approach reached LUS through Better Screens.
  The complete MIT notice is in licenses/MoulberrysTweaks-MIT.txt.

Changes in LUS: port to Minecraft 26.1.2 APIs; native LUS configuration and
Chinese/English UI instead of OneConfig; monotonic, testable cursor expiry;
protect local LUS screens and options subclasses; preserve normal menu cleanup
when suppressing screen dismissal; add a pause-menu server-list button without
replacing existing buttons; preserve multiplayer scroll; preview using vanilla
server status and locally saved names, debounce requests and release preview
resources on removal. No Lunar server-name catalogue is used.

Corresponding source and build instructions are provided in the accompanying
lunaciias-useless-stuffs-source-v0.8.5.zip. Runtime dependencies are declared in
fabric.mod.json and build.gradle. Better Screens and OneConfig are not runtime
dependencies of LUS.


## Manual Quick Leap (0.8.4)

- Quoi, jcnlk and contributors, GNU GPL version 3 (complete terms in LICENSE).
  https://github.com/jcnlk/quoi
  Adapted commit: 51c1eb006ff33ce537d9e1a227afa65779af5cb3.
  Source files: src/main/kotlin/quoi/module/impl/floor7/AutoLeap.kt,
  src/main/kotlin/quoi/api/skyblock/dungeon/Floor7.kt and Dungeon.kt;
  LeapManager.kt and ItemUtils.kt consulted for menu and item behavior.
  Modified 2026-10-14: Kotlin-to-Java port of manual target priority, bounding
  boxes, section detection, defaults and observed dungeon state. All automatic
  event triggers removed. Added optional menu-only physical key/mouse trigger,
  native LUS settings and bilingual search, exact target matching, duplicate
  target rejection, one click per menu, bounded pending request and cancellation.
  No Quoi runtime, Kotlin runtime, hidden-menu controller, input-blocking mode,
  hotbar swapping or upstream preset storage is bundled. Config uses LUS JSON.

## NanoVG settings renderer

- NVGRenderer, Noamm9 and contributors, Unlicense.
  https://github.com/Noamm9/NVGRenderer
  Reviewed/adapted commit: f4e8272a83964a3760e6d8a739c70e8274cc14b7.
  Java port of the NanoVG/Picture-in-Picture approach, adapted to 26.1.2;
  added immutable shape caching and owned framebuffer/stencil state restoration.
  Complete grant: licenses/NVGRenderer-Unlicense.txt.
- LWJGL NanoVG 3.4.1 and its platform native libraries are included as nested JARs.
  LWJGL is BSD-3-Clause; NanoVG is zlib licensed. Their license notices
  are supplied in licenses/LWJGL-BSD-3-Clause.txt, NanoVG-zlib.txt, Fontstash-zlib.txt and stb-truetype-license.txt.

## Embedded text engine (standalone, not a Modern UI mod dependency)

- ModernUI-MC, copyright BloCamLimb / Icyllis Milica and contributors,
  LGPL-3.0-or-later. https://github.com/BloCamLimb/ModernUI-MC
  Source commit: 4724428a0be612accbc596025e2620ab3e6522fb (26.1.2 branch).
  Ported text classes, FontResourceManager, GradientRectangleRenderState,
  text mixins and text shaders. Copyright headers and LGPL terms retained.
  LUS modifications dated 2026-10-13: relocated Minecraft-facing code to
  dev.sanctuaryorbs.fontengine; standalone Fabric lifecycle and settings;
  script-specific font routing; retain resource-pack glyphs; optional local
  HarmonyOS fallback; remove Modern UI configuration/UI dependencies;
  use Minecraft's OpenGL backend, without upstream VulkanMod integration.
  Version 0.8.3 adds per-script grapheme scaling, scaled glyph baking and metrics,
  compatible per-code-point glyph sizes, cache invalidation, chat/input/tooltip
  line metrics, and LUS list layout adjustments. Modified files retain notices.
  No Modern UI mod JAR, ForgeConfigAPIPort, bundled fonts, UI toolkit bootstrap,
  Modern UI settings screens or background UI loop is included.
- Modern UI Core 3.13.0 (https://github.com/BloCamLimb/ModernUI) and
  Arc3D core/sketch/engine 2026.2.0 (https://github.com/BloCamLimb/Arc3D),
  copyright BloCamLimb / Icyllis Milica and contributors, LGPL-3.0-or-later.
  Unmodified library JARs are nested. Copyright headers remain in their matching source JARs; LGPL terms are in licenses/ModernUI-LGPL-3.0.txt. Matching source JARs
  are supplied in third_party_sources/ in the release source archive.
  They supply font shaping, rasterization utilities and data structures;
  LUS does not initialize a separate Arc3D renderer.
  See licenses/ModernUI-LGPL-3.0.txt plus LICENSE for complete LGPL/GPL terms.
  Source and Gradle instructions permit modification, rebuilding and relinking;
  reverse engineering for debugging modifications to these libraries is allowed.

User-selected font files, including HarmonyOS Sans, are not redistributed.
Installing LUS with -ReplaceModernUi disables the external Modern UI mod JAR
as a recoverable .jar.disabled backup; existing font files/configuration remain.


LUS 0.8.1: StandardFontSet retains the routed collection and tries the selected
script font before fallback when baking compatibility glyphs. This fixes
callers of Font.prepareText that bypass the shaped-text renderer.

## Motion Blur (0.9.9)

The temporal blend shader/algorithm is adapted from Noryea's motionblur-fabric,
https://github.com/Noryea/motionblur-fabric at commit
bf73386fe24932b9e09a973fa459be82f2ef1843 (1.21-fabric), GPL-3.0.
Copyright remains with Noryea and upstream contributors. The upstream license is
included at licenses/motionblur-fabric-GPL-3.0.txt. LUS replaces the Satin/legacy
post-chain integration with native Minecraft 26.1.2 GPU passes, two reusable frame
targets, configurable strength, world-only rendering and explicit history reset.
No upstream configuration or command framework is bundled.

## Local chat archive and Item list (0.9.12 local)

Chat history uses Xerial sqlite-jdbc 3.53.4.0 (Apache-2.0 and the included
BSD-2-Clause notices) with SQLite. It is bundled independently of all game data.
Upstream: https://github.com/xerial/sqlite-jdbc/releases/tag/3.53.4.0.
The archive, log importer and chat page are original LUS code.

Item list replaces the earlier optional REI adapter with a standalone native
MC 26.3 implementation inspired by and adapted from NotEnoughUpdates
(Copyright (C) 2022-2024 NotEnoughUpdates contributors, LGPL-3.0-or-later,
https://github.com/NotEnoughUpdates/NotEnoughUpdates): `NEUOverlay.java`,
`NEUManager.java`, `GuiItemRecipe.java`, `RecipeType.java`, `RecipeHistory.java`,
`APIManager.java`, `ItemPriceInformation.java`, `AhBzKeybind.java`, and
`options/separatesections/Itemlist.java`. Complete LGPL notice:
`licenses/NotEnoughUpdates-LGPL-3.0.txt`; GPL terms: `LICENSE`.
LUS adapts the search syntax/inverted prefix indexing, category filters, rarity/value
sorting, favourite pinning, parent/child subgroup popup, 7 recipe types (Crafting,
Forge, NPC Shop, Kat, Trade, Mob Loot, Essence Upgrades), recipe history, in-game
info pane, and optional keyless Moulberry Lowest BIN / Hypixel Bazaar price lookups
to native MC 26.3 rendering, PackDisabler official textures, and unified
InventorySearch/StorageOverlay behavior. No REI, Architectury, MoulConfig, or
NotEnoughUpdates JAR is required or bundled.

Legacy NBT reading and item conversion/identity helpers retain adaptations from
Skyblocker, hysky and contributors, LGPL-3.0-or-later, commit
64fd061b9eee19cdd2392d3baf96ef780acc6435. The adapted source remains available
in the LUS source distribution.

NEU-REPO JSON is MIT licensed, NotEnoughUpdates contributors; its MIT license is
included in licenses/NotEnoughUpdates-REPO-MIT.txt. This independently downloaded
runtime data is unrelated to the project's development-only Wiki corpus.
Legacy Item DFU 1.0.6+26.2, AzureAaron and contributors, Apache-2.0, performs the
legacy ItemStack conversion; its notices are included alongside the library.

## Storage, search and Terminator conditions (0.9.11)

NoammAddons, Noamm9 and contributors, CC0-1.0.
https://github.com/Noamm9/NoammAddons
Reference commit: 26f11d3b695aa11b4737bb8dc1f9b07241cd52a0.
Storage page addressing and local container interaction, Inventory Search behavior,
and TermAutoClicker conditions were used as references. LUS supplies its own Java
renderer, offline scoped cache, expression parsers, scheduler and configuration.
No upstream online inventory API, IRC or update service is included. The original
CC0 dedication is retained in licenses/NoammAddons-CC0-1.0.txt.

The optional ItemTooltipBridge follows the installed NoammAddons 1.3.0 / 26.1.2
StorageOverlayScreen.setOverlayTooltip and ContainerEvent.Render.Tooltip flow.
Live slots use Minecraft's actual container tooltip method; cached pages pass
the original ItemStack through Noamm's tooltip callback without inventing a slot.
For Chat HUD tooltips the callback receives a read-only InventoryScreen view of the actual player inventory menu; this view is never initialized/opened or used for input. The active screen/menu and third-party settings stay unchanged. Reflection is resolved once. No Noamm classes, settings or binary are bundled.

## AutoExperiments (0.9.11)

OdinClient 0.3.6-r2, Copyright (c) 2026 Starred, BSD-3-Clause.
https://github.com/skies-starred/OdinClient
Reference commit: 4df18c564c097ae630ef0eb2aa1f42837e62fdcf.
AutoExperiments.kt supplies the Chronomatron and Ultrasequencer observation
rules, Serum thresholds, maximum XP targets and settings. LUS replaces the input
implementation with server-confirmed sequential operations and manual-pause
handling. Superpairs memory/selection and its reward policy are original LUS code;
they are not part of this Odin module. Full terms: licenses/OdinClient-BSD-3-Clause.txt.

## AutoClicker tick credits and item identities (local 0.9.12, Cheat only)

Starred AutoClicker 0.0.2, commit 246a76d. Copyright (c) 2026, Starred.
Source: https://github.com/skies-starred/AutoClicker/tree/0.0.2
License: BSD-3-Clause; full terms in `licenses/AutoClicker-0.0.2-BSD-3-Clause.txt`.
LUS adapts the integer per-tick CPS accumulation and main-hand UUID/ID/name
selection. Changes: immediate first click, reset on pauses/mismatch, one click per
button/tick, existing min/max and Term CPS, independent typed whitelist entries
with readable labels in the existing settings. No source code was executed and
no source command/input framework or jitter settings are bundled.

## Restored AutoFish (0.9.11, Cheat only)

Restores the prior LUS tick-state adaptation of SkyDiao AutoFish,
AbstractFishingListener, LotusAtollHelper and their necessary signal association
helpers at 7a0776fb219f200852f15da0d6796b8ca574e02e.
Copyright (c) 2026 Super_Shadiao; MIT terms remain in licenses/SkyDiao-MIT.txt.
No large-sea-creature alert module is restored. No source background thread,
Thread.sleep, global macro manager or input bus is included.

## Greenhouse simulator and projection (local 0.9.12, both editions)

SkyShards-Greenhouse, copyright (c) 2026 Campion, MIT.
https://github.com/Campionnn/SkyShards-Greenhouse/tree/78240b5fe76d2d8f898544f10b3a3f3e16cf4890
Full website/model source is in web/greenhouse; LUS adds Chinese UI dictionaries,
/greenhouse prefix hosting and a native planting editor. GreenhouseCode is a Java
port of designEncoding.ts and cropMapping.ts. Growth simulation remains website-only;
LUS no longer bundles the simulation engine or GraalJS runtime.
Crop PNG assets are retained from that source. Full terms: licenses/SkyShards-Greenhouse-MIT.txt.

Skyblocker, copyright its contributors, LGPL-3.0, commit
64fd061b9eee19cdd2392d3baf96ef780acc6435. GreenhouseCrops, GreenhousePaste and
HeadTextures supply crop evidence, head texture identities, grid origin and large
crop offsets. Adapted in GreenhouseCatalog, GreenhouseProjection and generated
head-textures.json; bounded tick scans replace the source event/render integration.
Terms: licenses/Skyblocker-LGPL-3.0.txt. Modified source accompanies this project.
Litematica verifier categories were a conceptual reference only; no code copied.

The earlier GraalJS Community runtime was removed from the local planting-editor
build. Its license reference files remain for the earlier source history; no Graal
artifacts are included in the current runtime JAR.

## Inventory Buttons (local 0.9.12, both editions)

Inventory Buttons, afranz29/Panda, GNU Lesser General Public License v3.0.
Source inspected: `inventorybuttons-26.1-1.2.3.jar` (`LICENSE_inventorybuttons-26.1`).
Complete LGPL notice: `licenses/InventoryButtons-LGPL-3.0.txt`; GPL terms: `LICENSE`.
This adaptation is distributed in the combined GPL-3.0-only work as permitted by
LGPL section 2(b). Adapted into `dev.sanctuaryorbs.invbuttons` and LUS's container
lifecycle, adding SDL3/GLFW `InputConstants` portability across MC 26.2/26.3,
bilingual UI, ClickGUI integration, `StorageOverlay` cooperation, cached skull
stacks, lazy Hypixel skull catalog loading, and retaining compatibility with
`config/inventorybuttons/invbuttons.json`.

## Wolf Slayer Helper

SkyPocket (`FriedLoop/Skypocket-for-hypixel-skyblock`), Copyright (C) 2026 bitveil,
GNU Lesser General Public License v3.0 or later.
Fixed source commit: `e58cae9993181a285aebe2c91b1e122d0eab499f`.
Complete LGPL notice: `licenses/SkyPocket-LGPL-3.0.txt`; GPL terms: `LICENSE`.
This adaptation is distributed in the combined GPL-3.0-only work as permitted by
LGPL section 2(b)/3. Adapted into `WolfSlayerConfig`, `WolfSlayerLogic`,
`WolfSlayerHelper`, `WolfSlayerRenderer`, `WolfEntityStateDuck`, and five mixins
(`EntityRenderStateMixin`, `WolfAccessor`, `TextDisplayAccessor`,
`EntityRenderDispatcherMixin`, `EntityRendererMixin`). LUS changes: integrated with
`OrbConfig`, `HudLayout`/`HudEditorScreen`, `AdventureFeatures`, and bilingual
ClickGUI/search; replaced external icon/atlas PNGs with procedural `NativeImage`
textures; fixed fallback summon resolution to require a strictly unique coat match
instead of guessing the nearest candidate; added an optional `markerOwnOnly` toggle
for T5 world markers. Available in both Cheat and Legit editions (render-only QoL).

## Item List official textures matching

Noamm9/PackDisabler, CC0-1.0 (`https://github.com/Noamm9/PackDisabler`).
`src/main/resources/assets/sanctuary_orbs/itemlist/hypixel-item-models.json`
extracts only the `hypixelModel` ID-to-model entries from PackDisabler's
`skyblock-items.json` (no player-head base64 textures or Wiki data), and
`HypixelItemModels` follows PackDisabler's `:` -> `-` normalization and
`skin` -> `id` lookup order while keeping full compatibility with PackDisabler's
runtime whitelist and replacements. No PackDisabler binary is bundled.

## Shard Fusion Optimizer API (both editions)

SkyShards, copyright (c) 2026 Campion, MIT.
https://github.com/Campionnn/SkyShards
Fixed source commit: `dee7f05909cc1438b4899408fd5e6c024c192701`, branch `master`.
Complete notice: `licenses/SkyShards-MIT.txt`.
`src/main/resources/assets/sanctuary_orbs/data/shard-fusion-data.json.gz` is a
GZIP-compressed copy of SkyShards' `public/fusion-data.json` (325 shards,
131,748 fusion recipes; no CC BY-NC-SA Wiki corpus data is bundled).
`dev.sanctuaryorbs.shards.ShardFusionSolver` is a pure-Java port of
`src/services/fusionMath.ts`, `src/services/minCostSolver.ts`, and
`src/services/recipeTree.ts` integrated with LUS's `MarketPrices` and
`MarketPriceService`.

## Critter Safari ESP detection references

Critter Safari hidden-target identification and per-instance capture chat tracking in
`SafariCritterCatalog`, `SafariTracker`, and `SafariEsp` were cross-checked as behavioral
references against:

- Skyblocker (`SkyblockerMod/Skyblocker`, LGPL-3.0, `SafariGlowAdder` / `SafariUtils`).
  Complete LGPL notice: `licenses/Skyblocker-LGPL-3.0.txt`; GPL terms: `LICENSE`.
- Devonian (`Synnerz/Devonian`, GPL-3.0, `SafariUniqueTracker`).

No upstream code or assets are copied or bundled. Selene implements its own Safari
catalog, chat tracker, entity scanner, and box rendering.

## Item List multi-day price trend viewer

The Shift+Left-Click price trend viewer (`PriceHistoryScreen`, `PriceHistoryService`,
`PriceHistoryLogic`, `PriceChartCanvasState`) queries the public keyless SkyCoflnet
market history API (`https://sky.coflnet.com`). Chart layout, time-range switching,
clickable series legend toggles, and hover detail interaction were inspired as a
behavioral/UI reference by Skysoft (`https://github.com/Akinsoft/Skysoft`, LGPL-3.0).
No Skysoft source code or assets are copied or bundled.

## Nametag Tweaks

Nametag customization (`NametagTweaksConfig`, `SubmitNodeCollectionMixin`) adapts the
behavior and design of Nametag Tweaks (MicrocontrollersDev,
`https://codeberg.org/MicrocontrollersDev/NametagTweaks`, `LGPL-3.0-only`) for
Minecraft 26.3's unified `SubmitNodeCollection` and `TextFeatureRenderer` pipeline.
The combined Selene distribution is licensed under GPL-3.0-only (`LICENSE`);
LGPL-3.0 terms are included in `licenses/Skyblocker-LGPL-3.0.txt`.
