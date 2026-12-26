package dev.sanctuaryorbs.shards;

/** Pure data definition for a Hypixel SkyBlock Attribute Shard from SkyShards fusion data. */
public record ShardDefinition(
        String id,
        String name,
        String family,
        String type,
        String rarity,
        int fuseAmount,
        String internalId) {
    public boolean isReptile() {
        return family != null && family.contains("Reptile");
    }
}
