package dev.sanctuaryorbs.fishing;

import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.mixin.MinecraftClickAccess;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** One-based hotbar indices in the editor and config. No inventory swaps or off-hand fallback. */
final class FishingHotbar implements ReelSequence.Hotbar {
    private final Minecraft mc = Minecraft.getInstance();
    private final LocalPlayer player = mc.player;
    private final ClientLevel world = mc.level;
    private final long location = AdventureLocation.generation();
    private final ItemStack[] seen = new ItemStack[9];
    private final ReelSequence.Item[] cached = new ReelSequence.Item[9];

    static String identityKey(
            String registryId, String skyblockId, String uuid, String cleanName) {
        String reg = registryId == null ? "" : registryId;
        String id = skyblockId == null ? "" : skyblockId;
        String uid = uuid == null ? "" : uuid;
        String key = reg + "|" + id + "|" + uid;
        // Lore, durability and counters can change on use. Pin untagged items by name as well.
        if (id.isBlank() && uid.isBlank()) key += "|" + (cleanName == null ? "" : cleanName);
        return key;
    }

    static ReelSequence.Item describe(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = AdventureFeatures.itemId(stack);
        String name = AdventureFeatures.clean(stack.getHoverName().getString());
        String uuid =
                stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                        .copyTag()
                        .getStringOr("uuid", "");
        String key = identityKey(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), id, uuid, name);
        var type =
                switch (id) {
                    case "SOUL_WHIP", "FLAMING_FLAY" -> ReelSequence.Type.WHIP;
                    default ->
                            stack.is(Items.FISHING_ROD)
                                    ? ReelSequence.Type.ROD
                                    : ReelSequence.Type.OTHER;
                };
        return new ReelSequence.Item(type, key, name);
    }

    @Override
    public boolean available() {
        return world != null
                && mc.level == world
                && AdventureLocation.generation() == location
                && player != null
                && mc.player == player
                && mc.gameMode != null
                && !player.isUsingItem()
                && player.containerMenu == player.inventoryMenu
                && player.containerMenu.getCarried().isEmpty()
                && !mc.options.keyUse.isDown()
                && !mc.options.keyAttack.isDown();
    }

    @Override
    public int selected() {
        return player.getInventory().getSelectedSlot() + 1;
    }

    @Override
    public ReelSequence.Item item(int slot) {
        int index = slot - 1;
        ItemStack stack = player.getInventory().getItem(index);
        if (stack.isEmpty()) return null;
        // Avoid repeatedly cloning item NBT while waiting for the next deadline.
        if (seen[index] == null || !ItemStack.isSameItemSameComponents(stack, seen[index])) {
            seen[index] = stack.copy();
            cached[index] = describe(stack);
        }
        return cached[index];
    }

    @Override
    public void select(int slot) {
        player.getInventory().setSelectedSlot(slot - 1);
    }

    static InteractionResult useMainHand(Minecraft mc) {
        var player = mc.player;
        if (player == null || mc.gameMode == null) return InteractionResult.PASS;
        var animation = player.getMainHandItem().getInteractAnimation();
        var result = mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        if (result instanceof InteractionResult.Success success) {
            if (success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
                player.swing(InteractionHand.MAIN_HAND, animation, false);
            }
            player.itemUsed(InteractionHand.MAIN_HAND);
        }
        return result;
    }

    @Override
    public boolean use() {
        if (player.getCooldowns().isOnCooldown(player.getMainHandItem())) return false;
        return useMainHand(mc) != InteractionResult.FAIL;
    }

    @Override
    public void attack() {
        mc.missTime = 0;
        ((MinecraftClickAccess) mc).lus$attack();
    }
}
