package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FoodOnAStickItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.client.WorldHead;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.port.Clamp;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.client.tackle.TackleView;
import com.pockyl.handson_fishing.client.tackle.WaterCues;
import com.pockyl.handson_fishing.client.vr.HandCatch;
import com.pockyl.handson_fishing.client.vr.HeldRod;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.LineStyle;
import com.pockyl.handson_fishing.look.Ramp;
import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import com.pockyl.handson_fishing.tackle.WaterSurface;

/**
 * Draws our tackle: the float upright in the water, riding with its top row and antenna above the surface, the hook under it, and
 * the line from the rod's real tip, in every pass the same (a shader's shadow pass reuses the camera's tip). The float lies still
 * on the water with its hook hanging deep under it on a leader, which runs to the fish's mouth once a fish has the hook; it
 * leans toward the line under a fish's pull or a snag, and shows a catch with no fish to show (junk) on the hook, and every catch
 * on the way out. Everything is read from the tackle and its {@link TackleView}: the server's places and states, eased.
 */
public final class TackleRenderer extends EntityRenderer<TackleEntity, TackleRenderer.State> {
    /**
     * How far the float's attach point (its antenna's top) stands above the bobber's own position, in pixels. The bobber sits
     * about a pixel under the surface, so the cap's row and the antenna ride above the water and the cream body under it.
     */
    public static final float RIDE = 4.0F;
    private static final int LINE_STEPS = 16;
    /** The line's width at the rod's tip, as a share of a pixel of the world: a held rod is drawn smaller than the world. */
    private static final float TIP_WIDTH = 0.65F;
    /** The same at a rod in a tracked hand (VR), whose own pixel is known: never thinner or wider than this. */
    private static final float TIP_LEAST = 0.5F;
    private static final float TIP_MOST = 1.3F;
    /** How far toward the line a fish at full tension pulls the float over. */
    private static final float MAX_TILT = 0.8F;
    /** How far behind the float the leader trails while the rig is drawn through the water at full pull (per block down). */
    private static final float TRAIL = 1.6F;
    /** The pull of reeling alone, on an empty line or a fish that does not strain it. */
    private static final float REELED = 0.6F;
    /** The float on the water's swell: blocks up and down at most, and how far the waves rock it. */
    private static final double WAVE = 0.045D;
    private static final float WAVE_ROCK = 0.13F;
    /** Blocks a second the float jumps up as the catch is taken off its hook. */
    public static final double POP_KICK = 0.6D;
    /** Where the hand takes a fish, as a share of its length down from the mouth: by the tail. */
    private static final double TAIL_GRIP = 0.85D;
    /** The line's warning colour, which it takes on as it strains toward its top: stop reeling. */
    private static final Ramp STRAINED = new Ramp(0xEE6A55, 0xD8432F, 0x9C2A1E);
    /** Blocks from the eyes the angler's own landed catch hangs from, in first person. */
    private static final double SHOW_DISTANCE = 1.6D;
    /** The longest a fish hangs from a rod in a tracked hand (VR), blocks to the player: a giant is seen whole, ahead and below. */
    private static final float LONGEST_IN_HAND = 2.0F;
    /** The catch's size on the hook (an item frame's item is a block across): the lightest of its kind, the heaviest. */
    private static final float CATCH_SMALL = 0.45F;
    private static final float CATCH_LARGE = 0.8F;
    /** A fish of its kind's usual weight, as a share of an item frame's item; its weight's scale on that. */
    private static final float CATCH_USUAL = 0.6F;
    /**
     * Junk in the water lies on the bottom tipped over (degrees from upright), its hook this many of its sizes over the bottom; it
     * rocks this many degrees as it is dragged.
     */
    private static final float JUNK_LIE = 65.0F;
    private static final float JUNK_HOOK_OVER = 0.6F;
    private static final float JUNK_ROCK = 12.0F;
    /** A spoon's wobble about its length (degrees) and pace (radians a tick): drawn in, fluttering down, held by a fish. */
    private static final float SPOON_WOBBLE = 40.0F;
    private static final float SPOON_WOBBLE_PACE = 0.9F;
    private static final float SPOON_FLUTTER = 22.0F;
    private static final float SPOON_FLUTTER_PACE = 0.45F;
    private static final float SPOON_SHAKE = 30.0F;

    /** 1.21.11 line: the collector and camera of the tackle being submitted now (items and the hung fish go straight to it). */
    @Nullable
    private static SubmitNodeCollector collector;
    @Nullable
    private static CameraRenderState cameraState;

    public TackleRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    /** 1.21.11 line: the tackle itself is the state; everything is read from it as it is drawn, as on the other lines. */
    public static final class State extends EntityRenderState {
        @Nullable
        TackleEntity tackle;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TackleEntity tackle, State state, float partialTick) {
        super.extractRenderState(tackle, state, partialTick);
        state.tackle = tackle;
    }

    /** The line reaches from the rod to the float: never culled by the float's small box. */
    @Override
    public boolean shouldRender(TackleEntity tackle, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z,
            float partialTicks) {
        return true;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        if (state.tackle == null) {
            return;
        }
        SubmittedBuffers buffers = new SubmittedBuffers();
        collector = nodes;
        cameraState = camera;
        try {
            draw(state.tackle, state.partialTick, pose, buffers, state.lightCoords);
        } finally {
            collector = null;
            cameraState = null;
        }
        buffers.submitTo(nodes);
    }

    private void draw(TackleEntity bobber, float partialTick, PoseStack pose, RodBuffers buffers, int light) {
        Player angler = bobber.angler();
        if (angler == null || CastMotion.onRod(bobber)) {
            // While the rod swings back the float is still on its line in the hand, drawn with the rod.
            return;
        }
        RodLibrary library = RodLibrary.current();
        Look look = look(bobber, angler);
        TackleEntity cast = bobber;
        TackleView view = TackleView.of(bobber);
        TackleState phase = bobber.state();
        float time = bobber.tickCount + partialTick;
        Vec3 tipWorld = RodTips.tip(angler, partialTick);
        // Just after the release the float comes from where it hung in the hand (CastMotion); out of the water with a catch it
        // hangs from the tip (CatchSwing).
        Vec3 carried = CastMotion.carried(bobber, partialTick);
        Vec3 self = bobber.getPosition(partialTick);
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        HeldRod held = HeldRod.of(angler);
        Vec3 hangFrom = held != null ? tipWorld : hangFrom(angler, tipWorld, camera);
        // The catch a tracked hand (VR) has taken off the hook is drawn in that hand.
        boolean offHook = HandCatch.isTaken(cast);
        if (phase == TackleState.LIFT && view.liftAge() >= Catch.liftTicks(cast.pole())) {
            Vec3 tie = CatchSwing.hang(bobber.getId(), self.add(0.0D, RIDE / 16.0D, 0.0D), hangFrom, HandCatch.pull(cast, hangFrom));
            carried = tie.subtract(0.0D, RIDE / 16.0D, 0.0D).subtract(self);
        } else {
            CatchSwing.end(bobber.getId());
        }
        boolean rides = cast.floats() && (phase == TackleState.SETTLE || phase == TackleState.WAIT || phase == TackleState.APPROACH)
                && !cast.reeling();
        if (rides) {
            // Small waves lift and lower the float a little.
            carried = carried.add(0.0D, waves(bobber, time) * WAVE, 0.0D);
        }
        Vec3 at = self.add(carried);
        if (cast.reeling() && (cast.onWater() || phase.fighting() || phase.spoon())) {
            view.lineOut(at, tipWorld, bobber.tickCount);
        }
        // In the water the rig moves as a body with weight: its place, lean and trail follow a little behind (RigMotion).
        RigMotion rig = null;
        if (phase != TackleState.LIFT) {
            rig = RigMotion.of(bobber.getId(), at, new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(0.0F, -1.0F, 0.0F));
            Vec3 eased = rig.place(at, dragged(phase) || cast.reeling());
            carried = carried.add(eased.subtract(at));
            at = eased;
        } else {
            RigMotion.end(bobber.getId());
        }
        Entity holding = cast.fish();
        if (look.lure != null && holding != null && cast.holds() && phase != TackleState.LIFT) {
            // The spoon is in the fish's mouth: drawn there, wherever the fish is drawn.
            Vec3 inMouth = LiveFish.mouth(holding, partialTick);
            carried = carried.add(inMouth.subtract(at));
            at = inMouth;
        }
        Vec3 tip = tipWorld.subtract(at);

        pose.pushPose();
        pose.translate(carried.x, carried.y, carried.z);
        // From here on in pixels, the world's axes, around the bobber.
        pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        Vector3f eye = toPixels(camera.subtract(at));
        // What the float, the hook and the catch turn their faces to.
        Vec3 viewer = viewer(held, phase, at, camera).subtract(at);
        Vector3f faced = toPixels(viewer);
        Vector3f toTip = toPixels(tip);
        Vector3f toTipFlat = new Vector3f(toTip.x, 0.0F, toTip.z);
        toTipFlat = toTipFlat.lengthSquared() > 1.0E-4F ? toTipFlat.normalize() : new Vector3f();
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
        // How hard the line pulls the rig through the water: the float leans to it, what hangs under trails behind.
        float pull = pull(cast, view, phase, partialTick);
        float lean = Math.max(view.tilt(partialTick), MAX_TILT * pull);
        Entity live = cast.fish();
        Vector3f mouth = look.floats && live != null && cast.holds() && phase != TackleState.LIFT
                ? toPixels(LiveFish.mouth(live, partialTick).subtract(at)) : null;
        if (phase == TackleState.LIFT) {
            // Hanging from the tip: the float lies along the line.
            up.set(toPixels(hangFrom.subtract(at))).normalize();
        } else if (mouth != null && mouth.lengthSquared() > 1.0E-4F) {
            // A fish has the hook: its pull on the leader tips the float's foot toward it, the line holds its top toward the rod;
            // the harder the pull, the further over it goes.
            float strain = Math.min(1.0F, 0.3F + view.tension(partialTick) * 1.4F);
            Vector3f fromFish = new Vector3f(mouth).normalize().negate();
            Vector3f rod = toTip.lengthSquared() > 1.0E-4F ? new Vector3f(toTip).normalize() : new Vector3f(0.0F, 1.0F, 0.0F);
            up.mul(1.0F - strain).add(fromFish.mul(strain * 0.6F)).add(rod.mul(strain * 0.4F));
            if (up.lengthSquared() < 1.0E-4F) {
                up.set(0.0F, 1.0F, 0.0F);
            }
            up.normalize();
            lean = strain;
        } else if (lean > 0.0F && toTip.lengthSquared() > 1.0E-4F) {
            up.lerp(new Vector3f(toTip).normalize(), lean).normalize();
        } else if (rides) {
            // The waves rock it a little.
            float swell = (float) (bobber.getX() * 0.7D + bobber.getZ() * 0.5D);
            up.add(Mth.sin(time * 0.13F + swell) * WAVE_ROCK, 0.0F, Mth.cos(time * 0.09F + swell * 1.3F) * WAVE_ROCK).normalize();
        }
        if (rig != null) {
            if (rides) {
                rig.rockOnce(new Vector3f(toTipFlat).negate());
            }
            up = rig.up(up);
        }
        Vector3f attach = new Vector3f(0.0F, RIDE, 0.0F);
        float floatBottom = RodLayout.ATTACH - library.floatBottom(look.floatKind);
        Vector3f bottom = new Vector3f(up).mul(-floatBottom).add(attach);
        // Down the leader from the float: straight down at rest, trailing away from the pull while it is drawn through the water,
        // along the line from the tip when it hangs out of the water.
        Vector3f trail = new Vector3f(0.0F, -1.0F, 0.0F);
        if (phase == TackleState.LIFT) {
            trail.set(up).negate();
        } else if (mouth != null && new Vector3f(mouth).sub(bottom).lengthSquared() > 1.0E-4F) {
            trail.set(mouth).sub(bottom).normalize();
        } else if (pull > 0.0F) {
            trail.add(new Vector3f(toTipFlat).mul(-TRAIL * pull)).normalize();
        }
        if (rig != null) {
            trail = rig.trail(trail);
        }
        float leader = RodLayout.HOOK_DROP;
        Vector3f eyelet;
        if (mouth != null) {
            // The leader runs down to the fish's mouth: it swims with the hook in it.
            eyelet = mouth;
        } else {
            if (look.floats && phase != TackleState.LIFT && cast.onWater()) {
                // The hook hangs deep under the float, where the fish come to it.
                leader = Math.max(leader, (float) (cast.depth() * 16.0D) + bottom.y);
                if (junkInWater(cast, phase) && trail.y < -0.2F) {
                    // Junk lies on the bottom: the hook goes no deeper than its top, the float drawn down over it.
                    double floor = WaterSurface.floor(bobber.level(), at.add(0.0D, 0.05D, 0.0D));
                    float hookY = (float) ((floor + JUNK_HOOK_OVER * catchScale(cast) - at.y) * 16.0D);
                    leader = Clamp.clamp((hookY - bottom.y) / trail.y, RodLayout.HOOK_DROP, leader);
                }
            }
            eyelet = new Vector3f(trail).mul(leader).add(bottom);
        }
        Vector3f hookUp = new Vector3f(bottom).sub(eyelet);
        hookUp = hookUp.lengthSquared() > 1.0E-4F ? hookUp.normalize() : new Vector3f(up);
        Part hook = look.lure != null ? null : library.hook(look.hook);

        Ramp lineTones = strained(DyeRamps.of(look.line), cast, partialTick);
        float tipWidth = held == null ? TIP_WIDTH : Clamp.clamp(held.pixel(), TIP_LEAST, TIP_MOST);
        LineRibbon line = new LineRibbon(buffers.getBuffer(FishingRenderTypes.LINE), pose.last().pose(), eye, light, lineTones,
                look.lineStyle, RodLayout.LINE_WIDTH);
        // The line over the water, from the tip: with a shader pack drawn after the water, out of its reflection (LateLines).
        LineRibbon overWater = LateLines.active()
                ? new LineRibbon(LateLines.consumer(), pose.last().pose(), eye, light, lineTones, look.lineStyle, RodLayout.LINE_WIDTH)
                : line;
        if (!look.floats) {
            // No float: the hook is where the bobber is, sunk; the line runs to its eye.
            eyelet.set(0.0F, 0.0F, 0.0F);
            hookUp.set(up);
            sagging(overWater, bobber, eyelet, toTip, tipWidth);
        } else {
            sagging(overWater, bobber, attach, toTip, tipWidth);
            if (hook != null) {
                line.segment(bottom, eyelet);
            }
        }
        RodBuffers out = buffers;
        Ramp plain = DyeRamps.of(0xFFFFFF);
        if (look.floats) {
            Hanging.draw(pose, out, library.floatModel(look.floatKind), attach, up, faced, DyeRamps.of(look.cap), DyeRamps.of(look.body),
                    light, OverlayTexture.NO_OVERLAY);
        }
        if (hook != null) {
            Hanging.draw(pose, out, hook, eyelet, hookUp, faced, plain, plain, light, OverlayTexture.NO_OVERLAY);
            Hanging.draw(pose, out, library.bait(look.bait), eyelet, hookUp, faced, plain, plain, light, OverlayTexture.NO_OVERLAY);
        }
        if (look.lure != null) {
            // Its ring toward the rod, the blade trailing behind, rocking about its length as it is drawn through the water.
            Vector3f spoonUp = phase == TackleState.LIFT || toTip.lengthSquared() < 1.0E-4F ? new Vector3f(up)
                    : new Vector3f(toTip).normalize();
            Hanging.draw(pose, out, library.spoon(look.lure), eyelet, spoonUp, faced, spoonRoll(cast, phase, time),
                    DyeRamps.of(look.lureColor), plain, light, OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
        boolean inWater = phase == TackleState.FIGHT;
        if (phase == TackleState.LIFT && !offHook || inWater && live == null) {
            Vec3 hookAt = carried.add(eyelet.x / 16.0D, eyelet.y / 16.0D, eyelet.z / 16.0D);
            Vec3 hookWorld = at.add(eyelet.x / 16.0D, eyelet.y / 16.0D, eyelet.z / 16.0D);
            Vector3f hangs = new Vector3f(hookUp).negate();
            float size = 1.0F;
            float unhook = phase == TackleState.LIFT ? Unhook.progress(cast, partialTick) : -1.0F;
            if (Unhook.pops(cast, unhook)) {
                // Its weight gone, the float jumps on the line.
                CatchSwing.kick(bobber.getId(), new Vec3(0.0D, POP_KICK, 0.0D));
                WaterCues.unhooked(cast);
            }
            if (unhook >= Unhook.POP) {
                // Off the hook: in the angler's hand, or on its way to them.
                float t = (unhook - Unhook.POP) / (1.0F - Unhook.POP);
                double tail = HungFish.length(bobber.getId()) * TAIL_GRIP;
                Vec3 fist = Unhook.ownHand(angler) ? Unhook.heldAt(hookWorld.distanceTo(camera) + tail) : null;
                if (fist != null) {
                    // Held by the tail, head up, over the fist.
                    hookWorld = fist.add(0.0D, tail, 0.0D);
                } else {
                    float eased = t * t * (3.0F - 2.0F * t);
                    Vec3 chest = angler.getPosition(partialTick).add(0.0D, angler.getBbHeight() * 0.6D, 0.0D);
                    hookWorld = hookWorld.lerp(chest, eased);
                    size = 1.0F - 0.7F * eased;
                }
                hookAt = hookWorld.subtract(self);
                hangs.set(0.0F, -1.0F, 0.0F);
            } else if (unhook > -1.0F && Unhook.ownHand(angler)) {
                // The hand comes up for the fish's tail, under it, so the fish stays in view above the fist.
                double tail = HungFish.length(bobber.getId()) * TAIL_GRIP;
                Unhook.fishAt(ViewSpace.toView(pose.last().pose(), false), hookAt.add(hangs.x * tail, hangs.y * tail, hangs.z * tail));
            }
            if (phase == TackleState.LIFT && unhook < Unhook.POP) {
                if (view.hangs(hookWorld, hangs, HungFish.length(bobber.getId()), bobber.tickCount) && !WaterCues.fishy(cast)) {
                    // Junk comes up with a shake that pours the water out of it.
                    CatchSwing.kick(bobber.getId(), new Vec3(POP_KICK, 0.0D, POP_KICK * 0.5D));
                }
            }
            catchOnHook(cast, phase, pose, buffers, light, hookAt, hookWorld, hangs, size, time, partialTick, viewer,
                    held == null ? Float.MAX_VALUE : LONGEST_IN_HAND * WorldHands.scale(), at.add(0.0D, RIDE / 16.0D, 0.0D));
        } else {
            HungFish.forget(bobber.getId());
        }
    }

    /** How far a spoon is rolled about its length now: it wobbles drawn in, flutters going down, shakes in a fish's mouth. */
    private static float spoonRoll(TackleEntity cast, TackleState phase, float time) {
        if (phase == TackleState.LIFT) {
            return 0.0F;
        }
        if (cast.holds()) {
            return Mth.sin(time * 1.3F) * SPOON_SHAKE * Math.min(1.0F, cast.tension() + 0.3F);
        }
        if (cast.reeling()) {
            return Mth.sin(time * SPOON_WOBBLE_PACE) * SPOON_WOBBLE;
        }
        return Mth.sin(time * SPOON_FLUTTER_PACE) * SPOON_FLUTTER;
    }

    /**
     * How hard the line draws the rig through the water, 0 to 1: a fish's pull by the line's tension, a fight's or an empty line's
     * reeling; nothing while the float lies on the water or hangs out of it.
     */
    private static float pull(TackleEntity cast, TackleView view, TackleState phase, float partialTick) {
        if (phase == TackleState.LIFT || phase == TackleState.SNAG) {
            return 0.0F;
        }
        if (dragged(phase)) {
            float pull = Math.min(1.0F, view.tension(partialTick) * 1.4F);
            return cast.reeling() ? Math.max(pull, REELED) : pull;
        }
        return cast.reeling() && phase.empty() ? REELED : 0.0F;
    }

    /** Whether a fish moves the float now (it takes, or fights on the line), rather than the water it lies on. */
    private static boolean dragged(TackleState phase) {
        return phase == TackleState.TAKE || phase == TackleState.FIGHT;
    }

    /**
     * What the tackle turns its face to, in the world: the camera; in VR the head, not either eye, or each would see the float turned
     * its own way; and hanging from a rod in a tracked hand, back over that rod, so that nothing spins as the head moves by it.
     */
    private static Vec3 viewer(@Nullable HeldRod held, TackleState phase, Vec3 at, Vec3 camera) {
        if (held != null && phase == TackleState.LIFT) {
            return held.viewer(at);
        }
        return WorldHands.head().map(WorldHead::position).orElse(camera);
    }

    /**
     * The point the landed catch hangs from. The rod's tip, except for the angler's own rod in first person: that rod is drawn
     * at the eyes, so its tip is moved out along its line of sight to {@link #SHOW_DISTANCE}. On the screen the catch still hangs
     * straight down from the tip, and it is seen whole, at arm's length, instead of filling the view.
     */
    private static Vec3 hangFrom(Player angler, Vec3 tip, Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        if (angler != minecraft.player || !minecraft.options.getCameraType().isFirstPerson()) {
            return tip;
        }
        Vec3 sight = tip.subtract(camera);
        double length = sight.length();
        return length < 1.0E-4D ? tip : camera.add(sight.scale(SHOW_DISTANCE / length));
    }

    /**
     * The line's colours under a fish's pull: from half its strength the line warms toward {@link #STRAINED}, all the way at its
     * top. The angler reads it at a glance: a red line, stop reeling; its own colour again, reel.
     */
    static Ramp strained(Ramp own, @Nullable TackleEntity cast, float partialTick) {
        if (cast == null || cast.state() != TackleState.FIGHT) {
            return own;
        }
        float strain = Clamp.clamp((TackleView.of(cast).tension(partialTick) - 0.45F) / 0.5F, 0.0F, 1.0F);
        if (cast.locked()) {
            strain = 1.0F;
        }
        if (strain <= 0.0F) {
            return own;
        }
        float k = strain * 0.85F;
        return new Ramp(mix(own.light(), STRAINED.light(), k), mix(own.base(), STRAINED.base(), k), mix(own.shadow(), STRAINED.shadow(), k));
    }

    private static int mix(int from, int to, float k) {
        int r = Mth.lerpInt(k, from >> 16 & 0xFF, to >> 16 & 0xFF);
        int g = Mth.lerpInt(k, from >> 8 & 0xFF, to >> 8 & 0xFF);
        int b = Mth.lerpInt(k, from & 0xFF, to & 0xFF);
        return r << 16 | g << 8 | b;
    }

    /** The water's slow swell under the float, -1 to 1, a little different for every float. */
    private static float waves(TackleEntity bobber, float time) {
        float phase = (float) (bobber.getX() * 0.7D + bobber.getZ() * 0.5D);
        return 0.6F * Mth.sin(time * 0.11F + phase) + 0.25F * Mth.sin(time * 0.27F + phase * 1.7F)
                + 0.15F * Mth.sin(time * 0.53F + phase * 2.3F);
    }

    /** How far {@code at} is above the first solid block under it (blocks), at most 16. */
    private static double dropUnder(Level level, Vec3 at) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
        for (int i = 0; i < 16; i++) {
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return at.y - (pos.getY() + level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y));
            }
            pos.move(Direction.DOWN);
        }
        return 16.0D;
    }

    /**
     * The catch on the hook. Out of the water a fish hangs whole by its mouth, head up the line, side on to the viewer, beating its
     * tail ({@link HungFish}); what has no fish model (junk, treasure) hangs as its item along the line and swings. In the water
     * only what has no live fish to show is drawn, trailing on the leader. Item sizes follow the catch's weight.
     * {@code hook}: in the pose's frame; {@code world}: the same point in the world; {@code hangs}: down the line from the hook;
     * {@code longest}: blocks no fish out of the water is drawn longer than; {@code tie}: where the float is tied, in the world.
     */
    private static void catchOnHook(TackleEntity bobber, TackleState phase, PoseStack pose, RodBuffers buffers, int light,
            Vec3 hook, Vec3 world, Vector3f hangs, float size, float time, float partialTick, Vec3 toViewer, float longest, Vec3 tie) {
        ItemStack caught = bobber.caught();
        if (caught.isEmpty()) {
            return;
        }
        boolean lifted = phase == TackleState.LIFT;
        // The fish as big as it weighs: a tiny one small on the line, a giant hanging huge.
        float weighs = bobber.fishWeight() > 0.0F ? Catches.scale(caught.getItem(), bobber.fishWeight()) : 1.0F;
        if (lifted) {
            // Out of the water a monster hangs as long as the drop under it allows: its tail never goes into the ground.
            double most = Math.min(longest, dropUnder(bobber.level(), world) - 0.1D);
            weighs = Math.min(weighs, Math.max(1.0F, (float) (most / HungFish.length(bobber.getId()))));
        }
        boolean minded = lifted && HandCatch.minds(bobber);
        if (lifted && HungFish.draw(bobber.getId(), caught.getItem(), bobber.level(), world, pose, collector, cameraState, light, hook, hangs, size * weighs,
                toViewer, time, partialTick)) {
            HungFish.Lie lie = minded ? HungFish.lie(bobber.getId(), world, hangs, size * weighs, toViewer) : null;
            if (lie != null) {
                HandCatch.hung(bobber, caught, lie, new Vec3(hangs), HungFish.length(bobber.getId()) * lie.size(),
                        HungFish.thickness(bobber.getId()) * lie.size(), lie.middle().distanceTo(tie));
            }
            return;
        }
        float scale = catchScale(bobber) * size;
        boolean beats = bobber.size() > 0.0F || FishTraits.isFish(caught);
        boolean diagonal = diagonal(caught);
        boolean lies = junkInWater(bobber, phase);
        pose.pushPose();
        pose.translate(hook.x, hook.y, hook.z);
        // Along the line: the item's up runs up the line, its face to the viewer.
        Quaternionf along = new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(hangs).negate());
        pose.rotate(along);
        Vector3f viewer = new Quaternionf().rotationTo(new Vector3f(hangs).negate(), new Vector3f(0.0F, 1.0F, 0.0F))
                .transform(new Vector3f((float) toViewer.x, (float) toViewer.y, (float) toViewer.z));
        float faces = (float) Mth.atan2(viewer.x, viewer.z);
        pose.rotate(Axis.YP.rotation(faces));
        if (minded) {
            Vec3 middle = world.add(new Vec3(hangs).scale(0.45D * scale));
            HandCatch.hung(bobber, caught, new HungFish.Lie(middle, along.rotateY(faces), scale), new Vec3(hangs), 0.8D * scale, 0.5D * scale,
                    middle.distanceTo(tie));
        }
        if (lifted) {
            pose.rotate(Axis.ZP.rotationDegrees(Mth.sin(time * 0.6F) * 8.0F));
        } else if (lies) {
            // On the bottom, tipped over on its side (each catch its own way, steady as the view turns), rocking while it is dragged.
            double moved = Math.sqrt(Mth.square(bobber.getX() - bobber.xo) + Mth.square(bobber.getZ() - bobber.zo));
            float rock = (float) Math.min(1.0D, moved * 12.0D) * Mth.sin(time * 1.3F) * JUNK_ROCK;
            pose.rotate(Axis.ZP.rotationDegrees(((bobber.getId() & 1) == 0 ? JUNK_LIE : -JUNK_LIE) + rock));
        } else {
            pose.rotate(Axis.YP.rotationDegrees(beats ? Mth.sin(time * 0.9F) * 25.0F : 0.0F));
            pose.rotate(Axis.ZP.rotationDegrees(beats ? Mth.sin(time * 1.7F) * 20.0F : 0.0F));
        }
        if (diagonal) {
            // A fish, a stick or a tool is drawn corner to corner: hung by its top corner, the item's middle a little under the hook.
            pose.rotate(Axis.ZP.rotationDegrees(-45.0F));
            pose.translate(0.0D, -0.3D * scale, 0.0D);
        } else {
            // A boot, a book, a box: upright, hung by the middle of its top.
            pose.translate(0.0D, -0.45D * scale, 0.0D);
        }
        pose.scale(scale, scale, scale);
        if (collector != null) {
            ItemStackRenderState item = new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForTopItem(item, caught, ItemDisplayContext.FIXED, bobber.level(), null,
                    bobber.getId());
            item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        }
        pose.popPose();
    }

    /** The catch's size on the hook, an item frame's item being a block: a fish by its weight, junk by the rolled size. */
    private static float catchScale(TackleEntity bobber) {
        ItemStack caught = bobber.caught();
        if (bobber.fishWeight() > 0.0F && !caught.isEmpty()) {
            return CATCH_USUAL * Catches.scale(caught.getItem(), bobber.fishWeight());
        }
        return CATCH_SMALL + (CATCH_LARGE - CATCH_SMALL) * bobber.size();
    }

    /** Junk on the hook in the water: it lies on the bottom and is dragged along it. */
    private static boolean junkInWater(TackleEntity bobber, TackleState phase) {
        return phase == TackleState.FIGHT && bobber.fish() == null && !bobber.caught().isEmpty() && !WaterCues.fishy(bobber);
    }

    /**
     * Whether the item's picture runs corner to corner (fish, sticks, rods, tools, bows), so it hangs by a corner; others (a boot, a
     * book, a bottle, a block) are drawn upright.
     */
    public static boolean diagonal(ItemStack stack) {
        Item item = stack.getItem();
        return FishTraits.isFish(stack) || stack.has(net.minecraft.core.component.DataComponents.TOOL) || stack.has(net.minecraft.core.component.DataComponents.WEAPON) || item instanceof FishingRodItem || item instanceof ProjectileWeaponItem
                || item instanceof FoodOnAStickItem<?> || stack.is(Items.STICK) || stack.is(Items.BONE) || stack.is(Items.BLAZE_ROD)
                || stack.is(Tags.Items.RODS_WOODEN);
    }

    /**
     * The line from the float to the tip, hanging between them as {@link CastMotion#castLine} lays it (a reel's as vanilla's, a
     * pole's by its slack). It narrows toward the tip to the held rod's own pixel ({@code tipWidth}), so it meets the rod as one line.
     */
    private static void sagging(LineRibbon line, TackleEntity bobber, Vector3f from, Vector3f to, float tipWidth) {
        Vector3f[] points = CastMotion.castLine(bobber, from, to, LINE_STEPS);
        float[] widths = new float[LINE_STEPS + 1];
        for (int i = 0; i <= LINE_STEPS; i++) {
            widths[i] = 1.0F - (1.0F - tipWidth) * i / LINE_STEPS;
        }
        line.path(points, widths);
    }

    private static Vector3f toPixels(Vec3 blocks) {
        return new Vector3f((float) blocks.x * 16.0F, (float) blocks.y * 16.0F, (float) blocks.z * 16.0F);
    }

    /** The colours and tackle a cast shows: the rod's as it was cast. */
    private static Look look(TackleEntity tackle, Player angler) {
        RodParts rod = RodParts.of(tackle.rod());
        if (rod == null) {
            return new Look(DyeRamps.AQUACULTURE_LINE, DyeRamps.AQUACULTURE_BOBBER, DyeRamps.FLOAT_BODY, null, null, tackle.floats(),
                    com.pockyl.handson_fishing.rod.FloatItem.DEFAULT_KIND, LineStyle.PLAIN, null, 0xFFFFFF);
        }
        return new Look(rod.lineColor(), rod.bobberColor(), rod.floatBody(), rod.hook(), rod.bait(), tackle.floats(), rod.floatKind(),
                rod.lineStyle(), tackle.spoon() ? rod.lure() : null, rod.lureColor());
    }

    /** {@code lure}: the spoon's metal when one was cast (drawn at the line's end in place of float and hook), else null. */
    private record Look(int line, int cap, int body, @Nullable String hook, @Nullable Item bait, boolean floats, String floatKind,
                        LineStyle lineStyle, @Nullable String lure, int lureColor) {
    }
}
