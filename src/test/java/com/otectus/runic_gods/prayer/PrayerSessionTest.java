package com.otectus.runic_gods.prayer;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PrayerSessionTest {

    private static final UUID PLAYER_ID = UUID.randomUUID();
    private static final BlockPos MONUMENT = new BlockPos(100, 64, 200);

    @Test
    void newSession_isNotInterrupted() {
        var session = new PrayerSession(PLAYER_ID, MONUMENT, System.currentTimeMillis(), 10);
        assertFalse(session.isInterrupted());
    }

    @Test
    void newSession_hasCorrectFields() {
        long start = System.currentTimeMillis();
        var session = new PrayerSession(PLAYER_ID, MONUMENT, start, 15);

        assertEquals(PLAYER_ID, session.getPlayerId());
        assertEquals(MONUMENT, session.getMonumentPos());
        assertEquals(start, session.getStartTimeMs());
        assertEquals(15, session.getRequiredSeconds());
    }

    @Test
    void getProgress_returnsZeroAtStart() {
        var session = new PrayerSession(PLAYER_ID, MONUMENT, System.currentTimeMillis(), 10);
        // Should be very close to 0 since we just created it
        assertTrue(session.getProgress() < 0.1f);
    }

    @Test
    void getProgress_returnsOneWhenComplete() {
        // Start time 30 seconds ago, requires 10 seconds
        long startTime = System.currentTimeMillis() - 30_000;
        var session = new PrayerSession(PLAYER_ID, MONUMENT, startTime, 10);

        assertEquals(1.0f, session.getProgress(), 0.001f);
    }

    @Test
    void getProgress_clampedAtOne() {
        // Way in the past
        long startTime = System.currentTimeMillis() - 1_000_000;
        var session = new PrayerSession(PLAYER_ID, MONUMENT, startTime, 10);

        assertEquals(1.0f, session.getProgress(), 0.001f);
    }

    @Test
    void isComplete_trueWhenElapsedExceedsRequired() {
        long startTime = System.currentTimeMillis() - 15_000; // 15s ago
        var session = new PrayerSession(PLAYER_ID, MONUMENT, startTime, 10); // requires 10s

        assertTrue(session.isComplete());
    }

    @Test
    void isComplete_falseWhenInterrupted() {
        long startTime = System.currentTimeMillis() - 15_000;
        var session = new PrayerSession(PLAYER_ID, MONUMENT, startTime, 10);
        session.setInterrupted(true);

        assertFalse(session.isComplete());
    }

    @Test
    void isComplete_falseWhenNotEnoughTimeElapsed() {
        var session = new PrayerSession(PLAYER_ID, MONUMENT, System.currentTimeMillis(), 60);
        assertFalse(session.isComplete());
    }

    @Test
    void getRemainingSeconds_returnsZeroWhenComplete() {
        long startTime = System.currentTimeMillis() - 15_000;
        var session = new PrayerSession(PLAYER_ID, MONUMENT, startTime, 10);

        assertEquals(0, session.getRemainingSeconds());
    }

    @Test
    void getRemainingSeconds_returnsPositiveValue() {
        var session = new PrayerSession(PLAYER_ID, MONUMENT, System.currentTimeMillis(), 60);
        // Should be close to 60 since we just started
        assertTrue(session.getRemainingSeconds() >= 58);
        assertTrue(session.getRemainingSeconds() <= 60);
    }

    @Test
    void setInterrupted_togglesState() {
        var session = new PrayerSession(PLAYER_ID, MONUMENT, System.currentTimeMillis(), 10);
        assertFalse(session.isInterrupted());

        session.setInterrupted(true);
        assertTrue(session.isInterrupted());

        session.setInterrupted(false);
        assertFalse(session.isInterrupted());
    }

    @Test
    void getElapsedMs_isPositive() {
        var session = new PrayerSession(PLAYER_ID, MONUMENT, System.currentTimeMillis() - 5000, 10);
        assertTrue(session.getElapsedMs() >= 4900); // Allow slight tolerance
    }
}
