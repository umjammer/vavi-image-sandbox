/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.imageio.turbojpeg;

import java.util.Locale;
import javax.imageio.ImageWriteParam;


/**
 * Write param for {@link TurboJpegImageWriter}.
 * <p>
 * <ul>
 * <li>compression quality: {@link #setCompressionMode(int)} {@link #MODE_EXPLICIT} and
 * {@link #setCompressionQuality(float)} (0.0 ~ 1.0, default 0.75 same as the JDK writer)</li>
 * <li>progressive: {@link #setProgressiveMode(int)} {@link #MODE_DEFAULT}</li>
 * <li>chroma subsampling: {@link #setChromaSubsampling(int)} (default 4:2:0)</li>
 * <li>optimized huffman tables: {@link #setOptimizeHuffman(boolean)}</li>
 * </ul>
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 */
public class TurboJpegImageWriteParam extends ImageWriteParam {

    /** 4:4:4 (no chroma subsampling) */
    public static final int SUBSAMPLING_444 = TurboJpeg.TJSAMP_444;
    /** 4:2:2 */
    public static final int SUBSAMPLING_422 = TurboJpeg.TJSAMP_422;
    /** 4:2:0 (default) */
    public static final int SUBSAMPLING_420 = TurboJpeg.TJSAMP_420;
    /** 4:4:0 */
    public static final int SUBSAMPLING_440 = TurboJpeg.TJSAMP_440;
    /** 4:1:1 */
    public static final int SUBSAMPLING_411 = TurboJpeg.TJSAMP_411;

    static final float DEFAULT_QUALITY = 0.75f;

    private int chromaSubsampling = SUBSAMPLING_420;

    private boolean optimizeHuffman;

    public TurboJpegImageWriteParam(Locale locale) {
        super(locale);
        canWriteCompressed = true;
        canWriteProgressive = true;
        compressionTypes = new String[] {"JPEG"};
        compressionType = compressionTypes[0];
        compressionQuality = DEFAULT_QUALITY;
    }

    @Override
    public void unsetCompression() {
        super.unsetCompression();
        compressionType = compressionTypes[0];
        compressionQuality = DEFAULT_QUALITY;
    }

    @Override
    public boolean isCompressionLossless() {
        super.isCompressionLossless(); // state checks
        return false;
    }

    @Override
    public String[] getCompressionQualityDescriptions() {
        super.getCompressionQualityDescriptions(); // state checks
        return new String[] {"Minimum useful", "Visually lossless", "Maximum useful"};
    }

    @Override
    public float[] getCompressionQualityValues() {
        super.getCompressionQualityValues(); // state checks
        return new float[] {0.05f, 0.75f, 0.95f};
    }

    /** @return one of {@code SUBSAMPLING_*} */
    public int getChromaSubsampling() {
        return chromaSubsampling;
    }

    /** @param chromaSubsampling one of {@code SUBSAMPLING_*}, ignored for grayscale images */
    public void setChromaSubsampling(int chromaSubsampling) {
        switch (chromaSubsampling) {
        case SUBSAMPLING_444, SUBSAMPLING_422, SUBSAMPLING_420, SUBSAMPLING_440, SUBSAMPLING_411 -> {}
        default -> throw new IllegalArgumentException("chromaSubsampling: " + chromaSubsampling);
        }
        this.chromaSubsampling = chromaSubsampling;
    }

    public boolean isOptimizeHuffman() {
        return optimizeHuffman;
    }

    public void setOptimizeHuffman(boolean optimizeHuffman) {
        this.optimizeHuffman = optimizeHuffman;
    }
}
