package com.mohistmc.youer.optimizations.mixin.power;

import appeng.api.config.Actionable;
import appeng.items.tools.powered.powersink.AEBasePoweredItem;
import com.mohistmc.youer.feature.InfinitePower;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps AE2's powered items (wireless terminals, portable cells, the matter cannon, the entropy manipulator and the
 * like) charged while {@code custom.infinite_power} is on. The item reports itself full and every draw on it is paid
 * in full; its stored charge is left as it is.
 */
@Mixin(value = AEBasePoweredItem.class, remap = false)
public abstract class AE2PoweredItemMixin {

    @Shadow
    public abstract double getAEMaxPower(ItemStack stack);

    @Inject(method = "extractAEPower", at = @At("HEAD"), cancellable = true)
    private void youer$infiniteExtract(ItemStack stack, double amount, Actionable mode, CallbackInfoReturnable<Double> cir) {
        if (InfinitePower.enabled) {
            cir.setReturnValue(amount);
        }
    }

    @Inject(method = "getAECurrentPower", at = @At("HEAD"), cancellable = true)
    private void youer$full(ItemStack stack, CallbackInfoReturnable<Double> cir) {
        if (InfinitePower.enabled) {
            cir.setReturnValue(getAEMaxPower(stack));
        }
    }
}
