package dev.folio.notes;

import android.content.Context;
import android.content.SharedPreferences;

/** Thirty hand-tuned glassmorphism palettes. The selected id is stored in app preferences. */
public final class FolioTheme {
    public static final String PREFS = "folio_settings";
    public static final String PREF_THEME = "theme_id";
    public static final String DEFAULT_ID = "amber";

    public final String id;
    public final String name;
    public final int accent;
    public final int accentFg;
    public final int bgTop;
    public final int bgMid;
    public final int bgBottom;
    public final int glow1;
    public final int glow2;
    public final int glow3;

    private FolioTheme(String id, String name, int accent, int accentFg, int bgTop, int bgMid, int bgBottom,
                       int glow1, int glow2, int glow3) {
        this.id = id;
        this.name = name;
        this.accent = accent;
        this.accentFg = accentFg;
        this.bgTop = bgTop;
        this.bgMid = bgMid;
        this.bgBottom = bgBottom;
        this.glow1 = glow1;
        this.glow2 = glow2;
        this.glow3 = glow3;
    }

    public static final FolioTheme[] THEMES = new FolioTheme[]{
            new FolioTheme("amber", "Amber Glass", 0xFFFFD60A, 0xFF17171E,
                    0xFF151522, 0xFF0D0D16, 0xFF07070C, 0xFFFFD60A, 0xFFBF5AF2, 0xFF0A84FF),
            new FolioTheme("aurora", "Aurora Violet", 0xFFBF5AF2, 0xFF140C1F,
                    0xFF17132A, 0xFF0D0A19, 0xFF06050D, 0xFFBF5AF2, 0xFF5E5CE6, 0xFF64D2FF),
            new FolioTheme("ocean", "Ocean Depths", 0xFF64D2FF, 0xFF05141C,
                    0xFF0C1B2A, 0xFF07111C, 0xFF03070D, 0xFF0A84FF, 0xFF64D2FF, 0xFF30D158),
            new FolioTheme("emerald", "Emerald Night", 0xFF30D158, 0xFF06170C,
                    0xFF0E2118, 0xFF08130F, 0xFF040906, 0xFF30D158, 0xFF0A84FF, 0xFFA3E635),
            new FolioTheme("rose", "Rose Quartz", 0xFFFF6B9D, 0xFF22101A,
                    0xFF2A1422, 0xFF180D17, 0xFF0B060B, 0xFFFF375F, 0xFFFF9F0A, 0xFFBF5AF2),
            new FolioTheme("sunset", "Sunset Drive", 0xFFFF9F0A, 0xFF221205,
                    0xFF2B1710, 0xFF170D0B, 0xFF090506, 0xFFFF9F0A, 0xFFFF375F, 0xFFBF5AF2),
            new FolioTheme("cyberpunk", "Cyberpunk", 0xFF00F0FF, 0xFF061417,
                    0xFF16102B, 0xFF0B0819, 0xFF04030C, 0xFFFF2D95, 0xFF00F0FF, 0xFF8B5CF6),
            new FolioTheme("terminal", "Terminal Green", 0xFF4AF626, 0xFF071405,
                    0xFF0C1710, 0xFF060D09, 0xFF020503, 0xFF4AF626, 0xFF16A34A, 0xFF22D3EE),
            new FolioTheme("sakura", "Sakura Dusk", 0xFFFFB7C5, 0xFF26131A,
                    0xFF2A1621, 0xFF180D15, 0xFF0B0509, 0xFFFF7EB6, 0xFFC084FC, 0xFFFDA4AF),
            new FolioTheme("mono", "Monochrome", 0xFFE5E5EA, 0xFF111114,
                    0xFF1C1C20, 0xFF111114, 0xFF060608, 0xFF8E8E93, 0xFFD1D1D6, 0xFF636366),
            new FolioTheme("nord", "Nord Frost", 0xFF88C0D0, 0xFF101A20,
                    0xFF1B2430, 0xFF121922, 0xFF080C11, 0xFF88C0D0, 0xFF81A1C1, 0xFFA3BE8C),
            new FolioTheme("dracula", "Dracula", 0xFFBD93F9, 0xFF160F24,
                    0xFF21222C, 0xFF15161E, 0xFF090A0F, 0xFFFF79C6, 0xFFBD93F9, 0xFF8BE9FD),
            new FolioTheme("tokyo", "Tokyo Night", 0xFF7AA2F7, 0xFF0B1220,
                    0xFF1A1B2E, 0xFF111222, 0xFF070812, 0xFF7AA2F7, 0xFFBB9AF7, 0xFF7DCFFF),
            new FolioTheme("catppuccin", "Catppuccin Mocha", 0xFFCBA6F7, 0xFF181322,
                    0xFF1E1E2E, 0xFF161622, 0xFF0B0B13, 0xFFCBA6F7, 0xFF89DCEB, 0xFFF5C2E7),
            new FolioTheme("gruvbox", "Gruvbox Glow", 0xFFFABD2F, 0xFF1D160A,
                    0xFF282828, 0xFF1D2021, 0xFF0F0F0F, 0xFFFE8019, 0xFFFABD2F, 0xFFB8BB26),
            new FolioTheme("solar", "Solar Flare", 0xFFFF7A00, 0xFF211003,
                    0xFF2A1608, 0xFF180D06, 0xFF0A0503, 0xFFFF7A00, 0xFFFFD60A, 0xFFFF3B30),
            new FolioTheme("arctic", "Arctic Ice", 0xFFA5F3FC, 0xFF08181C,
                    0xFF13242C, 0xFF0B171D, 0xFF050B0E, 0xFF67E8F9, 0xFFBAE6FD, 0xFF818CF8),
            new FolioTheme("lavender", "Lavender Haze", 0xFFC4B5FD, 0xFF17122A,
                    0xFF201A36, 0xFF141024, 0xFF0A0715, 0xFFA78BFA, 0xFFF0ABFC, 0xFF93C5FD),
            new FolioTheme("crimson", "Crimson Velvet", 0xFFFF453A, 0xFF240907,
                    0xFF2B1215, 0xFF190B0E, 0xFF0B0506, 0xFFFF453A, 0xFFFF9F0A, 0xFFBF5AF2),
            new FolioTheme("mint", "Mint Breeze", 0xFF5EEAD4, 0xFF06201C,
                    0xFF0F2523, 0xFF091614, 0xFF040A09, 0xFF2DD4BF, 0xFF86EFAC, 0xFF38BDF8),
            new FolioTheme("golden", "Golden Hour", 0xFFFBBF24, 0xFF211606,
                    0xFF2A1F0D, 0xFF181208, 0xFF0A0704, 0xFFF59E0B, 0xFFFB7185, 0xFFA855F7),
            new FolioTheme("midnight", "Midnight Blue", 0xFF3B82F6, 0xFF081026,
                    0xFF0F1B36, 0xFF091226, 0xFF040813, 0xFF3B82F6, 0xFF6366F1, 0xFF22D3EE),
            new FolioTheme("magma", "Magma", 0xFFFF5E3A, 0xFF220B06,
                    0xFF2A120E, 0xFF180B0A, 0xFF090404, 0xFFEF4444, 0xFFF97316, 0xFF7C2D12),
            new FolioTheme("forest", "Forest Moss", 0xFF84CC16, 0xFF101805,
                    0xFF17210F, 0xFF0E1509, 0xFF060903, 0xFF65A30D, 0xFF14B8A6, 0xFFA3E635),
            new FolioTheme("coffee", "Coffee Cream", 0xFFD4A373, 0xFF23180E,
                    0xFF261C15, 0xFF17110D, 0xFF0A0705, 0xFFD4A373, 0xFFFAEDCD, 0xFFB08968),
            new FolioTheme("indigo", "Electric Indigo", 0xFF818CF8, 0xFF0C0F2A,
                    0xFF191B3D, 0xFF0F1128, 0xFF070814, 0xFF6366F1, 0xFFEC4899, 0xFF22D3EE),
            new FolioTheme("peach", "Peach Soda", 0xFFFDBA74, 0xFF26150A,
                    0xFF2A1A20, 0xFF1A1018, 0xFF0B070B, 0xFFFB923C, 0xFFF472B6, 0xFFFDE68A),
            new FolioTheme("opal", "Opal", 0xFFE879F9, 0xFF210B24,
                    0xFF241533, 0xFF160E22, 0xFF0A0711, 0xFFE879F9, 0xFF38BDF8, 0xFFFDE047),
            new FolioTheme("matrix", "Cyan Matrix", 0xFF22D3EE, 0xFF05181C,
                    0xFF0B1D25, 0xFF071319, 0xFF03080B, 0xFF06B6D4, 0xFF10B981, 0xFF3B82F6),
            new FolioTheme("royal", "Royal Gold", 0xFFEAB308, 0xFF201805,
                    0xFF241E0C, 0xFF151107, 0xFF080602, 0xFFEAB308, 0xFFF97316, 0xFF8B5CF6)
    };

    private FolioTheme() {
        this("amber", "Amber Glass", 0xFFFFD60A, 0xFF17171E,
                0xFF151522, 0xFF0D0D16, 0xFF07070C, 0xFFFFD60A, 0xFFBF5AF2, 0xFF0A84FF);
    }

    public static FolioTheme byId(String id) {
        if (id != null) {
            for (FolioTheme theme : THEMES) {
                if (theme.id.equals(id)) return theme;
            }
        }
        return THEMES[0];
    }

    public static String currentId(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return byId(prefs.getString(PREF_THEME, DEFAULT_ID)).id;
    }

    public static FolioTheme current(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return byId(prefs.getString(PREF_THEME, DEFAULT_ID));
    }

    public static void setCurrent(Context context, String id) {
        FolioTheme theme = byId(id);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(PREF_THEME, theme.id).apply();
    }
}
