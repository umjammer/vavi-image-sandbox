/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.imageio.turbojpeg;

import java.awt.color.ColorSpace;
import java.awt.image.ColorModel;
import java.awt.image.IndexColorModel;
import java.util.Locale;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.spi.ImageWriterSpi;
import javax.imageio.spi.ServiceRegistry;
import javax.imageio.stream.ImageOutputStream;


/**
 * TurboJpegImageWriterSpi.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 * @see TurboJpegSpiSupport
 */
public class TurboJpegImageWriterSpi extends ImageWriterSpi {

    public TurboJpegImageWriterSpi() {
        super(TurboJpegSpiSupport.vendorName,
              TurboJpegSpiSupport.version,
              TurboJpegSpiSupport.names,
              TurboJpegSpiSupport.suffixes,
              TurboJpegSpiSupport.mimeTypes,
              TurboJpegImageWriter.class.getName(),
              new Class<?>[] {ImageOutputStream.class},
              new String[] {TurboJpegImageReaderSpi.class.getName()},
              false, null, null, null, null,
              false, null, null, null, null);
    }

    @Override
    public String getDescription(Locale locale) {
        return "JPEG Image Writer (libjpeg-turbo)";
    }

    @Override
    public boolean canEncodeImage(ImageTypeSpecifier type) {
        if (!TurboJpeg.isAvailable()) {
            return false;
        }
        ColorModel cm = type.getColorModel();
        int csType = cm.getColorSpace().getType();
        return cm instanceof IndexColorModel || csType == ColorSpace.TYPE_RGB || csType == ColorSpace.TYPE_GRAY;
    }

    @Override
    public ImageWriter createWriterInstance(Object extension) {
        return new TurboJpegImageWriter(this);
    }

    @Override
    public void onRegistration(ServiceRegistry registry, Class<?> category) {
        TurboJpegSpiSupport.onRegistration(registry, ImageWriterSpi.class, this);
    }
}
