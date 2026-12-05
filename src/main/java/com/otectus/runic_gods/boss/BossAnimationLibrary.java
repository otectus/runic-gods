package com.otectus.runic_gods.boss;

import com.otectus.runic_gods.boss.ai.CombatStyle;
import software.bernie.geckolib.core.animation.RawAnimation;

import java.util.EnumMap;
import java.util.Map;

/** Immutable shared clip descriptors. No client classes or per-frame RawAnimation allocation. */
public final class BossAnimationLibrary {
    public static final RawAnimation IDLE = loop("idle");
    public static final RawAnimation WALK = loop("walk");
    public static final RawAnimation CAST = hold("attack_cast");
    public static final RawAnimation SHIELD = hold("shield_activate");
    public static final RawAnimation LEAP = hold("leap");
    public static final RawAnimation MELEE = play("attack_melee");
    public static final RawAnimation HURT = play("hit_react");
    public static final RawAnimation SPAWN = hold("spawn_emerge");
    public static final RawAnimation DEATH = hold("death");
    public static final RawAnimation LOOK = RawAnimation.begin().thenPlay("animation.god_boss.idle_look_around")
            .thenLoop("animation.god_boss.idle");
    public static final RawAnimation FLOURISH = RawAnimation.begin().thenPlay("animation.god_boss.idle_flourish")
            .thenLoop("animation.god_boss.idle");
    private static final Map<CombatStyle, RawAnimation[]> COMBOS = new EnumMap<>(CombatStyle.class);

    static {
        for (CombatStyle style : CombatStyle.values()) {
            RawAnimation[] clips = new RawAnimation[style.getComboLength()];
            for (int i = 0; i < clips.length; i++) clips[i] = RawAnimation.begin().thenPlay(style.getAnimation(i));
            COMBOS.put(style, clips);
        }
    }

    private BossAnimationLibrary() { }
    private static RawAnimation loop(String clip) { return RawAnimation.begin().thenLoop("animation.god_boss." + clip); }
    private static RawAnimation play(String clip) { return RawAnimation.begin().thenPlay("animation.god_boss." + clip); }
    private static RawAnimation hold(String clip) { return RawAnimation.begin().thenPlayAndHold("animation.god_boss." + clip); }
    public static RawAnimation combo(CombatStyle style, int index) {
        RawAnimation[] clips = COMBOS.get(style);
        return clips[Math.floorMod(index, clips.length)];
    }
}
