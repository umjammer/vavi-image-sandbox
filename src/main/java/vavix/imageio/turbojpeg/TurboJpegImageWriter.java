/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.imageio.turbojpeg;

import java.awt.Rectangle;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.ComponentColorModel;
import java.awt.image.ComponentSampleModel;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.awt.image.DirectColorModel;
import java.awt.image.RenderedImage;
import java.awt.image.SampleModel;
import java.awt.image.SinglePixelPackedSampleModel;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.nio.ByteOrder;
import java.util.Arrays;
import javax.imageio.IIOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.spi.ImageWriterSpi;
import javax.imageio.stream.ImageOutputStream;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;

import static vavix.imageio.turbojpeg.TurboJpeg.*;


/**
 * JPEG image writer backed by libjpeg-turbo (SIMD) through JNA.
 * <p>
 * Pixels of the common {@link BufferedImage} types (3BYTE_BGR, 4BYTE_ABGR, INT_RGB, INT_ARGB, INT_BGR,
 * BYTE_GRAY and their sub-images) are passed to libjpeg-turbo as they are,
 * other images are converted to sRGB first.
 * Alpha is discarded. No metadata or thumbnails are written (a plain JFIF header is).
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 * @see TurboJpegImageWriteParam
 */
public class TurboJpegImageWriter extends ImageWriter {

    private final TurboJpeg tj = TurboJpeg.INSTANCE;

    /** tjhandle for compression, lazily created */
    private Pointer handle;

    public TurboJpegImageWriter(ImageWriterSpi originatingProvider) {
        super(originatingProvider);
    }

    @Override
    public void dispose() {
        if (handle != null) {
            tj.tj3Destroy(handle);
            handle = null;
        }
    }

    private Pointer handle() throws IIOException {
        if (tj == null) {
            throw new IIOException("libturbojpeg is not available");
        }
        if (handle == null) {
            handle = tj.tj3Init(TJINIT_COMPRESS);
            if (handle == null) {
                throw new IIOException("tj3Init: " + tj.tj3GetErrorStr(null));
            }
        }
        return handle;
    }

    @Override
    public ImageWriteParam getDefaultWriteParam() {
        return new TurboJpegImageWriteParam(getLocale());
    }

    @Override
    public IIOMetadata getDefaultStreamMetadata(ImageWriteParam param) {
        return null;
    }

    @Override
    public IIOMetadata getDefaultImageMetadata(ImageTypeSpecifier imageType, ImageWriteParam param) {
        return null;
    }

    @Override
    public IIOMetadata convertStreamMetadata(IIOMetadata inData, ImageWriteParam param) {
        return null;
    }

    @Override
    public IIOMetadata convertImageMetadata(IIOMetadata inData, ImageTypeSpecifier imageType, ImageWriteParam param) {
        return null;
    }

    @Override
    public void write(IIOMetadata streamMetadata, IIOImage iioImage, ImageWriteParam param) throws IOException {
        if (output == null) {
            throw new IllegalStateException("output is not set");
        }
        if (iioImage == null) {
            throw new IllegalArgumentException("image is null");
        }
        if (iioImage.hasRaster()) {
            throw new UnsupportedOperationException("raster is not supported");
        }

        clearAbortRequest();
        processImageStarted(0);

        BufferedImage image = applyParam(toBufferedImage(iioImage.getRenderedImage()), param);
        byte[] jpeg = encode(image, param);
        if (abortRequested()) {
            processWriteAborted();
            return;
        }
        ((ImageOutputStream) output).write(jpeg);

        processImageProgress(100f);
        processImageComplete();
    }

    /** pixels layout passed to libjpeg-turbo */
    private record Source(BufferedImage image, int pixelFormat, int pitch) {
        boolean isGray() {
            return pixelFormat == TJPF_GRAY;
        }
    }

    /** compresses the image */
    private byte[] encode(BufferedImage original, ImageWriteParam param) throws IIOException {
        Source source = toSource(original);
        BufferedImage image = source.image();

        Pointer h = handle();
        set(h, TJPARAM_QUALITY, quality(param));
        set(h, TJPARAM_SUBSAMP, source.isGray() ? TJSAMP_GRAY :
                param instanceof TurboJpegImageWriteParam p ? p.getChromaSubsampling() : TJSAMP_420);
        set(h, TJPARAM_PROGRESSIVE, param != null && param.canWriteProgressive() &&
                param.getProgressiveMode() == ImageWriteParam.MODE_DEFAULT ? 1 : 0);
        set(h, TJPARAM_OPTIMIZE, param instanceof TurboJpegImageWriteParam p && p.isOptimizeHuffman() ? 1 : 0);

        int w = image.getWidth();
        int ht = image.getHeight();
        WritableRaster raster = image.getRaster();
        DataBuffer db = raster.getDataBuffer();
        SampleModel sm = raster.getSampleModel();
        int tx = -raster.getSampleModelTranslateX();
        int ty = -raster.getSampleModelTranslateY();

        PointerByReference jpegBuf = new PointerByReference();
        try (Memory src = new Memory((long) source.pitch() * (ht - 1) + (long) w * pixelSize(source.pixelFormat()));
             Memory jpegSize = new Memory(Native.SIZE_T_SIZE)) {
            if (db instanceof DataBufferInt dbi) {
                SinglePixelPackedSampleModel spp = (SinglePixelPackedSampleModel) sm;
                int start = dbi.getOffset() + ty * spp.getScanlineStride() + tx;
                src.write(0, dbi.getData(), start, (int) (src.size() / 4));
            } else {
                ComponentSampleModel csm = (ComponentSampleModel) sm;
                int minBandOffset = Arrays.stream(csm.getBandOffsets()).min().orElse(0);
                int start = db.getOffset() + ty * csm.getScanlineStride() + tx * csm.getPixelStride() + minBandOffset;
                src.write(0, ((DataBufferByte) db).getData(), start, (int) src.size());
            }

            if (Native.SIZE_T_SIZE == 8) jpegSize.setLong(0, 0); else jpegSize.setInt(0, 0);
            int r = tj.tj3Compress8(h, src, w, source.pitch(), ht, source.pixelFormat(), jpegBuf, jpegSize);
            if (r != 0) {
                String message = tj.tj3GetErrorStr(h);
                if (tj.tj3GetErrorCode(h) == TJERR_WARNING) {
                    processWarningOccurred(0, message);
                } else {
                    throw new IIOException("tj3Compress8: " + message);
                }
            }
            long size = Native.SIZE_T_SIZE == 8 ? jpegSize.getLong(0) : jpegSize.getInt(0) & 0xffff_ffffL;
            return jpegBuf.getValue().getByteArray(0, Math.toIntExact(size));
        } finally {
            if (jpegBuf.getValue() != null) {
                tj.tj3Free(jpegBuf.getValue());
            }
        }
    }

    private void set(Pointer h, int param, int value) throws IIOException {
        if (tj.tj3Set(h, param, value) != 0) {
            throw new IIOException("tj3Set(" + param + ", " + value + "): " + tj.tj3GetErrorStr(h));
        }
    }

    /** @return libjpeg quality 1 ~ 100, the JDK writer maps quality float the same way */
    private static int quality(ImageWriteParam param) {
        float q = TurboJpegImageWriteParam.DEFAULT_QUALITY;
        if (param != null && param.canWriteCompressed() && param.getCompressionMode() == ImageWriteParam.MODE_EXPLICIT) {
            q = param.getCompressionQuality();
        }
        return Math.max(1, Math.min(100, Math.round(q * 100)));
    }

    private static int pixelSize(int pixelFormat) {
        return switch (pixelFormat) {
            case TJPF_GRAY -> 1;
            case TJPF_RGB, TJPF_BGR -> 3;
            default -> 4;
        };
    }

    /** @return the layout of the image pixels, converts the image when libjpeg-turbo can't take it as is */
    private static Source toSource(BufferedImage image) {
        WritableRaster raster = image.getRaster();
        SampleModel sm = raster.getSampleModel();
        DataBuffer db = raster.getDataBuffer();
        ColorModel cm = image.getColorModel();
        boolean alphaOk = !cm.hasAlpha() || !cm.isAlphaPremultiplied();

        if (alphaOk && cm instanceof ComponentColorModel && db instanceof DataBufferByte && db.getNumBanks() == 1 &&
                sm instanceof ComponentSampleModel csm && csm.getPixelStride() == sm.getNumBands() &&
                Arrays.stream(csm.getBankIndices()).allMatch(i -> i == 0)) {
            int[] o = csm.getBandOffsets().clone();
            int min = Arrays.stream(o).min().orElse(0);
            for (int i = 0; i < o.length; i++) o[i] -= min;
            int pitch = csm.getScanlineStride();
            ColorSpace cs = cm.getColorSpace();
            if (cs.getType() == ColorSpace.TYPE_GRAY && o.length == 1 && cm.getComponentSize(0) == 8 &&
                    cs == ColorSpace.getInstance(ColorSpace.CS_GRAY)) {
                return new Source(image, TJPF_GRAY, pitch);
            }
            if (cs.isCS_sRGB()) {
                if (Arrays.equals(o, new int[] {2, 1, 0})) return new Source(image, TJPF_BGR, pitch);
                if (Arrays.equals(o, new int[] {0, 1, 2})) return new Source(image, TJPF_RGB, pitch);
                if (Arrays.equals(o, new int[] {3, 2, 1, 0})) return new Source(image, TJPF_XBGR, pitch); // 4BYTE_ABGR
                if (Arrays.equals(o, new int[] {0, 1, 2, 3})) return new Source(image, TJPF_RGBX, pitch); // RGBA
            }
        }

        if (alphaOk && cm instanceof DirectColorModel dcm && dcm.getColorSpace().isCS_sRGB() &&
                db instanceof DataBufferInt && db.getNumBanks() == 1 && sm instanceof SinglePixelPackedSampleModel spp &&
                (dcm.getAlphaMask() == 0 || dcm.getAlphaMask() == 0xff00_0000)) {
            boolean le = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
            int pitch = spp.getScanlineStride() * 4;
            if (dcm.getRedMask() == 0xff_0000 && dcm.getGreenMask() == 0xff00 && dcm.getBlueMask() == 0xff) {
                return new Source(image, le ? TJPF_BGRX : TJPF_XRGB, pitch); // INT_RGB, INT_ARGB
            }
            if (dcm.getRedMask() == 0xff && dcm.getGreenMask() == 0xff00 && dcm.getBlueMask() == 0xff_0000) {
                return new Source(image, le ? TJPF_RGBX : TJPF_XBGR, pitch); // INT_BGR
            }
        }

        // fallback: convert to sRGB 3BYTE_BGR, alpha is discarded (non-premultiplied colors are kept)
        int w = image.getWidth();
        int h = image.getHeight();
        BufferedImage converted = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
        byte[] dst = ((DataBufferByte) converted.getRaster().getDataBuffer()).getData();
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            image.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0, p = y * w * 3; x < w; x++) {
                int argb = row[x];
                dst[p++] = (byte) argb;
                dst[p++] = (byte) (argb >> 8);
                dst[p++] = (byte) (argb >> 16);
            }
        }
        return new Source(converted, TJPF_BGR, w * 3);
    }

    /** @return the rendered image as a buffered image located at (0, 0) */
    private static BufferedImage toBufferedImage(RenderedImage image) {
        if (image instanceof BufferedImage bi) {
            return bi;
        }
        ColorModel cm = image.getColorModel();
        WritableRaster raster = cm.createCompatibleWritableRaster(image.getWidth(), image.getHeight());
        image.copyData(raster.createWritableTranslatedChild(image.getMinX(), image.getMinY()));
        return new BufferedImage(cm, raster, cm.isAlphaPremultiplied(), null);
    }

    /** applies source region and subsampling of the param */
    private static BufferedImage applyParam(BufferedImage image, ImageWriteParam param) {
        if (param == null) {
            return image;
        }
        Rectangle region = new Rectangle(0, 0, image.getWidth(), image.getHeight());
        if (param.getSourceRegion() != null) {
            region = region.intersection(param.getSourceRegion());
        }
        int xs = param.getSourceXSubsampling();
        int ys = param.getSourceYSubsampling();
        region.x += param.getSubsamplingXOffset();
        region.y += param.getSubsamplingYOffset();
        region.width -= param.getSubsamplingXOffset();
        region.height -= param.getSubsamplingYOffset();
        if (region.width <= 0 || region.height <= 0) {
            throw new IllegalArgumentException("empty source region");
        }
        if (region.x != 0 || region.y != 0 || region.width != image.getWidth() || region.height != image.getHeight()) {
            image = image.getSubimage(region.x, region.y, region.width, region.height);
        }
        if (xs == 1 && ys == 1) {
            return image;
        }

        int w = (region.width + xs - 1) / xs;
        int h = (region.height + ys - 1) / ys;
        ColorModel cm = image.getColorModel();
        WritableRaster src = image.getRaster();
        WritableRaster dst = cm.createCompatibleWritableRaster(w, h);
        int bands = src.getNumBands();
        int[] row = new int[region.width * bands];
        int[] out = new int[w * bands];
        for (int y = 0; y < h; y++) {
            src.getPixels(0, y * ys, region.width, 1, row);
            for (int x = 0; x < w; x++) {
                System.arraycopy(row, x * xs * bands, out, x * bands, bands);
            }
            dst.setPixels(0, y, w, 1, out);
        }
        return new BufferedImage(cm, dst, cm.isAlphaPremultiplied(), null);
    }
}
