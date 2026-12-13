/*
 * Copyright (c) 2010 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.awt.image.resample.enlarge.smilla;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CountDownLatch;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import vavi.util.Debug;
import vavi.util.properties.annotation.Property;
import vavi.util.properties.annotation.PropsEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/**
 * BasicEnlargerTest.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2010/09/14 nsano initial version <br>
 */
@PropsEntity(url = "file:local.properties")
class BasicEnlargerTest {

    static boolean localPropertiesExists() {
        return Files.exists(Paths.get("local.properties"));
    }

    @Property
    String jpeg = "src/test/resources/bw.jpg";

    @BeforeEach
    void setup() throws Exception {
        if (localPropertiesExists()) {
            PropsEntity.Util.bind(this);
        }
    }

    /** mean of a channel */
    static double mean(BufferedImage image, int shift) {
        long sum = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                sum += (image.getRGB(x, y) >>> shift) & 0xff;
            }
        }
        return (double) sum / (image.getWidth() * image.getHeight());
    }

    /** mean abs. difference between source pixels and the centers of their enlarged blocks */
    static double centerError(BufferedImage source, BufferedImage dest, float scale) {
        double err = 0;
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                int s = source.getRGB(x, y);
                int d = dest.getRGB((int) ((x + 0.5f) * scale), (int) ((y + 0.5f) * scale));
                for (int shift = 0; shift < 24; shift += 8) {
                    err += Math.abs(((s >> shift) & 0xff) - ((d >> shift) & 0xff)) / 3.0;
                }
            }
        }
        return err / (source.getWidth() * source.getHeight());
    }

    static void write(BufferedImage image, String name) throws Exception {
        Path out = Paths.get("tmp");
        Files.createDirectories(out);
        ImageIO.write(image, "PNG", out.resolve(name).toFile());
    }

    @Test
    void testGray() throws Exception {
        BufferedImage source = ImageIO.read(Paths.get("src/test/resources/bw.jpg").toFile());

        float scale = 3;
        long t = System.currentTimeMillis();
        BufferedImage dest = new SmillaEnlarger().enlarge(source, scale);
Debug.println("enlarge: " + (System.currentTimeMillis() - t) + "ms");
        write(dest, "smilla_gray.png");

        assertEquals(source.getType(), dest.getType());
        assertEquals(Math.round(source.getWidth() * scale), dest.getWidth());
        assertEquals(Math.round(source.getHeight() * scale), dest.getHeight());

        // overall brightness must be kept
        double ms = mean(source, 0);
        double md = mean(dest, 0);
Debug.println("mean: src: " + ms + ", dst: " + md);
        assertEquals(ms, md, 3.0);

        double err = centerError(source, dest, scale);
Debug.println("mean abs error at block centers: " + err);
        assertTrue(err < 10, "err: " + err);
    }

    /** colored shapes: colors must stay, edges must be sharper than bilinear */
    @Test
    void testColor() throws Exception {
        BufferedImage source = new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = source.createGraphics();
        g.setColor(Color.white);
        g.fillRect(0, 0, 64, 48);
        g.setColor(Color.red);
        g.fillOval(8, 8, 24, 24);
        g.setColor(Color.blue);
        g.fillRect(36, 12, 20, 28);
        g.dispose();

        float scale = 4;
        BufferedImage dest = new SmillaEnlarger(new EnlargeParamInt(100, 0, 0, 0, 0, 0)).enlarge(source, scale);
        write(dest, "smilla_color.png");

        assertEquals(BufferedImage.TYPE_INT_RGB, dest.getType());
        for (int shift = 0; shift < 24; shift += 8) {
            assertEquals(mean(source, shift), mean(dest, shift), 3.0, "channel " + shift);
        }
        double err = centerError(source, dest, scale);
Debug.println("color: mean abs error at block centers: " + err);
        assertTrue(err < 3, "err: " + err);

        // a vertical edge of the blue rect (x = 36 in src): count intermediate pixels across it
        int y = 26 * 4;
        int ramp = 0;
        for (int x = 34 * 4; x < 38 * 4; x++) {
            int b = dest.getRGB(x, y) & 0xff;
            int r = (dest.getRGB(x, y) >> 16) & 0xff;
            if (r > 16 && r < 240 && b > 240) ramp++;
        }
Debug.println("edge ramp width: " + ramp + " px");
        assertTrue(ramp <= 4, "ramp: " + ramp);
    }

    @Test
    void testAlpha() throws Exception {
        BufferedImage source = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = source.createGraphics();
        g.setColor(new Color(0, 128, 0, 255));
        g.fillOval(5, 5, 30, 30);
        g.dispose();

        BufferedImage dest = new SmillaEnlarger().enlarge(source, 2.5f);
        write(dest, "smilla_alpha.png");

        assertEquals(BufferedImage.TYPE_INT_ARGB, dest.getType());
        assertEquals(100, dest.getWidth());
        assertEquals(0, dest.getRGB(2, 2) >>> 24);
        assertEquals(255, dest.getRGB(50, 50) >>> 24);
        assertEquals(mean(source, 24), mean(dest, 24), 3.0);
    }

    @Test
    void testFractNoise() throws Exception {
        BufferedImage source = ImageIO.read(Paths.get("src/test/resources/bw.jpg").toFile()).getSubimage(100, 100, 150, 150);
        BufferedImage dest = new SmillaEnlarger(SmillaEnlarger.SHARP_NOISY).enlarge(source, 2);
        write(dest, "smilla_fract.png");
        assertEquals(mean(source, 0), mean(dest, 0), 4.0);
    }

    @Test
    void testShrink() throws Exception {
        BufferedImage source = ImageIO.read(Paths.get("src/test/resources/bw.jpg").toFile());
        BufferedImage dest = new SmillaEnlarger().enlarge(source, 0.5f);
        write(dest, "smilla_shrink.png");
        assertEquals(Math.round(source.getWidth() * 0.5f), dest.getWidth());
        assertEquals(mean(source, 0), mean(dest, 0), 3.0);
    }

    @Test
    @EnabledIfSystemProperty(named = "vavi.test", matches = "ide")
    void test2() throws Exception {
        BufferedImage source = ImageIO.read(Paths.get(jpeg).toFile());
        BufferedImage dest = new SmillaEnlarger().enlarge(source, 4);
        show(dest);
    }

    static void show(BufferedImage image) throws Exception {
        JPanel panel = new JPanel() {
            @Override
            public void paint(Graphics g) {
                g.drawImage(image, 0, 0, this);
            }
        };
        panel.setPreferredSize(new Dimension(image.getWidth(), image.getHeight()));

        CountDownLatch cdl = new CountDownLatch(1);
        JFrame frame = new JFrame();
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                cdl.countDown();
            }
        });
        JScrollPane scrollPane = new JScrollPane();
        scrollPane.setViewportView(panel);
        scrollPane.setPreferredSize(new Dimension(1024, 768));
        frame.getContentPane().add(scrollPane);
        frame.pack();
        frame.setVisible(true);
        cdl.await();
    }
}
