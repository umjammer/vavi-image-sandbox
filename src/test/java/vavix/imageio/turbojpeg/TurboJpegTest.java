/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.imageio.turbojpeg;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;


/**
 * TurboJpegTest.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 */
@EnabledIf("available")
class TurboJpegTest {

    static boolean available() {
        return TurboJpeg.isAvailable();
    }

    static final Path erika = Path.of("src/test/resources/erika.jpg");
    static final Path bw = Path.of("src/test/resources/bw.jpg");

    /** the JDK built-in reader */
    static ImageReader jdkReader() {
        for (Iterator<ImageReader> i = ImageIO.getImageReadersByFormatName("jpeg"); i.hasNext(); ) {
            ImageReader r = i.next();
            if (r.getClass().getName().startsWith("com.sun.imageio.plugins.jpeg.")) return r;
        }
        throw new IllegalStateException("no jdk jpeg reader");
    }

    /** the JDK built-in writer */
    static ImageWriter jdkWriter() {
        for (Iterator<ImageWriter> i = ImageIO.getImageWritersByFormatName("jpeg"); i.hasNext(); ) {
            ImageWriter w = i.next();
            if (w.getClass().getName().startsWith("com.sun.imageio.plugins.jpeg.")) return w;
        }
        throw new IllegalStateException("no jdk jpeg writer");
    }

    static BufferedImage read(ImageReader reader, byte[] jpeg, ImageReadParam param) throws IOException {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(jpeg))) {
            reader.setInput(iis);
            return reader.read(0, param);
        } finally {
            reader.dispose();
        }
    }

    static byte[] write(ImageWriter writer, BufferedImage image, ImageWriteParam param) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return baos.toByteArray();
    }

    /** @return max abs difference of rgb components */
    static int maxDiff(BufferedImage a, BufferedImage b) {
        assertEquals(a.getWidth(), b.getWidth());
        assertEquals(a.getHeight(), b.getHeight());
        int max = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                for (int s = 0; s < 24; s += 8) {
                    max = Math.max(max, Math.abs(((p >> s) & 0xff) - ((q >> s) & 0xff)));
                }
            }
        }
        return max;
    }

    /** @return mean abs difference of rgb components */
    static double meanDiff(BufferedImage a, BufferedImage b) {
        assertEquals(a.getWidth(), b.getWidth());
        assertEquals(a.getHeight(), b.getHeight());
        long sum = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                for (int s = 0; s < 24; s += 8) {
                    sum += Math.abs(((p >> s) & 0xff) - ((q >> s) & 0xff));
                }
            }
        }
        return sum / (a.getWidth() * a.getHeight() * 3.0);
    }

    /** a test pattern with smooth gradients and some edges */
    static BufferedImage pattern(int type) {
        BufferedImage image = new BufferedImage(301, 203, type);
        Graphics2D g = image.createGraphics();
        g.setPaint(new GradientPaint(0, 0, Color.red, 300, 200, Color.blue));
        g.fillRect(0, 0, 301, 203);
        g.setPaint(new GradientPaint(0, 200, new Color(0, 255, 0, 255), 300, 0, new Color(255, 255, 0, 255)));
        g.fillOval(50, 30, 200, 140);
        g.dispose();
        return image;
    }

    @Test
    void testSpi() throws Exception {
        assertInstanceOf(TurboJpegImageReader.class, ImageIO.getImageReadersByFormatName("jpeg").next());
        assertInstanceOf(TurboJpegImageWriter.class, ImageIO.getImageWritersByFormatName("jpeg").next());
        assertInstanceOf(TurboJpegImageReader.class, ImageIO.getImageReadersByFormatName("turbojpeg").next());
        assertInstanceOf(TurboJpegImageWriter.class, ImageIO.getImageWritersByFormatName("turbojpeg").next());
        assertInstanceOf(TurboJpegImageReader.class, ImageIO.getImageReadersBySuffix("jpg").next());
        try (ImageInputStream iis = ImageIO.createImageInputStream(erika.toFile())) {
            assertInstanceOf(TurboJpegImageReader.class, ImageIO.getImageReaders(iis).next());
        }
    }

    @Test
    void testReadColor() throws Exception {
        byte[] jpeg = Files.readAllBytes(erika);
        BufferedImage expected = read(jdkReader(), jpeg, null);
        BufferedImage actual = ImageIO.read(new ByteArrayInputStream(jpeg));
        assertEquals(BufferedImage.TYPE_3BYTE_BGR, actual.getType());
        assertEquals(900, actual.getWidth());
        assertEquals(1269, actual.getHeight());
        // libjpeg-turbo and the jdk's libjpeg 6b may round differently in color conversion/upsampling
        int max = maxDiff(expected, actual);
        double mean = meanDiff(expected, actual);
System.err.println("color: max diff: " + max + ", mean diff: " + mean);
        assertTrue(max <= 4, "max diff: " + max);
        assertTrue(mean < 0.1, "mean diff: " + mean);
    }

    @Test
    void testReadGray() throws Exception {
        byte[] jpeg = Files.readAllBytes(bw);
        BufferedImage expected = read(jdkReader(), jpeg, null);
        BufferedImage actual = ImageIO.read(new ByteArrayInputStream(jpeg));
        assertEquals(BufferedImage.TYPE_BYTE_GRAY, actual.getType());
        int max = maxDiff(expected, actual);
System.err.println("gray: max diff: " + max);
        assertTrue(max <= 1, "max diff: " + max);
    }

    @Test
    void testReadHeaderOnly() throws Exception {
        ImageReader reader = ImageIO.getImageReadersByFormatName("turbojpeg").next();
        try (ImageInputStream iis = ImageIO.createImageInputStream(erika.toFile())) {
            reader.setInput(iis);
            assertEquals(900, reader.getWidth(0));
            assertEquals(1269, reader.getHeight(0));
            assertEquals(BufferedImage.TYPE_3BYTE_BGR, reader.getRawImageType(0).getBufferedImageType());
        } finally {
            reader.dispose();
        }
    }

    @Test
    void testReadParam() throws Exception {
        byte[] jpeg = Files.readAllBytes(erika);
        ImageReadParam param = new ImageReadParam();
        param.setSourceRegion(new Rectangle(100, 200, 301, 401));
        param.setSourceSubsampling(3, 2, 1, 1);
        BufferedImage expected = read(jdkReader(), jpeg, param);
        BufferedImage actual = read(ImageIO.getImageReadersByFormatName("turbojpeg").next(), jpeg, param);
        assertEquals(expected.getWidth(), actual.getWidth());
        assertEquals(expected.getHeight(), actual.getHeight());
        assertTrue(maxDiff(expected, actual) <= 4);
    }

    @Test
    void testWriteColor() throws Exception {
        for (int type : new int[] {
            BufferedImage.TYPE_3BYTE_BGR,
            BufferedImage.TYPE_4BYTE_ABGR,
            BufferedImage.TYPE_INT_RGB,
            BufferedImage.TYPE_INT_ARGB,
            BufferedImage.TYPE_INT_ARGB_PRE,
            BufferedImage.TYPE_INT_BGR,
            BufferedImage.TYPE_USHORT_565_RGB,
            BufferedImage.TYPE_BYTE_INDEXED,
        }) {
            testWriteColor(type);
        }
    }

    void testWriteColor(int type) throws Exception {
        BufferedImage original = pattern(type);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("turbojpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(0.95f);
        byte[] jpeg = write(writer, original, param);
        BufferedImage decoded = read(jdkReader(), jpeg, null);
        if (original.getColorModel().hasAlpha()) {
            // the jdk writer doesn't accept alpha, compare to the original
            double mean = meanDiff(original, decoded);
System.err.println("type " + type + ": " + jpeg.length + " bytes, mean diff: " + mean);
            assertTrue(mean < 2, "mean diff: " + mean);
        } else {
            // same as the jdk writer
            ImageWriter jdk = jdkWriter();
            ImageWriteParam jp = jdk.getDefaultWriteParam();
            jp.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            jp.setCompressionQuality(0.95f);
            BufferedImage reference = read(jdkReader(), write(jdk, original, jp), null);
            int max = maxDiff(reference, decoded);
System.err.println("type " + type + ": " + jpeg.length + " bytes, max diff from jdk: " + max);
            assertTrue(max <= 1, "max diff: " + max);
        }
    }

    @Test
    void testWriteGray() throws Exception {
        BufferedImage original = pattern(BufferedImage.TYPE_BYTE_GRAY);
        byte[] jpeg = write(ImageIO.getImageWritersByFormatName("turbojpeg").next(), original, null);
        BufferedImage decoded = read(jdkReader(), jpeg, null);
        assertEquals(1, decoded.getRaster().getNumBands());
        assertTrue(meanDiff(original, decoded) < 2);
    }

    @Test
    void testWriteSubimage() throws Exception {
        BufferedImage parent = pattern(BufferedImage.TYPE_3BYTE_BGR);
        BufferedImage original = parent.getSubimage(31, 17, 150, 100);
        byte[] jpeg = write(ImageIO.getImageWritersByFormatName("turbojpeg").next(), original, null);
        BufferedImage decoded = read(jdkReader(), jpeg, null);
        assertTrue(meanDiff(original, decoded) < 3);
    }

    @Test
    void testWriteParam() throws Exception {
        BufferedImage original = pattern(BufferedImage.TYPE_INT_RGB);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("turbojpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setSourceRegion(new Rectangle(10, 20, 200, 100));
        param.setSourceSubsampling(2, 2, 0, 0);
        BufferedImage decoded = read(jdkReader(), write(writer, original, param), null);
        assertEquals(100, decoded.getWidth());
        assertEquals(50, decoded.getHeight());
        BufferedImage expected = new BufferedImage(100, 50, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 50; y++) for (int x = 0; x < 100; x++) expected.setRGB(x, y, original.getRGB(10 + x * 2, 20 + y * 2));
        // same as the jdk writer encoding the subsampled image
        BufferedImage reference = read(jdkReader(), write(jdkWriter(), expected, null), null);
        int max = maxDiff(reference, decoded);
System.err.println("write param: max diff from jdk: " + max);
        assertTrue(max <= 1, "max diff: " + max);
    }

    @Test
    void testWriteProgressive444() throws Exception {
        BufferedImage original = pattern(BufferedImage.TYPE_3BYTE_BGR);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("turbojpeg").next();
        TurboJpegImageWriteParam param = (TurboJpegImageWriteParam) writer.getDefaultWriteParam();
        param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
        param.setChromaSubsampling(TurboJpegImageWriteParam.SUBSAMPLING_444);
        param.setOptimizeHuffman(true);
        byte[] jpeg = write(writer, original, param);
        // SOF2 (progressive)
        boolean sof2 = false;
        for (int i = 0; i < jpeg.length - 1; i++) if ((jpeg[i] & 0xff) == 0xff && (jpeg[i + 1] & 0xff) == 0xc2) { sof2 = true; break; }
        assertTrue(sof2);
        assertTrue(meanDiff(original, ImageIO.read(new ByteArrayInputStream(jpeg))) < 2);
    }

    @Test
    void testSameQualityAsJdk() throws Exception {
        // the quality float is mapped the same way as the jdk writer does
        BufferedImage image = read(jdkReader(), Files.readAllBytes(erika), null);
        ImageWriter turbo = ImageIO.getImageWritersByFormatName("turbojpeg").next();
        ImageWriter jdk = jdkWriter();
        ImageWriteParam tp = turbo.getDefaultWriteParam();
        tp.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        tp.setCompressionQuality(0.9f);
        ImageWriteParam jp = jdk.getDefaultWriteParam();
        jp.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        jp.setCompressionQuality(0.9f);
        int t = write(turbo, image, tp).length;
        int j = write(jdk, image, jp).length;
System.err.println("q0.9 size: turbo: " + t + ", jdk: " + j);
        assertTrue(Math.abs(t - j) < j * 0.01);
    }

    /** {@code -Dvavix.test.bench=true} */
    @Test
    @EnabledIfSystemProperty(named = "vavix.test.bench", matches = "true")
    void bench() throws Exception {
        BufferedImage small = read(jdkReader(), Files.readAllBytes(erika), null);
        BufferedImage image = new BufferedImage(6000, 4000, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = image.createGraphics();
        g.drawImage(small, 0, 0, 6000, 4000, null);
        g.dispose();
        byte[] jpeg = write(jdkWriter(), image, null);
        double mp = 24;
        int n = 10;
        for (String name : new String[] {"jdk", "turbo"}) {
            for (int i = 0; i < 3; i++) read(name.equals("jdk") ? jdkReader() : new TurboJpegImageReaderSpi().createReaderInstance(), jpeg, null);
            long t = System.nanoTime();
            for (int i = 0; i < n; i++) read(name.equals("jdk") ? jdkReader() : new TurboJpegImageReaderSpi().createReaderInstance(), jpeg, null);
            double s = (System.nanoTime() - t) / 1e9 / n;
System.err.printf("%-5s decode: %6.1f ms, %6.1f MP/s%n", name, s * 1e3, mp / s);
            for (int i = 0; i < 3; i++) write(name.equals("jdk") ? jdkWriter() : new TurboJpegImageWriterSpi().createWriterInstance(), image, null);
            t = System.nanoTime();
            for (int i = 0; i < n; i++) write(name.equals("jdk") ? jdkWriter() : new TurboJpegImageWriterSpi().createWriterInstance(), image, null);
            s = (System.nanoTime() - t) / 1e9 / n;
System.err.printf("%-5s encode: %6.1f ms, %6.1f MP/s%n", name, s * 1e3, mp / s);
        }
    }
}
