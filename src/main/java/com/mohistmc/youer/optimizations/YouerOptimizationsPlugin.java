package com.mohistmc.youer.optimizations;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.fml.loading.moddiscovery.ModInfo;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Gates the mixins in {@code youer.optimizations.mixins.json}, Youer's optimizations for third-party mods.
 * <p>
 * Each mixin names the mods it patches and the exact versions whose bytecode it was checked against. A mixin is
 * applied only when every one of those mods is installed at one of those versions; otherwise it is skipped with a
 * log line and the mod runs unmodified. Some of these mixins replace or bypass a method body, so applying them to
 * a version whose code moved on could silently drop that version's changes, which is why an unchecked version is
 * skipped rather than attempted.
 * <p>
 * {@code -Dyouer.optimizations=false} skips all of them; {@code -Dyouer.optimizations.disabled=<Name>,<Name>}
 * skips single mixins by simple class name.
 */
public class YouerOptimizationsPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LogManager.getLogger("Youer");

    /** AE2 releases whose storage classes match what the AE2 mixins were written against. */
    private static final Set<String> AE2 = Set.of("26.3.1-alpha", "26.3.2-alpha");

    /** Required mod id and accepted versions, per mixin (class name relative to the mixin package). */
    private static final Map<String, Map<String, Set<String>>> REQUIREMENTS = Map.of(
            "ae2.CompositeStorageMixin", Map.of("ae2", AE2),
            "ae2.CompositeStorageInventoryCacheMixin", Map.of("ae2", AE2),
            "ae2.MEInventoryHandlerMixin", Map.of("ae2", AE2)
    );

    private String mixinPackage;
    private boolean enabled = true;
    private Set<String> disabled = Set.of();

    @Override
    public void onLoad(String mixinPackage) {
        this.mixinPackage = mixinPackage + ".";
        this.enabled = !"false".equalsIgnoreCase(System.getProperty("youer.optimizations", "true"));
        String property = System.getProperty("youer.optimizations.disabled", "");
        if (!property.isBlank()) {
            this.disabled = new HashSet<>(Arrays.asList(property.trim().split("\\s*,\\s*")));
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String name = mixinClassName.startsWith(mixinPackage) ? mixinClassName.substring(mixinPackage.length()) : mixinClassName;
        String simpleName = name.substring(name.lastIndexOf('.') + 1);
        if (!enabled) {
            return false;
        }
        if (disabled.contains(simpleName) || disabled.contains(name)) {
            LOGGER.info("Youer optimization {} disabled by -Dyouer.optimizations.disabled", name);
            return false;
        }
        Map<String, Set<String>> requirements = REQUIREMENTS.get(name);
        if (requirements == null) {
            LOGGER.warn("Youer optimization {} has no declared mod requirements; skipping it", name);
            return false;
        }
        for (Map.Entry<String, Set<String>> requirement : requirements.entrySet()) {
            String version = modVersion(requirement.getKey());
            if (version == null) {
                LOGGER.debug("Youer optimization {} skipped: {} is not installed", name, requirement.getKey());
                return false;
            }
            if (!requirement.getValue().contains(version)) {
                LOGGER.warn("Youer optimization {} skipped: {} {} is not a checked version (checked: {})",
                        name, requirement.getKey(), version, requirement.getValue());
                return false;
            }
        }
        return true;
    }

    private static String modVersion(String modId) {
        LoadingModList mods = LoadingModList.get();
        if (mods == null) {
            return null;
        }
        for (ModInfo mod : mods.getMods()) {
            if (mod.getModId().equals(modId)) {
                return mod.getVersion().toString();
            }
        }
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        LOGGER.info("Applied Youer optimization {} to {}", mixinClassName.substring(mixinPackage.length()), targetClassName);
    }
}
