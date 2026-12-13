/*
 * Copyright (c) 2006 by Naohide Sano, All rights reserved.
 *
 * Programmed by Naohide Sano
 */

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import vavi.util.StringUtil;


/**
 * DumpJpeg. jpeg analyzer.
 *
 * @author <a href="mailto:umjammer@gmail.com">Naohide Sano</a> (nsano)
 * @version 0.00 060322 nsano initial version <br>
 */
public class DumpJpeg {

    /** */
    public static void main(String[] args) throws Exception {
         new DumpJpeg(args[0]);
    }

    /** */
    static final Map<Integer, String> markers = new HashMap<>() {{
        put(0x01, "TEM"); // temporary marker (arithmetic coding)
        put(0xc0, "SOF0"); // baseline DCT compression
        put(0xc1, "SOF1"); // progressive DCT compression
        put(0xc2, "SOF2");
        put(0xc3, "SOF3");
        put(0xc4, "DHT"); // information of the Huffman table made for encoding values computed by DCT
        put(0xc5, "SOF5");
        put(0xc6, "SOF6");
        put(0xc7, "SOF7");
        put(0xc8, "JPG");
        put(0xc9, "SOF9");
        put(0xca, "SOF10");
        put(0xcb, "SOF11");
        put(0xcc, "DAC");
        put(0xcd, "SOF13");
        put(0xce, "SOF14");
        put(0xcf, "SOF15");
//      put(0xd8, "SOI");
//      put(0xd9, "EOI");
//      put(0xda, "SOS"); // Start of Scan (Required)
        put(0xdb, "DQT"); // quantization table definition (Required)
        put(0xdc, "DNL"); // number of lines definition
        put(0xdd, "DRI"); // defines the restart interval of the image (Option)
        put(0xde, "DHP"); // Huffman table definition
        put(0xdf, "EXP"); // expand segment
        put(0xe0, "APP0"); // resolution information etc. (Option)
        put(0xe1, "APP1"); // application marker segment (Option)
        put(0xe2, "APP2"); // (Option)
        put(0xee, "APP14"); // (Option)
        put(0xef, "APP15"); // (Option)
        put(0xf0, "JPG0"); // reserved for JPEG extensions
        put(0xf1, "APP1"); //
        put(0xfd, "JPG13"); //
        put(0xfe, "COM"); // comment marker (Option)
    }};

    DumpJpeg(String file) throws IOException {
System.err.println(file);
        InputStream is = new BufferedInputStream(new FileInputStream(file));
        DataInputStream dis = new DataInputStream(is);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        List<Segment> segments = new ArrayList<>();

        boolean inStream = false;
end:
        while (true) {
            int c;
            try {
                c = dis.readUnsignedByte();
            } catch (EOFException e) {
                if (inStream) {
                    System.err.println("EOI  : *** NOT FOUND ***");
                }
                break;
            }
            if (c == 0xff) {
                Segment segment = null;
                c = dis.readUnsignedByte();
//System.err.printf("%02X :", c);
                if (markers.containsKey(c)) {
                    // format II
                    segment = readSegment(dis, markers.get(c));
                } else {
                    // format I
                    switch (c) {
                    case 0x00: // 0xff
                        if (inStream) {
                            baos.write(0xff);
                        } else {
                            assert false : "[ff 00] at out of stream";
                        }
                        continue end;
                    case 0xd8: // SOI
                        segment = new Segment("SOI");
                        break;
                    case 0xd9: // EOI
                        segment = new Segment("EOI");
                        inStream = false;
System.err.printf("rest: %d bytes\n", dis.available());
System.err.printf("data: %d bytes\n", baos.size());
                        break end;
                    case 0xd0: // RSTm restart marker (Option)
                    case 0xd1:
                    case 0xd2:
                    case 0xd3:
                    case 0xd4:
                    case 0xd5:
                    case 0xd6:
                    case 0xd7:
                        segment = new Segment("RST" + (c - 0xd0));
                        break;
                    case 0xda: // Start of Scan
                        segment = readSegment(dis, "SOS");
                        inStream = true;
                        break;
                    case 0xff: //
                        System.err.println("FF FF: undefined");
                        break;
                    default:
                        segment = readSegment(dis, String.format("FF %02X", c));
                        break;
                    }
                }
                segments.add(segment);
            } else if (inStream) {
                baos.write(c);
            } else {
                assert false : String.format("bad placed data: %02X", c);
            }
        }

        System.err.println();
        for (Segment segment : segments) {
            System.err.println(segment);
        }
    }

    static class Segment {
        final String type;
        final int size;
        final byte[] data;
        Segment(String type) {
            this.type = type;
            this.size = 0;
            this.data = null;
System.err.printf("%-5s: format I\n", type);
        }
        Segment(String type, int size, byte[] data) {
            this.type = type;
            this.size = size;
            this.data = data;
System.err.printf("%-5s: format II : %5d\n", type, size + 2);
        }
        public String toString() {
            try {
                StringBuilder sb = new StringBuilder();
                sb.append(type);
                sb.append(", ");
                sb.append(size);
                sb.append('\n');
                switch (type) {
                case "APP0": {
                    DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
                    int c1 = dis.readUnsignedByte();
                    int c2 = dis.readUnsignedByte();
                    int c3 = dis.readUnsignedByte();
                    int c4 = dis.readUnsignedByte();
                    int c5 = dis.readUnsignedByte();
                    sb.append("  ID: "); // the ASCII string "JFIF" with null termination

                    sb.append((char) c1);
                    sb.append((char) c2);
                    sb.append((char) c3);
                    sb.append((char) c4);
                    sb.append('#');
                    sb.append(c5);
                    sb.append('\n');
                    int formatVersion = dis.readUnsignedShort();
                    sb.append("  Ver: "); // JFIF version

                    sb.append(formatVersion);
                    sb.append('\n');
                    int unit = dis.readUnsignedByte();
                    sb.append("  U: "); // resolution unit (0: no unit, represents aspect ratio, 1: dpi, 2: dpcm)

                    sb.append(unit);
                    sb.append('\n');
                    int horizontalDencity = dis.readUnsignedShort();
                    sb.append("  Xd: "); // horizontal resolution

                    sb.append(horizontalDencity);
                    sb.append('\n');
                    int verticalDencity = dis.readUnsignedShort();
                    sb.append("  Yd: "); // vertical resolution

                    sb.append(verticalDencity);
                    sb.append('\n');
                    int thambnailWidth = dis.readUnsignedByte();
                    sb.append("  Xt: "); // thumbnail horizontal size

                    sb.append(thambnailWidth);
                    sb.append('\n');
                    int thambnailHeight = dis.readUnsignedByte();
                    sb.append("  Yt: "); // thumbnail vertical size

                    sb.append(thambnailHeight);
                    sb.append('\n');
                    break;
                }
                case "COM":
                    sb.append(StringUtil.getDump(data, 1, data.length - 1));
                    break;
                case "SOF0": {
                    DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
                    int samplingPrecision = dis.readUnsignedByte();
                    sb.append("  P: "); // number of components

                    sb.append(samplingPrecision);
                    sb.append('\n');
                    int verticalSize = dis.readUnsignedShort();
                    sb.append("  Y: "); // image vertical size

                    sb.append(verticalSize);
                    sb.append('\n');
                    int horizontalSize = dis.readUnsignedShort();
                    sb.append("  X: "); // image horizontal size

                    sb.append(horizontalSize);
                    sb.append('\n');
                    int samplingCount = dis.readUnsignedByte();
                    sb.append("  Nf: "); // number of components

                    sb.append(samplingCount);
                    sb.append('\n');
                    for (int i = 0; i < samplingCount; i++) {
                        int article = dis.readUnsignedByte();
                        sb.append("    C").append(i + 1).append(": "); // component ID
                        sb.append(article);
                        sb.append('\n');
                        int factor = dis.readUnsignedByte();
                        sb.append("    H").append(i + 1).append(": "); // horizontal sampling value
                        sb.append((factor & 0xf0) >> 4);
                        sb.append('\n');
                        sb.append("    V").append(i + 1).append(": "); // vertical sampling value
                        sb.append(factor & 0x0f);
                        sb.append('\n');
                        int tableSelector = dis.readUnsignedByte();
                        sb.append("    Tq").append(i + 1).append(": "); // corresponding quantization table number
                        sb.append(tableSelector);
                        sb.append('\n');
                    }
                    break;
                }
                case "SOS": {
                    DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
                    int nsCount = dis.readUnsignedByte();
                    sb.append("  Ns: "); // number of components

                    sb.append(nsCount);
                    sb.append('\n');
                    for (int i = 0; i < nsCount; i++) {
                        int cs = dis.readUnsignedByte();
                        sb.append("    Cs").append(i + 1).append(": "); // component ID
                        sb.append(cs);
                        sb.append('\n');
                        int td_ta = dis.readUnsignedByte();
                        sb.append("    Ta").append(i + 1).append(": "); // DC component Huffman table number
                        sb.append((td_ta & 0xf0) >> 4);
                        sb.append('\n');
                        sb.append("    Td").append(i + 1).append(": "); // AC component Huffman table number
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
                    break;
                }
                case "DQT": {
                    DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
                    int pq_tq = dis.readUnsignedByte();
                    sb.append("    Pq: "); // quantization table precision 0: 8bit, 1: 16bit, usually 8bit

                    sb.append((pq_tq & 0xf0) >> 4);
                    sb.append('\n');
                    sb.append("    Tq: "); // quantization table number, one of 0 to 3

                    sb.append(pq_tq & 0x0f);
                    sb.append('\n');
                    sb.append(StringUtil.getDump(data, 1, data.length - 1)); // quantization table, 64 quantization coefficients are recorded

                    break;
                }
                case "DHT": {
                    DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
                    int tc_th = dis.readUnsignedByte();
                    sb.append("    Tc: "); // Huffman table class 0: DC component, 1: AC component

                    sb.append((tc_th & 0xf0) >> 4);
                    sb.append('\n');
                    sb.append("    Th: "); // Huffman table number, one of 0 to 3

                    sb.append(tc_th & 0x0f);
                    sb.append('\n');
                    int[] l = new int[16];
                    int c = 0;
                    for (int i = 0; i < 16; i++) {
                        l[i] = dis.readUnsignedByte();
                        sb.append("    L").append(i + 1).append(": "); // Huffman table bit distribution counts
                        sb.append(l[i]);
                        sb.append('\t');
                        for (int j = 0; j < Math.min(16, l[i]); j++) {
                            // Huffman table definition data
                            // DC component data bit count
                            // AC component upper 4 bits run length
                            // lower 4 bits data bit count
                            sb.append(String.format("%02X ", data[17 + c + j]));
                        }
                        if (l[i] > 16) {
                            sb.append("...");
                        }
                        sb.append('\n');
                        c += l[i];
                    }
                    break;
                }
                case "APP1": {
                    DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
                    sb.append(StringUtil.getDump(dis));
                    sb.append('\n');
                    break;
                }
                default:
                    break;
                }
                return sb.toString();
            } catch (IOException e) {
                e.printStackTrace(System.err);
                assert false;
                return null;
            }
        }
    }

    Segment readSegment(DataInputStream dis, String type) throws IOException {
        int size = dis.readUnsignedShort();
        byte[] data = new byte[size - 2];
        dis.readFully(data);
        Segment segment = new Segment(type, size - 2, data);
        return segment;
    }
}
