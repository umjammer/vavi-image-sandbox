/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.imageio.turbojpeg;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import javax.imageio.IIOException;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.spi.ImageReaderSpi;
import javax.imageio.stream.ImageInputStream;

import com.sun.jna.Memory;
import com.sun.jna.Pointer;

import static vavix.imageio.turbojpeg.TurboJpeg.*;


/**
 * JPEG image reader backed by libjpeg-turbo (SIMD) through JNA.
 * <p>
 * Produces {@link BufferedImage#TYPE_3BYTE_BGR} for color images and
 * {@link BufferedImage#TYPE_BYTE_GRAY} for grayscale ones, same as the JDK reader.
 * Baseline, progressive, arithmetic coded and 8-bit lossless JPEGs are supported.
 * CMYK/YCCK and 12/16-bit images are not supported.
 * <p>
 * No metadata is provided ({@link #getImageMetadata(int)} returns null).
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 */
public class TurboJpegImageReader extends ImageReader {

    private final TurboJpeg tj = TurboJpeg.INSTANCE;

    /** tjhandle for decompression, lazily created */
    private Pointer handle;

    /** whole jpeg data in native memory */
    private Memory data;

    private int width = -1;
    private int height;
    private int colorSpace;

    public TurboJpegImageReader(ImageReaderSpi originatingProvider) {
        super(originatingProvider);
    }

    @Override
    public void setInput(Object input, boolean seekForwardOnly, boolean ignoreMetadata) {
        super.setInput(input, seekForwardOnly, ignoreMetadata);
        resetData();
    }

    @Override
    public void reset() {
        super.reset();
        resetData();
    }

    @Override
    public void dispose() {
        resetData();
        if (handle != null) {
            tj.tj3Destroy(handle);
            handle = null;
        }
    }

    private void resetData() {
        if (data != null) {
            data.close();
            data = null;
        }
        width = -1;
    }

    private Pointer handle() throws IIOException {
        if (tj == null) {
            throw new IIOException("libturbojpeg is not available");
        }
        if (handle == null) {
            handle = tj.tj3Init(TJINIT_DECOMPRESS);
            if (handle == null) {
                throw new IIOException("tj3Init: " + tj.tj3GetErrorStr(null));
            }
        }
        return handle;
    }

    /** reads the whole stream into native memory and parses the header */
    private void readHeader() throws IOException {
        if (width >= 0) {
            return;
        }
        if (input == null) {
            throw new IllegalStateException("input is not set");
        }
        ImageInputStream iis = (ImageInputStream) input;

        byte[] bytes;
        long length = iis.length() - iis.getStreamPosition();
        if (iis.length() >= 0 && length <= Integer.MAX_VALUE) {
            bytes = new byte[(int) length];
            iis.readFully(bytes);
        } else {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(1024 * 1024);
            byte[] buf = new byte[64 * 1024];
            int r;
            while ((r = iis.read(buf)) > 0) {
                baos.write(buf, 0, r);
            }
            bytes = baos.toByteArray();
        }
        if (bytes.length == 0) {
            throw new IIOException("empty input");
        }

        data = new Memory(bytes.length);
        data.write(0, bytes, 0, bytes.length);

        Pointer h = handle();
        if (tj.tj3DecompressHeader(h, data, new SizeT(data.size())) != 0) {
            String message = tj.tj3GetErrorStr(h);
            resetData();
            throw new IIOException("tj3DecompressHeader: " + message);
        }
        int precision = tj.tj3Get(h, TJPARAM_PRECISION);
        if (precision > 8) {
            resetData();
            throw new IIOException("unsupported precision: " + precision);
        }
        colorSpace = tj.tj3Get(h, TJPARAM_COLORSPACE);
        if (colorSpace == TJCS_CMYK || colorSpace == TJCS_YCCK) {
            resetData();
            throw new IIOException("unsupported color space: CMYK/YCCK");
        }
        width = tj.tj3Get(h, TJPARAM_JPEGWIDTH);
        height = tj.tj3Get(h, TJPARAM_JPEGHEIGHT);
    }

    private void checkIndex(int imageIndex) {
        if (imageIndex != 0) {
            throw new IndexOutOfBoundsException("bad index: " + imageIndex);
        }
    }

    private boolean isGray() {
        return colorSpace == TJCS_GRAY;
    }

    @Override
    public int getNumImages(boolean allowSearch) throws IOException {
        return 1;
    }

    @Override
    public int getWidth(int imageIndex) throws IOException {
        checkIndex(imageIndex);
        readHeader();
        return width;
    }

    @Override
    public int getHeight(int imageIndex) throws IOException {
        checkIndex(imageIndex);
        readHeader();
        return height;
    }

    @Override
    public Iterator<ImageTypeSpecifier> getImageTypes(int imageIndex) throws IOException {
        checkIndex(imageIndex);
        readHeader();
        return List.of(ImageTypeSpecifier.createFromBufferedImageType(
                isGray() ? BufferedImage.TYPE_BYTE_GRAY : BufferedImage.TYPE_3BYTE_BGR)).iterator();
    }

    @Override
    public IIOMetadata getStreamMetadata() {
        return null;
    }

    @Override
    public IIOMetadata getImageMetadata(int imageIndex) {
        checkIndex(imageIndex);
        return null;
    }

    @Override
    public BufferedImage read(int imageIndex, ImageReadParam param) throws IOException {
        checkIndex(imageIndex);
        readHeader();

        clearAbortRequest();
        processImageStarted(imageIndex);

        BufferedImage image = decode();
        if (abortRequested()) {
            processReadAborted();
            return image;
        }
        if (!isDefault(param)) {
            image = applyParam(image, param);
        }

        processImageProgress(100f);
        processImageComplete();
        return image;
    }

    /** decodes whole image */
    private BufferedImage decode() throws IIOException {
        Pointer h = handle();
        int ps = isGray() ? 1 : 3;
        BufferedImage image = new BufferedImage(width, height, isGray() ? BufferedImage.TYPE_BYTE_GRAY : BufferedImage.TYPE_3BYTE_BGR);
        byte[] pixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        try (Memory dst = new Memory((long) width * height * ps)) {
            int r = tj.tj3Decompress8(h, data, new SizeT(data.size()), dst, width * ps, isGray() ? TJPF_GRAY : TJPF_BGR);
            if (r != 0) {
                String message = tj.tj3GetErrorStr(h);
                if (tj.tj3GetErrorCode(h) == TJERR_WARNING) {
                    processWarningOccurred(message);
                } else {
                    throw new IIOException("tj3Decompress8: " + message);
                }
            }
            dst.read(0, pixels, 0, pixels.length);
        }
        return image;
    }

    /** @return true when the param doesn't require any post-processing */
    private static boolean isDefault(ImageReadParam param) {
        return param == null ||
                (param.getSourceRegion() == null &&
                 param.getSourceXSubsampling() == 1 && param.getSourceYSubsampling() == 1 &&
                 param.getSubsamplingXOffset() == 0 && param.getSubsamplingYOffset() == 0 &&
                 param.getDestination() == null && param.getDestinationType() == null &&
                 param.getDestinationOffset().x == 0 && param.getDestinationOffset().y == 0 &&
                 param.getSourceBands() == null && param.getDestinationBands() == null);
    }

    /** applies source region, subsampling and destination of the param (slow path) */
    private BufferedImage applyParam(BufferedImage full, ImageReadParam param) throws IOException {
        Rectangle srcRegion = new Rectangle();
        Rectangle destRegion = new Rectangle();
        BufferedImage dest = getDestination(param, getImageTypes(0), width, height);
        computeRegions(param, width, height, dest, srcRegion, destRegion);
        checkReadParamBandSettings(param, full.getSampleModel().getNumBands(), dest.getSampleModel().getNumBands());

        Raster src = full.getRaster();
        int[] sourceBands = param.getSourceBands();
        if (sourceBands != null) {
            src = src.createChild(0, 0, width, height, 0, 0, sourceBands);
        }
        WritableRaster dst = dest.getRaster();
        int[] destBands = param.getDestinationBands();
        if (destBands != null) {
            dst = dst.createWritableChild(0, 0, dst.getWidth(), dst.getHeight(), 0, 0, destBands);
        }

        int xs = param.getSourceXSubsampling();
        int ys = param.getSourceYSubsampling();
        int bands = src.getNumBands();
        int[] row = new int[srcRegion.width * bands];
        int[] out = new int[destRegion.width * bands];
        for (int dy = 0; dy < destRegion.height; dy++) {
            int sy = srcRegion.y + dy * ys;
            src.getPixels(srcRegion.x, sy, srcRegion.width, 1, row);
            for (int dx = 0; dx < destRegion.width; dx++) {
                System.arraycopy(row, dx * xs * bands, out, dx * bands, bands);
            }
            dst.setPixels(destRegion.x, destRegion.y + dy, destRegion.width, 1, out);
        }
        return dest;
    }
}
