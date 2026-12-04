package com.pockyl.handson_fishing.life;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FollowFlockLeaderGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.AbstractSchoolingFish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.SwimmerPanicGoal;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import com.pockyl.handson_fishing.tackle.WaterSurface;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Fish seen living in the water: schools that move and burst as one, loners keeping low, air gulps, bottom feeding, leaps and
 * hunts, more of it at dawn, dusk and before rain, and a few fish for lakes the game leaves empty. Vanilla's, Aquaculture's, Tide's
 * and Starcatcher's water fish (the {@code lively} tag) get their goals as they come into the world, by the roles of their kind
 * ({@link Roles}); Tide's big swimmers (no {@link AbstractFish}) only hunt. Other mods' fish are left as they are.
 */
public final class FishLife {
    /** Vanilla's fish flight from players: how far it sees them, how fast it swims off, walking and running. */
    private static final float SHY = 8.0F;
    private static final double SHY_WALK = 1.6D;
    private static final double SHY_RUN = 1.4D;
    /** How near a swimmer or a landing float frightens fish, blocks, and for how long. */
    private static final double SWIMMER = 5.0D;
    private static final double SPLASH = 3.0D;
    private static final int FRIGHT = 18;
    private static final int SWIMMER_EVERY = 4;

    /** The state each tackle was in last tick: a float landing is the tick it leaves its flight. */
    private static final Map<TackleEntity, TackleState> TACKLES = new WeakHashMap<>();
    /** Starcatcher's stand-ins in the world that wear no fish yet. */
    private static final Set<WaterAnimal> UNDRESSED = Collections.newSetFromMap(new WeakHashMap<>());

    private FishLife() {
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof WaterAnimal animal) || !FishMind.lively(animal)
                || !Config.fishLife() || FishMind.has(animal)) {
            return;
        }
        if (Roles.undressed(animal)) {
            // Poured from Starcatcher's bucket: dressed as its fish only after it joins, its life waits for its kind.
            UNDRESSED.add(animal);
            return;
        }
        live(animal);
    }

    private static void live(WaterAnimal animal) {
        if (Roles.inLava(animal)) {
            return;
        }
        FishMind mind = FishMind.of(animal);
        Roles.read(animal, mind);
        if (!(animal instanceof AbstractFish fish)) {
            bigSwimmer(animal, mind);
            return;
        }
        boolean schools = mind.schools;
        if (fish instanceof AbstractSchoolingFish schooling) {
            // Our schools instead of vanilla's, Aquaculture's and Tide's: larger, each fish in its own place, bursting and gathering.
            if (schooling.isFollower()) {
                schooling.stopFollowing();
            }
            remove(fish, goal -> goal instanceof FollowFlockLeaderGoal || Aquaculture.isSchoolGoal(goal));
        }
        if (!schools) {
            remove(fish, goal -> goal instanceof RandomSwimmingGoal);
            fish.goalSelector.addGoal(4, new LonerSwimGoal(fish));
        }
        // Vanilla's flight from every player in sight, made to spare a still or sneaking one.
        remove(fish, goal -> goal instanceof AvoidEntityGoal<?>);
        fish.goalSelector.addGoal(2, new AvoidEntityGoal<>(fish, Player.class, SHY, SHY_WALK, SHY_RUN, Calm::scares));
        SwimControl.put(fish);
        fish.goalSelector.addGoal(0, new Startle(fish));
        fish.goalSelector.addGoal(1, new LeapGoal(fish));
        fish.goalSelector.addGoal(2, new GulpGoal(fish));
        fish.goalSelector.addGoal(2, new FeedGoal(fish));
        if (mind.bottomFeeder) {
            fish.goalSelector.addGoal(2, new BottomFeedGoal(fish));
        }
        if (mind.predator) {
            fish.goalSelector.addGoal(2, new HuntGoal(fish));
        }
        if (schools) {
            fish.goalSelector.addGoal(3, new SchoolGoal(fish));
        }
        GoalGate.put(fish);
    }

    /**
     * One of Tide's big swimmers (a shark, a tuna, an arapaima): a water animal on its own smooth swimming, drawn by Tide with its own
     * pitch and on its side out of water, so it neither gulps, leaps nor feeds; a predator of them hunts schools. Its hunt goes before
     * its own wandering (1), which would otherwise hold its way nearly all the time.
     */
    private static void bigSwimmer(WaterAnimal animal, FishMind mind) {
        if (mind.predator) {
            animal.goalSelector.addGoal(0, new HuntGoal(animal));
        }
        GoalGate.put(animal);
    }

    /** A fish gone from the world (unloaded, dead, caught) is forgotten and leaves its school. */
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof WaterAnimal fish) {
            FishMind.forget(fish);
            UNDRESSED.remove(fish);
        }
    }

    /** Stand-ins waiting to be dressed ({@link #onJoin}): given their life at the end of the tick they wear a fish. */
    private static void dress(ServerLevel level) {
        for (Iterator<WaterAnimal> it = UNDRESSED.iterator(); it.hasNext(); ) {
            WaterAnimal fish = it.next();
            if (fish.isRemoved()) {
                it.remove();
            } else if (fish.level() == level && !Roles.undressed(fish)) {
                it.remove();
                if (!FishMind.has(fish)) {
                    live(fish);
                }
            }
        }
    }

    private static void remove(AbstractFish fish, Predicate<Goal> which) {
        List<Goal> goals = fish.goalSelector.getAvailableGoals().stream().map(WrappedGoal::getGoal).filter(which).toList();
        goals.forEach(fish.goalSelector::removeGoal);
    }

    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || !Config.fishLife()) {
            return;
        }
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            if (now % SWIMMER_EVERY == player.getId() % SWIMMER_EVERY && SwimmerPanicGoal.swimming(level, player)) {
                Startle.at(level, player.position(), SWIMMER, FRIGHT, null);
            }
            landing(level, AnglerLink.of(player));
            Calm.tick(level, player, now, FRIGHT);
        }
        if (!UNDRESSED.isEmpty()) {
            dress(level);
        }
        LakeFish.tick(level);
        FishMind.applyTilts(level);
    }

    /** A float splashing down among fish frightens them: they burst away and gather again before one comes to the bait. */
    private static void landing(ServerLevel level, @Nullable TackleEntity tackle) {
        if (tackle == null) {
            return;
        }
        TackleState state = tackle.state();
        TackleState was = TACKLES.put(tackle, state);
        if (was == TackleState.FLIGHT && state != TackleState.FLIGHT
                && WaterSurface.open(level, tackle.getX(), tackle.getY(), tackle.getZ())) {
            Startle.at(level, tackle.position(), SPLASH, FRIGHT, null);
        }
    }
}
