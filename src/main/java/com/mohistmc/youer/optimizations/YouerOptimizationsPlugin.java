package com.mohistmc.youer.optimizations;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

/**
 * Gates the mixins in {@code youer.optimizations.mixins.json}, Youer's patches for third-party mods.
 * <p>
 * Each mixin belongs to a group that names the mod it patches and every class, field and method the group's mixins
 * touch. A mixin is applied only when that mod is installed and all of those members are present in its bytecode;
 * otherwise the whole group is skipped with one log line and the mod runs unmodified. Groups are all-or-nothing
 * because their mixins call into each other through the interfaces they add.
 * <p>
 * {@code -Dyouer.optimizations=false} skips all of them; {@code -Dyouer.optimizations.disabled=<Name>,<Name>}
 * skips single mixins by simple class name.
 */
public class YouerOptimizationsPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LogManager.getLogger("NeoFastPaper");

    /**
     * A class a group needs, with the fields ({@code name:descriptor}) and methods ({@code name descriptor}) its
     * mixins shadow, inject into or overwrite, and the calls ({@code owner.name descriptor}) that must appear inside
     * a method because an injector targets them, keyed by that method. A method an {@code @Overwrite} replaces is
     * listed in {@code bodies} with its exact call sequence, so the overwrite is skipped as soon as the mod changes
     * what that method does rather than only when it renames something.
     */
    private record ClassCheck(String className, Set<String> fields, Set<String> methods, Map<String, Set<String>> calls,
                              Map<String, List<String>> bodies) {
        ClassCheck(String className, Set<String> fields, Set<String> methods) {
            this(className, fields, methods, Map.of(), Map.of());
        }

        ClassCheck(String className, Set<String> fields, Set<String> methods, Map<String, Set<String>> calls) {
            this(className, fields, methods, calls, Map.of());
        }
    }

    /** The calls AE2's {@code CompositeStorage$InventoryCache.update()} makes, in order, which its overwrite reproduces. */
    private static final List<String> AE2_INVENTORY_CACHE_UPDATE = List.of(
            "appeng/api/stacks/KeyCounter.reset ()V",
            "java/util/Map.values ()Ljava/util/Collection;",
            "java/util/Collection.iterator ()Ljava/util/Iterator;",
            "java/util/Iterator.hasNext ()Z",
            "java/util/Iterator.next ()Ljava/lang/Object;",
            "appeng/api/storage/MEStorage.getAvailableStacks (Lappeng/api/stacks/KeyCounter;)V",
            "appeng/api/stacks/KeyCounter.iterator ()Ljava/util/Iterator;",
            "java/util/Iterator.hasNext ()Z",
            "java/util/Iterator.next ()Ljava/lang/Object;",
            "it/unimi/dsi/fastutil/objects/Object2LongMap$Entry.getKey ()Ljava/lang/Object;",
            "appeng/api/stacks/KeyCounter.get (Lappeng/api/stacks/AEKey;)J",
            "it/unimi/dsi/fastutil/objects/Object2LongMap$Entry.getLongValue ()J",
            "appeng/api/stacks/KeyCounter.iterator ()Ljava/util/Iterator;",
            "java/util/Iterator.hasNext ()Z",
            "java/util/Iterator.next ()Ljava/lang/Object;",
            "it/unimi/dsi/fastutil/objects/Object2LongMap$Entry.getKey ()Ljava/lang/Object;",
            "appeng/api/stacks/KeyCounter.get (Lappeng/api/stacks/AEKey;)J",
            "appeng/api/stacks/KeyCounter.removeZeros ()V"
    );

    private record Group(List<String> modIds, List<ClassCheck> classes) {
    }

    private static final Map<String, Group> GROUPS = Map.of(
            "ae2-storage-bus", new Group(List.of("ae2"), List.of(
                    new ClassCheck("appeng.me.storage.CompositeStorage",
                            Set.of("storages:Ljava/util/Map;", "forceCacheRebuild:Z"),
                            Set.of("onTick ()Lappeng/api/networking/ticking/TickRateModulation;",
                                    "setStorages (Ljava/util/Map;)V")),
                    new ClassCheck("appeng.me.storage.CompositeStorage$InventoryCache",
                            Set.of("frontBuffer:Lappeng/api/stacks/KeyCounter;", "backBuffer:Lappeng/api/stacks/KeyCounter;"),
                            Set.of("<init> (Lappeng/me/storage/CompositeStorage;)V", "update ()Z",
                                    "contains (Lappeng/api/stacks/AEKey;)Z"),
                            Map.of(),
                            Map.of("update ()Z", AE2_INVENTORY_CACHE_UPDATE)),
                    new ClassCheck("appeng.me.storage.MEInventoryHandler",
                            Set.of("partitionList:Lappeng/util/prioritylist/IPartitionList;",
                                    "partitionListMode:Lappeng/api/config/IncludeExclude;"),
                            Set.of("isPreferredStorageFor (Lappeng/api/stacks/AEKey;Lappeng/api/networking/security/IActionSource;)Z"))
            )),
            "toms-sophisticated-controller", new Group(List.of("toms_storage", "sophisticatedcore"), List.of(
                    new ClassCheck("com.tom.storagemod.block.entity.InventoryConnectorBlockEntity",
                            Set.of(),
                            Set.of("detectTouchingInventories ()V"),
                            Map.of("detectTouchingInventories ()V", Set.of("java/util/Map.forEach (Ljava/util/function/BiConsumer;)V"))),
                    new ClassCheck("net.p3pp3rf1y.sophisticatedcore.controller.ControllerBlockEntityBase",
                            Set.of(),
                            Set.of("isStorageConnected (Lnet/minecraft/core/BlockPos;)Z")),
                    new ClassCheck("net.p3pp3rf1y.sophisticatedcore.controller.IControllableStorage",
                            Set.of(),
                            Set.of("getControlledStorageBlockPos ()Lnet/minecraft/core/BlockPos;"))
            )),
            // custom.infinite_power: these mixins check com.mohistmc.youer.feature.InfinitePower at run time
            "ae2-power-grid", new Group(List.of("ae2"), List.of(
                    new ClassCheck("appeng.me.service.EnergyService",
                            Set.of(),
                            Set.of("extractAEPower (DLappeng/api/config/Actionable;Lappeng/api/config/PowerMultiplier;)D",
                                    "isNetworkPowered ()Z"))
            )),
            "ae2-power-machines", new Group(List.of("ae2"), List.of(
                    new ClassCheck("appeng.blockentity.powersink.AEBasePoweredBlockEntity",
                            Set.of(),
                            Set.of("extractAEPower (DLappeng/api/config/Actionable;)D", "getInternalCurrentPower ()D",
                                    "getAECurrentPower ()D", "getInternalMaxPower ()D"))
            )),
            "ae2-power-items", new Group(List.of("ae2"), List.of(
                    new ClassCheck("appeng.items.tools.powered.powersink.AEBasePoweredItem",
                            Set.of(),
                            Set.of("extractAEPower (Lnet/minecraft/world/item/ItemStack;DLappeng/api/config/Actionable;)D",
                                    "getAECurrentPower (Lnet/minecraft/world/item/ItemStack;)D",
                                    "getAEMaxPower (Lnet/minecraft/world/item/ItemStack;)D"))
            )),
            "powah-power", new Group(List.of("powah"), List.of(
                    new ClassCheck("owmii.powah.lib.logistics.energy.Energy",
                            Set.of("capacity:J", "stored:J"),
                            Set.of("getStored ()J", "getEnergyStored ()J", "isEmpty ()Z", "isFull ()Z", "getPercent ()J",
                                    "subSized ()F", "toComparatorPower ()I", "consume (J)J",
                                    "extractEnergy (JLnet/neoforged/neoforge/transfer/transaction/TransactionContext;)J"))
            )),
            "refinedstorage-power", new Group(List.of("refinedstorage"), List.of(
                    new ClassCheck("com.refinedmods.refinedstorage.api.network.impl.energy.EnergyStorageImpl",
                            Set.of("capacity:J", "stored:J"),
                            Set.of("getStored ()J", "extract (JLcom/refinedmods/refinedstorage/api/core/Action;)J"))
            ))
    );

    /** Group of each mixin (class name relative to the mixin package). */
    private static final Map<String, String> MIXIN_GROUPS = Map.of(
            "ae2.CompositeStorageMixin", "ae2-storage-bus",
            "ae2.CompositeStorageInventoryCacheMixin", "ae2-storage-bus",
            "ae2.MEInventoryHandlerMixin", "ae2-storage-bus",
            "toms.InventoryConnectorMixin", "toms-sophisticated-controller",
            "power.AE2EnergyServiceMixin", "ae2-power-grid",
            "power.AE2PoweredBlockEntityMixin", "ae2-power-machines",
            "power.AE2PoweredItemMixin", "ae2-power-items",
            "power.PowahEnergyMixin", "powah-power",
            "power.RefinedStorageEnergyMixin", "refinedstorage-power"
    );

    private final Map<String, Boolean> groupResults = new HashMap<>();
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
        String group = MIXIN_GROUPS.get(name);
        if (group == null || !GROUPS.containsKey(group)) {
            LOGGER.warn("Youer optimization {} has no declared requirements; skipping it", name);
            return false;
        }
        return groupResults.computeIfAbsent(group, g -> checkGroup(g, GROUPS.get(g)));
    }

    private static boolean checkGroup(String name, Group group) {
        for (String modId : group.modIds()) {
            if (!isModLoaded(modId)) {
                LOGGER.debug("Youer optimizations {} skipped: {} is not installed", name, modId);
                return false;
            }
        }
        for (ClassCheck check : group.classes()) {
            ClassNode node = readClass(check.className());
            if (node == null) {
                LOGGER.warn("Youer optimizations {} skipped: class {} is missing", name, check.className());
                return false;
            }
            Set<String> fields = new HashSet<>();
            for (FieldNode field : node.fields) {
                fields.add(field.name + ":" + field.desc);
            }
            Map<String, MethodNode> methods = new HashMap<>();
            for (MethodNode method : node.methods) {
                methods.put(method.name + " " + method.desc, method);
            }
            for (String field : check.fields()) {
                if (!fields.contains(field)) {
                    LOGGER.warn("Youer optimizations {} skipped: {} has no field {}", name, check.className(), field);
                    return false;
                }
            }
            for (String method : check.methods()) {
                if (!methods.containsKey(method)) {
                    LOGGER.warn("Youer optimizations {} skipped: {} has no method {}", name, check.className(), method);
                    return false;
                }
            }
            for (Map.Entry<String, Set<String>> entry : check.calls().entrySet()) {
                List<String> calls = callsIn(methods.get(entry.getKey()));
                for (String call : entry.getValue()) {
                    if (!calls.contains(call)) {
                        LOGGER.warn("Youer optimizations {} skipped: {}.{} no longer calls {}", name, check.className(), entry.getKey(), call);
                        return false;
                    }
                }
            }
            for (Map.Entry<String, List<String>> entry : check.bodies().entrySet()) {
                if (!callsIn(methods.get(entry.getKey())).equals(entry.getValue())) {
                    LOGGER.warn("Youer optimizations {} skipped: {}.{} changed since the patch was written", name, check.className(), entry.getKey());
                    return false;
                }
            }
        }
        return true;
    }

    /** The method calls in a method body, in order, as {@code owner.name descriptor}. */
    private static List<String> callsIn(MethodNode method) {
        List<String> calls = new ArrayList<>();
        if (method != null) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call) {
                    calls.add(call.owner + "." + call.name + " " + call.desc);
                }
            }
        }
        return calls;
    }

    private static boolean isModLoaded(String modId) {
        LoadingModList mods = LoadingModList.get();
        return mods != null && mods.getModFileById(modId) != null;
    }

    /** Reads a class's bytecode without loading it, or returns {@code null} when it does not exist. */
    private static ClassNode readClass(String className) {
        try {
            return MixinService.getService().getBytecodeProvider().getClassNode(className.replace('.', '/'));
        } catch (Throwable ignored) {
            // fall through to reading the class file as a resource
        }
        String resource = className.replace('.', '/') + ".class";
        for (ClassLoader loader : new ClassLoader[]{Thread.currentThread().getContextClassLoader(), YouerOptimizationsPlugin.class.getClassLoader()}) {
            if (loader == null) {
                continue;
            }
            try (InputStream in = loader.getResourceAsStream(resource)) {
                if (in != null) {
                    ClassNode node = new ClassNode();
                    new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    return node;
                }
            } catch (Throwable ignored) {
                // try the next loader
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
