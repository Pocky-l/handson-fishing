package com.pockyl.handson_fishing.life;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A school of one kind: a leader that swims where it likes and followers that each keep their own place round it, turned with it,
 * so the school moves and turns as one. Up to 8 of a small kind, 5 of a bigger one. A fish led by a tackle, dead or strayed far
 * leaves it; a lost leader is followed by the next of them.
 */
public final class School {
    /** How near a lone fish notices a school or another lone fish of its kind, blocks. */
    private static final double JOIN = 8.0D;
    /** A follower further than this from its leader has lost the school, blocks. */
    private static final double STRAY = 14.0D;
    /** The golden angle: places round the leader never line up, however many there are. */
    private static final double GOLDEN = 2.39996D;

    /** Its kind ({@link FishMind#kind}): an entity type, or the item a stand-in wears, so Starcatcher's kinds school apart. */
    private final Object kind;
    private final Level level;
    private final int most;
    /** The leader first, then the followers in the order they joined: each one's index is its place. */
    private final List<AbstractFish> members = new ArrayList<>();

    private School(AbstractFish leader) {
        this.kind = FishMind.of(leader).kind;
        this.level = leader.level();
        this.most = FishMind.of(leader).size < 0.4F ? 8 : 5;
        members.add(leader);
    }

    public AbstractFish leader() {
        return members.get(0);
    }

    public List<AbstractFish> members() {
        return List.copyOf(members);
    }

    public int size() {
        return members.size();
    }

    public boolean has(AbstractFish fish) {
        return members.contains(fish);
    }

    /** Tries to put a lone {@code fish} into a school of its kind near it, or to start one with another lone fish. */
    static void join(AbstractFish fish) {
        FishMind mind = FishMind.of(fish);
        if (mind.school != null) {
            return;
        }
        AABB around = fish.getBoundingBox().inflate(JOIN);
        List<AbstractFish> near = fish.level().getEntitiesOfClass(AbstractFish.class, around,
                other -> other != fish && FishMind.has(other) && FishMind.kind(other) == mind.kind && FishMind.free(other));
        near.sort(Comparator.comparingDouble(fish::distanceToSqr));
        for (AbstractFish other : near) {
            School school = FishMind.of(other).school;
            if (school != null && school.size() < school.most) {
                school.add(fish);
                return;
            }
        }
        for (AbstractFish other : near) {
            if (FishMind.of(other).school == null) {
                School school = new School(other);
                FishMind.of(other).school = school;
                school.add(fish);
                return;
            }
        }
    }

    /** {@code fish} is gone: out of the school; the rest sort themselves out at their next look ({@link #keeps}). */
    void leave(AbstractFish fish) {
        members.remove(fish);
        if (members.isEmpty()) {
            return;
        }
        if (members.size() < 2) {
            members.forEach(member -> FishMind.of(member).school = null);
            members.clear();
        }
    }

    private void add(AbstractFish fish) {
        members.add(fish);
        FishMind.of(fish).school = this;
    }

    /**
     * Drops the members that cannot swim with it any more and finds a new leader if the old one is gone; true while it is still a
     * school (two or more) and {@code fish} is in it.
     */
    boolean keeps(AbstractFish fish) {
        if (members.isEmpty()) {
            FishMind.of(fish).school = null;
            return false;
        }
        AbstractFish leader = leader();
        if (!in(leader)) {
            drop(members.remove(0));
            members.removeIf(member -> !in(member) && drop(member));
        } else {
            members.removeIf(member -> member != leader && (!in(member) || member.distanceToSqr(leader) > STRAY * STRAY)
                    && drop(member));
        }
        if (members.size() < 2) {
            members.forEach(member -> FishMind.of(member).school = null);
            members.clear();
            FishMind.of(fish).school = null;
            return false;
        }
        if (!members.contains(fish)) {
            FishMind.of(fish).school = null;
            return false;
        }
        return true;
    }

    /**
     * {@code member} is out: it forgets this school, or its goal would still follow it between two looks, and the school may
     * be empty by then. Always true, for {@code removeIf}.
     */
    private boolean drop(AbstractFish member) {
        if (FishMind.has(member) && FishMind.of(member).school == this) {
            FishMind.of(member).school = null;
        }
        return true;
    }

    private boolean in(AbstractFish member) {
        return !member.isRemoved() && FishMind.kind(member) == kind && FishMind.free(member) && member.level() == level;
    }

    /**
     * Where {@code follower} keeps itself: its own place round the leader, a little behind it and up or down, turned with the
     * leader; pulled in toward the leader where the place itself is not water.
     */
    Vec3 place(AbstractFish follower) {
        AbstractFish leader = leader();
        int index = Math.max(1, members.indexOf(follower));
        double spacing = Math.max(0.7D, leader.getBbWidth() * 1.6D);
        double angle = index * GOLDEN;
        double radius = spacing * (0.7D + 0.4D * Math.sqrt(index));
        double side = Math.sin(angle) * radius;
        double along = Math.cos(angle) * radius * 0.8D - 0.4D * spacing;
        double up = ((index % 3) - 1) * 0.3D * spacing;
        Vec3 ahead = Swim.ahead(leader.getYRot());
        Vec3 right = new Vec3(-ahead.z, 0.0D, ahead.x);
        Vec3 offset = ahead.scale(along).add(right.scale(side)).add(0.0D, up, 0.0D);
        Vec3 middle = leader.position().add(0.0D, follower.getBbHeight() * 0.5D, 0.0D);
        for (double pull = 1.0D; pull > 0.2D; pull -= 0.4D) {
            Vec3 place = middle.add(offset.scale(pull));
            if (Swim.water(leader.level(), place)) {
                return place.subtract(0.0D, follower.getBbHeight() * 0.5D, 0.0D);
            }
        }
        return leader.position();
    }

    /** Every fish of the school darts off from {@code from} at once, each its own way. */
    void burst(Vec3 from, long until) {
        for (AbstractFish member : members) {
            Startle.one(member, from, until);
        }
    }

    /** The school's middle. */
    Vec3 middle() {
        Vec3 sum = Vec3.ZERO;
        for (AbstractFish member : members) {
            sum = sum.add(member.position());
        }
        return sum.scale(1.0D / members.size());
    }

    /** The member nearest {@code to}, or null for an empty school. */
    @Nullable
    AbstractFish nearest(Vec3 to) {
        return members.stream().min(Comparator.comparingDouble(member -> member.distanceToSqr(to))).orElse(null);
    }

    /** How fast a follower {@code distance} from its place swims to it, blocks a tick: faster the further, at most {@code most}. */
    static double catchUp(double distance, double most) {
        return Clamp.clamp(0.03D + 0.06D * distance, 0.0D, most);
    }
}
