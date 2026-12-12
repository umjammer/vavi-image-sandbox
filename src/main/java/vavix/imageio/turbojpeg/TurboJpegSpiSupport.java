/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.imageio.turbojpeg;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.spi.ImageReaderWriterSpi;
import javax.imageio.spi.ServiceRegistry;


/**
 * Common things for the reader/writer spis.
 * <p>
 * system property
 * <ul>
 * <li>{@code vavix.imageio.turbojpeg.preferred} ... "false" not to order this plugin before the JDK's
 * JPEG plugin (default "true"). this plugin is still available by the format name "turbojpeg".</li>
 * </ul>
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 */
final class TurboJpegSpiSupport {

    private static final Logger logger = System.getLogger(TurboJpegSpiSupport.class.getName());

    private TurboJpegSpiSupport() {}

    static final String vendorName = "vavi";
    static final String version = "1.0";
    static final String[] names = {"turbojpeg", "jpeg", "JPEG", "jpg", "JPG", "jfif", "JFIF"};
    static final String[] suffixes = {"jpg", "jpeg"};
    static final String[] mimeTypes = {"image/jpeg"};

    /** jdk's built-in jpeg plugin package */
    private static final String JDK_JPEG_PACKAGE = "com.sun.imageio.plugins.jpeg.";

    /**
     * deregisters the spi when libturbojpeg is not available,
     * otherwise orders it before the JDK's JPEG plugin.
     */
    static <T extends ImageReaderWriterSpi> void onRegistration(ServiceRegistry registry, Class<T> category, T self) {
        if (!TurboJpeg.isAvailable()) {
logger.log(Level.DEBUG, "libturbojpeg is not available, deregister " + self.getClass().getName());
            registry.deregisterServiceProvider(self, category);
            return;
        }
        if (!Boolean.parseBoolean(System.getProperty("vavix.imageio.turbojpeg.preferred", "true"))) {
            return;
        }
        List<T> others = new ArrayList<>();
        registry.getServiceProviders(category, false).forEachRemaining(others::add);
        for (T other : others) {
            if (other != self && other.getClass().getName().startsWith(JDK_JPEG_PACKAGE)) {
                registry.setOrdering(category, self, other);
logger.log(Level.DEBUG, self.getClass().getName() + " is ordered before " + other.getClass().getName());
            }
        }
    }
}
