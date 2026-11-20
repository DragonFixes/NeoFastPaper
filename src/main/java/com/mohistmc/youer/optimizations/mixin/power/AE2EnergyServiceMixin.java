package com.mohistmc.youer.optimizations.mixin.power;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.me.service.EnergyService;
import com.mohistmc.youer.feature.InfinitePower;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Powers every AE2 grid without an energy source while {@code custom.infinite_power} is on.
 * <p>
 * Every power draw on a grid (idle drain, crafting, storage, terminals) goes through {@code extractAEPower}, so
 * paying it in full keeps the grid's own power check satisfied. Nodes ask {@code isNetworkPowered} whether they
 * are powered; answering it directly skips the 30 ticks AE2 waits before announcing a grid as powered.
 */
@Mixin(value = EnergyService.class, remap = false)
public abstract class AE2EnergyServiceMixin {

    @Inject(method = "extractAEPower(DLappeng/api/config/Actionable;Lappeng/api/config/PowerMultiplier;)D", at = @At("HEAD"), cancellable = true)
    private void youer$infiniteExtract(double amount, Actionable mode, PowerMultiplier multiplier, CallbackInfoReturnable<Double> cir) {
        if (InfinitePower.enabled) {
            cir.setReturnValue(amount);
        }
    }

    @Inject(method = "isNetworkPowered", at = @At("HEAD"), cancellable = true)
    private void youer$alwaysPowered(CallbackInfoReturnable<Boolean> cir) {
        if (InfinitePower.enabled) {
            cir.setReturnValue(true);
        }
    }
}
