package dev.sanctuaryorbs.itemlist;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Shared Cheat/Legit native NEU-style Item List settings. Preserves backward compatibility with
 * older lus-item-list.json files missing new fields.
 */
public final class ItemListConfig {
    public boolean enabled = false;
    public boolean collapseVariants = true;
    public boolean officialTextures = true;
    public boolean rightClickWiki = true;
    public boolean showVanillaItems = true;
    public boolean alwaysShowMonsters = false;
    public boolean tabOpen = true;
    public boolean keepOpen = true;
    public boolean openWhenSearching = true;
    public boolean autoTurnOffSearchMode = false;
    public boolean fetchPrices = true;
    public boolean tooltipPrices = true;
    public boolean compactTooltipPrices = false;
    public boolean tooltipHints = true;
    public boolean shiftClickPriceTrend = true;
    public String priceTrendRange = "7D";
    public boolean priceTrendStepLine = false;
    public boolean supercraftCalculator = true;
    public int shardCrocodileLevel = 0;
    public boolean shardBuyOrder = false;
    public boolean roundSlotStyle = true;
    public float paneWidthMult = 1.0f;
    public int panePadding = 8;
    public int itemSpacing = 4;
    public int gridColumns = 0;
    public int gridRows = 0;
    public float backgroundOpacity = 0.78f;
    public float slotOpacity = 0.56f;
    public int backgroundColor = 0xc815171d;
    public int slotColor = 0x9020232b;
    public int favouriteColor = 0xd8d9a441;
    public String sortMode = "ALPHABETICAL";
    public boolean sortAlphabeticalAsc = true;
    public boolean sortRarityAsc = false;
    public boolean sortValueAsc = false;
    public String filterMode = "ALL";
    public List<String> favourites = new ArrayList<>();

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("lus-item-list.json");
    }

    static ItemListConfig load() {
        try {
            if (Files.isRegularFile(path())) {
                var c = JSON.fromJson(Files.readString(path()), ItemListConfig.class);
                if (c != null) {
                    c.normalize();
                    return c;
                }
            }
        } catch (Exception e) {
            ItemListFeature.LOG.warn("Item List config could not be read", e);
        }
        var fresh = new ItemListConfig();
        fresh.normalize();
        return fresh;
    }

    public void normalize() {
        if (!Float.isFinite(paneWidthMult)) paneWidthMult = 1.0f;
        paneWidthMult = Math.clamp(paneWidthMult, 0.6f, 1.5f);
        panePadding = Math.clamp(panePadding, 0, 20);
        itemSpacing = Math.clamp(itemSpacing, 0, 12);
        shardCrocodileLevel = Math.clamp(shardCrocodileLevel, 0, 10);
        gridColumns = Math.clamp(gridColumns, 0, 20);
        gridRows = Math.clamp(gridRows, 0, 20);
        if (!Float.isFinite(backgroundOpacity)) backgroundOpacity = 0.78f;
        backgroundOpacity = Math.clamp(backgroundOpacity, 0f, 1f);
        if (!Float.isFinite(slotOpacity)) slotOpacity = 0.56f;
        slotOpacity = Math.clamp(slotOpacity, 0f, 1f);
        sortMode = NeuCatalogFilter.SortMode.parse(sortMode).name();
        filterMode = NeuCatalogFilter.FilterMode.parse(filterMode).name();
        priceTrendRange = PriceHistoryData.Range.parse(priceTrendRange).label();
        if (favourites == null) favourites = new ArrayList<>();
        else {
            var clean = new LinkedHashSet<String>();
            for (String f : favourites) if (f != null && !f.isBlank()) clean.add(f);
            favourites = new ArrayList<>(clean);
        }
    }

    public int resolvedBackgroundColor() {
        int a = Math.clamp(Math.round(backgroundOpacity * 255f), 0, 255);
        return (a << 24) | (backgroundColor & 0xffffff);
    }

    public int resolvedBorderColor(int borderArgb) {
        int baseA = (borderArgb >>> 24) & 0xff;
        if (baseA == 0) baseA = 0xff;
        int a = Math.clamp(Math.round(baseA * backgroundOpacity), 0, 255);
        return (a << 24) | (borderArgb & 0xffffff);
    }

    public int resolvedSlotColor() {
        int a = Math.clamp(Math.round(slotOpacity * 255f), 0, 255);
        return (a << 24) | (slotColor & 0xffffff);
    }

    public NeuCatalogFilter.Options toFilterOptions() {
        return new NeuCatalogFilter.Options(
                NeuCatalogFilter.SortMode.parse(sortMode),
                sortAlphabeticalAsc,
                sortRarityAsc,
                sortValueAsc,
                NeuCatalogFilter.FilterMode.parse(filterMode),
                showVanillaItems,
                alwaysShowMonsters,
                collapseVariants,
                favourites == null ? Set.of() : Set.copyOf(favourites));
    }

    public boolean ascendingFor(NeuCatalogFilter.SortMode mode) {
        return switch (mode) {
            case ALPHABETICAL -> sortAlphabeticalAsc;
            case RARITY -> sortRarityAsc;
            case VALUE -> sortValueAsc;
        };
    }

    public void toggleAscending(NeuCatalogFilter.SortMode mode) {
        switch (mode) {
            case ALPHABETICAL -> sortAlphabeticalAsc = !sortAlphabeticalAsc;
            case RARITY -> sortRarityAsc = !sortRarityAsc;
            case VALUE -> sortValueAsc = !sortValueAsc;
        }
    }

    public void save() {
        normalize();
        dev.sanctuaryorbs.core.LocalWrites.replace(path(), JSON.toJsonTree(this));
    }
}
