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
import java.util.logging.Level;

import vavi.util.Debug;


/**
 * SimpleDrawOp.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 060616 nsano initial version <br>
 */
public class SimpleDrawOp implements BufferedImageOp {

    /** draw source point x */
    private final int dx;
    /** draw source point y */
    private final int dy;
    /** destination width */
    private final int dw;
    /** destination height */
    private final int dh;

    /**
     * @param dx x of the output position in dst
     * @param dy y of the output position in dst
     * @param dw width of dst
     * @param dh height of dst
     */
    public SimpleDrawOp(int dx, int dy, int dw, int dh) {
        this.dx = dx;
        this.dy = dy;
        this.dw = dw;
        this.dh = dh;
    }

    /**
     * @param dst when null, created by {@link #createCompatibleDestImage(BufferedImage, ColorModel)}
     */
    @Override
    public BufferedImage filter(BufferedImage src, BufferedImage dst) {
        if (dst == null) {
            dst = createCompatibleDestImage(src, src.getColorModel());
        }

        int sw = src.getWidth();
        int sh = src.getHeight();
        int w = Math.min(sw, dw);
        int h = Math.min(sh, dh);
        int x = Math.max(0, dx);
        int y = Math.max(0, dy);
Debug.printf(Level.FINE, "%dx%d of %dx%d on %d,%d of %dx%d%n", dw, dh, w, h, x, y, sw, sh);
        int[] pixels = src.getRaster().getPixels(dx < 0 ? Math.abs(dx) : 0, dy < 0 ? Math.abs(dy) : 0, w, h, (int[]) null);
        dst.getRaster().setPixels(x, y, w, h, pixels);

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
        return new Rectangle(0, 0, dw, dh);
    }

    /** */
    @Override
    public Point2D getPoint2D(Point2D srcPt, Point2D dstPt) {
        if (dstPt == null) {
            dstPt = new Point2D.Double();
        }
        dstPt.setLocation(srcPt.getX() + dx, srcPt.getY() + dy);
        return dstPt;
    }

    /** TODO impl */
    @Override
    public RenderingHints getRenderingHints() {
        return null;
    }
}
