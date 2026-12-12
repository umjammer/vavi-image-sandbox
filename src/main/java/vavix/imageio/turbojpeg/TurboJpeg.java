/*
 * Copyright (c) 2026 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavix.imageio.turbojpeg;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;


/**
 * JNA binding for the TurboJPEG 3 API of libjpeg-turbo (libturbojpeg).
 * <p>
 * Only the functions the image i/o plugin needs are mapped.
 * Enum values are taken from {@code turbojpeg.h} (libjpeg-turbo 3.x); they are
 * append-only across 3.x releases.
 * <p>
 * The library is searched in {@code jna.library.path} and the default system paths,
 * then in the usual Homebrew/{@code /usr/local} locations.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 2026/12/12 nsano initial version <br>
 */
public interface TurboJpeg extends Library {

    // enum TJINIT
    int TJINIT_COMPRESS = 0;
    int TJINIT_DECOMPRESS = 1;

    // enum TJPARAM
    int TJPARAM_STOPONWARNING = 0;
    int TJPARAM_QUALITY = 3;
    int TJPARAM_SUBSAMP = 4;
    int TJPARAM_JPEGWIDTH = 5;
    int TJPARAM_JPEGHEIGHT = 6;
    int TJPARAM_PRECISION = 7;
    int TJPARAM_COLORSPACE = 8;
    int TJPARAM_FASTUPSAMPLE = 9;
    int TJPARAM_FASTDCT = 10;
    int TJPARAM_OPTIMIZE = 11;
    int TJPARAM_PROGRESSIVE = 12;
    int TJPARAM_ARITHMETIC = 14;
    int TJPARAM_LOSSLESS = 15;

    // enum TJCS
    int TJCS_RGB = 0;
    int TJCS_YCbCr = 1;
    int TJCS_GRAY = 2;
    int TJCS_CMYK = 3;
    int TJCS_YCCK = 4;

    // enum TJSAMP
    int TJSAMP_444 = 0;
    int TJSAMP_422 = 1;
    int TJSAMP_420 = 2;
    int TJSAMP_GRAY = 3;
    int TJSAMP_440 = 4;
    int TJSAMP_411 = 5;

    // enum TJPF
    int TJPF_RGB = 0;
    int TJPF_BGR = 1;
    int TJPF_RGBX = 2;
    int TJPF_BGRX = 3;
    int TJPF_XBGR = 4;
    int TJPF_XRGB = 5;
    int TJPF_GRAY = 6;

    // enum TJERR
    int TJERR_WARNING = 0;
    int TJERR_FATAL = 1;

    /** @return handle or null */
    Pointer tj3Init(int initType);

    void tj3Destroy(Pointer handle);

    int tj3Set(Pointer handle, int param, int value);

    int tj3Get(Pointer handle, int param);

    /** @param jpegSize size_t */
    int tj3DecompressHeader(Pointer handle, Pointer jpegBuf, SizeT jpegSize);

    /** @param jpegSize size_t */
    int tj3Decompress8(Pointer handle, Pointer jpegBuf, SizeT jpegSize, Pointer dstBuf, int pitch, int pixelFormat);

    /**
     * @param jpegBuf [in/out] unsigned char **, allocated by the library when it points to null
     * @param jpegSize [in/out] size_t *
     */
    int tj3Compress8(Pointer handle, Pointer srcBuf, int width, int pitch, int height, int pixelFormat,
                     PointerByReference jpegBuf, Pointer jpegSize);

    void tj3Free(Pointer buffer);

    String tj3GetErrorStr(Pointer handle);

    int tj3GetErrorCode(Pointer handle);

    /** size_t */
    class SizeT extends com.sun.jna.IntegerType {
        public SizeT() { this(0); }
        public SizeT(long value) { super(Native.SIZE_T_SIZE, value, true); }
    }

    /** the loaded library, or null when libturbojpeg is not available */
    TurboJpeg INSTANCE = Loader.load();

    /** @return true if libturbojpeg is available */
    static boolean isAvailable() {
        return INSTANCE != null;
    }

    /** lazy loader, keeps failures quiet */
    final class Loader {

        private static final Logger logger = System.getLogger(Loader.class.getName());

        private Loader() {}

        private static TurboJpeg load() {
            for (String path : new String[] {"/opt/homebrew/opt/jpeg-turbo/lib", "/opt/homebrew/lib", "/usr/local/opt/jpeg-turbo/lib", "/usr/local/lib"}) {
                NativeLibrary.addSearchPath("turbojpeg", path);
            }
            try {
                TurboJpeg lib = Native.load("turbojpeg", TurboJpeg.class);
                // check tj3 api exists (libjpeg-turbo >= 3.0)
                Pointer h = lib.tj3Init(TJINIT_DECOMPRESS);
                if (h == null) {
                    throw new IllegalStateException("tj3Init failed");
                }
                lib.tj3Destroy(h);
logger.log(Level.DEBUG, "libturbojpeg loaded");
                return lib;
            } catch (Throwable t) {
logger.log(Level.DEBUG, "libturbojpeg (>= 3.0) is not available: " + t);
                return null;
            }
        }
    }
}
