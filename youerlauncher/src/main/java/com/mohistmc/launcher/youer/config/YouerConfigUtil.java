/*
 * Copyright (C) MohistMC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.mohistmc.launcher.youer.config;

import com.mohistmc.i18n.i18n;
import com.mohistmc.launcher.youer.Main;
import com.mohistmc.yaml.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public class YouerConfigUtil {

    public static final String CONFIG_DIR = "nfp-configs";
    public static final String LEGACY_CONFIG_DIR = "youer-config";
    public static final String MAIN_CONFIG = "neofastpaper.yml";
    public static final String LEGACY_MAIN_CONFIG = "youer.yml";

    static {
        // Runs before yml loads below, so a server upgraded from Youer reads its existing settings.
        migrateLegacyConfigs();
    }

    public static final File youer_yml = new File(CONFIG_DIR, MAIN_CONFIG);
    public static final YamlConfiguration yml = YamlConfiguration.loadConfiguration(youer_yml);

    /**
     * Moves a Youer-era {@code youer-config/} folder to {@code nfp-configs/} and renames
     * {@code youer.yml} to {@code neofastpaper.yml}. Files already present in the new location win;
     * anything that cannot be moved stays in the old folder, which is kept unless it ends up empty.
     */
    static void migrateLegacyConfigs() {
        Path legacy = Path.of(LEGACY_CONFIG_DIR);
        Path target = Path.of(CONFIG_DIR);
        try {
            if (Files.isDirectory(legacy)) {
                if (Files.notExists(target)) {
                    Files.move(legacy, target);
                    System.out.println("Moved " + LEGACY_CONFIG_DIR + "/ to " + CONFIG_DIR + "/");
                } else {
                    mergeInto(legacy, target);
                    deleteIfEmpty(legacy);
                }
            }
            Path oldMain = target.resolve(LEGACY_MAIN_CONFIG);
            Path newMain = target.resolve(MAIN_CONFIG);
            if (Files.isRegularFile(oldMain) && Files.notExists(newMain)) {
                Files.move(oldMain, newMain);
                System.out.println("Renamed " + CONFIG_DIR + "/" + LEGACY_MAIN_CONFIG + " to " + MAIN_CONFIG);
            }
        } catch (IOException e) {
            System.err.println("Could not move " + LEGACY_CONFIG_DIR + "/ to " + CONFIG_DIR + "/: " + e);
        }
    }

    private static void mergeInto(Path from, Path to) throws IOException {
        try (Stream<Path> entries = Files.list(from)) {
            for (Path entry : entries.toList()) {
                Path dest = to.resolve(entry.getFileName().toString());
                if (Files.isDirectory(entry) && Files.isDirectory(dest)) {
                    mergeInto(entry, dest);
                    deleteIfEmpty(entry);
                } else if (Files.notExists(dest)) {
                    Files.move(entry, dest);
                }
            }
        }
    }

    private static void deleteIfEmpty(Path dir) throws IOException {
        try (Stream<Path> entries = Files.list(dir)) {
            if (entries.findAny().isEmpty()) {
                Files.delete(dir);
            }
        }
    }

    public static void init() {
        try {
            if (!youer_yml.exists()) {
                youer_yml.getParentFile().mkdirs();
                youer_yml.createNewFile();
            }
        } catch (Exception ignored) {
        }
    }

    public static boolean NETWORKMANAGER_DEBUG() {
        String key = "networkmanager.debug";
        if (yml.get(key) == null) {
            yml.set(key, false);
            save();
        }
        return yml.getBoolean(key, false);
    }

    public static List<String> NETWORKMANAGER_INTERCEPT() {
        String key = "networkmanager.intercept";
        if (yml.get(key) == null) {
            yml.set(key, List.of());
            save();
        }
        return yml.getStringList(key);
    }

    public static boolean CHECK_LIBRARIES() {
        String key = "youer.libraries.check";
        if (yml.get(key) == null) {
            yml.set(key, true);
            save();
        }
        return yml.getBoolean(key, true);
    }

    public static boolean aBoolean(String key, boolean defaultReturn) {
        return yml.getBoolean(key, defaultReturn);
    }

    public static void i18n() {
        Main.i18n = new i18n(Main.class.getClassLoader(), YOUERLANG());
    }

    public static void save() {
        try {
            yml.save(youer_yml);
        } catch (Exception ignored) {
        }
    }

    public static boolean isCN() {
        return YOUERLANG().contains("CN");
    }

    public static String YOUERLANG() {
        String key = "youer.lang";
        if (yml.get(key) == null) {
            yml.set(key, Locale.getDefault().toString());
            save();
        }
        return yml.getString(key, Locale.getDefault().toString());
    }

    public static boolean AutoDeleteMods() {
        String key = "youer.auto_delete_mods";
        if (yml.get(key) == null) {
            yml.set(key, true);
            save();
        }
        return yml.getBoolean(key, true);
    }
}
