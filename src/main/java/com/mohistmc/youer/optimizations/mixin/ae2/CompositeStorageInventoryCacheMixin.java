package com.mohistmc.youer.optimizations.mixin.ae2;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.storage.CompositeStorage;
import com.mohistmc.youer.optimizations.ae2.CompositeStorageView;
import com.mohistmc.youer.optimizations.ae2.InventoryCacheView;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The inventory cache behind every AE2 storage bus ({@code CompositeStorage$InventoryCache}).
 * <p>
 * A storage bus rescans its inventory on each of its ticks and diffs the new scan against the previous one, only
 * to decide whether to tick faster or slower. AE2 finishes the whole diff even after the first difference, which
 * on an inventory whose counts move every tick is two full map lookups per item per tick for a yes it already
 * had. {@link #update()} stops at the first difference; its result and buffers are otherwise identical to AE2's.
 */
@Mixin(targets = "appeng.me.storage.CompositeStorage$InventoryCache", remap = false)
public abstract class CompositeStorageInventoryCacheMixin implements InventoryCacheView {

    @Shadow
    private KeyCounter frontBuffer;

    @Shadow
    private KeyCounter backBuffer;

    @Unique
    private CompositeStorage youer$owner;

    @Shadow
    public abstract boolean contains(AEKey what);

    @Inject(method = "<init>", at = @At("RETURN"))
    private void youer$attach(CompositeStorage owner, CallbackInfo ci) {
        this.youer$owner = owner;
        ((CompositeStorageView) owner).youer$attachCache(this);
    }

    @Override
    public boolean youer$contains(AEKey what) {
        return contains(what);
    }

    /**
     * @author Youer
     * @reason Stop diffing at the first difference; see the class comment. {@code YouerOptimizationsPlugin} applies
     * this only while AE2's own {@code update()} makes exactly the calls reproduced here, in the same order.
     */
    @Overwrite
    public boolean update() {
        // Flip back & front buffer and start building a new list
        KeyCounter tmp = backBuffer;
        backBuffer = frontBuffer;
        frontBuffer = tmp;
        frontBuffer.reset();

        for (MEStorage storage : ((CompositeStorageView) youer$owner).youer$storages().values()) {
            storage.getAvailableStacks(frontBuffer);
        }

        boolean changed = false;
        for (Object2LongMap.Entry<AEKey> entry : frontBuffer) {
            long old = backBuffer.get(entry.getKey());
            if (old == 0 || old != entry.getLongValue()) {
                changed = true;
                break;
            }
        }
        if (!changed) {
            // Account for removals
            for (Object2LongMap.Entry<AEKey> oldEntry : backBuffer) {
                if (frontBuffer.get(oldEntry.getKey()) == 0) {
                    changed = true;
                    break;
                }
            }
        }

        frontBuffer.removeZeros();
        return changed;
    }
}
