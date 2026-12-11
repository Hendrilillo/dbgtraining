package com.hendrilillo.dbgtraining.mixin;

import com.blockyfy.dbgalactic.capability.KiPlayer;
import com.hendrilillo.dbgtraining.item.CarriedWeight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Dumbbells you carry count as Dragon Block Galactic weight. The base mod only weighs its own
 * weighted gear, with no hook for other items, so its total gets the carried kilograms added
 * (kept up to date by CarriedWeight). Everything that reads the total follows: the burden on
 * movement, the training bonus, the HUD.
 */
@Mixin(value = KiPlayer.class, remap = false)
public abstract class KiPlayerWeightMixin implements CarriedWeight.Holder {

    @Unique
    private double dbgtraining$carriedKg;

    @Override
    public void dbgtraining$setCarriedKg(double kg) {
        dbgtraining$carriedKg = kg;
    }

    @Override
    public double dbgtraining$carriedKg() {
        return dbgtraining$carriedKg;
    }

    @Inject(method = "totalWeightKg", at = @At("RETURN"), cancellable = true)
    private void dbgtraining$addCarried(CallbackInfoReturnable<Double> cir) {
        if (dbgtraining$carriedKg > 0) {
            cir.setReturnValue(cir.getReturnValueD() + dbgtraining$carriedKg);
        }
    }
}
