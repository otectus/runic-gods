package com.otectus.runic_gods.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Divisor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Vanilla's nine-slice tiling, drawn as one batch.
 *
 * <p>{@link GuiGraphics#blitNineSliced} tiles a panel's edges and middle with
 * {@code blitRepeating}, and every tile is its own immediate draw that also
 * allocates a vector per corner: the codex's cover and two pages came to some
 * eight hundred draws a frame. This lays out exactly the same tiles - the same
 * {@link Divisor} slices, sampled from the middle of the source, in a 256×256
 * texture - into one buffer and draws it once, transforming corners through a
 * reused vector on the render thread.
 */
@OnlyIn(Dist.CLIENT)
final class BatchedBlit {

    private static final float TEXTURE_SIZE = 256f;
    private static final Vector4f CORNER = new Vector4f();

    private final BufferBuilder builder;
    private final Matrix4f matrix;

    private BatchedBlit(GuiGraphics graphics, ResourceLocation texture) {
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        this.matrix = graphics.pose().last().pose();
        this.builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
    }

    static BatchedBlit begin(GuiGraphics graphics, ResourceLocation texture) {
        return new BatchedBlit(graphics, texture);
    }

    /** As {@code GuiGraphics.blitNineSliced(texture, x, y, width, height, slice, uWidth, vHeight, u, v)}. */
    void nineSliced(int x, int y, int width, int height, int slice, int uWidth, int vHeight, int u, int v) {
        int left = Math.min(slice, width / 2);
        int right = Math.min(slice, width / 2);
        int top = Math.min(slice, height / 2);
        int bottom = Math.min(slice, height / 2);
        if (width == uWidth && height == vHeight) {
            blit(x, y, u, v, width, height);
        } else if (height == vHeight) {
            blit(x, y, u, v, left, height);
            repeating(x + left, y, width - right - left, height, u + left, v, uWidth - right - left, vHeight);
            blit(x + width - right, y, u + uWidth - right, v, right, height);
        } else if (width == uWidth) {
            blit(x, y, u, v, width, top);
            repeating(x, y + top, width, height - bottom - top, u, v + top, uWidth, vHeight - bottom - top);
            blit(x, y + height - bottom, u, v + vHeight - bottom, width, bottom);
        } else {
            blit(x, y, u, v, left, top);
            repeating(x + left, y, width - right - left, top, u + left, v, uWidth - right - left, top);
            blit(x + width - right, y, u + uWidth - right, v, right, top);
            blit(x, y + height - bottom, u, v + vHeight - bottom, left, bottom);
            repeating(x + left, y + height - bottom, width - right - left, bottom, u + left, v + vHeight - bottom,
                    uWidth - right - left, bottom);
            blit(x + width - right, y + height - bottom, u + uWidth - right, v + vHeight - bottom, right, bottom);
            repeating(x, y + top, left, height - bottom - top, u, v + top, left, vHeight - bottom - top);
            repeating(x + left, y + top, width - right - left, height - bottom - top, u + left, v + top,
                    uWidth - right - left, vHeight - bottom - top);
            repeating(x + width - right, y + top, left, height - bottom - top, u + uWidth - right, v + top, right,
                    vHeight - bottom - top);
        }
    }

    /** As {@code GuiGraphics.blitRepeating}: equal slices, each taken from the middle of the source. */
    private void repeating(int x, int y, int width, int height, int u, int v, int sourceWidth, int sourceHeight) {
        int column = x;
        for (Divisor across = slices(width, sourceWidth); across.hasNext(); ) {
            int sliceWidth = across.nextInt();
            int uInset = (sourceWidth - sliceWidth) / 2;
            int row = y;
            for (Divisor down = slices(height, sourceHeight); down.hasNext(); ) {
                int sliceHeight = down.nextInt();
                int vInset = (sourceHeight - sliceHeight) / 2;
                blit(column, row, u + uInset, v + vInset, sliceWidth, sliceHeight);
                row += sliceHeight;
            }
            column += sliceWidth;
        }
    }

    private static Divisor slices(int target, int total) {
        return new Divisor(target, Mth.positiveCeilDiv(target, total));
    }

    private void blit(int x, int y, int u, int v, int width, int height) {
        float u0 = u / TEXTURE_SIZE, u1 = (u + width) / TEXTURE_SIZE;
        float v0 = v / TEXTURE_SIZE, v1 = (v + height) / TEXTURE_SIZE;
        corner(x, y, u0, v0);
        corner(x, y + height, u0, v1);
        corner(x + width, y + height, u1, v1);
        corner(x + width, y, u1, v0);
    }

    private void corner(float x, float y, float u, float v) {
        matrix.transform(CORNER.set(x, y, 0f, 1f));
        builder.addVertex(CORNER.x(), CORNER.y(), CORNER.z()).setUv(u, v);
    }

    void end() {
        var mesh = builder.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}
