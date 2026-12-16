// Adapted from Skyblocker 64fd061b9eee19cdd2392d3baf96ef780acc6435, LGPL-3.0-or-later.
// Copyright Skyblocker contributors. LUS changes: independent models, optional REI and no runtime Skyblocker dependency.
package dev.sanctuaryorbs.itemlist;

import java.util.List;
import java.util.Optional;

import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.Display;
import me.shedaniel.rei.api.common.display.DisplaySerializer;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.util.EntryStacks;

import net.minecraft.resources.Identifier;


/**
 * Skyblock Crafting Recipe display class for REI
 */
public class LusRecipeDisplay implements Display {

	private final Identifier category;
	private final LusRecipe recipe;

	public LusRecipeDisplay(LusRecipe recipe) {
		this.category = recipe.getCategoryIdentifier();
		this.recipe = recipe;
	}

	@Override
	public List<EntryIngredient> getInputEntries() {
		return recipe.getInputs().stream().map(EntryStacks::of).map(EntryIngredient::of).toList();
	}

	@Override
	public List<EntryIngredient> getOutputEntries() {
		return recipe.getOutputs().stream().map(EntryStacks::of).map(EntryIngredient::of).toList();
	}

	public LusRecipe getRecipe() {
		return recipe;
	}

	@Override
	public CategoryIdentifier<?> getCategoryIdentifier() {
		return CategoryIdentifier.of(category);
	}

	@Override
	public Optional<Identifier> getDisplayLocation() {
		return Optional.empty();
	}

	@Override
	public DisplaySerializer<? extends Display> getSerializer() {
		return null;
	}
}
