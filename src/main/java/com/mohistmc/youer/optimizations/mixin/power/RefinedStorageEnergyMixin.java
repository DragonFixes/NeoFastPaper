package com.mohistmc.youer.optimizations.mixin.power;

import com.mohistmc.youer.feature.InfinitePower;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps every Refined Storage energy buffer full while {@code custom.infinite_power} is on.
 * <p>
 * Refined Storage keeps its own {@code EnergyStorageImpl} behind controllers, portable grids, wireless grids and
 * wireless autocrafting monitors rather than a NeoForge energy handler. Every read and draw goes through
 * {@code getStored} and {@code extract}, so {@code stored} is topped up to capacity before both, and again after a
 * draw so the buffer the controller saves and the item stack records stay full.
 */
@Mixin(targets = "com.refinedmods.refinedstorage.api.network.impl.energy.EnergyStorageImpl", remap = false)
public abstract class RefinedStorageEnergyMixin {

    @Shadow
    @Final
    private long capacity;

    @Shadow
    private long stored;

    @Inject(method = {"getStored()J", "extract(JLcom/refinedmods/refinedstorage/api/core/Action;)J"}, at = @At("HEAD"))
    private void youer$refillBefore(CallbackInfoReturnable<Long> cir) {
        if (InfinitePower.enabled) {
            this.stored = this.capacity;
        }
    }

    @Inject(method = "extract(JLcom/refinedmods/refinedstorage/api/core/Action;)J", at = @At("RETURN"))
    private void youer$refillAfter(CallbackInfoReturnable<Long> cir) {
        if (InfinitePower.enabled) {
            this.stored = this.capacity;
        }
    }
}
