package org.bukkit.craftbukkit.util;

import java.util.Arrays;
import org.bukkit.Material;
import org.bukkit.material.MaterialData;

/**
 * @deprecated legacy use only
 */
@Deprecated
public final class CraftLegacy {

    private CraftLegacy() {
    }

    public static Material fromLegacy(Material material) {
        if (material == null || !material.isLegacy()) {
            return material;
        }

        return org.bukkit.craftbukkit.legacy.CraftLegacy.fromLegacy(material);
    }

    public static Material fromLegacy(MaterialData materialData) {
        return org.bukkit.craftbukkit.legacy.CraftLegacy.fromLegacy(materialData);
    }

    // Youer start - modded materials are appended after the legacy block
    // Material's constants are laid out as [modern][legacy][modded]. Plugins see values() and
    // ordinal() through Commodore as modern_values() and modern_ordinal(), and javac's enum switch
    // sizes its lookup table by values().length and indexes it by ordinal(). Both therefore skip the
    // legacy block: modern_values() is [modern][modded], and a modded ordinal is shifted down by the
    // size of the legacy block so it indexes that array.
    private static final int LEGACY_START = Material.LEGACY_AIR.ordinal();
    private static volatile int legacyEnd = -1;

    private static int legacyEnd() {
        int end = legacyEnd;
        if (end < 0) {
            Material[] values = Material.values();
            end = LEGACY_START;
            while (end < values.length && values[end].isLegacy()) {
                end++;
            }
            legacyEnd = end;
        }
        return end;
    }

    public static Material[] modern_values() {
        Material[] values = Material.values();
        int end = legacyEnd();
        int modded = values.length - end;
        Material[] modern = Arrays.copyOf(values, LEGACY_START + modded);
        System.arraycopy(values, end, modern, LEGACY_START, modded);
        return modern;
    }

    public static int modern_ordinal(Material material) {
        if (material.isLegacy()) {
            // SPIGOT-4002: Fix for eclipse compiler manually compiling in default statements to lookupswitch
            throw new NoSuchFieldError("Legacy field ordinal: " + material);
        }

        int ordinal = material.ordinal();
        return ordinal < LEGACY_START ? ordinal : ordinal - (legacyEnd() - LEGACY_START);
    }
    // Youer end
}
