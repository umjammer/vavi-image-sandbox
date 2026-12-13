/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.imageio.turbojpeg;

import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageReader;
import javax.imageio.spi.ImageReaderSpi;
import javax.imageio.spi.ServiceRegistry;
import javax.imageio.stream.ImageInputStream;


/**
 * TurboJpegImageReaderSpi.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 * @see TurboJpegSpiSupport
 */
public class TurboJpegImageReaderSpi extends ImageReaderSpi {

    public TurboJpegImageReaderSpi() {
        super(TurboJpegSpiSupport.vendorName,
              TurboJpegSpiSupport.version,
              TurboJpegSpiSupport.names,
              TurboJpegSpiSupport.suffixes,
              TurboJpegSpiSupport.mimeTypes,
              TurboJpegImageReader.class.getName(),
              new Class<?>[] {ImageInputStream.class},
              new String[] {TurboJpegImageWriterSpi.class.getName()},
              false, null, null, null, null,
              false, null, null, null, null);
    }

    @Override
    public String getDescription(Locale locale) {
        return "JPEG Image Reader (libjpeg-turbo)";
    }

    @Override
    public boolean canDecodeInput(Object source) throws IOException {
        if (!TurboJpeg.isAvailable() || !(source instanceof ImageInputStream iis)) {
            return false;
        }
        iis.mark();
        try {
            // SOI and the next marker
            return iis.read() == 0xff && iis.read() == 0xd8 && iis.read() == 0xff;
        } finally {
            iis.reset();
        }
    }

    @Override
    public ImageReader createReaderInstance(Object extension) {
        return new TurboJpegImageReader(this);
    }

    @Override
    public void onRegistration(ServiceRegistry registry, Class<?> category) {
        TurboJpegSpiSupport.onRegistration(registry, ImageReaderSpi.class, this);
    }
}
