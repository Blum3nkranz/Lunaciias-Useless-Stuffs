package dev.sanctuaryorbs;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Singleplayer-only in-game Experimentation Table simulator.
 * Runs purely on the integrated server so real packets, ChestMenus, sounds, XP levels,
 * and AutoExperiments / ExperimentFullAuto all work identically to Hypixel SkyBlock.
 */
public final class ExperimentSimulator {
    private static final String[] ULTRA_DYES = {
        "minecraft:red_dye", "minecraft:orange_dye", "minecraft:yellow_dye", "minecraft:lime_dye",
        "minecraft:green_dye", "minecraft:cyan_dye", "minecraft:light_blue_dye", "minecraft:blue_dye",
        "minecraft:purple_dye", "minecraft:magenta_dye", "minecraft:pink_dye", "minecraft:white_dye",
        "minecraft:light_gray_dye", "minecraft:gray_dye", "minecraft:brown_dye", "minecraft:black_dye"
    };

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static volatile boolean initialized;
    private static volatile boolean activeClient;
    private static volatile boolean tableHookEnabled;

    private ExperimentSimulator() {}

    public static void init() {
        if (initialized) return;
        initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(ExperimentSimulator::tickServer);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> onServerStop());
        UseBlockCallback.EVENT.register(ExperimentSimulator::onUseBlock);
    }

    public static boolean isActiveClient(Minecraft mc) {
        return activeClient && mc != null && mc.hasSingleplayerServer() && mc.getCurrentServer() == null;
    }

    public static boolean isTableHookEnabled() {
        return tableHookEnabled;
    }

    public static void setTableHookEnabled(boolean enabled) {
        tableHookEnabled = enabled;
        if (!enabled) activeClient = false;
    }

    public static void onClientDisconnect() {
        activeClient = false;
    }

    private static void onServerStop() {
        SESSIONS.clear();
        activeClient = false;
    }

    private static InteractionResult onUseBlock(Player player, Level world, InteractionHand hand, BlockHitResult hit) {
        if (!tableHookEnabled || hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!world.getBlockState(hit.getBlockPos()).is(Blocks.ENCHANTING_TABLE)) {
            return InteractionResult.PASS;
        }
        if (world.isClientSide()) {
            if (Minecraft.getInstance().hasSingleplayerServer()) {
                activeClient = true;
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        var server = world.getServer();
        if (server == null || server.isDedicatedServer()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            session(sp).openMain(sp);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static Session session(ServerPlayer sp) {
        return SESSIONS.computeIfAbsent(sp.getUUID(), id -> new Session());
    }

    private static void tickServer(MinecraftServer server) {
        if (server.isDedicatedServer() || SESSIONS.isEmpty()) return;
        for (var entry : List.copyOf(SESSIONS.entrySet())) {
            ServerPlayer sp = server.getPlayerList().getPlayer(entry.getKey());
            if (sp == null) {
                SESSIONS.remove(entry.getKey());
                continue;
            }
            entry.getValue().tick(sp);
        }
    }

    private static boolean requireSingleplayer(Minecraft mc) {
        if (mc == null || mc.player == null || !mc.hasSingleplayerServer() || mc.getCurrentServer() != null) {
            if (mc != null && mc.player != null) {
                mc.player.sendSystemMessage(UiText.of("experiments.sim.singleplayer_only"));
            }
            return false;
        }
        return true;
    }

    public static boolean openFromClient(Minecraft mc) {
        if (!requireSingleplayer(mc)) return false;
        activeClient = true;
        tableHookEnabled = true;
        UUID uuid = mc.player.getUUID();
        var server = mc.getSingleplayerServer();
        if (server == null) return false;
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) {
                session(sp).openMain(sp);
                sp.sendSystemMessage(UiText.of("experiments.sim.opened"));
            }
        });
        return true;
    }

    public static boolean setHookFromClient(Minecraft mc, boolean enabled) {
        if (!requireSingleplayer(mc)) return false;
        tableHookEnabled = enabled;
        activeClient = enabled;
        mc.player.sendSystemMessage(UiText.of(enabled ? "experiments.sim.hook_on" : "experiments.sim.hook_off"));
        return true;
    }

    public static boolean resetFromClient(Minecraft mc) {
        if (!requireSingleplayer(mc)) return false;
        UUID uuid = mc.player.getUUID();
        var server = mc.getSingleplayerServer();
        if (server == null) return false;
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) {
                Session s = session(sp);
                s.state.resetDay();
                if (s.activeMenu != null && s.activeMenu.kind == MenuKind.MAIN) {
                    s.fillMain(s.activeMenu.getContainer(), sp);
                    s.sync(s.activeMenu);
                }
                sp.sendSystemMessage(UiText.of("experiments.sim.reset_done"));
            }
        });
        return true;
    }

    public static boolean setXpFromClient(Minecraft mc, int level) {
        if (!requireSingleplayer(mc)) return false;
        UUID uuid = mc.player.getUUID();
        var server = mc.getSingleplayerServer();
        if (server == null) return false;
        int clamped = Math.max(0, level);
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) {
                sp.setExperienceLevels(clamped);
                sp.sendSystemMessage(UiText.of("experiments.sim.xp_set", clamped));
            }
        });
        return true;
    }

    public static boolean setBitsFromClient(Minecraft mc, int bits) {
        if (!requireSingleplayer(mc)) return false;
        UUID uuid = mc.player.getUUID();
        var server = mc.getSingleplayerServer();
        if (server == null) return false;
        int clamped = Math.max(0, bits);
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) {
                Session s = session(sp);
                s.state.bits = clamped;
                sp.sendSystemMessage(UiText.of("experiments.sim.bits_set", clamped));
            }
        });
        return true;
    }

    public static boolean setRenewalsFromClient(Minecraft mc, int used) {
        if (!requireSingleplayer(mc)) return false;
        UUID uuid = mc.player.getUUID();
        var server = mc.getSingleplayerServer();
        if (server == null) return false;
        int clamped = Math.clamp(used, 0, ExperimentSimState.MAX_RENEWALS);
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) {
                Session s = session(sp);
                s.state.renewalsToday = clamped;
                sp.sendSystemMessage(UiText.of("experiments.sim.renew_set", clamped, ExperimentSimState.MAX_RENEWALS));
            }
        });
        return true;
    }

    public static boolean setBottlesFromClient(Minecraft mc, int normal, int grand, int titanic, int colossal) {
        if (!requireSingleplayer(mc)) return false;
        UUID uuid = mc.player.getUUID();
        var server = mc.getSingleplayerServer();
        if (server == null) return false;
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) {
                var st = session(sp).state;
                st.normalBottles = Math.max(0, normal);
                st.grandBottles = Math.max(0, grand);
                st.titanicBottles = Math.max(0, titanic);
                st.colossalBottles = Math.max(0, colossal);
                sp.sendSystemMessage(UiText.of("experiments.sim.bottles_set", st.normalBottles, st.grandBottles, st.titanicBottles, st.colossalBottles));
            }
        });
        return true;
    }

    public static boolean statusFromClient(Minecraft mc) {
        if (!requireSingleplayer(mc)) return false;
        UUID uuid = mc.player.getUUID();
        var server = mc.getSingleplayerServer();
        if (server == null) return false;
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) {
                var st = session(sp).state;
                sp.sendSystemMessage(UiText.of("experiments.sim.status",
                    sp.experienceLevel, st.bits, st.renewalsToday, ExperimentSimState.MAX_RENEWALS,
                    st.bonusClicks, st.normalBottles, st.grandBottles, st.titanicBottles, st.colossalBottles));
            }
        });
        return true;
    }

    private enum MenuKind {
        MAIN,
        CHRONO_STAKES,
        ULTRA_STAKES,
        PAIRS_STAKES,
        BOTTLES,
        CHRONOMATRON,
        ULTRASEQUENCER,
        SUPERPAIRS,
        OVER_MINIGAME,
        OVER_SUPERPAIRS
    }

    private static final class SimChestMenu extends ChestMenu {
        final MenuKind kind;
        final Session session;
        boolean transitioning;

        SimChestMenu(MenuType<ChestMenu> type, int containerId, Inventory inv, Container container, int rows, MenuKind kind, Session session) {
            super(type, containerId, inv, container, rows);
            this.kind = kind;
            this.session = session;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput input, Player player) {
            if (player instanceof ServerPlayer sp) {
                boolean changedMenu = false;
                if (slotId >= 0 && slotId < getRowCount() * 9) {
                    changedMenu = session.onClick(sp, this, slotId);
                }
                if (!changedMenu && sp.containerMenu == this) {
                    setCarried(ItemStack.EMPTY);
                    incrementStateId();
                    broadcastFullState();
                }
            }
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            if (session.activeMenu == this) {
                session.activeMenu = null;
            }
            if (!transitioning && player instanceof ServerPlayer) {
                if (kind == MenuKind.CHRONOMATRON || kind == MenuKind.ULTRASEQUENCER) {
                    session.pendingOverKind = MenuKind.OVER_MINIGAME;
                    session.pendingOverTicks = 2;
                } else if (kind == MenuKind.SUPERPAIRS) {
                    session.pendingOverKind = MenuKind.OVER_SUPERPAIRS;
                    session.pendingOverTicks = 2;
                }
            }
        }
    }

    private static final class Session {
        final ExperimentSimState state = new ExperimentSimState();
        final Random rng = new Random();
        SimChestMenu activeMenu;
        MenuKind pendingOverKind;
        int pendingOverTicks;

        // Pending game reward summary
        String lastGameName = "";
        int lastBonusClicks;
        int lastBestRound;
        List<ExperimentSimState.SuperpairsCard> lastWonRewards = List.of();

        // Chronomatron state
        ExperimentSimState.ChronoTier chronoTier;
        List<ExperimentSimState.ColorPair> chronoColors = List.of();
        final List<Integer> chronoSeq = new ArrayList<>();
        boolean chronoShowing;
        boolean chronoEnded;
        int chronoShowIndex;
        int chronoShowTicks;
        int chronoInputCursor;
        int chronoInputTicks;
        int chronoBestChain;
        int chronoFlashTicks;
        int chronoFlashColor = -1;
        int chronoEndTicks;

        // Ultrasequencer state
        ExperimentSimState.UltraTier ultraTier;
        List<Integer> ultraGrid = List.of();
        final List<Integer> ultraSeq = new ArrayList<>();
        int ultraRound;
        boolean ultraShowing;
        boolean ultraEnded;
        int ultraPhaseTicks;
        int ultraCursor;
        int ultraBestSeries;
        int ultraEndTicks;

        // Superpairs state
        ExperimentSimState.PairsTier pairsTier;
        ExperimentSimState.SuperpairsBoard board;
        int pairsResolveTicks;
        int pairsEndTicks;
        boolean pairsEnding;

        void tick(ServerPlayer sp) {
            if (pendingOverKind != null) {
                if (--pendingOverTicks <= 0) {
                    MenuKind target = pendingOverKind;
                    pendingOverKind = null;
                    if (sp.containerMenu == sp.inventoryMenu) {
                        openOver(sp, target);
                    }
                }
            }
            if (activeMenu == null) return;
            switch (activeMenu.kind) {
                case CHRONOMATRON -> tickChrono(sp, activeMenu);
                case ULTRASEQUENCER -> tickUltra(sp, activeMenu);
                case SUPERPAIRS -> tickPairs(sp, activeMenu);
                default -> {}
            }
        }

        private void openMenu(ServerPlayer sp, MenuKind kind, int rows, Component title, java.util.function.Consumer<Container> filler) {
            if (activeMenu != null) {
                activeMenu.transitioning = true;
            }
            pendingOverKind = null;
            pendingOverTicks = 0;
            var container = new SimpleContainer(rows * 9);
            filler.accept(container);
            var type = rows == 4 ? MenuType.GENERIC_9x4 : MenuType.GENERIC_9x6;
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> {
                var menu = new SimChestMenu(type, id, inv, container, rows, kind, this);
                activeMenu = menu;
                return menu;
            }, title));
        }

        private void sync(SimChestMenu menu) {
            menu.setCarried(ItemStack.EMPTY);
            menu.incrementStateId();
            menu.broadcastFullState();
        }

        void openMain(ServerPlayer sp) {
            openMenu(sp, MenuKind.MAIN, 6, Component.literal("Experimentation Table"), c -> fillMain(c, sp));
        }

        void fillMain(Container c, ServerPlayer sp) {
            fillBorder(c, 54);
            // Chronomatron (slot 11)
            if (state.chronoDone) {
                c.setItem(11, item(Items.CLOCK, "§aChronomatron", List.of("§7Test your memory!", "", "§aAlready played this round!")));
            } else {
                c.setItem(11, item(Items.CLOCK, "§aChronomatron", List.of("§7Test your memory!", "", "§eClick to play!")));
            }
            // Superpairs (slot 13)
            var spLore = new ArrayList<String>();
            spLore.add("§7Find matching pairs of rewards!");
            spLore.add("§7Bonus Clicks: §a+" + state.bonusClicks);
            spLore.add("");
            if (state.superpairsDone) {
                spLore.add("§cAlready played! Renew to play again!");
            } else {
                spLore.add("§eClick to play!");
            }
            c.setItem(13, item(Items.ENCHANTING_TABLE, "§dSuperpairs", spLore));
            // Ultrasequencer (slot 15)
            if (state.ultraDone) {
                c.setItem(15, item(Items.GLOWSTONE_DUST, "§eUltrasequencer", List.of("§7Click numbers in order!", "", "§aAlready played this round!")));
            } else {
                c.setItem(15, item(Items.GLOWSTONE_DUST, "§eUltrasequencer", List.of("§7Click numbers in order!", "", "§eClick to play!")));
            }
            // Renew Experiments (slot 31, visible after Superpairs is completed)
            if (state.superpairsDone) {
                var lore = new ArrayList<String>();
                lore.add("§7Purchase §a1 §7additional charge for");
                lore.add("§7the Experimentation Table.");
                lore.add("§7You've renewed " + state.renewalsToday + "/" + ExperimentSimState.MAX_RENEWALS + " charges today!");
                lore.add("");
                lore.add("§7Costs");
                lore.add("§3" + ExperimentSimState.RENEW_XP_COST + " XP Levels");
                lore.add("§7Your XP: " + (sp.experienceLevel >= ExperimentSimState.RENEW_XP_COST ? "§a" : "§c") + sp.experienceLevel);
                int bitsCost = state.nextRenewBitsCost();
                lore.add("§b" + bitsCost + " Bits");
                lore.add("§7Your Bits: " + (state.bits >= bitsCost ? "§a" : "§c") + state.bits);
                lore.add("");
                if (state.renewalsToday >= ExperimentSimState.MAX_RENEWALS) {
                    lore.add("§cMax renewals reached today!");
                } else if (state.bits < bitsCost) {
                    lore.add("§cNot enough Bits!");
                } else if (sp.experienceLevel < ExperimentSimState.RENEW_XP_COST) {
                    lore.add("§cNot enough XP Levels!");
                } else {
                    lore.add("§eClick to purchase!");
                }
                c.setItem(31, item(Items.SUNFLOWER, "§aRenew Experiments", lore));
            }
            // Experience Bottles (slot 48)
            c.setItem(48, item(Items.EXPERIENCE_BOTTLE, "§bExperience Bottles", List.of(
                "§7Quickly consume owned bottles.",
                "§7Normal: §f" + state.normalBottles + "  §7Grand: §f" + state.grandBottles,
                "§7Titanic: §f" + state.titanicBottles + "  §7Colossal: §f" + state.colossalBottles,
                "",
                "§eClick to open!"
            )));
            // Close (slot 49)
            c.setItem(49, item(Items.BARRIER, "§cClose", List.of()));
            // Simulator Status & Reset (slot 50)
            c.setItem(50, item(Items.NETHER_STAR, "§dSimulator Reset", List.of(
                "§7Local Singleplayer Simulator",
                "§7Bits: §b" + state.bits,
                "§7Renewals: §e" + state.renewalsToday + "/" + ExperimentSimState.MAX_RENEWALS,
                "§7Bonus Clicks: §a+" + state.bonusClicks,
                "",
                "§eClick to reset day!"
            )));
        }

        void openChronoStakes(ServerPlayer sp) {
            openMenu(sp, MenuKind.CHRONO_STAKES, 4, Component.literal("Chronomatron Stakes"), c -> {
                fillBorder(c, 36);
                var tiers = ExperimentSimState.ChronoTier.values();
                for (int i = 0; i < tiers.length; i++) {
                    var t = tiers[i];
                    c.setItem(11 + i, item(Items.CLOCK, "§a" + t.itemName, List.of(
                        "§8Chronomatron",
                        "§7Colors on board: §d" + t.colorCount,
                        "§7Max Superpairs Bonus: §a+" + t.maxBonus + " Clicks",
                        "§7Requires: §3" + t.requirement,
                        "",
                        "§eClick to play!"
                    )));
                }
                c.setItem(31, item(Items.ARROW, "§aGo Back", List.of("§7To Experimentation Table")));
            });
        }

        void openUltraStakes(ServerPlayer sp) {
            openMenu(sp, MenuKind.ULTRA_STAKES, 4, Component.literal("Ultrasequencer Stakes"), c -> {
                fillBorder(c, 36);
                var tiers = ExperimentSimState.UltraTier.values();
                for (int i = 0; i < tiers.length; i++) {
                    var t = tiers[i];
                    c.setItem(12 + i, item(Items.GLOWSTONE_DUST, "§e" + t.itemName, List.of(
                        "§8Ultrasequencer",
                        "§7Grid size: §d" + t.cols + "x" + t.rows,
                        "§7Max Superpairs Bonus: §a+" + t.maxBonus + " Clicks",
                        "§7Requires: §3" + t.requirement,
                        "",
                        "§eClick to play!"
                    )));
                }
                c.setItem(31, item(Items.ARROW, "§aGo Back", List.of("§7To Experimentation Table")));
            });
        }

        void openPairsStakes(ServerPlayer sp) {
            openMenu(sp, MenuKind.PAIRS_STAKES, 4, Component.literal("Superpairs Stakes"), c -> {
                fillBorder(c, 36);
                var tiers = ExperimentSimState.PairsTier.values();
                for (int i = 0; i < tiers.length; i++) {
                    var t = tiers[i];
                    boolean afford = sp.experienceLevel >= t.xpCost;
                    c.setItem(10 + i, item(Items.ENCHANTING_TABLE, "§d" + t.itemName, List.of(
                        "§8Superpairs",
                        "§7Board size: §d" + t.boardSize + " slots",
                        "§7Clicks: §a" + (t.baseClicks + state.bonusClicks),
                        "§7Cost: §3" + t.xpCost + " XP Levels",
                        "§7Requires: §3" + t.requirement,
                        "",
                        afford ? "§eClick to play!" : "§cNot enough XP Levels!"
                    )));
                }
                c.setItem(31, item(Items.ARROW, "§aGo Back", List.of("§7To Experimentation Table")));
            });
        }

        void openBottles(ServerPlayer sp) {
            openMenu(sp, MenuKind.BOTTLES, 4, Component.literal("Bottles of Enchanting"), c -> fillBottles(c, sp));
        }

        void fillBottles(Container c, ServerPlayer sp) {
            fillBorder(c, 36);
            int[] slots = {10, 12, 14, 16};
            var types = ExperimentSimState.BottleType.values();
            for (int i = 0; i < types.length; i++) {
                var t = types[i];
                int stock = state.bottleStock(t);
                int after = state.levelAfterBottle(sp.experienceLevel, t);
                var lore = new ArrayList<String>();
                lore.add("§7Level when applied: §3" + after);
                lore.add("§7Owned: §f" + stock);
                lore.add("");
                if (stock > 0) {
                    lore.add("§eClick to consume!");
                } else {
                    lore.add("§c✖ Missing some of the cost!");
                    lore.add("§eClick to buy from Bazaar!");
                }
                var stack = item(Items.EXPERIENCE_BOTTLE, "§b" + t.itemName, lore);
                stack.setCount(Math.clamp(stock, 1, 64));
                if (t == ExperimentSimState.BottleType.TITANIC || t == ExperimentSimState.BottleType.COLOSSAL) {
                    stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                }
                c.setItem(slots[i], stack);
            }
            c.setItem(31, item(Items.ARROW, "§aGo Back", List.of("§7To Experimentation Table")));
        }

        void startChrono(ServerPlayer sp, ExperimentSimState.ChronoTier tier) {
            chronoTier = tier;
            chronoColors = ExperimentSimState.chronoColorPairs(tier);
            chronoSeq.clear();
            chronoEnded = false;
            chronoBestChain = 0;
            chronoFlashTicks = 0;
            chronoFlashColor = -1;
            chronoEndTicks = 0;
            lastGameName = "Chronomatron";
            lastBonusClicks = 0;
            lastBestRound = 0;
            lastWonRewards = List.of();
            openMenu(sp, MenuKind.CHRONOMATRON, 6, Component.literal("Chronomatron (" + tier.itemName.replace(" Experiment", "") + ")"), c -> {
                fillBorder(c, 54);
                startNextChronoRound(c, sp);
            });
        }

        private void startNextChronoRound(Container c, ServerPlayer sp) {
            chronoSeq.add(rng.nextInt(chronoColors.size()));
            chronoShowing = true;
            chronoShowIndex = 0;
            chronoShowTicks = 0;
            chronoInputCursor = 0;
            chronoInputTicks = 0;
            chronoFlashTicks = 0;
            chronoFlashColor = -1;
            renderChronoBoard(c, -1, false);
            c.setItem(4, item(Items.BOOKSHELF, "§aRound: " + chronoSeq.size(), List.of()));
            c.setItem(49, item(Items.GLOWSTONE, "§eRemember the pattern!", List.of()));
            playNote(sp, 0);
        }

        private void renderChronoBoard(Container c, int litColorIndex, boolean glint) {
            for (int i = 0; i < chronoColors.size(); i++) {
                var pair = chronoColors.get(i);
                boolean lit = i == litColorIndex;
                Item it = resolveItem(lit ? pair.terracottaItem() : pair.glassItem());
                var stack = item(it, "§f" + pair.name(), List.of());
                if (lit && glint) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                c.setItem(pair.topSlot(), stack);
                c.setItem(pair.bottomSlot(), stack.copy());
            }
        }

        private void tickChrono(ServerPlayer sp, SimChestMenu menu) {
            var c = menu.getContainer();
            if (chronoEnded) {
                if (--chronoEndTicks <= 0) {
                    menu.transitioning = true;
                    openOver(sp, MenuKind.OVER_MINIGAME);
                }
                return;
            }
            if (chronoShowing) {
                chronoShowTicks++;
                int last = chronoSeq.size() - 1;
                if (chronoShowIndex < last) {
                    if (chronoShowTicks == 1) {
                        int color = chronoSeq.get(chronoShowIndex);
                        renderChronoBoard(c, color, true);
                        playNote(sp, color);
                        sync(menu);
                    } else if (chronoShowTicks == 7) {
                        renderChronoBoard(c, -1, false);
                        sync(menu);
                    } else if (chronoShowTicks >= 10) {
                        chronoShowIndex++;
                        chronoShowTicks = 0;
                    }
                } else {
                    if (chronoShowTicks == 1) {
                        int color = chronoSeq.get(last);
                        renderChronoBoard(c, color, true);
                        playNote(sp, color);
                        sync(menu);
                    } else if (chronoShowTicks == 5) {
                        // Switch slot 49 to CLOCK while keeping the final note lit/glinting (matches real Hypixel capture).
                        chronoShowing = false;
                        chronoInputTicks = 0;
                        chronoInputCursor = 0;
                        chronoFlashColor = chronoSeq.get(last);
                        chronoFlashTicks = 6;
                        c.setItem(49, clockItem(10));
                        sync(menu);
                    }
                }
                return;
            }

            boolean dirty = false;
            if (chronoFlashTicks > 0) {
                chronoFlashTicks--;
                if (chronoFlashTicks == 0) {
                    chronoFlashColor = -1;
                    renderChronoBoard(c, -1, false);
                    dirty = true;
                }
            }
            chronoInputTicks++;
            int secsLeft = 10 - (chronoInputTicks / 20);
            if (secsLeft <= 0) {
                endChrono(sp, menu, false);
                return;
            }
            if (chronoInputTicks % 20 == 0) {
                c.setItem(49, clockItem(secsLeft));
                dirty = true;
            }
            if (dirty) sync(menu);
        }

        private void endChrono(ServerPlayer sp, SimChestMenu menu, boolean completedMax) {
            chronoEnded = true;
            chronoEndTicks = 16;
            lastBestRound = chronoBestChain;
            lastBonusClicks = ExperimentSimState.chronoBonusClicks(chronoTier, chronoBestChain);
            var c = menu.getContainer();
            renderChronoBoard(c, -1, false);
            c.setItem(49, item(Items.BARRIER, "§cExperiment Over!", List.of("§7Chain: §a" + chronoBestChain)));
            play(sp, SoundEvents.VILLAGER_NO, 0.8f, completedMax ? 1.4f : 1.0f);
            sync(menu);
        }

        void startUltra(ServerPlayer sp, ExperimentSimState.UltraTier tier) {
            ultraTier = tier;
            ultraGrid = ExperimentSimState.ultrasequencerSlots(tier);
            ultraSeq.clear();
            ultraRound = 0;
            ultraEnded = false;
            ultraBestSeries = 0;
            ultraEndTicks = 0;
            lastGameName = "Ultrasequencer";
            lastBonusClicks = 0;
            lastBestRound = 0;
            lastWonRewards = List.of();
            openMenu(sp, MenuKind.ULTRASEQUENCER, 6, Component.literal("Ultrasequencer (" + tier.itemName.replace(" Experiment", "") + ")"), c -> {
                fillBorder(c, 54);
                startNextUltraRound(c, sp);
            });
        }

        private void startNextUltraRound(Container c, ServerPlayer sp) {
            ultraRound++;
            ultraSeq.clear();
            var pool = new ArrayList<>(ultraGrid);
            Collections.shuffle(pool, rng);
            int count = Math.min(ultraRound, pool.size());
            for (int i = 0; i < count; i++) ultraSeq.add(pool.get(i));
            ultraShowing = true;
            ultraPhaseTicks = 0;
            ultraCursor = 0;
            c.setItem(4, item(Items.BOOKSHELF, "§aRound: " + ultraRound, List.of()));
            c.setItem(49, item(Items.GLOWSTONE, "§eRemember the pattern!", List.of()));
            for (int slot : ultraGrid) c.setItem(slot, item(resolveItem("minecraft:white_stained_glass_pane"), "", List.of()));
            for (int i = 0; i < ultraSeq.size(); i++) {
                int num = i + 1;
                var dye = item(resolveItem(ULTRA_DYES[i % ULTRA_DYES.length]), "§f" + num, List.of());
                dye.setCount(num);
                c.setItem(ultraSeq.get(i), dye);
            }
            playNote(sp, Math.min(ultraRound, 9));
        }

        private void tickUltra(ServerPlayer sp, SimChestMenu menu) {
            var c = menu.getContainer();
            if (ultraEnded) {
                if (--ultraEndTicks <= 0) {
                    menu.transitioning = true;
                    openOver(sp, MenuKind.OVER_MINIGAME);
                }
                return;
            }
            ultraPhaseTicks++;
            if (ultraShowing) {
                if (ultraPhaseTicks >= 24) {
                    ultraShowing = false;
                    ultraPhaseTicks = 0;
                    for (int slot : ultraGrid) c.setItem(slot, item(resolveItem("minecraft:white_stained_glass_pane"), "", List.of()));
                    c.setItem(49, clockItem(15));
                    sync(menu);
                }
            } else {
                int secsLeft = 15 - (ultraPhaseTicks / 20);
                if (secsLeft <= 0) {
                    endUltra(sp, menu, false);
                    return;
                }
                if (ultraPhaseTicks % 20 == 0) {
                    c.setItem(49, clockItem(secsLeft));
                    sync(menu);
                }
            }
        }

        private void endUltra(ServerPlayer sp, SimChestMenu menu, boolean completedMax) {
            ultraEnded = true;
            ultraEndTicks = 16;
            lastBestRound = ultraBestSeries;
            lastBonusClicks = ExperimentSimState.ultraBonusClicks(ultraTier, ultraBestSeries);
            var c = menu.getContainer();
            c.setItem(49, item(Items.BARRIER, "§cExperiment Over!", List.of("§7Series: §a" + ultraBestSeries)));
            play(sp, SoundEvents.VILLAGER_NO, 0.8f, completedMax ? 1.4f : 1.0f);
            sync(menu);
        }

        void startPairs(ServerPlayer sp, ExperimentSimState.PairsTier tier) {
            pairsTier = tier;
            board = ExperimentSimState.generateSuperpairs(tier, state.bonusClicks, rng);
            pairsResolveTicks = 0;
            pairsEndTicks = 0;
            pairsEnding = false;
            lastGameName = "Superpairs";
            lastBonusClicks = 0;
            lastBestRound = 0;
            lastWonRewards = List.of();
            openMenu(sp, MenuKind.SUPERPAIRS, 6, Component.literal("Superpairs (" + tier.itemName.replace(" Experiment", "") + ")"), this::renderPairs);
        }

        private void renderPairs(Container c) {
            fillBorder(c, 54);
            int rem = board.remainingClicks();
            var infoLore = new ArrayList<String>();
            if (board.isInstantFind()) infoLore.add("§dInstant Find active for next click!");
            var counter = item(Items.BOOKSHELF, "§aRemaining Clicks: " + rem, infoLore);
            counter.setCount(Math.clamp(rem, 1, 64));
            c.setItem(4, counter);
            c.setItem(49, counter.copy());

            String coverName;
            if (board.isResolving()) coverName = "§e?";
            else if (board.isInstantFind()) coverName = "§dNext button is instantly rewarded!";
            else if (board.firstSlot() >= 0) coverName = "§eClick a second button!";
            else coverName = "§eClick any button!";

            for (int slot : board.slots()) {
                var card = board.card(slot);
                if (board.isVisible(slot) && card != null) {
                    var stack = item(resolveItem(card.itemKey()), card.name(), card.lore());
                    if (board.isMatched(slot)) {
                        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                    }
                    c.setItem(slot, stack);
                } else {
                    var cover = item(resolveItem("minecraft:cyan_stained_glass"), coverName, List.of());
                    if (board.isInstantFind()) cover.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                    c.setItem(slot, cover);
                }
            }
        }

        private void tickPairs(ServerPlayer sp, SimChestMenu menu) {
            if (pairsEnding) {
                if (--pairsEndTicks <= 0) {
                    lastWonRewards = board.wonRewards();
                    menu.transitioning = true;
                    openOver(sp, MenuKind.OVER_SUPERPAIRS);
                }
                return;
            }
            if (board.isResolving()) {
                if (--pairsResolveTicks <= 0) {
                    board.finishResolve();
                    renderPairs(menu.getContainer());
                    sync(menu);
                    if (board.remainingClicks() <= 0 || board.allMatched()) {
                        pairsEnding = true;
                        pairsEndTicks = 16;
                    }
                }
            }
        }

        void openOver(ServerPlayer sp, MenuKind kind) {
            boolean superpairs = kind == MenuKind.OVER_SUPERPAIRS;
            String title = superpairs ? "Superpairs Rewards" : "Experiment Over";
            openMenu(sp, kind, 4, Component.literal(title), c -> {
                fillBorder(c, 36);
                if (superpairs) {
                    var lore = new ArrayList<String>();
                    lore.add("§7Rewards found: §d" + lastWonRewards.size());
                    for (int i = 0; i < Math.min(8, lastWonRewards.size()); i++) {
                        lore.add("§7- §f" + lastWonRewards.get(i).name());
                    }
                    lore.add("");
                    lore.add("§eClick to claim!");
                    c.setItem(13, item(Items.CHEST, "§aClaim Rewards", lore));
                } else {
                    c.setItem(13, item(Items.EMERALD_BLOCK, "§aClaim Rewards", List.of(
                        "§7Game: §f" + lastGameName,
                        "§7Best: §a" + lastBestRound,
                        "§7Superpairs Bonus: §a+" + lastBonusClicks + " Clicks",
                        "",
                        "§eClick to claim!"
                    )));
                    c.setItem(15, item(resolveItem("minecraft:red_terracotta"), "§cDecline", List.of("§7Skip rewards.", "", "§cClick to decline!")));
                }
            });
        }

        boolean onClick(ServerPlayer sp, SimChestMenu menu, int slot) {
            switch (menu.kind) {
                case MAIN -> {
                    if (slot == 11 && !state.chronoDone) { openChronoStakes(sp); return true; }
                    if (slot == 13 && !state.superpairsDone) { openPairsStakes(sp); return true; }
                    if (slot == 15 && !state.ultraDone) { openUltraStakes(sp); return true; }
                    if (slot == 31 && state.superpairsDone) {
                        int xpCost = state.tryRenew(sp.experienceLevel);
                        if (xpCost > 0) {
                            sp.giveExperienceLevels(-xpCost);
                            play(sp, SoundEvents.PLAYER_LEVELUP, 0.7f, 1.2f);
                        } else {
                            play(sp, SoundEvents.VILLAGER_NO, 0.7f, 1.0f);
                        }
                        fillMain(menu.getContainer(), sp);
                        sync(menu);
                        return false;
                    }
                    if (slot == 48) { openBottles(sp); return true; }
                    if (slot == 49) { sp.closeContainer(); return true; }
                    if (slot == 50) {
                        state.resetDay();
                        play(sp, SoundEvents.UI_BUTTON_CLICK.value(), 0.7f, 1.2f);
                        fillMain(menu.getContainer(), sp);
                        sync(menu);
                        return false;
                    }
                    return false;
                }
                case CHRONO_STAKES -> {
                    var tiers = ExperimentSimState.ChronoTier.values();
                    if (slot >= 11 && slot < 11 + tiers.length) {
                        startChrono(sp, tiers[slot - 11]);
                        return true;
                    }
                    if (slot == 31) { openMain(sp); return true; }
                    return false;
                }
                case ULTRA_STAKES -> {
                    var tiers = ExperimentSimState.UltraTier.values();
                    if (slot >= 12 && slot < 12 + tiers.length) {
                        startUltra(sp, tiers[slot - 12]);
                        return true;
                    }
                    if (slot == 31) { openMain(sp); return true; }
                    return false;
                }
                case PAIRS_STAKES -> {
                    var tiers = ExperimentSimState.PairsTier.values();
                    if (slot >= 10 && slot < 10 + tiers.length) {
                        var tier = tiers[slot - 10];
                        if (sp.experienceLevel >= tier.xpCost) {
                            sp.giveExperienceLevels(-tier.xpCost);
                            startPairs(sp, tier);
                            return true;
                        }
                        play(sp, SoundEvents.VILLAGER_NO, 0.7f, 1.0f);
                        return false;
                    }
                    if (slot == 31) { openMain(sp); return true; }
                    return false;
                }
                case BOTTLES -> {
                    if (slot == 31) { openMain(sp); return true; }
                    int[] slots = {10, 12, 14, 16};
                    var types = ExperimentSimState.BottleType.values();
                    for (int i = 0; i < slots.length; i++) {
                        if (slot == slots[i]) {
                            int after = state.consumeBottle(types[i], sp.experienceLevel);
                            if (after >= 0) {
                                sp.setExperienceLevels(after);
                                play(sp, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 1.0f);
                                fillBottles(menu.getContainer(), sp);
                                sync(menu);
                            } else {
                                play(sp, SoundEvents.VILLAGER_NO, 0.7f, 1.0f);
                            }
                            return false;
                        }
                    }
                    return false;
                }
                case CHRONOMATRON -> {
                    if (chronoShowing || chronoEnded) return false;
                    int clickedColor = -1;
                    for (int i = 0; i < chronoColors.size(); i++) {
                        if (chronoColors.get(i).contains(slot)) { clickedColor = i; break; }
                    }
                    if (clickedColor < 0) return false;
                    int expected = chronoSeq.get(chronoInputCursor);
                    if (clickedColor != expected) {
                        endChrono(sp, menu, false);
                        return false;
                    }
                    playNote(sp, clickedColor);
                    chronoInputCursor++;
                    if (chronoInputCursor >= chronoSeq.size()) {
                        chronoBestChain = Math.max(chronoBestChain, chronoSeq.size());
                        if (chronoSeq.size() >= 15) {
                            endChrono(sp, menu, true);
                        } else {
                            startNextChronoRound(menu.getContainer(), sp);
                            sync(menu);
                        }
                    } else {
                        // Toggle cell state so SequenceExperiment always observes a change, even for consecutive identical notes.
                        boolean wasLit = chronoFlashColor == clickedColor && chronoFlashTicks > 0;
                        if (wasLit) {
                            chronoFlashColor = -1;
                            chronoFlashTicks = 0;
                            renderChronoBoard(menu.getContainer(), -1, false);
                        } else {
                            chronoFlashColor = clickedColor;
                            chronoFlashTicks = 1;
                            renderChronoBoard(menu.getContainer(), clickedColor, true);
                        }
                        sync(menu);
                    }
                    return false;
                }
                case ULTRASEQUENCER -> {
                    if (ultraShowing || ultraEnded || !ultraGrid.contains(slot)) return false;
                    int expectedSlot = ultraSeq.get(ultraCursor);
                    if (slot != expectedSlot) {
                        endUltra(sp, menu, false);
                        return false;
                    }
                    int num = ultraCursor + 1;
                    var dye = item(resolveItem(ULTRA_DYES[ultraCursor % ULTRA_DYES.length]), "§f" + num, List.of());
                    dye.setCount(num);
                    dye.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                    menu.getContainer().setItem(slot, dye);
                    playNote(sp, Math.min(num, 9));
                    ultraCursor++;
                    if (ultraCursor >= ultraSeq.size()) {
                        ultraBestSeries = Math.max(ultraBestSeries, ultraRound);
                        if (ultraRound >= 20) {
                            endUltra(sp, menu, true);
                        } else {
                            startNextUltraRound(menu.getContainer(), sp);
                            sync(menu);
                        }
                    } else {
                        sync(menu);
                    }
                    return false;
                }
                case SUPERPAIRS -> {
                    if (pairsEnding || board.isResolving()) return false;
                    var outcome = board.click(slot);
                    if (outcome == ExperimentSimState.ClickOutcome.IGNORED) return false;
                    if (outcome == ExperimentSimState.ClickOutcome.MATCHED_PAIR || outcome == ExperimentSimState.ClickOutcome.INSTANT_MATCHED) {
                        play(sp, SoundEvents.PLAYER_LEVELUP, 0.5f, 1.5f);
                    } else if (outcome == ExperimentSimState.ClickOutcome.POWERUP_BONUS || outcome == ExperimentSimState.ClickOutcome.POWERUP_INSTANT) {
                        play(sp, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 1.4f);
                    } else if (outcome == ExperimentSimState.ClickOutcome.MISMATCH_RESOLVING) {
                        pairsResolveTicks = 10;
                        play(sp, SoundEvents.UI_BUTTON_CLICK.value(), 0.7f, 0.8f);
                    } else {
                        play(sp, SoundEvents.UI_BUTTON_CLICK.value(), 0.7f, 1.2f);
                    }
                    renderPairs(menu.getContainer());
                    sync(menu);
                    if (!board.isResolving() && (board.remainingClicks() <= 0 || board.allMatched())) {
                        pairsEnding = true;
                        pairsEndTicks = 16;
                    }
                    return false;
                }
                case OVER_MINIGAME -> {
                    if (slot == 13 || slot == 15) {
                        boolean claimed = slot == 13;
                        if (lastGameName.equals("Chronomatron")) state.chronoDone = true;
                        else if (lastGameName.equals("Ultrasequencer")) state.ultraDone = true;
                        if (claimed) {
                            state.bonusClicks += lastBonusClicks;
                            play(sp, SoundEvents.PLAYER_LEVELUP, 0.7f, 1.2f);
                            sp.sendSystemMessage(UiText.of("experiments.sim.claimed_minigame", lastGameName, lastBestRound, lastBonusClicks));
                        }
                        menu.transitioning = true;
                        sp.closeContainer();
                        return true;
                    }
                    return false;
                }
                case OVER_SUPERPAIRS -> {
                    if (slot == 13) {
                        state.superpairsDone = true;
                        state.bonusClicks = 0;
                        play(sp, SoundEvents.PLAYER_LEVELUP, 0.7f, 1.2f);
                        sp.sendSystemMessage(UiText.of("experiments.sim.claimed_superpairs", lastWonRewards.size()));
                        menu.transitioning = true;
                        sp.closeContainer();
                        return true;
                    }
                    return false;
                }
            }
            return false;
        }
    }

    private static void fillBorder(Container c, int size) {
        var pane = item(resolveItem("minecraft:black_stained_glass_pane"), "", List.of());
        for (int i = 0; i < size; i++) c.setItem(i, pane.copy());
    }

    private static ItemStack clockItem(int seconds) {
        int s = Math.clamp(seconds, 1, 64);
        var stack = item(Items.CLOCK, "§aTimer: " + s + "s", List.of());
        stack.setCount(s);
        return stack;
    }

    private static void play(ServerPlayer sp, net.minecraft.sounds.SoundEvent event, float volume, float pitch) {
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), event, SoundSource.PLAYERS, volume, pitch);
    }

    private static void playNote(ServerPlayer sp, int index) {
        float pitch = (float) Math.pow(2.0, ((index % 12) - 6) / 12.0);
        play(sp, SoundEvents.NOTE_BLOCK_PLING.value(), 0.6f, pitch);
    }

    private static Item resolveItem(String itemKey) {
        var id = Identifier.tryParse(itemKey);
        if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
            return BuiltInRegistries.ITEM.getValue(id);
        }
        return Items.PAPER;
    }

    private static ItemStack item(Item item, String name, List<String> lore) {
        var stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        if (lore != null && !lore.isEmpty()) {
            stack.set(DataComponents.LORE, new ItemLore(lore.stream().map(line -> (Component) Component.literal(line)).toList()));
        }
        return stack;
    }
}
