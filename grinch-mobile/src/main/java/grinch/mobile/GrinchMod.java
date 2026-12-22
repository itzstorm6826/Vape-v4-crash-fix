package grinch.mobile;

import com.mojang.blaze3d.platform.InputConstants;
import grinch.mobile.config.ConfigManager;
import grinch.mobile.gui.GrinchGuiScreen;
import grinch.mobile.module.Module;
import grinch.mobile.module.ModuleManager;
import grinch.mobile.module.impl.BlockEspModule;
import grinch.mobile.module.impl.HudModule;
import grinch.mobile.module.impl.ItemEspModule;
import grinch.mobile.module.impl.PlayerBypassModule;
import grinch.mobile.module.impl.PlayerEspModule;
import grinch.mobile.module.impl.PrimeChunkFinderModule;
import grinch.mobile.module.impl.RadarModule;
import grinch.mobile.module.impl.SpawnerEspModule;
import grinch.mobile.module.impl.StorageEspModule;
import grinch.mobile.module.impl.TracersModule;
import grinch.mobile.util.Palette;
import grinch.mobile.util.Render;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Client entry point: module registry, config, key binding, HUD and render hooks. */
public final class GrinchMod implements ClientModInitializer {
    public static final String MOD_ID = "grinchmobile";
    public static final String NAME = "Grinch";
    public static final String VERSION = "1.0.0";
    public static final Logger LOGGER = LoggerFactory.getLogger("GrinchMobile");

    private static GrinchMod instance;

    private final ModuleManager modules = new ModuleManager();
    private ConfigManager config;
    private KeyMapping openKey;
    private PrimeChunkFinderModule primeFinder;
    private final Map<Module, Boolean> bindWasDown = new HashMap<>();

    public static GrinchMod get() {
        return instance;
    }

    public ModuleManager modules() {
        return modules;
    }

    public ConfigManager config() {
        return config;
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        config = new ConfigManager();

        HudModule hud = new HudModule();
        hud.restoreEnabled(true);
        modules.register(hud);
        modules.register(primeFinder = new PrimeChunkFinderModule());
        modules.register(new PlayerBypassModule());
        modules.register(new BlockEspModule());
        modules.register(new SpawnerEspModule());
        modules.register(new StorageEspModule());
        modules.register(new PlayerEspModule());
        modules.register(new ItemEspModule());
        modules.register(new TracersModule());
        modules.register(new RadarModule());

        config.load();
        for (Module m : modules.all()) {
            if (m.isEnabled()) {
                try {
                    m.onEnable();
                } catch (Throwable t) {
                    LOGGER.error("Could not enable module {}", m.id, t);
                }
            }
        }
        LOGGER.info("Grinch Mobile {} loaded: {} modules", VERSION, modules.all().size());

        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.grinchmobile.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> primeFinder.onChunkLoad(level, chunk));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), this::renderHud);
        ScreenEvents.AFTER_INIT.register(this::onScreenInit);
    }

    public void onModuleToggled(Module module) {
        int color = module.isEnabled() ? Palette.hueColor(HudModule.hue()) : Palette.TEXT_DIM;
        Notify.push(module.name + (module.isEnabled() ? " enabled" : " disabled"), color, 2.2f);
        if (config != null) config.scheduleSave();
    }

    private void onEndTick(Minecraft mc) {
        config.tick();
        while (openKey != null && openKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new GrinchGuiScreen(modules));
        }
        if (mc.player == null) return;
        boolean inGame = mc.screen == null;
        for (Module m : modules.all()) {
            int bind = m.getBindKey();
            if (bind > 0) {
                boolean down = inGame && InputConstants.isKeyDown(mc.getWindow(), bind);
                boolean was = Boolean.TRUE.equals(bindWasDown.get(m));
                if (down && !was) m.toggle();
                bindWasDown.put(m, down);
            }
            if (m.isEnabled()) {
                try {
                    m.onTick(mc);
                } catch (Throwable t) {
                    LOGGER.error("Module {} failed in tick", m.id, t);
                }
            }
        }
    }

    private void renderHud(GuiGraphics graphics, net.minecraft.client.DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        float tickDelta = deltaTracker.getGameTimeDeltaPartialTick(false);
        if (mc.player == null) return;
        for (Module m : modules.all()) {
            if (!m.isEnabled()) continue;
            try {
                m.onHud(graphics, mc, tickDelta);
            } catch (Throwable t) {
                LOGGER.error("Module {} failed in HUD render", m.id, t);
            }
        }
        drawNotifications(graphics);
    }

    private void drawNotifications(GuiGraphics graphics) {
        List<Notify.Entry> entries = Notify.snapshot();
        if (entries.isEmpty()) return;
        float ny = Render.height() - 10f;
        long now = System.currentTimeMillis();
        for (int i = entries.size() - 1; i >= 0 && i >= entries.size() - 8; i--) {
            Notify.Entry n = entries.get(i);
            float age = (now - n.born) / 1000f;
            float remain = n.lifeSeconds - age;
            if (remain < 0) continue;
            float alpha = remain < 0.4f ? remain / 0.4f : 1f;
            float in = Math.min(1f, age / 0.15f);
            float slide = (1f - in) * (1f - in) * 30f;
            int tw = Render.textWidth(n.text);
            float w = tw + 22f, h = 18f;
            float x = Render.width() - 8f - w + slide;
            float y = ny - h;
            Render.fill(graphics, x, y, x + w, y + h, Palette.alpha(0xFF1A1A22, Math.round(0xE6 * alpha * in)));
            Render.fill(graphics, x + 5, y + 4, x + 8, y + h - 4, Palette.alpha(n.color, Math.round(0xFF * alpha * in)));
            Render.text(graphics, n.text, x + 13, y + 5, Palette.alpha(Palette.TEXT, Math.round(0xFF * alpha * in)));
            ny = y - 5f;
        }
    }

    private void onScreenInit(Minecraft mc, net.minecraft.client.gui.screens.Screen screen, int scaledWidth, int scaledHeight) {
        if (!(screen instanceof TitleScreen) && !(screen instanceof PauseScreen)) return;
        int w = 104, h = 20;
        int x = scaledWidth - w - 8;
        // On the pause screen the top area is free; on the title screen put it top-left above the logo area.
        int y = screen instanceof PauseScreen ? 8 : 8;
        Button button = Button.builder(Component.literal("Grinch GUI"), b -> mc.setScreen(new GrinchGuiScreen(modules)))
            .bounds(x, y, w, h)
            .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Open Grinch Mobile")))
            .build();
        Screens.getButtons(screen).add(button);
    }
}
