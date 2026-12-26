package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.AirThing;
import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.HandBeam;
import com.pockyl.diegesis.api.client.HandButton;
import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.HandLook;
import com.pockyl.diegesis.api.client.HandUse;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.client.book.Book;
import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.vr.RodHandling;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.station.JournalStation;
import com.pockyl.handson_fishing.tackle.AnglerLink;

/**
 * The Angler's Journal opened with tracked hands (standing VR): a book in the world. It flies out of the hand, opens before the player and
 * hangs there in the air. The grip of either hand takes hold of it, carries it and leaves it where it lets go; with both hands on it,
 * pulling makes it bigger ({@link BookPlace}). A hand that points at it presses there with its trigger; pressed on the outer part of a
 * page the page is in the hand, or at the end of its beam, and goes over with it. The pages are those of flat play
 * ({@link AnglerJournal}). The item never leaves the inventory: what hangs in the air is a picture on this client only.
 *
 * <p>The use button puts it away again: with the journal in the hand from anywhere, with anything else in it while a hand points at the
 * book or has hold of it. So do walking far off from it, the journal gone from the inventory, death and another world. It hangs on while
 * its angler fishes: a hand with the line, the crank or the catch to see to is the rod's.
 */
public final class VrJournal {
    private static final float OPEN_SECONDS = 0.35F;
    private static final float CLOSE_SECONDS = 0.3F;
    /** The covers swing open once it has come this much of its way. */
    private static final float OPENS_FROM = 0.55F;
    /** Its cord comes undone a little before. */
    private static final float UNTIES_FROM = 0.3F;
    /** The most one drawn frame moves it on: after a hitch it goes on from where it was seen last. */
    private static final float MOST_STEP = 0.034F;
    /** It is pointed at from up to this far, and taken by its body from this near, metres of the player's. */
    private static final float POINT_REACH = 3.0F;
    private static final float REACH = 0.09F;
    /** Half the open book and its thickness, in its pixels; a hand of which the button is not known takes it by the rim. */
    private static final float HALF_WIDE = 5.04F;
    private static final float HALF_HIGH = 3.6F;
    private static final float THICK = 1.2F;
    private static final float RIM = 0.7F;
    /** Shut in the hand: its size there, its turn to it, and where, metres. */
    private static final float IN_HAND = 0.89F;
    private static final Quaternionfc TURN_IN_HAND = new Quaternionf().rotateX((float) Math.toRadians(50.0)).rotateY(Mth.PI);
    private static final Vector3fc AT_IN_HAND = new Vector3f(0.0F, 0.02F, -0.06F);
    /** With no hand to go back to it shrinks away to this share of its size. */
    private static final float GONE = 0.05F;
    /** The slip with a tooltip's words stands on the book's head, in its pixels. */
    private static final Vector3fc SLIP_AT = new Vector3f(0.0F, 0.2F, 3.76F);
    /** The journal may be nowhere in the inventory for this many ticks: moved about in it, it is on its way between two slots. */
    private static final int MISSING_TICKS = 10;
    /** Hands not tracked for this many ticks: the headset is off, the book goes. */
    private static final int UNTRACKED_TICKS = 40;
    /** Not drawn for this long it is not seen going away any more. */
    private static final long UNSEEN_MS = 500L;
    /** How often a session is told what the hands do with it. */
    private static final int TELLS = 2;

    /** What a hand would do with it as it is now. */
    private enum Grip {
        NONE, TAKE, PRESS
    }

    /** One hand at the book. */
    private static final class AtBook {
        /** Its tip and the way it points in the book's pixels; null while it is away or not the book's. */
        Vector3f tip;
        Vector3f way;
        /** Where it points on the pages, and that place in the world; null for nowhere. */
        Vector3f met;
        Vec3 end;
        /** Its trigger is held on the book, went down since the last frame, and is known to be the trigger. */
        boolean pressing;
        boolean came;
        boolean byTrigger;
        /** It has a page: with its own tip, or at the end of its beam on the level {@code level}; which way that page goes. */
        boolean page;
        boolean byTip;
        float level;
        int side;

        void lose() {
            tip = null;
            way = null;
            met = null;
            end = null;
        }
    }

    private static final BookPlace PLACE = new BookPlace();
    private static final WorkingHand WORKER = new WorkingHand();
    private static final AtBook[] HANDS = {new AtBook(), new AtBook()};
    private static final Slip SLIP = new Slip();
    private static final Cord CORD = new Cord();
    private static Book book;

    private static ClientLevel level;
    private static boolean open;
    /** 0 as it lies in the hand, 1 in its place in the air; linear in time. */
    private static float way;
    private static long framedAt;
    private static int untracked;
    private static int missing;
    private static int told;
    /** The use button that opened or shut it is still down: it does nothing else until it is let go. */
    private static boolean useSpent;

    /** The book as it is drawn: its middle from {@link BookPlace#at} in metres of the player's, its turn, and the size of a pixel. */
    private static final Vector3f drawnAt = new Vector3f();
    private static final Quaternionf drawnTurn = new Quaternionf();
    private static float drawnPixel = BookPlace.PIXEL;

    private VrJournal() {
    }

    /** Once, while the client starts, before the rod's own hands: the book asks them itself what is theirs. */
    public static void register() {
        JournalStation.hangsInstead(VrJournal::isForHands);
        WorldHands.register(HandsOnFishing.id("journal"), new Use());
        WorldHands.registerLook(HandsOnFishing.id("journal"), new Look());
        WorldHands.registerThing(HandsOnFishing.id("journal"), new Thing());
        MinecraftForge.EVENT_BUS.addListener(VrJournal::onButton);
        MinecraftForge.EVENT_BUS.addListener(VrJournal::onTick);
    }

    /** Whether a journal used now opens in the air: hands are tracked. */
    private static boolean isForHands() {
        return WorldHands.isTracking() && WorldHands.head().isPresent();
    }

    // ---- The use button ----

    /** The use button is down, before the game does anything with it. */
    private static void onButton(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.isUseItem() || player == null) {
            return;
        }
        if (open && !useSpent && (isJournal(player.getMainHandItem()) || isAt(InteractionHand.MAIN_HAND) || isAt(InteractionHand.OFF_HAND))) {
            useSpent = true;
            putAway();
        }
        if (useSpent) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    /**
     * What is in {@code hand} is about to be used. True when that was the journal's and the game is not to hear of it. The other hand's
     * journal has its turn too while a rod is in the main one: the button does nothing with a rod that hands work.
     */
    public static boolean onUseItem(Player player, InteractionHand hand) {
        if (!(player instanceof LocalPlayer local) || local != Minecraft.getInstance().player || !isForHands()) {
            return false;
        }
        InteractionHand holder = isJournal(local.getItemInHand(hand)) ? hand
                : hand == InteractionHand.MAIN_HAND && isJournal(local.getOffhandItem()) && RodHandling.takesUse(local, hand)
                        ? InteractionHand.OFF_HAND : null;
        if (holder == null) {
            return false;
        }
        if (!useSpent) {
            useSpent = true;
            if (open) {
                putAway();
            } else {
                open(local);
            }
        }
        return true;
    }

    private static void open(LocalPlayer player) {
        book = book == null ? new Book(new AnglerJournal(), AnglerJournal.STYLE) : book;
        level = player.clientLevel;
        open = true;
        untracked = 0;
        missing = 0;
        framedAt = Util.getNanos();
        WORKER.reset();
        SLIP.clear();
        hang(player);
        if (told < TELLS && Config.hints()) {
            told++;
            player.displayClientMessage(Component.translatable("hint.handson_fishing.journal_hands"), true);
        }
    }

    /** Before the eyes, nearer when a wall is there. */
    private static void hang(LocalPlayer player) {
        WorldHands.head().ifPresent(head -> {
            float scale = WorldHands.scale();
            Vec3 ahead = BookPlace.level(head.forward(), head.up());
            Vec3 eyes = head.position();
            Vec3 place = BookPlace.before(eyes, ahead, scale);
            Vec3 past = place.add(place.subtract(eyes).normalize().scale(BookPlace.OFF_WALL * scale));
            BlockHitResult hit = player.clientLevel.clip(new ClipContext(eyes, past, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.MISS) {
                place = BookPlace.nearer(eyes, place, hit.getLocation().distanceTo(eyes), scale);
            }
            PLACE.hang(place, BookPlace.facing(place, eyes, ahead), Config.vrJournalSize());
        });
    }

    private static void putAway() {
        if (!open) {
            return;
        }
        open = false;
        for (InteractionHand hand : InteractionHand.values()) {
            endPress(hand, false);
            letGo(hand);
            HANDS[hand.ordinal()].lose();
        }
        book.shutInAir();
    }

    private static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (useSpent && !minecraft.options.keyUse.isDown()) {
            useSpent = false;
        }
        if (player == null || minecraft.level == null || isShown() && minecraft.level != level) {
            putAway();
            way = 0.0F;
            level = null;
            return;
        }
        if (open) {
            untracked = WorldHands.isTracking() ? 0 : untracked + 1;
            missing = has(player) ? 0 : missing + 1;
            if (missing > MISSING_TICKS || !player.isAlive() || player.isSpectator() || untracked > UNTRACKED_TICKS
                    || PLACE.isLeftBehind(player.getEyePosition(), WorldHands.scale())) {
                putAway();
            }
        } else if (way > 0.0F && (Util.getNanos() - framedAt) / 1_000_000L > UNSEEN_MS) {
            way = 0.0F;
        }
    }

    private static boolean has(LocalPlayer player) {
        return player.getInventory().contains(new ItemStack(FishingItems.JOURNAL.get())) || isJournal(player.containerMenu.getCarried());
    }

    private static boolean isJournal(ItemStack stack) {
        return stack.is(FishingItems.JOURNAL.get());
    }

    // ---- Every frame ----

    /** Once a frame, before any eye is drawn: the book's way, its place, and the hands at it. */
    private static void frame() {
        long now = Util.getNanos();
        float seconds = Math.min((now - framedAt) / 1.0E9F, MOST_STEP);
        framedAt = now;
        way = Mth.clamp(way + (open ? seconds / OPEN_SECONDS : -seconds / CLOSE_SECONDS), 0.0F, 1.0F);
        if (open && way >= OPENS_FROM && !book.isOpen()) {
            book.openInAir();
        }
        CORD.step(seconds, book.openness() > 0.0F || open && way > UNTIES_FROM, book.openness());
        PLACE.carry(of(InteractionHand.MAIN_HAND), of(InteractionHand.OFF_HAND), scale());
        settle();
        for (InteractionHand hand : InteractionHand.values()) {
            aim(hand);
        }
        work(seconds);
        SLIP.step(seconds);
    }

    /** Where it is drawn: on its way between the hand that holds the journal and its place in the air. */
    private static void settle() {
        float share = way * way * (3.0F - 2.0F * way);
        drawnAt.zero();
        drawnTurn.set(PLACE.turn());
        drawnPixel = BookPlace.PIXEL * PLACE.size();
        if (share >= 1.0F) {
            return;
        }
        WorldHand holder = holder();
        if (holder == null) {
            drawnPixel *= Mth.lerp(share, GONE, 1.0F);
            return;
        }
        Vector3f from = holder.position().subtract(PLACE.at()).scale(1.0 / scale()).toVector3f()
                .add(new Quaternionf(holder.rotation()).transform(new Vector3f(AT_IN_HAND)));
        drawnAt.set(from).mul(1.0F - share);
        new Quaternionf(holder.rotation()).mul(TURN_IN_HAND).slerp(PLACE.turn(), share, drawnTurn);
        drawnPixel = Mth.lerp(share, BookPlace.PIXEL * IN_HAND, drawnPixel);
    }

    private static WorldHand holder() {
        LocalPlayer player = Minecraft.getInstance().player;
        for (InteractionHand hand : InteractionHand.values()) {
            if (player != null && isJournal(player.getItemInHand(hand))) {
                return WorldHands.drawnHand(hand).orElse(null);
            }
        }
        return null;
    }

    private static boolean isReady() {
        return open && way >= 1.0F && book.openness() >= 1.0F;
    }

    /** Where the hand points on the pages, when it is the book's to use. */
    private static void aim(InteractionHand hand) {
        AtBook at = HANDS[hand.ordinal()];
        at.lose();
        WorldHand by = WorldHands.hand(hand).orElse(null);
        if (by == null || !isReady() || PLACE.isHeldBy(hand.ordinal()) || !at.pressing && isTheRods(by)) {
            return;
        }
        at.tip = toBook(by.tip());
        at.way = new Quaternionf(drawnTurn).conjugate().transform(by.direction());
        Vector3f met = book.meet(at.tip, at.way).orElse(null);
        if (met == null || met.distance(at.tip) * drawnPixel > POINT_REACH) {
            return;
        }
        Vec3 end = toWorld(met);
        if (HandBeam.isClear(by.tip(), end)) {
            at.met = met;
            at.end = end;
        }
    }

    /** What the hands do on the pages: one works them, the other one's press ends when it takes over. */
    private static void work(float seconds) {
        boolean[] there = new boolean[2];
        boolean[] down = new boolean[2];
        boolean[] came = new boolean[2];
        for (InteractionHand hand : InteractionHand.values()) {
            AtBook at = HANDS[hand.ordinal()];
            if (at.pressing && (at.tip == null || at.byTrigger && !WorldHands.isTriggerDown(hand))) {
                endPress(hand, at.tip != null);
            }
            there[hand.ordinal()] = at.met != null;
            down[hand.ordinal()] = at.pressing;
            came[hand.ordinal()] = at.came && at.pressing;
        }
        int working = WORKER.settle(there, down, came);
        AtBook at = working == WorkingHand.NONE ? null : HANDS[working];
        for (InteractionHand hand : InteractionHand.values()) {
            if (hand.ordinal() != working) {
                endPress(hand, false);
            }
        }
        book.frameInAir(seconds, at == null ? null : at.tip, at == null ? null : at.way, at != null && at.pressing);
        if (at == null) {
            return;
        }
        InteractionHand hand = InteractionHand.values()[working];
        if (at.came) {
            at.came = false;
            press(at, hand);
        } else if (at.page && book.carryPage(inHand(at))) {
            // Over the spine it goes the rest of the way by itself.
            at.page = false;
            WorldHands.feel(hand, HandFeel.TICK, 1.0F);
        }
    }

    private static void press(AtBook at, InteractionHand hand) {
        at.byTip = book.takePage(at.tip);
        at.page = at.byTip || at.met != null && book.takePage(at.met);
        if (at.page) {
            Vector3f taken = at.byTip ? at.tip : at.met;
            at.level = taken.y;
            at.side = taken.x < 0.0F ? 1 : -1;
            WorldHands.feel(hand, HandFeel.SOFT, 1.0F);
        } else if (book.isOnAnything()) {
            book.clickInAir();
            WorldHands.feel(hand, HandFeel.CLICK, 1.0F);
        }
    }

    /** Where the page is that a hand has: at its tip, or where its beam crosses the level it was taken at. */
    private static Vector3f inHand(AtBook at) {
        if (at.byTip || at.way.y > -0.05F) {
            return at.tip;
        }
        return new Vector3f(at.way).mul((at.level - at.tip.y) / at.way.y).add(at.tip);
    }

    /** The trigger came up, or its hand is the book's no more ({@code pressed} false). */
    private static void endPress(InteractionHand hand, boolean pressed) {
        AtBook at = HANDS[hand.ordinal()];
        if (at.came && pressed && at.tip != null) {
            // Down and up again within one frame.
            press(at, hand);
        }
        at.pressing = false;
        at.came = false;
        if (!at.page) {
            return;
        }
        at.page = false;
        switch (book.letGoPage()) {
            case PRESS -> {
                // Not lifted: a press on what stands there, and on the bare edge of a page one that turns it.
                if (!pressed) {
                    return;
                }
                if (book.isOnAnything()) {
                    book.clickInAir();
                    WorldHands.feel(hand, HandFeel.CLICK, 1.0F);
                } else if (book.turnPage(at.side)) {
                    WorldHands.feel(hand, HandFeel.TICK, 1.0F);
                }
            }
            case TURNED -> WorldHands.feel(hand, HandFeel.TICK, 1.0F);
            case BACK -> {
            }
        }
    }

    // ---- The hands ----

    private static float scale() {
        return Math.max(WorldHands.scale(), 1.0E-3F);
    }

    private static BookPlace.Hand of(InteractionHand hand) {
        return WorldHands.hand(hand).map(by -> new BookPlace.Hand(by.position(), by.rotation())).orElse(null);
    }

    private static Vector3f toBook(Vec3 point) {
        Vector3f at = point.subtract(PLACE.at()).scale(1.0 / scale()).toVector3f().sub(drawnAt);
        return new Quaternionf(drawnTurn).conjugate().transform(at).div(drawnPixel);
    }

    private static Vec3 toWorld(Vector3f point) {
        return PLACE.at().add(new Vec3(drawnTurn.transform(point, new Vector3f()).mul(drawnPixel).add(drawnAt)).scale(scale()));
    }

    /**
     * Whether the hand is busy with the rod, or would be: the rod's own hand as long as its finger is on the line, the line is out or the
     * rod is being built in it, the other one at the crank or at the catch.
     */
    private static boolean isTheRods(WorldHand by) {
        LocalPlayer player = Minecraft.getInstance().player;
        InteractionHand rodHand = player == null ? null : AnglerLink.rodHand(player);
        if (rodHand == null) {
            return false;
        }
        if (by.hand() == rodHand) {
            return RodHandling.get().takesHand(rodHand) || DiegesisClient.heldStation(player.getItemInHand(rodHand)).isPresent();
        }
        return RodHandling.get().wants(by);
    }

    /**
     * What the hand would do by {@code button}. The trigger presses what it points at; the grip takes hold of the book, also from further
     * off by pointing at it. A button that cannot be told takes hold at the rim and presses everywhere else.
     */
    private static Grip gripOf(WorldHand by, HandButton button) {
        if (!isReady() || PLACE.isHeldBy(by.hand().ordinal()) || isTheRods(by)) {
            return Grip.NONE;
        }
        Vector3f tip = toBook(by.tip());
        Vector3f body = new Vector3f(Mth.clamp(tip.x, -HALF_WIDE, HALF_WIDE), Mth.clamp(tip.y, 0.0F, THICK), Mth.clamp(tip.z, -HALF_HIGH, HALF_HIGH));
        boolean reaches = tip.distance(body) * drawnPixel < REACH;
        boolean points = HANDS[by.hand().ordinal()].met != null;
        boolean atRim = Math.abs(tip.x) > HALF_WIDE - RIM || Math.abs(tip.z) > HALF_HIGH - RIM;
        if (button == HandButton.GRIP && (reaches || points) || button == HandButton.UNKNOWN && reaches && atRim) {
            return Grip.TAKE;
        }
        return button != HandButton.GRIP && (points || reaches) ? Grip.PRESS : Grip.NONE;
    }

    /** Whether this hand is busy with the open book: carrying it, at a page of it, or pointing at it. */
    private static boolean isAt(InteractionHand hand) {
        AtBook at = HANDS[hand.ordinal()];
        return open && (PLACE.isHeldBy(hand.ordinal()) || at.pressing || at.met != null);
    }

    /** Whether this hand's trigger, going down now, is the book's: the rod asks before it takes it for a cast. */
    public static boolean hasTrigger(InteractionHand hand) {
        return isAt(hand);
    }

    private static void letGo(InteractionHand hand) {
        if (!PLACE.isHeldBy(hand.ordinal())) {
            return;
        }
        PLACE.letGo(hand.ordinal(), of(other(hand)), scale());
        Config.keepVrJournalSize(PLACE.size());
    }

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** True also on its way back to the hand. */
    private static boolean isShown() {
        return open || way > 0.0F;
    }

    private static final class Use implements HandUse {
        @Override
        public boolean wants(WorldHand by) {
            return gripOf(by, HandButton.GRIP) != Grip.NONE || gripOf(by, HandButton.TRIGGER) != Grip.NONE;
        }

        @Override
        public boolean takesHand(InteractionHand hand) {
            return isAt(hand);
        }

        /** Nobody is hit by a hand that turns pages, nor by the book carried about. */
        @Override
        public boolean stillsSwing(InteractionHand hand) {
            return isAt(hand);
        }

        @Override
        public void press(WorldHand by) {
            InteractionHand hand = by.hand();
            HandButton button = WorldHands.button(hand);
            switch (gripOf(by, button)) {
                case PRESS -> {
                    AtBook at = HANDS[hand.ordinal()];
                    at.pressing = true;
                    at.came = true;
                    at.byTrigger = button == HandButton.TRIGGER;
                }
                case TAKE -> {
                    endPress(hand, false);
                    PLACE.take(hand.ordinal(), of(hand), of(other(hand)), scale());
                    WorldHands.feel(hand, HandFeel.POP, 0.7F);
                }
                case NONE -> {
                }
            }
        }

        @Override
        public void release(InteractionHand hand) {
            if (HANDS[hand.ordinal()].pressing) {
                endPress(hand, true);
            }
            if (PLACE.isHeldBy(hand.ordinal())) {
                letGo(hand);
                WorldHands.feel(hand, HandFeel.TICK, 1.0F);
            }
        }
    }

    // ---- The picture ----

    /** While the book is out, the hand that holds the journal is drawn empty: there are no two of them. */
    private static final class Look implements HandLook {
        @Override
        public boolean draws(InteractionHand hand, ItemStack stack) {
            return isShown() && isJournal(stack);
        }

        @Override
        public void draw(WorldHand hand, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        }
    }

    private static final class Thing implements AirThing {
        @Override
        public boolean isShown() {
            return VrJournal.isShown();
        }

        @Override
        public void frame(float partialTick) {
            VrJournal.frame();
        }

        @Override
        public void draw(PoseStack pose, Vec3 camera, MultiBufferSource buffers, float partialTick) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
                return;
            }
            Vec3 at = PLACE.at();
            float scale = scale();
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            pose.scale(scale, scale, scale);
            pose.translate(drawnAt.x, drawnAt.y, drawnAt.z);
            pose.mulPose(drawnTurn);
            pose.scale(drawnPixel, drawnPixel, drawnPixel);
            int light = LevelRenderer.getLightColor(minecraft.level, BlockPos.containing(at));
            JournalBody.paint(pose, buffers, JournalBody.atLeast(light, AnglerJournal.STYLE.leastLight()), book.openness(), CORD, 0.0F);
            book.paint(pose, PlainPages.of(buffers), light);
            pose.translate(SLIP_AT.x(), SLIP_AT.y(), SLIP_AT.z());
            SLIP.paint(pose, buffers, light);
            pose.popPose();
            for (InteractionHand hand : InteractionHand.values()) {
                AtBook by = HANDS[hand.ordinal()];
                if (by.end != null) {
                    WorldHands.drawnHand(hand).ifPresent(from -> HandBeam.draw(pose, buffers, camera, from.tip(), by.end, by.pressing));
                }
            }
        }
    }
}
