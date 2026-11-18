package com.mohistmc.youer.optimizations.ae2;

import appeng.api.stacks.AEKey;

/**
 * Implemented on AE2's {@code CompositeStorage$InventoryCache} by {@code CompositeStorageInventoryCacheMixin}.
 */
public interface InventoryCacheView {

    boolean youer$contains(AEKey what);
}
