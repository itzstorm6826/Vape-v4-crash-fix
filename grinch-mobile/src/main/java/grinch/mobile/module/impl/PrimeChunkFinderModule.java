package grinch.mobile.module.impl;

import grinch.mobile.Notify;
import grinch.mobile.base.ChunkOverlay;
import grinch.mobile.base.FindMath;
import grinch.mobile.base.FindMath.Chunk;
import grinch.mobile.module.Category;
import grinch.mobile.module.Module;
import grinch.mobile.setting.Setting;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Port of Grinch Prime Chunk Finder (chunk finder). Takes a baseline of block light
 * and redstone blocks in loaded chunks (below Y 0 in the Overworld and Nether, full
 * height in the End) and marks chunks where light or redstone changes later.
 */
public class PrimeChunkFinderModule extends Module {
    private static final int SECTIONS_PER_TICK = 8;
    private static final long RESCAN_DELAY_MS = 2500L;
    private static final long ALERT_COOLDOWN_MS = 1500L;
    private static final int CARD_W = 228;

    private record Job(int cx, int cz, int sy, boolean forceBaseline) {
    }

    private static final class SectionData {
        byte[] light;        // 2048 packed nibbles, null when light is unavailable
        int[] redstoneIndex; // sorted local block index -> state id pairs
        int[] redstoneState;
    }

    private static final class ChunkData {
        final Map<Integer, SectionData> sections = new HashMap<>();
    }

    private record Marker(Chunk chunk, double x, double y, double z, String reason, long at) {
    }

    private final LinkedHashMap<Long, ChunkData> baseline = new LinkedHashMap<>(512, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, ChunkData> eldest) {
            return size() > 3000;
        }
    };
    private final LinkedHashMap<Long, Marker> markers = new LinkedHashMap<>();
    private final Set<Long> passed = new HashSet<>();
    private final ArrayDeque<Job> jobs = new ArrayDeque<>();
    private ClientLevel world;
    private long lastPassDone = 0;
    private long lastAlertAt = 0;
    private int totalJobs = 0;
    private int doneJobs = 0;
    private long lastAlertCooldownSweep = 0;
    private String status = "Waiting for world data";

    private static Set<Block> redstoneBlocks;
    private static Set<Block> naturalLightBlocks;
    private static Predicate<BlockState> redstonePredicate;

    public PrimeChunkFinderModule() {
        super("prime-chunk-finder", "Prime Chunk Finder",
            "Finds chunks with new unnatural block light or redstone activity below Y 0 (chunk finder)", Category.BASE_FINDING);
        add(
            Setting.intSlider("scan-chunks", "Scan radius", 6, 3, 12, "Radius in chunks around you to scan"),
            Setting.enumSetting("chunk-mode", "Chunk mode", new String[]{"2D", "3D"}, 1, "2D tile or 3D box"),
            Setting.bool("chunk-area", "Chunk area", true, "Draw marked chunks"),
            Setting.bool("beam", "Beam", true, "Draw a vertical beam at each marked chunk"),
            Setting.bool("tracers", "Tracers", false, "Draw lines from the crosshair to marked chunks"),
            Setting.bool("labels", "Labels", true, "Draw labels at marked chunks"),
            Setting.floatSlider("height", "Height", 64f, -64f, 320f, 1f, 0, "Display plane for chunk tiles"),
            Setting.bool("status", "Status HUD", true, "Show the status card"),
            Setting.bool("chat", "Chat", true, "Write findings to local chat only"),
            Setting.bool("popup", "Pop-Up", true, "Show a pop-up notification"),
            Setting.bool("sound", "Sound", true, "Play a sound when a chunk is marked"),
            Setting.bool("theme", "Theme color", true, "Use the GUI theme color"),
            Setting.color("color", "Color", 0xFF9B6BFF, "Color used when theme color is off")
        );
        ensureCatalogs();
    }

    private static void ensureCatalogs() {
        if (redstoneBlocks != null) return;
        Set<Block> red = new HashSet<>();
        String[] exact = {
            "redstone_wire", "repeater", "comparator", "redstone_torch", "redstone_wall_torch",
            "redstone_lamp", "observer", "piston", "sticky_piston", "piston_head", "moving_piston",
            "dispenser", "dropper", "hopper", "note_block", "daylight_detector", "lever",
            "tripwire_hook", "target", "crafter", "redstone_block", "redstone_ore", "deepslate_redstone_ore"
        };
        for (String name : exact) addBlock(red, name);
        try {
            for (Block b : BuiltInRegistries.BLOCK) {
                Identifier id = BuiltInRegistries.BLOCK.getKey(b);
                if (id == null) continue;
                String path = id.getPath();
                if (path.endsWith("_button") || path.endsWith("_pressure_plate")) red.add(b);
            }
        } catch (Throwable ignored) {
        }
        Set<Block> natural = new HashSet<>();
        String[] lightSources = {
            "lava", "glowstone", "sea_lantern", "shroomlight", "torch", "wall_torch", "soul_torch",
            "soul_wall_torch", "lantern", "soul_lantern", "campfire", "soul_campfire", "fire", "soul_fire",
            "magma_block", "amethyst_cluster", "budding_amethyst", "respawn_anchor", "crying_obsidian",
            "end_rod", "beacon", "conduit", "jack_o_lantern", "light", "glow_lichen", "ochre_froglight",
            "verdant_froglight", "pearlescent_froglight", "sculk_catalyst", "enchanting_table", "trial_spawner",
            "vault"
        };
        for (String name : lightSources) addBlock(natural, name);
        redstoneBlocks = red;
        naturalLightBlocks = natural;
        redstonePredicate = state -> red.contains(state.getBlock());
    }

    private static void addBlock(Set<Block> set, String path) {
        try {
            Block b = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(path));
            if (b != null) set.add(b);
        } catch (Throwable ignored) {
        }
    }

    private int accent() {
        return b("theme") ? Palette.hueColor(HudModule.hue()) : Palette.opaque(color("color"));
    }

    @Override
    public void onEnable() {
        resetWorld();
    }

    @Override
    public void onDisable() {
        resetWorld();
    }

    private void resetWorld() {
        world = null;
        baseline.clear();
        markers.clear();
        passed.clear();
        jobs.clear();
        totalJobs = doneJobs = 0;
        lastPassDone = 0;
        status = "Waiting for world data";
    }

    /** Called when a chunk loads so new chunks get a baseline right away. */
    public void onChunkLoad(ClientLevel level, LevelChunk chunk) {
        if (!isEnabled() || mc() == null || level != world || chunk == null) return;
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        baseline.remove(new Chunk(cx, cz).key());
        int minSectionY = level.getMinY() >> 4;
        int maxSectionY = (level.getMaxY() - 1) >> 4;
        for (int sy : targetSections(level, minSectionY, maxSectionY)) {
            jobs.addFirst(new Job(cx, cz, sy, true));
        }
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static int[] targetSections(ClientLevel level, int minSectionY, int maxSectionY) {
        boolean end = level.dimension() == Level.END;
        int top = end ? maxSectionY : Math.min(maxSectionY, -1);
        if (top < minSectionY) return new int[0];
        int[] out = new int[top - minSectionY + 1];
        for (int i = 0; i < out.length; i++) out[i] = minSectionY + i;
        return out;
    }

    private void startPass(Minecraft mc) {
        jobs.clear();
        ClientLevel level = mc.level;
        int minSectionY = level.getMinY() >> 4;
        int maxSectionY = (level.getMaxY() - 1) >> 4;
        int[] sectionYs = targetSections(level, minSectionY, maxSectionY);
        int radius = Math.max(3, Math.min(12, i("scan-chunks")));
        int pcx = FindMath.chunkAt(mc.player.getX());
        int pcz = FindMath.chunkAt(mc.player.getZ());
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int cx = pcx + dx, cz = pcz + dz;
                    for (int sy : sectionYs) jobs.addLast(new Job(cx, cz, sy, false));
                }
            }
        }
        totalJobs = jobs.size();
        doneJobs = 0;
    }

    @Override
    public void onTick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (world != null) resetWorld();
            return;
        }
        ClientLevel level = mc.level;
        long now = System.currentTimeMillis();
        if (level != world) {
            resetWorld();
            world = level;
            status = "Collecting baseline...";
            startPass(mc);
        }
        // Chunks where the player went below Y 0 are ignored (Overworld/Nether heuristic).
        if (mc.player.getY() < 0 || level.dimension() == Level.END) {
            if (passed.size() > 8192) passed.clear();
            passed.add(new Chunk(FindMath.chunkAt(mc.player.getX()), FindMath.chunkAt(mc.player.getZ())).key());
        }
        if (jobs.isEmpty()) {
            if (lastPassDone == 0) lastPassDone = now;
            if (now - lastPassDone >= RESCAN_DELAY_MS) {
                lastPassDone = now;
                startPass(mc);
            }
            return;
        }
        int budget = Math.min(SECTIONS_PER_TICK, jobs.size());
        int ownCx = FindMath.chunkAt(mc.player.getX());
        int ownCz = FindMath.chunkAt(mc.player.getZ());
        for (int n = 0; n < budget && !jobs.isEmpty(); n++) {
            Job job = jobs.pollFirst();
            doneJobs++;
            LevelChunk chunk = level.getChunkSource().getChunk(job.cx, job.cz, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            scanSection(level, chunk, job, ownCx, ownCz, now);
        }
        if (jobs.isEmpty()) lastPassDone = now;
        status = "Scanning " + doneJobs + "/" + totalJobs + " sections - markers: " + markers.size();
    }

    private void scanSection(ClientLevel level, LevelChunk chunk, Job job, int ownCx, int ownCz, long now) {
        int minSectionY = level.getMinY() >> 4;
        int sectionIndex = job.sy - minSectionY;
        LevelChunkSection section = null;
        if (sectionIndex >= 0) {
            LevelChunkSection[] sections = chunk.getSections();
            if (sectionIndex < sections.length) section = sections[sectionIndex];
        }
        if (section == null) return;

        DataLayer layer = null;
        byte[] light = null;
        try {
            layer = level.getLightEngine().getLayerListener(LightLayer.BLOCK).getDataLayerData(SectionPos.of(job.cx, job.sy, job.cz));
            if (layer != null) {
                byte[] data = layer.getData();
                if (data != null && data.length == 2048) light = data.clone();
            }
        } catch (Throwable ignored) {
        }

        int[] redIdx = new int[0], redState = new int[0];
        if (section.maybeHas(redstonePredicate)) {
            int[] idx = new int[64], st = new int[64];
            int count = 0;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (!redstoneBlocks.contains(state.getBlock())) continue;
                        if (count == idx.length) {
                            idx = java.util.Arrays.copyOf(idx, idx.length * 2);
                            st = java.util.Arrays.copyOf(st, st.length * 2);
                        }
                        idx[count] = (y << 8) | (z << 4) | x;
                        st[count] = Block.getId(state);
                        count++;
                    }
                }
            }
            redIdx = java.util.Arrays.copyOf(idx, count);
            redState = java.util.Arrays.copyOf(st, count);
        }

        long chunkKey = new Chunk(job.cx, job.cz).key();
        ChunkData data = baseline.computeIfAbsent(chunkKey, k -> new ChunkData());
        SectionData prev = data.sections.get(job.sy);
        boolean ownChunk = job.cx == ownCx && job.cz == ownCz;
        boolean skipDetection = job.forceBaseline || prev == null || (job.sy >= 0 && level.dimension() != Level.END) || ownChunk || passed.contains(chunkKey);

        if (!skipDetection) {
            // 1) Redstone change
            int redIndex = firstRedstoneChange(prev.redstoneIndex, prev.redstoneState, redIdx, redState);
            if (redIndex >= 0) {
                int bx = job.cx * 16 + (redIndex & 15);
                int by = job.sy * 16 + ((redIndex >> 8) & 15);
                int bz = job.cz * 16 + ((redIndex >> 4) & 15);
                recordMarker(level, new Chunk(job.cx, job.cz), bx + 0.5, by + 0.5, bz + 0.5, "Redstone change", now);
            } else if (prev.light != null && light != null) {
                // 2) Unnatural block light change
                int checked = 0;
                outer:
                for (int i = 0; i < 2048; i++) {
                    int diff = (prev.light[i] ^ light[i]) & 0xFF;
                    if (diff == 0) continue;
                    for (int half = 0; half < 2; half++) {
                        if ((diff & (15 << (half * 4))) == 0) continue;
                        int index = i * 2 + half;
                        int bx = job.cx * 16 + (index & 15);
                        int by = job.sy * 16 + ((index >> 8) & 15);
                        int bz = job.cz * 16 + ((index >> 4) & 15);
                        if (++checked > 32) break outer;
                        if (!hasNaturalLightSource(level, bx, by, bz)) {
                            recordMarker(level, new Chunk(job.cx, job.cz), bx + 0.5, by + 0.5, bz + 0.5, "Unnatural light", now);
                            break outer;
                        }
                    }
                }
            }
        }

        SectionData next = new SectionData();
        next.light = light;
        next.redstoneIndex = redIdx;
        next.redstoneState = redState;
        data.sections.put(job.sy, next);
    }

    private static int firstRedstoneChange(int[] aIdx, int[] aState, int[] bIdx, int[] bState) {
        int a = 0, b = 0;
        while (a < aIdx.length || b < bIdx.length) {
            int ai = a < aIdx.length ? aIdx[a] : 4096;
            int bi = b < bIdx.length ? bIdx[b] : 4096;
            if (ai != bi) return Math.min(ai, bi);
            if (aState[a] != bState[b]) return ai;
            if (ai == 4096) break;
            a++;
            b++;
        }
        return -1;
    }

    private static boolean hasNaturalLightSource(ClientLevel level, int bx, int by, int bz) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    pos.set(bx + dx, by + dy, bz + dz);
                    if (naturalLightBlocks.contains(level.getBlockState(pos).getBlock())) return true;
                }
            }
        }
        return false;
    }

    private void recordMarker(ClientLevel level, Chunk chunk, double x, double y, double z, String reason, long now) {
        long key = chunk.key();
        boolean fresh = true;
        Iterator<Map.Entry<Long, Marker>> it = markers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Marker> e = it.next();
            if (e.getKey() == key) {
                fresh = false;
                it.remove();
                break;
            }
        }
        markers.put(key, new Marker(chunk, x, y, z, reason, now));
        while (markers.size() > 256) {
            Iterator<Long> first = markers.keySet().iterator();
            first.next();
            first.remove();
        }
        if (!fresh) return;
        if (now - lastAlertAt >= ALERT_COOLDOWN_MS) {
            lastAlertAt = now;
            alert(level, String.format(Locale.ROOT, "Prime Chunk Finder: %s near X %.0f Z %.0f (%s)", reason, x, z, chunkLabel(chunk)), accent());
        } else if (b("popup")) {
            Notify.push(String.format(Locale.ROOT, "Chunk marked: %s X %.0f Z %.0f", reason, x, z), accent(), 3f);
        }
    }

    private static String chunkLabel(Chunk c) {
        return "chunk " + c.x() + ", " + c.z();
    }

    private void alert(ClientLevel level, String text, int color) {
        Minecraft mc = mc();
        if (mc == null || mc.player == null) return;
        if (b("chat")) mc.player.displayClientMessage(Component.literal("[Grinch] " + text), false);
        if (b("popup")) Notify.push(text, color, 5f);
        if (b("sound")) {
            try {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.6f));
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onHud(GuiGraphics g, Minecraft mc, float tickDelta) {
        if (mc.level == null || mc.player == null) return;
        int col = accent();
        double height = f("height");
        boolean box = mode("chunk-mode").equals("3D");
        boolean area = b("chunk-area");
        boolean beam = b("beam");
        boolean tracers = b("tracers");
        boolean labels = b("labels");

        for (Marker m : markers.values()) {
            if (area) ChunkOverlay.tile(g, m.chunk(), height, col, box, true);
            if (beam) ChunkOverlay.beam(g, m.chunk(), height, col);
            if (tracers) ChunkOverlay.tracer(g, m.x(), height, m.z(), col, 1.5f);
            if (labels) {
                Render.ScreenPos sp = Render.project(m.chunk().x() * 16.0 + 8.0, height + 20, m.chunk().z() * 16.0 + 8.0);
                if (sp.visible) {
                    ChunkOverlay.label(g, String.format(Locale.ROOT, "%s  X %d Z %d", m.reason(), m.chunk().x() * 16 + 8, m.chunk().z() * 16 + 8), sp.x, sp.y, col, true);
                }
            }
        }

        if (!b("status")) return;
        float w = CARD_W;
        float x = Math.max(8, (Render.width() - w) / 2f);
        float y = 6;
        float h = 74;
        Render.fill(g, x, y, x + w, y + h, 0xEB111116);
        Render.outline(g, x, y, w, h, Palette.alpha(col, 120), 1f);
        Render.fill(g, x + 9, y + 11, x + 12, y + 27, col);
        Render.textShadow(g, "Prime Chunk Finder", x + 20, y + 9, Palette.TEXT);
        Render.text(g, status, x + 12, y + 32, Palette.TEXT_DIM);
        String sections = mc.level.dimension() == Level.END ? "Scanning full build height (End)" : "Scanning below Y 0";
        Render.text(g, sections + " - Snapshot scan", x + 12, y + 46, Palette.TEXT_DIM);
        Render.text(g, "Marked chunks: " + markers.size(), x + 12, y + 58, Palette.TEXT);
    }
}
