package com.mohistmc.youer.optimizations.mixin.power;

import com.mohistmc.youer.feature.InfinitePower;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps every Powah energy storage full while {@code custom.infinite_power} is on.
 * <p>
 * Powah's {@code Energy} answers every question from its private {@code stored} field, so the field is topped up to
 * capacity before each read and each draw rather than faking individual getters. {@code hasEnergy} and
 * {@code getEmpty} go through {@code isEmpty} and {@code getStored}. In {@code extractEnergy} the refill runs before
 * the transaction snapshot, so a reverted transaction returns to full.
 */
@Mixin(targets = "owmii.powah.lib.logistics.energy.Energy", remap = false)
public abstract class PowahEnergyMixin {

    @Shadow
    private long capacity;

    @Shadow
    private long stored;

    @Inject(method = {"getStored", "getEnergyStored", "isEmpty", "isFull", "getPercent", "subSized", "toComparatorPower"}, at = @At("HEAD"))
    private void youer$refillOnRead(CallbackInfoReturnable<?> cir) {
        if (InfinitePower.enabled) {
            this.stored = this.capacity;
        }
    }

    @Inject(method = {"consume(J)J", "extractEnergy(JLnet/neoforged/neoforge/transfer/transaction/TransactionContext;)J"}, at = @At("HEAD"))
    private void youer$refillOnDraw(CallbackInfoReturnable<Long> cir) {
        if (InfinitePower.enabled) {
            this.stored = this.capacity;
        }
    }
}
