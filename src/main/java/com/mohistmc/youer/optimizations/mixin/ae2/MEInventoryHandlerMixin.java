package com.mohistmc.youer.optimizations.mixin.ae2;

import appeng.api.config.IncludeExclude;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.me.storage.DelegatingMEInventory;
import appeng.me.storage.MEInventoryHandler;
import appeng.util.prioritylist.IPartitionList;
import com.mohistmc.youer.optimizations.ae2.CompositeStorageView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Skips the inventory scan in {@code isPreferredStorageFor} when a storage bus already knows the item is absent.
 * <p>
 * Every item inserted into an ME network asks each storage, in priority order, whether it "prefers" the item,
 * and AE2 answers for a storage bus by simulating a one-item extract from the attached inventory: a walk over
 * every slot. Against a large inventory that is a full slot walk per inserted item, and the answer is almost
 * always "no". When the bus's last scan saw none of the item and AE2 has not inserted or extracted through the
 * bus since ({@link CompositeStorageView#youer$knownAbsent}), the walk is skipped and the answer is computed
 * without it.
 * <p>
 * A "present" or uncertain cache still runs AE2's walk, so this never claims a storage holds an item it does not.
 * The only difference from AE2 is an item that something outside AE2 put into the inventory since the bus last
 * scanned it: AE2 would prefer this storage for it, and here it is routed by priority alone until the next scan,
 * which is the same view AE2's own terminals have of that inventory.
 */
@Mixin(value = MEInventoryHandler.class, remap = false)
public abstract class MEInventoryHandlerMixin extends DelegatingMEInventory {

    @Shadow
    private IPartitionList partitionList;

    @Shadow
    private IncludeExclude partitionListMode;

    private MEInventoryHandlerMixin(MEStorage delegate) {
        super(delegate);
    }

    @Inject(method = "isPreferredStorageFor", at = @At("HEAD"), cancellable = true)
    private void youer$skipKnownAbsent(AEKey input, IActionSource source, CallbackInfoReturnable<Boolean> cir) {
        MEStorage delegate = getDelegate();
        if (delegate instanceof CompositeStorageView composite && composite.youer$knownAbsent(input)) {
            boolean listed = partitionListMode == IncludeExclude.WHITELIST && partitionList.isListed(input);
            cir.setReturnValue(listed || delegate.isPreferredStorageFor(input, source));
        }
    }
}
