/*
 * Copyright (C) 1997-2008 Eddie Kohler, ekohler@gmail.com
 *
 * Gifsicle is free software. It is distributed under the GNU Public License,
 * version 2 or later; you can copy, distribute, or alter it at will, as long
 * as this notice is kept intact and this source code is made available. There
 * is no warranty, express or implied.
 */

package vavi.awt.image.gif;

import java.util.Arrays;
import java.util.Comparator;


/**
 * Functions to optimize animated GIFs.
 *
 * @author <a href="mailto:ekohler@gmail.com">Eddie Kohler</a>
 */
public class GifOptimizer {

    final int gifWriteFlags = 0;

    static class GifColor {

        byte hasPixel;
        final byte red;
        final byte green;
        final byte blue;

        int pixel;

        byte getRed() {
            return red;
        }
        byte getGreen() {
            return green;
        }
        byte getBlue() {
            return blue;
        }
        GifColor(int red, int green, int blue) {
            this.red = (byte) red;
            this.green = (byte) green;
            this.blue = (byte) blue;
        }
    }

    static class GifColorMap {
        int nCol;
        int getMapSize() {
            return nCol;
        }
        int capacity;
        int userFlags;
        int refcount;
        GifColor[] col;

        GifColorMap(int count, int capacity) {
            if (capacity <= 0 || count < 0)
                throw new IllegalArgumentException();
            if (count > capacity)
                capacity = count;
            this.nCol = count;
            this.capacity = capacity;
            this.col = new GifColor[capacity];
            this.refcount = 0;
            this.userFlags = 0;
        }
    }

    static class GifStream {
        @SuppressWarnings("hiding")
        int screenWidth;
        @SuppressWarnings("hiding")
        int screenHeight;
        @SuppressWarnings("hiding")
        int background;
        GifColorMap global;
        GifImage[] images;

        void calculateScreenSize(int force) {
            int screenWidth = 0;
            int screenHeight = 0;

            for (GifImage gfi : this.images) {
                // 17.Dec.1999 - I find this old behavior annoying.
                // if (gfi.left != 0 || gfi.top != 0) continue;
                if (screenWidth < gfi.left + gfi.width) {
                    screenWidth = gfi.left + gfi.width;
                }
                if (screenHeight < gfi.top + gfi.height) {
                    screenHeight = gfi.top + gfi.height;
                }
            }

            // Only use the default 640x480 screen size if we are being forced
            // to create a new screen size or there's no screen size currently.
            if (screenWidth == 0 && (this.screenWidth == 0 || force != 0)) {
                screenWidth = 640;
            }
            if (screenHeight == 0 && (this.screenHeight == 0 || force != 0)) {
                screenHeight = 480;
            }

            if (this.screenWidth < screenWidth || force != 0) {
                this.screenWidth = screenWidth;
            }
            if (this.screenHeight < screenHeight || force != 0) {
                this.screenHeight = screenHeight;
            }
        }
        void fullCompressImage(GifImage gfi, int flags) {
            // TODO
        }
    }

    interface FreeCompressed {
        void exec(byte[] bytes);
    }

    static class GifImage {
        int left;
        int top;
        int width;
        int height;
        int transparent;
        int delay;
        int disposal;
        int interlace;
        GifImage[] images;
        GifColorMap local;
        Object userData;
        byte[] img;
        byte[] compressed;
        byte[] imageData;
        public long compressedLen;
        public FreeCompressed freeCompressed;
        static final int GIF_DISPOSAL_NONE = 0;
        static final int GIF_DISPOSAL_BACKGROUND = 1;
        static final int GIF_DISPOSAL_PREVIOUS = 2;
        static final int GIF_DISPOSAL_ASIS = 3;

        int clipImage(int left, int top, int width, int height) {
            int newWidth = this.width, new_height = this.height;

            if (this.img == null) {
                return 0;
            }

            if (this.left < left) {
                int shift = left - this.left;
                for (int y = 0; y < this.height; y++) {
                    this.img[y] = (byte) (this.img[y] + shift);
                }
                this.left += shift;
                newWidth -= shift;
            }

            if (this.top < top) {
                int shift = top - this.top;
                for (int y = this.height - 1; y >= shift; y++) {
                    this.img[y - shift] = this.img[y];
                }
                this.top += shift;
                new_height -= shift;
            }

            if (this.left + newWidth >= width) {
                newWidth = width - this.left;
            }

            if (this.top + new_height >= height) {
                new_height = height - this.top;
            }

            if (newWidth < 0) {
                newWidth = 0;
            }
            if (new_height < 0) {
                new_height = 0;
            }
            this.width = newWidth;
            this.height = new_height;
            return 1;
        }
        void uncompressImage() {
            // TODO
        }
        void setUncompressedImage(byte[] data, int flag) {
            // TODO
        }
    }

    static class GifOptBounds {
        int left;
        int top;
        int width;
        int height;
    }

    static class GifOptData {
        int left;
        int top;
        int width;
        int height;
        long size;
        byte disposal;
        int transparent;
        byte[] neededColors;
        int requiredColorCount;
        int activePenalty;
        int globalPenalty;
        int colormapPenalty;
        GifImage new_gfi;
    }

    /* Screen width and height */
    private int screenWidth;
    private int screenHeight;

    /* IndexColorModel containing all colors in the image. May have >256 colors */
    private GifColorMap allColormap;
    /* The old global colormap, or a fake one we created if necessary */
    private GifColorMap inGlobalMap;
    /* The new global colormap */
    private GifColorMap outGlobalMap;

    static final int TRANSP = 0;

    private int background;

    static final int NOT_IN_OUT_GLOBAL = 256;

    private int[] lastData;
    private int[] thisData;
    private int[] nextData;

    private int imageIndex;

    private int gifColorCount;

    private static int GIF_COLOREQ(GifColor c1, GifColor c2) {
        return c1.getRed() == c2.getRed() && c1.getGreen() == c2.getGreen() && c1.getBlue() == c2.getBlue() ? -1 : 0;
    }

    /**
     * SIMPLE HELPERS new and delete optimize data; and colormap_combine; and
     * sorting permutations
     */
    GifOptData newOptData() {
        GifOptData od = new GifOptData();
        od.neededColors = null;
        od.globalPenalty = 1;
        return od;
    }

    /**
     * Ensure that each color in 'src' is represented in
     * 'dst'. For each color 'i' in 'src', src.col[i].pixel == some j so that
     * GIF_COLOREQ(&src.col[i], &dst.col[j]). dst.col[0] is reserved for
     * transparency; no source color will be mapped to it.
     */
    void combineColormap(GifColorMap dst, GifColorMap src) {
        // expand dst.col if necessary. This might change dst.col
        if (dst.getMapSize() + src.getMapSize() >= dst.capacity) {
            dst.capacity *= 2;
            dst.col = new GifColor[dst.capacity];
        }

        int srcCol = 0;
//        int dst_col = 0;
        for (int i = 0; i < src.getMapSize(); i++, srcCol++) {
            int j;
found:
            {
                for (j = 1; j < dst.getMapSize(); j++) {
                    if (GIF_COLOREQ(src.col[srcCol], dst.col[j]) != 0) {
                        break found;
                    }
                }
                dst.col[j] = src.col[srcCol];
                dst.col[j].pixel = 0;
                dst.nCol++;
            }
            src.col[srcCol].pixel = j;
        }
    }

    /*
     * 9.Dec.1998 - Dumb idiot, it's time you stopped using C. The optimizer was
     * broken because I switched to long's for the sorting values without
     * considering the consequences; and the consequences were bad.
     */
    private Integer[] permutingSortValues;

    private final Comparator<Integer> permutingSorterUp = new Comparator<>() {
        @Override
        public int compare(Integer n1, Integer n2) {
            return permutingSortValues[n1] - permutingSortValues[n2];
        }
    };

    private final Comparator<Integer> permutingSorterDown = new Comparator<>() {
        @Override
        public int compare(Integer n1, Integer n2) {
            return permutingSortValues[n2] - permutingSortValues[n1];
        }
    };

    /**
     * sorts a given permutation 'perm' according to the
     * corresponding values in 'values'. Thus, in the output, the sequence '[
     * values[perm[i]] | i <- 0..size-1 ]' will be monotonic, either up or (if
     * is_down != 0) down.
     */
    private Integer[] sortPermutation(Integer[] perm, int size, Integer[] values, int is_down) {
        permutingSortValues = values;
        if (is_down != 0) {
            Arrays.sort(perm, permutingSorterDown);
        } else {
            Arrays.sort(perm, permutingSorterUp);
        }
        permutingSortValues = null;
        return perm;
    }

    /*
     * MANIPULATING IMAGE AREAS
     */

    private static int constrain(int low, int x, int high) {
        return x < low ? low : Math.min(x, high);
    }

    /** Returns bounds constrained to lie within the screen. */
    private GifOptBounds safe_bounds(GifImage area) {
        GifOptBounds b = new GifOptBounds();
        b.left = constrain(0, area.left, screenWidth);
        b.top = constrain(0, area.top, screenHeight);
        b.width = constrain(0, area.left + area.width, screenWidth) - b.left;
        b.height = constrain(0, area.top + area.height, screenHeight) - b.top;
        return b;
    }

    private void copyDataArea(int[] dst, int[] src, GifImage area) {
        if (area == null) {
            return;
        }
        GifOptBounds ob = safe_bounds(area);
        int dstP = ob.top * screenWidth + ob.left;
        int srcP = ob.top * screenWidth + ob.left;
        for (int y = 0; y < ob.height; y++) {
            System.arraycopy(src, srcP, dst, dstP, ob.width);
            dstP += screenWidth;
            srcP += screenWidth;
        }
    }

    private void copyDataAreaSubimage(int[] dst, int[] src, GifOptData area) {
        GifImage img = new GifImage();
        img.left = area.left;
        img.top = area.top;
        img.width = area.width;
        img.height = area.height;
        copyDataArea(dst, src, img);
    }

    private void fillDataArea(int[] dst, int value, GifImage area) {
        GifOptBounds ob = safe_bounds(area);
        int dstP = ob.top * screenWidth + ob.left;
        for (int y = 0; y < ob.height; y++) {
            for (int x = 0; x < ob.width; x++) {
                dst[dstP + x] = value;
            }
            dstP += screenWidth;
        }
    }

    private void fillDataAreaSubimage(int[] dst, int value, GifOptData area) {
        GifImage img = new GifImage();
        img.left = area.left;
        img.top = area.top;
        img.width = area.width;
        img.height = area.height;
        fillDataArea(dst, value, img);
    }

    private void eraseScreen(int[] dst) {
        long screen_size = (long) screenWidth * screenHeight;
        for (int i = 0; i < screen_size; i++) {
            dst[i] = background;
        }
    }

    /*
     * APPLY A GIF FRAME OR DISPOSAL TO AN IMAGE DESTINATION
     */

    private void applyFrame(int[] dst, GifImage gfi, int replace, int save_uncompressed) {
        //int was_compressed = 0;
        int[] map = new int[256];
        GifColorMap colormap = gfi.local != null ? gfi.local : inGlobalMap;
        GifOptBounds ob = safe_bounds(gfi);

        if (gfi.img == null) {
//            was_compressed = 1;
            gfi.uncompressImage();
        }

        // make sure transparency maps to TRANSP
        for (int i = 0; i < colormap.getMapSize(); i++) {
            map[i] = colormap.col[i].pixel;
        }
        // out-of-bounds colors map to 0, for the sake of argument
        for (int i = colormap.getMapSize(); i < 256; i++) {
            map[i] = colormap.col[0].pixel;
        }
        if (gfi.transparent >= 0 && gfi.transparent < 256) {
            map[gfi.transparent] = TRANSP;
        } else {
            replace = 1;
        }

        // map the image
        int dstP = ob.left + ob.top * screenWidth;
        for (int y = 0; y < ob.height; y++) {
            int gfi_pointer = y; // gfi.img
            int x;

            if (replace != 0) {
                for (x = 0; x < ob.width; x++) {
                    dst[dstP + x] = map[gfi.img[gfi_pointer + x]];
                }
            } else {
                for (x = 0; x < ob.width; x++) {
                    int new_pixel = map[gfi.img[gfi_pointer + x]];
                    if (new_pixel != TRANSP) {
                        dst[dstP + x] = new_pixel;
                    }
                }
            }

            dstP = screenWidth;
        }
    }

    private void applyFrameDisposal(int[] intoData, int[] fromData, int[] previousData, GifImage gfi) {
        int screen_size = screenWidth * screenHeight;
        if (gfi.disposal == GifImage.GIF_DISPOSAL_PREVIOUS) {
            System.arraycopy(previousData, 0, intoData, 0, screen_size);
        } else {
            System.arraycopy(fromData, 0, intoData, 0, screen_size);
            if (gfi.disposal == GifImage.GIF_DISPOSAL_BACKGROUND) {
                fillDataArea(intoData, background, gfi);
            }
        }
    }

    /*
     * FIND THE SMALLEST BOUNDING RECTANGLE ENCLOSING ALL CHANGES
     */

    /**
     * Find the smallest rectangular area containing all
     * the changes and store it in 'bounds'.
     */
    private void findDifferenceBounds(GifOptData bounds, GifImage gfi, GifImage last) {
        int lf_min, rt_max, tp, bt, x, y;
        GifOptBounds ob;

        // 1.Aug.99 - use current bounds if possible, since this function is a
        // speed bottleneck
        if (last == null || last.disposal == GifImage.GIF_DISPOSAL_NONE || last.disposal == GifImage.GIF_DISPOSAL_ASIS) {
            ob = safe_bounds(gfi);
            lf_min = ob.left;
            rt_max = ob.left + ob.width - 1;
            tp = ob.top;
            bt = ob.top + ob.height - 1;
        } else {
            lf_min = 0;
            rt_max = screenWidth - 1;
            tp = 0;
            bt = screenHeight - 1;
        }

        for (; tp < screenHeight; tp++) {
            for (int j = 0; j < screenWidth; j++) {
                if (lastData[screenWidth * tp + j] != thisData[screenWidth * tp + j]) {
                    break;
                }
            }
        }
        for (; bt >= tp; bt--) {
            for (int j = 0; j < screenWidth; j++) {
                if (lastData[screenWidth * bt + j] != thisData[screenWidth * bt + j]) {
                    break;
                }
            }
        }

        int lf = screenWidth;
        int rt = 0;
        for (y = tp; y <= bt; y++) {
            int ld = screenWidth * y;
            int td = screenWidth * y;
            for (x = lf_min; x < lf; x++) {
                if (lastData[ld + x] != thisData[td + x]) {
                    break;
                }
            }
            lf = x;

            for (x = rt_max; x > rt; x--) {
                if (lastData[ld + x] != thisData[td + x]) {
                    break;
                }
            }
            rt = x;
        }

        // 19.Aug.1999 - handle case when there's no difference between frames
        if (tp > bt)
            tp = bt = lf = rt = 0;

        bounds.left = lf;
        bounds.top = tp;
        bounds.width = rt + 1 - lf;
        bounds.height = bt + 1 - tp;
    }

    /**
     * If the current image has background disposal
     * and the background is transparent, we must expand the difference bounds
     * to include any blanked (newly transparent) pixels that are still
     * transparent in the next image. This function does that by comparing
     * thisData and nextData. The new bounds are passed and stored in
     * 'bounds'; the image's old bounds, which are also the maximum bounds, are
     * passed in 'thisBounds'.
     */
    private int expandDifferenceBounds(GifOptData bounds, GifImage thisBounds) {
        int x, y, expanded = 0;

        int lf = bounds.left, tp = bounds.top;
        int rt = lf + bounds.width - 1, bt = tp + bounds.height - 1;

        GifOptBounds ob = safe_bounds(thisBounds);
        int tlf = ob.left, ttp = ob.top, trt = ob.left + ob.width - 1, tbt = ob.top + ob.height - 1;

        if (lf > rt || tp > bt) {
            lf = 0;
            tp = 0;
            rt = screenWidth - 1;
            bt = screenHeight - 1;
        }

found_top:
        for (y = ttp; y < tp; y++) {
            int now = screenWidth * y;
            int next = screenWidth * y;
            for (x = tlf; x <= trt; x++) {
                if (thisData[now + x] != TRANSP && nextData[next + x] == TRANSP) {
                    expanded = 1;
                    break found_top;
                }
            }
        }
        tp = y;

found_bottom:
        for (y = tbt; y > bt; y--) {
            int now = screenWidth * y;
            int next = screenWidth * y;
            for (x = tlf; x <= trt; x++) {
                if (thisData[now + x] != TRANSP && nextData[next + x] == TRANSP) {
                    expanded = 1;
                    break found_bottom;
                }
            }
        }
        bt = y;

found_left:
        for (x = tlf; x < lf; x++) {
            int now = x;
            int next = x;
            for (y = tp; y <= bt; y++) {
                if (thisData[now + y * screenWidth] != TRANSP && nextData[next + y * screenWidth] == TRANSP) {
                    expanded = 1;
                    break found_left;
                }
            }
        }
        lf = x;

found_right:
        for (x = trt; x > rt; x--) {
            int now = x;
            int next = x;
            for (y = tp; y <= bt; y++) {
                if (thisData[now + y * screenWidth] != TRANSP && nextData[next + y * screenWidth] == TRANSP) {
                    expanded = 1;
                    break found_right;
                }
            }
        }
        rt = x;

found_expanded:
        if (expanded == 0) {
            for (y = tp; y <= bt; ++y) {
                int now = y * screenWidth;
                int next = y * screenWidth;
                for (x = lf; x <= rt; ++x) {
                    if (thisData[now + x] != TRANSP && nextData[next + x] == TRANSP) {
                        expanded = 1;
                        break found_expanded;
                    }
                }
            }
        }

        bounds.left = lf;
        bounds.top = tp;
        bounds.width = rt + 1 - lf;
        bounds.height = bt + 1 - tp;
        return expanded;
    }

    /** make sure the image isn't 0x0. */
    private void fixDifferenceBounds(GifOptData bounds) {
        if (bounds.width == 0 || bounds.height == 0) {
            bounds.top = 0;
            bounds.left = 0;
            bounds.width = 1;
            bounds.height = 1;
        }
        // assert that image lies completely within screen
        assert (bounds.top < screenHeight && bounds.left < screenWidth && bounds.top + bounds.height - 1 < screenHeight && bounds.left + bounds.width - 1 < screenWidth);
    }

    /*
     * DETERMINE WHICH COLORS ARE USED
     */

    private static final int REQUIRED = 2;
    private static final int REPLACE_TRANSP = 1;

    /**
     * mark which colors are needed by a given image. Returns a
     * need array so that need[j] == REQUIRED if the output colormap must
     * include all_color j; REPLACE_TRANSP if it should be replaced by
     * transparency; and 0 if it's not in the image at all.
     *
     * If useTransparency > 0, then a pixel which was the same in the last
     * frame may be replaced with transparency. If useTransparency == 2,
     * transparency MUST be set. (This happens on the first image if the
     * background should be transparent.)
     */
    private void getUsedColors(GifOptData bounds, int useTransparency) {
        int top = bounds.top, width = bounds.width, height = bounds.height;
        int allNCol = allColormap.getMapSize();
        byte[] need = new byte[allNCol];

        for (int i = 0; i < allNCol; i++) {
            need[i] = 0;
        }

        // set elements that are in the image. need == 2 means the color must be
        // in the map; need == 1 means the color may be replaced by
        // transparency.
        for (int y = top; y < top + height; y++) {
            int data = screenWidth * y + bounds.left;
            int last = screenWidth * y + bounds.left;
            for (int x = 0; x < width; x++) {
                if (thisData[data + x] != lastData[last + x]) {
                    need[thisData[data + x]] = REQUIRED;
                } else if (need[thisData[data + x]] == 0) {
                    need[thisData[data + x]] = REPLACE_TRANSP;
                }
            }
        }
        if (need[TRANSP] != 0) {
            need[TRANSP] = REQUIRED;
        }

        // check for too many colors; also force transparency if needed
        {
            int[] count = new int[3];
            // Count distinct pixels in each category
            count[0] = count[1] = count[2] = 0;
            for (int i = 0; i < allNCol; i++) {
                count[need[i]]++;
            }
            // If useTransparency is large and there's room, add transparency
            if (useTransparency > 1 && need[TRANSP] == 0 && count[REQUIRED] < 256) {
                need[TRANSP] = REQUIRED;
                count[REQUIRED]++;
            }
            // If too many "potentially transparent" pixels, force transparency
            if (count[REPLACE_TRANSP] + count[REQUIRED] > 256) {
                useTransparency = 1;
            }
            // Make sure transparency is marked necessary if we use it
            if (count[REPLACE_TRANSP] > 0 && useTransparency != 0 && need[TRANSP] == 0) {
                need[TRANSP] = REQUIRED;
                count[REQUIRED]++;
            }
            // If not using transparency, change "potentially transparent"
            // pixels to "actually used" pixels
            if (useTransparency == 0) {
                for (int i = 0; i < allNCol; i++) {
                    if (need[i] == REPLACE_TRANSP) {
                        need[i] = REQUIRED;
                    }
                }
                count[REQUIRED] += count[REPLACE_TRANSP];
            }
            // If too many "actually used" pixels, fail miserably
            if (count[REQUIRED] > 256) {
                throw new IllegalStateException("more than 256 colors required in a frame: " + count[REQUIRED]);
            }
            // If we can afford to have transparency, and we want to use it,
            // then include it
            if (count[REQUIRED] < 256 && useTransparency != 0 && need[TRANSP] == 0) {
                need[TRANSP] = REQUIRED;
                count[REQUIRED]++;
            }
            bounds.requiredColorCount = count[REQUIRED];
        }

        bounds.neededColors = need;
    }

    /*
     * FIND SUBIMAGES AND COLORS USED
     */

    private void createSubimages(GifStream gfs, int optimizeLevel, int saveUncompressed) {
        int screenSize;
        GifImage lastGfi;
        int nextDataValid;
        int[] previousData = null;

        screenSize = screenWidth * screenHeight;

        nextData = new int[screenSize];
        nextDataValid = 0;

        // do first image. Remember to uncompress it if necessary
        eraseScreen(lastData);
        eraseScreen(thisData);
        lastGfi = null;

        // PRECONDITION: lastData, previousData -- garbage thisData -- equal
        // to image data after disposal of previous image nextData -- equal to
        // image data for next image if next_image_valid
        for (imageIndex = 0; imageIndex < gfs.images.length; imageIndex++) {
            GifImage gfi = gfs.images[imageIndex];
            GifOptData subimage = newOptData();

            // save previous data if necessary
            if (gfi.disposal == GifImage.GIF_DISPOSAL_PREVIOUS) {
                if (previousData == null) {
                    previousData = new int[screenSize];
                }
                copyDataArea(previousData, thisData, gfi);
            }

            // set thisData equal to the current image
            if (nextDataValid != 0) {
                int[] temp = thisData;
                thisData = nextData;
                nextData = temp;
                nextDataValid = 0;
            } else {
                applyFrame(thisData, gfi, 0, saveUncompressed);
            }

            // find minimum area of difference between this image and last image
            subimage.disposal = GifImage.GIF_DISPOSAL_ASIS;
            if (imageIndex > 0) {
                findDifferenceBounds(subimage, gfi, lastGfi);
            } else {
                GifOptBounds ob = safe_bounds(gfi);
                subimage.left = ob.left;
                subimage.top = ob.top;
                subimage.width = ob.width;
                subimage.height = ob.height;
            }

            // might need to expand difference border if transparent background
            // & background disposal
            if ((gfi.disposal == GifImage.GIF_DISPOSAL_BACKGROUND || gfi.disposal == GifImage.GIF_DISPOSAL_PREVIOUS) && background == TRANSP && imageIndex < gfs.images.length - 1) {
                // set up nextData
                GifImage next_gfi = gfs.images[imageIndex + 1];
                applyFrameDisposal(nextData, thisData, previousData, gfi);
                applyFrame(nextData, next_gfi, 0, saveUncompressed);
                nextDataValid = 1;
                // expand border as necessary
                if (expandDifferenceBounds(subimage, gfi) != 0) {
                    subimage.disposal = GifImage.GIF_DISPOSAL_BACKGROUND;
                }
            }

            fixDifferenceBounds(subimage);

            // set map of used colors
            {
                int useTransparency = optimizeLevel > 1 && imageIndex > 0 ? -1 : 0;
                if (imageIndex == 0 && background == TRANSP) {
                    useTransparency = 2;
                }
                getUsedColors(subimage, useTransparency);
            }

            gfi.userData = subimage;
            lastGfi = gfi;

            // Apply optimized disposal to lastData and unoptimized disposal to
            // thisData. Before 9.Dec.1998 I applied unoptimized disposal
            // uniformly to both. This led to subtle bugs. After all, to
            // determine bounds, we want to compare the current image (only
            // obtainable through unoptimized disposal) with what WILL be left
            // after the previous OPTIMIZED image's disposal. This fix is
            // repeated in create_new_image_data
            if (subimage.disposal == GifImage.GIF_DISPOSAL_BACKGROUND) {
                fillDataAreaSubimage(lastData, background, subimage);
            } else {
                copyDataAreaSubimage(lastData, thisData, subimage);
            }

            if (lastGfi.disposal == GifImage.GIF_DISPOSAL_BACKGROUND) {
                fillDataArea(thisData, background, lastGfi);
            } else if (lastGfi.disposal == GifImage.GIF_DISPOSAL_PREVIOUS) {
                int[] d = previousData;
                previousData = thisData;
                thisData = d;
            }
        }
    }

    /*
     * CALCULATE OUTPUT GLOBAL COLORMAP
     */

    private void incrementPenalties(GifOptData opt, Integer[] penalty, int delta) {
        int allNCol = allColormap.getMapSize();
        byte[] need = opt.neededColors;
        for (int i = 1; i < allNCol; i++) {
            if (need[i] == REQUIRED) {
                penalty[i] += delta;
            }
        }
    }

    /**
     * create_out_global_map: The interface function to this pass. It creates
     * outGlobalMap and sets pixel values on allColormap appropriately.
     * Specifically:
     *
     * allColormap.col[P].pixel >= 256 ==> P is not in the global colormap.
     *
     * Otherwise, allColormap.col[P].pixel == the J so that
     * GIF_COLOREQ(&allColormap.col[P], &outGlobalMap.col[J]).
     *
     * On return, the 'colormapPenalty' component of an image's Gif_OptData
     * structure is <0 iff that image will need a local colormap.
     *
     * 20.Aug.1999 - updated to new version that arranges the entire colormap,
     * not just the stuff above 256 colors.
     */
    private void createOutGlobalMap(GifStream gfs) {
        int allNCol = allColormap.getMapSize();
        Integer[] penalty = new Integer[allNCol];
        Integer[] permute = new Integer[allNCol];
        int[] ordering = new int[allNCol];
        int curNCol, i, imageI;
        int nGlobalAll = (allNCol <= 257 ? allNCol - 1 : 256);
        int permutationChanged;

        // initial permutation is null
        for (i = 0; i < allNCol - 1; i++) {
            permute[i] = i + 1;
        }

        // choose appropriate penalties for each image
        for (imageI = 0; imageI < gfs.images.length; imageI++) {
            GifOptData opt = (GifOptData) gfs.images[imageI].userData;
            opt.globalPenalty = opt.colormapPenalty = 1;
            for (i = 2; i < opt.requiredColorCount; i *= 2) {
                opt.colormapPenalty *= 3;
            }
            opt.activePenalty = (allNCol > 257 ? opt.colormapPenalty : opt.globalPenalty);
        }

        // set initial penalties for each color
        for (i = 1; i < allNCol; i++) {
            penalty[i] = 0;
        }
        for (imageI = 0; imageI < gfs.images.length; imageI++) {
            GifOptData opt = (GifOptData) gfs.images[imageI].userData;
            incrementPenalties(opt, penalty, opt.activePenalty);
        }
        permutationChanged = 1;

        // Loop, removing one color at a time.
        for (curNCol = allNCol - 1; curNCol != 0; curNCol--) {
            int removed;

            // sort permutation based on penalty
            if (permutationChanged != 0) {
                sortPermutation(permute, curNCol, penalty, 1);
            }
            permutationChanged = 0;

            // update reverse permutation
            removed = permute[curNCol - 1];
            ordering[removed] = curNCol - 1;

            // decrement penalties for colors that are out of the running
            for (imageI = 0; imageI < gfs.images.length; imageI++) {
                GifOptData opt = (GifOptData) gfs.images[imageI].userData;
                byte[] need = opt.neededColors;
                if (opt.globalPenalty > 0 && need[removed] == REQUIRED) {
                    incrementPenalties(opt, penalty, -opt.activePenalty);
                    opt.globalPenalty = 0;
                    opt.colormapPenalty = (curNCol > 256 ? -1 : 0);
                    permutationChanged = 1;
                }
            }

            // change colormap penalties if we're no longer working w/globalmap
            if (curNCol == 257) {
                for (i = 0; i < allNCol; i++) {
                    penalty[i] = 0;
                }
                for (imageI = 0; imageI < gfs.images.length; imageI++) {
                    GifOptData opt = (GifOptData) gfs.images[imageI].userData;
                    opt.activePenalty = opt.globalPenalty;
                    incrementPenalties(opt, penalty, opt.globalPenalty);
                }
                permutationChanged = 1;
            }
        }

        // make sure background is in the global colormap
        if (background != TRANSP && ordering[background] >= 256) {
            int other = permute[255];
            ordering[other] = ordering[background];
            ordering[background] = 255;
        }

        // assign outGlobalMap based on permutation
        outGlobalMap = new GifColorMap(nGlobalAll, 256);

        for (i = 1; i < allNCol; i++)
            if (ordering[i] < 256) {
                outGlobalMap.col[ordering[i]] = allColormap.col[i];
                allColormap.col[i].pixel = ordering[i];
            } else {
                allColormap.col[i].pixel = NOT_IN_OUT_GLOBAL;
            }

        // set the stream's background color
        if (background != TRANSP) {
            gfs.background = ordering[background];
        }
    }

    /*
     * CREATE COLOR MAPPING FOR A PARTICULAR IMAGE
     */

    /**
     * Create and return an array of bytes mapping from
     * global pixel values to pixel values for this image. It may add colormap
     * cells to 'into'; if there isn't enough room in 'into', it will return 0.
     * It sets the 'transparent' field of 'gfi.optdata', but otherwise doesn't
     * change or read it at all.
     */
    private byte[] prepareColormapMap(GifImage gfi, GifColorMap into, byte[] need) {
        int is_global = (into == outGlobalMap) ? -1 : 0;

        int all_ncol = allColormap.getMapSize();
        GifColor[] all_col = allColormap.col;

        int ncol = into.getMapSize();
        GifColor[] col = into.col;

        byte[] map = new byte[all_ncol];
        byte[] into_used = new byte[256];

        // keep track of which pixel indices in 'into' have been used;
        // initially, all unused
        for (int i = 0; i < 256; i++) {
            into_used[i] = 0;
        }

        // go over all non-transparent global pixels which MUST appear
        // (need[P]==REQUIRED) and place them in 'into'
error:
        {
            for (int i = 1; i < all_ncol; i++) {
                int val;
                if (need[i] != REQUIRED) {
                    continue;
                }

                // fail if a needed pixel isn't in the global map
                if (is_global != 0) {
                    val = all_col[i].pixel;
                    if (val >= ncol) {
                        break error;
                    }
                } else {
                    // always place colors in a local colormap
                    if (ncol == 256) {
                        break error;
                    }
                    val = ncol;
                    col[val] = all_col[i];
                    ncol++;
                }

                map[i] = (byte) val;
                into_used[val] = 1;
            }

            // now check for transparency
            gfi.transparent = -1;
            if (need[TRANSP] != 0) {
                int transparent = -1;

                // first, look for an unused index in 'into'. Pick the lowest one:
                // the lower transparent index we get, the more likely we can shave
                // a bit off min_code_bits later, thus saving space
                for (int i = 0; i < ncol; i++)
                    if (into_used[i] == 0) {
                        transparent = i;
                        break;
                    }

                // otherwise, [1.Aug.1999] use a fake slot for the purely
                // transparent color. Don't actually enter the transparent color
                // into the colormap -- we might be able to output a smaller
                // colormap! If there's no room for it, give up
                if (transparent < 0) {
                    if (ncol < 256) {
                        transparent = ncol;
                        // 1.Aug.1999 - don't increase nCol
                        col[ncol] = all_col[TRANSP];
                    } else {
                        break error;
                    }
                }

                // change mapping
                map[TRANSP] = (byte) transparent;
                for (int i = 1; i < all_ncol; i++) {
                    if (need[i] == REPLACE_TRANSP) {
                        map[i] = (byte) transparent;
                    }
                }

                gfi.transparent = transparent;
            }

            // If we get here, it worked! Commit state changes (the number of color
            // cells in 'into') and return the map.
            into.nCol = ncol;
            return map;
        }

        // If we get here, it failed! Return 0 and don't change global state.
        return null;
    }

    /**
     * sort_colormap_permutation_rgb: for canonicalizing local colormaps by
     * arranging them in RGB order
     */
    private final Comparator<GifColor> colormapRgbPermutationSorter = (col1, col2) -> {
        int value1 = (col1.getRed() << 16) | (col1.getGreen() << 8) | col1.getBlue();
        int value2 = (col2.getRed() << 16) | (col2.getGreen() << 8) | col2.getBlue();
        return value1 - value2;
    };

    /**
     * make a colormap up from the image data by fitting any
     * used colors into a colormap. Returns a map from global color index to
     * index in this image's colormap. May set a local colormap on 'gfi'.
     */
    private byte[] prepareColormap(GifImage gfi, byte[] need) {
        // try to map pixel values into the global colormap
        gfi.local = null;
        byte[] map = prepareColormapMap(gfi, outGlobalMap, need);

        if (map == null) {
            // that didn't work; add a local colormap.
            byte[] permutation = new byte[256];
            GifColor[] local_col;
            int i;

            gfi.local = new GifColorMap(0, 256);
            map = prepareColormapMap(gfi, gfi.local, need);

            // The global colormap has already been canonicalized; we should
            // canonicalize the local colormaps as well. Do that here
            local_col = gfi.local.col;
            for (i = 0; i < gfi.local.getMapSize(); i++) {
                local_col[i].pixel = i;
            }

            Arrays.sort(local_col, colormapRgbPermutationSorter);

            for (i = 0; i < gfi.local.getMapSize(); i++) {
                permutation[local_col[i].pixel] = (byte) i;
            }
            // 1.Aug.1999 - we might not have added space for gfi.transparent
            if (gfi.transparent >= gfi.local.getMapSize()) {
                permutation[gfi.transparent] = (byte) gfi.transparent;
            }

            for (i = 0; i < allColormap.getMapSize(); i++) {
                map[i] = permutation[map[i]];
            }

            if (gfi.transparent >= 0) {
                gfi.transparent = map[TRANSP];
            }
        }

        return map;
    }

    /*
     * CREATE OUTPUT FRAME DATA
     */

    /**
     * just copy the data from the image into the frame data.
     * No funkiness, no transparency, nothing
     */
    private void simpleFrameData(GifImage gfi, byte[] map) {
        GifOptBounds ob = safe_bounds(gfi);
        int scanWidth = gfi.width;

        for (int y = 0; y < ob.height; y++) {
            int from = screenWidth * (y + ob.top) + ob.left;
            int into = y * scanWidth;
            for (int x = 0; x < ob.width; x++) {
                gfi.imageData[into++] = map[thisData[from++]];
            }
        }
    }

    /**
     * copy the frame data into the actual image, using
     * transparency occasionally according to a heuristic described below
     */
    private void transpFrameData(GifStream gfs, GifImage gfi, byte[] map) {
        GifOptBounds ob = safe_bounds(gfi);
//        int scan_width = gfi.width;
        int x, y, transparent = gfi.transparent;
        int last = 0;
        int cur = 0;
        int data, swit;
        int transparentizing;

        // First, try w/o transparency. Compare this to the result using
        // transparency and pick the better of the two.
        simpleFrameData(gfi, map);
        gfs.fullCompressImage(gfi, gifWriteFlags);

        /*
         * Actually copy data to frame.
         *
         * Use transparency if possible to shrink the size of the written GIF.
         *
         * The written GIF will be small if patterns (sequences of pixel values)
         * recur in the image. We could conceivably use transparency to produce
         * THE OPTIMAL image, with the most recurring patterns of the best
         * kinds; but this would be very hard (wouldn't it?). Instead, we settle
         * for a heuristic: we try and create RUNS. (Since we *try* to create
         * them, they will presumably recur!) A RUN is a series of adjacent
         * pixels all with the same value.
         *
         * By & large, we just use the regular image's values. However, we might
         * create a transparent run *not in* the regular image, if TWO OR MORE
         * adjacent runs OF DIFFERENT COLORS *could* be made transparent.
         *
         * (An area can be made transparent if the corresponding area in the
         * previous frame had the same colors as the area does now.)
         *
         * Why? If only one run (say of color C) could be transparent, we get no
         * large immediate advantage from making it transparent (it'll be a run
         * of the same length regardless). Also, we might LOSE: what if the run
         * was adjacent to some more of color C, which couldn't be made
         * transparent? If we use color C (instead of the transparent color),
         * then we get a longer run.
         *
         * This simple heuristic does a little better than Gifwizard's (6/97) on
         * some images, but does *worse than nothing at all* on others.
         *
         * However, it DOES do better than the complicated, greedy algorithm I
         * commented out above; and now we pick either the
         * transparency-optimized version or the normal version, whichever
         * compresses smaller, for the best of both worlds. (9/98)
         */

        x = y = 0;
        data = swit = 0; // gfi.imageData;
        transparentizing = 0;
//        continue calculate_pointers;
        boolean first = true;

        while (y < ob.height) {
            if (!first) {
                if (transparentizing != 0) {
                    while (x < ob.width && transparentizing != 0) {
                        if (thisData[cur] == lastData[last] || map[thisData[cur]] == transparent) {
                            gfi.imageData[data] = (byte) transparent;
                            data++;
                            last++;
                            cur++;
                            x++;
                        } else {
                            gfi.imageData[data] = map[thisData[cur]];
                            transparentizing = 0;
                            swit = data + 1;
                            data++;
                            last++;
                            cur++;
                            x++;
                        }
                    }
                } else {
                    while (x < ob.width && transparentizing == 0) {
                        gfi.imageData[data] = map[thisData[cur]];
                        if (gfi.imageData[data] == transparent || (thisData[cur] == lastData[last] && gfi.imageData[swit] != gfi.imageData[data])) {
                            transparentizing = 1;
                            for (int j = 0; j < data - swit; j++) {
                                gfi.imageData[swit + j] = (byte) transparent;
                            }
                        } else {
                            if (thisData[cur] != lastData[last]) {
                                swit = data + 1;
                            } else if (gfi.imageData[swit] != gfi.imageData[data]) {
                                swit = data;
                            }
                            data++;
                            last++;
                            cur++;
                            x++;
                        }
                    }
                }
            }

            if (!first && x >= ob.width) {
                if (!first) {
                    x = 0;
                    y++;
                }
//calculate_pointers:
                if (!first) {
                    first = false;
                }
                last = screenWidth * (y + ob.top) + ob.left;
                cur = screenWidth * (y + ob.top) + ob.left;
            }
        }

        // Now, try compressed transparent version and pick the better of the
        // two.
        {
            byte[] old_compressed = gfi.compressed;
            FreeCompressed old_free_compressed = gfi.freeCompressed;
            long old_compressed_len = gfi.compressedLen;
            gfi.compressed = null; /* prevent freeing old_compressed */
            gfs.fullCompressImage(gfi, gifWriteFlags);
            if (gfi.compressedLen > old_compressed_len) {
                gfi.compressed = old_compressed;
                gfi.freeCompressed = old_free_compressed;
                gfi.compressedLen = old_compressed_len;
            } else {
                old_free_compressed.exec(old_compressed);
            }
        }
    }

    /*
     * CREATE NEW IMAGE DATA
     */

    /**
     * last == what last image ended up looking like this == what new image
     * should look like
     *
     * last = apply O1 + dispose O1 + ... + apply On-1 + dispose On-1 this =
     * apply U1 + dispose U1 + ... + apply Un-1 + dispose Un-1 + apply Un
     *
     * invariant: apply O1 + dispose O1 + ... + apply Ok === apply U1 + dispose
     * U1 + ... + apply Uk
     */
    private void createNewImageData(GifStream gfs, int optimizeLevel) {
        GifImage curUnoptGfi; // placehoder; maintains pre-optimization image
                                // size so we can apply background disposal
        int screenSize = screenWidth * screenHeight;
        int[] previousData = null;

        gfs.global = outGlobalMap;

        // do first image. Remember to uncompress it if necessary
        eraseScreen(lastData);
        eraseScreen(thisData);

        for (imageIndex = 0; imageIndex < gfs.images.length; imageIndex++) {
            GifImage curGfi = gfs.images[imageIndex];
            GifOptData opt = (GifOptData) curGfi.userData;
            int was_compressed = (curGfi.img == null) ? -1 : 0;

            // save previous data if necessary
            if (curGfi.disposal == GifImage.GIF_DISPOSAL_PREVIOUS) {
                previousData = new int[screenSize];
                copyDataArea(previousData, thisData, curGfi);
            }

            // set up thisData to be equal to the current image
            applyFrame(thisData, curGfi, 0, 0);

            // save actual bounds and disposal from unoptimized version so we
            // can apply the disposal correctly next time through
            curUnoptGfi = curGfi;

            // set bounds and disposal from optdata
            curGfi.left = opt.left;
            curGfi.top = opt.top;
            curGfi.width = opt.width;
            curGfi.height = opt.height;
            curGfi.disposal = opt.disposal;
            if (imageIndex > 0) {
                curGfi.interlace = 0;
            }

            // find the new image's colormap and then make new data
            {
                byte[] map = prepareColormap(curGfi, opt.neededColors);
                byte[] data = new byte[curGfi.width * curGfi.height];
                curGfi.setUncompressedImage(data, 0);

                // don't use transparency on first frame
                if (optimizeLevel > 1 && imageIndex > 0 && curGfi.transparent >= 0) {
                    transpFrameData(gfs, curGfi, map);
                } else {
                    simpleFrameData(curGfi, map);
                }

                if (curGfi.img != null) {
                    if (was_compressed != 0) {
                        gfs.fullCompressImage(curGfi, gifWriteFlags);
                    } else {
                        // bug fix 22.May.2001
                    }
                }
            }

            curGfi.userData = null;

            // Set up lastData and thisData. lastData must contain thisData
            // + new disposal. thisData must contain thisData + old disposal.
            if (curGfi.disposal == GifImage.GIF_DISPOSAL_NONE ||
                curGfi.disposal == GifImage.GIF_DISPOSAL_ASIS) {

                copyDataArea(lastData, thisData, curGfi);
            } else if (curGfi.disposal == GifImage.GIF_DISPOSAL_BACKGROUND) {
                fillDataArea(lastData, background, curGfi);
            } else {
                assert false : "optimized frame has strange disposal";
            }

            if (curUnoptGfi.disposal == GifImage.GIF_DISPOSAL_BACKGROUND)
                fillDataArea(thisData, background, curUnoptGfi);
            else if (curUnoptGfi.disposal == GifImage.GIF_DISPOSAL_PREVIOUS) {
                copyDataArea(thisData, previousData, curUnoptGfi);
            }
        }
    }

    /*
     * INITIALIZATION AND FINALIZATION
     */

    private int initializeOptimizer(GifStream gfs) {
        if (gfs.images.length < 1)
            return 0;

        // combine colormaps
        allColormap = new GifColorMap(1, 384);
        allColormap.col[0] = new GifColor(255, 255, 255);

        inGlobalMap = gfs.global;
        if (inGlobalMap == null) {
            GifColor[] col;
            inGlobalMap = new GifColorMap(256, 256);
            col = inGlobalMap.col;
            for (int i = 0; i < 256; i++) {
                col[i] = new GifColor(i, i, i);
            }
        }

        {
            int anyGlobals = 0;
            int firstTransparent = -1;
            for (int i = 0; i < gfs.images.length; i++) {
                GifImage gfi = gfs.images[i];
                if (gfi.local != null) {
                    combineColormap(allColormap, gfi.local);
                } else {
                    anyGlobals = 1;
                }
                if (gfi.transparent >= 0 && firstTransparent < 0) {
                    firstTransparent = i;
                }
            }
            if (anyGlobals != 0) {
                combineColormap(allColormap, inGlobalMap);
            }

            // try and maintain transparency's pixel value
            if (firstTransparent >= 0) {
                GifImage gfi = gfs.images[firstTransparent];
                GifColorMap gfcm = gfi.local != null ? gfi.local : gfs.global;
                allColormap.col[TRANSP] = gfcm.col[gfi.transparent];
            }
        }

        // find screenWidth and screenHeight, and clip all images to screen
        gfs.calculateScreenSize(0);
        screenWidth = gfs.screenWidth;
        screenHeight = gfs.screenHeight;
        for (int i = 0; i < gfs.images.length; i++) {
            gfs.images[i].clipImage(0, 0, screenWidth, screenHeight);
        }

        // create data arrays
        int screenSize = screenWidth * screenHeight;
        lastData = new int[screenSize];
        thisData = new int[screenSize];

        // set up colormaps
        gifColorCount = 2;
        while (gifColorCount < gfs.global.getMapSize() && gifColorCount < 256) {
            gifColorCount *= 2;
        }

        // choose background
        if (gfs.images[0].transparent < 0 && gfs.background < inGlobalMap.getMapSize()) {
            background = inGlobalMap.col[gfs.background].pixel;
        } else {
            background = TRANSP;
        }

        return 1;
    }

    private void finalizeOptimizer(GifStream gfs) {
        if (background == TRANSP) {
            gfs.background = (byte) gfs.images[0].transparent;
        }

        // 10.Dec.1998 - prefer GIF_DISPOSAL_NONE to GIF_DISPOSAL_ASIS. This is
        // semantically "wrong" -- it's better to set the disposal explicitly
        // than rely on default behavior -- but will result in smaller GIF
        // files, since the graphic control extension can be left off in many
        // cases.
        for (int i = 0; i < gfs.images.length; i++) {
            if (gfs.images[i].disposal == GifImage.GIF_DISPOSAL_ASIS &&
                gfs.images[i].delay == 0 &&
                gfs.images[i].transparent < 0) {

                gfs.images[i].disposal = GifImage.GIF_DISPOSAL_NONE;
            }
        }
    }

    /** the interface function! */
    void optimizeFragments(GifStream gfs, int optimizeLevel, int hugeStream) {
        if (initializeOptimizer(gfs) == 0) {
            return;
        }

        createSubimages(gfs, optimizeLevel, ~hugeStream);
        createOutGlobalMap(gfs);
        createNewImageData(gfs, optimizeLevel);

        finalizeOptimizer(gfs);
    }
}
