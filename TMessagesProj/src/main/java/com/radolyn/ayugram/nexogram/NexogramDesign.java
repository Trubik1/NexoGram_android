package com.radolyn.ayugram.nexogram;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

/** Immutable, Android-independent design snapshot. Zero inherits, THEME explicitly opts out. */
public final class NexogramDesign {
    public static final int INHERIT = 0;
    public static final int THEME = 1;

    public enum Slot {
        ACCENT(null),
        BUTTONS(ACCENT), SLIDERS(ACCENT), CHIPS(ACCENT),
        VOICE(ACCENT, "voice_record_accent_color"), VIDEO(VOICE), RING(VIDEO),
        WAVE(VOICE), RECORD_CONTROLS(VOICE), DICTATION(VOICE),
        INPUT_ICONS(ACCENT), CURSOR(ACCENT), SEND(ACCENT), FOCUS(ACCENT),
        INPUT_SCROLL(ACCENT), CHAT_SCROLL(ACCENT),
        INCOMING(null), INCOMING_TEXT(null), OUTGOING(null), OUTGOING_TEXT(null),
        GLASS(null), WALLPAPER(null);

        public final Slot parent;
        public final String key;

        Slot(Slot parent) { this(parent, null); }

        Slot(Slot parent, String key) {
            this.parent = parent;
            this.key = key == null ? "design_color_" + name().toLowerCase(Locale.ROOT) : key;
        }
    }

    /** -1 preserves Telegram's original value, 0..100 is an explicit setting. */
    public enum Level {
        DENSITY, BLUR, WALLPAPER_STRENGTH, BUBBLE_OPACITY, BUBBLE_RADIUS;

        public final String key = "design_level_" + name().toLowerCase(Locale.ROOT);
    }

    /** Material 3 Expressive icon/badge silhouette shapes backed by bundled Lottie vectors. */
    public enum Shape {
        CIRCLE("circle", "Круг", "Circle"),
        COOKIE_4("cookie4", "Печенье 4", "4-Cookie"),
        COOKIE_6("cookie6", "Печенье 6", "6-Cookie"),
        CLOVER_8("clover8", "Клевер", "Clover"),
        FLOWER("flower", "Цветок", "Flower"),
        GEM("gem", "Кристалл", "Gem"),
        SOFTBURST("softburst", "Вспышка", "Burst"),
        ARCH("arch", "Арка", "Arch"),
        PILL("pill", "Капсула", "Pill");

        public final String key;
        public final String titleRu;
        public final String titleEn;

        Shape(String key, String titleRu, String titleEn) {
            this.key = key;
            this.titleRu = titleRu;
            this.titleEn = titleEn;
        }

        public static Shape fromKey(String key) {
            if (key != null) {
                for (Shape s : values()) {
                    if (s.key.equals(key)) return s;
                }
            }
            return CIRCLE;
        }
    }

    /** Curated incoming + outgoing bubble color pairs tuned for both dark and light themes. */
    public enum BubblePair {
        SAPPHIRE("Сапфир", "Sapphire", 0xff1e2a3a, 0xff215fc7, 0xffffffff, 0xffdceaff),
        CEDAR("Хвоя", "Cedar", 0xff1b2b27, 0xff117461, 0xfff5fbf9, 0xffd2f0e8),
        GARNET("Гранат", "Garnet", 0xff2d2026, 0xffa62c49, 0xfffcf5f7, 0xfff7d4dc),
        AMETHYST("Аметист", "Amethyst", 0xff241f31, 0xff5d49a6, 0xfff7f5fc, 0xffe2daf9),
        AMBER("Янтарь", "Amber", 0xff2c241b, 0xffa86314, 0xfffdf8f2, 0xfffbe2c2),
        GRAPHITE("Моно", "Mono", 0xff23272e, 0xff424b57, 0xfff3f4f6, 0xffdce1e8);

        public final String titleRu;
        public final String titleEn;
        public final int inDark, outDark, inLight, outLight;

        BubblePair(String titleRu, String titleEn, int inDark, int outDark, int inLight, int outLight) {
            this.titleRu = titleRu;
            this.titleEn = titleEn;
            this.inDark = inDark;
            this.outDark = outDark;
            this.inLight = inLight;
            this.outLight = outLight;
        }

        public int incoming(boolean dark) { return dark ? inDark : inLight; }
        public int outgoing(boolean dark) { return dark ? outDark : outLight; }

        public NexogramDesign apply(NexogramDesign base, boolean dark) {
            return base.withColor(Slot.INCOMING, incoming(dark))
                    .withColor(Slot.OUTGOING, outgoing(dark));
        }

        public boolean matches(NexogramDesign design, boolean dark) {
            return design.raw(Slot.INCOMING) == incoming(dark)
                    && design.raw(Slot.OUTGOING) == outgoing(dark);
        }
    }

    public enum Preset {
        SAPPHIRE("Сапфир", 0xff215fc7, 0xff3973c2, 0xff346cbd, 72, 58),
        CEDAR("Хвоя", 0xff117461, 0xff338577, 0xff357669, 75, 50),
        GARNET("Гранат", 0xffbd334d, 0xffb3586d, 0xffa7445e, 78, 55),
        AMETHYST("Аметист", 0xff6750a4, 0xff7e67bc, 0xff5a4594, 76, 54),
        GRAPHITE("Графит", 0xff52647c, 0xff687a91, 0xff495d72, 82, 45);

        public final String title;
        public final int accent;
        private final int tint, wallpaper, density, blur;

        Preset(String title, int accent, int tint, int wallpaper, int density, int blur) {
            this.title = title;
            this.accent = accent;
            this.tint = tint;
            this.wallpaper = wallpaper;
            this.density = density;
            this.blur = blur;
        }

        public NexogramDesign design() {
            return applyTo(DEFAULT);
        }

        public boolean matchesPalette(NexogramDesign design) {
            return design.raw(Slot.ACCENT) == accent && design.raw(Slot.GLASS) == tint
                    && design.raw(Slot.WALLPAPER) == wallpaper && design.level(Level.WALLPAPER_STRENGTH) == 12
                    && design.level(Level.DENSITY) == density && design.level(Level.BLUR) == blur;
        }

        /** Presets change their own six fields only. Individual colors and chat geometry stay intact. */
        public NexogramDesign applyTo(NexogramDesign base) {
            return base.withColor(Slot.ACCENT, accent).withColor(Slot.GLASS, tint)
                    .withColor(Slot.WALLPAPER, wallpaper).withLevel(Level.WALLPAPER_STRENGTH, 12)
                    .withLevel(Level.DENSITY, density).withLevel(Level.BLUR, blur);
        }
    }

    private static final Slot[] SLOTS = Slot.values();
    private static final Level[] LEVELS = Level.values();
    public static final NexogramDesign DEFAULT = read(null);

    private final int[] colors, levels, resolved;
    private final boolean customized;

    private NexogramDesign(int[] colors, int[] levels) {
        this.colors = colors;
        this.levels = levels;
        resolved = new int[colors.length];
        boolean active = false;
        for (Slot slot : SLOTS) {
            int value = colors[slot.ordinal()];
            if (value == INHERIT && slot.parent != null) value = resolved[slot.parent.ordinal()];
            if (value == THEME) value = 0;
            resolved[slot.ordinal()] = value;
            active |= value != 0;
        }
        for (int level : levels) active |= level >= 0;
        customized = active;
    }

    public static NexogramDesign read(Map<String, ?> values) {
        int[] colors = new int[SLOTS.length];
        int[] levels = new int[LEVELS.length];
        for (Slot slot : SLOTS) {
            Object value = values == null ? null : values.get(slot.key);
            if (value instanceof Integer) colors[slot.ordinal()] = normalizeColor((Integer) value);
        }
        for (Level level : LEVELS) {
            Object value = values == null ? null : values.get(level.key);
            levels[level.ordinal()] = value instanceof Integer ? clampLevel((Integer) value) : -1;
        }
        return new NexogramDesign(colors, levels);
    }

    private static int normalizeColor(int color) {
        return color == INHERIT || color == THEME ? color : color | 0xff000000;
    }

    private static int clampLevel(int level) {
        return Math.max(-1, Math.min(100, level));
    }

    public boolean isCustomized() { return customized; }
    public int raw(Slot slot) { return colors[slot.ordinal()]; }
    public int level(Level level) { return levels[level.ordinal()]; }
    public boolean has(Slot slot) { return resolved[slot.ordinal()] != 0; }

    public int color(Slot slot, int theme) {
        int value = resolved[slot.ordinal()];
        return value == 0 ? theme : value;
    }

    public NexogramDesign withColor(Slot slot, int argb) {
        int[] next = colors.clone();
        next[slot.ordinal()] = normalizeColor(argb);
        return new NexogramDesign(next, levels);
    }

    public NexogramDesign theme(Slot slot) {
        return withColor(slot, slot.parent == null ? INHERIT : THEME);
    }

    public NexogramDesign inherit(Slot slot) {
        return withColor(slot, INHERIT);
    }

    public NexogramDesign withLevel(Level level, int value) {
        int[] next = levels.clone();
        next[level.ordinal()] = clampLevel(value);
        return new NexogramDesign(colors, next);
    }

    public Preset preset() {
        for (Preset preset : Preset.values()) if (equals(preset.design())) return preset;
        return null;
    }

    /** Never make an intentionally invisible layer opaque. Preserve Telegram's alpha by default. */
    public int glass(int base) {
        if ((base >>> 24) == 0) return base;
        int density = level(Level.DENSITY);
        if (!has(Slot.GLASS) && density < 0) return base;
        int alpha = density < 0 ? base >>> 24 : Math.round(255f * density / 100f);
        int color = has(Slot.GLASS) ? blend(base, color(Slot.GLASS, base), 0.22f) : base;
        return (alpha << 24) | (color & 0x00ffffff);
    }

    /** The engine's zero-radius / power-saving path is never promoted to a blur pass. */
    public float blur(float radius) {
        int amount = level(Level.BLUR);
        if (radius <= 0 || amount < 0) return radius;
        return radius * (amount / 50f);
    }

    public int blurPixels(int radius) {
        if (radius <= 0 || level(Level.BLUR) == 0) return 0;
        return Math.max(1, Math.round(blur(radius)));
    }

    /** Menus with paragraphs need a backing even on devices without a blur engine. */
    public int dialogGlass(int base) {
        int color = glass(base);
        if (level(Level.DENSITY) < 0 || (base >>> 24) == 0) return color;
        int minimum = Math.min(base >>> 24, 184);
        return (Math.max(minimum, color >>> 24) << 24) | (color & 0x00ffffff);
    }

    public int wallpaperOverlay() {
        if (!has(Slot.WALLPAPER)) return 0;
        int level = level(Level.WALLPAPER_STRENGTH);
        int alpha = Math.round(255f * (level < 0 ? 16 : level) / 100f);
        return alpha << 24 | (color(Slot.WALLPAPER, 0) & 0x00ffffff);
    }

    public int bubble(boolean outgoing, int theme, boolean selected) {
        Slot slot = outgoing ? Slot.OUTGOING : Slot.INCOMING;
        int level = level(Level.BUBBLE_OPACITY);
        if (!has(slot) && level < 0) return theme;
        int color = color(slot, theme);
        if (selected && has(slot)) color = blend(color, foreground(color), 0.14f);
        // Keep enough material behind message text when the wallpaper is highly detailed.
        int alpha = level < 0 ? color >>> 24 : Math.round(255f * (0.6f + 0.4f * level / 100f));
        return alpha << 24 | (color & 0x00ffffff);
    }

    /** The raw override is always kept. Only the displayed foreground is adapted for legibility. */
    public int onSurface(Slot slot, int theme, int surface, double minimum) {
        return has(slot) ? readable(color(slot, theme), surface, minimum) : theme;
    }

    public static int over(int color, int base) {
        return blend(base | 0xff000000, color | 0xff000000, (color >>> 24) / 255f);
    }

    /** Approximate the backing color in previews and on glass without sampling a private wallpaper image. */
    public int wallpaperSurface(int wallpaper, int surface) {
        int base = (wallpaper >>> 24) == 0 ? surface : blend(wallpaper, surface, .42f);
        return over(wallpaperOverlay(), base);
    }

    public int panelSurface(int panel, int wallpaper) {
        return over(glass(0xd7000000 | (panel & 0x00ffffff)), wallpaper);
    }

    public int bubbleText(boolean outgoing, int themeText, int fallbackBubble) {
        return bubbleTextOn(outgoing, themeText, color(outgoing ? Slot.OUTGOING : Slot.INCOMING, fallbackBubble));
    }

    public int bubbleTextOn(boolean outgoing, int themeText, int visibleBubble) {
        Slot text = outgoing ? Slot.OUTGOING_TEXT : Slot.INCOMING_TEXT;
        Slot background = outgoing ? Slot.OUTGOING : Slot.INCOMING;
        if (!has(text) && !has(background) && level(Level.BUBBLE_OPACITY) < 0) return themeText;
        int desired = color(text, themeText);
        return (visibleBubble >>> 24) == 0 ? desired : readable(desired, visibleBubble, 4.5);
    }

    /** Maps Level.BUBBLE_RADIUS (0..100) to 4..22dp, preserving stockDp when unset (-1). */
    public int bubbleRadiusDp(int stockDp) {
        int raw = level(Level.BUBBLE_RADIUS);
        if (raw < 0) return stockDp;
        return 4 + Math.round(18f * raw / 100f);
    }

    /** The transient transcript belongs to the recording. The send button and the glass have separate colors. */
    public int liveWordStart(int adaptiveThemeTint) {
        return color(Slot.VOICE, adaptiveThemeTint);
    }

    public int liveWordStartOn(int adaptiveThemeTint, int panel) {
        return onSurface(Slot.VOICE, adaptiveThemeTint, panel, 4.5);
    }

    /** Hold the arrival color for the first fifth, then ease into the unchanged chat text. */
    public static float liveWordProgress(float ageFraction) {
        float t = Math.max(0f, Math.min(1f, (ageFraction - .2f) / .8f));
        return t * t * (3f - 2f * t);
    }

    public int zoomLabel(int panel, int themeLabel) {
        return has(Slot.VIDEO) ? readable(color(Slot.VIDEO, themeLabel), panel, 4.5) : themeLabel;
    }

    /** The shader and the grain brush need the same three stops, including for neutral colors. */
    public int waveTone(int index, int stock) {
        if (!has(Slot.WAVE)) return stock;
        int color = color(Slot.WAVE, stock);
        if (index == 1) return blend(color, 0xffffffff, .30f);
        if (index == 2) return blend(color, 0xffffffff, .12f);
        return color;
    }

    /** DictationGlow anchors, highlight, rim and two button stops. False leaves the adaptive palette intact. */
    public boolean fillDictationPalette(int[] palette) {
        if (!has(Slot.DICTATION)) return false;
        int accent = color(Slot.DICTATION, 0);
        palette[0] = palette[4] = palette[5] = accent;
        palette[1] = blend(accent, 0xffffffff, .30f);
        palette[2] = blend(accent, 0xff000000, .17f);
        palette[3] = blend(accent, 0xffffffff, .56f);
        palette[6] = blend(accent, 0xffffffff, .12f);
        return true;
    }

    public int recordRing(boolean video, int body) {
        if (!video || !has(Slot.RING)) return 0;
        int ring = color(Slot.RING, 0);
        return ring == body ? blend(ring, foreground(ring), .26f) : ring;
    }

    public static int blend(int from, int to, float t) {
        t = Math.max(0, Math.min(t, 1));
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 255, b = (to >>> shift) & 255;
            result |= Math.round(a + (b - a) * t) << shift;
        }
        return result;
    }

    // Used while drawing. Keep exponentiation out of the frame loop.
    private static final double[] LINEAR = new double[256];
    static {
        for (int i = 0; i < LINEAR.length; i++) {
            double c = i / 255.0;
            LINEAR[i] = c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
    }

    private static double linear(int value) {
        return LINEAR[value & 255];
    }

    private static double luminance(int color) {
        return 0.2126 * linear(color >>> 16) + 0.7152 * linear(color >>> 8) + 0.0722 * linear(color);
    }

    public static double contrast(int first, int second) {
        double a = luminance(first), b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    public static int foreground(int color) {
        return luminance(color) > 0.1791287847 ? 0xff000000 : 0xffffffff;
    }

    /** Find the smallest adjustment towards the higher-contrast neutral. */
    public static int readable(int desired, int background, double ratio) {
        if (contrast(desired, background) >= ratio) return desired;
        int target = foreground(background);
        float lo = 0, hi = 1;
        for (int i = 0; i < 9; i++) {
            float mid = (lo + hi) / 2f;
            if (contrast(blend(desired, target, mid), background) >= ratio) hi = mid;
            else lo = mid;
        }
        return blend(desired, target, hi);
    }

    public static int parseHex(String s) {
        if (s == null) return 0;
        String value = s.trim();
        if (value.startsWith("#")) value = value.substring(1);
        if (!value.matches("[0-9a-fA-F]{6}")) return 0;
        return 0xff000000 | Integer.parseInt(value, 16);
    }

    public static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xffffff);
    }

    @Override public boolean equals(Object obj) {
        if (!(obj instanceof NexogramDesign)) return false;
        NexogramDesign other = (NexogramDesign) obj;
        return Arrays.equals(colors, other.colors) && Arrays.equals(levels, other.levels);
    }

    @Override public int hashCode() {
        return 31 * Arrays.hashCode(colors) + Arrays.hashCode(levels);
    }
}
