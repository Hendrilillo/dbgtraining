package com.hendrilillo.dbgtraining.client;

import com.blockyfy.dbgalactic.client.render.anim.AnimContext;
import com.blockyfy.dbgalactic.client.render.anim.CombatAnimationPriority;
import com.blockyfy.dbgalactic.client.render.anim.Joint;
import com.blockyfy.dbgalactic.client.render.anim.ModelPose;
import com.blockyfy.dbgalactic.client.render.anim.PlayerAnimation;
import com.hendrilillo.dbgtraining.training.Exercise;
import net.minecraft.util.Mth;

/**
 * The exercise poses, drawn through Dragon Block Galactic's own animation system
 * (so they blend with its rig, outfits and body sliders instead of fighting them).
 * Added to the base mod's animation picker by PlayerAnimationsMixin.
 *
 * Each rep is a 0.6 s down-and-up motion started by the server's rep event; between
 * reps the pose holds. A failed rep sags for a moment. Strain (felt gravity and
 * weight) adds trembling.
 *
 * Angles are degrees in the base mod's convention (negative X = limb forward/up).
 * Body lean: the base mod rotates the whole body about its mid-height, and a
 * positive lean tips the head forward (face-down), the way its knockout falls.
 * The lean/bob pairs below are worked out so the toes stay on the ground while
 * the shoulders sit at arm's length (push-up) or forearm height (plank).
 */
public final class TrainingPoseAnimation implements PlayerAnimation {

    public static final TrainingPoseAnimation INSTANCE = new TrainingPoseAnimation();

    private static final float REP_SECONDS = 0.6f;
    private static final float SAG_SECONDS = 0.8f;

    private TrainingPoseAnimation() { }

    @Override
    public String id() {
        return "dbgtraining_exercise";
    }

    @Override
    public int priority() {
        return 365;
    }

    @Override
    public CombatAnimationPriority.Slot slot() {
        return CombatAnimationPriority.Slot.OVERRIDE;
    }

    @Override
    public boolean suppressLimbSwing() {
        return true;
    }

    @Override
    public boolean suppressAttackSwing() {
        return true;
    }

    @Override
    public float blendSeconds() {
        return 0.3f;
    }

    @Override
    public boolean isActive(AnimContext ctx) {
        return ctx.entity != null && ClientAnimState.get(ctx.entity.getUUID()) != null;
    }

    @Override
    public void animate(AnimContext ctx, ModelPose pose) {
        ClientAnimState.Entry e = ClientAnimState.get(ctx.entity.getUUID());
        if (e != null && e.exercise == com.hendrilillo.dbgtraining.mental.MentalManager.MEDITATION_ANIM) {
            meditate(pose, ctx.stableTime());
            return;
        }
        Exercise ex = e == null ? null : Exercise.byId(e.exercise);
        if (ex == null) {
            return;
        }
        long now = System.currentTimeMillis();
        float since = (now - e.lastEventMs) / 1000f;
        float motion = e.lastEvent == 1 && since < REP_SECONDS ? Mth.sin((float) Math.PI * since / REP_SECONDS) : 0f;
        float sag = e.lastEvent == 2 && since < SAG_SECONDS ? Mth.sin((float) Math.PI * since / SAG_SECONDS) : 0f;
        float t = ctx.stableTime();
        float tremble = e.strain * Mth.sin(t * 38f) * (1.0f + sag);

        switch (ex) {
            case PUSH_UPS -> pushUp(pose, motion, sag, tremble);
            case PLANK -> plank(pose, sag, tremble, (now - e.startMs) / 1000f);
            case DUMBBELLS -> curl(pose, motion, sag, tremble);
            case KI_CONDITIONING -> kiBrace(pose, t, since, e.lastEvent, tremble);
            case PULL_UPS -> pullUp(pose, motion, sag, tremble, lowBar(ctx));
        }
    }

    private static void pushUp(ModelPose pose, float motion, float sag, float tremble) {
        float down = Math.max(motion, sag * 0.7f);
        // Up: body 68° from vertical, arms straight down. Down: 83°, chest near the ground.
        pose.lean(68f + 15f * down);
        pose.bob(-0.43f - 0.23f * down);
        pose.roll(tremble * 1.5f);
        float armPitch = -68f + 38f * down;
        pose.rotate(Joint.RIGHT_ARM, armPitch, 0f, 10f);
        pose.rotate(Joint.LEFT_ARM, armPitch, 0f, -10f);
        pose.elbow(true, 100f * down);
        pose.elbow(false, 100f * down);
        pose.rotate(Joint.RIGHT_LEG, 0f, 0f, 2f);
        pose.rotate(Joint.LEFT_LEG, 0f, 0f, -2f);
        pose.rotate(Joint.HEAD, -35f - 10f * down, 0f, 0f);
    }

    private static void plank(ModelPose pose, float sag, float tremble, float heldSeconds) {
        float wobble = tremble * (1f + Math.min(2f, heldSeconds / 20f));
        // Body 76° from vertical on the forearms: upper arms straight down, forearms flat.
        pose.lean(76f + 3f * sag);
        pose.bob(-0.56f - 0.05f * sag);
        pose.roll(wobble * 2f);
        pose.rotate(Joint.RIGHT_ARM, -76f, 0f, 6f);
        pose.rotate(Joint.LEFT_ARM, -76f, 0f, -6f);
        pose.elbow(true, 90f);
        pose.elbow(false, 90f);
        pose.rotate(Joint.HEAD, -40f, 0f, 0f);
    }

    private static void curl(ModelPose pose, float motion, float sag, float tremble) {
        pose.rotate(Joint.RIGHT_ARM, -12f + tremble * 3f, 0f, 6f);
        pose.elbow(true, 15f + 115f * motion - 10f * sag);
        pose.rotate(Joint.LEFT_ARM, -8f, 0f, -6f);
        pose.elbow(false, 20f);
        pose.lean(-4f * motion + 6f * sag);
        pose.rotate(Joint.HEAD, 6f * motion, 0f, 0f);
    }

    /**
     * Ki self-conditioning: charging ki by beating your own chest, hands alternating
     * (about four blows a second); at release both palms slam the chest together and
     * the blast knocks the torso back.
     */
    private static void kiBrace(ModelPose pose, float t, float since, int lastEvent, float tremble) {
        float slam = lastEvent != 0 && since < 0.8f ? since / 0.8f : -1f;
        float right;
        float left;
        float recoil = 0f;
        if (slam >= 0f) {
            // 0-0.15: both hands smash in; then held on the chest while the body is thrown back.
            right = left = slam < 0.15f ? slam / 0.15f : 1f;
            recoil = slam < 0.15f ? 0f : Mth.sin((float) Math.PI * (slam - 0.15f) / 0.85f);
        } else {
            right = chestBlow(t * 2f);
            left = chestBlow(t * 2f + 0.5f);
        }
        chestArm(pose, true, right);
        chestArm(pose, false, left);
        float impact = Math.max(spike(right), spike(left));
        pose.lean(-3f * impact - 20f * recoil);
        pose.bob(-0.04f * recoil);
        pose.rotate(Joint.HEAD, 10f + 4f * impact - 30f * recoil, 0f, 0f);
        pose.roll(tremble + 2f * (right - left));
        pose.knee(true, 18f + 10f * recoil);
        pose.knee(false, 18f + 10f * recoil);
    }

    /** One fist blow: slow pull back (0) then a fast strike onto the chest (1). */
    private static float chestBlow(float phase) {
        float p = phase - (float) Math.floor(phase);
        if (p < 0.65f) {
            return 1f - p / 0.65f;          // pulling away from the chest
        }
        float k = (p - 0.65f) / 0.35f;
        return k * k;                        // accelerating into the hit
    }

    private static float spike(float hit) {
        return hit > 0.85f ? (hit - 0.85f) / 0.15f : 0f;
    }

    /** hit 0 = hand drawn back out in front, 1 = palm flat on the chest. */
    private static void chestArm(ModelPose pose, boolean right, float hit) {
        float side = right ? 1f : -1f;
        float pitch = -75f + 30f * hit;          // upper arm comes down and in on the blow
        float yaw = side * (5f - 35f * hit);     // swings toward the middle of the chest
        float z = side * (14f - 18f * hit);
        pose.rotate(right ? Joint.RIGHT_ARM : Joint.LEFT_ARM, pitch, yaw, z);
        pose.elbow(right, 55f + 70f * hit);      // forearm folds back onto the chest
    }

    /** Cross-legged meditation: sitting on the ground, hands resting on the knees, slow breathing. */
    private static void meditate(ModelPose pose, float t) {
        float breath = Mth.sin(t * 1.6f);
        pose.bob(-0.58f + 0.012f * breath);
        pose.rotate(Joint.RIGHT_LEG, -88f, 32f, 4f);
        pose.rotate(Joint.LEFT_LEG, -88f, -32f, -4f);
        pose.knee(true, 140f);
        pose.knee(false, 140f);
        pose.rotate(Joint.RIGHT_ARM, -38f, -8f, 14f);
        pose.rotate(Joint.LEFT_ARM, -38f, 8f, -14f);
        pose.elbow(true, 28f);
        pose.elbow(false, 28f);
        pose.rotate(Joint.HEAD, 12f + 2f * breath, 0f, 0f);
    }

    /** Standing inside the mod's own pull-up bar frame, whose bar is lower than iron bars overhead. */
    private static boolean lowBar(AnimContext ctx) {
        var e = ctx.entity;
        return e.level().getBlockState(e.blockPosition()).is(com.hendrilillo.dbgtraining.block.ModBlocks.PULL_UP_BAR.get());
    }

    private static void pullUp(ModelPose pose, float motion, float sag, float tremble, boolean lowBar) {
        float up = Math.max(0f, motion - sag * 0.3f);
        // Low bar (about 1.75 blocks): hang with the knees tucked back so the hands meet the bar.
        pose.bob((lowBar ? -0.42f : 0.20f) + 0.45f * up);
        pose.rotate(Joint.RIGHT_ARM, -172f + 40f * up, 0f, 10f + 15f * up);
        pose.rotate(Joint.LEFT_ARM, -172f + 40f * up, 0f, -10f - 15f * up);
        pose.elbow(true, 15f + 95f * up);
        pose.elbow(false, 15f + 95f * up);
        pose.rotate(Joint.RIGHT_LEG, -8f, 0f, 2f);
        pose.rotate(Joint.LEFT_LEG, -8f, 0f, -2f);
        pose.knee(true, lowBar ? 95f : 35f);
        pose.knee(false, lowBar ? 95f : 35f);
        pose.roll(tremble);
    }
}
