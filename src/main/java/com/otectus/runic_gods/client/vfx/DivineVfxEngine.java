package com.otectus.runic_gods.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.ParticleBudget;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.network.SemanticVfxPacket;
import com.otectus.runic_gods.vfx.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import team.lodestar.lodestone.registry.client.LodestoneRenderTypeRegistry;
import team.lodestar.lodestone.registry.common.particle.LodestoneParticleRegistry;
import team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder;
import team.lodestar.lodestone.systems.particle.data.GenericParticleData;
import team.lodestar.lodestone.systems.particle.data.color.ColorParticleData;
import team.lodestar.lodestone.systems.particle.render_types.LodestoneWorldParticleRenderType;
import team.lodestar.lodestone.systems.particle.world.LodestoneWorldParticle;
import team.lodestar.lodestone.systems.rendering.VFXBuilders;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Client-only Lodestone and vanilla backend. Geometry is cached on receipt; expansion happens at 20 Hz.
 * Essential outlines have a separate admission budget and do not depend on particle settings.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class DivineVfxEngine {
    private static final List<Active> ACTIVE = new ArrayList<>();
    private record MaterialKey(VfxProfile.Style style, boolean immediate) {}
    private static final Map<MaterialKey, Material> MATERIALS = new HashMap<>();
    private static VFXBuilders.WorldVFXBuilder outlineBuilder;
    private static ClientLevel world;
    private static long emitted, vanillaEmitted, accepted, dropped;

    private DivineVfxEngine() {}

    @SubscribeEvent
    public static void registerDiagnostics(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("runic_vfx_stats").executes(context -> {
            var player = Minecraft.getInstance().player;
            long[] legacy = ParticleBudget.counters();
            long[] bursts = CosmeticParticleHandler.counters();
            if (player != null) player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "Runic VFX: descriptors=" + accepted + ", rejected=" + dropped + ", emitted=" + emitted
                            + ", active=" + ACTIVE.size() + ", cached styles=" + MATERIALS.size()
                            + ", vanilla accents=" + vanillaEmitted
                            + "; sprites admitted=" + legacy[0] + ", refused=" + legacy[1]
                            + "; bursts=" + bursts[0] + ", asked=" + bursts[1] + ", made=" + bursts[2]
                            + ", dashed markers=" + bursts[3] + "; busiest tick=" + legacy[2]), false);
            return 1;
        }));
    }

    public static void accept(SemanticVfxPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (world != mc.level) { reset(); world = mc.level; }
        if (packet.event() == VfxEvent.CLEANUP) { cleanup(packet.ownerId()); return; }
        if (packet.event() == VfxEvent.DEFEAT) cleanup(packet.ownerId());
        // Lifecycle is authoritative even when decoration is off or the replacement is over budget.
        if (packet.event().endsTelegraph()) removeMatching(packet.ownerId(), VfxEvent.TELEGRAPH);
        if (mc.player.distanceToSqr(packet.origin()) > 96 * 96) { dropped++; return; }
        if (!packet.event().essential() && !cosmeticsAllowed(packet)) return;
        for (Active active : ACTIVE) {
            if (active.packet.ownerId() == packet.ownerId()) {
                // Repeated hazard refreshes share one cached boundary instead of stacking copies.
                if (packet.event() == VfxEvent.HAZARD && active.packet.event() == VfxEvent.HAZARD
                        && active.packet.ability().equals(packet.ability()) && active.packet.shape() == packet.shape()
                        && active.packet.origin().distanceToSqr(packet.origin()) < .0001
                        && active.packet.target().distanceToSqr(packet.target()) < .0001
                        && active.packet.radius() == packet.radius() && active.duration == packet.durationTicks()) {
                    active.age = 0; accepted++; return;
                }
            }
        }
        int victim = VfxAdmission.victim(ACTIVE, packet.ownerId(), packet.event());
        if (victim == VfxAdmission.REJECT) { dropped++; return; }
        if (victim >= 0) ACTIVE.remove(victim).clear();
        VfxProfile.Style style = VfxProfiles.resolve(packet.god(), packet.domain()).resolve(packet.ability(), packet.state(), packet.event());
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
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level) { reset(); world = mc.level; }
        if (world == null || mc.player == null || mc.isPaused()) return;
        Iterator<Active> iterator = ACTIVE.iterator();
        while (iterator.hasNext()) {
            Active active = iterator.next();
            boolean ownerGone = active.packet.ownerId() >= 0 && active.age > 10
                    && world.getEntity(active.packet.ownerId()) == null && active.packet.event() != VfxEvent.DEFEAT;
            if (active.age >= active.duration || ownerGone || mc.player.distanceToSqr(active.packet.origin()) > 96 * 96) {
                active.clear(); iterator.remove(); continue;
            }
            active.particles.removeIf(particle -> !particle.isAlive());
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
        // Cached type, shader and vertex supplier; only acquire the current shared buffer each frame.
        if (outlineBuilder == null) outlineBuilder = new VFXBuilders.WorldVFXBuilder()
                .replaceBufferSource(mc.renderBuffers().bufferSource())
                .setRenderType(LodestoneRenderTypeRegistry.TRANSPARENT_SOLID).setLight(15728880);
        outlineBuilder.setVertexConsumer(mc.renderBuffers().bufferSource().getBuffer(LodestoneRenderTypeRegistry.TRANSPARENT_SOLID));
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        for (Active active : ACTIVE) {
            boolean essential = active.packet.event().essential();
            int distance = RunicGodsConfig.CLIENT.vfxDistance.get();
            if (!essential && (!RunicGodsConfig.CLIENT.trailsEnabled.get() || !cosmeticsAllowed(active.packet)
                    || mc.player.distanceToSqr(active.packet.origin()) > distance * distance)) continue;
            pose.pushPose();
            Vec3 origin = active.packet.origin();
            pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
            float progress = Math.min(1, (active.age + event.getPartialTick()) / active.duration);
            int color = active.style.color();
            if (essential) {
                // Dark backing keeps a pale outline readable on snow; the centreline never moves.
                drawMesh(pose, active.outlineShadow, 0, 0x101622, .8f);
                int completed = active.packet.event() == VfxEvent.TELEGRAPH
                        ? (int) (active.outline.length * progress / 12) * 12 : 0;
                // A live hazard is steady. Filling it again would imply a second, nonexistent wind-up.
                drawMesh(pose, active.outline, completed, color, .82f);
            } else {
                // Keep the transition legible through the avatar's 20-tick death, then fade its coda.
                // This changes stroke opacity only: no screen flash or filled area.
                float fade = VfxChoreography.staged(active.packet.event())
                        ? Math.min(1, (1 - progress) / .4f) : Math.min(1, (1 - progress) * 1.4f);
                drawMesh(pose, active.ribbon, 0, active.style.accent(), .6f * fade);
                if (active.sigil.length > 0) {
                    boolean defeat = active.packet.event() == VfxEvent.DEFEAT;
                    boolean staged = VfxChoreography.staged(active.packet.event());
                    float scale = defeat ? Math.max(.15f, 1 - progress)
                            : .45f + .55f * Math.min(1, progress * 3);
                    if (staged) pose.translate(0, progress * (defeat ? 2 : .6), 0);
                    pose.scale(scale, 1, scale);
                    drawMesh(pose, active.sigil, 0, color, .55f * fade);
                    if (staged) {
                        pose.translate(0, .35 + progress * .25, 0);
                        pose.scale(.7f, 1, .7f);
                        drawMesh(pose, active.sigil, 0, active.style.accent(), .38f * fade);
                    }
                }
            }
            pose.popPose();
        }
        // One shared draw submission for all active boundaries, independent of particle count.
        mc.renderBuffers().bufferSource().endBatch(LodestoneRenderTypeRegistry.TRANSPARENT_SOLID);
    }

    private static void drawMesh(PoseStack pose, float[] mesh, int completed, int color, float alpha) {
        if (mesh.length == 0) return;
        var actor = outlineBuilder.getSupplier();
        var consumer = outlineBuilder.getVertexConsumer();
        var matrix = pose.last().pose();
        // Progress advances along the outline, steadily whitening it without flashing.
        // Lodestone's setColor takes 0..255 RGB, unlike ColorParticleData's 0..1 floats.
        // Normalizing twice made every semantic outline almost black.
        outlineBuilder.setColor((color >>> 16) & 255, (color >>> 8) & 255, color & 255, alpha);
        if (completed > 0) outlineBuilder.setColor(235, 240, 255, .9f);
        for (int i = 0; i < mesh.length; i += 3) {
            if (i == completed && completed > 0) outlineBuilder.setColor((color >>> 16) & 255,
                    (color >>> 8) & 255, color & 255, alpha);
            actor.placeVertex(consumer, matrix, outlineBuilder, mesh[i], mesh[i + 1], mesh[i + 2], 0, 0);
        }
    }

    public static void cleanup(int ownerId) {
        cleanup(ownerId, false);
    }

    /** A received defeat event owns its own short coda after the entity's 20-tick death animation. */
    public static void ownerLeft(int ownerId) {
        cleanup(ownerId, true);
    }

    private static void cleanup(int ownerId, boolean keepDefeat) {
        ACTIVE.removeIf(active -> {
            if (active.packet.ownerId() != ownerId || keepDefeat && active.event() == VfxEvent.DEFEAT) return false;
            active.clear(); return true;
        });
    }

    private static void removeMatching(int owner, VfxEvent event) {
        ACTIVE.removeIf(active -> { if (active.packet.ownerId() != owner || active.packet.event() != event) return false; active.clear(); return true; });
    }

    public static void reset() {
        ACTIVE.forEach(Active::clear); ACTIVE.clear(); MATERIALS.clear(); ParticleBudget.clear();
        outlineBuilder = null; world = null; emitted = vanillaEmitted = accepted = dropped = 0;
        CosmeticParticleHandler.resetCounters();
    }

    /** Read-only counters for reproducible encounter measurements, not frame-time claims. */
    public static long[] counters() { return new long[]{accepted, dropped, emitted, ACTIVE.size()}; }

    /** Acceptance-harness observation; does not mutate or extend an effect. */
    public static long activeCount(VfxEvent event) { return ACTIVE.stream().filter(a -> a.event() == event).count(); }

    /** {vanilla accents created, currently living accents}; shares reset/lifecycle with semantic effects. */
    public static long[] vanillaCounters() {
        return new long[]{vanillaEmitted, ACTIVE.stream().flatMap(a -> a.vanillaParticles.stream()).filter(Particle::isAlive).count()};
    }

    private static final class Material {
        final ColorParticleData colors;
        final GenericParticleData scale, opacity;
        Material(VfxProfile.Style style, boolean immediate) {
            int color = style.color(), accent = style.accent();
            colors = ColorParticleData.create(((color >>> 16) & 255) / 255f, ((color >>> 8) & 255) / 255f, (color & 255) / 255f,
                    ((accent >>> 16) & 255) / 255f, ((accent >>> 8) & 255) / 255f, (accent & 255) / 255f).build();
            scale = GenericParticleData.create(style.scale() * .5f, style.scale(), 0).build();
            opacity = GenericParticleData.create(immediate ? style.opacity() : 0, style.opacity(), 0).build();
        }
    }

    private static final class Active implements VfxAdmission.Entry {
        final SemanticVfxPacket packet;
        final VfxProfile.Style style;
        final List<LodestoneWorldParticle> particles = new ArrayList<>();
        final List<Particle> vanillaParticles = new ArrayList<>();
        final float[] outline, outlineShadow, sigil, ribbon;
        final WorldParticleBuilder particleBuilder;
        final int duration;
        int age;

        @Override public int ownerId() { return packet.ownerId(); }
        @Override public VfxEvent event() { return packet.event(); }

        Active(SemanticVfxPacket packet, VfxProfile.Style style) {
            this.packet = packet; this.style = style;
            duration = packet.event().essential() ? packet.durationTicks() : Math.max(style.lifetime(), packet.durationTicks());
            outline = packet.event().essential() ? VfxMesh.outline(packet) : new float[0];
            outlineShadow = packet.event().essential() ? VfxMesh.outline(packet, .16, .055) : new float[0];
            sigil = VfxChoreography.sigil(packet.event()) && packet.shape() != VfxShape.LINE
                    ? VfxMesh.sigil(style.pattern(), packet.radius()) : new float[0];
            ribbon = (packet.event() == VfxEvent.ATTACK || packet.event() == VfxEvent.WEAPON)
                    && packet.shape() == VfxShape.LINE ? VfxMesh.ribbon(packet) : new float[0];
            MaterialKey key = new MaterialKey(style, packet.event() == VfxEvent.IMPACT
                    || packet.event() == VfxEvent.ATTACK || packet.event() == VfxEvent.WEAPON);
            Material material = MATERIALS.get(key);
            if (material == null) {
                material = new Material(style, key.immediate());
                if (MATERIALS.size() < 512) MATERIALS.put(key, material);
            }
            var type = switch (style.pattern()) {
                case CONSTRUCTION, WAR, CLOCK -> LodestoneParticleRegistry.SPARK_PARTICLE;
                case SOUL -> LodestoneParticleRegistry.SMOKE_PARTICLE;
                case GRID, ARCANE -> LodestoneParticleRegistry.STAR_PARTICLE;
                case LIFE, FRACTURE -> LodestoneParticleRegistry.WISP_PARTICLE;
            };
            particleBuilder = WorldParticleBuilder.create(type)
                    .setColorData(material.colors).setScaleData(material.scale).setTransparencyData(material.opacity)
                    // Lodestone's sprites encode the soft edge in luminance, with opaque black corners.
                    .setLifetime(Math.min(style.lifetime(), duration)).setRenderType(LodestoneWorldParticleRenderType.LUMITRANSPARENT)
                    .setNaturalLighting().enableCull().disableForcedSpawn().enableNoClip()
                    .addSpawnActor(particles::add);
        }

        void tick(ClientLevel level) {
            Minecraft mc = Minecraft.getInstance();
            double distance = mc.player.distanceToSqr(packet.origin());
            int cullDistance = RunicGodsConfig.CLIENT.vfxDistance.get();
            if (!cosmeticsAllowed(packet) || distance > cullDistance * cullDistance) {
                clear(); return;
            }
            boolean lodestone = RunicGodsConfig.CLIENT.lodestoneParticlesEnabled.get();
            boolean accents = RunicGodsConfig.CLIENT.trailsEnabled.get();
            if (!lodestone) { particles.forEach(LodestoneWorldParticle::remove); particles.clear(); }
            if (!accents) { vanillaParticles.forEach(Particle::remove); vanillaParticles.clear(); }
            if (!lodestone && !accents) return;
            int requested = VfxChoreography.emission(packet.event(), age, style.count());
            if (requested == 0) return;
            int scaled = ParticleBudget.scale(requested);
            if (distance > 48 * 48) scaled /= 4; else if (distance > 24 * 24) scaled /= 2;
            int vanillaShare = accents ? VanillaVfxAccents.count(packet.event(), age, scaled) : 0;
            // One claim for BOTH backends. Disabling Lodestone keeps only the small vanilla share.
            int count = ParticleBudget.claim(level.getGameTime(), packet.ownerId(), lodestone ? scaled : vanillaShare);
            if (count <= 0) return;
            int vanillaCount = lodestone ? Math.min(vanillaShare, VanillaVfxAccents.count(packet.event(), age, count)) : count;
            for (int i = 0; i < vanillaCount; i++) {
                Particle particle = VanillaVfxAccents.spawn(packet, style, i, vanillaCount, age, duration - age);
                if (particle != null) { vanillaParticles.add(particle); vanillaEmitted++; emitted++; }
            }
            count -= vanillaCount;
            particleBuilder.setLifetime(Math.max(1, Math.min(style.lifetime(), duration - age)));
            for (int i = 0; i < count; i++) {
                var mote = VfxChoreography.mote(packet, style.pattern(), i, count, age);
                Vec3 at = packet.origin().add(mote.offset());
                if (style.pattern() == VfxProfile.Pattern.FRACTURE && !packet.event().essential()
                        && RunicGodsConfig.CLIENT.distortionEnabled.get()) {
                    at = at.add(0, Math.sin(i * .7 + age * .08) * .12, 0);
                }
                Vec3 velocity = mote.velocity();
                particleBuilder.setMotion(velocity.x, velocity.y, velocity.z).spawn(level, at.x, at.y, at.z);
                emitted++;
            }
        }

        void clear() {
            particles.forEach(LodestoneWorldParticle::remove); particles.clear();
            vanillaParticles.forEach(Particle::remove); vanillaParticles.clear();
        }
    }
}
