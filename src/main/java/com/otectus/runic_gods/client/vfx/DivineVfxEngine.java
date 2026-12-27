package com.otectus.runic_gods.client.vfx;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.ParticleBudget;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.network.SemanticVfxPacket;
import com.otectus.runic_gods.particle.DomainMoteOptions;
import com.otectus.runic_gods.vfx.VfxAdmission;
import com.otectus.runic_gods.vfx.VfxChoreography;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxProfile;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Client-only native Minecraft VFX backend (NeoForge 1.21.1, no Lodestone dependency).
 * Renders essential outlines, shadows, ribbons, and sigils through a single batched
 * translucent POSITION_COLOR RenderType, and emits tinted domain motes plus vanilla accents.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class DivineVfxEngine {
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final RenderType OUTLINE_TYPE = VfxRenderTypes.TRANSLUCENT_QUAD;
    private static ClientLevel world;
    private static long emitted, vanillaEmitted, accepted, dropped;

    private DivineVfxEngine() {
    }

    @SubscribeEvent
    public static void registerDiagnostics(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("runic_vfx_stats").executes(context -> {
            var player = Minecraft.getInstance().player;
            long[] legacy = ParticleBudget.counters();
            long[] bursts = CosmeticParticleHandler.counters();
            if (player != null) player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "Runic VFX: descriptors=" + accepted + ", rejected=" + dropped + ", emitted=" + emitted
                            + ", active=" + ACTIVE.size() + ", vanilla accents=" + vanillaEmitted
                            + "; sprites admitted=" + legacy[0] + ", refused=" + legacy[1]
                            + "; bursts=" + bursts[0] + ", asked=" + bursts[1] + ", made=" + bursts[2]
                            + ", dashed markers=" + bursts[3] + "; busiest tick=" + legacy[2]), false);
            return 1;
        }));
    }

    public static void accept(SemanticVfxPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (world != mc.level) {
            reset();
            world = mc.level;
        }
        if (packet.event() == VfxEvent.CLEANUP) {
            cleanup(packet.ownerId());
            return;
        }
        if (packet.event() == VfxEvent.DEFEAT) cleanup(packet.ownerId());
        if (packet.event().endsTelegraph()) removeMatching(packet.ownerId(), VfxEvent.TELEGRAPH);
        if (mc.player.distanceToSqr(packet.origin()) > 96 * 96) {
            dropped++;
            return;
        }
        if (!packet.event().essential() && !cosmeticsAllowed(packet)) return;
        for (Active active : ACTIVE) {
            if (active.packet.ownerId() == packet.ownerId()) {
                if (packet.event() == VfxEvent.HAZARD && active.packet.event() == VfxEvent.HAZARD
                        && active.packet.ability().equals(packet.ability()) && active.packet.shape() == packet.shape()
                        && active.packet.origin().distanceToSqr(packet.origin()) < .0001
                        && active.packet.target().distanceToSqr(packet.target()) < .0001
                        && active.packet.radius() == packet.radius() && active.duration == packet.durationTicks()) {
                    active.age = 0;
                    accepted++;
                    return;
                }
            }
        }
        int victim = VfxAdmission.victim(ACTIVE, packet.ownerId(), packet.event());
        if (victim == VfxAdmission.REJECT) {
            dropped++;
            return;
        }
        if (victim >= 0) ACTIVE.remove(victim).clear();
        VfxProfile.Style style = VfxProfiles.resolve(packet.god(), packet.domain())
                .resolve(packet.ability(), packet.state(), packet.event());
        ACTIVE.add(new Active(packet, style));
        accepted++;
    }

    private static boolean cosmeticsAllowed(SemanticVfxPacket packet) {
        if (!ParticleBudget.allowCosmetic()) return false;
        if ((packet.event() == VfxEvent.IDLE || packet.event() == VfxEvent.MONUMENT)
                && !RunicGodsConfig.CLIENT.ambientEffectsEnabled.get()) return false;
        return packet.event() != VfxEvent.HAZARD || RunicGodsConfig.CLIENT.persistentArenaEffectsEnabled.get();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level) {
            reset();
            world = mc.level;
        }
        if (world == null || mc.player == null || mc.isPaused()) return;
        Iterator<Active> iterator = ACTIVE.iterator();
        while (iterator.hasNext()) {
            Active active = iterator.next();
            boolean ownerGone = active.packet.ownerId() >= 0 && active.age > 10
                    && world.getEntity(active.packet.ownerId()) == null && active.packet.event() != VfxEvent.DEFEAT;
            if (active.age >= active.duration || ownerGone || mc.player.distanceToSqr(active.packet.origin()) > 96 * 96) {
                active.clear();
                iterator.remove();
                continue;
            }
            active.moteParticles.removeIf(particle -> !particle.isAlive());
            active.vanillaParticles.removeIf(particle -> !particle.isAlive());
            active.tick(world);
            active.age++;
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var bufferSource = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = bufferSource.getBuffer(OUTLINE_TYPE);
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);

        for (Active active : ACTIVE) {
            boolean essential = active.packet.event().essential();
            int distance = RunicGodsConfig.CLIENT.vfxDistance.get();
            if (!essential && (!RunicGodsConfig.CLIENT.trailsEnabled.get() || !cosmeticsAllowed(active.packet)
                    || mc.player.distanceToSqr(active.packet.origin()) > distance * distance)) continue;
            pose.pushPose();
            Vec3 origin = active.packet.origin();
            pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
            float progress = Math.min(1f, (active.age + partial) / active.duration);
            int color = active.style.color();
            if (essential) {
                drawMesh(pose, consumer, active.outlineShadow, 0, 0x101622, .8f);
                int completed = active.packet.event() == VfxEvent.TELEGRAPH
                        ? (int) (active.outline.length * progress / 12) * 12 : 0;
                drawMesh(pose, consumer, active.outline, completed, color, .82f);
            } else {
                float fade = VfxChoreography.staged(active.packet.event())
                        ? Math.min(1f, (1f - progress) / .4f) : Math.min(1f, (1f - progress) * 1.4f);
                drawMesh(pose, consumer, active.ribbon, 0, active.style.accent(), .6f * fade);
                if (active.sigil.length > 0) {
                    boolean defeat = active.packet.event() == VfxEvent.DEFEAT;
                    boolean staged = VfxChoreography.staged(active.packet.event());
                    float scale = defeat ? Math.max(.15f, 1f - progress)
                            : .45f + .55f * Math.min(1f, progress * 3f);
                    if (staged) pose.translate(0, progress * (defeat ? 2 : .6), 0);
                    pose.scale(scale, 1, scale);
                    drawMesh(pose, consumer, active.sigil, 0, color, .55f * fade);
                    if (staged) {
                        pose.translate(0, .35 + progress * .25, 0);
                        pose.scale(.7f, 1, .7f);
                        drawMesh(pose, consumer, active.sigil, 0, active.style.accent(), .38f * fade);
                    }
                }
            }
            pose.popPose();
        }
        bufferSource.endBatch(OUTLINE_TYPE);
    }

    private static void drawMesh(PoseStack pose, VertexConsumer consumer, float[] mesh,
                                 int completed, int color, float alpha) {
        if (mesh.length == 0) return;
        Matrix4f matrix = pose.last().pose();
        int r = (color >>> 16) & 255;
        int g = (color >>> 8) & 255;
        int b = color & 255;
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        int curR = completed > 0 ? 235 : r;
        int curG = completed > 0 ? 240 : g;
        int curB = completed > 0 ? 255 : b;
        int curA = completed > 0 ? Math.round(0.9f * 255f) : a;
        for (int i = 0; i < mesh.length; i += 3) {
            if (i == completed && completed > 0) {
                curR = r;
                curG = g;
                curB = b;
                curA = a;
            }
            consumer.addVertex(matrix, mesh[i], mesh[i + 1], mesh[i + 2]).setColor(curR, curG, curB, curA);
        }
    }

    public static void cleanup(int ownerId) {
        cleanup(ownerId, false);
    }

    public static void ownerLeft(int ownerId) {
        cleanup(ownerId, true);
    }

    private static void cleanup(int ownerId, boolean keepDefeat) {
        ACTIVE.removeIf(active -> {
            if (active.packet.ownerId() != ownerId || keepDefeat && active.event() == VfxEvent.DEFEAT) return false;
            active.clear();
            return true;
        });
    }

    private static void removeMatching(int owner, VfxEvent event) {
        ACTIVE.removeIf(active -> {
            if (active.packet.ownerId() != owner || active.packet.event() != event) return false;
            active.clear();
            return true;
        });
    }

    public static void reset() {
        ACTIVE.forEach(Active::clear);
        ACTIVE.clear();
        ParticleBudget.clear();
        world = null;
        emitted = vanillaEmitted = accepted = dropped = 0;
        CosmeticParticleHandler.resetCounters();
    }

    public static long[] counters() {
        return new long[]{accepted, dropped, emitted, ACTIVE.size()};
    }

    public static long activeCount(VfxEvent event) {
        return ACTIVE.stream().filter(a -> a.event() == event).count();
    }

    public static long[] vanillaCounters() {
        return new long[]{vanillaEmitted, ACTIVE.stream().flatMap(a -> a.vanillaParticles.stream()).filter(Particle::isAlive).count()};
    }

    private static final class Active implements VfxAdmission.Entry {
        final SemanticVfxPacket packet;
        final VfxProfile.Style style;
        final List<Particle> moteParticles = new ArrayList<>();
        final List<Particle> vanillaParticles = new ArrayList<>();
        final float[] outline, outlineShadow, sigil, ribbon;
        final int duration;
        int age;

        @Override
        public int ownerId() {
            return packet.ownerId();
        }

        @Override
        public VfxEvent event() {
            return packet.event();
        }

        Active(SemanticVfxPacket packet, VfxProfile.Style style) {
            this.packet = packet;
            this.style = style;
            duration = packet.event().essential() ? packet.durationTicks() : Math.max(style.lifetime(), packet.durationTicks());
            outline = packet.event().essential() ? VfxMesh.outline(packet) : new float[0];
            outlineShadow = packet.event().essential() ? VfxMesh.outline(packet, .16, .055) : new float[0];
            sigil = VfxChoreography.sigil(packet.event()) && packet.shape() != VfxShape.LINE
                    ? VfxMesh.sigil(style.pattern(), packet.radius()) : new float[0];
            ribbon = (packet.event() == VfxEvent.ATTACK || packet.event() == VfxEvent.WEAPON)
                    && packet.shape() == VfxShape.LINE ? VfxMesh.ribbon(packet) : new float[0];
        }

        void tick(ClientLevel level) {
            Minecraft mc = Minecraft.getInstance();
            double distance = mc.player.distanceToSqr(packet.origin());
            int cullDistance = RunicGodsConfig.CLIENT.vfxDistance.get();
            if (!cosmeticsAllowed(packet) || distance > cullDistance * cullDistance) {
                clear();
                return;
            }
            boolean motesEnabled = RunicGodsConfig.CLIENT.lodestoneParticlesEnabled.get();
            boolean accents = RunicGodsConfig.CLIENT.trailsEnabled.get();
            if (!motesEnabled) {
                moteParticles.forEach(Particle::remove);
                moteParticles.clear();
            }
            if (!accents) {
                vanillaParticles.forEach(Particle::remove);
                vanillaParticles.clear();
            }
            if (!motesEnabled && !accents) return;
            int requested = VfxChoreography.emission(packet.event(), age, style.count());
            if (requested == 0) return;
            int scaled = ParticleBudget.scale(requested);
            if (distance > 48 * 48) scaled /= 4;
            else if (distance > 24 * 24) scaled /= 2;
            int vanillaShare = accents ? VanillaVfxAccents.count(packet.event(), age, scaled) : 0;
            int count = ParticleBudget.claim(level.getGameTime(), packet.ownerId(), motesEnabled ? scaled : vanillaShare);
            if (count <= 0) return;
            int vanillaCount = motesEnabled ? Math.min(vanillaShare, VanillaVfxAccents.count(packet.event(), age, count)) : count;
            for (int i = 0; i < vanillaCount; i++) {
                Particle particle = VanillaVfxAccents.spawn(packet, style, i, vanillaCount, age, duration - age);
                if (particle != null) {
                    vanillaParticles.add(particle);
                    vanillaEmitted++;
                    emitted++;
                }
            }
            count -= vanillaCount;
            int lifetime = Math.max(1, Math.min(style.lifetime(), duration - age));
            for (int i = 0; i < count; i++) {
                var mote = VfxChoreography.mote(packet, style.pattern(), i, count, age);
                Vec3 at = packet.origin().add(mote.offset());
                if (style.pattern() == VfxProfile.Pattern.FRACTURE && !packet.event().essential()
                        && RunicGodsConfig.CLIENT.distortionEnabled.get()) {
                    at = at.add(0, Math.sin(i * .7 + age * .08) * .12, 0);
                }
                Vec3 velocity = mote.velocity();
                int tint = (i & 1) == 0 ? style.color() : style.accent();
                Particle p = mc.particleEngine.createParticle(
                        new DomainMoteOptions(tint), at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
                if (p != null) {
                    p.setLifetime(lifetime);
                    moteParticles.add(p);
                }
                emitted++;
            }
        }

        void clear() {
            moteParticles.forEach(Particle::remove);
            moteParticles.clear();
            vanillaParticles.forEach(Particle::remove);
            vanillaParticles.clear();
        }
    }

    private static final class VfxRenderTypes extends RenderStateShard {
        static final RenderType TRANSLUCENT_QUAD = RenderType.create(
                "runic_gods_vfx_quad",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private VfxRenderTypes() {
            super("", () -> {}, () -> {});
        }
    }
}
