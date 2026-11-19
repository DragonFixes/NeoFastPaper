package com.mohistmc.youer.neoforge;

import com.mohistmc.youer.api.ServerAPI;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.inventory.CraftComplexRecipe;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

public class ModSpecialRecipe extends CraftComplexRecipe {

    private final Recipe<?> recipe;

    public ModSpecialRecipe(NamespacedKey id, Recipe<?> recipe) {
        super(id, new ItemStack(Material.AIR), null);
        this.recipe = recipe;
    }

    // A special recipe's output depends on its inputs, so there is no fixed result. Plugins (e.g. mcMMO) call this
    // while scanning every recipe, so it assembles against an empty input of the type the recipe expects and falls
    // back to AIR when the mod's assemble cannot handle an empty grid.
    @Override
    public @NotNull ItemStack getResult() {
        RecipeInput emptyInput = this.recipe instanceof CraftingRecipe
                ? CraftingInput.EMPTY
                : new SingleRecipeInput(net.minecraft.world.item.ItemStack.EMPTY);
        try {
            return CraftItemStack.asBukkitMirror(((Recipe) this.recipe).assemble(emptyInput));
        } catch (RuntimeException e) {
            return new ItemStack(Material.AIR);
        }
    }

    @Override
    public void addToRecipeManager() {
        ServerAPI.getNMSServer().getRecipeManager().addRecipe(new RecipeHolder<>(CraftNamespacedKey.toResourceKey(Registries.RECIPE, this.getKey()), this.recipe));
    }
}
