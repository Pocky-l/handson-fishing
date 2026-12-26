package com.pockyl.handson_fishing.compat;

import net.minecraftforge.fml.ModList;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Calls into another mod, each named by the part of the compatibility it is: one that fails takes away that part alone. A call this
 * version of the mod does not have (a missing class or method) is not made again, one that failed on what it was given is; the log
 * says so once for each part.
 */
final class PartGuard {
    private final String modId;
    private final String name;
    /** The parts that failed, each named in the log once. */
    private final Set<String> failed = ConcurrentHashMap.newKeySet();
    /** Those of them that this version of the mod does not have: not tried again. */
    private final Set<String> off = ConcurrentHashMap.newKeySet();

    PartGuard(String modId, String name) {
        this.modId = modId;
        this.name = name;
    }

    /** The answer of {@code call}, {@code none} when it fails. */
    <T> T ask(String part, Supplier<T> call, T none) {
        if (off.contains(part)) {
            return none;
        }
        try {
            return call.get();
        } catch (LinkageError e) {
            off.add(part);
            if (failed.add(part)) {
                HandsOnFishing.LOGGER.warn("{} {}: {} will not work on our rod, this version is not one we know. Everything else of it"
                        + " stays on", name, version(), part, e);
            }
        } catch (RuntimeException e) {
            if (failed.add(part)) {
                HandsOnFishing.LOGGER.warn("{} {}: {} failed on our rod (said once). Everything else of it stays on", name, version(),
                        part, e);
            }
        }
        return none;
    }

    /** Does one part that nothing else waits for; whether it was done. */
    boolean attempt(String part, Runnable call) {
        return ask(part, () -> {
            call.run();
            return true;
        }, false);
    }

    Set<String> failed() {
        return Set.copyOf(failed);
    }

    /** {@code part} as if it had never failed. */
    void forget(String part) {
        failed.remove(part);
        off.remove(part);
    }

    private String version() {
        return ModList.get().getModContainerById(modId).map(mod -> mod.getModInfo().getVersion().toString()).orElse("");
    }
}
