/*
 * Copyright (c) 2006 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.awt.image.pixel;

import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ColorModel;


/**
 * because the fools at Java never provided anything decent for image cropping...
 *
 * <ul>
 * <li> {@link BufferedImage#getSubimage(int, int, int, int)} is only for show</li>
 * <li> {@link java.awt.Graphics#drawImage(java.awt.Image, int, int, int, int, int, int, int, int, java.awt.image.ImageObserver)}
 *      performs a resizing operation even when it is not resizing</li>
 * <li> ImageCropFilter: once turned into an Image via Toolkit and drawn, sure enough Graphics#draw goes and applies color conversion</li>
 * </ul>
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 060616 nsano initial version <br>
 */
public class SimpleCropOp implements BufferedImageOp {

    /** */
    private final int sx;
    /** */
    private final int sy;
    /** */
    private final int sw;
    /** */
    private final int sh;


    /**
     * TODO hints
     * @param sx x of the crop area in src
     * @param sy y of the crop area in src
     * @param sw crop width
     * @param sh crop height
     */
    public SimpleCropOp(int sx, int sy, int sw, int sh) {
        this.sx = sx;
        this.sy = sy;
        this.sw = sw;
        this.sh = sh;
//System.err.printf("1: %d, %d, %d, %d\n", sx, sy, sw, sh);
    }

    /**
     * @param dst when null, created by {@link #createCompatibleDestImage(BufferedImage, ColorModel)}
     */
    @Override
    public BufferedImage filter(BufferedImage src, BufferedImage dst) {
//System.err.printf("2: %d, %d\n", src.getWidth(), src.getHeight());
        if (dst == null) {
            dst = createCompatibleDestImage(src, src.getColorModel());
        }
        int w = Math.min(sw, src.getWidth());
        int h = Math.min(sh, src.getHeight());
        int x = Math.max(sx, 0);
        int y = Math.max(sy, 0);
//System.err.printf("3: %d, %d, %d, %d\n", x, y, w, h);
        int[] pixels = src.getRaster().getPixels(x, y, w, h, (int[]) null);
        dst.getRaster().setPixels(sx < 0 ? Math.abs(sx) : 0, sy < 0 ? Math.abs(sy) : 0, w, h, pixels);

        return dst;
    }

    /**
     * @param destCM when null, used src color model
     */
    @Override
    public BufferedImage createCompatibleDestImage(BufferedImage src, ColorModel destCM) {
        Rectangle destBounds = (Rectangle) getBounds2D(src);
        if (destCM != null) {
            return new BufferedImage(destCM, destCM.createCompatibleWritableRaster(destBounds.width, destBounds.height), destCM.isAlphaPremultiplied(), null);
        } else {
            return new BufferedImage(destBounds.width, destBounds.height, src.getType());
        }
    }

    /** */
    @Override
    public Rectangle2D getBounds2D(BufferedImage src) {
        return new Rectangle(sx, sy, sw, sh);
    }

    /** */
    @Override
    public Point2D getPoint2D(Point2D srcPt, Point2D dstPt) {
        if (dstPt == null) {
            dstPt = new Point2D.Double();
        }
        dstPt.setLocation(srcPt.getX() + sx, srcPt.getY() + sy);
        return dstPt;
    }

    /** TODO impl */
    @Override
    public RenderingHints getRenderingHints() {
        return null;
    }
}
