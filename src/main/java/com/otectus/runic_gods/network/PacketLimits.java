package com.otectus.runic_gods.network;

import io.netty.handler.codec.DecoderException;

/**
 * The bounds every decode on this channel is held to.
 *
 * An unbounded {@code readUtf()} or a length prefix read straight into an
 * allocation lets one malformed packet size the buffer, so each string carries
 * the same limit on the way out as on the way back in, and every count is
 * checked before it is looped over.
 */
final class PacketLimits {

    /** A namespaced id: {@code ResourceLocation} itself never exceeds this. */
    static final int ID = 256;

    /** A domain key such as {@code arcana}. */
    static final int DOMAIN = 64;

    /** A display name or an accessory bone name. */
    static final int NAME = 128;

    /** God definitions in one render-data sync; the pantheon ships eight. */
    static final int GODS = 512;

    /** Accessory bones on one god; the shared rig contract defines five. */
    static final int ACCESSORIES = 32;

    private PacketLimits() {
    }

    /** Validates a decoded count before anything is allocated or looped on it. */
    static int count(int value, int max, String what) {
        if (value < 0 || value > max) {
            throw new DecoderException("Refusing " + what + " count " + value + " (max " + max + ")");
        }
        return value;
    }

    static float finite(float value, float min, float max, String what) {
        if (!Float.isFinite(value) || value < min || value > max) {
            throw new DecoderException("Refusing " + what + ": " + value);
        }
        return value;
    }
}
