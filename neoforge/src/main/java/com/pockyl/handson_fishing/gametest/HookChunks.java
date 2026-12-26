package com.pockyl.handson_fishing.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import com.pockyl.handson_fishing.tackle.Cast;
import com.pockyl.handson_fishing.tackle.TackleEntity;

/**
 * Keeps entities ticking everywhere a line reaches from a hook of the game tests. The game does so only in the chunks the test's
 * structure stands in, and the tests start at a random place: with a structure at its chunk's edge the hook lay in the next chunk and
 * was never ticked. The test runner lets the chunks go after the batch.
 */
public final class HookChunks {
    /** How long the chunks round a hook may take to load before the test fails, in seconds of real time. */
    private static final long LOAD_SECONDS = 60L;

    private HookChunks() {
    }

    /** Asked for only while the game tests are on. */
    public static void register(RegisterGameTestsEvent event) {
        NeoForge.EVENT_BUS.addListener(HookChunks::onJoin);
    }

    private static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof TackleEntity hook) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        AABB area = hook.getBoundingBox().inflate(Cast.REEL_LINE);
        List<BlockPos> chunks = new ArrayList<>();
        for (int x = SectionPos.blockToSectionCoord(area.minX); x <= SectionPos.blockToSectionCoord(area.maxX); x++) {
            for (int z = SectionPos.blockToSectionCoord(area.minZ); z <= SectionPos.blockToSectionCoord(area.maxZ); z++) {
                level.setChunkForced(x, z, true);
                chunks.add(new BlockPos(SectionPos.sectionToBlockCoord(x), 0, SectionPos.sectionToBlockCoord(z)));
            }
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LOAD_SECONDS);
        while (!chunks.stream().allMatch(level::isPositionEntityTicking)) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("the chunks round the hook do not tick");
            }
            if (!level.getChunkSource().pollTask()) {
                LockSupport.parkNanos(100_000L);
            }
        }
    }
}
