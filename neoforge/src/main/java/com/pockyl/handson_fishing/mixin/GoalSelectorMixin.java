package com.pockyl.handson_fishing.mixin;

import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_fishing.life.GoalGate;

import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * A goal selector with a gate (a living fish's, {@link GoalGate}): on ticks the gate shuts, the goals that may not go on stop and
 * the running ones tick, but no new goal is considered. Every other selector is untouched.
 */
@Mixin(GoalSelector.class)
public abstract class GoalSelectorMixin implements GoalGate.Gated {
    @Shadow
    @Final
    private Set<WrappedGoal> availableGoals;

    @Unique
    private BooleanSupplier handson_fishing$gate;

    @Shadow
    public abstract void tickRunningGoals(boolean tickAll);

    @Override
    public void handson_fishing$gate(BooleanSupplier gate) {
        handson_fishing$gate = gate;
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void handson_fishing$thinkLess(CallbackInfo info) {
        BooleanSupplier gate = handson_fishing$gate;
        if (gate == null || gate.getAsBoolean()) {
            return;
        }
        for (WrappedGoal goal : availableGoals) {
            if (goal.isRunning() && !goal.canContinueToUse()) {
                goal.stop();
            }
        }
        tickRunningGoals(false);
        info.cancel();
    }
}
