// Type/helmet mapping adapted from SkyDiao (MIT), originally Skyblocker (LGPL-3.0).
// See THIRD_PARTY_NOTICES.md and licenses/.
package dev.sanctuaryorbs.mining;

public enum CorpseIdentity {
    LAPIS("LAPIS_ARMOR_HELMET", 0xff5555ff),
    UMBER("ARMOR_OF_YOG_HELMET", 0xffffaa00),
    TUNGSTEN("MINERAL_HELMET", 0xffaaaaaa),
    VANGUARD("VANGUARD_HELMET", 0xff55ffff);
    public final String helmet;
    public final int color;

    CorpseIdentity(String helmet, int color) {
        this.helmet = helmet;
        this.color = color;
    }

    public String key() {
        return "corpses.type." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public static CorpseIdentity identify(String itemId) {
        for (var type : values()) if (type.helmet.equals(itemId)) return type;
        return null;
    }
}
