package net.fabricmc.resourcetracker.crafting;

import java.util.Map;
import java.util.Set;

/** Concrete must expand to sand, gravel and dye. */
public final class ConcreteRegression {
    public static void main(String[] args) {
        RecipeIndex index = RecipeIndex.fromJson(Map.of("data/minecraft/recipe/black_concrete_powder.json",
                "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[\"minecraft:black_dye\","
                        + "\"minecraft:sand\",\"minecraft:sand\",\"minecraft:sand\",\"minecraft:sand\","
                        + "\"minecraft:gravel\",\"minecraft:gravel\",\"minecraft:gravel\",\"minecraft:gravel\"],"
                        + "\"result\":{\"id\":\"minecraft:black_concrete_powder\",\"count\":8}}"));
        var result = CraftingPlan.calculate(index, Map.of("minecraft:black_concrete", 12000L), Set.of(),
                Map.of(), Map.of(), Map.of(), Set.of());
        require(result, "sand", 6000);
        require(result, "gravel", 6000);
        require(result, "black_dye", 1500);
    }

    private static void require(CraftingPlan.Result result, String item, long expected) {
        var leaf = result.leaves().get("minecraft:" + item);
        if (leaf == null || leaf.required() != expected)
            throw new AssertionError(item + ": expected " + expected + ", got " + result.leaves());
    }
}
