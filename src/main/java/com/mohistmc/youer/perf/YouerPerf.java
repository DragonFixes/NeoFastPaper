package com.mohistmc.youer.perf;

/**
 * Switches for the gameplay-identical fast paths ported from FastPaper. Each one reaches the same answer as the
 * vanilla code with less work; turning one off runs the original code. Set from {@code performance.*} in
 * {@code neofastpaper.yml} by {@link com.mohistmc.youer.YouerConfig}; until then every switch is on.
 * <p>
 * The original calls stay in the method bodies behind each switch, so mod mixins that target them still find them.
 */
public final class YouerPerf {
    /** Inside-block effect collectors skip a flush when nothing was collected since the last one. */
    public static volatile boolean insideBlockSkipEmptyFlush = true;
    /** Look-and-interact (villagers, piglins) checks the entity type before the distance. */
    public static volatile boolean lookInteractTypeFirst = true;
    /** Look-and-interact visits only the sensed entities of the wanted type, through a per-memory type index. */
    public static volatile boolean lookInteractTypeIndex = true;
    /** Natural spawning looks up the biome only for water ambient mobs, the one category that reads it. */
    public static volatile boolean spawnLazyBiome = true;
    /** Natural spawning skips spawn-cost lookups for entity types no spawn settings give a cost. */
    public static volatile boolean spawnCostSkip = true;
    /** Ally checks skip the plugin ally-rule lookup while no plugin has added a rule. */
    public static volatile boolean allyFastPath = true;
    /** Noise biome lookups read loaded full chunks straight from the full-chunk table. */
    public static volatile boolean noiseBiomeFullChunk = true;
    /** Brain sensors sort nearby entities by precomputed distances instead of a comparator. */
    public static volatile boolean sensorSort = true;
    /** Brain behaviours cache Paper's per-entity-type tick-rate setting. */
    public static volatile boolean behaviorRateCache = true;
    /** Brain behaviours check their required memories from flat arrays. */
    public static volatile boolean behaviorFlatMemoryCheck = true;
    /** Gate behaviours (villager work, rest, play, idle) loop over their children by index. */
    public static volatile boolean gateIndexLoop = true;

    /**
     * Set the first time a plugin adds an allied rule to any entity, and never cleared. While false every rule map
     * is empty, so the plugin lookup in {@code Entity#considersEntityAsAlly} can only answer "no".
     */
    public static volatile boolean anyAllyRules;

    private YouerPerf() {
    }
}
