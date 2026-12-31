package dev.slatetv.iconpack;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.nio.charset.StandardCharsets;

/**
 * Pure-Java, zero-dependency QR Code encoder (Versions 1..6, Byte mode, ECC Level L).
 * Handles URLs up to 134 bytes (plenty for http://192.168.x.x:8765/?pin=1234&mode=icon).
 */
public final class QrCodeGenerator {

    // Total data codewords and ECC codewords per version (Level L, single block for v1..v5, 2 blocks for v6)
    private static final int[] TOTAL_CODEWORDS = {0, 26, 44, 70, 100, 134, 172};
    private static final int[] DATA_CODEWORDS  = {0, 19, 34, 55,  80, 108, 136};
    private static final int[] ECC_PER_BLOCK   = {0,  7, 10, 15,  20,  26,  18};
    private static final int[] NUM_BLOCKS      = {0,  1,  1,  1,   1,   1,   2};
    private static final int[] ALIGN_CENTER    = {0, -1, 18, 22,  26,  30,  34};

    // Format info bits (precomputed for ECC Level L (01) + masks 0..7 with BCH + XOR 0x5412)
    private static final int[] FORMAT_BITS = {
            0x77C4, 0x72F3, 0x7DAA, 0x789D, 0x662F, 0x6318, 0x6C41, 0x6976
    };

    private QrCodeGenerator() {}

    public static Bitmap renderBitmap(String text, int targetSizePx) {
        boolean[][] matrix = encode(text);
        int modules = matrix.length;
        int quiet = 4;
        int total = modules + quiet * 2;
        int scale = Math.max(1, targetSizePx / total);
        int size = total * scale;

        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[size * size];
        int white = Color.WHITE;
        int black = Color.parseColor("#0F141D");

        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = white;
        }
        for (int y = 0; y < modules; y++) {
            for (int x = 0; x < modules; x++) {
                if (matrix[y][x]) {
                    int px0 = (x + quiet) * scale;
                    int py0 = (y + quiet) * scale;
                    for (int dy = 0; dy < scale; dy++) {
                        int rowOffset = (py0 + dy) * size + px0;
                        for (int dx = 0; dx < scale; dx++) {
                            pixels[rowOffset + dx] = black;
                        }
                    }
                }
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size);
        return bmp;
    }

    /** Encode UTF-8 string into a QR boolean matrix [row][col] (true = dark module). */
    public static boolean[][] encode(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int version = pickVersion(bytes.length);
        int dataLen = DATA_CODEWORDS[version];
        int eccPerBlock = ECC_PER_BLOCK[version];
        int blocks = NUM_BLOCKS[version];

        byte[] data = buildDataCodewords(bytes, dataLen);
        byte[] stream = interleaveWithEcc(data, blocks, eccPerBlock);

        int size = 17 + version * 4;
        boolean[][] best = null;
        int bestPenalty = Integer.MAX_VALUE;

        for (int mask = 0; mask < 8; mask++) {
            boolean[][] m = new boolean[size][size];
            boolean[][] reserved = new boolean[size][size];
            placeFunctionPatterns(m, reserved, version);
            placeDataBits(m, reserved, stream);
            applyMask(m, reserved, mask);
            placeFormatBits(m, mask);
            int p = penaltyScore(m);
            if (p < bestPenalty) {
                bestPenalty = p;
                best = m;
            }
        }
        return best;
    }

    private static int pickVersion(int byteLen) {
        // Byte mode header = 4 mode bits + 8 length bits + 4 terminator = 16 bits = 2 bytes overhead
        for (int v = 1; v <= 6; v++) {
            if (byteLen + 2 <= DATA_CODEWORDS[v]) {
                return v;
            }
        }
        throw new IllegalArgumentException("QR payload too long: " + byteLen + " bytes");
    }

    private static byte[] buildDataCodewords(byte[] input, int capacityBytes) {
        int totalBits = capacityBytes * 8;
        int[] bits = new int[totalBits];
        int pos = 0;

        // Mode indicator: Byte (0100)
        pos = appendBits(bits, pos, 0b0100, 4);
        // Character count indicator (8 bits for versions 1..9)
        pos = appendBits(bits, pos, input.length, 8);
        for (byte b : input) {
            pos = appendBits(bits, pos, b & 0xFF, 8);
        }
        // Terminator (up to 4 zero bits)
        int term = Math.min(4, totalBits - pos);
        pos += term;
        // Pad to byte boundary
        int rem = pos % 8;
        if (rem != 0) pos += (8 - rem);

        byte[] out = new byte[capacityBytes];
        for (int i = 0; i < pos / 8; i++) {
            int val = 0;
            for (int b = 0; b < 8; b++) {
                val = (val << 1) | bits[i * 8 + b];
            }
            out[i] = (byte) val;
        }
        // Pad codewords alternating 0xEC, 0x11
        boolean alt = false;
        for (int i = pos / 8; i < capacityBytes; i++) {
            out[i] = (byte) (alt ? 0x11 : 0xEC);
            alt = !alt;
        }
        return out;
    }

    private static int appendBits(int[] bits, int pos, int value, int count) {
        for (int i = count - 1; i >= 0; i--) {
            bits[pos++] = (value >>> i) & 1;
        }
        return pos;
    }

    private static byte[] interleaveWithEcc(byte[] data, int blocks, int eccLen) {
        int blockDataLen = data.length / blocks;
        byte[][] dataBlocks = new byte[blocks][blockDataLen];
        byte[][] eccBlocks = new byte[blocks][eccLen];

        int[] gen = rsGenerator(eccLen);
        for (int b = 0; b < blocks; b++) {
            System.arraycopy(data, b * blockDataLen, dataBlocks[b], 0, blockDataLen);
            eccBlocks[b] = rsComputeEcc(dataBlocks[b], gen, eccLen);
        }

        byte[] result = new byte[data.length + blocks * eccLen];
        int idx = 0;
        for (int i = 0; i < blockDataLen; i++) {
            for (int b = 0; b < blocks; b++) {
                result[idx++] = dataBlocks[b][i];
            }
        }
        for (int i = 0; i < eccLen; i++) {
            for (int b = 0; b < blocks; b++) {
                result[idx++] = eccBlocks[b][i];
            }
        }
        return result;
    }

    // GF(256) multiplication with primitive polynomial 0x11D
    private static int gfMul(int a, int b) {
        int res = 0;
        for (int i = 0; i < 8; i++) {
            if ((b & 1) != 0) res ^= a;
            boolean carry = (a & 0x80) != 0;
            a = (a << 1) & 0xFF;
            if (carry) a ^= 0x1D;
            b >>>= 1;
        }
        return res;
    }

    private static int[] rsGenerator(int degree) {
        int[] poly = new int[degree];
        poly[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < degree; j++) {
                poly[j] = gfMul(poly[j], root);
                if (j + 1 < degree) {
                    poly[j] ^= poly[j + 1];
                }
            }
            root = gfMul(root, 0x02);
        }
        return poly;
    }

    private static byte[] rsComputeEcc(byte[] data, int[] gen, int degree) {
        int[] rem = new int[degree];
        for (byte datum : data) {
            int factor = (datum & 0xFF) ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, degree - 1);
            rem[degree - 1] = 0;
            for (int j = 0; j < degree; j++) {
                rem[j] ^= gfMul(gen[j], factor);
            }
        }
        byte[] out = new byte[degree];
        for (int i = 0; i < degree; i++) out[i] = (byte) rem[i];
        return out;
    }

    private static void placeFunctionPatterns(boolean[][] m, boolean[][] res, int version) {
        int n = m.length;
        // Finder patterns (3 corners) + separators
        placeFinder(m, res, 0, 0);
        placeFinder(m, res, n - 7, 0);
        placeFinder(m, res, 0, n - 7);

        // Alignment pattern (version >= 2)
        int ac = ALIGN_CENTER[version];
        if (ac > 0) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    int dist = Math.max(Math.abs(dx), Math.abs(dy));
                    setFunc(m, res, ac + dx, ac + dy, dist != 1);
                }
            }
        }

        // Timing patterns
        for (int i = 8; i < n - 8; i++) {
            boolean dark = (i % 2 == 0);
            if (!res[6][i]) setFunc(m, res, i, 6, dark);
            if (!res[i][6]) setFunc(m, res, 6, i, dark);
        }

        // Dark module
        setFunc(m, res, 8, n - 8, true);

        // Reserve format info areas
        for (int i = 0; i <= 8; i++) {
            if (!res[8][i]) res[8][i] = true;
            if (!res[i][8]) res[i][8] = true;
        }
        for (int i = n - 8; i < n; i++) {
            res[8][i] = true;
        }
        for (int i = n - 7; i < n; i++) {
            res[i][8] = true;
        }
    }

    private static void placeFinder(boolean[][] m, boolean[][] res, int ox, int oy) {
        int n = m.length;
        for (int dy = -1; dy <= 7; dy++) {
            for (int dx = -1; dx <= 7; dx++) {
                int x = ox + dx;
                int y = oy + dy;
                if (x < 0 || y < 0 || x >= n || y >= n) continue;
                boolean in7 = (dx >= 0 && dx <= 6 && dy >= 0 && dy <= 6);
                boolean dark = false;
                if (in7) {
                    int d = Math.max(Math.abs(dx - 3), Math.abs(dy - 3));
                    dark = (d != 2);
                }
                setFunc(m, res, x, y, dark);
            }
        }
    }

    private static void setFunc(boolean[][] m, boolean[][] res, int x, int y, boolean dark) {
        m[y][x] = dark;
        res[y][x] = true;
    }

    private static void placeDataBits(boolean[][] m, boolean[][] res, byte[] stream) {
        int n = m.length;
        int bitIdx = 0;
        int totalBits = stream.length * 8;
        boolean upward = true;

        for (int right = n - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int step = 0; step < n; step++) {
                int y = upward ? (n - 1 - step) : step;
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    if (!res[y][x]) {
                        boolean dark = false;
                        if (bitIdx < totalBits) {
                            int byteVal = stream[bitIdx >>> 3] & 0xFF;
                            dark = ((byteVal >>> (7 - (bitIdx & 7))) & 1) == 1;
                            bitIdx++;
                        }
                        m[y][x] = dark;
                    }
                }
            }
            upward = !upward;
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] res, int mask) {
        int n = m.length;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (res[y][x]) continue;
                boolean invert;
                switch (mask) {
                    case 0: invert = (y + x) % 2 == 0; break;
                    case 1: invert = y % 2 == 0; break;
                    case 2: invert = x % 3 == 0; break;
                    case 3: invert = (y + x) % 3 == 0; break;
                    case 4: invert = (y / 2 + x / 3) % 2 == 0; break;
                    case 5: invert = ((y * x) % 2) + ((y * x) % 3) == 0; break;
                    case 6: invert = (((y * x) % 2) + ((y * x) % 3)) % 2 == 0; break;
                    default: invert = (((y + x) % 2) + ((y * x) % 3)) % 2 == 0; break;
                }
                if (invert) m[y][x] = !m[y][x];
            }
        }
    }

    private static void placeFormatBits(boolean[][] m, int mask) {
        int n = m.length;
        int bits = FORMAT_BITS[mask];

        // Around top-left finder
        for (int i = 0; i <= 5; i++) m[i][8] = bit(bits, i);
        m[7][8] = bit(bits, 6);
        m[8][8] = bit(bits, 7);
        m[8][7] = bit(bits, 8);
        for (int i = 9; i < 15; i++) m[8][14 - i] = bit(bits, i);

        // Split across bottom-left and top-right finders
        for (int i = 0; i < 8; i++) m[8][n - 1 - i] = bit(bits, i);
        for (int i = 8; i < 15; i++) m[n - 15 + i][8] = bit(bits, i);
    }

    private static boolean bit(int val, int idx) {
        return ((val >>> idx) & 1) == 1;
    }

    private static int penaltyScore(boolean[][] m) {
        int n = m.length;
        int score = 0;
        // Rule 1: adjacent same-color runs in rows & cols
        for (int y = 0; y < n; y++) {
            int run = 1;
            for (int x = 1; x < n; x++) {
                if (m[y][x] == m[y][x - 1]) {
                    run++;
                } else {
                    if (run >= 5) score += 3 + (run - 5);
                    run = 1;
                }
            }
            if (run >= 5) score += 3 + (run - 5);
        }
        for (int x = 0; x < n; x++) {
            int run = 1;
            for (int y = 1; y < n; y++) {
                if (m[y][x] == m[y - 1][x]) {
                    run++;
                } else {
                    if (run >= 5) score += 3 + (run - 5);
                    run = 1;
                }
            }
            if (run >= 5) score += 3 + (run - 5);
        }
        // Rule 2: 2x2 blocks
        for (int y = 0; y < n - 1; y++) {
            for (int x = 0; x < n - 1; x++) {
                boolean c = m[y][x];
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) {
                    score += 3;
                }
            }
        }
        return score;
    }
}
