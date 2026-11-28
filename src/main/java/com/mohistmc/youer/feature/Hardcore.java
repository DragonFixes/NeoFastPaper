package com.mohistmc.youer.feature;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hardcore state of worlds.
 * <p>
 * Paper stores the hardcore flag per level ({@code paper:level_overrides}), copying it from the main world when a
 * level is first created and never again. A client, however, learns hardcore once, from the login packet for the
 * level it joins in, and keeps it through every respawn and dimension change. When the overworld, nether and end
 * of one save disagree, the client shows hardcore hearts and the hardcore death screen while the server respawns
 * the player normally, or the other way round. The three dimensions of the main save are therefore always kept on
 * the overworld's value; a separately created world has its own.
 */
public final class Hardcore {

    private static final Logger LOGGER = LoggerFactory.getLogger("NeoFastPaper");

    private Hardcore() {
    }

    private static boolean isMainDimension(ResourceKey<Level> key) {
        return key == Level.OVERWORLD || key == Level.NETHER || key == Level.END;
    }

    /** The levels that share {@code level}'s hardcore state: all three main dimensions, or the level alone. */
    public static List<ServerLevel> group(ServerLevel level) {
        if (!isMainDimension(level.dimension())) {
            return List.of(level);
        }
        List<ServerLevel> levels = new ArrayList<>(3);
        for (ServerLevel candidate : level.getServer().getAllLevels()) {
            if (isMainDimension(candidate.dimension())) {
                levels.add(candidate);
            }
        }
        return levels;
    }

    /**
     * Sets hardcore on {@code level} and the levels sharing its state. Turning hardcore on also sets the difficulty
     * to hard, as a world created in hardcore mode has. Returns the levels changed.
     */
    public static List<ServerLevel> set(ServerLevel level, boolean hardcore) {
        List<ServerLevel> levels = group(level);
        for (ServerLevel member : levels) {
            member.serverLevelData.setHardcore(hardcore);
            if (hardcore) {
                member.serverLevelData.setDifficulty(Difficulty.HARD);
            }
        }
        return levels;
    }

    /** Puts the nether and end of the main save back on the overworld's hardcore value. Runs once the levels load. */
    public static void syncDimensions(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return;
        }
        boolean hardcore = overworld.getLevelData().isHardcore();
        for (ServerLevel level : group(overworld)) {
            if (level.getLevelData().isHardcore() != hardcore) {
                LOGGER.info("Setting hardcore={} on {} to match the overworld", hardcore, level.dimension().identifier());
                level.serverLevelData.setHardcore(hardcore);
            }
        }
    }
}
