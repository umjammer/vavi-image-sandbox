/*
 * Copyright (c) 2015 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

package vavi.awt.image.jpeg.segment;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;

import vavi.awt.image.jpeg.Segment;


/**
 * DHT. 
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (umjammer)
 * @version 0.00 2015/12/17 umjammer initial version <br>
 */
public class SOS extends Segment {

    public SOS() {
        super("SOS");
    }

    public String toString() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(type);
            sb.append(", ");
            sb.append(size);
            sb.append('\n');

            DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
            int nsCount = dis.readUnsignedByte();
            sb.append("  Ns: "); // number of components
            sb.append(nsCount);
            sb.append('\n');
            for (int i = 0; i < nsCount; i++) {
                int cs = dis.readUnsignedByte();
                sb.append("    Cs" + (i + 1) + ": "); // component ID
                sb.append(cs);
                sb.append('\n');
                int td_ta = dis.readUnsignedByte();
                sb.append("    Ta" + (i + 1) + ": "); // DC component Huffman table number
                sb.append((td_ta & 0xf0) >> 4);
                sb.append('\n');
                sb.append("    Td" + (i + 1) + ": "); // AC component Huffman table number
                sb.append(td_ta & 0x0f);
                sb.append('\n');
            }
            int ss = dis.readUnsignedByte();
            sb.append("    Ss: "); // quantized coefficient start number
            sb.append(ss);
            sb.append('\n');
            int se = dis.readUnsignedByte();
            sb.append("    Se: "); // quantized coefficient end number
            sb.append(se);
            sb.append('\n');
            int a = dis.readUnsignedByte();
            sb.append("    Ah: "); // shift of coefficient value splitting from the previous scan (0 for the first scan)
            sb.append((a & 0xf0) >> 4);
            sb.append('\n');
            sb.append("    Al: "); // shift of coefficient value splitting (0 for the last scan)
            sb.append(a & 0x0f);
            sb.append('\n');

            return sb.toString();
        } catch (IOException e) {
            e.printStackTrace(System.err);
            assert false;
            return null;
        }
    }
}
