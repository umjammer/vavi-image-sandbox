/*
 * SmillaEnlarger  -  resize, especially magnify bitmaps in high quality
 *
 * Copyright (C) 2009 Mischa Lusteck
 *
 * This program is free software;
 * you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation;
 * either version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, see <http://www.gnu.org/licenses/>.
 */

package vavix.awt.image.resample.enlarge.smilla;

import java.awt.image.BufferedImage;


/**
 * Enlarges a {@link BufferedImage} with the SmillaEnlarger algorithm.
 * <p>
 * port of ThColorEnlarger, ThColorEnlargerAlpha (EnlargerThread.cpp) of SmillaEnlarger 0.9.0.
 * <pre>
 * BufferedImage dst = new SmillaEnlarger().enlarge(src, 4);
 * </pre>
 * scale factors smaller than 1 shrink the image.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 */
public class SmillaEnlarger {

    /** "default" preset of the original application */
    public static final EnlargeParamInt DEFAULT = new EnlargeParamInt(80, 10, 20, 10, 0, 0);
    /** "sharp" preset of the original application */
    public static final EnlargeParamInt SHARP = new EnlargeParamInt(100, 0, 10, 19, 19, 0);
    /** "painted" preset of the original application */
    public static final EnlargeParamInt PAINTED = new EnlargeParamInt(100, 100, 10, 10, 18, 0);
    /** "sharp &amp; noisy" preset of the original application */
    public static final EnlargeParamInt SHARP_NOISY = new EnlargeParamInt(100, 24, 10, 0, 18, 69);

    private final EnlargeParameter param;

    /** uses {@link #DEFAULT} */
    public SmillaEnlarger() {
        this(DEFAULT);
    }

    /** @param param sharp, flat, dither, deNoise, preSharp, fractNoise: each 0 ~ 100 */
    public SmillaEnlarger(EnlargeParamInt param) {
        this.param = param.floatParam();
    }

    public BufferedImage enlarge(BufferedImage src, float scale) {
        return enlarge(src, scale, scale);
    }

    public BufferedImage enlarge(BufferedImage src, float scaleX, float scaleY) {
        if (scaleX <= 0 || scaleY <= 0) {
            throw new IllegalArgumentException("scale must be positive: " + scaleX + ", " + scaleY);
        }

        EnlargeFormat format = new EnlargeFormat();
        format.setSourceSize(src.getWidth(), src.getHeight());
        format.setScaleFact(scaleX, scaleY);

        int w = src.getWidth();
        int h = src.getHeight();
        int[] srcPixels = src.getRGB(0, 0, w, h, null, 0, w);
        int dw = format.clipW();
        int dh = format.clipH();
        int[] dstPixels = new int[dw * dh];

        boolean hasAlpha = src.getColorModel().hasAlpha();
        FractTab fractTab = param.fractNoise > 0 ? new FractTab(scaleX) : null;
        if (hasAlpha) {
            new AlphaEnlarger(format, param, srcPixels, w, dstPixels, dw, fractTab).run();
        } else {
            new ColorEnlarger(format, param, srcPixels, w, dstPixels, dw, fractTab).run();
        }

        BufferedImage dst = new BufferedImage(dw, dh, destinationType(src, hasAlpha));
        dst.setRGB(0, 0, dw, dh, dstPixels, 0, dw);
        return dst;
    }

    /** keeps the type of the source if possible (e.g. gray stays gray), indexed types are not kept */
    private static int destinationType(BufferedImage src, boolean hasAlpha) {
        return switch (src.getType()) {
            case BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_INT_BGR,
                 BufferedImage.TYPE_3BYTE_BGR, BufferedImage.TYPE_4BYTE_ABGR, BufferedImage.TYPE_BYTE_GRAY,
                 BufferedImage.TYPE_USHORT_GRAY -> src.getType();
            default -> hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        };
    }

    /** {@link Primitive} specific operations */
    private interface PixelOps<T extends Primitive<T>> {
        T fromRGB(int argb);
        int toRGB(T p);
        /** AddRandomNew, FractModify: p.c += w * maxW * p.c, maxW bounded by distance to 0 and 1 */
        void modify(T p, float w, float maxW0);
    }

    private static float modifyChannel(float c, float w, float maxW0) {
        float maxW = maxW0;
        if (c < maxW)
            maxW = c;
        if (1.0f - c < maxW)
            maxW = 1.0f - c;
        return c + w * maxW * c;
    }

    private static int toByte(float v) {
        int i = (int) (v * 255.0f + 0.5f);
        return i < 0 ? 0 : Math.min(i, 255);
    }

    private static final PixelOps<Point> RGB = new PixelOps<>() {
        @Override public Point fromRGB(int c) {
            return new Point(((c >> 16) & 255) * (1.0f / 255.0f),
                             ((c >> 8) & 255) * (1.0f / 255.0f),
                             (c & 255) * (1.0f / 255.0f));
        }
        @Override public int toRGB(Point p) {
            return 0xff00_0000 | (toByte(p.x) << 16) | (toByte(p.y) << 8) | toByte(p.z);
        }
        @Override public void modify(Point p, float w, float maxW0) {
            p.x = modifyChannel(p.x, w, maxW0);
            p.y = modifyChannel(p.y, w, maxW0);
            p.z = modifyChannel(p.z, w, maxW0);
        }
    };

    private static final PixelOps<Point4> ARGB = new PixelOps<>() {
        @Override public Point4 fromRGB(int c) {
            return new Point4(((c >> 16) & 255) * (1.0f / 255.0f),
                              ((c >> 8) & 255) * (1.0f / 255.0f),
                              (c & 255) * (1.0f / 255.0f),
                              ((c >>> 24) & 255) * (1.0f / 255.0f));
        }
        @Override public int toRGB(Point4 p) {
            return (toByte(p.w) << 24) | (toByte(p.x) << 16) | (toByte(p.y) << 8) | toByte(p.z);
        }
        @Override public void modify(Point4 p, float w, float maxW0) {
            p.x = modifyChannel(p.x, w, maxW0);
            p.y = modifyChannel(p.y, w, maxW0);
            p.z = modifyChannel(p.z, w, maxW0);
            p.w = modifyChannel(p.w, w, maxW0);
        }
    };

    /** ThColorEnlarger */
    private static class ColorEnlarger extends PixelEnlarger<Point> {
        ColorEnlarger(EnlargeFormat format, EnlargeParameter param, int[] src, int srcStride, int[] dst, int dstStride, FractTab fractTab) {
            super(Point.class, RGB, format, param, src, srcStride, dst, dstStride, fractTab);
        }
    }

    /** ThColorEnlargerAlpha */
    private static class AlphaEnlarger extends PixelEnlarger<Point4> {
        AlphaEnlarger(EnlargeFormat format, EnlargeParameter param, int[] src, int srcStride, int[] dst, int dstStride, FractTab fractTab) {
            super(Point4.class, ARGB, format, param, src, srcStride, dst, dstStride, fractTab);
        }
    }

    /** enlarger reading from / writing to int argb buffers */
    private static class PixelEnlarger<T extends Primitive<T>> extends BasicEnlarger<T> {

        private final PixelOps<T> ops;
        private final int[] src;
        private final int srcStride;
        private final int[] dst;
        private final int dstStride;

        PixelEnlarger(Class<T> clazz, PixelOps<T> ops, EnlargeFormat format, EnlargeParameter param,
                      int[] src, int srcStride, int[] dst, int dstStride, FractTab fractTab) {
            super(clazz, format, param);
            this.ops = ops;
            this.src = src;
            this.srcStride = srcStride;
            this.dst = dst;
            this.dstStride = dstStride;
            if (fractTab != null) {
                setFractTab(fractTab);
            }
        }

        @Override
        protected T readSrcPixel(int srcX, int srcY) {
            return ops.fromRGB(src[srcX + srcY * srcStride]);
        }

        @Override
        protected void writeDstPixel(T p, int dstCX, int dstCY) {
            dst[dstCX + dstCY * dstStride] = ops.toRGB(p);
        }

        /** ThColorEnlarger::Enlarge */
        void run() {
            if (onlyShrinking()) {
                shrinkClip();
                return;
            }

            for (int dstY = clipY0(); dstY < clipY1(); dstY += Constants.blockLen) {
                for (int dstX = clipX0(); dstX < clipX1(); dstX += Constants.blockLen) {
                    blockBegin(dstX, dstY);
                    readSrcBlock();

                    srcBlockReduceNoise();
                    srcBlockSharpen();
                    calcBaseWeights();

                    blockEnlargeSmooth();
                    maskBlockEnlargeSmooth();

                    enlargeBlockPart(dstMinBY(), dstMaxBY());
                    addRandomNew();
                    if (fractNoise() > 0.0)
                        fractModify();
                    currentDstBlock().clamp01();
                    writeDstBlock();
                }
            }
        }

        /** dither, bounded near 0 and 1 */
        private void addRandomNew() {
            BasicArray<T> dstBlock = currentDstBlock();
            for (int dstBY = dstMinBY(); dstBY < dstMaxBY(); dstBY++) {
                for (int dstBX = dstMinBX(); dstBX < dstMaxBX(); dstBX++) {
                    float w = (2.0f * randF() - 1.0f);
                    w *= randF();
                    T p = dstBlock.get(dstBX, dstBY);
                    ops.modify(p, w, 0.5f * dither());
                    dstBlock.set(dstBX, dstBY, p);
                }
            }
        }

        /** modulation by the plasma fractal */
        private void fractModify() {
            FractTab fractTab = myFractTab();
            if (fractTab == null || fractNoise() == 0.0)
                return;

            BasicArray<T> dstBlock = currentDstBlock();
            float fractW = 0.2f * fractNoise();
            for (int dstBY = dstMinBY(); dstBY < dstMaxBY(); dstBY++) {
                for (int dstBX = dstMinBX(); dstBX < dstMaxBX(); dstBX++) {
                    int dstX = dstBX + dstBlockEdgeX();
                    int dstY = dstBY + dstBlockEdgeY();
                    float w = 0.03f * fractTab.getT(dstX, dstY);
                    T p = dstBlock.get(dstBX, dstBY);
                    ops.modify(p, w, fractW);
                    dstBlock.set(dstBX, dstBY, p);
                }
            }
        }
    }
}
