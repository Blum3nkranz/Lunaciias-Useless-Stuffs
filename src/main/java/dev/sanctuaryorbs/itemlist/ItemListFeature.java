package dev.sanctuaryorbs.itemlist;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.slf4j.*;

/**
 * Standalone native NEU-style Item List coordinator (no REI dependency). Manages NEU-REPO loading,
 * background ItemStack conversion, search indexing, live market price service, recipe history,
 * hotkeys, and Wiki / InfoPane actions.
 */
public final class ItemListFeature {
    public static final Logger LOG = LoggerFactory.getLogger("lus-itemlist");

    @FunctionalInterface
    public interface HoverProvider {
        ItemStack hovered(Screen screen, double x, double y);
    }

    private static HoverProvider hover = (s, x, y) -> ItemStack.EMPTY;
    private static BooleanSupplier skyblock = () -> false;
    public static volatile ItemListConfig config = new ItemListConfig();

    public static KeyMapping keyRecipe,
            keyUsage,
            keyFavourite,
            keyToggle,
            keyClosePanes,
            keyPrevRecipe,
            keyNextRecipe,
            keyAhBz,
            keyGive;

    private static volatile NeuData data;
    private static volatile NeuSearchIndex searchIndex = NeuSearchIndex.build(null);
    private static volatile Map<String, ItemStack> stacks = Map.of();
    private static volatile String status = "", error = "", repoSource = "";
    private static volatile long catalogRevision = 1;

    private record LoadedRepo(NeuData data, NeuSearchIndex index, String sourceLabel) {}

    private record Converted(
            RegistryAccess registry,
            LoadedRepo source,
            Map<String, ItemStack> items,
            long millis) {}

    private static CompletableFuture<LoadedRepo> loading;
    private static CompletableFuture<Converted> converting;
    private static LoadedRepo pending;
    private static final java.util.concurrent.atomic.AtomicInteger conversionProgress =
            new java.util.concurrent.atomic.AtomicInteger();
    private static volatile boolean needsReconvert;
    private static boolean initialized, attempted;
    private static RegistryAccess registryOwner;
    private static long lastPriceRevision = -1;
    private static long lastHotkeyMs = 0;

    private static volatile Set<String> favouriteSet = Set.of();

    private static final RecipeHistory<ItemRecipeScreen.RecipeView> recipeHistory =
            new RecipeHistory<>();
    private static Screen recipeRootParent;

    private static final RecipeHistory<String> priceHistoryNav = new RecipeHistory<>();
    private static Screen priceHistoryRootParent;

    private static Path cache() {
        return FabricLoader.getInstance().getConfigDir().resolve("lus-item-list/repository.zip");
    }

    public static void init(BooleanSupplier onSkyblock) {
        if (initialized) return;
        initialized = true;
        skyblock = onSkyblock;
        config = ItemListConfig.load();
        syncFavourites();
        ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
            if (stack == null || stack.isEmpty() || lines == null) return;
            if (config.supercraftCalculator && !lines.isEmpty()) {
                var rawLines = new ArrayList<String>(lines.size());
                for (var c : lines) rawLines.add(c.getString());
                var analysis = SupercraftTooltip.analyze(rawLines, data, prices());
                if (analysis != null) {
                    for (String line : SupercraftTooltip.formatLines(analysis, isZh())) {
                        lines.add(line.isEmpty() ? Component.empty() : NeuItemBuilder.legacy(line));
                    }
                }
            }
            if (!config.tooltipPrices || !config.fetchPrices) return;
            appendPriceLines(stack, lines);
        });
        if (config.enabled) load(false);
    }

    public static void initKeys(KeyMapping.Category category) {
        keyRecipe =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.recipe",
                                InputConstants.KEY_R,
                                category));
        keyUsage =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.usage",
                                InputConstants.KEY_U,
                                category));
        keyFavourite =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.favourite",
                                InputConstants.KEY_F,
                                category));
        keyPrevRecipe =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.prev_recipe",
                                InputConstants.KEY_LBRACKET,
                                category));
        keyNextRecipe =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.next_recipe",
                                InputConstants.KEY_RBRACKET,
                                category));
        keyToggle =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.toggle",
                                InputConstants.UNKNOWN.getValue(),
                                category));
        keyClosePanes =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.close",
                                InputConstants.UNKNOWN.getValue(),
                                category));
        keyAhBz =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.ah_bz",
                                InputConstants.UNKNOWN.getValue(),
                                category));
        keyGive =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.itemlist.give",
                                InputConstants.UNKNOWN.getValue(),
                                category));
    }

    public static void setHoverProvider(HoverProvider value) {
        hover = Objects.requireNonNull(value);
    }

    public static ItemStack hovered(Screen screen, double x, double y) {
        return hover.hovered(screen, x, y);
    }

    public static boolean onSkyblock() {
        return skyblock.getAsBoolean();
    }

    public static NeuData data() {
        return data;
    }

    public static NeuSearchIndex searchIndex() {
        return searchIndex;
    }

    public static Map<String, ItemStack> stacks() {
        return stacks;
    }

    public static MarketPrices prices() {
        return config.fetchPrices ? MarketPriceService.snapshot() : MarketPrices.EMPTY;
    }

    public static String error() {
        return error;
    }

    public static String status() {
        return status;
    }

    public static long catalogRevision() {
        return catalogRevision;
    }

    public static void bumpCatalog() {
        catalogRevision++;
    }

    public static boolean busy() {
        return loading != null || converting != null || pending != null;
    }

    public static int converted() {
        return converting == null ? stacks.size() : conversionProgress.get();
    }

    public static int total() {
        return pending == null ? (data == null ? 0 : data.items.size()) : pending.data.items.size();
    }

    public static boolean isZh() {
        return dev.sanctuaryorbs.ui.UiText.isZh();
    }

    public static Component label(String zh, String en) {
        return dev.sanctuaryorbs.ui.UiText.literal(zh, en);
    }

    public static String text(String zh, String en) {
        return dev.sanctuaryorbs.ui.UiText.pick(zh, en);
    }

    public static String liveStatusText() {
        boolean zh = isZh();
        if (loading != null) return zh ? "正在下载/解析物品库…" : "Loading NEU repository…";
        if (converting != null || pending != null) {
            return (zh ? "正在转换物品: " : "Converting items: ") + converted() + "/" + total();
        }
        if (!error.isEmpty()) return (zh ? "加载失败: " : "Load failed: ") + error;
        if (data == null)
            return zh ? "尚未加载（开启后自动加载）" : "Not loaded (loads automatically when enabled)";
        var p = prices();
        String priceInfo =
                config.fetchPrices
                        ? (p.hasData()
                                ? (zh ? " | 行情已同步" : " | Prices synced")
                                : (zh ? " | 行情加载中…" : " | Syncing prices…"))
                        : (zh ? " | 行情已关闭" : " | Prices off");
        String srcInfo = repoSource.isEmpty() ? "" : (" [" + repoSource + "]");
        return (zh ? "已就绪: " : "Ready: ")
                + stacks.size()
                + (zh ? " 物品, " : " items, ")
                + data.recipes.size()
                + (zh ? " 配方" : " recipes")
                + srcInfo
                + priceInfo;
    }

    public static void setEnabled(boolean enabled) {
        config.enabled = enabled;
        config.save();
        if (enabled && data == null && !busy()) attempted = false;
        if (!enabled) {
            ItemInfoPane.close();
            ItemListOverlay.resetTransientState();
        }
        bumpCatalog();
    }

    public static void setCollapseVariants(boolean v) {
        config.collapseVariants = v;
        config.save();
        bumpCatalog();
    }

    public static void setOfficialTextures(boolean v) {
        config.officialTextures = v;
        config.save();
        needsReconvert = true;
    }

    public static void setRightClickWiki(boolean v) {
        config.rightClickWiki = v;
        config.save();
    }

    public static void setShowVanillaItems(boolean v) {
        config.showVanillaItems = v;
        config.save();
        bumpCatalog();
    }

    public static void setAlwaysShowMonsters(boolean v) {
        config.alwaysShowMonsters = v;
        config.save();
        bumpCatalog();
    }

    public static void setFetchPrices(boolean v) {
        config.fetchPrices = v;
        config.save();
        if (v) MarketPriceService.forceRefresh();
        bumpCatalog();
    }

    public static void setTooltipPrices(boolean v) {
        config.tooltipPrices = v;
        config.save();
    }

    public static void setCompactTooltipPrices(boolean v) {
        config.compactTooltipPrices = v;
        config.save();
    }

    public static void onResourcesReloaded() {
        needsReconvert = true;
    }

    public static void reloadConfig() {
        config = ItemListConfig.load();
        syncFavourites();
        needsReconvert = true;
        bumpCatalog();
    }

    private static void syncFavourites() {
        favouriteSet =
                (config == null || config.favourites == null || config.favourites.isEmpty())
                        ? Set.of()
                        : Set.copyOf(config.favourites);
    }

    private static boolean betterInputNeedsCatalog() {
        return dev.sanctuaryorbs.OrbHudClient.config != null
                && dev.sanctuaryorbs.OrbHudClient.config.betterInput != null
                && dev.sanctuaryorbs.OrbHudClient.config.betterInput.enabled;
    }

    public static void tick() {
        if (!initialized) return;
        var mc = Minecraft.getInstance();
        if ((config.fetchPrices && (config.enabled || config.tooltipPrices))
                || betterInputNeedsCatalog()
                || dev.sanctuaryorbs.shards.ShardFusionService.needsMarketSync()) {
            MarketPriceService.tick(true);
            long pr = MarketPriceService.revision();
            if (pr != lastPriceRevision) {
                lastPriceRevision = pr;
                if (NeuCatalogFilter.SortMode.parse(config.sortMode)
                        == NeuCatalogFilter.SortMode.VALUE) {
                    bumpCatalog();
                }
            }
        }
        if (!config.enabled && !betterInputNeedsCatalog()) return;

        if (!attempted) load(false);

        if (loading != null && loading.isDone()) {
            try {
                pending = loading.join();
                MarketPriceService.setBazaarAliases(pending.data.shardBazaarByNeuId);
                status = "converting";
                error = "";
                LOG.info(
                        "Item List loaded {} source items and {} recipes",
                        pending.data.items.size(),
                        pending.data.recipes.size());
            } catch (CompletionException e) {
                error = e.getCause() == null ? e.toString() : e.getCause().getMessage();
                status = "failed";
                LOG.warn("Item List data load failed; retaining previous catalogue", e.getCause());
            } finally {
                loading = null;
            }
        }

        if (mc.level == null) return;

        if (converting != null && converting.isDone()) {
            try {
                var result = converting.join();
                if (result.registry() == mc.level.registryAccess()) {
                    registryOwner = result.registry();
                    data = result.source().data();
                    MarketPriceService.setBazaarAliases(data.shardBazaarByNeuId);
                    searchIndex = result.source().index();
                    repoSource = result.source().sourceLabel();
                    stacks = result.items();
                    pending = null;
                    status = "ready";
                    bumpCatalog();
                    LOG.info(
                            "Item List ready: {} items converted in {} ms",
                            stacks.size(),
                            result.millis());
                }
            } catch (CompletionException e) {
                status = "failed";
                error = String.valueOf(e.getCause());
                pending = null;
                LOG.warn("Item List conversion failed; retaining previous catalogue", e.getCause());
            } finally {
                converting = null;
            }
        }

        if (converting == null) {
            if (pending == null
                    && data != null
                    && (registryOwner != mc.level.registryAccess() || needsReconvert)) {
                needsReconvert = false;
                pending = new LoadedRepo(data, searchIndex, repoSource);
            }
            if (pending != null) {
                var source = pending;
                var registry = mc.level.registryAccess();
                var ops = registry.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
                var modelSnapshot = HypixelItemModels.snapshot();
                boolean useOfficial = config.officialTextures;
                conversionProgress.set(0);
                status = "converting";
                converting =
                        CompletableFuture.supplyAsync(() -> {
                            long start = System.nanoTime();
                            var items =
                                    new ConcurrentHashMap<String, ItemStack>(
                                            source.data.items.size() * 2);
                            source.data.items.values().parallelStream()
                                    .forEach(item -> {
                                        items.put(
                                                item.id(),
                                                NeuItemBuilder.build(
                                                        item,
                                                        source.data,
                                                        ops,
                                                        modelSnapshot,
                                                        useOfficial));
                                        conversionProgress.incrementAndGet();
                                    });
                            return new Converted(
                                    registry,
                                    source,
                                    Collections.unmodifiableMap(items),
                                    (System.nanoTime() - start) / 1_000_000);
                        });
            }
        }
    }

    public static void refresh() {
        if (config.fetchPrices) MarketPriceService.forceRefresh();
        load(true);
    }

    public static synchronized void load(boolean refresh) {
        if (busy() || !refresh && data != null) return;
        attempted = true;
        status = "loading";
        error = "";
        loading =
                CompletableFuture.supplyAsync(() -> {
                    try {
                        // 1. Prefer SkyHanni's auto-updated local NEU repository
                        // (<gameDir>/skyhanni/neurepo), read-only.
                        Path skyhanniRepo =
                                FabricLoader.getInstance().getGameDir().resolve("skyhanni/neurepo");
                        if (Files.isDirectory(skyhanniRepo.resolve("items"))) {
                            try {
                                var loaded = NeuData.readDirectory(skyhanniRepo);
                                LOG.info(
                                        "Item List loaded {} items directly from SkyHanni neurepo",
                                        loaded.items.size());
                                return new LoadedRepo(
                                        loaded, NeuSearchIndex.build(loaded), "SkyHanni");
                            } catch (IOException e) {
                                LOG.warn(
                                        "SkyHanni neurepo unavailable; trying fallback sources", e);
                            }
                        }
                        // 2. Reuse Skyblocker's local NEU repository
                        // (<configDir>/skyblocker/item-repo) if present.
                        Path skyblockerRepo =
                                FabricLoader.getInstance()
                                        .getConfigDir()
                                        .resolve("skyblocker/item-repo");
                        if (Files.isDirectory(skyblockerRepo.resolve("items"))) {
                            try {
                                var loaded = NeuData.readDirectory(skyblockerRepo);
                                LOG.info(
                                        "Item List loaded {} items directly from Skyblocker"
                                                + " item-repo",
                                        loaded.items.size());
                                return new LoadedRepo(
                                        loaded, NeuSearchIndex.build(loaded), "Skyblocker");
                            } catch (IOException e) {
                                LOG.warn(
                                        "Local Skyblocker NEU data unavailable; trying LUS cache /"
                                                + " download",
                                        e);
                            }
                        }
                        // 3. Fallback to LUS cached zip or fresh GitHub download.
                        Path path = cache();
                        NeuData loaded;
                        if (!refresh && Files.isRegularFile(path)) {
                            loaded = NeuData.readZip(path);
                            return new LoadedRepo(
                                    loaded, NeuSearchIndex.build(loaded), "Selene Cache");
                        }
                        Files.createDirectories(path.getParent());
                        Path temporary =
                                Files.createTempFile(path.getParent(), "download-", ".zip");
                        try {
                            var request =
                                    HttpRequest.newBuilder(
                                                    URI.create(
                                                            "https://codeload.github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/zip/refs/heads/master"))
                                            .timeout(Duration.ofMinutes(3))
                                            .header("User-Agent", ItemListHttp.userAgent())
                                            .build();
                            var response =
                                    ItemListHttp.client()
                                            .send(
                                                    request,
                                                    HttpResponse.BodyHandlers.ofInputStream());
                            try (var input = response.body();
                                    var output = Files.newOutputStream(temporary)) {
                                if (response.statusCode() != 200)
                                    throw new IOException(
                                            "Repository HTTP " + response.statusCode());
                                byte[] buffer = new byte[65536];
                                long totalBytes = 0;
                                int read;
                                while ((read = input.read(buffer)) >= 0) {
                                    totalBytes += read;
                                    if (totalBytes > 512L * 1024 * 1024)
                                        throw new IOException(
                                                "Repository download exceeds 512 MiB");
                                    output.write(buffer, 0, read);
                                }
                            }
                            loaded = NeuData.readZip(temporary);
                            dev.sanctuaryorbs.core.AtomicFiles.moveReplacing(temporary, path);
                        } finally {
                            Files.deleteIfExists(temporary);
                        }
                        return new LoadedRepo(
                                loaded, NeuSearchIndex.build(loaded), "Selene Cache");
                    } catch (Exception e) {
                        throw new CompletionException(e);
                    }
                });
    }

    public static ItemStack stackFor(String neuId) {
        if (neuId == null || neuId.isEmpty()) return ItemStack.EMPTY;
        if ("SKYBLOCK_COIN".equals(neuId)) return coinStack(1);
        var stack = stacks.get(neuId);
        return stack == null ? NeuItemBuilder.error(neuId) : stack;
    }

    public static ItemStack ingredientStack(NeuData.Ingredient ing) {
        if (ing == null || ing.id().isEmpty()) return ItemStack.EMPTY;
        if ("SKYBLOCK_COIN".equals(ing.id())) return coinStack(ing.amount());
        var base = stacks.get(ing.id());
        if (base == null) return NeuItemBuilder.error(ing.id());
        return base.copyWithCount(1);
    }

    private static ItemStack coinStack(double amount) {
        var coins = new ItemStack(Items.GOLD_NUGGET);
        coins.set(
                DataComponents.CUSTOM_NAME,
                Component.literal("SkyBlock Coins").withColor(0xffaa00));
        coins.set(
                DataComponents.LORE,
                new ItemLore(
                        List.of(
                                Component.literal(MarketPrices.formatCoins(amount))
                                        .withColor(0xffffcc55))));
        return coins;
    }

    public static boolean isFavourite(String neuId) {
        return neuId != null && favouriteSet.contains(neuId);
    }

    public static void toggleFavourite(String neuId) {
        if (neuId == null || neuId.isBlank()) return;
        if (config.favourites == null) config.favourites = new ArrayList<>();
        if (!config.favourites.remove(neuId)) config.favourites.add(neuId);
        syncFavourites();
        config.save();
        bumpCatalog();
    }

    public static boolean openItemAction(String neuId) {
        if (neuId == null || neuId.isBlank() || data == null) return false;
        var item = data.items.get(neuId);
        if (item != null && "viewpotion".equalsIgnoreCase(item.clickCommand())) {
            var mc = Minecraft.getInstance();
            if (mc.getConnection() != null && onSkyblock()) {
                String potionName =
                        neuId.split(";")[0].replace("POTION_", "").toLowerCase(Locale.ROOT);
                mc.getConnection().sendCommand("viewpotion " + potionName);
                return true;
            }
        }
        return openRecipes(neuId);
    }

    public static boolean openRecipes(String neuId) {
        return openRecipeView(neuId, false);
    }

    public static boolean openUsages(String neuId) {
        return openRecipeView(neuId, true);
    }

    public static boolean openRecipesDebounced(String neuId) {
        long now = System.currentTimeMillis();
        if (now - lastHotkeyMs < 200) return false;
        lastHotkeyMs = now;
        return openRecipes(neuId);
    }

    public static boolean openUsagesDebounced(String neuId) {
        long now = System.currentTimeMillis();
        if (now - lastHotkeyMs < 200) return false;
        lastHotkeyMs = now;
        return openUsages(neuId);
    }

    private static boolean openRecipeView(String neuId, boolean usages) {
        return openRecipeView(neuId, usages, ShardRecipes.useFusion(data, neuId, usages));
    }

    static boolean openShardSources(String neuId) {
        return openRecipeView(neuId, false, false);
    }

    private static boolean openRecipeView(String neuId, boolean usages, boolean fusion) {
        if (neuId == null || neuId.isBlank() || data == null) return false;
        var list =
                (usages ? data.usagesByInput : data.recipesByOutput).getOrDefault(neuId, List.of());
        if (list.isEmpty() && !fusion) return false;
        if (fusion) ItemInfoPane.close();
        var mc = Minecraft.getInstance();
        Screen current = mc.gui.screen();
        if (!(current instanceof ItemRecipeScreen)) {
            recipeRootParent = current;
            recipeHistory.clear();
        }
        var view = new ItemRecipeScreen.RecipeView(neuId, usages, list, 0, 0, fusion);
        recipeHistory.push(view);
        mc.gui.setScreen(new ItemRecipeScreen(recipeRootParent, view));
        return true;
    }

    public static boolean canNavigateBack() {
        return recipeHistory.canGoBack();
    }

    public static boolean canNavigateForward() {
        return recipeHistory.canGoForward();
    }

    public static boolean navigateBack() {
        var prev = recipeHistory.back();
        if (prev == null) return false;
        Minecraft.getInstance().gui.setScreen(new ItemRecipeScreen(recipeRootParent, prev));
        return true;
    }

    public static boolean navigateForward() {
        var next = recipeHistory.forward();
        if (next == null) return false;
        Minecraft.getInstance().gui.setScreen(new ItemRecipeScreen(recipeRootParent, next));
        return true;
    }

    public static boolean openPriceHistory(String neuId) {
        if (neuId == null || neuId.isBlank() || "SKYBLOCK_MENU".equals(neuId)) return false;
        var mc = Minecraft.getInstance();
        Screen current = mc.gui.screen();
        if (!(current instanceof PriceHistoryScreen)) {
            priceHistoryRootParent = current;
            priceHistoryNav.clear();
        }
        if (!neuId.equals(priceHistoryNav.current())) {
            priceHistoryNav.push(neuId);
        }
        ItemInfoPane.close();
        mc.gui.setScreen(new PriceHistoryScreen(priceHistoryRootParent, neuId));
        return true;
    }

    public static boolean canPriceHistoryBack() {
        return priceHistoryNav.canGoBack();
    }

    public static boolean canPriceHistoryForward() {
        return priceHistoryNav.canGoForward();
    }

    public static boolean priceHistoryBack() {
        String prev = priceHistoryNav.back();
        if (prev == null) return false;
        Minecraft.getInstance().gui.setScreen(new PriceHistoryScreen(priceHistoryRootParent, prev));
        return true;
    }

    public static boolean priceHistoryForward() {
        String next = priceHistoryNav.forward();
        if (next == null) return false;
        Minecraft.getInstance().gui.setScreen(new PriceHistoryScreen(priceHistoryRootParent, next));
        return true;
    }

    public static void openInfoOrWiki(String neuId) {
        if (neuId == null || neuId.isBlank()) return;
        if (config.rightClickWiki) {
            openWikiById(neuId);
        } else {
            ItemInfoPane.open(neuId);
        }
    }

    public static void openAhBz(String neuId, ItemStack stack) {
        var mc = Minecraft.getInstance();
        if (mc.getConnection() == null || !onSkyblock()) return;
        String id = (neuId != null && !neuId.isEmpty()) ? neuId : ItemIdentity.neuId(stack);
        if (id.isEmpty()) return;
        var item = data != null ? data.items.get(id) : null;
        String displayName =
                item != null
                        ? item.cleanName()
                        : (stack != null && !stack.isEmpty()
                                ? NeuData.stripFormatting(stack.getHoverName().getString())
                                : id);
        String cleanName = displayName.replaceFirst("^\\[Lvl?\\s*[^\\]]+]\\s*", "").trim();
        String bookTitle = item != null ? NeuData.enchantedBookTitleLine(item) : "";
        if (!bookTitle.isEmpty()) {
            String firstLore = NeuData.stripFormatting(bookTitle).trim();
            int sp = firstLore.lastIndexOf(' ');
            String bookName = sp > 0 ? firstLore.substring(0, sp) : firstLore;
            mc.getConnection().sendCommand("bz " + bookName);
        } else if (prices().bazaar(id) != null) {
            mc.getConnection().sendCommand("bz " + cleanName);
        } else {
            mc.getConnection().sendCommand("ahs " + cleanName);
        }
    }

    public static boolean giveCreative(String neuId) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.getAbilities().instabuild) return false;
        var stack = stackFor(neuId);
        if (stack.isEmpty()) return false;
        mc.player.getInventory().add(stack.copy());
        return true;
    }

    public static void appendPriceLines(ItemStack stack, List<Component> tooltip) {
        if (stack == null || stack.isEmpty() || tooltip == null) return;
        var prices = prices();
        if (!prices.hasData()) return;
        String id = ItemIdentity.priceId(stack, prices);
        if (id.isEmpty()) return;
        // Avoid double-appending if tooltip already has our NEU price lines
        for (var c : tooltip) {
            String s = c.getString();
            if (s.startsWith("Bazaar Buy:")
                    || s.startsWith("BZ: ")
                    || s.startsWith("BZ Insta: ")
                    || s.startsWith("Lowest BIN")
                    || s.startsWith("AVG Lowest BIN")
                    || s.startsWith("AH Price")
                    || s.startsWith("Raw Craft Cost:")
                    || s.startsWith("Cheapest Fusion:")
                    || s.startsWith("Modifiers:")
                    || s.startsWith("词条总价:")
                    || s.startsWith("Total Value:")
                    || s.startsWith("装备总价:")) {
                return;
            }
        }
        var cleanLore = new ArrayList<String>(tooltip.size());
        for (var c : tooltip) cleanLore.add(NeuData.stripFormatting(c.getString()));
        var mc = Minecraft.getInstance();
        boolean shiftHeld = mc != null && mc.hasShiftDown();
        boolean gear = GearModifierValuation.isGear(stack, cleanLore, id, data);
        if (gear) {
            var lines =
                    prices.formatTooltipLines(
                            id, data, 1, false, false, config.compactTooltipPrices);
            var modResult = GearModifierValuation.evaluate(stack, id, data, prices);
            var modLines =
                    GearModifierValuation.formatLines(
                            modResult, shiftHeld, isZh(), config.compactTooltipPrices);
            if (!lines.isEmpty()) {
                for (String line : lines) {
                    tooltip.add(line.isEmpty() ? Component.empty() : NeuItemBuilder.legacy(line));
                }
            } else if (!modLines.isEmpty()) {
                tooltip.add(Component.empty());
            }
            for (String line : modLines) {
                tooltip.add(line.isEmpty() ? Component.empty() : NeuItemBuilder.legacy(line));
            }
            return;
        }
        boolean enchantedBook =
                stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)
                        || (!cleanLore.isEmpty()
                                && cleanLore.getFirst().trim().equalsIgnoreCase("Enchanted Book"));
        int maxStack = enchantedBook ? 1 : stack.getOrDefault(DataComponents.MAX_STACK_SIZE, 64);
        int effectiveCount = enchantedBook ? 1 : stack.getCount();
        int shiftMult = MarketPrices.detectStoredMultiplier(cleanLore, effectiveCount, maxStack);
        var lines =
                prices.formatTooltipLines(
                        id, data, shiftMult, shiftHeld, false, config.compactTooltipPrices);
        for (String line : lines) {
            tooltip.add(line.isEmpty() ? Component.empty() : NeuItemBuilder.legacy(line));
        }
        if (ShardRecipes.useFusion(data, id, false)) {
            double fusionUnit = ShardRecipes.cheapestFusionCost(data, id);
            if (Double.isFinite(fusionUnit) && fusionUnit > 0.0) {
                int mult = shiftHeld ? Math.max(1, shiftMult) : 1;
                String fusionLine =
                        ShardRecipes.formatFusionPriceLine(
                                fusionUnit, mult, config.shardCrocodileLevel, config.shardBuyOrder);
                if (lines.isEmpty()) {
                    tooltip.add(Component.empty());
                    if (!shiftHeld && shiftMult > 1 && !config.compactTooltipPrices) {
                        tooltip.add(
                                NeuItemBuilder.legacy(
                                        "§8[SHIFT show x"
                                                + String.format(Locale.US, "%,d", shiftMult)
                                                + "]"));
                    }
                }
                tooltip.add(NeuItemBuilder.legacy(fusionLine));
            }
        }
    }

    public static String wiki(ItemStack item) {
        if (item == null || item.isEmpty()) return "";
        String id = ItemIdentity.neuId(item);
        return wikiUrl(id, item.getHoverName().getString(), data);
    }

    static String wikiUrl(String neuId, String displayName, NeuData repo) {
        String direct = wikiFromRepo(neuId, repo);
        return !direct.isEmpty() ? direct : wikiSearchFallback(neuId, displayName);
    }

    private static String wikiFromRepo(String id, NeuData repo) {
        if (repo == null || id == null || id.isEmpty()) return "";
        String own = firstValidWiki(repo.items.get(id));
        if (!own.isEmpty()) return own;
        String parentId = repo.parentByChild.get(id);
        return parentId == null ? "" : firstValidWiki(repo.items.get(parentId));
    }

    private static String firstValidWiki(NeuData.Item entry) {
        if (entry == null) return "";
        for (String link : entry.info()) {
            if (validWiki(link)) return link;
        }
        return "";
    }

    private static String wikiSearchFallback(String neuId, String displayName) {
        if (neuId == null || neuId.isEmpty() || displayName == null) return "";
        String clean =
                NeuData.stripFormatting(displayName)
                        .replaceFirst("^\\[Lvl?\\s*[^\\]]+]\\s*", "")
                        .trim();
        if (clean.isEmpty()) return "";
        String url =
                "https://hypixelskyblock.minecraft.wiki/w/Special:Search?search="
                        + URLEncoder.encode(clean, StandardCharsets.UTF_8);
        return validWiki(url) ? url : "";
    }

    public static boolean openWikiById(String neuId) {
        var stack = stackFor(neuId);
        return openWiki(stack);
    }

    public static boolean openWiki(ItemStack item) {
        var mc = Minecraft.getInstance();
        String url = wiki(item);
        if (url.isEmpty()) {
            if (mc != null && mc.player != null) {
                mc.player.sendSystemMessage(
                        Component.literal("[Selene] ")
                                .append(
                                        label(
                                                "未找到该物品对应的 Wiki 页面",
                                                "No Wiki page found for this item")));
            }
            return false;
        }
        return openExternalUrl(url);
    }

    public static boolean openExternalUrl(String url) {
        if (url == null || url.isBlank()) return false;
        URI uri;
        try {
            uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        } catch (RuntimeException e) {
            return false;
        }
        var mc = Minecraft.getInstance();
        dev.sanctuaryorbs.ui.NativeUi.playClick();
        CompletableFuture.runAsync(() -> com.mojang.blaze3d.Blaze3D.openUri(uri))
                .exceptionally(err -> {
                    LOG.warn("Could not open link: {}", url, err);
                    if (mc != null)
                        mc.execute(() -> {
                            if (mc.player != null) {
                                mc.player.sendSystemMessage(
                                        Component.literal("[Selene] ")
                                                .append(
                                                        label(
                                                                "无法打开浏览器链接",
                                                                "Could not open browser link")));
                            }
                        });
                    return null;
                });
        return true;
    }

    public static boolean validWiki(String url) {
        try {
            var uri = URI.create(url);
            return "https".equals(uri.getScheme())
                    && "hypixelskyblock.minecraft.wiki".equals(uri.getHost());
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void installFixture(NeuData fixture, Map<String, ItemStack> items) {
        data = fixture;
        MarketPriceService.setBazaarAliases(
                fixture == null ? Map.of() : fixture.shardBazaarByNeuId);
        searchIndex = NeuSearchIndex.build(fixture);
        stacks = Map.copyOf(items);
        attempted = true;
        config.enabled = true;
        syncFavourites();
        registryOwner =
                Minecraft.getInstance().level == null
                        ? null
                        : Minecraft.getInstance().level.registryAccess();
        bumpCatalog();
    }
}
