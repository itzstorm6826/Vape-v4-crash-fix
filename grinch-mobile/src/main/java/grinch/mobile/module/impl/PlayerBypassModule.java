package grinch.mobile.module.impl;

import grinch.mobile.GrinchMod;
import grinch.mobile.Notify;
import grinch.mobile.base.ChunkOverlay;
import grinch.mobile.base.FindMath;
import grinch.mobile.base.FindMath.Chunk;
import grinch.mobile.base.PlayerFinder;
import grinch.mobile.base.PlayerFinder.Cluster;
import grinch.mobile.module.Category;
import grinch.mobile.module.Module;
import grinch.mobile.setting.Setting;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Port of Grinch Player Bypass. Watches entity IDs of mobs that appear around you,
 * estimates how old each spawn is from the ID rate, and scores nearby chunks on a
 * weighted grid to suggest where player activity (a base) may be.
 */
public class PlayerBypassModule extends Module {
    private static final int CARD_W = 228;
    private static final int CARD_Y = 44;

    private final PlayerFinder finder = new PlayerFinder();
    private ClientLevel world;
    private boolean freshJoin = true;
    private long notifiedNumber = 0;
    private long lastClueAt = 0;
    private long lastTpAt = 0;
    private int tpCount = 0;
    private long lastTpTick = 0;
    private String lastStatus = "Waiting for world data";

    public PlayerBypassModule() {
        super("player-bypass", "Player Bypass",
            "Estimates where player activity (bases) may be from mob spawn IDs and recent activity clues", Category.BASE_FINDING);
        add(
            Setting.floatSlider("min-age", "Min age", 10f, 3f, 120f, 1f, 0, "Minimum estimated mob age in seconds to count as a clue"),
            Setting.intSlider("min-signs", "Min signs", 2, 1, 10, "Clues needed before an area is reported"),
            Setting.bool("chunk-area", "Chunk area", true, "Draw possible chunks"),
            Setting.enumSetting("chunk-mode", "Chunk mode", new String[]{"2D", "3D"}, 1, "2D tile or 3D box"),
            Setting.bool("beam", "Beam", true, "Draw a vertical beam at the area peak"),
            Setting.bool("tracers", "Tracers", true, "Draw lines from the crosshair to areas"),
            Setting.bool("labels", "Labels", true, "Draw area labels"),
            Setting.floatSlider("height", "Height", 64f, -64f, 320f, 1f, 0, "Display plane only; the estimate does not determine Y"),
            Setting.bool("status", "Status HUD", true, "Show the draggable style activity card"),
            Setting.bool("mini-map", "Mini-Map", true, "Show candidate chunks in the status card"),
            Setting.bool("chat", "Chat", true, "Write estimates to local chat only"),
            Setting.bool("popup", "Pop-Up", true, "Show a pop-up notification"),
            Setting.bool("sound", "Sound", true, "Play a sound when an area is found"),
            Setting.bool("theme", "Theme color", true, "Use the GUI theme color"),
            Setting.color("color", "Color", 0xFF9B6BFF, "Color used when theme color is off"),
            Setting.bool("auto-tp", "Auto TP", false, "Opt-in: run the TP command when no area is found for 30 seconds"),
            Setting.string("tp-command", "TP Command", "/rtp", "Single slash command, maximum 128 characters"),
            Setting.floatSlider("tp-delay", "TP Delay", 3f, 1f, 30f, 0.5f, 1, "Seconds between commands (minimum 10 seconds is always enforced)"),
            Setting.intSlider("max-rtps", "Max RTPs", 10, 0, 500, "Maximum commands per activation; 0 means unlimited")
        );
    }

    public int cardHeight() {
        return b("mini-map") ? CARD_W + 26 : 114;
    }

    public static int cardY() {
        Module bp = GrinchMod.get().modules().byId("player-bypass");
        return (bp != null && bp.isEnabled() && bp.b("status")) ? CARD_Y + ((PlayerBypassModule) bp).cardHeight() + 8 : CARD_Y;
    }

    private int accent() {
        return b("theme") ? Palette.hueColor(HudModule.hue()) : Palette.opaque(color("color"));
    }

    @Override
    public void onEnable() {
        world = null;
        freshJoin = true;
        notifiedNumber = 0;
        tpCount = 0;
        lastTpAt = 0;
        lastClueAt = 0;
        lastStatus = "Waiting for world data";
        finder.reset(0);
    }

    @Override
    public void onDisable() {
        world = null;
        finder.reset(0);
    }

    private void alert(Minecraft mc, String text, int color) {
        if (b("chat") && mc.player != null) {
            mc.player.displayClientMessage(Component.literal("[Grinch] " + text), false);
        }
        if (b("popup")) Notify.push(text, color, 5f);
        if (b("sound")) {
            try {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.4f));
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onTick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (world != null) {
                world = null;
                finder.reset(0);
            }
            return;
        }
        long now = System.currentTimeMillis();
        ClientLevel level = mc.level;
        long worldId = System.identityHashCode(level);
        if (world != level) {
            world = level;
            freshJoin = true;
            notifiedNumber = 0;
            tpCount = 0;
            lastClueAt = 0;
            finder.reset(worldId);
            lastStatus = "Collecting baseline...";
        }

        int pcx = FindMath.chunkAt(mc.player.getX());
        int pcz = FindMath.chunkAt(mc.player.getZ());
        int view = Math.min(10, Math.max(4, mc.options.renderDistance().get()));
        List<Chunk> loaded = new ArrayList<>();
        for (int cx = pcx - view; cx <= pcx + view; cx++) {
            for (int cz = pcz - view; cz <= pcz + view; cz++) {
                if (level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) != null) {
                    loaded.add(new Chunk(cx, cz));
                }
            }
        }

        List<PlayerFinder.EntitySample> samples = new ArrayList<>();
        for (Entity e : level.entitiesForRendering()) {
            PlayerFinder.EntitySample s = new PlayerFinder.EntitySample();
            s.id = e.getId();
            s.x = e.getX();
            s.y = e.getY();
            s.z = e.getZ();
            try {
                s.type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
            } catch (Throwable t) {
                s.type = "";
            }
            s.name = e.getName().getString();
            if (e instanceof Player p) {
                if (p == mc.player) continue;
                s.player = true;
                s.candidate = false;
            } else if (e instanceof LivingEntity living) {
                s.hostile = e instanceof Enemy;
                s.animal = e instanceof Animal;
                s.baby = living.isBaby();
                s.ownedPet = e instanceof TamableAnimal ta && ta.isTame();
                s.candidate = true;
            } else {
                continue;
            }
            samples.add(s);
        }

        PlayerFinder.Settings settings = new PlayerFinder.Settings();
        settings.minAge = f("min-age");
        settings.minSigns = i("min-signs");
        settings.memoryMs = 900000;
        finder.update(now, worldId, mc.player.getX(), mc.player.getY(), mc.player.getZ(), freshJoin, loaded, samples, settings);
        freshJoin = false;

        if (finder.warming()) {
            lastStatus = "Collecting baseline...";
        } else if (finder.clueCount() == 0) {
            lastStatus = "No clues yet";
        } else {
            lastStatus = finder.clusters().isEmpty() ? "Clues: " + finder.clueCount() + " - need more nearby" : "Areas: " + finder.clusters().size();
        }
        if (finder.clueCount() > 0) lastClueAt = now;

        int col = accent();
        List<Cluster> reports = finder.reports();
        for (Cluster r : reports) {
            if (r.number > notifiedNumber) {
                notifiedNumber = r.number;
                String msg = String.format(Locale.ROOT, "Player Bypass: possible area #%d near X %.0f Z %.0f (age ~%ds)",
                    r.number, r.centerX, r.centerZ, Math.round(r.peakAge));
                alert(mc, msg, col);
            }
        }

        // Opt-in Auto TP: only when no area is found for 30 seconds.
        if (b("auto-tp") && mc.player.connection != null && finder.clusters().isEmpty()
                && now - lastClueAt > 30000 && now - lastTpAt >= Math.max(10000L, Math.round(f("tp-delay") * 1000f))) {
            int max = i("max-rtps");
            if (max == 0 || tpCount < max) {
                String command = str("tp-command").trim();
                if (command.startsWith("/")) command = command.substring(1);
                if (!command.isEmpty() && command.length() <= 128 && now - lastTpTick > 1000) {
                    lastTpTick = now;
                    mc.player.connection.sendCommand(command);
                    tpCount++;
                    lastTpAt = now;
                }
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

        // Settled find markers for this world session (dim).
        for (Cluster r : finder.reports()) {
            if (area) {
                for (Chunk c : r.cells) ChunkOverlay.tile(g, c, height, col, box, false);
            }
            if (tracers) ChunkOverlay.tracer(g, r.centerX, height, r.centerZ, Palette.alpha(col, 150), 1.2f);
            if (labels) {
                Render.ScreenPos sp = Render.project(r.centerX, height + 20, r.centerZ);
                if (sp.visible) ChunkOverlay.label(g, String.format(Locale.ROOT, "Area #%d  X %.0f Z %.0f", r.number, r.centerX, r.centerZ), sp.x, sp.y, Palette.alpha(col, 220), true);
            }
        }
        // Live clusters (bright).
        for (Cluster cluster : finder.clusters()) {
            if (area) {
                for (Chunk c : cluster.cells) ChunkOverlay.tile(g, c, height, col, box, true);
            }
            if (beam && cluster.peak != null) ChunkOverlay.beam(g, cluster.peak, height, col);
            double lx = cluster.centerX, lz = cluster.centerZ;
            if (tracers) ChunkOverlay.tracer(g, lx, height, lz, col, 1.5f);
            if (labels) {
                Render.ScreenPos sp = Render.project(lx, height + 20, lz);
                if (sp.visible) {
                    String text = String.format(Locale.ROOT, "Area #%d  X %.0f Z %.0f  ~%ds", cluster.number, lx, lz, Math.round(cluster.peakAge));
                    ChunkOverlay.label(g, text, sp.x, sp.y, col, true);
                }
            }
        }

        if (!b("status")) return;
        float x = 8, y = CARD_Y;
        float h = cardHeight();
        Render.fill(g, x, y, x + CARD_W, y + h, 0xEB111116);
        Render.outline(g, x, y, CARD_W, h, Palette.alpha(col, 120), 1f);
        Render.fill(g, x + 9, y + 11, x + 12, y + 27, col);
        Render.textShadow(g, "Player Bypass", x + 20, y + 9, Palette.TEXT);
        Render.text(g, lastStatus, x + 12, y + 34, Palette.TEXT_DIM);
        String rateText = finder.calibrated()
            ? String.format(Locale.ROOT, "ID rate calibrated: %.0f/s", finder.rate())
            : String.format(Locale.ROOT, "ID rate estimating: %.0f/s", finder.rate());
        Render.text(g, rateText, x + 12, y + 48, Palette.TEXT_DIM);
        Render.text(g, "Clues: " + finder.clueCount() + "   Areas: " + finder.clusters().size(), x + 12, y + 62, Palette.TEXT);
        Render.text(g, "Estimated activity; player and Y unconfirmed", x + 12, y + 76, Palette.TEXT_DIM);

        if (b("mini-map")) {
            float ox = x + 12, oy = y + 94, cell = 6f;
            int n = 15;
            Render.fill(g, ox, oy, ox + n * cell, oy + n * cell, 0xE623232E);
            Render.outline(g, ox, oy, n * cell, n * cell, 0xCC3A3A4C, 1f);
            Chunk self = FindMath.chunkOf(mc.player.getX(), mc.player.getZ());
            boolean any = false;
            for (Cluster r : finder.reports()) {
                for (Chunk c : r.cells) {
                    if (plot(g, ox, oy, cell, n, self, c, Palette.alpha(col, 90))) any = true;
                }
            }
            for (Cluster cluster : finder.clusters()) {
                for (Chunk c : cluster.cells) {
                    if (plot(g, ox, oy, cell, n, self, c, col)) any = true;
                }
            }
            plot(g, ox, oy, cell, n, self, self, Palette.WHITE);
            float tx = ox + n * cell + 10;
            Render.text(g, "CANDIDATE GRID", tx, oy + 2, Palette.TEXT_DIM);
            Render.text(g, any ? "Accent = possible area" : "No candidate area", tx, oy + 16, any ? col : Palette.TEXT_DIM);
            Render.text(g, "White = your chunk", tx, oy + 30, Palette.TEXT);
            Render.text(g, "Clues stay for 15 min", tx, oy + 44, Palette.TEXT_DIM);
            Render.text(g, "Survey movement is manual", tx, oy + 58, Palette.TEXT_DIM);
        }
    }

    private static boolean plot(GuiGraphics g, float ox, float oy, float cell, int n, Chunk center, Chunk c, int color) {
        int dx = c.x() - center.x() + n / 2, dz = c.z() - center.z() + n / 2;
        if (dx < 0 || dx >= n || dz < 0 || dz >= n) return false;
        Render.fill(g, ox + dx * cell, oy + dz * cell, ox + (dx + 1) * cell - 0.5f, oy + (dz + 1) * cell - 0.5f, color);
        return true;
    }
}
