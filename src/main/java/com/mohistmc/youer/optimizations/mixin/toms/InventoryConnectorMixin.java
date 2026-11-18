package com.mohistmc.youer.optimizations.mixin.toms;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops a Tom's Simple Storage inventory connector from counting Sophisticated Storage items twice.
 * <p>
 * The connector adds every inventory block touching its network. A Sophisticated Storage controller exposes the
 * contents of all the storages it controls, and those storages usually touch it, so the connector reads each of
 * their items once through the controller and once from the storage itself. Terminals then show double counts, and
 * taking the shown amount only yields what is really there.
 * <p>
 * Before the connector builds its inventory list from the blocks it found, this drops every block that a controller
 * also found by the connector already serves. A storage reached without its controller is still read directly, so
 * nothing disappears from the network. Sophisticated Core is reached by reflection; Youer has no compile-time
 * dependency on it.
 */
@Mixin(targets = "com.tom.storagemod.block.entity.InventoryConnectorBlockEntity", remap = false)
public abstract class InventoryConnectorMixin {

    @Unique
    private static final String YOUER$CONTROLLER_CLASS = "net.p3pp3rf1y.sophisticatedcore.controller.ControllerBlockEntityBase";

    @Unique
    private static Class<?> youer$controllerClass;

    @Unique
    private static final String YOUER$STORAGE_CLASS = "net.p3pp3rf1y.sophisticatedcore.controller.IControllableStorage";

    @Unique
    private static Method youer$isStorageConnected;

    @Unique
    private static Class<?> youer$storageClass;

    @Unique
    private static Method youer$getControlledStorageBlockPos;

    @Unique
    private static boolean youer$lookupDone;

    /**
     * The map is the position-to-side map of every inventory block the scan found; the {@code forEach} on it turns
     * each entry into an inventory access.
     */
    @Redirect(
            method = "detectTouchingInventories",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V", ordinal = 0)
    )
    private void youer$skipControlledStorages(Map<Object, Object> found, BiConsumer<Object, Object> action) {
        youer$withoutControlledStorages(found).forEach(action);
    }

    @Unique
    private Map<Object, Object> youer$withoutControlledStorages(Map<Object, Object> found) {
        if (found.isEmpty() || !youer$lookup()) {
            return found;
        }
        Level level = ((BlockEntity) (Object) this).getLevel();
        if (level == null) {
            return found;
        }
        List<Object> controllers = new ArrayList<>();
        for (Object key : found.keySet()) {
            if (key instanceof BlockPos pos) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be != null && youer$controllerClass.isInstance(be)) {
                    controllers.add(be);
                }
            }
        }
        if (controllers.isEmpty()) {
            return found;
        }
        Map<Object, Object> filtered = new LinkedHashMap<>(found);
        filtered.keySet().removeIf(key -> key instanceof BlockPos pos && youer$servedByController(level, controllers, pos));
        return filtered;
    }

    /**
     * A controller registers a multi-block storage (a double chest) only under its main block, while the connector
     * may have kept either half, so the storage's main position is checked as well as its own.
     */
    @Unique
    private static boolean youer$servedByController(Level level, List<Object> controllers, BlockPos pos) {
        BlockPos mainPos = pos;
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null && youer$storageClass.isInstance(be)) {
            try {
                Object main = youer$getControlledStorageBlockPos.invoke(be);
                if (main instanceof BlockPos p) {
                    mainPos = p;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // fall back to the block's own position
            }
        }
        for (Object controller : controllers) {
            try {
                if (((BlockEntity) controller).getBlockPos().equals(pos)) {
                    return false;
                }
                if ((boolean) youer$isStorageConnected.invoke(controller, pos)
                        || (!mainPos.equals(pos) && (boolean) youer$isStorageConnected.invoke(controller, mainPos))) {
                    return true;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // leave the block in; a double count is better than a missing inventory
            }
        }
        return false;
    }

    @Unique
    private static boolean youer$lookup() {
        if (!youer$lookupDone) {
            youer$lookupDone = true;
            try {
                Class<?> cls = Class.forName(YOUER$CONTROLLER_CLASS, false, InventoryConnectorMixin.class.getClassLoader());
                youer$isStorageConnected = cls.getMethod("isStorageConnected", BlockPos.class);
                Class<?> storage = Class.forName(YOUER$STORAGE_CLASS, false, InventoryConnectorMixin.class.getClassLoader());
                youer$getControlledStorageBlockPos = storage.getMethod("getControlledStorageBlockPos");
                youer$storageClass = storage;
                youer$controllerClass = cls;
            } catch (ReflectiveOperationException | LinkageError ignored) {
                youer$controllerClass = null;
            }
        }
        return youer$controllerClass != null;
    }
}
