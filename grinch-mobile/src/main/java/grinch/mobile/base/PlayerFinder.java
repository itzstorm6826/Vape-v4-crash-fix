package grinch.mobile.base;

import grinch.mobile.base.FindMath.Chunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure Java port of the Grinch Player Bypass heuristics (modules/activity_analysis.cpp):
 * entity-ID age estimate, baseline stamping, adaptive ID-rate calibration, chunk grid
 * scoring and cluster reporting. Does not touch the game or the renderer.
 */
public final class PlayerFinder {
    public static final class Observation {
        public int id;
        public Chunk chunk;
        public long at;

        Observation(int id, Chunk chunk, long at) {
            this.id = id;
            this.chunk = chunk;
            this.at = at;
        }
    }

    public static final class EntitySample {
        public int id;
        public double x, y, z;
        public String type = "", name = "";
        public boolean hostile, animal, baby, ownedPet;
        public boolean candidate = true, player = false;

        public Chunk chunk() {
            return FindMath.chunkOf(x, z);
        }

        public boolean validPosition() {
            return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                    && Math.abs(x) <= 30000000.0 && Math.abs(z) <= 30000000.0
                    && y >= -2048 && y <= 2048;
        }
    }

    public static final class Settings {
        public double minAge = 10;
        public int minSigns = 2;
        public long memoryMs = 900000;
    }

    public static final class Clue {
        public Observation observation;
        public double x, y, z;
        public String type = "";
        public double age;
        public boolean calibrated;
    }

    public static final class Cluster {
        public int primary;
        public int number;
        public final List<Clue> clues = new ArrayList<>();
        public final List<Chunk> cells = new ArrayList<>();
        public double centerX, centerZ;
        public Chunk peak;
        public int radius = 2;
        public int totalSigns;
        public boolean uniform;
        public long first, last;
        public double peakAge;

        public Chunk centerChunk() {
            return FindMath.chunkOf(centerX, centerZ);
        }
    }

    private static final class Candidate {
        final EntitySample entity;
        final long at;
        final int distance;

        Candidate(EntitySample entity, long at, int distance) {
            this.entity = entity;
            this.at = at;
            this.distance = distance;
        }
    }

    private static final class Baseline {
        long id;
        long left;

        Baseline(long id) {
            this.id = id;
        }
    }

    private static final class Group {
        final Cluster area = new Cluster();
        Chunk min, max;
        long earliest = Long.MAX_VALUE;
    }

    private static final int PENDING_ID = -1;
    private static final int IGNORED_ID = -2;

    private long world;
    private long started, newestAt, anchorAt, lastRebuild, lastUpdate;
    private long landingComplete, reviewAt, windowAt;
    private int minSigns;
    private long newest = -1, anchor = -1, windowId = -1, outlier = -1;
    private double rate = 3500;
    private boolean initialized, calibrated, warming, dirty;
    private int findNumber;
    private double observerX, observerY, observerZ;

    private final Set<Integer> seen = new HashSet<>();
    private final ArrayDeque<Integer> seenOrder = new ArrayDeque<>();
    private final Set<Long> visited = new HashSet<>();
    private final ArrayDeque<Long> visitedOrder = new ArrayDeque<>();
    private final Map<Long, Baseline> baselines = new HashMap<>();
    private final Map<Long, Long> recentActivity = new HashMap<>();
    private final ArrayDeque<Candidate> pending = new ArrayDeque<>();
    private final ArrayDeque<Candidate> landing = new ArrayDeque<>();
    private final ArrayDeque<Clue> clues = new ArrayDeque<>();
    private final ArrayDeque<Observation> observations = new ArrayDeque<>();

    private static final class Report {
        final double centerX, centerZ;
        final int number, primary;
        long at;

        Report(double centerX, double centerZ, int number, int primary, long at) {
            this.centerX = centerX;
            this.centerZ = centerZ;
            this.number = number;
            this.primary = primary;
            this.at = at;
        }
    }

    private final List<Report> reported = new ArrayList<>();
    private final List<Cluster> clusters = new ArrayList<>();
    private final List<Cluster> reports = new ArrayList<>();

    public List<Cluster> clusters() {
        return clusters;
    }

    public List<Cluster> reports() {
        return reports;
    }

    public Collection2 refinementSamples(Cluster area) {
        return null;
    }

    /** Simple holder to keep the public API small. */
    public static final class Collection2 {
    }

    public double rate() {
        return rate;
    }

    public boolean calibrated() {
        return calibrated;
    }

    public boolean warming() {
        return warming;
    }

    public int clueCount() {
        return clues.size();
    }

    public long clueAgeMs(Clue c) {
        return c.observation.at;
    }

    public void reset(long world) {
        this.world = world;
        started = newestAt = anchorAt = lastRebuild = lastUpdate = 0;
        landingComplete = reviewAt = windowAt = 0;
        minSigns = 0;
        newest = anchor = windowId = outlier = -1;
        rate = 3500;
        initialized = calibrated = warming = dirty = false;
        findNumber = 0;
        observerX = observerY = observerZ = 0;
        seen.clear();
        seenOrder.clear();
        visited.clear();
        visitedOrder.clear();
        baselines.clear();
        recentActivity.clear();
        pending.clear();
        landing.clear();
        clues.clear();
        observations.clear();
        reported.clear();
        clusters.clear();
        reports.clear();
    }

    private static long elapsed(long now, long before) {
        return now >= before ? now - before : 0;
    }

    private static boolean valid(double x, double y, double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Math.abs(x) <= 30000000.0 && Math.abs(z) <= 30000000.0
                && y >= -2048 && y <= 2048;
    }

    private static boolean eligible(EntitySample e) {
        return e.candidate && !e.ownedPet && !e.player && e.id > 0 && e.id < 1500000000 && e.validPosition();
    }

    private static double distanceXZ(double ax, double az, double bx, double bz) {
        return Math.hypot(ax - bx, az - bz);
    }

    private void stampChunks(Chunk self, boolean moved, boolean exclude, List<Chunk> loaded, long now) {
        final long retention = 300000;
        final long id = exclude ? IGNORED_ID : warming ? PENDING_ID : newest;
        for (Chunk c : loaded) {
            long key = c.key();
            if (!FindMath.validChunk(c)) continue;
            Baseline entry = baselines.get(key);
            if (entry == null) {
                baselines.put(key, new Baseline(id));
            } else if (entry.left != 0 && FindMath.chunkDistance(c, self) <= 15) {
                if (elapsed(now, entry.left) > retention) entry.id = id;
                entry.left = 0;
            }
        }
        if (!moved) return;
        for (int x = -13; x <= 13; x++) {
            for (int z = -13; z <= 13; z++) {
                Chunk c = new Chunk(self.x() + x, self.z() + z);
                if (!FindMath.validChunk(c)) continue;
                long key = c.key();
                Baseline entry = baselines.get(key);
                if (entry == null) {
                    baselines.put(key, new Baseline(id));
                } else if (entry.left != 0 && FindMath.chunkDistance(c, self) <= 15) {
                    if (elapsed(now, entry.left) > retention) entry.id = id;
                    entry.left = 0;
                }
            }
        }
        Iterator<Map.Entry<Long, Baseline>> it = baselines.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Baseline> e = it.next();
            Baseline b = e.getValue();
            if (FindMath.chunkDistance(Chunk.unpack(e.getKey()), self) > 15) {
                if (b.left == 0) {
                    b.left = now;
                } else if (elapsed(now, b.left) > retention) {
                    it.remove();
                }
            }
        }
        if (baselines.size() > 16384) {
            Iterator<Map.Entry<Long, Baseline>> it2 = baselines.entrySet().iterator();
            while (it2.hasNext() && baselines.size() > 12000) {
                if (it2.next().getValue().left != 0) it2.remove();
            }
        }
    }

    private void replacePending(long id) {
        for (Baseline b : baselines.values()) {
            if (b.id == PENDING_ID) b.id = id;
        }
    }

    private void updateRate(long now) {
        if (newest < 0) return;
        if (anchor < 0) {
            anchorAt = windowAt = now;
            anchor = windowId = newest;
            return;
        }
        if (elapsed(now, anchorAt) >= 45000) {
            double next = (double) (newest - anchor) * 1000.0 / (double) (now - anchorAt);
            if (next >= 150 && next <= 12000) {
                rate = next;
                calibrated = true;
            }
        }
        if (elapsed(now, windowAt) >= 90000) {
            if (elapsed(now, anchorAt) >= 180000) {
                anchorAt = windowAt;
                anchor = windowId;
            }
            windowAt = now;
            windowId = newest;
        }
    }

    public void update(long now, long world, double obsX, double obsY, double obsZ, boolean freshJoin,
                       List<Chunk> loaded, List<EntitySample> entities, Settings inSettings) {
        if (!valid(obsX, obsY, obsZ)) return;
        Settings settings = new Settings();
        settings.minAge = Double.isFinite(inSettings.minAge) ? Math.max(3.0, Math.min(600.0, inSettings.minAge)) : 10;
        settings.minSigns = Math.max(1, Math.min(10, inSettings.minSigns));
        settings.memoryMs = Math.max(60000, Math.min(7200000, inSettings.memoryMs));

        boolean rewind = initialized && now < lastUpdate;
        boolean teleported = initialized && world == this.world
                && distanceXZ(obsX, obsZ, observerX, observerZ) >= 256;
        if (world != this.world || rewind || teleported) reset(world);

        Chunk self = FindMath.chunkOf(obsX, obsZ);
        boolean moved = !initialized || !self.equals(FindMath.chunkOf(observerX, observerZ));
        boolean midSession = !initialized && !freshJoin && !teleported;
        lastUpdate = now;
        observerX = obsX;
        observerY = obsY;
        observerZ = obsZ;

        if (visited.add(self.key())) visitedOrder.add(self.key());
        while (visitedOrder.size() > 65536) visited.remove(visitedOrder.pollFirst());

        if (!initialized) {
            initialized = true;
            started = now;
            warming = !midSession || rewind;
            if (midSession) {
                List<Integer> ids = new ArrayList<>();
                for (EntitySample e : entities) {
                    if (e.id > 0 && seen.add(e.id)) seenOrder.add(e.id);
                    if (eligible(e)) ids.add(e.id);
                }
                newest = FindMath.filteredMaxId(ids);
                newestAt = now;
                updateRate(now);
            }
        }

        for (EntitySample e : entities) {
            if (e.id <= 0 || e.id >= 1500000000 || !e.validPosition() || !seen.add(e.id)) continue;
            seenOrder.add(e.id);
            if (!e.candidate || e.player || e.ownedPet) continue;
            Chunk chunk = e.chunk();
            int distance = FindMath.chunkDistance(chunk, self);
            observations.add(new Observation(e.id, chunk, now));
            while (observations.size() > 8192) observations.pollFirst();
            if (warming) {
                if (landing.size() < 4096) landing.add(new Candidate(e, now, distance));
                continue;
            }
            if (newest < 0) {
                newest = e.id;
                newestAt = now;
                updateRate(now);
                replacePending(newest);
                continue;
            }
            if (e.id > newest) {
                double dt = (double) elapsed(now, newestAt) / 1000.0;
                if ((double) (e.id - newest) > 30000 * dt + 200000) {
                    boolean repeated = outlier >= 0 && Math.abs((long) e.id - outlier) <= 300000;
                    outlier = e.id;
                    if (!repeated) continue;
                    anchor = -1;
                    calibrated = false;
                }
                newest = e.id;
                newestAt = now;
                updateRate(now);
            }
            if (pending.size() >= 4096) pending.pollFirst();
            pending.add(new Candidate(e, now, distance));
        }
        while (seenOrder.size() > 200000) seen.remove(seenOrder.pollFirst());

        stampChunks(self, moved, midSession, loaded, now);

        if (warming && landing.isEmpty() && elapsed(now, started) >= 15000) warming = false;
        if (warming && !landing.isEmpty() && elapsed(now, landing.peekFirst().at) >= 3000) {
            Set<Integer> present = new HashSet<>();
            for (EntitySample e : entities) {
                if (eligible(e)) present.add(e.id);
            }
            List<Integer> ids = new ArrayList<>();
            for (Candidate c : landing) {
                if (present.contains(c.entity.id)) ids.add(c.entity.id);
            }
            int high = FindMath.filteredMaxId(ids);
            if (high > 0) {
                newest = high;
                newestAt = now;
                updateRate(now);
                ids.sort(Integer::compareTo);
                int low = high;
                for (int i = ids.size() - 1; i >= 0; i--) {
                    int id = ids.get(i);
                    if (id > high) continue;
                    if ((long) low - id > 20000) break;
                    low = id;
                }
                replacePending(low);
                for (Candidate c : landing) {
                    if (c.entity.id < low) {
                        // Older than the initial load: baseline only, no clue.
                    }
                }
            } else {
                replacePending(IGNORED_ID);
            }
            landing.clear();
            warming = false;
        }

        while (!pending.isEmpty() && elapsed(now, pending.peekFirst().at) >= 600) {
            candidate(pending.pollFirst(), now, settings);
        }
        while (!clues.isEmpty() && elapsed(now, clues.peekFirst().observation.at) > settings.memoryMs) {
            clues.pollFirst();
            dirty = true;
        }
        while (!observations.isEmpty() && elapsed(now, observations.peekFirst().at) > settings.memoryMs) {
            observations.pollFirst();
        }
        Iterator<Map.Entry<Long, Long>> it = recentActivity.entrySet().iterator();
        while (it.hasNext()) {
            if (elapsed(now, it.next().getValue()) > settings.memoryMs) {
                it.remove();
                dirty = true;
            }
        }

        if (dirty || (reviewAt != 0 && now >= reviewAt) || minSigns != settings.minSigns || elapsed(now, lastRebuild) >= 1000) {
            rebuild(now, settings);
            dirty = false;
            lastRebuild = now;
            minSigns = settings.minSigns;
        }
    }

    private void candidate(Candidate c, long now, Settings settings) {
        EntitySample e = c.entity;
        Chunk chunk = e.chunk();
        Baseline own = baselines.get(chunk.key());
        if (own == null || own.id < 0 || e.ownedPet) return;
        long baseline = own.id;
        int radius = e.hostile ? 5 : 2;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                Baseline b = baselines.get(new Chunk(chunk.x() + x, chunk.z() + z).key());
                if (b != null && b.id >= 0) baseline = Math.min(baseline, b.id);
            }
        }
        long gap = baseline - e.id;
        double age = (double) gap / rate;
        if (age >= settings.minAge && (calibrated || gap >= 100000)) {
            if (clues.size() >= 600) clues.pollFirst();
            Clue clue = new Clue();
            clue.observation = new Observation(e.id, chunk, now);
            clue.x = e.x;
            clue.y = e.y;
            clue.z = e.z;
            clue.type = e.type;
            clue.age = age;
            clue.calibrated = calibrated;
            clues.add(clue);
            dirty = true;
        } else if (e.id >= own.id) {
            landingComplete = now;
            if (reviewAt != 0) dirty = true;
            if (!e.animal || e.baby || c.distance < 5) return;
            if (recentActivity.size() >= 6000) {
                long oldestKey = 0;
                long oldest = Long.MAX_VALUE;
                for (Map.Entry<Long, Long> entry : recentActivity.entrySet()) {
                    if (entry.getValue() < oldest) {
                        oldest = entry.getValue();
                        oldestKey = entry.getKey();
                    }
                }
                recentActivity.remove(oldestKey);
            }
            recentActivity.put(chunk.key(), now);
            dirty = true;
        }
    }

    private void rebuild(long now, Settings settings) {
        List<Group> groups = new ArrayList<>();
        for (Clue clue : clues) {
            Chunk c = clue.observation.chunk;
            Group group = null;
            for (Group g : groups) {
                if (Math.max(g.max.x(), c.x()) - Math.min(g.min.x(), c.x()) <= 20
                        && Math.max(g.max.z(), c.z()) - Math.min(g.min.z(), c.z()) <= 20) {
                    group = g;
                    break;
                }
            }
            if (group == null) {
                group = new Group();
                group.min = c;
                group.max = c;
                group.area.primary = clue.observation.id;
                group.area.first = clue.observation.at;
                groups.add(group);
            }
            group.min = new Chunk(Math.min(group.min.x(), c.x()), Math.min(group.min.z(), c.z()));
            group.max = new Chunk(Math.max(group.max.x(), c.x()), Math.max(group.max.z(), c.z()));
            group.area.clues.add(clue);
            group.area.last = clue.observation.at;
            group.area.peakAge = Math.max(group.area.peakAge, clue.age);
            if (clue.calibrated) {
                long ageMs = Math.round(clue.age * 1000.0);
                group.earliest = Math.min(group.earliest, elapsed(clue.observation.at, ageMs));
            }
        }

        clusters.clear();
        reviewAt = 0;
        reported.removeIf(r -> elapsed(now, r.at) > settings.memoryMs);

        for (Group group : groups) {
            Cluster cluster = group.area;
            if (cluster.clues.size() < settings.minSigns && cluster.peakAge < 120) continue;
            long readyAt = cluster.first + (cluster.first > landingComplete ? 20000 : 500);
            if (now < readyAt) {
                if (reviewAt == 0 || readyAt < reviewAt) reviewAt = readyAt;
                continue;
            }
            Chunk origin = new Chunk(group.max.x() - 10, group.max.z() - 10);
            Chunk end = new Chunk(group.min.x() + 10, group.min.z() + 10);
            int width = end.x() - origin.x() + 1;
            int height = end.z() - origin.z() + 1;
            List<Chunk> signs = new ArrayList<>();
            List<Integer> weights = new ArrayList<>();
            for (Map.Entry<Long, Long> s : recentActivity.entrySet()) {
                if (group.earliest != Long.MAX_VALUE && s.getValue() < group.earliest) continue;
                Chunk c = Chunk.unpack(s.getKey());
                if (c.x() + 8 < origin.x() || c.x() - 8 > end.x() || c.z() + 8 < origin.z() || c.z() - 8 > end.z()) {
                    continue;
                }
                signs.add(c);
                weights.add(elapsed(now, s.getValue()) <= 300000 ? 2 : 1);
            }
            int[] scores = FindMath.calculateGrid(origin, width, height, signs, weights, 8);
            if (scores.length == 0) continue;
            int low = Integer.MAX_VALUE;
            for (int score : scores) low = Math.min(low, score);
            cluster.uniform = true;
            for (int score : scores) {
                if (score != low) {
                    cluster.uniform = false;
                    break;
                }
            }
            double xSum = 0, zSum = 0;
            for (int z = 0; z < height; z++) {
                for (int x = 0; x < width; x++) {
                    if (scores[x + z * width] == low) {
                        cluster.cells.add(new Chunk(origin.x() + x, origin.z() + z));
                        xSum += origin.x() + x + 0.5;
                        zSum += origin.z() + z + 0.5;
                    }
                }
            }
            if (cluster.cells.isEmpty()) continue;
            double xMean = xSum / cluster.cells.size();
            double zMean = zSum / cluster.cells.size();
            cluster.peak = new Chunk((int) Math.floor(xMean), (int) Math.floor(zMean));
            int peakIdx = cluster.peak.x() - origin.x() + (cluster.peak.z() - origin.z()) * width;
            if (peakIdx < 0 || peakIdx >= scores.length || scores[peakIdx] != low) {
                Chunk best = cluster.cells.get(0);
                double bestD = Double.MAX_VALUE;
                for (Chunk c : cluster.cells) {
                    double dx = c.x() + 0.5 - xMean, dz = c.z() + 0.5 - zMean;
                    double d = dx * dx + dz * dz;
                    if (d < bestD) {
                        bestD = d;
                        best = c;
                    }
                }
                cluster.peak = best;
                xMean = best.x() + 0.5;
                zMean = best.z() + 0.5;
            }
            cluster.centerX = xMean * 16.0;
            cluster.centerZ = zMean * 16.0;
            cluster.radius = 2;
            for (Chunk c : cluster.cells) {
                double d = Math.max(Math.abs(c.x() + 0.5 - xMean), Math.abs(c.z() + 0.5 - zMean));
                cluster.radius = Math.max(cluster.radius, (int) Math.ceil(d));
            }
            cluster.totalSigns = signs.size();
            Report report = null;
            for (Report r : reported) {
                if (r.primary == cluster.primary) {
                    report = r;
                    break;
                }
            }
            if (report == null) {
                for (Report r : reported) {
                    if (Math.abs(r.centerX - cluster.centerX) <= 96 && Math.abs(r.centerZ - cluster.centerZ) <= 96) {
                        report = r;
                        break;
                    }
                }
            }
            if (report != null) {
                cluster.number = report.number;
                report.at = now;
            } else {
                cluster.number = ++findNumber;
                if (reported.size() >= 128) reported.remove(0);
                reported.add(new Report(cluster.centerX, cluster.centerZ, cluster.number, cluster.primary, now));
                if (reports.size() >= 64) reports.remove(0);
                reports.add(cluster);
            }
            clusters.add(cluster);
        }
    }
}
