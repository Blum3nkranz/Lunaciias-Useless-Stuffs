package dev.sanctuaryorbs.shards;

import java.util.Objects;

/** Pure representation of a two-input Attribute Shard fusion recipe. */
public record FusionRecipe(
        String outputId, String input1, String input2, int outputQuantity, boolean reptile) {
    public double effectiveOutput(double crocodileMultiplier) {
        double base = Math.max(1, outputQuantity);
        return reptile ? base * crocodileMultiplier : base;
    }

    public boolean sameRecipe(FusionRecipe other) {
        if (other == null) return false;
        if (!Objects.equals(outputId, other.outputId)) return false;
        if (outputQuantity != other.outputQuantity) return false;
        if (reptile != other.reptile) return false;
        boolean directMatch =
                Objects.equals(input1, other.input1) && Objects.equals(input2, other.input2);
        boolean swappedMatch =
                Objects.equals(input1, other.input2) && Objects.equals(input2, other.input1);
        return directMatch || swappedMatch;
    }
}
