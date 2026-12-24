package com.pockyl.handson_fishing.client.station;

import com.pockyl.handson_fishing.rod.RodTackle;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.scene.OnHand;
import com.pockyl.diegesis.api.scene.Visual;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.client.rod.RodAssets;
import com.pockyl.handson_fishing.client.rod.SceneMotion;
import com.pockyl.handson_fishing.client.vr.HeldRod;
import com.pockyl.handson_fishing.hands.RodBench;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.BlankMaterials;
import com.pockyl.handson_fishing.rod.FloatItem;
import com.pockyl.handson_fishing.rod.Dyes;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodSkins;
import com.pockyl.handson_fishing.rod.SpoonItem;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.station.RodStation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The rod's held scene on the client. Each place is offered only once what it goes on is there (the line once a reel is on, hook
 * and bobber once a line is, bait once a hook is), with a see-through part where it will sit. The blank takes a click only while a
 * material that installs is carried. The hook hangs under the float, or at the line's end without one.
 *
 * <p>Putting parts on and taking them off answers at once. A part on the cursor shows itself see-through and breathing at the
 * place it goes to (the other places' ghosts step back); a part going on makes a quiet sound of its own (the library's put-down
 * is silenced in the scene); a part taken lifts from its place into the hand with the library's pick-up, and what comes off
 * with it flies home to the inventory. The rod itself stays still at a click; what goes on moves by itself, one click and
 * no chore: a reel's crank turns round once, a line is wound on by the crank with the ratchet
 * clicking, a hook's knot pulls tight, the hanging tackle swings when a float, hook or bait goes on, and a rod ready to fish
 * (line, hook and float on) answers with a soft chord.
 *
 * <p>A reel is optional: without one the line is tied to the tip, its place and its see-through knot are there; with one it is
 * wound on the drum.
 */
public final class RodBehavior implements StationBehavior {
    /** Scene pixels the hook's eye hangs under the tip with a float on (12 rod pixels), and without one (8). */
    private static final float HOOK_UNDER_FLOAT = 5.04F;
    private static final float HOOK_UNDER_TIP = 3.36F;
    /** The bait's place, under the hook's eye: on the bend. */
    private static final float BAIT_UNDER_EYE = 1.0F;
    /**
     * The ghosts breathe: their lowest and highest alpha (10% and 40%), and seconds from the one to the other and back. The
     * game's translucent shaders drop every pixel under 10%, so the lowest stays just over it: at 5% the ghosts vanished.
     */
    private static final float BREATH_LOW = 0.1F;
    private static final int SHADER_CUT = 26;
    private static final float BREATH_PEAK = 0.4F;
    private static final float BREATH = 2.6F;
    /** The tip of the rod in the {@code rod} node's pixels: the model's (8, 28.82, 7.38) against its anchor (8, 13.5, 8). */
    private static final Vector3fc TIP = new Vector3f(0.0F, 15.32F, -0.62F);
    /** Seconds a ghost takes to fade fully in or out. */
    private static final float FADE_TIME = 0.25F;
    /** How much a part's sound varies in pitch each time, either way. */
    private static final float PITCH_SPREAD = 0.05F;
    /** Things flying home: seconds, the arc's height, nodes {@code home_0..3}. */
    private static final float HOME_TIME = 0.38F;
    private static final float HOME_ARC = 3.0F;
    private static final int HOMES = 4;
    /** Degrees of the crank between two clicks of the ratchet while the scene winds a line on or tries a reel. */
    private static final float RATCHET = 45.0F;
    /** The push the hanging tackle gets as a float, a hook or bait goes on, in rod pixels a second. */
    private static final float SWING_FLOAT = 14.0F;
    private static final float SWING_HOOK = 8.0F;
    private static final float SWING_BAIT = 5.0F;
    /** The chord of a rod made ready to fish: a major triad, the notes this far apart. */
    private static final float[] CHORD = {1.0F, 1.26F, 1.5F};
    private static final float CHORD_STEP = 0.07F;
    /** Pixels under the part the way home ends, seen at the foot of the screen. */
    private static final float HOME_DROP = 10.0F;
    /** The places, by the order of {@link #parts}: reel, line, hook, bobber, bait, spoon. */
    static final int REEL = 0;
    static final int LINE = 1;
    static final int HOOK = 2;
    static final int BOBBER = 3;
    static final int BAIT = 4;
    private static final int LURE = 5;
    /** Scene pixels (at the scene's size) under the tip: the middle of a hanging spoon, its place. */
    private static final float LURE_UNDER = 3.45F;
    /** Scene pixels (at the scene's size) under the tip: the float's place and its see-through float. */
    private static final float BOBBER_UNDER = 3.15F;
    private static final float FLOAT_UNDER = 2.1F;
    /** The reel's drum on the rod, in its own pixels: the reel's place, and the line's while a reel is on. */
    private static final Vector3fc REEL_AT = new Vector3f(0.0F, -3.5F, -4.0F);
    /** The line's place moved from the drum to the tip, for a rod without a reel. */
    private static final Vector3fc LINE_TO_TIP = new Vector3f(TIP).sub(REEL_AT);

    private boolean bobberOn;
    private static ItemStack building = ItemStack.EMPTY;
    /** When the scene was last drawn or ticked, so a scene left without a close is forgotten. */
    private static long buildingAt;
    @Nullable
    private static net.minecraft.client.gui.screens.Screen buildingScreen;
    /** The scene {@link #building} is of: the local player's own, never one watched in another player's hands. */
    @Nullable
    private static StationView buildingView;
    /** What was on each place at the last look, to tell what went on and what came off; null before the first. */
    private Item[] seen;
    private final float[] homeLeft = new float[HOMES];
    /** The crank's turn at the last ratchet click, NaN while the scene turns no crank. */
    private float lastClick = Float.NaN;
    /** Sounds that follow a part a moment later (the hook's knot, the chord's notes). */
    private final List<Later> later = new ArrayList<>();
    /** Each ghost's alpha now, 0..255: they fade in and out. */
    private final java.util.Map<String, Float> fades = new java.util.HashMap<>();
    /** Where the rod's tip is now and how big the rod is against its size in the scene (the player turns and sizes it). */
    private final Vector3f tip = new Vector3f(RodScene.TIP_X, RodScene.TIP_Y, RodScene.TIP_Z);
    private float size = 1.0F;
    /** The scene as it lies in the tracked hand that holds the rod (VR); null on a flat screen. */
    @Nullable
    private RodInHand inHand;

    @Override
    public Optional<OnHand> onHand(StationView view, Optional<OnHand> own) {
        if (inHand == null) {
            inHand = new RodInHand(view.heldHand().orElse(InteractionHand.MAIN_HAND));
        }
        Vector3f hold = Config.vrRodHold();
        HeldRod rod = HeldRod.in(view.heldHand().orElse(InteractionHand.MAIN_HAND));
        if (rod != null && rod.left()) {
            // The scene itself is not mirrored, only the rod in it.
            hold.x = -hold.x;
        }
        return Optional.of(RodBench.onHand(Config.vrRodAngle(), Config.vrRodSize(), hold));
    }

    @Override
    public boolean onHandGrip(StationView view, InteractionHand hand, String node) {
        return inHand != null && inHand.grip(view, hand);
    }

    @Override
    public boolean wantsHand(StationView view, InteractionHand hand) {
        return inHand != null && inHand.wants(view, hand);
    }

    @Override
    public boolean onHandLetGo(StationView view, InteractionHand hand, ItemStack stack) {
        return inHand != null && inHand.letGo(view, hand, stack);
    }

    @Override
    public void onSceneReady(StationView view) {
        seen = null;
        fades.clear();
        update(view);
    }

    @Override
    public void onOpen(StationView view) {
        view.setInventoryFilter(stack -> usable(view.heldStack(), stack));
        seen = null;
    }

    @Override
    public void onClose(StationView view) {
        if (buildingView == view || buildingView == null) {
            building = ItemStack.EMPTY;
            buildingScreen = null;
            buildingView = null;
        }
    }

    /** The screen the rod is built in, for the stats panel drawn over it; null when none is. */
    @Nullable
    public static net.minecraft.client.gui.screens.Screen screen() {
        return building().isEmpty() ? null : buildingScreen;
    }

    /** The rod being built in the scene now, empty when none is: its parts' tooltips say what they would change on it. */
    public static ItemStack building() {
        return System.currentTimeMillis() - buildingAt > 1000L ? ItemStack.EMPTY : building;
    }

    @Override
    public void onStateChanged(StationView view, StationState.Changes changes) {
        update(view);
    }

    @Override
    public void tick(StationView view) {
        update(view);
    }

    @Override
    public void frame(StationView view, float deltaSeconds) {
        // Drawn every frame (a paused game too), so the rod's parts keep comparing against it, and its panel is drawn over it.
        if (view.isFocused()) {
            buildingAt = System.currentTimeMillis();
            // Built in a tracked hand there is no screen of its own: one opened over it (the inventory) gets no panel.
            buildingScreen = inHand == null ? Minecraft.getInstance().gui.screen() : null;
        }
        if (inHand == null) {
            hang(view);
        } else {
            inHand.frame(view, deltaSeconds);
        }
        preview(view, deltaSeconds);
        ratchet(view);
        for (int i = later.size() - 1; i >= 0; i--) {
            Later sound = later.get(i);
            sound.left -= deltaSeconds;
            if (sound.left <= 0.0F) {
                later.remove(i);
                play(view, sound.sound, sound.place, sound.volume, sound.pitch);
            }
        }
        for (int home = 0; home < HOMES; home++) {
            if (homeLeft[home] > 0.0F) {
                homeLeft[home] -= deltaSeconds;
                if (homeLeft[home] <= 0.0F) {
                    visible(view, "home_" + home, false);
                }
            }
        }
    }

    @Override
    public boolean onItemClick(StationView view, String node, ItemStack stack, int button, boolean shift) {
        // The blank's own place, or anywhere else on the rod: the rod's box is hit first where the two meet.
        if (("blank".equals(node) || "rod".equals(node)) && installs(view.heldStack(), inHand == null ? stack : RodInHand.whole(stack))) {
            view.sendAction(RodStation.ACTION_INSTALL, new CompoundTag());
            // The new blank goes on with a little sway of what hangs from its tip.
            SceneMotion.swing(SWING_HOOK);
            return true;
        }
        int dyed = dyes(view.heldStack(), node, stack);
        if (dyed >= 0) {
            CompoundTag data = new CompoundTag();
            data.putInt(RodStation.PART, dyed);
            view.sendAction(RodStation.ACTION_DYE, data);
            if (dyed == RodSlots.BOBBER) {
                SceneMotion.swing(SWING_BAIT);
            }
            return true;
        }
        return false;
    }

    /** What the parts on the rod allow now: which places and see-through parts show, where the hook hangs. */
    private void update(StationView view) {
        ItemStack rod = view.heldStack();
        if (rod.isEmpty()) {
            return;
        }
        if (inHand != null) {
            // Before what came off is told from what the hand took.
            inHand.look(view);
        }
        // Only the player who builds the rod compares parts against it and gets its panel: everyone around runs this scene too.
        if (view.isFocused()) {
            building = rod;
            buildingAt = System.currentTimeMillis();
            buildingView = view;
        }
        RodTackle tackle = RodTackle.slots(rod);
        boolean reel = RodData.reelKind(rod) != null;
        boolean line = !tackle.getStackInSlot(RodSlots.LINE).isEmpty();
        boolean hook = !tackle.getStackInSlot(RodSlots.HOOK).isEmpty();
        boolean bobber = !tackle.getStackInSlot(RodSlots.BOBBER).isEmpty();
        // A spoon takes the line's end: the float's, the hook's and the bait's places close until it comes off.
        boolean spoon = RodData.hasLure(rod);
        visible(view, "hook", line && !spoon);
        visible(view, "bobber", line && !spoon);
        visible(view, "bait", hook && !spoon);
        visible(view, "lure", RodSlots.lureCarrierOn(rod));
        visible(view, "blank", inHand == null && installs(rod, carried()));
        bobberOn = bobber;
        changes(view, rod, tackle);
    }

    /**
     * The ghosts: each empty place shows its part faintly; with a part on the cursor only the place it goes to shows, that very
     * part, breathing. Every frame, so the breath is smooth. In a tracked hand (VR) what the free fist holds is what is carried, and the
     * part stands out where letting go puts it on.
     */
    private void preview(StationView view, float dt) {
        ItemStack rod = view.heldStack();
        if (rod.isEmpty()) {
            return;
        }
        RodTackle tackle = RodTackle.slots(rod);
        boolean reel = RodData.reelKind(rod) != null;
        boolean line = !tackle.getStackInSlot(RodSlots.LINE).isEmpty();
        boolean hook = !tackle.getStackInSlot(RodSlots.HOOK).isEmpty();
        boolean bobber = !tackle.getStackInSlot(RodSlots.BOBBER).isEmpty();
        ItemStack carried = carried();
        int target = goesTo(rod, carried);
        boolean carrying = !carried.isEmpty();
        // Every ghost breathes from 10% to 40% and back, slowly: with an empty hand at each empty place, with a part on
        // the cursor at the place it goes to.
        float breath = 0.5F - 0.5F * Mth.cos(view.age() * Mth.TWO_PI / BREATH);
        int alpha = inHand != null && inHand.ready() ? RodInHand.READY
                : Math.max(SHADER_CUT + 2, Math.round((BREATH_LOW + (BREATH_PEAK - BREATH_LOW) * breath) * 255.0F));
        float reelShown = ghost(view, "reel_ghost", !reel && (!carrying || target == REEL), alpha, dt);
        if (inHand != null) {
            inHand.ghost("reel_ghost_crank", Math.round(reelShown));
        } else {
            view.node("reel_ghost_crank").ifPresent(crank -> crank.setTint(Math.round(reelShown) << 24 | 0xFFFFFF));
        }
        ghost(view, "coil_ghost", reel && !line && (!carrying || target == LINE), alpha, dt);
        ghost(view, "knot_ghost", !reel && !line && (!carrying || target == LINE), alpha, dt);
        boolean spoon = RodData.hasLure(rod);
        ghost(view, "float_ghost", line && !bobber && !spoon && (!carrying || target == BOBBER), alpha, dt);
        ghost(view, "hook_ghost", line && !hook && !spoon && (!carrying || target == HOOK), alpha, dt);
        // A spoon is the other way to rig the line's end, not a part missing: its see-through spoon shows only while one is carried.
        ghost(view, "lure_ghost", target == LURE, alpha, dt);
        if (inHand == null) {
            offer(view, rod, carried, line, bobber, hook, spoon);
        }
        if (target == REEL) {
            String kind = reelKind(carried);
            model(view, "reel_ghost", RodAssets.reel(kind));
            model(view, "reel_ghost_crank", RodAssets.crank(kind));
        } else if (!carrying && faint("reel_ghost")) {
            // Back to the plain part only at its faintest: the carried one never visibly turns into another.
            model(view, "reel_ghost", RodAssets.reel("wooden"));
            model(view, "reel_ghost_crank", RodAssets.crank("wooden"));
        }
        HookKind carriedHook = Tackle.hook(carried);
        if (target == HOOK && RodAssets.HOOKS.contains(carriedHook.name())) {
            model(view, "hook_ghost", RodAssets.hook(carriedHook.name()));
        } else if (!carrying && faint("hook_ghost")) {
            model(view, "hook_ghost", RodAssets.hook("iron"));
        }
        if (target == BOBBER) {
            model(view, "float_ghost", RodAssets.floatModel(FloatItem.kindOf(carried)));
        } else if (!carrying && faint("float_ghost")) {
            model(view, "float_ghost", RodAssets.floatModel(FloatItem.DEFAULT_KIND));
        }
        String metal = SpoonItem.metalOf(carried);
        if (target == LURE && metal != null && RodAssets.SPOONS.contains(metal)) {
            model(view, "lure_ghost", RodAssets.spoon(metal));
        }
    }

    /** Which places take the cursor's click now. */
    private static void offer(StationView view, ItemStack rod, ItemStack carried, boolean line, boolean bobber, boolean hook, boolean spoon) {
        boolean carrying = !carried.isEmpty();
        // The hook, float and bait hang close together: only a place that takes what is carried (or, with an empty hand, one
        // with a part to take) catches the click, so the float's place never swallows the hook's.
        var slots = RodSlots.tackle(rod);
        // The line's place wraps the reel's drum: with no line to take or to put on, it lets the click through to the reel.
        // A dye goes onto the line or the float already on the rod.
        boolean dye = carried.getItem() instanceof DyeItem;
        enabled(view, "line", carrying ? slots.mayPlace(RodSlots.LINE, carried) || dye && line : line);
        enabled(view, "hook", carrying ? slots.mayPlace(RodSlots.HOOK, carried) : hook);
        enabled(view, "bobber", carrying ? slots.mayPlace(RodSlots.BOBBER, carried) || dye && bobber : bobber);
        enabled(view, "bait", carrying ? slots.mayPlace(RodSlots.BAIT, carried) : !slots.get(RodSlots.BAIT).isEmpty());
        enabled(view, "lure", carrying ? RodSlots.lure(rod).mayPlace(0, carried) && !spoon || dye && spoon : spoon);
    }

    /** A part that went on clicks into place; one taken goes into the hand; what came off with it flies home. */
    private void changes(StationView view, ItemStack rod, RodTackle tackle) {
        Item[] now = parts(rod, tackle);
        Item[] before = seen;
        seen = now;
        if (before == null) {
            return;
        }
        if (ready(now) && !ready(before)) {
            for (int note = 0; note < CHORD.length; note++) {
                later.add(new Later(SoundEvents.NOTE_BLOCK_CHIME.value(), -1, 0.14F, CHORD[note], 0.12F + note * CHORD_STEP));
            }
        }
        ItemStack carried = carried();
        int home = 0;
        for (int place = 0; place < now.length; place++) {
            if (before[place] == null && now[place] != null) {
                putOn(view, rod, place);
            } else if (before[place] != null && now[place] == null && place != REEL) {
                if (place == LINE && now[REEL] != null) {
                    // The line runs off the reel: the crank spins back quickly.
                    SceneMotion.unwind();
                }
                if ((carried.isEmpty() || !carried.is(before[place])) && home < HOMES) {
                    flyHome(view, home++, before[place], place);
                }
            }
        }
    }

    // 26.4.1 line: block sounds are data-driven sets, no longer constants of SoundEvents; the sounds themselves are the same.
    private static final SoundEvent COPPER_PLACE = blockSound("block.copper.place");
    private static final SoundEvent AMETHYST_CLUSTER_PLACE = blockSound("block.amethyst_cluster.place");
    private static final SoundEvent METAL_PLACE = blockSound("block.metal.place");
    private static final SoundEvent CHAIN_HIT = blockSound("block.chain.hit");
    private static final SoundEvent CHAIN_PLACE = blockSound("block.chain.place");

    private static SoundEvent blockSound(String path) {
        return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(path));
    }

    /**
     * The part's own quiet sound as it goes on, one layer, near its natural pitch (`docs/gui-vfx-sound.md`): the reel by what it
     * is made of, the line wound onto a reel or tied to the tip, the hook's light clink, the float's click, the bait's squish.
     */
    private void putOn(StationView view, ItemStack rod, int place) {
        switch (place) {
            case REEL -> {
                String kind = RodData.reelKind(rod);
                if (kind != null && kind.contains("copper")) {
                    play(view, COPPER_PLACE, place, 0.3F, 1.15F);
                } else if ("prismarine".equals(kind)) {
                    play(view, AMETHYST_CLUSTER_PLACE, place, 0.3F, 1.3F);
                } else if ("wooden".equals(kind) || kind == null) {
                    play(view, SoundEvents.WOODEN_BUTTON_CLICK_ON, place, 0.3F, 1.0F);
                } else {
                    play(view, METAL_PLACE, place, 0.25F, 1.2F);
                }
                SceneMotion.flick();
            }
            case LINE -> {
                if (RodData.reelKind(rod) != null) {
                    // Wound on by the crank: a soft whirr under the ratchet's clicks (ratchet).
                    play(view, SoundEvents.FISHING_BOBBER_RETRIEVE, place, 0.22F, 1.15F);
                    SceneMotion.wind();
                } else {
                    play(view, SoundEvents.TRIPWIRE_ATTACH, place, 0.3F, 1.0F);
                }
            }
            case HOOK -> {
                play(view, CHAIN_HIT, place, 0.25F, 1.1F);
                // The knot pulls tight a moment later.
                later.add(new Later(SoundEvents.TRIPWIRE_ATTACH, place, 0.18F, 1.9F, 0.16F));
                SceneMotion.swing(SWING_HOOK);
            }
            case BOBBER -> {
                play(view, SoundEvents.ITEM_FRAME_ADD_ITEM, place, 0.3F, 1.0F);
                later.add(new Later(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, place, 0.25F, 1.4F, 0.08F));
                SceneMotion.swing(SWING_FLOAT);
            }
            case LURE -> {
                // The snap clip closes on the spoon's ring with a small metal click.
                play(view, CHAIN_PLACE, place, 0.3F, 1.5F);
                later.add(new Later(SoundEvents.TRIPWIRE_CLICK_ON, place, 0.2F, 1.8F, 0.1F));
                SceneMotion.swing(SWING_FLOAT);
            }
            default -> {
                play(view, SoundEvents.SLIME_SQUISH_SMALL, place, 0.2F, 1.0F);
                SceneMotion.swing(SWING_BAIT);
            }
        }
    }

    /** The ratchet clicks as the scene's crank turns, quicker while it is fast, stopping with it. */
    private void ratchet(StationView view) {
        float crank = SceneMotion.crankDegrees();
        if (Float.isNaN(crank)) {
            lastClick = Float.NaN;
            return;
        }
        if (Float.isNaN(lastClick)) {
            lastClick = crank;
        } else if (Math.abs(crank - lastClick) >= RATCHET) {
            lastClick = crank;
            play(view, SoundEvents.TRIPWIRE_CLICK_ON, REEL, 0.12F, 1.6F);
        }
    }

    /** The tackle slot a dye carried to {@code node} colours (the line or the float on the rod; the spoon's part), or -1. */
    static int dyes(ItemStack rod, String node, ItemStack carried) {
        if (!(carried.getItem() instanceof DyeItem) || rod.isEmpty()) {
            return -1;
        }
        if ("lure".equals(node)) {
            return Dyes.dyeable(RodData.lure(rod)) ? RodStation.LURE_PART : -1;
        }
        int part = "line".equals(node) ? RodSlots.LINE : "bobber".equals(node) ? RodSlots.BOBBER : -1;
        return part >= 0 && Dyes.dyeable(RodTackle.slots(rod).getStackInSlot(part)) ? part : -1;
    }

    /** Whether the parts make a rod ready to fish: a line with a hook and a float on it (a reel is optional), or with a spoon. */
    private static boolean ready(Item[] parts) {
        return parts[LINE] != null && (parts[LURE] != null || parts[HOOK] != null && parts[BOBBER] != null);
    }

    /** A sound to play {@code left} seconds from now at a place (-1: the rod). */
    private static final class Later {
        final SoundEvent sound;
        final int place;
        final float volume;
        final float pitch;
        float left;

        Later(SoundEvent sound, int place, float volume, float pitch, float left) {
            this.sound = sound;
            this.place = place;
            this.volume = volume;
            this.pitch = pitch;
            this.left = left;
        }
    }

    /** A copy of {@code item} hops from {@code from} (scene pixels) down to the inventory at the foot of the screen. */
    private void flyHome(StationView view, int home, Item item, int place) {
        if (inHand != null) {
            view.node("home_" + home).ifPresent(node -> {
                inHand.home(view, node, item, place, HOME_TIME);
                homeLeft[home] = HOME_TIME;
            });
            return;
        }
        Vector3f from = placeAt(view, place);
        view.node("home_" + home).ifPresent(node -> {
            Vector3fc base = node.definition().transform().pos();
            // Down past the scene to the foot of the screen, where the drawer is: the plane well under the rod keeps the way off
            // the camera, which a plane at the part's own height ran straight into.
            Vector3f to = view.screenOn(0.5F, 0.98F, from.y - HOME_DROP).orElse(new Vector3f(from.x, from.y - HOME_DROP, from.z));
            node.setVisual(Visual.ofItem(item).asEmissive());
            node.moveTo(from.x - base.x(), from.y - base.y(), from.z - base.z(), 0.0F);
            node.scaleTo(1.0F, 0.0F);
            node.hopTo(to.x - base.x(), to.y - base.y(), to.z - base.z(), HOME_ARC, HOME_TIME);
            node.scaleTo(0.4F, HOME_TIME);
            node.setVisible(true);
            homeLeft[home] = HOME_TIME;
        });
    }

    /** Where a place is, in scene pixels. */
    private Vector3f placeAt(StationView view, int place) {
        return switch (place) {
            case REEL -> onRod(view, REEL_AT);
            case LINE -> seen != null && seen[REEL] != null ? onRod(view, REEL_AT) : new Vector3f(tip);
            case HOOK -> under(hookUnder());
            case BAIT -> under(hookUnder() + BAIT_UNDER_EYE);
            case LURE -> under(LURE_UNDER);
            default -> under(FLOAT_UNDER);
        };
    }

    private static final String[] PLACE_NODES = {"reel", "line", "hook", "bobber", "bait", "lure"};

    private static void play(StationView view, SoundEvent sound, int place, float volume, float pitch) {
        float spread = (view.level().getRandom().nextFloat() * 2.0F - 1.0F) * PITCH_SPREAD;
        view.playSound(sound, place >= 0 ? PLACE_NODES[place] : "rod", volume, pitch + spread);
    }

    /** What is on each place: reel, line, hook, bobber, bait, spoon. */
    private static Item[] parts(ItemStack rod, RodTackle tackle) {
        ItemStack reel = RodData.reel(rod);
        return new Item[] {item(reel), item(tackle.getStackInSlot(RodSlots.LINE)), item(tackle.getStackInSlot(RodSlots.HOOK)),
                item(tackle.getStackInSlot(RodSlots.BOBBER)), item(tackle.getStackInSlot(RodSlots.BAIT)), item(RodData.lure(rod))};
    }

    private static Item item(ItemStack stack) {
        return stack.isEmpty() ? null : stack.getItem();
    }

    /** The place {@code carried} would go on now, or -1. */
    private static int goesTo(ItemStack rod, ItemStack carried) {
        if (carried.isEmpty()) {
            return -1;
        }
        if (RodData.reelKind(rod) == null && RodSlots.reel(rod).mayPlace(0, carried)) {
            return REEL;
        }
        if (!RodData.hasLure(rod) && RodSlots.lure(rod).mayPlace(0, carried)) {
            return LURE;
        }
        var tackle = RodSlots.tackle(rod);
        int[] order = {RodSlots.LINE, RodSlots.HOOK, RodSlots.BOBBER, RodSlots.BAIT};
        int[] places = {LINE, HOOK, BOBBER, BAIT};
        for (int i = 0; i < order.length; i++) {
            if (tackle.get(order[i]).isEmpty() && tackle.mayPlace(order[i], carried)) {
                return places[i];
            }
        }
        return -1;
    }

    /** The reel models' name of a reel item ({@code handson_fishing:copper_reel} is {@code copper}); wooden for any other. */
    private static String reelKind(ItemStack reel) {
        Identifier id = BuiltInRegistries.ITEM.getKey(reel.getItem());
        String path = id == null ? "" : id.getPath();
        String kind = path.endsWith("_reel") ? path.substring(0, path.length() - "_reel".length()) : path;
        return RodAssets.REELS.contains(kind) ? kind : "wooden";
    }

    /** What is carried to the rod: on the cursor, or in the free hand's fist (VR). */
    private ItemStack carried() {
        if (inHand != null) {
            return inHand.fist();
        }
        Player player = Minecraft.getInstance().player;
        return player == null ? ItemStack.EMPTY : player.containerMenu.getCarried();
    }

    /**
     * What hangs from the tip follows it as the player turns and sizes the rod: the places of the float, the hook and the bait,
     * and their see-through parts, straight down from the tip by the rod's size. The hook hangs under the float, or at the line's
     * end without one.
     */
    private void hang(StationView view) {
        NodeView rod = view.node("rod").orElse(null);
        if (rod == null) {
            return;
        }
        tip.set(rod.toScene(TIP.x(), TIP.y(), TIP.z()));
        // The line's place: on the drum with a reel, at the tip without one.
        boolean reel = RodData.reelKind(view.heldStack()) != null;
        view.node("line").ifPresent(line -> line.moveTo(reel ? 0.0F : LINE_TO_TIP.x(), reel ? 0.0F : LINE_TO_TIP.y(),
                reel ? 0.0F : LINE_TO_TIP.z(), 0.0F));
        place(view, "knot_ghost", 0.0F);
        size = rod.toScene(0.0F, 1.0F, 0.0F).distance(rod.toScene(0.0F, 0.0F, 0.0F)) / RodScene.SCALE;
        place(view, "bobber", BOBBER_UNDER);
        place(view, "float_ghost", FLOAT_UNDER);
        place(view, "hook", hookUnder());
        place(view, "hook_ghost", hookUnder());
        place(view, "bait", hookUnder() + BAIT_UNDER_EYE);
        place(view, "lure", LURE_UNDER);
        place(view, "lure_ghost", FLOAT_UNDER);
    }

    /** Scene pixels (at the scene's size) the hook's eye hangs under the tip. */
    private float hookUnder() {
        return bobberOn ? HOOK_UNDER_FLOAT : HOOK_UNDER_TIP;
    }

    /** The point {@code below} scene pixels (at the scene's size) straight under the tip. */
    private Vector3f under(float below) {
        return new Vector3f(tip.x, tip.y - below * size, tip.z);
    }

    /** A point of the rod, in the {@code rod} node's pixels, in the scene's. */
    private static Vector3f onRod(StationView view, Vector3fc at) {
        return view.node("rod").map(rod -> rod.toScene(at.x(), at.y(), at.z())).orElse(new Vector3f(at));
    }

    /** Puts a node hanging {@code below} under the tip, sized with the rod: moves are from the node's own place in the scene. */
    private void place(StationView view, String node, float below) {
        Vector3f at = under(below);
        view.node(node).ifPresent(found -> {
            Vector3fc base = found.definition().transform().pos();
            found.moveTo(at.x - base.x(), at.y - base.y(), at.z - base.z(), 0.0F);
            found.scaleTo(size, 0.0F);
        });
    }

    private static void visible(StationView view, String node, boolean shown) {
        view.node(node).ifPresent(found -> {
            if (found.isVisible() != shown) {
                found.setVisible(shown);
            }
        });
    }

    private static void enabled(StationView view, String node, boolean on) {
        view.node(node).ifPresent(found -> {
            if (found.isEnabled() != on) {
                found.setEnabled(on);
            }
        });
    }

    /**
     * A ghost going to {@code alpha} when shown, to nothing when not, at most a full fade in {@link #FADE_TIME}: it fades in and
     * out, never pops. Returns its alpha now.
     */
    private float ghost(StationView view, String node, boolean shown, int alpha, float dt) {
        float now = shown(node);
        float wanted = shown ? alpha : 0.0F;
        float step = 255.0F * dt / FADE_TIME;
        now = now < wanted ? Math.min(wanted, now + step) : Math.max(wanted, now - step);
        fades.put(node, now);
        if (inHand != null) {
            inHand.ghost(node, Math.round(now));
            return now;
        }
        float at = now;
        view.node(node).ifPresent(found -> {
            boolean visible = at > 0.0F;
            if (found.isVisible() != visible) {
                found.setVisible(visible);
            }
            if (visible) {
                found.setTint(Math.max(1, Math.round(at)) << 24 | 0xFFFFFF);
            }
        });
        return at;
    }

    /** Whether a ghost is hidden or at the faintest of its breath, where its model may change unseen. */
    private boolean faint(String node) {
        return shown(node) <= SHADER_CUT + 3.0F;
    }

    /** A ghost's alpha now, 0..255. */
    private float shown(String node) {
        return fades.getOrDefault(node, 0.0F);
    }

    /** A ghost's model, changed only when it is another. */
    private static void model(StationView view, String node, Identifier model) {
        view.node(node).ifPresent(found -> {
            Visual visual = found.visual().orElse(null);
            if (visual != null && !Objects.equals(visual.model().orElse(null), model)) {
                found.setVisual(Visual.ofModel(model).withAnchor(visual.anchor()).withTint(visual.tint()).asEmissive());
            }
        });
    }

    /** Whether {@code carried} makes the blank another: a material that installs, or a skin's template. */
    static boolean installs(ItemStack rod, ItemStack carried) {
        return BlankMaterials.installs(rod, carried) || RodSkins.fits(rod, carried);
    }

    /** What the drawer offers at the rod: reels, the tackle (ours, Aquaculture's), spoons, and materials that install. */
    static boolean usable(ItemStack rod, ItemStack stack) {
        if (stack.is(FishingItems.REELS) || stack.getItem() instanceof SpoonItem || installs(rod, stack)) {
            return true;
        }
        if (rod.isEmpty()) {
            return false;
        }
        RodTackle tackle = RodTackle.slots(rod);
        if (stack.getItem() instanceof DyeItem && (Dyes.dyeable(tackle.getStackInSlot(RodSlots.LINE))
                || Dyes.dyeable(tackle.getStackInSlot(RodSlots.BOBBER)) || RodData.hasLure(rod))) {
            return true;
        }
        for (int slot = 0; slot < tackle.getSlots(); slot++) {
            if (tackle.isItemValid(slot, stack)) {
                return true;
            }
        }
        return false;
    }
}
