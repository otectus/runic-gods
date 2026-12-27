package com.otectus.runic_gods.client;

import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.offering.OfferingCatalog;
import com.otectus.runic_gods.status.HudState;
import com.otectus.runic_gods.status.StatusSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The client's view of what the server told it about this player and the
 * pantheon: the display snapshot, the latest private status and the live HUD
 * values. All of it belongs to one server session and is dropped with it.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientStatus {

    @Nullable
    private static UUID session;
    @Nullable
    private static StatusSnapshot status;
    private static HudState hud = HudState.NONE;
    private static long hudReceivedAtMs;
    private static long hudElapsedBeforePauseMs;
    private static boolean hudWasPaused;

    private ClientStatus() {
    }

    public static void acceptDisplay(UUID serverSession, DisplaySnapshot snapshot) {
        if (session != null && !session.equals(serverSession)) {
            status = null;
        }
        session = serverSession;
        DisplaySnapshot.setClient(snapshot);
        OfferingCatalog.installClientSource((godId, stack) -> {
            ResourceLocation id = ResourceLocation.tryParse(godId);
            DisplaySnapshot.GodDisplay god = id == null ? null : DisplaySnapshot.client().god(id);
            return god != null && god.offerings().matches(stack);
        });
    }

    /** @return false when the snapshot is stale - another session, or older than the one shown */
    public static boolean acceptStatus(StatusSnapshot snapshot) {
        if (session != null && !session.equals(snapshot.session())) {
            return false;
        }
        if (status != null && status.session().equals(snapshot.session()) && snapshot.revision() < status.revision()) {
            return false;
        }
        session = snapshot.session();
        status = snapshot;
        return true;
    }

    @Nullable
    public static StatusSnapshot status() {
        return status;
    }

    /** The server run the client's display data came from, or null before any arrived. */
    @Nullable
    public static UUID session() {
        return session;
    }

    private static boolean divinity;
    /** The patron the last divinity sync named, for this connection: a dimension change keeps it. */
    private static String god;

    public static void acceptHud(HudState state) {
        hud = state == null ? HudState.NONE : state;
        hudReceivedAtMs = System.currentTimeMillis();
        hudElapsedBeforePauseMs = 0L;
        hudWasPaused = false;
        divinity = true;
    }

    /** Records the patron a divinity sync named and returns the one before it (null when unbound or unknown). */
    public static String acceptGod(String godId) {
        String previous = god;
        god = godId;
        return previous;
    }

    /** Whether a divinity sync has arrived in this session yet. */
    public static boolean hasDivinity() {
        return divinity;
    }

    public static HudState hud() {
        return hud;
    }

    /** Milliseconds since the HUD values arrived, excluding time spent paused in singleplayer. */
    public static long hudAgeMs() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        boolean paused = mc.isPaused();
        if (paused) {
            if (!hudWasPaused) {
                hudElapsedBeforePauseMs += Math.max(0L, now - hudReceivedAtMs);
                hudWasPaused = true;
            }
            return hudElapsedBeforePauseMs;
        }
        if (hudWasPaused) {
            hudReceivedAtMs = now;
            hudWasPaused = false;
        }
        return hudElapsedBeforePauseMs + Math.max(0L, now - hudReceivedAtMs);
    }

    public static void reset() {
        session = null;
        status = null;
        hud = HudState.NONE;
        hudReceivedAtMs = 0L;
        hudElapsedBeforePauseMs = 0L;
        hudWasPaused = false;
        divinity = false;
        god = null;
        DisplaySnapshot.setClient(null);
        OfferingCatalog.installClientSource(null);
    }
}
