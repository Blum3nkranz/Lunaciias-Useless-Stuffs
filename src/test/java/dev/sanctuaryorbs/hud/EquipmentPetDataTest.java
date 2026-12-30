package dev.sanctuaryorbs.hud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EquipmentPetDataTest {
    @Test
    void serializedSnapshotsKeepContextsEmptySlotsAndAllPetVariants() {
        var original = new EquipmentPetData<String>();
        original.activate("account", "", "normal", 7);
        original.equipment(0, "necklace");
        original.equipment(1, "");
        var white = new EquipmentPetData.Pet("Sheep", "SHEEP", "white-id", "WHITE", "LEGENDARY");
        var black = new EquipmentPetData.Pet("Sheep", "SHEEP", "black-id", "BLACK", "LEGENDARY");
        original.observePet(white, "white-head", false);
        original.observePet(black, "black-head", true);
        original.activate("account", "profile-two", "rift", 8);
        original.equipment(0, "rift-necklace");
        original.noPet();
        var saved = original.encode(com.google.gson.JsonPrimitive::new);
        var restored = new EquipmentPetData<String>();
        restored.restore(saved, com.google.gson.JsonElement::getAsString);
        restored.activate("account", "", "normal", 7);
        assertEquals("black-head", restored.pet());
        assertTrue(restored.petKnown());
        assertEquals("necklace", restored.equipment(0));
        assertTrue(restored.equipmentKnown(1));
        assertEquals("", restored.equipment(1));
        assertFalse(restored.equipmentKnown(2));
        restored.selectPet("Sheep");
        assertFalse(restored.petKnown(), "both UUIDs remain cached instead of guessed");
        restored.activate("account", "profile-two", "rift", 8);
        assertEquals("rift-necklace", restored.equipment(0));
        assertTrue(restored.petKnown());
        assertNull(restored.pet());
        restored.activate("other-account", "", "normal", 7);
        assertFalse(restored.equipmentKnown(0));
    }

    private static List<EquipmentPetData.Slot> equipment() {
        var slots = new ArrayList<EquipmentPetData.Slot>();
        for (int i = 0; i < 54; i++)
            slots.add(new EquipmentPetData.Slot(i, "", false, true, false));
        for (int i : new int[] {10, 19, 28, 37})
            slots.set(i, new EquipmentPetData.Slot(i, "Item " + i, false, false, false));
        return slots;
    }

    @Test
    void equipmentColumnsAreOrderedAndUnknownAirDoesNotEraseAnObservedSet() {
        var slots = equipment();
        Collections.reverse(slots);
        assertArrayEquals(
                new int[] {10, 19, 28, 37},
                EquipmentPetData.equipmentSlots("§aStats & Equipment", slots));
        assertArrayEquals(
                new int[] {10, 19, 28, 37},
                EquipmentPetData.equipmentSlots("(1/2) Loadouts", slots));
        assertNull(EquipmentPetData.equipmentSlots("Your Equipment Auction", slots));
        slots = equipment();
        slots.set(19, new EquipmentPetData.Slot(19, "", true, false, false));
        assertNull(EquipmentPetData.equipmentSlots("Stats & Equipment", slots));
        slots.set(19, new EquipmentPetData.Slot(19, "§7Empty Cloak Slot", false, false, false));
        assertArrayEquals(
                new int[] {10, 19, 28, 37},
                EquipmentPetData.equipmentSlots("Stats & Equipment", slots));
        assertTrue(EquipmentPetData.emptyEquipment("§7Empty Cloak Slot"));
        assertTrue(EquipmentPetData.emptyEquipment("Slot 3"));
        assertFalse(EquipmentPetData.emptyEquipment("Equipment Cloak"));
    }

    @Test
    void wardrobeRequiresExactlyOneServerConfirmedSelectedColumn() {
        var slots = equipment();
        for (int i = 0; i < 54; i++)
            slots.set(i, new EquipmentPetData.Slot(i, "", false, true, false));
        for (int i : new int[] {2, 11, 20, 29})
            slots.set(i, new EquipmentPetData.Slot(i, "Gear", false, false, false));
        assertNull(EquipmentPetData.equipmentSlots("Equipment Sets", slots));
        slots.set(38, new EquipmentPetData.Slot(38, "Equipped", false, false, true));
        assertArrayEquals(
                new int[] {2, 11, 20, 29},
                EquipmentPetData.equipmentSlots("(2/3) Equipment Sets", slots));
        slots.set(39, new EquipmentPetData.Slot(39, "Equipped", false, false, true));
        assertNull(EquipmentPetData.equipmentSlots("Equipment Sets", slots));
    }

    @Test
    void passiveSignalsNeverTreatOtherPlayersOrUnrelatedNumbersAsCurrentPet() {
        assertEquals("Ender Dragon", EquipmentPetData.petDisplayName("§6[Lvl 100] Ender Dragon ✦"));
        assertEquals(
                new EquipmentPetData.PetSignal("Golden Dragon", false),
                EquipmentPetData.chatPet(
                        "§aAutopet equipped your [Lvl 200] Golden Dragon! VIEW RULE"));
        assertEquals(
                new EquipmentPetData.PetSignal("Sheep", false),
                EquipmentPetData.chatPet("You summoned your Sheep!"));
        assertTrue(EquipmentPetData.chatPet("You despawned your Sheep!").empty());
        assertNull(EquipmentPetData.chatPet("[VIP] Bob: You summoned your Sheep!"));
        assertNull(EquipmentPetData.tabPet(List.of("Players", "[Lvl 100] Sheep", "Skills: 20")));
        assertEquals(
                "Sheep",
                EquipmentPetData.tabPet(List.of("Pet:", "[Lvl 100] Sheep", "Skills: 20")).name());
        assertNull(EquipmentPetData.tabPet(List.of("Pet:", "Skills:", "[Lvl 100] Sheep")));
        assertTrue(EquipmentPetData.tabPet(List.of("Pet: None")).empty());
        assertNull(EquipmentPetData.tabPet(List.of("Pet:", "Loading...")));
        assertTrue(EquipmentPetData.petsMenu("Pets (1/2)"));
        assertFalse(EquipmentPetData.petsMenu("Pets Auction"));
    }

    @Test
    void unknownAndConfirmedEmptyAreDifferentAndNewUncachedPetDropsTheOldIcon() {
        var state = new EquipmentPetData<String>();
        state.activate("a", "", "normal", 1);
        assertFalse(state.equipmentKnown(0));
        assertFalse(state.petKnown());
        state.equipment(0, null);
        assertTrue(state.equipmentKnown(0));
        assertNull(state.equipment(0));
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "one", "skin1", "LEGENDARY"),
                "sheep",
                true);
        assertEquals("sheep", state.pet());
        assertTrue(state.petKnown());
        state.selectPet("Golden Dragon");
        assertNull(state.pet());
        assertFalse(state.petKnown());
        assertEquals("Golden Dragon", state.petName());
        state.noPet();
        assertTrue(state.petKnown());
        assertNull(state.pet());
        assertEquals("", state.petName());
    }

    @Test
    void sameNameDifferentPetsAreNotInventedFromAnAutopetName() {
        var state = new EquipmentPetData<String>();
        state.activate("a", "p", "normal", 1);
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "one", "skin1", "LEGENDARY"),
                "one",
                false);
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "two", "skin2", "LEGENDARY"),
                "two",
                false);
        state.selectPet("Sheep");
        assertFalse(state.petKnown());
        assertNull(state.pet());
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "two", "skin2", "LEGENDARY"),
                "confirmed-two",
                true);
        assertEquals("confirmed-two", state.pet());
        assertTrue(state.petKnown());
    }

    @Test
    void laterMenuEntriesCanMakeAnEarlierNameOnlyMatchAmbiguous() {
        var state = new EquipmentPetData<String>();
        state.activate("a", "p", "normal", 1);
        state.selectPet("Sheep");
        assertFalse(state.petKnown());
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "one", "skin1", "LEGENDARY"),
                "one",
                false);
        assertTrue(state.petKnown());
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "two", "skin2", "LEGENDARY"),
                "two",
                false);
        assertFalse(state.petKnown());
        assertNull(state.pet());
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "one", "skin1", "LEGENDARY"),
                "one",
                true);
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "two", "skin2", "LEGENDARY"),
                "two",
                false);
        assertEquals("one", state.pet());
        assertTrue(state.petKnown());
    }

    @Test
    void profileEpochAndRealmIsolationPreserveOnlyConfirmedProfileEquipment() {
        var state = new EquipmentPetData<String>();
        state.activate("a", "", "normal", 1);
        state.equipment(0, "unknown-profile");
        state.activate("a", "", "normal", 2);
        assertFalse(state.equipmentKnown(0));
        state.equipment(0, "normal");
        state.activate("a", "p", "normal", 2);
        assertEquals("normal", state.equipment(0));
        state.activate("a", "p", "rift", 2);
        assertFalse(state.equipmentKnown(0));
        state.equipment(0, "rift");
        state.activate("a", "p", "safari", 2);
        assertFalse(state.equipmentKnown(0));
        state.equipment(0, "safari");
        state.activate("a", "p", "normal", 3);
        assertEquals("normal", state.equipment(0));
        assertFalse(state.petKnown());
        state.activate("a", "other-profile", "normal", 3);
        assertFalse(state.equipmentKnown(0));
        state.activate("a", "p", "rift", 3);
        assertEquals("rift", state.equipment(0));
        state.activate("b", "p", "rift", 3);
        assertFalse(state.equipmentKnown(0));
        state.activate("a", "p", "normal", 3);
        assertEquals("normal", state.equipment(0));
        state.activate("a", "", "normal", 1);
        assertEquals("unknown-profile", state.equipment(0));
    }

    @Test
    void repeatedWorldObservationWithSameSessionIdentityKeepsPetAndEquipment() {
        for (String profile : List.of("", "confirmed-profile")) {
            var state = new EquipmentPetData<String>();
            state.activate("a", profile, "normal", 1);
            state.equipment(0, "necklace");
            state.observePet(
                    new EquipmentPetData.Pet("Sheep", "SHEEP", "one", "skin", "LEGENDARY"),
                    "sheep",
                    true);
            for (int warp = 0; warp < 4; warp++) state.activate("a", profile, "normal", 1);
            assertEquals("necklace", state.equipment(0));
            assertEquals("sheep", state.pet());
            assertTrue(state.petKnown());
        }
    }

    @Test
    void profileIdsAreServerShapedAndSafariIsNotGalatea() {
        assertEquals(
                "123456781234123412341234567890ab",
                EquipmentPetData.profileId("§aProfile ID: 12345678-1234-1234-1234-1234567890ab"));
        assertEquals(
                "",
                EquipmentPetData.profileId(
                        "Bob: Profile ID: 12345678-1234-1234-1234-1234567890ab"));
        assertEquals("Apple", EquipmentPetData.profileName("Profile: Apple"));
        assertEquals(
                "Raspberry",
                EquipmentPetData.profileName("You are playing on profile: Raspberry (Co-op)"));
        assertEquals("Raspberry", EquipmentPetData.profileName("Profile: Raspberry ♲"));
        assertEquals("Coconut", EquipmentPetData.profileName("Profile: Coconut (Ironman)"));
        assertEquals("safari", EquipmentPetData.realm("safari"));
        assertEquals("rift", EquipmentPetData.realm("rift"));
        assertEquals("normal", EquipmentPetData.realm("foraging_2"));
    }

    @Test
    void profileConfirmationRestoresPreviousSelectionWithoutErasingSnapshots() {
        var state = new EquipmentPetData<String>();
        state.activate("a", "p", "normal", 1);
        state.observePet(
                new EquipmentPetData.Pet("Sheep", "SHEEP", "one", "skin", "LEGENDARY"),
                "sheep",
                true);
        state.activate("a", "", "normal", 2);
        state.activate("a", "p", "normal", 2);
        assertTrue(state.petKnown());
        assertEquals("sheep", state.pet());
        state.activate("a", "", "normal", 3);
        state.selectPet("Sheep");
        assertFalse(state.petKnown());
        state.activate("a", "p", "normal", 3);
        assertTrue(state.petKnown());
        assertEquals("sheep", state.pet());
    }

    @Test
    void cachedPetsAreNotEvictedAndSelectionsSurviveAccountAndRealmRoundTrips() {
        var s = new EquipmentPetData<String>();
        s.activate("a", "p", "normal", 1);
        for (int i = 0; i < 300; i++)
            s.observePet(
                    new EquipmentPetData.Pet("Pet" + i, "PET", "id" + i, "", ""),
                    "icon" + i,
                    i == 0);
        s.equipment(0, "necklace");
        s.activate("a", "p", "rift", 1);
        assertNull(s.pet());
        s.activate("b", "p", "normal", 1);
        assertFalse(s.equipmentKnown(0));
        s.activate("a", "p", "normal", 1);
        assertEquals("icon0", s.pet());
        assertEquals("necklace", s.equipment(0));
        s.noPet();
        s.selectPet("Pet0");
        assertEquals("icon0", s.pet());
    }
}
