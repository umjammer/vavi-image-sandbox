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
import vavi.util.StringUtil;


/**
 * DHT.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (umjammer)
 * @version 0.00 2015/12/17 umjammer initial version <br>
 */
public class DQT extends Segment {

    public DQT() {
        super("DQT");
    }

    public String toString() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(type);
            sb.append(", ");
            sb.append(size);
            sb.append('\n');

            DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
            int pq_tq = dis.readUnsignedByte();
            sb.append("    Pq: "); // quantization table precision 0: 8bit, 1: 16bit, usually 8bit
            sb.append((pq_tq & 0xf0) >> 4);
            sb.append('\n');
            sb.append("    Tq: "); // quantization table number, one of 0 to 3
            sb.append(pq_tq & 0x0f);
            sb.append('\n');
            sb.append(StringUtil.getDump(data, 1, data.length - 1)); // quantization table, 64 quantization coefficients are recorded

            return sb.toString();
        } catch (IOException e) {
            e.printStackTrace(System.err);
            assert false;
            return null;
        }
    }

}
