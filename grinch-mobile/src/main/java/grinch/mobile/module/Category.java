package grinch.mobile.module;

public enum Category {
    BASE_FINDING("Base Finding", "BF"),
    VISUAL("Visual", "VS");

    public final String label;
    public final String shortLabel;

    Category(String label, String shortLabel) {
        this.label = label;
        this.shortLabel = shortLabel;
    }
}
