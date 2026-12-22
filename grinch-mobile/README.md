# Grinch Mobile 1.0.0

Pure-Java Fabric port of the Grinch base-finding tools for Minecraft **1.21.11**.
No native library, so it runs on desktop and on Android launchers such as **Mojo Launcher**.

## Install on Mojo Launcher

1. Install Fabric for Minecraft 1.21.11 in Mojo Launcher.
2. Put `grinch-mobile-1.0.0.jar` and Fabric API (0.141.6+1.21.11 or newer) in the instance `mods` folder.
3. Start the game. Tap **Grinch GUI** on the title screen or the pause screen.
4. On desktop, press **Right Shift** to open the GUI.

## GUI

- Left: category tabs.
- Middle: module list. Tap a module to select it. Tap the switch to enable or disable it.
- Right: module panel. Big enable button, key bind, and all settings.
- Settings: tap toggles, drag sliders, tap values to change them. Drag lists to scroll, or use the mouse wheel.
- The configuration is saved to `config/grinchmobile/config.json`.

## Base Finding modules

| Module | What it does |
| --- | --- |
| Player Bypass | Uses mob entity-ID ages and recent activity to score chunks and suggest possible base areas. Shows a status card and mini-map. |
| Prime Chunk Finder | Scans chunk block light and redstone blocks below Y 0 (full height in the End) and marks chunks with new changes. |
| Block ESP | Highlights ores, spawners, chests, shulkers, portals and custom blocks. |
| Spawner ESP | Highlights monster spawners and trial spawners. |
| Storage ESP | Highlights chests, shulker boxes, barrels, hoppers, furnaces and more. |
| Player ESP | Boxes, health bar, skeleton, armour and name labels for players. |
| Item ESP | Highlights valuables on the ground. |
| Tracers | Lines from the crosshair to players and mobs. |
| Radar | Corner radar with nearby players and mobs. |
| HUD (Visual) | Watermark, active module list, FPS, GUI theme hue. |

## Build

Needs JDK 21 and a Gradle 9 / Loom 1.20 environment:

```
gradle build
```

Output: `build/libs/grinch-mobile-1.0.0.jar`.

## Limits

- This jar was compiled and the base-finding math was tested on a PC. It was not yet tested in a running game or on a phone.
- Other Grinch categories (combat, movement, inventory utilities) are not ported yet.
- Auto TP is off by default. It only sends the configured command when no area is found for 30 seconds, with a 10-second minimum delay.
