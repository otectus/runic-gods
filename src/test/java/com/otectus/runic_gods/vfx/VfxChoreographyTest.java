package com.otectus.runic_gods.vfx;

import com.google.gson.JsonParser;
import com.otectus.runic_gods.network.SemanticVfxPacket;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

class VfxChoreographyTest {
    private static SemanticVfxPacket packet(VfxEvent event, VfxShape shape, Vec3 end) {
        return new SemanticVfxPacket(1, "runic_gods:aurex", "creation", "weapon", "ACTIVE",
                event, shape, Vec3.ZERO, end, 3, 40, 721L, true);
    }

    @Test void transitionBeatsShareExactlyOneAuthoredBudget() {
        for (VfxEvent event : new VfxEvent[]{VfxEvent.PHASE, VfxEvent.ENRAGE, VfxEvent.DEFEAT}) {
            for (int count = 0; count <= 64; count++) {
                int total = 0;
                for (int tick = 0; tick < 100; tick++) total += VfxChoreography.emission(event, tick, count);
                assertEquals(count, total, event + " count " + count);
            }
        }
        assertEquals(0, VfxChoreography.emission(VfxEvent.IMPACT, 8, 20));
        assertEquals(8, VfxChoreography.emission(VfxEvent.TELEGRAPH, 8, 8));
    }

    @Test void everyPatternKeepsEssentialMotesOnTheAuthoritativePerimeter() {
        for (VfxProfile.Pattern pattern : VfxProfile.Pattern.values()) {
            for (VfxEvent event : new VfxEvent[]{VfxEvent.TELEGRAPH, VfxEvent.HAZARD}) {
                for (int i = 0; i < 16; i++) {
                    var mote = VfxChoreography.mote(packet(event, VfxShape.RING, Vec3.ZERO), pattern, i, 16, 8);
                    assertEquals(9, mote.offset().x * mote.offset().x + mote.offset().z * mote.offset().z, .00001);
                    assertEquals(Vec3.ZERO, mote.velocity());
                }
            }
        }
    }

    @Test void lineMotesFollowTheWholeThreeDimensionalPathImmediately() {
        Vec3 end = new Vec3(8, 4, 0);
        for (VfxProfile.Pattern pattern : VfxProfile.Pattern.values()) {
            var packet = packet(VfxEvent.WEAPON, VfxShape.LINE, end);
            var first = VfxChoreography.mote(packet, pattern, 0, 16, 0);
            var last = VfxChoreography.mote(packet, pattern, 15, 16, 0);
            assertTrue(first.offset().x < 1);
            assertTrue(last.offset().x > 7);
            assertEquals(last.offset().x / 2 + .08, last.offset().y, .00001);
        }
    }

    @Test void allPatternsAreFiniteBoundedAndDeterministicAtEveryBeat() {
        for (VfxProfile.Pattern pattern : VfxProfile.Pattern.values()) {
            for (VfxEvent event : VfxEvent.values()) {
                for (VfxShape shape : VfxShape.values()) {
                    for (int tick : new int[]{0, 8, 16}) for (int i = 0; i < 32; i++) {
                        var packet = packet(event, shape, new Vec3(0, 10, 0));
                        var mote = VfxChoreography.mote(packet, pattern, i, 32, tick);
                        assertEquals(mote, VfxChoreography.mote(packet, pattern, i, 32, tick));
                        assertTrue(Double.isFinite(mote.offset().lengthSqr()) && mote.offset().lengthSqr() < 144);
                        assertTrue(mote.velocity().lengthSqr() < .04);
                    }
                }
            }
        }
    }

    @Test void importantCombatCuesReplaceAmbientDecorationWithoutEvictingDanger() {
        record Entry(int ownerId, VfxEvent event) implements VfxAdmission.Entry {}
        var entries = new ArrayList<Entry>();
        entries.add(new Entry(1, VfxEvent.TELEGRAPH));
        for (int i = 0; i < 8; i++) entries.add(new Entry(1, VfxEvent.IDLE));
        assertEquals(1, VfxAdmission.victim(entries, 1, VfxEvent.DEFEAT));
        for (int i = 1; i < entries.size(); i++) entries.set(i, new Entry(1, VfxEvent.ENRAGE));
        assertEquals(VfxAdmission.REJECT, VfxAdmission.victim(entries, 1, VfxEvent.WEAPON));
        assertEquals(VfxAdmission.REJECT, VfxAdmission.victim(entries, 1, VfxEvent.IDLE));
    }

    @Test void legacyWeaponResourceSelectorsStillApplyButSpecificCuesWin() {
        var profile = VfxProfile.parse(JsonParser.parseString("""
                {"overrides":{"ability:weapon":{"particle_count":3},
                "ability:weapon/event:impact":{"particle_count":5},
                "ability:weapon/chrono_rapier":{"particle_count":7}}}
                """).getAsJsonObject());
        assertEquals(3, profile.resolve("weapon/custom", "ACTIVE", VfxEvent.WEAPON).count());
        assertEquals(5, profile.resolve("weapon/custom", "ACTIVE", VfxEvent.IMPACT).count());
        assertEquals(7, profile.resolve("weapon/chrono_rapier", "ACTIVE", VfxEvent.IMPACT).count());
    }
}
