package com.otectus.runic_gods.prayer;

import com.otectus.runic_gods.TestBootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A session is measured in server ticks, not wall-clock milliseconds, so these
 * assertions are exact rather than tolerance-based.
 */
class PrayerSessionTest {

    static {
        TestBootstrap.ensure();
    }

    private static final UUID PLAYER_ID = UUID.randomUUID();
    private static final BlockPos MONUMENT = new BlockPos(100, 64, 200);
    private static final UUID MONUMENT_TOKEN = UUID.nameUUIDFromBytes("monument".getBytes());
    private static final String GOD_ID = "runic_gods:test_god";

    private static PrayerSession session(long startTick, int requiredSeconds) {
        return new PrayerSession(PLAYER_ID, Level.OVERWORLD, MONUMENT, MONUMENT_TOKEN,
                GOD_ID, startTick, requiredSeconds);
    }

    @Test
    void newSession_isNotInterrupted() {
        assertFalse(session(0L, 10).isInterrupted());
    }

    @Test
    void newSession_hasCorrectFields() {
        var s = session(500L, 15);

        assertEquals(PLAYER_ID, s.getPlayerId());
        assertEquals(Level.OVERWORLD, s.getDimension());
        assertEquals(MONUMENT, s.getMonumentPos());
        assertEquals(MONUMENT_TOKEN, s.getMonumentToken());
        assertEquals(GOD_ID, s.getGodId());
        assertEquals(500L, s.getStartTick());
        assertEquals(800L, s.getExpectedCompletionTick());
        assertEquals(15, s.getRequiredSeconds());
        assertNotNull(s.getNonce());
    }

    @Test
    void getProgress_returnsZeroAtStart() {
        assertEquals(0.0f, session(0L, 10).getProgress(0L), 0.0001f);
    }

    @Test
    void getProgress_returnsOneWhenComplete() {
        assertEquals(1.0f, session(0L, 10).getProgress(200L), 0.0001f);
    }

    @Test
    void getProgress_clampedAtOne() {
        assertEquals(1.0f, session(0L, 10).getProgress(50_000L), 0.0001f);
    }

    @Test
    void isComplete_trueWhenElapsedReachesRequired() {
        assertTrue(session(0L, 10).isComplete(200L));
    }

    @Test
    void isComplete_falseWhenInterrupted() {
        var s = session(0L, 10);
        s.setInterrupted(true);
        assertFalse(s.isComplete(200L));
    }

    @Test
    void isComplete_falseWhenNotEnoughTicksElapsed() {
        assertFalse(session(0L, 60).isComplete(199L));
    }

    @Test
    void getRemainingSeconds_returnsZeroWhenComplete() {
        assertEquals(0, session(0L, 10).getRemainingSeconds(200L));
    }

    @Test
    void getRemainingSeconds_countsDown() {
        var s = session(0L, 60);
        assertEquals(60, s.getRemainingSeconds(0L));
        assertEquals(30, s.getRemainingSeconds(600L));
    }

    @Test
    void setInterrupted_togglesState() {
        var s = session(0L, 10);
        assertFalse(s.isInterrupted());

        s.setInterrupted(true);
        assertTrue(s.isInterrupted());

        s.setInterrupted(false);
        assertFalse(s.isInterrupted());
    }

    @Test
    void elapsedTicks_neverGoesNegativeIfTheTickCountIsBehind() {
        assertEquals(0L, session(100L, 10).getElapsedTicks(50L));
    }
}
