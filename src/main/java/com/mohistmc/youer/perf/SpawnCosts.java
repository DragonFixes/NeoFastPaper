package com.mohistmc.youer.perf;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.EntityType;

/**
 * The entity types any {@code MobSpawnSettings} gives a spawn cost.
 * <p>
 * Natural spawning samples {@code NATURAL_MOB_SPAWNS} (biome-layered) only to ask {@code getMobSpawnCost(type)}: per
 * counted mob per tick, per spawn attempt and after a spawn. Only a few biome/type pairs define a cost (vanilla: soul
 * sand valley and warped forest), so almost every lookup ends in {@code null}. Every {@code MobSpawnSettings} is built
 * through one constructor, which registers its types here. For a type never registered, no settings anywhere can give
 * it a cost, whichever layers combine, so the side-effect-free lookup can only answer {@code null}.
 * <p>
 * Registration always runs, whatever the switch says: settings are built during registry and datapack loading,
 * before {@code neofastpaper.yml} is read. The set only grows and is safe to fill from loading threads.
 */
public final class SpawnCosts {
    private static final Set<EntityType<?>> TYPES_WITH_COST = ConcurrentHashMap.newKeySet();

    private SpawnCosts() {
    }

    /** Called by every {@code MobSpawnSettings} constructor. */
    public static void register(final Collection<EntityType<?>> typesWithCost) {
        TYPES_WITH_COST.addAll(typesWithCost);
    }

    /** False when no spawn settings can give {@code type} a cost, so its cost lookup would return {@code null}. */
    public static boolean mayHaveCost(final EntityType<?> type) {
        return !YouerPerf.spawnCostSkip || TYPES_WITH_COST.contains(type);
    }
}
