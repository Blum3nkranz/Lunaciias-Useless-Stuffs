package dev.sanctuaryorbs.customize;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.itemlist.HypixelItemModels;
import dev.sanctuaryorbs.itemlist.ItemListFeature;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Client-only item appearance override coordinator (custom hover names, animated rainbow &
 * gradients, glint override, leather armor dye override, custom item model & skull textures). Never
 * mutates inventory ItemStacks.
 */
public final class ItemCustomize {
    public record Target(String key, boolean isUuid, String itemId, String originalName) {}

    private record ProxyKey(
            String ruleKey,
            long revision,
            long catalogRevision,
            Object modelSnapshot,
            boolean originalFoil) {}

    private record NameKey(String ruleKey, long revision, String suffix, String baseFallback) {}

    private record CachedName(long bucket, Component component) {}

    private record CustomDataMeta(boolean isProxy, String proxyKey, String uuid, String id) {}

    private static final String PROXY_FLAG = "lus_visual_proxy";
    private static final String PROXY_KEY = "lus_customize_key";
    private static final int MAX_META_CACHE = 4096;
    private static final int MAX_SUFFIX_CACHE = 512;
    private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static volatile ItemCustomizeConfig config = new ItemCustomizeConfig();
    private static volatile long revision = 1L;
    private static final ConcurrentHashMap<ProxyKey, ItemStack> proxyCache =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<NameKey, CachedName> nameCache =
            new ConcurrentHashMap<>();
    // IdentityHashMap avoids CustomData.equals() deep CompoundTag comparisons on every rendered
    // item.
    private static final java.util.IdentityHashMap<CustomData, CustomDataMeta> metaCache =
            new java.util.IdentityHashMap<>();
    private static final java.util.IdentityHashMap<Component, String> suffixCache =
            new java.util.IdentityHashMap<>();

    private static CustomDataMeta metaOf(CustomData cd) {
        if (cd == null || cd.isEmpty()) return null;
        synchronized (metaCache) {
            var cached = metaCache.get(cd);
            if (cached != null) return cached;
        }
        CompoundTag tag = cd.copyTag();
        var meta =
                new CustomDataMeta(
                        tag.getBooleanOr(PROXY_FLAG, false),
                        tag.getStringOr(PROXY_KEY, ""),
                        tag.getStringOr("uuid", ""),
                        tag.getStringOr("id", ""));
        synchronized (metaCache) {
            if (metaCache.size() >= MAX_META_CACHE) metaCache.clear();
            metaCache.put(cd, meta);
        }
        return meta;
    }

    private static String suffixOf(Component rawOrigComponent) {
        if (rawOrigComponent == null) return "";
        synchronized (suffixCache) {
            var cached = suffixCache.get(rawOrigComponent);
            if (cached != null) return cached;
        }
        String suffix = ItemCustomizeFormat.extractTrailingStars(toLegacy(rawOrigComponent));
        synchronized (suffixCache) {
            if (suffixCache.size() >= MAX_SUFFIX_CACHE) suffixCache.clear();
            suffixCache.put(rawOrigComponent, suffix);
        }
        return suffix;
    }

    private ItemCustomize() {}

    public static void init() {
        config = ItemCustomizeConfig.load();
        BbmodelManager.init();
        bumpRevision();
    }

    public static void reload() {
        config = ItemCustomizeConfig.load();
        BbmodelManager.reload();
        bumpRevision();
    }

    public static void shutdown() {
        BbmodelManager.shutdown();
    }

    public static ItemCustomizeConfig config() {
        return config;
    }

    public static long revision() {
        return revision;
    }

    public static void save() {
        config.save();
        bumpRevision();
    }

    public static void setEnabled(boolean enabled) {
        config.enabled = enabled;
        save();
    }

    private static void bumpRevision() {
        revision++;
        proxyCache.clear();
        nameCache.clear();
        synchronized (suffixCache) {
            suffixCache.clear();
        }
    }

    public static <T> T withoutOverrides(Supplier<T> action) {
        boolean prev = BYPASS.get();
        if (prev) return action.get();
        BYPASS.set(Boolean.TRUE);
        try {
            return action.get();
        } finally {
            BYPASS.set(Boolean.FALSE);
        }
    }

    public static Component originalHoverName(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Component.empty();
        return withoutOverrides(stack::getHoverName);
    }

    public static Target targetFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        var cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null || cd.isEmpty()) return null;
        CompoundTag tag = cd.copyTag();
        String uuid = tag.getStringOr("uuid", "");
        String itemId = tag.getStringOr("id", "");
        String origName = SkyblockContext.stripFormatting(originalHoverName(stack).getString());
        if (!uuid.isEmpty()) return new Target(uuid, true, itemId, origName);
        if (!itemId.isEmpty()) return new Target(itemId, false, itemId, origName);
        return null;
    }

    private static String resolveKey(ItemStack stack) {
        var cfg = config;
        if (!cfg.enabled || cfg.isEmpty() || stack == null || stack.isEmpty() || BYPASS.get())
            return null;
        var meta = metaOf(stack.get(DataComponents.CUSTOM_DATA));
        if (meta == null) return null;
        if (!meta.proxyKey().isEmpty()) {
            return cfg.items.containsKey(meta.proxyKey())
                            || cfg.byItemId.containsKey(meta.proxyKey())
                    ? meta.proxyKey()
                    : null;
        }
        if (!meta.uuid().isEmpty() && cfg.items.containsKey(meta.uuid())) return meta.uuid();
        if (!cfg.byItemId.isEmpty() && !meta.id().isEmpty() && cfg.byItemId.containsKey(meta.id()))
            return meta.id();
        return null;
    }

    private static ItemCustomizeConfig.Rule lookupByKey(String key) {
        if (key == null) return null;
        var cfg = config;
        var rule = cfg.items.get(key);
        return rule != null ? rule : cfg.byItemId.get(key);
    }

    public static ItemCustomizeConfig.Rule ruleFor(ItemStack stack) {
        return lookupByKey(resolveKey(stack));
    }

    public static ItemCustomizeConfig.Rule ruleForTarget(Target target) {
        if (target == null) return null;
        return target.isUuid() ? config.items.get(target.key()) : config.byItemId.get(target.key());
    }

    public static ItemCustomizeConfig.Rule getOrCreateRule(Target target) {
        if (target == null) return null;
        var map = target.isUuid() ? config.items : config.byItemId;
        var rule = map.computeIfAbsent(target.key(), k -> new ItemCustomizeConfig.Rule());
        if (!target.originalName().isEmpty() && rule.lastOriginalName.isEmpty())
            rule.lastOriginalName = target.originalName();
        if (!target.itemId().isEmpty()) rule.lastItemId = target.itemId();
        return rule;
    }

    public static void updateRule(Target target, Consumer<ItemCustomizeConfig.Rule> mutator) {
        if (target == null || mutator == null) return;
        var rule = getOrCreateRule(target);
        mutator.accept(rule);
        if (!target.originalName().isEmpty()) rule.lastOriginalName = target.originalName();
        if (!target.itemId().isEmpty()) rule.lastItemId = target.itemId();
        rule.normalize();
        var map = target.isUuid() ? config.items : config.byItemId;
        if (rule.isEmpty()) map.remove(target.key());
        save();
    }

    public static void applyRule(Target target, ItemCustomizeConfig.Rule imported) {
        if (target == null || imported == null) return;
        var copy = imported.copy();
        copy.normalize();
        copy.lastOriginalName = target.originalName();
        copy.lastItemId = target.itemId();
        var map = target.isUuid() ? config.items : config.byItemId;
        if (copy.isEmpty()) map.remove(target.key());
        else map.put(target.key(), copy);
        save();
    }

    public static boolean clearRule(Target target) {
        if (target == null) return false;
        var map = target.isUuid() ? config.items : config.byItemId;
        boolean removed = map.remove(target.key()) != null;
        if (removed) save();
        return removed;
    }

    public static boolean deleteKey(String key, boolean isUuid) {
        if (key == null || key.isEmpty()) return false;
        var map = isUuid ? config.items : config.byItemId;
        boolean removed = map.remove(key) != null;
        if (removed) save();
        return removed;
    }

    public static void clearAll() {
        config.items.clear();
        config.byItemId.clear();
        save();
    }

    public static Component hoverNameOverride(ItemStack stack) {
        String key = resolveKey(stack);
        if (key == null) return null;
        var rule = lookupByKey(key);
        if (rule == null || (rule.customName.isBlank() && !rule.animatedRainbowName)) return null;

        String baseText;
        String suffix;
        if (rule.customName.isBlank()) {
            Component rawOrigComp = originalHoverName(stack);
            String rawOrig = toLegacy(rawOrigComp);
            baseText = SkyblockContext.stripFormatting(rawOrig);
            suffix = rule.keepStars ? suffixOf(rawOrigComp) : "";
        } else {
            baseText = rule.customName;
            suffix = rule.keepStars ? suffixOf(originalHoverName(stack)) : "";
        }
        boolean animated = ItemCustomizeFormat.hasAnimation(baseText, rule.animatedRainbowName);
        long bucket = animated ? (System.currentTimeMillis() / 33L) : 0L;

        var cacheKey =
                new NameKey(key, revision, suffix, rule.customName.isBlank() ? baseText : "");
        var cached = nameCache.get(cacheKey);
        if (cached != null && cached.bucket == bucket) {
            return cached.component;
        }

        long now = animated ? bucket * 33L : 0L;
        var segments =
                ItemCustomizeFormat.parse(
                        baseText, rule.animatedRainbowName, now, rule.rainbowSpeed);
        var built = ItemCustomizeFormat.toComponent(segments);
        if (!suffix.isEmpty()) {
            built.append(Component.literal(" "));
            var suffixSegments = ItemCustomizeFormat.parse(suffix, false, 0L, 1.0f);
            built.append(ItemCustomizeFormat.toComponent(suffixSegments));
        }
        if (nameCache.size() > 512) nameCache.clear();
        nameCache.put(cacheKey, new CachedName(bucket, built));
        return built;
    }

    public static Boolean glintOverride(ItemStack stack) {
        var rule = ruleFor(stack);
        if (rule == null || rule.glint == null) return null;
        return switch (rule.glint) {
            case FORCE_ON -> Boolean.TRUE;
            case FORCE_OFF -> Boolean.FALSE;
            case DEFAULT -> null;
        };
    }

    public static Integer dyeColorOverride(ItemStack stack) {
        var rule = ruleFor(stack);
        if (rule == null || rule.dyeMode == null) return null;
        return switch (rule.dyeMode) {
            case SOLID -> 0xFF000000 | (rule.dyeColor & 0xFFFFFF);
            case RAINBOW ->
                    0xFF000000
                            | ItemCustomizeFormat.rainbowRgb(
                                    System.currentTimeMillis(), rule.rainbowSpeed, 0);
            case DEFAULT -> null;
        };
    }

    public static boolean populateBbmodel(
            ItemStackRenderState state, ItemStack stack, ItemDisplayContext ctx) {
        var cfg = config;
        if (!cfg.enabled || cfg.isEmpty() || stack == null || stack.isEmpty() || BYPASS.get())
            return false;
        var rule = ruleFor(stack);
        if (rule == null || rule.bbmodel.isBlank()) return false;
        return BbmodelManager.populate(state, stack, ctx, rule);
    }

    public static ItemStack visualStack(ItemStack original) {
        var cfg = config;
        if (!cfg.enabled || cfg.isEmpty() || original == null || original.isEmpty() || BYPASS.get())
            return original;
        var meta = metaOf(original.get(DataComponents.CUSTOM_DATA));
        if (meta == null || meta.isProxy()) return original;
        String key = null;
        if (!meta.proxyKey().isEmpty()) {
            key =
                    cfg.items.containsKey(meta.proxyKey())
                                    || cfg.byItemId.containsKey(meta.proxyKey())
                            ? meta.proxyKey()
                            : null;
        } else if (!meta.uuid().isEmpty() && cfg.items.containsKey(meta.uuid())) {
            key = meta.uuid();
        } else if (!cfg.byItemId.isEmpty()
                && !meta.id().isEmpty()
                && cfg.byItemId.containsKey(meta.id())) {
            key = meta.id();
        }
        if (key == null) return original;
        var rule = lookupByKey(key);
        if (rule == null || (rule.customItem.isBlank() && rule.customSkullTexture.isBlank()))
            return original;

        boolean originalFoil =
                rule.glint == ItemCustomizeConfig.GlintMode.DEFAULT
                        && withoutOverrides(original::hasFoil);
        var snap = HypixelItemModels.snapshot();
        var cacheKey =
                new ProxyKey(key, revision, ItemListFeature.catalogRevision(), snap, originalFoil);
        var cached = proxyCache.get(cacheKey);
        if (cached != null) return cached;

        ItemStack proxy = buildProxy(key, rule, snap, originalFoil);
        if (proxy.isEmpty()) return original;
        if (proxyCache.size() > 256) proxyCache.clear();
        proxyCache.put(cacheKey, proxy);
        return proxy;
    }

    private static ItemStack buildProxy(
            String key,
            ItemCustomizeConfig.Rule rule,
            HypixelItemModels.Snapshot snap,
            boolean originalFoil) {
        ItemStack proxy = ItemStack.EMPTY;
        if (!rule.customSkullTexture.isBlank()) {
            String b64 = ItemCustomizeFormat.normalizeSkullBase64(rule.customSkullTexture);
            if (!b64.isEmpty()) {
                proxy = new ItemStack(Items.PLAYER_HEAD);
                var profile =
                        new GameProfile(
                                UUID.nameUUIDFromBytes(b64.getBytes(StandardCharsets.UTF_8)),
                                "LUS",
                                new PropertyMap(
                                        ImmutableMultimap.of(
                                                "textures", new Property("textures", b64))));
                proxy.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
            } else {
                String playerName = ItemCustomizeFormat.extractPlayerName(rule.customSkullTexture);
                if (!playerName.isEmpty()) {
                    proxy = new ItemStack(Items.PLAYER_HEAD);
                    proxy.set(
                            DataComponents.PROFILE, ResolvableProfile.createUnresolved(playerName));
                }
            }
        } else if (!rule.customItem.isBlank()) {
            String spec = rule.customItem.trim();
            var neuStack = ItemListFeature.stacks().get(spec);
            if (neuStack != null && !neuStack.isEmpty()) {
                proxy = neuStack.copyWithCount(1);
                if (snap != null && !snap.loadedModels().isEmpty()) {
                    var srcCd =
                            proxy.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                                    .copyTag();
                    String skin = srcCd.getStringOr("skin", "");
                    String sbId = srcCd.getStringOr("id", "");
                    Identifier resolved = HypixelItemModels.resolve(skin, sbId, spec, snap);
                    if (resolved != null) {
                        proxy.set(DataComponents.ITEM_MODEL, resolved);
                    }
                }
            } else if (spec.indexOf(':') >= 0) {
                Identifier id = Identifier.tryParse(spec.toLowerCase(Locale.ROOT));
                if (id != null) {
                    if (snap != null && snap.loadedModels().contains(id)) {
                        proxy = new ItemStack(Items.STONE);
                        proxy.set(DataComponents.ITEM_MODEL, id);
                    } else if (BuiltInRegistries.ITEM.containsKey(id)) {
                        proxy = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
                    }
                }
            } else {
                String upper = spec.toUpperCase(Locale.ROOT);
                Identifier resolved =
                        snap != null && !snap.loadedModels().isEmpty()
                                ? HypixelItemModels.resolve("", upper, upper, snap)
                                : null;
                if (resolved != null) {
                    proxy = new ItemStack(Items.STONE);
                    proxy.set(DataComponents.ITEM_MODEL, resolved);
                } else {
                    Identifier vanillaId =
                            Identifier.tryParse("minecraft:" + spec.toLowerCase(Locale.ROOT));
                    if (vanillaId != null && BuiltInRegistries.ITEM.containsKey(vanillaId)) {
                        proxy = new ItemStack(BuiltInRegistries.ITEM.getValue(vanillaId));
                    }
                }
            }
        }
        if (proxy.isEmpty()) return ItemStack.EMPTY;

        // Replace custom_data with minimal LUS proxy markers so PackDisabler's
        // MixinItemModelResolver,
        // MixinPlayerHeadSpecialRenderer, and MixinDyedItemColor do not revert customized models
        // back to vanilla.
        proxy.set(DataComponents.CUSTOM_DATA, CustomData.of(makeVisualProxyTag(key)));

        if (rule.glint == ItemCustomizeConfig.GlintMode.FORCE_ON) {
            proxy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
        } else if (rule.glint == ItemCustomizeConfig.GlintMode.FORCE_OFF) {
            proxy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.FALSE);
        } else if (originalFoil) {
            proxy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
        }

        if (rule.dyeMode == ItemCustomizeConfig.DyeMode.SOLID) {
            proxy.set(DataComponents.DYED_COLOR, new DyedItemColor(rule.dyeColor & 0xFFFFFF));
        }
        return proxy;
    }

    static CompoundTag makeVisualProxyTag(String key) {
        var tag = new CompoundTag();
        tag.putBoolean(PROXY_FLAG, true);
        if (key != null && !key.isEmpty()) {
            tag.putString(PROXY_KEY, key);
        }
        return tag;
    }

    public static ItemStack cleanPreviewStack(ItemStack source, String neuId) {
        if (source == null || source.isEmpty()) return ItemStack.EMPTY;
        ItemStack copy = source.copyWithCount(1);
        var snap = HypixelItemModels.snapshot();
        if (snap != null && !snap.loadedModels().isEmpty()) {
            var srcCd = copy.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            String skin = srcCd.getStringOr("skin", "");
            String sbId = srcCd.getStringOr("id", "");
            Identifier resolved = HypixelItemModels.resolve(skin, sbId, neuId, snap);
            if (resolved != null) {
                copy.set(DataComponents.ITEM_MODEL, resolved);
            }
        }
        copy.set(DataComponents.CUSTOM_DATA, CustomData.of(makeVisualProxyTag("")));
        return copy;
    }

    private static String toLegacy(Component component) {
        if (component == null) return "";
        var sb = new StringBuilder();
        component.visit(
                (style, text) -> {
                    if (text.isEmpty()) return Optional.empty();
                    if (style.getColor() != null) {
                        sb.append(
                                String.format(
                                        Locale.ROOT,
                                        "§#%06x",
                                        style.getColor().getValue() & 0xFFFFFF));
                    }
                    if (style.isBold()) sb.append("§l");
                    if (style.isItalic()) sb.append("§o");
                    if (style.isUnderlined()) sb.append("§n");
                    if (style.isStrikethrough()) sb.append("§m");
                    if (style.isObfuscated()) sb.append("§k");
                    sb.append(text);
                    return Optional.empty();
                },
                Style.EMPTY);
        return sb.toString();
    }
}
