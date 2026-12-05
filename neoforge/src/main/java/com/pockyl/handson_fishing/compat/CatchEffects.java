package com.pockyl.handson_fishing.compat;

import java.util.List;
import java.util.Set;

/**
 * What the things an angler wears, carries as charms and drinks do to fishing on our rod, said in our terms: another fishing mod's
 * hats and potions (Starcatcher's catch and minigame modifiers) read here as extra fish, golden catches, a hidden catch, the wait,
 * the fish's stamina and so on. Read when it matters (a cast, a bite, a landing), so a hat put on mid-cast counts from then.
 *
 * @param extraFish        more of the landed fish that come with it, every catch
 * @param extraFishPerfect more of it on a perfect catch only (a weighed first fish at the top stars)
 * @param golden           the chances of a golden catch, each rolled on its own
 * @param noGolden         no catch is golden, whatever the chances
 * @param hidden           the chance that what bites does not show itself until it is lifted out
 * @param waitScale        how many times longer the wait for a bite is
 * @param stamina          how many times more stamina a hooked fish has (below 1: easier to reel in)
 * @param anyHour          the chance that a bite asks no hour of the fish
 * @param anyWeather       the chance that a bite asks no weather of the fish
 * @param noRarities       ranks of the other mod's fish that do not come
 * @param onlyRarities     when not empty, the only ranks that come
 * @param newKinds         how much sooner kinds not yet caught come (added to each such kind's chance)
 * @param weighings        more times a fish is weighed, the heaviest kept
 * @param cast             how many times faster the float leaves the rod
 * @param extraExperience  a landed fish pays more experience the better it is
 * @param reel             how many times faster the reel's handle brings the line in
 * @param slack            how many times sooner a fish left on a slack line throws the hook
 * @param tearing          how many times faster forcing the reel against a slipping drag tears the hook out
 * @param neverLost        a hooked fish does not get away at all
 */
public record CatchEffects(int extraFish, int extraFishPerfect, List<Golden> golden, boolean noGolden, float hidden, float waitScale,
                           float stamina, float anyHour, float anyWeather, Set<String> noRarities, Set<String> onlyRarities,
                           int newKinds, int weighings, float cast, boolean extraExperience, float reel, float slack,
                           float tearing, boolean neverLost) {
    /** One chance of a golden catch; {@code perfectOnly}: rolled on a perfect catch alone. */
    public record Golden(float chance, boolean perfectOnly) {
    }

    /** Nothing worn that matters. */
    public static final CatchEffects NONE = new CatchEffects(0, 0, List.of(), false, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F, Set.of(), Set.of(),
            0, 0, 1.0F, false, 1.0F, 1.0F, 1.0F, false);

    /** The most fish that come with one catch, whatever is worn. */
    public static final int MOST_EXTRA_FISH = 8;

    /** How many more of the landed fish come with it. */
    public int extraFish(boolean perfect) {
        return Math.min(MOST_EXTRA_FISH, extraFish + (perfect ? extraFishPerfect : 0));
    }

    /** Whether a rank of the other mod's fish comes to this angler now. */
    public boolean takes(String rarity) {
        return !noRarities.contains(rarity) && (onlyRarities.isEmpty() || onlyRarities.contains(rarity));
    }
}
