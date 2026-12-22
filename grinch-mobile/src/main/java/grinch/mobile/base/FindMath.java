package grinch.mobile.base;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure Java port of the Grinch activity heuristics helpers
 * (modules/activity_analysis.cpp: calculateGrid, filteredMaxId) and small
 * chunk helpers from core/activity_data.h.
 */
public final class FindMath {
    public static final int MIN_WORLD_CHUNK = -1875000;
    public static final int MAX_WORLD_CHUNK = 1875000;

    private FindMath() {
    }

    public record Chunk(int x, int z) {
        public long key() {
            return ((long) x << 32) | (z & 0xFFFFFFFFL);
        }

        public static Chunk unpack(long key) {
            return new Chunk((int) (key >> 32), (int) key);
        }
    }

    public static int chunkAt(double coordinate) {
        return (int) Math.floor(coordinate / 16.0);
    }

    public static Chunk chunkOf(double x, double z) {
        return new Chunk(chunkAt(x), chunkAt(z));
    }

    public static boolean validChunk(Chunk c) {
        return Math.abs((long) c.x) <= MAX_WORLD_CHUNK && Math.abs((long) c.z) <= MAX_WORLD_CHUNK;
    }

    public static int chunkDistance(Chunk a, Chunk b) {
        return Math.max(Math.abs(a.x - b.x), Math.abs(a.z - b.z));
    }

    /**
     * Weighted chunk grid: every sign adds its weight to every cell within
     * `radius` chunks. Returns one score per cell, row by row (index = x + z * width).
     */
    public static int[] calculateGrid(Chunk origin, int width, int height,
                                      List<Chunk> signs, List<Integer> weights, int radius) {
        if (!validChunk(origin) || width < 1 || height < 1 || width > 128 || height > 128
                || radius < 0 || radius > 128 || signs.size() != weights.size()) {
            return new int[0];
        }
        int stride = width + 1;
        int[] diff = new int[stride * (height + 1)];
        int[] result = new int[width * height];
        for (int i = 0; i < signs.size() && i < 8192; i++) {
            Chunk s = signs.get(i);
            if (!validChunk(s)) continue;
            int x0 = Math.max(0, s.x - radius - origin.x);
            int x1 = Math.min(width - 1, s.x + radius - origin.x);
            int z0 = Math.max(0, s.z - radius - origin.z);
            int z1 = Math.min(height - 1, s.z + radius - origin.z);
            if (x0 > x1 || z0 > z1) continue;
            int w = Math.max(-1000, Math.min(1000, weights.get(i)));
            diff[x0 + z0 * stride] += w;
            diff[(x1 + 1) + z0 * stride] -= w;
            diff[x0 + (z1 + 1) * stride] -= w;
            diff[(x1 + 1) + (z1 + 1) * stride] += w;
        }
        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                int idx = x + z * stride;
                if (x > 0) diff[idx] += diff[idx - 1];
                if (z > 0) diff[idx] += diff[idx - stride];
                if (x > 0 && z > 0) diff[idx] -= diff[idx - 1 - stride];
                result[x + z * width] = diff[idx];
            }
        }
        return result;
    }

    /** Ignores outlier IDs (huge jumps) and returns the newest plausible entity ID. */
    public static int filteredMaxId(List<Integer> rawIds) {
        List<Integer> ids = new ArrayList<>();
        for (int id : rawIds) {
            if (id > 0 && id < 1500000000) ids.add(id);
        }
        if (ids.isEmpty()) return -1;
        Collections.sort(ids);
        int at = ids.size() - 1;
        while (at >= 2 && (long) ids.get(at) - ids.get(at - 1) > 2000000L) at--;
        return ids.get(at);
    }
}
