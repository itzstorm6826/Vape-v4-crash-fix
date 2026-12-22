package grinch.mobile;

import java.util.ArrayList;
import java.util.List;

/** Small stack of pop-up messages shown by the HUD. */
public final class Notify {
    public static final class Entry {
        public final String text;
        public final int color;
        public final long born;
        public final float lifeSeconds;

        Entry(String text, int color, long born, float lifeSeconds) {
            this.text = text;
            this.color = color;
            this.born = born;
            this.lifeSeconds = lifeSeconds;
        }
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    public static void push(String text, int color, float lifeSeconds) {
        synchronized (ENTRIES) {
            ENTRIES.add(new Entry(text, color, System.currentTimeMillis(), lifeSeconds));
            while (ENTRIES.size() > 12) ENTRIES.remove(0);
        }
    }

    public static List<Entry> snapshot() {
        synchronized (ENTRIES) {
            long now = System.currentTimeMillis();
            ENTRIES.removeIf(e -> (now - e.born) / 1000f > e.lifeSeconds);
            return new ArrayList<>(ENTRIES);
        }
    }
}
