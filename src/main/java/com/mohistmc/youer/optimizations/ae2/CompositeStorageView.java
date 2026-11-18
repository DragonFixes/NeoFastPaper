package com.mohistmc.youer.optimizations.ae2;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.storage.MEStorage;
import java.util.Map;

/**
 * Implemented on AE2's {@code CompositeStorage} (the storage behind every storage bus) by
 * {@code CompositeStorageMixin}.
 */
public interface CompositeStorageView {

    Map<AEKeyType, MEStorage> youer$storages();

    void youer$attachCache(InventoryCacheView cache);

    /**
     * @return {@code true} only when the bus's last inventory scan is current and did not see {@code what};
     * {@code false} means "present or unknown"
     */
    boolean youer$knownAbsent(AEKey what);
}
