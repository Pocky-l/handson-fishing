package com.pockyl.handson_fishing.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.client.tackle.TackleView;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

/**
 * Camera mods, optional: Camera Unbound and Immersive Fishing follow vanilla's hook on the local player, True Adaptive Music plays its
 * fishing music while there is one, and our cast has none. They alone ({@code FishingMixins}, in their own classes) are shown a stand-in at our float, never added to the world and never in the player's
 * {@code fishing}, so every other mod still sees no hook on our rod. Client only.
 */
public final class CameraHook {
    public static final String CAMERA_UNBOUND = "lumevale_camera";
    public static final String ADAPTIVE_MUSIC = "trueadaptivemusic";

    /** Immersive Fishing takes a hook gone this soon after a bite (12 ticks) for a catch: one gone without a catch stays a little longer. */
    private static final int CATCH_MEMORY = 14;

    @Nullable
    private static StandIn standIn;
    /** Ticks since a fish was last on, at most {@link #CATCH_MEMORY}. */
    private static int sinceBite = CATCH_MEMORY;

    private CameraHook() {
    }

    /** Whether a mod that asks for the hook is installed. */
    public static boolean wanted() {
        return ImmersiveFishing.loaded() || ModList.get().isLoaded(CAMERA_UNBOUND) || ModList.get().isLoaded(ADAPTIVE_MUSIC);
    }

    /** The hook a camera mod sees for {@code player}: their own one, else the stand-in at our float, else null. */
    @Nullable
    public static FishingHook of(Player player) {
        if (player.fishing != null) {
            return player.fishing;
        }
        return standIn != null && player == Minecraft.getInstance().player && standIn.level() == player.level() ? standIn : null;
    }

    /** The item as Camera Unbound may know it: our rod as vanilla's, the only one it takes for a rod. */
    public static ItemStack shown(ItemStack stack) {
        return stack != null && stack.getItem() instanceof RodItem ? new ItemStack(Items.FISHING_ROD) : stack;
    }

    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || minecraft.isPaused()) {
            return;
        }
        LocalPlayer player = minecraft.player;
        // In VR (seated too) the head is the camera: a camera mod that saw a hook would pull or zoom the view, so it sees none.
        if (player == null || WorldHands.isVr()) {
            standIn = null;
            sinceBite = CATCH_MEMORY;
            return;
        }
        TackleEntity tackle = AnglerLink.of(player);
        TackleState state = tackle == null ? null : tackle.state();
        sinceBite = Math.min(CATCH_MEMORY, sinceBite + 1);
        if (state == TackleState.LIFT) {
            // The catch is out of the water: the hook is gone with it, as when a fish is pulled in on vanilla's rod.
            standIn = null;
            if (TackleView.of(tackle).liftAge() == Catch.liftTicks(tackle.pole())) {
                ImmersiveFishing.caught(tackle.caught());
            }
        } else if (state == null || state == TackleState.WIND_UP) {
            // Taken in empty, snapped or got away: no catch.
            if (standIn != null) {
                standIn.biting = false;
                if (sinceBite >= CATCH_MEMORY) {
                    standIn = null;
                }
            }
        } else {
            if (standIn == null || standIn.tackle != tackle) {
                standIn = new StandIn(tackle);
            }
            boolean biting = state == TackleState.TAKE || state == TackleState.HIT || state == TackleState.FIGHT;
            standIn.follow(biting);
            if (biting) {
                sinceBite = 0;
            } else if (state == TackleState.APPROACH || state == TackleState.NIBBLE || state == TackleState.CHASE) {
                ImmersiveFishing.approaching(tackle.position());
            }
        }
    }

    /** The hook at our float: it has no angler (naming one would put it in the player's {@code fishing}) and does nothing itself. */
    private static final class StandIn extends FishingHook {
        private final TackleEntity tackle;

        StandIn(TackleEntity tackle) {
            super(EntityType.FISHING_BOBBER, tackle.level());
            this.tackle = tackle;
        }

        void follow(boolean takes) {
            Vec3 at = tackle.position();
            setPos(at.x, at.y, at.z);
            xo = tackle.xo;
            yo = tackle.yo;
            zo = tackle.zo;
            biting = takes;
            setOnGround(tackle.state() == TackleState.GROUND);
        }

        @Override
        public boolean isInWater() {
            return tackle.state().onWater();
        }
    }
}
