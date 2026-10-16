# Third-party notices for LUS 0.9.11

The combined distribution is licensed under GPL-3.0-only (LICENSE).
Existing independently authored LUS code retains its original MIT grant (LICENSE-MIT).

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
  cursors, coordinate waypoints and native LUS config/UI/rendering. Full mapping
  and intentional differences are in SKYDIAO_PORT.md.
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
/profileid command, NEU repository download, pet experience tables or Networth
library are included. Missing item icons remain unknown until observed in a menu.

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

## Restored AutoFish (0.9.11, Cheat only)

Restores the prior LUS tick-state adaptation of SkyDiao AutoFish,
AbstractFishingListener, LotusAtollHelper and their necessary signal association
helpers at 7a0776fb219f200852f15da0d6796b8ca574e02e.
Copyright (c) 2026 Super_Shadiao; MIT terms remain in licenses/SkyDiao-MIT.txt.
No large-sea-creature alert module is restored. No source background thread,
Thread.sleep, global macro manager or input bus is included.
