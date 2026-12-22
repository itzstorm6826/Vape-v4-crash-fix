package grinch.mobile.module.impl;

import grinch.mobile.module.Category;
import grinch.mobile.module.Module;
import grinch.mobile.setting.Setting;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared block scanner + renderer for Block ESP, Spawner ESP and Storage ESP.
 * Scans loaded chunks around the player with a section palette pre-check, then
 * draws 2D projected boxes in the HUD pass (cheap on phones, visible through walls).
 */
public abstract class AbstractBlockEspModule extends Module {
    public record Hit(BlockPos pos, int color, String name) {
    }

    private static final int RESCAN_TICKS = 10;

    private final Map<Long, Hit> hits = new HashMap<>();
    private ClientLevel world;
    private long lastScanMs = 0L;
    private int lastRange = -1;
    private int lastTop = Integer.MIN_VALUE;
    private boolean lastRequireAir = false;
    private long lastTargetHash = 0L;

    protected AbstractBlockEspModule(String id, String name, String description) {
        super(id, name, description, Category.BASE_FINDING);
    }

    /** Registry paths (without "minecraft:") mapped to an ARGB color. */
    protected abstract LinkedHashMap<String, Integer> buildTargets();

    protected void addStandardSettings(int defaultRange, int defaultMaxY) {
        add(
            Setting.floatSlider("range", "Range", defaultRange, 8f, 128f, 1f, 0, "Scan radius in blocks"),
            Setting.floatSlider("max-y", "Max Y", defaultMaxY, -64f, 320f, 1f, 0, "Highest scanned Y. At 320 the full height is scanned"),
            Setting.bool("require-air", "Require air", false, "Only show blocks with an adjacent air block"),
            Setting.enumSetting("style", "Style", new String[]{"Fill", "Outline", "Fill and Outline"}, 2, "How to draw the boxes"),
            Setting.floatSlider("fill-opacity", "Fill opacity", 0.18f, 0.05f, 0.6f, 0.01f, 2, "Opacity of filled faces"),
            Setting.floatSlider("thickness", "Thickness", 1.0f, 0.5f, 3.0f, 0.5f, 1, "Outline thickness"),
            Setting.bool("tracers", "Tracers", false, "Draw lines from the crosshair to found blocks"),
            Setting.bool("labels", "Labels", false, "Draw the block name above found blocks"),
            Setting.bool("custom-color", "Custom color", false, "Use one color for all blocks"),
            Setting.color("color", "Color", 0xFFFF3030, "Override block colors")
        );
    }

    @Override
    public void onEnable() {
        clear();
    }

    @Override
    public void onDisable() {
        clear();
    }

    private void clear() {
        hits.clear();
        lastScanMs = 0L;
        lastRange = -1;
        lastTop = Integer.MIN_VALUE;
        world = null;
    }

    @Override
    public void onTick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (world != null) clear();
            return;
        }
        if (mc.level != world) {
            clear();
            world = mc.level;
        }
        long now = System.currentTimeMillis();
        int range = Math.round(Setting.clamp(f("range"), 8f, 128f));
        int top = Math.round(Setting.clamp(f("max-y"), -64f, 320f));
        if (top == 320) top = 2048;
        boolean requireAir = b("require-air");
        LinkedHashMap<String, Integer> targets = buildTargets();
        long hash = targetHash(targets);
        if (range != lastRange || top != lastTop || requireAir != lastRequireAir || hash != lastTargetHash) {
            hits.clear();
            lastRange = range;
            lastTop = top;
            lastRequireAir = requireAir;
            lastTargetHash = hash;
            lastScanMs = 0L;
        }
        if (targets.isEmpty()) {
            hits.clear();
            return;
        }
        if (now - lastScanMs < RESCAN_TICKS * 50L) return;
        lastScanMs = now;
        scan(mc, targets, range, top, requireAir);
    }

    private static long targetHash(Map<String, Integer> targets) {
        long h = 1469598103934665603L;
        for (Map.Entry<String, Integer> e : targets.entrySet()) {
            h ^= e.getKey().hashCode();
            h *= 1099511628211L;
            h ^= e.getValue();
            h *= 1099511628211L;
        }
        return h;
    }

    private static Block blockOf(String path) {
        try {
            return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(path));
        } catch (Throwable t) {
            return null;
        }
    }

    private void scan(Minecraft mc, Map<String, Integer> targets, int range, int top, boolean requireAir) {
        boolean custom = b("custom-color");
        int customColor = Palette.opaque(color("color"));
        Map<Block, Integer> blockColors = new HashMap<>();
        Map<Block, String> blockNames = new HashMap<>();
        for (Map.Entry<String, Integer> e : targets.entrySet()) {
            Block block = blockOf(e.getKey());
            if (block == null) continue;
            blockColors.put(block, custom ? customColor : Palette.opaque(e.getValue()));
            blockNames.put(block, e.getKey());
        }
        hits.clear();
        if (blockColors.isEmpty()) return;

        ClientLevel level = mc.level;
        double px = mc.player.getX(), pz = mc.player.getZ();
        int pcx = Math.floorDiv((int) Math.floor(px), 16);
        int pcz = Math.floorDiv((int) Math.floor(pz), 16);
        int chunkRadius = (range + 15) / 16 + 1;
        double rangeSq = (double) range * range;
        int minY = level.getMinY();
        int maxY = Math.min(top, level.getMaxY());

        for (int cx = pcx - chunkRadius; cx <= pcx + chunkRadius; cx++) {
            for (int cz = pcz - chunkRadius; cz <= pcz + chunkRadius; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                LevelChunkSection[] sections = chunk.getSections();
                int baseY = level.getMinY();
                for (int si = 0; si < sections.length; si++) {
                    int sy = baseY + si * 16;
                    if (sy > maxY || sy + 15 < minY) continue;
                    LevelChunkSection section = sections[si];
                    if (section == null || section.hasOnlyAir()) continue;
                    if (!section.maybeHas(state -> blockColors.containsKey(state.getBlock()))) continue;
                    for (int y = 0; y < 16; y++) {
                        int wy = sy + y;
                        if (wy > top) break;
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                BlockState state = section.getBlockState(x, y, z);
                                Integer col = blockColors.get(state.getBlock());
                                if (col == null) continue;
                                int wx = cx * 16 + x, wz = cz * 16 + z;
                                double dx = wx + 0.5 - px, dz = wz + 0.5 - pz;
                                if (dx * dx + dz * dz > rangeSq) continue;
                                BlockPos pos = new BlockPos(wx, wy, wz);
                                if (requireAir && !hasAirNeighbour(level, pos)) continue;
                                String path = blockNames.get(state.getBlock());
                                hits.put(pos.asLong(), new Hit(pos, col, pretty(path)));
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean hasAirNeighbour(ClientLevel level, BlockPos pos) {
        return level.getBlockState(pos.above()).isAir() || level.getBlockState(pos.below()).isAir()
            || level.getBlockState(pos.north()).isAir() || level.getBlockState(pos.south()).isAir()
            || level.getBlockState(pos.east()).isAir() || level.getBlockState(pos.west()).isAir();
    }

    protected static String pretty(String path) {
        if (path == null) return "";
        String s = path.replace('_', ' ');
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    protected List<Hit> hitsSnapshot() {
        return new ArrayList<>(hits.values());
    }

    protected int hitCount() {
        return hits.size();
    }

    @Override
    public void onHud(GuiGraphics g, Minecraft mc, float tickDelta) {
        if (hits.isEmpty()) return;
        String mode = mode("style");
        boolean fillOn = mode.equals("Fill") || mode.equals("Fill and Outline");
        boolean outlineOn = mode.equals("Outline") || mode.equals("Fill and Outline");
        float fillOpacity = f("fill-opacity");
        float thickness = f("thickness");
        boolean tracers = b("tracers");
        boolean labels = b("labels");
        float cx = Render.width() / 2f, cy = Render.height() / 2f;

        for (Hit hit : hits.values()) {
            BlockPos p = hit.pos();
            Render.ScreenPos[] corners = projectBox(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 1, p.getZ() + 1);
            if (corners == null) continue;
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (Render.ScreenPos c : corners) {
                minX = Math.min(minX, c.x);
                maxX = Math.max(maxX, c.x);
                minY = Math.min(minY, c.y);
                maxY = Math.max(maxY, c.y);
            }
            if (maxX - minX < 0.5f && maxY - minY < 0.5f) continue;
            if (maxX < -50 || minX > Render.width() + 50 || maxY < -50 || minY > Render.height() + 50) continue;
            int col = hit.color();
            if (fillOn) {
                Render.fill(g, minX, minY, maxX, maxY, Palette.withAlpha(col, fillOpacity));
            }
            if (outlineOn) {
                Render.outline(g, minX, minY, maxX - minX, maxY - minY, col, thickness);
            }
            if (tracers) {
                Render.line(g, cx, cy, (minX + maxX) / 2f, (minY + maxY) / 2f, col, 1.2f);
            }
            if (labels) {
                String text = hit.name() + " " + Math.round(mc.player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) == 0 ? 0 : Math.sqrt(mc.player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5))) + "m";
                Render.textShadow(g, text, minX, minY - 10, col);
            }
        }
    }

    /** Projects the 8 corners of a block box. Returns null when nothing is on screen. */
    public static Render.ScreenPos[] projectBox(double x1, double y1, double z1, double x2, double y2, double z2) {
        Render.ScreenPos[] out = new Render.ScreenPos[8];
        int i = 0;
        boolean any = false;
        for (int xi = 0; xi < 2; xi++) {
            for (int yi = 0; yi < 2; yi++) {
                for (int zi = 0; zi < 2; zi++) {
                    Render.ScreenPos sp = Render.project(xi == 0 ? x1 : x2, yi == 0 ? y1 : y2, zi == 0 ? z1 : z2);
                    out[i++] = sp;
                    any |= sp.visible;
                }
            }
        }
        return any ? out : null;
    }
}
