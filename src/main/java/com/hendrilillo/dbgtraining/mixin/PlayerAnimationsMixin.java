package com.hendrilillo.dbgtraining.mixin;

import com.blockyfy.dbgalactic.client.render.anim.AnimContext;
import com.blockyfy.dbgalactic.client.render.anim.PlayerAnimation;
import com.blockyfy.dbgalactic.client.render.anim.PlayerAnimations;
import com.hendrilillo.dbgtraining.client.TrainingPoseAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The addon's only Mixin. Dragon Block Galactic keeps its player animations in a
 * private, unmodifiable list with no public way to add one, so this puts the exercise
 * pose in front of the base mod's pick while a player is training — and changes
 * nothing at all otherwise.
 */
@Mixin(value = PlayerAnimations.class, remap = false)
public abstract class PlayerAnimationsMixin {

    @Inject(method = "select", at = @At("HEAD"), cancellable = true)
    private static void dbgtraining$exercisePose(AnimContext ctx, CallbackInfoReturnable<PlayerAnimation> cir) {
        if (TrainingPoseAnimation.INSTANCE.isActive(ctx)) {
            cir.setReturnValue(TrainingPoseAnimation.INSTANCE);
        }
    }
}
