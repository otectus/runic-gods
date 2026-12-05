package com.otectus.runic_gods.client.vfx;

import com.otectus.runic_gods.network.SemanticVfxPacket;
import com.otectus.runic_gods.vfx.*;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.*;

class VfxMeshTest {
    private static SemanticVfxPacket packet(VfxShape shape, Vec3 end) {
        return new SemanticVfxPacket(1, "runic_gods:chronyx", "time", "test", "TELEGRAPH",
                VfxEvent.TELEGRAPH, shape, Vec3.ZERO, end, 4, 40, 123L, true);
    }

    @Test void contrastBackingKeepsEveryBoundaryCentreline() {
        for (VfxShape shape : VfxShape.values()) {
            var packet = packet(shape, new Vec3(8, 2, 3));
            float[] line = VfxMesh.outline(packet), shadow = VfxMesh.outline(packet, .16, .055);
            assertEquals(line.length, shadow.length);
            for (int q = 0; q < line.length; q += 12) for (int end = 0; end < 2; end++) {
                int a = q + end * 3, b = q + (3 - end) * 3;
                assertEquals(line[a] + line[b], shadow[a] + shadow[b], .00001);
                assertEquals(line[a + 2] + line[b + 2], shadow[a + 2] + shadow[b + 2], .00001);
                assertEquals(.01, line[a + 1] - shadow[a + 1], .00001);
            }
        }
    }

    @Test void allEightSignaturesAreDistinctUnfilledAndBounded() {
        var hashes = new HashSet<Integer>();
        for (var pattern : VfxProfile.Pattern.values()) {
            float[] mesh = VfxMesh.sigil(pattern, 64);
            assertEquals(0, mesh.length % 12);
            assertTrue(mesh.length > 0 && mesh.length <= 1024);
            hashes.add(Arrays.hashCode(mesh));
            for (float point : mesh) assertTrue(Float.isFinite(point) && Math.abs(point) < 5.1);
        }
        assertEquals(8, hashes.size());
    }

    @Test void ribbonsReachActualEndpointsIncludingVerticalAndZeroLengthPaths() {
        for (Vec3 end : new Vec3[]{new Vec3(10, 3, -8), new Vec3(0, 8, 0)}) {
            float[] mesh = VfxMesh.ribbon(packet(VfxShape.LINE, end));
            assertEquals(24, mesh.length);
            assertEquals(end.x, mesh[6], .00001);
            assertEquals(end.y + .065, mesh[7], .00001);
            assertEquals(end.z, mesh[8], .00001);
            for (float point : mesh) assertTrue(Float.isFinite(point));
        }
        assertEquals(0, VfxMesh.ribbon(packet(VfxShape.LINE, Vec3.ZERO)).length);
    }
}
