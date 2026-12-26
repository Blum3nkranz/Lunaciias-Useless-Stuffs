package dev.sanctuaryorbs;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import dev.sanctuaryorbs.core.LocalWrites;
import dev.sanctuaryorbs.hud.EquipmentPetCache;
import dev.sanctuaryorbs.hud.EquipmentPetData;

/** Native ItemStack fixtures; no network requests, commands, menu clicks or resource downloads. */
public final class EquipmentPetSmoke {
    private EquipmentPetSmoke() {}

    public static void run(BiConsumer<Boolean, String> check) {
        EquipmentPetCache.disconnected();
        EquipmentPetCache.joined();
        try {
            if(EquipmentPetCache.petKnown())check.accept(EquipmentPetCache.pet().is(Items.PLAYER_HEAD),"startup restores a persisted real pet head");
            List<ItemStack> equipment = fillers();
            ItemStack necklace = named(Items.DIAMOND, "Necklace");
            ItemStack cloak = named(Items.LEATHER, "Cloak");
            ItemStack emptyBelt = named(Items.DYE.gray(), "§7Empty Belt Slot");
            ItemStack glove = named(Items.IRON_INGOT, "Gloves");
            equipment.set(10, necklace); equipment.set(19, cloak); equipment.set(28, emptyBelt); equipment.set(37, glove);
            EquipmentPetCache.observeMenu("§aStats & Equipment", equipment);
            check.accept(EquipmentPetCache.equipment(0).is(Items.DIAMOND) && EquipmentPetCache.equipment(1).is(Items.LEATHER)
                && EquipmentPetCache.equipment(3).is(Items.IRON_INGOT), "equipment reads necklace cloak belt gloves in menu order");
            check.accept(EquipmentPetCache.equipmentKnown(2) && EquipmentPetCache.equipment(2).isEmpty(), "observed empty equipment slot is known empty");
            necklace.setCount(17); necklace.set(DataComponents.CUSTOM_NAME, Component.literal("changed source"));
            check.accept(EquipmentPetCache.equipment(0).getCount() == 1 && EquipmentPetCache.equipment(0).getHoverName().getString().equals("Necklace"), "equipment snapshot is independent of mutable menu stack");
            equipment.set(19, ItemStack.EMPTY);
            EquipmentPetCache.observeMenu("Stats & Equipment", equipment);
            check.accept(EquipmentPetCache.equipment(1).is(Items.LEATHER), "unloaded air menu does not erase known equipment");
            EquipmentPetCache.observeMenu("Auction House", fillers());
            check.accept(EquipmentPetCache.equipment(0).is(Items.DIAMOND), "unrelated menus cannot replace equipment cache");
            List<ItemStack> sets = fillers();
            for (int i : new int[]{2,11,20,29}) sets.set(i, named(Items.EMERALD, "Set piece " + i));
            sets.set(38, named(Items.DYE.lime(), "Equipped"));
            EquipmentPetCache.observeMenu("(2/3) Equipment Sets", sets);
            check.accept(EquipmentPetCache.equipment(0).is(Items.EMERALD) && EquipmentPetCache.equipment(3).getHoverName().getString().equals("Set piece 29"), "selected equipment wardrobe column is read without clicking");

            ItemStack sheep = pet("Sheep", "SHEEP", "pet-one", "SHEEP_WHITE", true);
            var profile = sheep.get(DataComponents.PROFILE);
            var originalLore = sheep.get(DataComponents.LORE);
            EquipmentPetCache.observeMenu("Pets (1/2)", List.of(sheep));
            check.accept(EquipmentPetCache.petKnown() && EquipmentPetCache.petName().equals("Sheep"), "active pet is confirmed by despawn lore");
            check.accept(EquipmentPetCache.pet() != sheep && EquipmentPetCache.pet().get(DataComponents.PROFILE).equals(profile), "pet snapshot preserves the complete head profile component");
            check.accept(EquipmentPetCache.pet().get(DataComponents.LORE).equals(originalLore), "pet snapshot retains original lore for rarity integrations");
            var cachedTag = EquipmentPetCache.pet().get(DataComponents.CUSTOM_DATA).copyTag();
            check.accept(cachedTag.getStringOr("petInfo", "").contains("pet-one") && cachedTag.getStringOr("petInfo", "").contains("SHEEP_WHITE"), "pet UUID and skin are preserved rather than reconstructed");
            sheep.setCount(9); sheep.set(DataComponents.CUSTOM_NAME, Component.literal("mutated")); sheep.set(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
            check.accept(EquipmentPetCache.pet().getCount() == 1 && EquipmentPetCache.pet().getHoverName().getString().equals("[Lvl 100] Sheep"), "pet source mutations cannot change the rendered snapshot");
            EquipmentPetCache.observeMenu("Pets (2/2)", List.of(pet("Rabbit", "RABBIT", "pet-other-page", "", false)));
            check.accept(EquipmentPetCache.petKnown() && EquipmentPetCache.petName().equals("Sheep"), "page without active pet does not imply no summoned pet");
            EquipmentPetCache.observeMenu("Pets", List.of(pet("Sheep", "SHEEP", "pet-two", "SHEEP_BLACK", true)));
            check.accept(EquipmentPetCache.pet().get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("petInfo", "").contains("SHEEP_BLACK"), "menu-confirmed same-type pet switches to its actual skin");
            ItemStack malformed = named(Items.PLAYER_HEAD, "[Lvl 100] Dragon");
            CompoundTag bad = new CompoundTag(); bad.putString("id", "PET"); bad.putString("petInfo", "not JSON"); malformed.set(DataComponents.CUSTOM_DATA, CustomData.of(bad));
            EquipmentPetCache.observeMenu("Pets", List.of(malformed));
            check.accept(EquipmentPetCache.petName().equals("Sheep"), "malformed pet data does not fabricate a selection");
            for(int warp=0;warp<3;warp++){
                try {
                    var join=OrbHudClient.class.getDeclaredMethod("reset",boolean.class);join.setAccessible(true);join.invoke(null,false);
                }catch(ReflectiveOperationException e){throw new RuntimeException(e);}
                // This isolated world has no multiplayer SkyBlock sidebar, just like the gap during a warp.
                EquipmentPetCache.tick();
                check.accept(EquipmentPetCache.equipment(0).is(Items.EMERALD)&&EquipmentPetCache.petKnown()
                    &&EquipmentPetCache.pet().get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("petInfo", "").contains("SHEEP_BLACK"),
                    "production world JOIN retains equipment and exact pet snapshot "+warp);
            }

            var state = new EquipmentPetData<ItemStack>(); state.activate("fixture-account", "fixture-profile", "normal", 1);
            ItemStack first = pet("Sheep", "SHEEP", "one", "WHITE", false), second = pet("Sheep", "SHEEP", "two", "BLACK", false);
            state.observePet(EquipmentPetCache.describePet(first), first.copy(), true);
            state.selectPet("Golden Dragon");
            check.accept(!state.petKnown() && state.pet() == null && state.petName().equals("Golden Dragon"), "uncached new pet clears old icon while retaining observed name");
            state.observePet(EquipmentPetCache.describePet(second), second.copy(), false); state.selectPet("Sheep");
            check.accept(!state.petKnown() && state.pet() == null, "same-name pet UUIDs are not guessed from a chat name");
            state.noPet(); check.accept(state.petKnown() && state.pet() == null, "confirmed despawn differs from an unknown icon");
            EquipmentPetCache.flush();
            LocalWrites.await();
            try{
                var file=net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("lus-equipment-pets.json");
                check.accept(java.nio.file.Files.isRegularFile(file),"equipment and pet snapshot is durably saved to disk");
                var previous=EquipmentPetCache.pet();
                for(String key:List.of("accounts","profileEpochs")){var f=EquipmentPetCache.class.getDeclaredField(key);f.setAccessible(true);((java.util.Map<?,?>)f.get(null)).clear();}
                var loaded=EquipmentPetCache.class.getDeclaredField("loaded");loaded.setAccessible(true);loaded.setBoolean(null,false);
                EquipmentPetCache.joined();
                check.accept(previous!=EquipmentPetCache.pet()&&ItemStack.matches(previous,EquipmentPetCache.pet()),"fresh startup restores exact pet components including UUID skin and lore from disk");
                check.accept(EquipmentPetCache.equipment(0).is(Items.EMERALD),"fresh startup restores selected equipment without reopening a menu");
            }catch(ReflectiveOperationException e){throw new RuntimeException(e);}
            try {
                var leave=OrbHudClient.class.getDeclaredMethod("reset",boolean.class);leave.setAccessible(true);leave.invoke(null,true);
            }catch(ReflectiveOperationException e){throw new RuntimeException(e);}
            check.accept(EquipmentPetCache.equipmentKnown(0)&&EquipmentPetCache.petKnown(),"actual disconnect preserves equipment and pet snapshots");
        } finally { EquipmentPetCache.disconnected(); }
    }

    private static List<ItemStack> fillers() {
        var items = new ArrayList<ItemStack>();
        for (int i = 0; i < 54; i++) items.add(new ItemStack(Items.STAINED_GLASS_PANE.black()));
        return items;
    }
    private static ItemStack named(Item item, String name) {
        var stack = new ItemStack(item); stack.set(DataComponents.CUSTOM_NAME, Component.literal(name)); return stack;
    }
    private static ItemStack pet(String name, String type, String uuid, String skin, boolean active) {
        ItemStack stack = named(Items.PLAYER_HEAD, "[Lvl 100] " + name);
        CompoundTag tag = new CompoundTag(); tag.putString("id", "PET");
        tag.putString("petInfo", "{\"type\":\"" + type + "\",\"tier\":\"LEGENDARY\",\"uuid\":\"" + uuid + "\",\"skin\":\"" + skin + "\"}");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("§6LEGENDARY"), Component.literal(active ? "§eClick to despawn!" : "§eClick to summon!"))));
        // Resolved fixture profile cannot trigger a remote profile lookup.
        stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(UUID.fromString("00000000-0000-0000-0000-000000000099"), "LusFixture")));
        return stack;
    }
}
