package com.regta3.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Reads the installed PC radar textures without altering the game's archives. */
final class RadarMapAssets {
    private static final int TILE = 128;
    private static final int SECTOR = 2048;
    private static final int MAX_TXD_BYTES = 16 * 1024 * 1024;
    private static final int OPAQUE = 0xff000000;

    final Bitmap map;
    final Map<String, Bitmap> icons;

    private RadarMapAssets(Bitmap map, Map<String, Bitmap> icons) {
        this.map = map;
        this.icons = icons;
    }

    static RadarMapAssets load(File game, Title title) throws IOException, InterruptedException {
        boolean embedded = title == Title.SA;
        int grid = embedded ? 12 : 8;
        File imageFile = GameFolders.resolveCaseInsensitive(game, "models/gta3.img");
        File indexFile = embedded ? imageFile : GameFolders.resolveCaseInsensitive(game, "models/gta3.dir");
        if (imageFile == null || indexFile == null) {
            throw new IOException("Missing radar archive");
        }
        Bitmap map = Bitmap.createBitmap(grid * TILE, grid * TILE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(map);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        byte[] entryName = new byte[24];
        boolean[] loaded = new boolean[grid * grid];
        int tiles = 0;
        // IMG v2 embeds the index. Keep separate file positions for index and tile reads.
        try (DataInputStream directory = new DataInputStream(new BufferedInputStream(new FileInputStream(indexFile)));
             RandomAccessFile image = new RandomAccessFile(imageFile, "r")) {
            long entries = indexFile.length() / 32;
            if (embedded) {
                if (directory.readInt() != 0x56455232) { // VER2
                    throw new IOException("Expected a San Andreas PC archive");
                }
                entries = Integer.reverseBytes(directory.readInt());
                if (entries < 0 || entries > (indexFile.length() - 8) / 32) {
                    throw new IOException("Invalid radar directory length");
                }
            }
            for (long entry = 0; entry < entries && tiles < loaded.length; entry++) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException();
                }
                long offset = Integer.toUnsignedLong(Integer.reverseBytes(directory.readInt())) * SECTOR;
                int sizes = Integer.reverseBytes(directory.readInt());
                long sectors = embedded ? (sizes & 0xffff) : Integer.toUnsignedLong(sizes);
                long length = sectors * SECTOR;
                directory.readFully(entryName);
                String name = name(entryName).toLowerCase(Locale.ROOT);
                if ((name.length() != 11 && !(embedded && name.length() == 12))
                        || !name.startsWith("radar") || !name.endsWith(".txd")) {
                    continue;
                }
                String texture = name.substring(0, name.length() - 4);
                int index;
                try {
                    index = Integer.parseInt(texture.substring(5));
                } catch (NumberFormatException ignored) {
                    continue;
                }
                if (index < 0 || index >= loaded.length || loaded[index] || length > MAX_TXD_BYTES
                        || offset + length > image.length()) {
                    continue;
                }
                image.seek(offset);
                Bitmap tile = textures(read(image, (int) length)).get(texture);
                if (tile != null) {
                    int x = index % grid * TILE;
                    int y = index / grid * TILE;
                    canvas.drawBitmap(tile, null, new Rect(x, y, x + TILE, y + TILE), paint);
                    tile.recycle();
                    loaded[index] = true;
                    tiles++;
                }
            }
        }
        if (tiles != grid * grid) {
            throw new IOException("Incomplete radar texture set (" + tiles + "/" + loaded.length + ")");
        }

        Map<String, Bitmap> icons = new HashMap<>();
        File hudFile = GameFolders.resolveCaseInsensitive(game, "models/hud.txd");
        if (hudFile == null) return new RadarMapAssets(map, icons);
        try (RandomAccessFile hud = new RandomAccessFile(hudFile, "r")) {
            if (hud.length() <= MAX_TXD_BYTES) {
                icons = textures(read(hud, (int) hud.length()));
            }
        } catch (IOException e) {
            Log.w("SecondaryMap", "Could not read HUD textures", e);
        }
        return new RadarMapAssets(map, icons);
    }

    private static String name(byte[] bytes) {
        int length = 0;
        while (length < bytes.length && bytes[length] != 0) {
            length++;
        }
        return new String(bytes, 0, length, StandardCharsets.US_ASCII);
    }

    private static ByteBuffer read(RandomAccessFile file, int length) throws IOException {
        byte[] bytes = new byte[length];
        file.readFully(bytes);
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static Map<String, Bitmap> textures(ByteBuffer data) {
        Map<String, Bitmap> result = new HashMap<>();
        if (data.remaining() < 12 || data.getInt(0) != 0x16) {
            return result;
        }
        int end = chunkEnd(data, 0, data.limit());
        for (int child = 12; child >= 12 && child + 12 <= end; ) {
            int next = chunkEnd(data, child, end);
            if (next < 0) {
                break;
            }
            if (data.getInt(child) == 0x15 && next >= child + 24 && data.getInt(child + 12) == 1) {
                int nativeEnd = chunkEnd(data, child + 12, next);
                if (nativeEnd >= child + 112) {
                    decode(data, child + 24, nativeEnd, result);
                }
            }
            child = next;
        }
        return result;
    }

    private static int chunkEnd(ByteBuffer data, int start, int limit) {
        int length = data.getInt(start + 4);
        return length >= 0 && length <= limit - start - 12 ? start + 12 + length : -1;
    }

    private static void decode(ByteBuffer data, int start, int end, Map<String, Bitmap> out) {
        int platform = data.getInt(start);
        if (platform != 8 && platform != 9) {
            return;
        }
        int format = data.getInt(start + 72);
        int d3dFormat = data.getInt(start + 76);
        int width = Short.toUnsignedInt(data.getShort(start + 80));
        int height = Short.toUnsignedInt(data.getShort(start + 82));
        int depth = Byte.toUnsignedInt(data.get(start + 84));
        int flags = Byte.toUnsignedInt(data.get(start + 87));
        if (width == 0 || height == 0 || width > 1024 || height > 1024) {
            return;
        }
        boolean alpha = platform == 8 ? d3dFormat != 0 : (flags & 1) != 0;
        int compression = platform == 8 ? flags : (d3dFormat & 0x00ffffff) == 0x545844
                ? (d3dFormat >>> 24) - '0' : 0;
        int paletteEntries = (format & 0x2000) != 0 ? 256 : (format & 0x4000) != 0 ? 32 : 0;
        int paletteOffset = start + 88;
        int level = paletteOffset + paletteEntries * 4;
        if (level > end - 4) {
            return;
        }
        int length = data.getInt(level);
        int source = level + 4;
        if (length < 0 || length > end - source) {
            return;
        }
        int[] pixels = new int[width * height];
        if (paletteEntries != 0 && length >= pixels.length) {
            int[] palette = new int[paletteEntries];
            for (int i = 0; i < paletteEntries; i++) {
                int rgba = data.getInt(paletteOffset + i * 4);
                palette[i] = (alpha ? rgba & OPAQUE : OPAQUE) | (rgba & 0x0000ff00)
                        | (rgba & 0xff) << 16 | (rgba >>> 16) & 0xff;
            }
            for (int i = 0; i < pixels.length; i++) {
                int index = Byte.toUnsignedInt(data.get(source + i));
                pixels[i] = index < paletteEntries ? palette[index] : 0;
            }
        } else if (compression == 0 && depth == 32 && length >= pixels.length * 4) {
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = data.getInt(source + i * 4) | (alpha ? 0 : OPAQUE);
            }
        } else if (compression == 1 || compression == 3 || compression == 5) {
            int bytesPerBlock = compression == 1 ? 8 : 16;
            if (length < ((width + 3) / 4) * ((height + 3) / 4) * bytesPerBlock) {
                return;
            }
            decodeDxt(data, source, width, height, compression, alpha, pixels);
        } else {
            return;
        }
        byte[] rawName = new byte[32];
        data.position(start + 8);
        data.get(rawName);
        out.put(name(rawName).toLowerCase(Locale.ROOT),
                Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888));
    }

    private static void decodeDxt(ByteBuffer data, int source, int width, int height,
                                  int type, boolean alpha, int[] pixels) {
        int[] colors = new int[4];
        int[] alphas = new int[8];
        for (int y = 0; y < height; y += 4) {
            for (int x = 0; x < width; x += 4) {
                long alphaBlock = type == 1 ? 0 : data.getLong(source);
                if (type != 1) {
                    source += 8;
                }
                int first = Short.toUnsignedInt(data.getShort(source));
                int second = Short.toUnsignedInt(data.getShort(source + 2));
                int selectors = data.getInt(source + 4);
                source += 8;
                colors[0] = rgb565(first);
                colors[1] = rgb565(second);
                if (type == 1 && first <= second) {
                    colors[2] = blend(colors[0], colors[1], 1, 2);
                    colors[3] = alpha ? 0 : OPAQUE;
                } else {
                    colors[2] = blend(colors[0], colors[1], 2, 3);
                    colors[3] = blend(colors[0], colors[1], 1, 3);
                }
                if (type == 5) {
                    alphas[0] = (int) alphaBlock & 0xff;
                    alphas[1] = (int) (alphaBlock >>> 8) & 0xff;
                    int steps = alphas[0] > alphas[1] ? 7 : 5;
                    for (int i = 1; i < steps; i++) {
                        alphas[i + 1] = ((steps - i) * alphas[0] + i * alphas[1]) / steps;
                    }
                    if (steps == 5) {
                        alphas[6] = 0;
                        alphas[7] = 255;
                    }
                }
                for (int row = 0; row < 4 && y + row < height; row++) {
                    for (int col = 0; col < 4 && x + col < width; col++) {
                        int i = row * 4 + col;
                        int color = colors[(selectors >>> (2 * i)) & 3];
                        if (type == 3) {
                            color = (color & 0x00ffffff) | ((int) (alphaBlock >>> (4 * i)) & 15) * 17 << 24;
                        } else if (type == 5) {
                            color = (color & 0x00ffffff) | alphas[(int) (alphaBlock >>> (16 + 3 * i)) & 7] << 24;
                        }
                        pixels[(y + row) * width + x + col] = color;
                    }
                }
            }
        }
    }

    private static int rgb565(int color) {
        int red = (color >>> 11) * 255 / 31;
        int green = ((color >>> 5) & 63) * 255 / 63;
        int blue = (color & 31) * 255 / 31;
        return OPAQUE | red << 16 | green << 8 | blue;
    }

    private static int blend(int first, int second, int weight, int steps) {
        int color = OPAQUE;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = (first >>> shift) & 255;
            int b = (second >>> shift) & 255;
            color |= ((a * weight + b * (steps - weight)) / steps) << shift;
        }
        return color;
    }
}
