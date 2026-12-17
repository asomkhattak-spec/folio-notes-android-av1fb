package dev.folio.notes;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.OverScroller;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The whole Folio UI, drawn on a single hardware-accelerated canvas, with
 * native EditTexts layered over it for the title, body, and search box so text
 * editing, selection, and the system keyboard behave like a real Android app.
 */
public class FolioView extends ViewGroup {
    private static int ACCENT = 0xFFFFD60A;
    private static int ACCENT_FG = 0xFF17171E;
    private static final int TEXT_PRIMARY = 0xFFF8F8FC;
    private static final int TEXT_BODY = 0xFFD6D6E3;
    private static final int TEXT_MUTED = 0xFF8F8FA3;
    private static final int TEXT_DIM = 0xFF727286;
    private static final String[] TINT_KEYS = {"accent", "pink", "orange", "yellow", "green", "blue", "purple"};

    private final Context context;
    private final NoteStore store;
    private final DisplayMetrics dm;
    private final Typeface sans = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface mediumType = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint ellipsisPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF tmpRect = new RectF();
    private final RectF tmpRect2 = new RectF();

    private EditText searchEdit;
    private EditText titleEdit;
    private EditText bodyEdit;
    private boolean loadingFields = false;
    private boolean syncingSearch = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable saveRunnable;
    private Runnable toastTimer;
    private Runnable focusTitleRunnable;

    private int W = 0;
    private int H = 0;
    private final RectF searchRect = new RectF();
    private final RectF searchTextRect = new RectF();
    private final RectF clearRect = new RectF();
    private final RectF composeRect = new RectF();
    private final RectF titleRect = new RectF();
    private final RectF bodyRect = new RectF();
    private final RectF backRect = new RectF();
    private final RectF pinRect = new RectF();
    private final RectF trashRect = new RectF();
    private final RectF emptyButtonRect = new RectF();
    private final RectF toastRect = new RectF();
    private final RectF toastUndoRect = new RectF();
    private final RectF dockRect = new RectF();
    private final RectF dockVaultRect = new RectF();
    private final RectF dockAgentRect = new RectF();
    private final RectF dockWebRect = new RectF();
    private final RectF dockThemesRect = new RectF();
    private final RectF dockUpdateRect = new RectF();
    private final RectF agentPillRect = new RectF();
    private final RectF templateRect = new RectF();
    private final RectF moreRect = new RectF();
    private final RectF editorMoreRect = new RectF();
    private final RectF kindRect = new RectF();
    private final List<RectF> tintRects = new ArrayList<>();

    private float headerTop;
    private float headerH;
    private float listTop;
    private float listBottom;
    private float footerBaseline;
    private float topBarTop;
    private float topBarH;
    private float tintCenterY;

    private String query = "";
    private String activeId = null;
    private boolean editorOpen = false;
    private float openProgress = 0f;
    private ValueAnimator openAnimator = null;
    private boolean searchFocused = false;

    private float scrollY = 0f;
    private float listContentHeight = 0f;
    private float maxScroll = 0f;
    private final OverScroller scroller;
    private VelocityTracker velocityTracker = null;

    private static final class CardVisual {
        float top;
        float height;
        float appear = 0f;
        ValueAnimator topAnim;
        ValueAnimator appearAnim;
    }

    private static final class CardLayout {
        Note note;
        float top;
        float left;
        float width;
        float height;
        StaticLayout preview;
        CardVisual visual;
        String kind = "text";
        int checkedCount = 0;
        int totalCount = 0;
    }

    private final List<CardLayout> cards = new ArrayList<>();
    private final Map<String, CardVisual> visuals = new HashMap<>();
    private final Set<String> seenIds = new HashSet<>();

    private final Map<String, Float> pressMap = new HashMap<>();
    private final Map<String, ValueAnimator> pressAnims = new HashMap<>();
    private String pressedCardId = null;
    private String pressedControl = null;
    private boolean undoPressed = false;
    private boolean trackingList = false;
    private boolean draggingList = false;
    private float touchDownX = 0f;
    private float touchDownY = 0f;
    private float lastTouchY = 0f;
    private int activePointerId = -1;
    private final int touchSlop;

    private boolean isDirty = false;
    private float savedPulse = 0f;
    private ValueAnimator savedAnimator = null;

    private boolean toastActive = false;
    private float toastSlide = 0f;
    private float toastProgress = 1f;
    private String toastTitle = "";
    private boolean deletedValid = false;
    private Note deletedNote = null;
    private ValueAnimator toastAnimator = null;
    private ValueAnimator progressAnimator = null;

    private String editorTintKey = "accent";
    private String prevTintKey = "accent";
    private float tintMix = 1f;
    private ValueAnimator tintAnimator = null;

    private Shader bgLinear = null;
    private Shader glowAccentShader = null;
    private Shader glowPurpleShader = null;
    private Shader glowBlueShader = null;
    private Shader composeShader = null;
    private Shader cardGlossShader = null;
    private float cardGlossWidth = -1f;
    private Shader cardFillShader = null;
    private float cardFillWidth = -1f;
    private String cardFillTheme = null;
    private boolean zenMode = false;
    private Shader dockShader = null;
    private float dockShaderWidth = -1f;
    private final Map<String, Shader> tintGlowShaders = new HashMap<>();

    private boolean attached = false;
    private boolean windowVisible = true;
    private boolean applyingCodeSpans = false;
    private boolean gridMode = false;
    private String sortMode = "edited";
    private SharedPreferences prefs;
    private Runnable historyRunnable;
    private boolean restoringHistory = false;
    private String historyNoteId = null;

    private static final class Snapshot {
        final String title;
        final String body;
        Snapshot(String title, String body) { this.title = title; this.body = body; }
        boolean sameAs(String t, String b) {
            return (title == null ? "" : title).equals(t == null ? "" : t)
                    && (body == null ? "" : body).equals(b == null ? "" : b);
        }
    }
    private final Deque<Snapshot> undoStack = new ArrayDeque<>();
    private final Deque<Snapshot> redoStack = new ArrayDeque<>();
    private Snapshot lastCommitted = null;

    public FolioView(Context context, NoteStore store) {
        super(context);
        this.context = context;
        this.store = store;
        this.dm = context.getResources().getDisplayMetrics();
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        this.scroller = new OverScroller(context);
        Glass.applyTheme(context);
        ACCENT = Glass.ACCENT;
        ACCENT_FG = Glass.ACCENT_FG;
        prefs = context.getSharedPreferences("folio_settings", Context.MODE_PRIVATE);
        gridMode = "grid".equals(prefs.getString("view_mode", "list"));
        sortMode = prefs.getString("sort_mode", "edited");
        store.setSortMode(sortMode);
        store.sortNotes();
        historyRunnable = new Runnable() {
            @Override public void run() { pushHistorySnapshotNow(); }
        };
        setWillNotDraw(false);
        setClickable(true);
        setFocusable(true);
        initEditors();
        saveRunnable = new Runnable() {
            @Override public void run() { saveActive(); }
        };
        toastTimer = new Runnable() {
            @Override public void run() {
                if (toastActive) {
                    deletedValid = false;
                    deletedNote = null;
                    dismissToast();
                }
            }
        };
        focusTitleRunnable = new Runnable() {
            @Override public void run() {
                if (editorOpen && activeId != null) {
                    titleEdit.requestFocus();
                    titleEdit.setSelection(titleEdit.length());
                    showKeyboard(titleEdit);
                }
            }
        };
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, dm);
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, dm);
    }

    private static int withAlpha(int color, float alpha) {
        int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255f + 0.5f);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    private static int colorForTint(String key) {
        if ("pink".equals(key)) return 0xFFFF375F;
        if ("orange".equals(key)) return 0xFFFF9F0A;
        if ("yellow".equals(key)) return 0xFFFFD60A;
        if ("green".equals(key)) return 0xFF30D158;
        if ("blue".equals(key)) return 0xFF0A84FF;
        if ("purple".equals(key)) return 0xFFBF5AF2;
        return ACCENT;
    }

    private void initEditors() {
        searchEdit = makeEdit(InputType.TYPE_CLASS_TEXT,
                EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI,
                15f, false, 0xFFF2F2F8, 0xFF787888, "Search notes");
        searchEdit.setSingleLine(true);
        searchEdit.setGravity(Gravity.CENTER_VERTICAL);
        searchEdit.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                searchFocused = hasFocus;
                invalidate();
            }
        });
        searchEdit.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                if (syncingSearch) return;
                String next = s.toString();
                if (!next.equals(query)) {
                    query = next;
                    scrollY = 0f;
                    scroller.abortAnimation();
                    layoutList();
                    invalidate();
                }
            }
        });
        searchEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                hideKeyboard();
                searchEdit.clearFocus();
                return true;
            }
        });

        titleEdit = makeEdit(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                EditorInfo.IME_ACTION_NEXT, 32f, true, TEXT_PRIMARY, 0xFF4B4B5E, "Title");
        titleEdit.setSingleLine(true);
        titleEdit.setGravity(Gravity.CENTER_VERTICAL);
        titleEdit.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                if (!loadingFields) onTitleEdited(s.toString());
            }
        });
        titleEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_NEXT || actionId == EditorInfo.IME_ACTION_DONE) {
                    bodyEdit.requestFocus();
                    bodyEdit.setSelection(bodyEdit.length());
                    return true;
                }
                return false;
            }
        });

        bodyEdit = makeEdit(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                EditorInfo.IME_ACTION_NONE, 17f, false, TEXT_BODY, 0xFF56566A, "Start writing…");
        bodyEdit.setSingleLine(false);
        bodyEdit.setGravity(Gravity.TOP | Gravity.START);
        bodyEdit.setHorizontallyScrolling(false);
        bodyEdit.setLineSpacing(0f, 1.32f);
        bodyEdit.setOverScrollMode(View.OVER_SCROLL_NEVER);
        bodyEdit.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                if (applyingCodeSpans) return;
                if (!loadingFields) {
                    onBodyEdited(s.toString());
                    if (isActiveKind("code")) applyCodeSpans();
                }
            }
        });

        titleEdit.setVisibility(View.GONE);
        bodyEdit.setVisibility(View.GONE);
        addView(searchEdit);
        addView(titleEdit);
        addView(bodyEdit);
    }

    private EditText makeEdit(int inputType, int imeOptions, float sizeSp, boolean isBold,
                              int textColor, int hintColor, String hint) {
        EditText e = new EditText(context);
        e.setBackground(null);
        e.setPadding(0, 0, 0, 0);
        e.setIncludeFontPadding(false);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        e.setTypeface(isBold ? bold : sans);
        e.setTextColor(textColor);
        e.setHintTextColor(hintColor);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setImeOptions(imeOptions);
        e.setHighlightColor(withAlpha(ACCENT, 0.38f));
        e.setVerticalScrollBarEnabled(false);
        e.setHorizontalScrollBarEnabled(false);
        return e;
    }

    private abstract static class SimpleWatcher implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
    }

    // ---------------------------------------------------------------- layout

    private void computeLayout(int w, int h) {
        if (w <= 0 || h <= 0) return;
        boolean sizeChanged = (w != W || h != H);
        W = w;
        H = h;
        float m = dp(16);
        headerTop = dp(16);
        headerH = dp(46);
        float searchTop = headerTop + headerH + dp(14);
        float searchH = dp(44);
        searchRect.set(m, searchTop, w - m, searchTop + searchH);
        searchTextRect.set(searchRect.left + dp(42), searchRect.top + dp(6), searchRect.right - dp(40), searchRect.bottom - dp(6));
        clearRect.set(searchRect.right - dp(38), searchRect.centerY() - dp(18), searchRect.right, searchRect.centerY() + dp(18));
        composeRect.set(w - dp(22) - dp(44), headerTop + dp(1), w - dp(22), headerTop + dp(1) + dp(44));
        float templateSize = dp(38);
        templateRect.set(composeRect.left - dp(8) - templateSize, composeRect.centerY() - templateSize / 2f,
                composeRect.left - dp(8), composeRect.centerY() + templateSize / 2f);
        moreRect.set(templateRect.left - dp(8) - templateSize, templateRect.top,
                templateRect.left - dp(8), templateRect.bottom);

        float countBaseline = searchRect.bottom + dp(24);
        listTop = countBaseline + dp(10);
        float dockH = dp(64);
        float dockW = Math.min(w - dp(24), dp(384));
        float dockLeft = (w - dockW) / 2f;
        float dockTop = h - dp(14) - dockH;
        dockRect.set(dockLeft, dockTop, dockLeft + dockW, dockTop + dockH);
        float dockItemW = dockW / 5f;
        dockVaultRect.set(dockLeft, dockTop, dockLeft + dockItemW, dockTop + dockH);
        dockAgentRect.set(dockLeft + dockItemW, dockTop, dockLeft + dockItemW * 2f, dockTop + dockH);
        dockWebRect.set(dockLeft + dockItemW * 2f, dockTop, dockLeft + dockItemW * 3f, dockTop + dockH);
        dockThemesRect.set(dockLeft + dockItemW * 3f, dockTop, dockLeft + dockItemW * 4f, dockTop + dockH);
        dockUpdateRect.set(dockLeft + dockItemW * 4f, dockTop, dockLeft + dockW, dockTop + dockH);
        listBottom = dockTop - dp(8);

        topBarTop = dp(12);
        topBarH = dp(42);
        float btn = dp(40);
        float btnTop = topBarTop + (topBarH - btn) / 2f;
        backRect.set(dp(16), btnTop, dp(16) + btn, btnTop + btn);
        float em = dp(36);
        editorMoreRect.set(backRect.right + dp(8), topBarTop + (topBarH - em) / 2f,
                backRect.right + dp(8) + em, topBarTop + (topBarH + em) / 2f);
        trashRect.set(w - dp(16) - btn, btnTop, w - dp(16), btnTop + btn);
        pinRect.set(trashRect.left - dp(6) - btn, btnTop, trashRect.left - dp(6), btnTop + btn);
        tintCenterY = topBarTop + topBarH + dp(22);
        if (tintRects.size() != TINT_KEYS.length) {
            tintRects.clear();
            for (int i = 0; i < TINT_KEYS.length; i++) tintRects.add(new RectF());
        }
        for (int i = 0; i < TINT_KEYS.length; i++) {
            float cx = dp(24) + i * dp(28);
            tintRects.get(i).set(cx - dp(14), tintCenterY - dp(14), cx + dp(14), tintCenterY + dp(14));
        }
        agentPillRect.set(w - dp(16) - dp(88), tintCenterY - dp(15), w - dp(16), tintCenterY + dp(15));
        float titleTop = tintCenterY + dp(24);
        titleRect.set(dp(22), titleTop, w - dp(22), titleTop + dp(46));
        float bodyTop = titleRect.bottom + dp(6);
        footerBaseline = h - dp(18);
        kindRect.set(dp(22), footerBaseline - dp(15), dp(22) + dp(88), footerBaseline + dp(13));
        float bodyBottom = zenMode ? h - dp(20) : Math.max(bodyTop + dp(36), h - dp(44));
        bodyRect.set(dp(22), bodyTop, w - dp(22), bodyBottom);

        layoutList();
        if (sizeChanged) {
            scrollY = Math.max(0f, Math.min(scrollY, maxScroll));
        }
    }

    private void layoutList() {
        if (W <= 0 || H <= 0) return;
        List<Note> visible = store.visible(query);
        float gap = dp(10);
        float margin = dp(16);
        int cols = gridMode ? 2 : 1;
        float colW = gridMode ? (W - dp(32) - gap) / 2f : (W - dp(32));
        float rowH = dp(132);
        List<CardLayout> next = new ArrayList<>();
        Set<String> present = new HashSet<>();
        float topAccum = 0f;
        int index = 0;
        for (Note note : visible) {
            present.add(note.id);
            String kind = note.kind == null ? "text" : note.kind;
            int checkedCount = 0;
            int totalCount = 0;
            String preview;
            if ("checklist".equals(kind)) {
                preview = checklistPreview(note.body);
                int[] counts = checklistCounts(note.body);
                checkedCount = counts[0];
                totalCount = counts[1];
            } else {
                preview = collapseWhitespace(note.body);
            }
            float previewWidth = Math.max(dp(28), colW - (gridMode ? dp(28) : dp(34)));
            StaticLayout previewLayout = null;
            float previewH = 0f;
            if (!preview.isEmpty()) {
                TextPaint pp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                if ("code".equals(kind)) {
                    pp.setTextSize(sp(gridMode ? 11.5f : 12.5f));
                    pp.setTypeface(Typeface.MONOSPACE);
                    pp.setColor(0xFFA9BAD6);
                } else {
                    pp.setTextSize(sp(gridMode ? 12.5f : 13.5f));
                    pp.setTypeface(sans);
                    pp.setColor(0xFF9696A8);
                }
                int maxLines = gridMode ? 2 : ("text".equals(kind) ? 2 : 3);
                previewLayout = StaticLayout.Builder.obtain(preview, 0, preview.length(), pp, (int) previewWidth)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setMaxLines(maxLines)
                        .setEllipsize(TextUtils.TruncateAt.END)
                        .setLineSpacing(0f, 1.08f)
                        .setIncludePad(false)
                        .build();
                previewH = previewLayout.getHeight();
            }
            float titleH = dp(20);
            float footerH = dp(16);
            float h = gridMode ? rowH
                    : dp(15) + titleH + (previewH > 0 ? dp(5) + previewH : 0f) + dp(8) + footerH + dp(14);
            float left;
            float top;
            if (gridMode) {
                int col = index % cols;
                int row = index / cols;
                left = margin + col * (colW + gap);
                top = row * (rowH + gap);
            } else {
                left = margin;
                top = topAccum;
                topAccum += h + gap;
            }

            CardVisual visual = visuals.get(note.id);
            if (visual == null) {
                visual = new CardVisual();
                visual.top = top;
                visual.height = h;
                visuals.put(note.id, visual);
                if (seenIds.contains(note.id)) {
                    visual.appear = 1f;
                } else {
                    seenIds.add(note.id);
                    visual.appear = 0f;
                    startAppearAnim(note.id, index);
                }
            } else {
                visual.height = h;
                if (Math.abs(visual.top - top) > 0.5f) {
                    animateCardTop(visual, visual.top, top);
                }
            }
            CardLayout cl = new CardLayout();
            cl.note = note;
            cl.top = top;
            cl.left = left;
            cl.width = colW;
            cl.height = h;
            cl.preview = previewLayout;
            cl.visual = visual;
            cl.kind = kind;
            cl.checkedCount = checkedCount;
            cl.totalCount = totalCount;
            next.add(cl);
            index++;
        }

        Iterator<Map.Entry<String, CardVisual>> it = visuals.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, CardVisual> entry = it.next();
            if (!present.contains(entry.getKey())) {
                CardVisual visual = entry.getValue();
                if (visual.topAnim != null) visual.topAnim.cancel();
                if (visual.appearAnim != null) visual.appearAnim.cancel();
                it.remove();
            }
        }

        cards.clear();
        cards.addAll(next);
        if (gridMode) {
            int rows = (next.size() + 1) / 2;
            listContentHeight = rows == 0 ? 0f : rows * (rowH + gap) - gap;
        } else {
            listContentHeight = Math.max(0f, topAccum - (next.isEmpty() ? 0f : gap));
        }
        float listHeight = Math.max(0f, listBottom - listTop);
        maxScroll = Math.max(0f, listContentHeight - listHeight);
        scrollY = Math.max(0f, Math.min(scrollY, maxScroll));
    }

    private void startAppearAnim(final String id, int index) {
        final CardVisual visual = visuals.get(id);
        if (visual == null) return;
        if (visual.appearAnim != null) visual.appearAnim.cancel();
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(420);
        anim.setStartDelay(Math.min(index, 8) * 45L);
        anim.setInterpolator(new DecelerateInterpolator(1.8f));
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                CardVisual v = visuals.get(id);
                if (v != null) { v.appear = (float) a.getAnimatedValue(); invalidate(); }
            }
        });
        visual.appearAnim = anim;
        anim.start();
    }

    private void animateCardTop(final CardVisual visual, float from, float to) {
        if (visual.topAnim != null) visual.topAnim.cancel();
        ValueAnimator anim = ValueAnimator.ofFloat(from, to);
        anim.setDuration(340);
        anim.setInterpolator(new DecelerateInterpolator(2.0f));
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                visual.top = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        visual.topAnim = anim;
        anim.start();
    }

    private static String collapseWhitespace(String text) {
        if (text == null) return "";
        return text.replaceAll("\\s+", " ").trim();
    }

    private static String checklistPreview(String body) {
        if (body == null) return "";
        StringBuilder builder = new StringBuilder();
        String[] lines = body.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String item = null;
            if (line.startsWith("- [ ] ") || line.startsWith("* [ ] ")) item = "☐ " + line.substring(6);
            else if (line.startsWith("- [x] ") || line.startsWith("- [X] ") || line.startsWith("* [x] ") || line.startsWith("* [X] ")) item = "☑ " + line.substring(6);
            else if (line.equals("- [ ]") || line.equals("* [ ]")) item = "☐";
            else if (line.equals("- [x]") || line.equals("* [x]") || line.equals("- [X]") || line.equals("* [X]")) item = "☑";
            if (item == null) item = line.replaceAll("\\s+", " ");
            if (builder.length() > 0) builder.append("   ");
            builder.append(item);
        }
        return builder.toString();
    }

    private static int[] checklistCounts(String body) {
        int checked = 0;
        int total = 0;
        if (body == null) return new int[]{0, 0};
        String[] lines = body.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("- [ ]") || line.startsWith("* [ ]")) total++;
            else if (line.startsWith("- [x]") || line.startsWith("- [X]") || line.startsWith("* [x]") || line.startsWith("* [X]")) {
                total++;
                checked++;
            }
        }
        return new int[]{checked, total};
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
        computeLayout(w, h);
        measureExact(searchEdit, searchTextRect);
        measureExact(titleEdit, titleRect);
        measureExact(bodyEdit, bodyRect);
    }

    private void measureExact(View child, RectF r) {
        int w = Math.max(0, (int) r.width());
        int h = Math.max(0, (int) r.height());
        child.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        if (w != W || h != H) computeLayout(w, h);
        layoutChild(searchEdit, searchTextRect);
        layoutChild(titleEdit, titleRect);
        layoutChild(bodyEdit, bodyRect);
        updateEditorFieldTransforms();
    }

    private void layoutChild(View child, RectF r) {
        child.layout((int) r.left, (int) r.top, (int) r.right, (int) r.bottom);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        bgLinear = null;
        cardGlossShader = null;
        cardGlossWidth = -1f;
        cardFillShader = null;
        cardFillWidth = -1f;
        cardFillTheme = null;
        dockShader = null;
        dockShaderWidth = -1f;
        layoutList();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        handler.removeCallbacks(saveRunnable);
        handler.removeCallbacks(toastTimer);
        handler.removeCallbacks(focusTitleRunnable);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        return openAnimator != null && openAnimator.isRunning();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        windowVisible = visibility == View.VISIBLE;
        if (windowVisible) invalidate();
    }

    // ------------------------------------------------------------ editing UI

    private void updateEditorFieldTransforms() {
        float p = openProgress;
        boolean showEditorFields = editorOpen || p > 0.001f;
        int titleVis = showEditorFields ? View.VISIBLE : View.GONE;
        if (titleEdit.getVisibility() != titleVis) titleEdit.setVisibility(titleVis);
        if (bodyEdit.getVisibility() != titleVis) bodyEdit.setVisibility(titleVis);
        if (showEditorFields) {
            float tx = (1f - p) * W * 0.24f;
            titleEdit.setTranslationX(tx);
            bodyEdit.setTranslationX(tx);
            titleEdit.setAlpha(Math.min(1f, p));
            bodyEdit.setAlpha(Math.min(1f, p));
        } else {
            titleEdit.setTranslationX(0f);
            bodyEdit.setTranslationX(0f);
        }
        if (editorOpen || p > 0.5f) {
            if (searchEdit.getVisibility() != View.INVISIBLE) searchEdit.setVisibility(View.INVISIBLE);
        } else {
            if (searchEdit.getVisibility() != View.VISIBLE) searchEdit.setVisibility(View.VISIBLE);
            searchEdit.setTranslationX(-p * W * 0.08f);
            searchEdit.setAlpha(Math.max(0f, 1f - p));
        }
    }

    private void loadNoteIntoEditors(Note note) {
        loadingFields = true;
        titleEdit.setText(note.title);
        bodyEdit.setText(note.body);
        titleEdit.setSelection(0);
        bodyEdit.setSelection(0);
        bodyEdit.scrollTo(0, 0);
        loadingFields = false;
        applyKindToEditor(note);
        resetHistory();
        invalidate();
    }

    private void resetHistory() {
        handler.removeCallbacks(historyRunnable);
        undoStack.clear();
        redoStack.clear();
        historyNoteId = activeId;
        lastCommitted = new Snapshot(titleEdit.getText().toString(), bodyEdit.getText().toString());
    }

    private void scheduleHistorySnapshot() {
        if (restoringHistory || activeId == null) return;
        handler.removeCallbacks(historyRunnable);
        handler.postDelayed(historyRunnable, 650);
    }

    private void pushHistorySnapshotNow() {
        if (restoringHistory || activeId == null || !activeId.equals(historyNoteId)) return;
        handler.removeCallbacks(historyRunnable);
        Snapshot current = new Snapshot(titleEdit.getText().toString(), bodyEdit.getText().toString());
        if (lastCommitted == null) { lastCommitted = current; return; }
        if (!current.sameAs(lastCommitted.title, lastCommitted.body)) {
            undoStack.push(lastCommitted);
            while (undoStack.size() > 60) undoStack.removeLast();
            redoStack.clear();
            lastCommitted = current;
        }
    }

    private void undoEdit() {
        pushHistorySnapshotNow();
        if (undoStack.isEmpty()) return;
        Snapshot current = new Snapshot(titleEdit.getText().toString(), bodyEdit.getText().toString());
        Snapshot prev = undoStack.pop();
        redoStack.push(current);
        applyHistorySnapshot(prev);
    }

    private void redoEdit() {
        if (redoStack.isEmpty()) return;
        Snapshot current = new Snapshot(titleEdit.getText().toString(), bodyEdit.getText().toString());
        Snapshot next = redoStack.pop();
        undoStack.push(current);
        applyHistorySnapshot(next);
    }

    private void applyHistorySnapshot(Snapshot snapshot) {
        Note note = activeId == null ? null : store.find(activeId);
        if (note == null) return;
        restoringHistory = true;
        loadingFields = true;
        titleEdit.setText(snapshot.title);
        bodyEdit.setText(snapshot.body);
        titleEdit.setSelection(titleEdit.length());
        bodyEdit.setSelection(bodyEdit.length());
        loadingFields = false;
        restoringHistory = false;
        note.title = snapshot.title;
        note.body = snapshot.body;
        note.updatedAt = System.currentTimeMillis();
        applyKindToEditor(note);
        lastCommitted = snapshot;
        markDirty();
        invalidate();
    }

    private boolean isActiveKind(String kind) {
        Note note = activeId == null ? null : store.find(activeId);
        return note != null && kind.equals(note.kind);
    }

    private void applyCodeSpans() {
        applyingCodeSpans = true;
        try {
            CodeHighlighter.apply(bodyEdit.getText(), ACCENT);
        } finally {
            applyingCodeSpans = false;
        }
    }

    private void applyKindToEditor(Note note) {
        String kind = note == null || note.kind == null ? "text" : note.kind;
        if ("code".equals(kind)) {
            bodyEdit.setTypeface(Typeface.MONOSPACE);
            bodyEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            bodyEdit.setLineSpacing(0f, 1.18f);
            applyCodeSpans();
        } else {
            bodyEdit.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            bodyEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, "checklist".equals(kind) ? 16f : 17f);
            bodyEdit.setLineSpacing(0f, "checklist".equals(kind) ? 1.45f : 1.32f);
            applyingCodeSpans = true;
            try {
                CodeHighlighter.clear(bodyEdit.getText());
            } finally {
                applyingCodeSpans = false;
            }
        }
    }

    private void cycleKind() {
        if (activeId == null) return;
        Note note = store.find(activeId);
        if (note == null) return;
        String kind = note.kind == null ? "text" : note.kind;
        if ("text".equals(kind)) note.kind = "code";
        else if ("code".equals(kind)) note.kind = "checklist";
        else note.kind = "text";
        note.updatedAt = System.currentTimeMillis();
        applyKindToEditor(note);
        markDirty();
        invalidate();
    }

    private static String readFileText(File file) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(file);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    private void showListMore() {
        if (!(getContext() instanceof Activity)) return;
        final Activity activity = (Activity) getContext();
        List<ActionSheet.Action> actions = new ArrayList<>();
        actions.add(new ActionSheet.Action(1, gridMode ? "☰" : "▦",
                gridMode ? "List view" : "Grid view",
                gridMode ? "Switch back to full-width note cards" : "Two-column dense grid for scanning", false, true));
        actions.add(new ActionSheet.Action(2, "↕", "Sort by last edited", "Newest edits first", "edited".equals(sortMode), true));
        actions.add(new ActionSheet.Action(3, "◷", "Sort by date created", "Newest notes first", "created".equals(sortMode), true));
        actions.add(new ActionSheet.Action(4, "Aa", "Sort by title", "Alphabetical A → Z", "title".equals(sortMode), true));
        actions.add(new ActionSheet.Action(5, "◷", "Today's daily note", "Open or create a daily log for today", false, true));
        actions.add(new ActionSheet.Action(6, "▣", "Archive", store.archivedNotes().size() + " archived notes", false, true));
        actions.add(new ActionSheet.Action(7, "♻", "Recycle Bin", store.trashedNotes().size()
                + " in trash · auto-purge after 30 days", false, true));
        actions.add(new ActionSheet.Action(8, "↧", "Share JSON backup", "Export all notes through the Android share sheet", false, true));
        ActionSheet.show(activity, "Notes", "View, sort, library and backup", actions,
                new ActionSheet.Callback() {
                    @Override public void onAction(int id) {
                        switch (id) {
                            case 1:
                                gridMode = !gridMode;
                                prefs.edit().putString("view_mode", gridMode ? "grid" : "list").apply();
                                visuals.clear();
                                seenIds.clear();
                                layoutList();
                                invalidate();
                                Toast.makeText(activity, gridMode ? "Grid view" : "List view", Toast.LENGTH_SHORT).show();
                                break;
                            case 2: setSortMode("edited"); break;
                            case 3: setSortMode("created"); break;
                            case 4: setSortMode("title"); break;
                            case 5: openDailyNote(); break;
                            case 6: openLibrary(LibraryActivity.MODE_ARCHIVE); break;
                            case 7: openLibrary(LibraryActivity.MODE_TRASH); break;
                            case 8: shareBackup(); break;
                        }
                    }
                });
    }

    private void setSortMode(String mode) {
        sortMode = mode;
        prefs.edit().putString("sort_mode", mode).apply();
        store.setSortMode(mode);
        store.sortNotes();
        layoutList();
        invalidate();
        Toast.makeText(getContext(), "Sorted by " + ("edited".equals(mode) ? "last edited" : mode), Toast.LENGTH_SHORT).show();
    }

    private void openLibrary(String mode) {
        hideKeyboard();
        Intent intent = new Intent(getContext(), LibraryActivity.class);
        intent.putExtra(LibraryActivity.EXTRA_MODE, mode);
        getContext().startActivity(intent);
    }

    private void openDailyNote() {
        String title = "Daily log · " + new SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(new Date());
        for (Note note : store.visible("")) {
            if (title.equals(note.title) && note.trashedAt == 0) {
                openNoteFromList(note);
                return;
            }
        }
        if (!query.isEmpty() || searchEdit.length() > 0) clearSearch(false);
        Note note = store.createNote();
        note.title = title;
        note.body = "## Done\n- \n\n## In progress\n- \n\n## Blockers\n- \n\n## Tomorrow\n- [ ] \n- [ ] \n";
        note.tint = "green";
        note.kind = "text";
        note.updatedAt = System.currentTimeMillis();
        store.saveNow();
        openEditor(note);
    }

    private void shareBackup() {
        try {
            store.saveNow();
            File f = new File(getContext().getFilesDir(), "notes.json");
            String json = readFileText(f);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "Folio notes backup");
            send.putExtra(Intent.EXTRA_TEXT, json);
            getContext().startActivity(Intent.createChooser(send, "Share backup"));
        } catch (Exception e) {
            Toast.makeText(getContext(), "Couldn't export backup", Toast.LENGTH_SHORT).show();
        }
    }

    private void showEditorMore() {
        if (activeId == null || !(getContext() instanceof Activity)) return;
        final Note note = store.find(activeId);
        if (note == null) return;
        final Activity activity = (Activity) getContext();
        pushHistorySnapshotNow();
        List<ActionSheet.Action> actions = new ArrayList<>();
        actions.add(new ActionSheet.Action(101, "⧉", "Duplicate note", "Create a reusable copy of this note", false, true));
        actions.add(new ActionSheet.Action(102, "▣", "Archive note", "Hide from main feed without deleting", false, true));
        actions.add(new ActionSheet.Action(103, "♻", "Move to Recycle Bin", "Restorable for 30 days", false, true));
        actions.add(new ActionSheet.Action(104, "↶", "Undo edit", "Revert the last text change", false, !undoStack.isEmpty()));
        actions.add(new ActionSheet.Action(105, "↷", "Redo edit", "Restore a reverted change", false, !redoStack.isEmpty()));
        actions.add(new ActionSheet.Action(106, "MD", "Preview Markdown", "See headings, code, lists and links rendered", false, true));
        actions.add(new ActionSheet.Action(107, "↗", "Share note", "Send via messaging, email or other apps", false, true));
        actions.add(new ActionSheet.Action(108, "⧉", "Copy Markdown", "Copy the note body to the clipboard", false, true));
        actions.add(new ActionSheet.Action(109, "◎", zenMode ? "Exit focus mode" : "Focus mode",
                "Hide tools and leave only your writing", zenMode, true));
        ActionSheet.show(activity, "Note actions", noteTitleOrUntitled(note), actions,
                new ActionSheet.Callback() {
                    @Override public void onAction(int id) {
                        switch (id) {
                            case 101: duplicateActive(); break;
                            case 102: archiveActive(); break;
                            case 103: deleteActive(); break;
                            case 104: undoEdit(); break;
                            case 105: redoEdit(); break;
                            case 106: previewMarkdown(note); break;
                            case 107: shareNote(note); break;
                            case 108: {
                                ClipboardManager clipboard = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                                clipboard.setPrimaryClip(ClipData.newPlainText(noteTitleOrUntitled(note), note.body == null ? "" : note.body));
                                Toast.makeText(activity, "Markdown copied", Toast.LENGTH_SHORT).show();
                                break;
                            }
                            case 109:
                                zenMode = !zenMode;
                                requestLayout();
                                invalidate();
                                Toast.makeText(activity, zenMode ? "Focus mode on" : "Focus mode off", Toast.LENGTH_SHORT).show();
                                break;
                        }
                    }
                });
    }

    private String noteTitleOrUntitled(Note note) {
        if (note == null || note.title == null || note.title.trim().isEmpty()) return "Untitled";
        return note.title.trim();
    }

    private void duplicateActive() {
        if (activeId == null) return;
        Note source = store.find(activeId);
        if (source == null) return;
        flushSave();
        Note copy = store.duplicate(source);
        store.saveNow();
        openEditor(copy);
        Toast.makeText(getContext(), "Note duplicated", Toast.LENGTH_SHORT).show();
    }

    private void archiveActive() {
        if (activeId == null) return;
        Note note = store.find(activeId);
        if (note == null) return;
        flushSave();
        note.archived = true;
        note.updatedAt = System.currentTimeMillis();
        store.sortNotes();
        store.saveNow();
        closeEditor();
        Toast.makeText(getContext(), "Archived", Toast.LENGTH_SHORT).show();
    }

    private void previewMarkdown(Note note) {
        flushSave();
        hideKeyboard();
        Intent intent = new Intent(getContext(), MarkdownPreviewActivity.class);
        intent.putExtra(MarkdownPreviewActivity.EXTRA_TITLE, noteTitleOrUntitled(note));
        intent.putExtra(MarkdownPreviewActivity.EXTRA_BODY, note.body == null ? "" : note.body);
        getContext().startActivity(intent);
    }

    private void shareNote(Note note) {
        flushSave();
        hideKeyboard();
        String title = noteTitleOrUntitled(note);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, title);
        send.putExtra(Intent.EXTRA_TEXT, title + "\n\n" + (note.body == null ? "" : note.body));
        getContext().startActivity(Intent.createChooser(send, "Share note"));
    }

    private void showTemplatePicker() {
        if (!(getContext() instanceof Activity)) return;
        hideKeyboard();
        if (searchEdit.hasFocus()) searchEdit.clearFocus();
        TemplatePicker.show((Activity) getContext(), new TemplatePicker.Callback() {
            @Override public void onPick(TemplatePicker.Template template) {
                createFromTemplate(template);
            }
        });
    }

    private void createFromTemplate(TemplatePicker.Template template) {
        if (openAnimator != null && openAnimator.isRunning()) return;
        if (!query.isEmpty() || searchEdit.length() > 0) clearSearch(false);
        Note note = store.createNote();
        note.title = template.title;
        note.body = template.body;
        note.tint = template.tint;
        note.kind = template.kind;
        note.updatedAt = System.currentTimeMillis();
        store.saveNow();
        openEditor(note);
        if (template.title.isEmpty() && template.body.isEmpty()) {
            handler.postDelayed(focusTitleRunnable, 320);
        }
    }

    private void clearActiveEditors() {
        loadingFields = true;
        titleEdit.setText("");
        bodyEdit.setText("");
        titleEdit.setSelection(0);
        bodyEdit.setSelection(0);
        loadingFields = false;
        titleEdit.clearFocus();
        bodyEdit.clearFocus();
        titleEdit.setVisibility(View.GONE);
        bodyEdit.setVisibility(View.GONE);
        handler.removeCallbacks(historyRunnable);
        undoStack.clear();
        redoStack.clear();
        lastCommitted = null;
        historyNoteId = null;
    }

    private void openEditor(Note note) {
        handler.removeCallbacks(focusTitleRunnable);
        if (openAnimator != null) openAnimator.cancel();
        activeId = note.id;
        editorOpen = true;
        isDirty = false;
        savedPulse = 0f;
        if (tintAnimator != null) tintAnimator.cancel();
        editorTintKey = note.tint;
        prevTintKey = note.tint;
        tintMix = 1f;
        loadNoteIntoEditors(note);
        final float from = openProgress;
        openAnimator = ValueAnimator.ofFloat(from, 1f);
        openAnimator.setDuration(380);
        openAnimator.setInterpolator(new DecelerateInterpolator(2.2f));
        openAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                openProgress = (float) a.getAnimatedValue();
                updateEditorFieldTransforms();
                invalidate();
            }
        });
        openAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (editorOpen && openProgress > 0.99f) {
                    openProgress = 1f;
                    updateEditorFieldTransforms();
                }
                invalidate();
            }
        });
        updateEditorFieldTransforms();
        openAnimator.start();
        invalidate();
    }

    private void closeEditor() {
        if (!editorOpen) return;
        flushSave();
        handler.removeCallbacks(focusTitleRunnable);
        hideKeyboard();
        titleEdit.clearFocus();
        bodyEdit.clearFocus();
        editorOpen = false;
        if (openAnimator != null) openAnimator.cancel();
        final float from = openProgress;
        openAnimator = ValueAnimator.ofFloat(from, 0f);
        openAnimator.setDuration(320);
        openAnimator.setInterpolator(new DecelerateInterpolator(2.0f));
        openAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                openProgress = (float) a.getAnimatedValue();
                updateEditorFieldTransforms();
                invalidate();
            }
        });
        openAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (!editorOpen && openProgress < 0.01f) {
                    openProgress = 0f;
                    clearActiveEditors();
                    activeId = null;
                    updateEditorFieldTransforms();
                    layoutList();
                }
                invalidate();
            }
        });
        updateEditorFieldTransforms();
        openAnimator.start();
        invalidate();
    }

    public boolean handleBack() {
        if (openAnimator != null && openAnimator.isRunning()) return true;
        if (toastActive) {
            deletedValid = false;
            deletedNote = null;
            dismissToast();
            return true;
        }
        if (editorOpen) {
            closeEditor();
            return true;
        }
        if (openProgress > 0.01f) return true;
        if (searchEdit.hasFocus()) {
            searchEdit.clearFocus();
            hideKeyboard();
            return true;
        }
        if (!query.isEmpty()) {
            clearSearch(false);
            return true;
        }
        return false;
    }

    private void newNote() {
        if (openAnimator != null && openAnimator.isRunning()) return;
        if (toastActive) {
            deletedValid = false;
            deletedNote = null;
            dismissToast();
        }
        searchEdit.clearFocus();
        hideKeyboard();
        if (!query.isEmpty() || searchEdit.length() > 0) clearSearch(false);
        Note note = store.createNote();
        store.saveNow();
        openEditor(note);
        handler.postDelayed(focusTitleRunnable, 320);
    }

    private void openNoteFromList(Note note) {
        if (openAnimator != null && openAnimator.isRunning()) return;
        if (toastActive) {
            deletedValid = false;
            deletedNote = null;
            dismissToast();
        }
        searchEdit.clearFocus();
        hideKeyboard();
        openEditor(note);
    }

    private void clearSearch(boolean focusSearch) {
        syncingSearch = true;
        searchEdit.setText("");
        syncingSearch = false;
        query = "";
        scrollY = 0f;
        scroller.abortAnimation();
        layoutList();
        if (focusSearch) {
            searchEdit.requestFocus();
            showKeyboard(searchEdit);
        } else {
            searchEdit.clearFocus();
        }
        invalidate();
    }

    private void onTitleEdited(String value) {
        if (activeId == null) return;
        Note note = store.find(activeId);
        if (note == null) return;
        if (!value.equals(note.title)) {
            note.title = value;
            note.updatedAt = System.currentTimeMillis();
            markDirty();
            scheduleHistorySnapshot();
        }
    }

    private void onBodyEdited(String value) {
        if (activeId == null) return;
        Note note = store.find(activeId);
        if (note == null) return;
        if (!value.equals(note.body)) {
            note.body = value;
            note.updatedAt = System.currentTimeMillis();
            markDirty();
            scheduleHistorySnapshot();
        }
    }

    private void markDirty() {
        isDirty = true;
        handler.removeCallbacks(saveRunnable);
        handler.postDelayed(saveRunnable, 450);
        invalidate();
    }

    private void saveActive() {
        handler.removeCallbacks(saveRunnable);
        if (!isDirty) return;
        boolean ok = store.saveNow();
        if (ok) {
            isDirty = false;
            animateSavedPulse();
        } else {
            isDirty = true;
        }
        invalidate();
    }

    private void flushSave() {
        if (isDirty) {
            saveActive();
        }
    }

    public void saveNow() {
        handler.removeCallbacks(saveRunnable);
        if (isDirty) {
            saveActive();
        } else {
            store.saveNow();
        }
    }

    /** Reload after another screen (browser, agent) edited notes; refreshes the open editor too. */
    public void refreshFromStore() {
        store.reload();
        if (editorOpen && activeId != null) {
            Note refreshed = store.find(activeId);
            if (refreshed != null) {
                loadNoteIntoEditors(refreshed);
            } else {
                closeEditor();
            }
        }
        if (activeId == null) layoutList();
        invalidate();
    }

    /** Re-reads the selected palette and rebuilds every cached shader. */
    public void refreshTheme() {
        Glass.applyTheme(getContext());
        ACCENT = Glass.ACCENT;
        ACCENT_FG = Glass.ACCENT_FG;
        bgLinear = null;
        glowAccentShader = null;
        glowPurpleShader = null;
        glowBlueShader = null;
        composeShader = null;
        cardGlossShader = null;
        cardGlossWidth = -1f;
        cardFillShader = null;
        cardFillWidth = -1f;
        cardFillTheme = null;
        dockShader = null;
        dockShaderWidth = -1f;
        tintGlowShaders.clear();
        int highlight = withAlpha(ACCENT, 0.38f);
        searchEdit.setHighlightColor(highlight);
        titleEdit.setHighlightColor(highlight);
        bodyEdit.setHighlightColor(highlight);
        if (editorOpen && activeId != null) {
            Note active = store.find(activeId);
            if (active != null) applyKindToEditor(active);
        }
        invalidate();
    }

    private void openScreen(Class<?> screen) {
        hideKeyboard();
        if (searchEdit.hasFocus()) searchEdit.clearFocus();
        getContext().startActivity(new Intent(getContext(), screen));
    }

    private void launchAgent(String noteId) {
        hideKeyboard();
        if (noteId != null) flushSave();
        Intent intent = new Intent(getContext(), AgentActivity.class);
        if (noteId != null) intent.putExtra(AgentActivity.EXTRA_NOTE_ID, noteId);
        getContext().startActivity(intent);
    }

    private void animateSavedPulse() {
        if (savedAnimator != null) savedAnimator.cancel();
        savedPulse = 0f;
        savedAnimator = ValueAnimator.ofFloat(0f, 1f);
        savedAnimator.setDuration(560);
        savedAnimator.setInterpolator(new LinearInterpolator());
        savedAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                savedPulse = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        savedAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                savedPulse = 0f;
                invalidate();
            }
        });
        savedAnimator.start();
    }

    private void togglePin() {
        if (activeId == null) return;
        Note note = store.find(activeId);
        if (note == null) return;
        note.pinned = !note.pinned;
        store.saveNow();
        if (store.getError() == null) animateSavedPulse();
        invalidate();
    }

    private void setTint(int index) {
        if (activeId == null || index < 0 || index >= TINT_KEYS.length) return;
        String key = TINT_KEYS[index];
        Note note = store.find(activeId);
        if (note == null || key.equals(note.tint)) return;
        prevTintKey = editorTintKey;
        editorTintKey = key;
        note.tint = key;
        if (tintAnimator != null) tintAnimator.cancel();
        tintMix = 0f;
        tintAnimator = ValueAnimator.ofFloat(0f, 1f);
        tintAnimator.setDuration(320);
        tintAnimator.setInterpolator(new DecelerateInterpolator());
        tintAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                tintMix = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        tintAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                tintMix = 1f;
                invalidate();
            }
        });
        tintAnimator.start();
        markDirty();
    }

    private void deleteActive() {
        if (activeId == null) return;
        Note note = store.find(activeId);
        if (note == null) return;
        deletedNote = note.copy();
        deletedValid = true;
        note.trashedAt = System.currentTimeMillis();
        note.updatedAt = note.trashedAt;
        store.sortNotes();
        store.saveNow();
        closeEditor();
        String title = deletedNote.title.trim();
        showToast(title.isEmpty() ? "Untitled" : title);
    }

    private void undoDelete() {
        if (!deletedValid || deletedNote == null) return;
        Note note = store.find(deletedNote.id);
        if (note != null) {
            note.trashedAt = 0;
            note.archived = false;
            note.updatedAt = System.currentTimeMillis();
            store.sortNotes();
        } else {
            store.restore(deletedNote);
        }
        store.saveNow();
        deletedValid = false;
        deletedNote = null;
        layoutList();
        animateSavedPulse();
        dismissToast();
        invalidate();
    }

    private void showToast(String title) {
        toastTitle = title;
        toastActive = true;
        toastProgress = 1f;
        handler.removeCallbacks(toastTimer);
        handler.postDelayed(toastTimer, 5000);
        if (toastAnimator != null) toastAnimator.cancel();
        if (progressAnimator != null) progressAnimator.cancel();
        toastAnimator = ValueAnimator.ofFloat(toastSlide, 1f);
        toastAnimator.setDuration(380);
        toastAnimator.setInterpolator(new OvershootInterpolator(1.25f));
        toastAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                toastSlide = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        toastAnimator.start();
        progressAnimator = ValueAnimator.ofFloat(1f, 0f);
        progressAnimator.setDuration(5000);
        progressAnimator.setInterpolator(new LinearInterpolator());
        progressAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                toastProgress = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        progressAnimator.start();
        invalidate();
    }

    private void dismissToast() {
        handler.removeCallbacks(toastTimer);
        if (progressAnimator != null) {
            progressAnimator.cancel();
            progressAnimator = null;
        }
        if (toastAnimator != null) toastAnimator.cancel();
        final float from = toastSlide;
        toastAnimator = ValueAnimator.ofFloat(from, 0f);
        toastAnimator.setDuration(220);
        toastAnimator.setInterpolator(new DecelerateInterpolator());
        toastAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                toastSlide = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        toastAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                toastSlide = 0f;
                toastActive = false;
                toastRect.setEmpty();
                toastUndoRect.setEmpty();
                invalidate();
            }
        });
        toastAnimator.start();
        invalidate();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    private void showKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
    }

    // --------------------------------------------------------------- presses

    private float pressValue(String key) {
        Float value = pressMap.get(key);
        return value == null ? 0f : value;
    }

    private void setPressed(final String key, boolean down) {
        float from = pressValue(key);
        float to = down ? 1f : 0f;
        ValueAnimator old = pressAnims.get(key);
        if (old != null) old.cancel();
        ValueAnimator anim = ValueAnimator.ofFloat(from, to);
        anim.setDuration(down ? 90 : 280);
        anim.setInterpolator(down ? new DecelerateInterpolator() : new OvershootInterpolator(1.8f));
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                pressMap.put(key, (float) a.getAnimatedValue());
                invalidate();
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (pressAnims.get(key) == a) {
                    pressAnims.remove(key);
                    if (!pressMap.containsKey(key) || pressValue(key) < 0.001f) pressMap.remove(key);
                    invalidate();
                }
            }
        });
        pressAnims.put(key, anim);
        anim.start();
    }

    // --------------------------------------------------------------- drawing

    private void initBackgroundShaders() {
        if (bgLinear == null) {
            bgLinear = new LinearGradient(0, 0, 0, H,
                    new int[]{Glass.BG_TOP, Glass.BG_MID, Glass.BG_BOTTOM},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        }
        if (glowAccentShader == null) glowAccentShader = makeGlowShader(Glass.GLOW1, dp(430));
        if (glowPurpleShader == null) glowPurpleShader = makeGlowShader(Glass.GLOW2, dp(430));
        if (glowBlueShader == null) glowBlueShader = makeGlowShader(Glass.GLOW3, dp(430));
        if (composeShader == null) {
            composeShader = new LinearGradient(0, 0, dp(44), dp(44),
                    new int[]{Glass.blend(ACCENT, 0xFFFFFFFF, 0.16f), Glass.blend(ACCENT, 0xFF000000, 0.08f)},
                    null, Shader.TileMode.CLAMP);
        }
    }

    private Shader makeGlowShader(int color, float radius) {
        int c0 = withAlpha(color, 1f);
        int c1 = withAlpha(color, 0.55f);
        int c2 = withAlpha(color, 0.16f);
        int c3 = withAlpha(color, 0f);
        return new RadialGradient(radius, radius, radius, new int[]{c0, c1, c2, c3},
                new float[]{0f, 0.42f, 0.75f, 1f}, Shader.TileMode.CLAMP);
    }

    private Shader tintGlowShader(String key) {
        Shader shader = tintGlowShaders.get(key);
        if (shader == null) {
            shader = makeGlowShader(colorForTint(key), dp(380));
            tintGlowShaders.put(key, shader);
        }
        return shader;
    }

    private void drawShaderCircle(Canvas c, Shader shader, float cx, float cy, float radius, float alpha) {
        if (shader == null || alpha <= 0.001f) return;
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setShader(shader);
        glowPaint.setAlpha((int) (255 * Math.max(0f, Math.min(1f, alpha))));
        c.save();
        c.translate(cx - radius, cy - radius);
        c.drawCircle(radius, radius, radius, glowPaint);
        c.restore();
        glowPaint.setShader(null);
        glowPaint.setAlpha(255);
    }

    private void drawAmbientBackground(Canvas c, float t) {
        initBackgroundShaders();
        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setShader(bgLinear);
        c.drawRect(0, 0, W, H, bgPaint);
        bgPaint.setShader(null);
        float r = dp(430);
        float ax = dp(80) + (float) Math.sin(t * 0.11f) * dp(34) + (float) Math.sin(t * 0.037f) * dp(16);
        float ay = dp(100) + (float) Math.cos(t * 0.09f) * dp(26);
        drawShaderCircle(c, glowAccentShader, ax, ay, r, 0.25f);
        float px = W - dp(60) + (float) Math.cos(t * 0.08f) * dp(30);
        float py = H - dp(70) + (float) Math.sin(t * 0.07f) * dp(24);
        drawShaderCircle(c, glowPurpleShader, px, py, r, 0.17f);
        float bx = W * 0.56f + (float) Math.sin(t * 0.06f) * dp(26);
        float by = dp(40) + (float) Math.cos(t * 0.05f) * dp(20);
        drawShaderCircle(c, glowBlueShader, bx, by, r, 0.10f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (W <= 0 || H <= 0) return;
        long now = SystemClock.uptimeMillis();
        float t = now / 1000f;
        drawAmbientBackground(canvas, t);
        if (openProgress < 0.999f) drawListLayer(canvas, t, openProgress);
        if (openProgress > 0.001f) drawEditorLayer(canvas, t, openProgress);
        drawErrorBanner(canvas);
        drawToast(canvas);
        if (attached && windowVisible) postInvalidateDelayed(33);
    }

    private void drawListLayer(Canvas c, float t, float open) {
        if (open <= 0.001f) {
            drawListContent(c, t);
            return;
        }
        int alpha = (int) (255 * Math.max(0f, Math.min(1f, 1f - 0.55f * open)));
        c.saveLayerAlpha(0, 0, W, H, alpha);
        c.save();
        float s = 1f - 0.035f * open;
        c.scale(s, s, W / 2f, H / 2f);
        c.translate(-W * 0.07f * open, 0f);
        drawListContent(c, t);
        c.restore();
        c.restore();
    }

    private void drawEditorLayer(Canvas c, float t, float open) {
        if (open >= 0.999f) {
            drawEditorContent(c, t);
            return;
        }
        int alpha = (int) (255 * Math.max(0f, Math.min(1f, open)));
        c.saveLayerAlpha(0, 0, W, H, alpha);
        c.save();
        c.translate(W * 0.24f * (1f - open), 0f);
        drawEditorContent(c, t);
        c.restore();
        c.restore();
    }

    private void drawListContent(Canvas c, float t) {
        drawHeader(c);
        drawSearchBox(c);
        drawCountLabel(c);
        if (cards.isEmpty()) {
            drawEmptyState(c, t);
        } else {
            c.save();
            c.clipRect(0, listTop, W, listBottom + dp(2));
            c.translate(0, listTop - scrollY);
            for (CardLayout cl : cards) drawCard(c, cl);
            c.restore();
        }
        drawDock(c, t);
    }

    private void drawDock(Canvas c, float t) {
        float radius = dp(28);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF000000, 0.38f));
        c.drawRoundRect(dockRect.left + dp(1), dockRect.top + dp(6), dockRect.right - dp(1),
                dockRect.bottom + dp(6), radius, radius, paint);
        float dockW = dockRect.width();
        if (dockShader == null || Math.abs(dockShaderWidth - dockW) > 0.5f) {
            dockShaderWidth = dockW;
            dockShader = new LinearGradient(0, 0, 0, dockRect.height(),
                    new int[]{withAlpha(0xFFFFFFFF, 0.115f), withAlpha(0xFFFFFFFF, 0.038f)},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        }
        c.save();
        c.translate(dockRect.left, dockRect.top);
        paint.setShader(dockShader);
        c.drawRoundRect(0, 0, dockW, dockRect.height(), radius, radius, paint);
        paint.setShader(null);
        c.restore();
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(0xFFFFFFFF, 0.14f));
        c.drawRoundRect(dockRect, radius, radius, stroke);
        // Top edge specular hairline.
        stroke.setColor(withAlpha(0xFFFFFFFF, 0.20f));
        c.drawLine(dockRect.left + dp(26), dockRect.top + dp(1), dockRect.right - dp(26),
                dockRect.top + dp(1), stroke);

        drawDockItem(c, dockVaultRect, "vault", "Keys", pressValue("dock_vault"), false, t);
        drawDockItem(c, dockAgentRect, "agent", "Agent", pressValue("dock_agent"), true, t);
        drawDockItem(c, dockWebRect, "web", "Web", pressValue("dock_web"), false, t);
        drawDockItem(c, dockThemesRect, "themes", "Themes", pressValue("dock_themes"), false, t);
        drawDockItem(c, dockUpdateRect, "update", "Updates", pressValue("dock_update"), false, t);
    }

    private void drawDockItem(Canvas c, RectF rect, String key, String label, float press, boolean accent, float t) {
        float cx = rect.centerX();
        float contentCy = rect.top + dp(31);
        float scale = 1f - 0.12f * press;
        c.save();
        c.scale(scale, scale, cx, contentCy);
        int iconColor = accent ? ACCENT : 0xFFD2D2E0;
        paint.setStyle(Paint.Style.FILL);
        if (press > 0.001f) {
            paint.setColor(withAlpha(accent ? ACCENT : 0xFFFFFFFF, 0.10f * press));
            c.drawCircle(cx, rect.top + dp(23), dp(19), paint);
        }
        float iconCy = rect.top + dp(23);
        float sz = dp(19);
        if ("vault".equals(key)) drawKeyIcon(c, cx, iconCy, sz, iconColor, dp(1.7f));
        else if ("agent".equals(key)) {
            float pulse = 0.8f + 0.2f * (float) Math.sin(t * 1.6f);
            drawSparkles(c, cx, iconCy, dp(8.5f), iconColor, pulse);
        } else if ("web".equals(key)) drawGlobeIcon(c, cx, iconCy, sz, iconColor, dp(1.7f));
        else if ("themes".equals(key)) drawPaletteIcon(c, cx, iconCy, sz, iconColor, dp(1.7f));
        else drawDownloadIcon(c, cx, iconCy, sz, iconColor, dp(1.7f));
        configText(10f, mediumType, accent ? ACCENT : 0xFFA2A2B6, 0.02f);
        drawTextCenteredX(c, label, cx, rect.top + dp(49));
        c.restore();
    }

    private void drawHeader(Canvas c) {
        float cy = headerTop + headerH / 2f;
        configText(34f, bold, TEXT_PRIMARY, -0.02f);
        float titleW = textPaint.measureText("Folio");
        textPaint.setShader(new LinearGradient(dp(22), 0, dp(22) + titleW, 0,
                new int[]{TEXT_PRIMARY, Glass.blend(TEXT_PRIMARY, ACCENT, 0.58f)},
                null, Shader.TileMode.CLAMP));
        drawTextCenteredY(c, "Folio", dp(22), cy);
        textPaint.setShader(null);
        String dateText = new SimpleDateFormat("EEE · MMM d", Locale.getDefault())
                .format(new Date()).toUpperCase(Locale.getDefault());
        configText(10f, mediumType, withAlpha(0xFFFFFFFF, 0.42f), 0.09f);
        drawTextCenteredY(c, dateText, dp(22) + titleW + dp(12), cy + dp(7));

        // More button (view, sort, library, backup).
        float mcx = moreRect.centerX();
        float mcy = moreRect.centerY();
        float mpress = pressValue("more");
        c.save();
        c.scale(1f - 0.12f * mpress, 1f - 0.12f * mpress, mcx, mcy);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFFFFFFF, 0.06f + 0.05f * mpress));
        c.drawCircle(mcx, mcy, dp(19f), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(0xFFFFFFFF, 0.12f));
        c.drawCircle(mcx, mcy, dp(18.5f), stroke);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFFFFFFF, 0.85f));
        c.drawCircle(mcx - dp(6), mcy, dp(1.8f), paint);
        c.drawCircle(mcx, mcy, dp(1.8f), paint);
        c.drawCircle(mcx + dp(6), mcy, dp(1.8f), paint);
        c.restore();

        // Template shelf button — glass circle with sparkle mark.
        float tcx = templateRect.centerX();
        float tcy = templateRect.centerY();
        float tpress = pressValue("templates");
        float tscale = 1f - 0.12f * tpress;
        c.save();
        c.scale(tscale, tscale, tcx, tcy);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFFFFFFF, 0.06f + 0.05f * tpress));
        c.drawCircle(tcx, tcy, dp(19f), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(ACCENT, 0.28f + 0.25f * tpress));
        c.drawCircle(tcx, tcy, dp(18.5f), stroke);
        drawSparkles(c, tcx, tcy, dp(8.2f), ACCENT, 0.95f);
        c.restore();

        float cx = composeRect.centerX();
        float cyb = composeRect.centerY();
        float press = pressValue("compose");
        float scale = 1f - 0.10f * press;
        c.save();
        c.scale(scale, scale, cx, cyb);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(ACCENT, 0.16f + 0.10f * press));
        c.drawCircle(cx, cyb, dp(30), paint);
        paint.setColor(withAlpha(0xFF000000, 0.35f));
        c.drawCircle(cx, cyb + dp(2.5f), dp(22), paint);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setShader(composeShader);
        c.save();
        c.translate(cx - dp(22), cyb - dp(22));
        c.drawCircle(dp(22), dp(22), dp(22), fillPaint);
        c.restore();
        fillPaint.setShader(null);
        drawPlus(c, cx, cyb, dp(16), ACCENT_FG, dp(2.2f));
        c.restore();
    }

    private void drawSearchBox(Canvas c) {
        float r = dp(14);
        if (searchFocused) {
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(4));
            stroke.setColor(withAlpha(ACCENT, 0.14f));
            c.drawRoundRect(searchRect.left - dp(2), searchRect.top - dp(2),
                    searchRect.right + dp(2), searchRect.bottom + dp(2), r + dp(3), r + dp(3), stroke);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFFFFFFF, searchFocused ? 0.075f : 0.055f));
        c.drawRoundRect(searchRect, r, r, paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(searchFocused ? withAlpha(ACCENT, 0.8f) : withAlpha(0xFFFFFFFF, 0.09f));
        c.drawRoundRect(searchRect, r, r, stroke);

        float ix = searchRect.left + dp(21);
        float iy = searchRect.centerY();
        int iconColor = searchFocused ? ACCENT : 0xFF858597;
        drawSearchIcon(c, ix, iy, dp(6.5f), iconColor, dp(1.9f));

        if (!query.isEmpty()) {
            float bx = searchRect.right - dp(22);
            float by = searchRect.centerY();
            float press = pressValue("clear");
            float scale = 1f - 0.15f * press;
            c.save();
            c.scale(scale, scale, bx, by);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(0xFFFFFFFF, 0.10f + 0.08f * press));
            c.drawCircle(bx, by, dp(10.5f), paint);
            drawX(c, bx, by, dp(8), 0xFFC4C4D2, dp(1.7f));
            c.restore();
        }
    }

    private void drawCountLabel(Canvas c) {
        int count = cards.size();
        String label;
        if (!query.trim().isEmpty()) {
            label = count == 1 ? "1 RESULT" : count + " RESULTS";
        } else {
            label = count == 1 ? "1 NOTE" : count + " NOTES";
        }
        label = label.toUpperCase(Locale.getDefault());
        configText(11f, mediumType, 0xFF7C7C90, 0.09f);
        drawTextCenteredY(c, label, dp(24), searchRect.bottom + dp(22));
        String sortLabel = "edited".equals(sortMode) ? "EDITED" : ("created".equals(sortMode) ? "CREATED" : "TITLE");
        String info = (gridMode ? "GRID" : "LIST") + "  ·  " + sortLabel;
        configText(9.5f, mediumType, withAlpha(0xFFFFFFFF, 0.34f), 0.10f);
        float infoW = textPaint.measureText(info);
        drawTextCenteredY(c, info, W - dp(24) - infoW, searchRect.bottom + dp(22));
    }

    private void drawCard(Canvas c, CardLayout cl) {
        CardVisual v = cl.visual;
        if (v == null) return;
        float appear = Math.max(0f, Math.min(1f, v.appear));
        if (appear <= 0.001f) return;
        float press = pressValue(cl.note.id);
        boolean compact = cl.width < W - dp(70);
        float x = cl.left;
        float w = cl.width;
        float y = v.top + (1f - appear) * dp(16);
        float h = v.height;
        float radius = compact ? dp(22) : dp(24);
        c.save();
        boolean layered = appear < 0.999f;
        if (layered) {
            c.saveLayerAlpha(-dp(20), y - dp(20), W + dp(20), y + h + dp(30), (int) (255 * appear));
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF000000, 0.34f));
        c.drawRoundRect(x + dp(1), y + dp(5), x + w - dp(1), y + h + dp(5), radius, radius, paint);
        if (cardFillShader == null || Math.abs(cardFillWidth - w) > 0.5f || !Glass.THEME_ID.equals(cardFillTheme)) {
            cardFillWidth = w;
            cardFillTheme = Glass.THEME_ID;
            cardFillShader = new LinearGradient(0, 0, dp(26), dp(190),
                    new int[]{
                            Glass.blend(withAlpha(0xFFFFFFFF, 0.10f), withAlpha(ACCENT, 0.12f), 0.5f),
                            Glass.blend(withAlpha(0xFFFFFFFF, 0.032f), withAlpha(ACCENT, 0.05f), 0.5f)},
                    null, Shader.TileMode.CLAMP);
        }
        c.save();
        c.translate(x, y);
        paint.setShader(cardFillShader);
        c.drawRoundRect(0, 0, w, h, radius, radius, paint);
        paint.setShader(null);
        c.restore();
        if (press > 0.001f) {
            paint.setColor(withAlpha(0xFFFFFFFF, 0.045f * press));
            c.drawRoundRect(x, y, x + w, y + h, radius, radius, paint);
        }
        // Frosted diagonal sheen clipped inside the glass card.
        c.save();
        path.reset();
        path.addRoundRect(new RectF(x, y, x + w, y + h), radius, radius, Path.Direction.CW);
        c.clipPath(path);
        if (cardGlossShader == null || Math.abs(cardGlossWidth - w) > 0.5f) {
            cardGlossWidth = w;
            cardGlossShader = new LinearGradient(0, 0, dp(46), dp(110),
                    new int[]{withAlpha(0xFFFFFFFF, 0.11f + 0.04f * press), withAlpha(0xFFFFFFFF, 0.025f),
                            withAlpha(0xFFFFFFFF, 0f)},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        }
        paint.setShader(cardGlossShader);
        c.save();
        c.translate(x, y);
        c.drawRect(0, 0, w, dp(110), paint);
        c.restore();
        paint.setShader(null);
        c.restore();
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        int borderColor = cl.note.pinned
                ? withAlpha(colorForTint(cl.note.tint), 0.30f + 0.12f * press)
                : withAlpha(0xFFFFFFFF, 0.12f + 0.06f * press);
        stroke.setColor(borderColor);
        c.drawRoundRect(x, y, x + w, y + h, radius, radius, stroke);
        // Tint scanner bar on the left edge.
        float barH = Math.min(h - dp(30), compact ? dp(38) : dp(50));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(colorForTint(cl.note.tint), 0.88f));
        c.drawRoundRect(x + dp(1.5f), y + (h - barH) / 2f, x + dp(4.2f), y + (h + barH) / 2f,
                dp(1.4f), dp(1.4f), paint);

        float scale = 1f - 0.03f * press;
        c.scale(scale, scale, x + w / 2f, y + h / 2f);

        float left = x + (compact ? dp(14) : dp(17));
        float right = x + w - (compact ? dp(14) : dp(17));
        String title = cl.note.title.trim().isEmpty() ? "Untitled" : cl.note.title.trim();
        configText(compact ? 15f : 16f, bold, 0xFFECECF5, 0f);
        float titleMax = right - left - (cl.note.pinned ? dp(22) : 0f);
        c.drawText(ellipsizeText(title, titleMax), left, y + dp(15) - textPaint.getFontMetrics().ascent, textPaint);

        if (cl.note.pinned) {
            drawPin(c, right - dp(7), y + dp(24), dp(14), colorForTint(cl.note.tint), dp(1.6f));
        }
        if (cl.preview != null) {
            c.save();
            c.translate(left, y + dp(15) + dp(20) + dp(5));
            cl.preview.draw(c);
            c.restore();
        }
        float footerCenter = y + h - dp(14) - dp(8);
        configText(11f, sans, TEXT_DIM, 0f);
        drawTextCenteredY(c, dateLabel(cl.note.updatedAt), left, footerCenter);
        float badgeRight = right - dp(13);
        if ("code".equals(cl.kind)) {
            configText(10.5f, bold, withAlpha(ACCENT, 0.85f), 0f);
            String badge = "</>";
            float bw = textPaint.measureText(badge);
            drawTextCenteredY(c, badge, badgeRight - bw, footerCenter);
        } else if ("checklist".equals(cl.kind) && cl.totalCount > 0) {
            configText(10.5f, mediumType,
                    cl.checkedCount == cl.totalCount ? 0xFF30D158 : 0xFF8F8FA3, 0f);
            String badge = cl.checkedCount + "/" + cl.totalCount;
            float bw = textPaint.measureText(badge);
            drawTextCenteredY(c, badge, badgeRight - bw, footerCenter);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colorForTint(cl.note.tint));
        c.drawCircle(right - dp(3), footerCenter, dp(3), paint);
        if (layered) c.restore();
        c.restore();
    }

    private void drawEmptyState(Canvas c, float t) {
        listContentHeight = 0f;
        maxScroll = 0f;
        boolean searching = !query.trim().isEmpty();
        String titleText = searching ? "No matches" : "No notes yet";
        String subtitleText = searching
                ? "Nothing found for “" + query.trim() + "”. Try a different word."
                : "Tap the plus to capture your first thought.";
        String buttonText = searching ? "Clear Search" : "New Note";

        float areaH = Math.max(dp(200), listBottom - listTop);
        float maxW = Math.min(W - dp(64), dp(320));
        TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setTextSize(sp(14f));
        subPaint.setTypeface(sans);
        subPaint.setColor(TEXT_MUTED);
        StaticLayout subLayout = StaticLayout.Builder.obtain(subtitleText, 0, subtitleText.length(), subPaint, (int) maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.15f)
                .setIncludePad(false)
                .build();
        float subH = subLayout.getHeight();
        float totalH = dp(150) + dp(16) + dp(30) + dp(6) + subH + dp(18) + dp(44);
        float blockTop = listTop + Math.max(0f, (areaH - totalH) / 2f);
        float cx = W / 2f;

        // Illustration: a little stack of floating glass note cards.
        float icx = cx;
        float icy = blockTop + dp(72);
        drawShaderCircle(c, glowAccentShader, icx, icy, dp(430), 0.16f);

        float float1 = (float) Math.sin(t * 1.1f) * dp(3);
        float float2 = (float) Math.sin(t * 0.9f + 1.4f) * dp(3);
        float float3 = (float) Math.sin(t * 0.8f + 2.6f) * dp(4);

        c.save();
        c.translate(icx - dp(46), icy + float2);
        c.rotate(-12f + (float) Math.sin(t * 0.7f) * 1.6f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF181824);
        tmpRect.set(-dp(36), -dp(44), dp(36), dp(44));
        c.drawRoundRect(tmpRect, dp(14), dp(14), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(0xFFFFFFFF, 0.08f));
        c.drawRoundRect(tmpRect, dp(14), dp(14), stroke);
        c.restore();

        c.save();
        c.translate(icx + dp(46), icy + float1);
        c.rotate(12f + (float) Math.sin(t * 0.65f + 1f) * 1.4f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF181824);
        c.drawRoundRect(tmpRect, dp(14), dp(14), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setColor(withAlpha(0xFFFFFFFF, 0.08f));
        c.drawRoundRect(tmpRect, dp(14), dp(14), stroke);
        c.restore();

        c.save();
        c.translate(icx, icy + dp(4) + float3);
        c.rotate((float) Math.sin(t * 0.75f) * 2.2f);
        tmpRect.set(-dp(40), -dp(46), dp(40), dp(46));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF202032);
        c.drawRoundRect(tmpRect, dp(14), dp(14), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setColor(withAlpha(ACCENT, 0.5f));
        c.drawRoundRect(tmpRect, dp(14), dp(14), stroke);
        paint.setColor(ACCENT);
        c.drawRoundRect(-dp(26), -dp(32), -dp(2), -dp(27), dp(2.5f), dp(2.5f), paint);
        paint.setColor(withAlpha(0xFFFFFFFF, 0.24f));
        c.drawRoundRect(-dp(26), -dp(19), dp(22), -dp(16), dp(1.5f), dp(1.5f), paint);
        paint.setColor(withAlpha(0xFFFFFFFF, 0.17f));
        c.drawRoundRect(-dp(26), -dp(12), dp(8), -dp(9), dp(1.5f), dp(1.5f), paint);
        c.drawRoundRect(-dp(26), -dp(5), dp(16), -dp(2), dp(1.5f), dp(1.5f), paint);
        paint.setColor(withAlpha(ACCENT, 0.6f));
        c.drawRoundRect(-dp(26), dp(18), -dp(8), dp(21.5f), dp(1.8f), dp(1.8f), paint);
        c.restore();

        drawSparkles(c, icx + dp(60), icy - dp(48), dp(15), ACCENT,
                0.55f + 0.45f * (float) Math.sin(t * 1.8f));
        drawSparkles(c, icx - dp(66), icy - dp(28), dp(8), ACCENT,
                0.35f + 0.35f * (float) Math.sin(t * 1.4f + 1f));

        configText(26f, bold, 0xFFF6F6FB, -0.01f);
        drawTextCenteredX(c, titleText, cx, blockTop + dp(150) + dp(15));

        c.save();
        c.translate(cx - maxW / 2f, blockTop + dp(150) + dp(36));
        subLayout.draw(c);
        c.restore();

        float btnTop = blockTop + dp(150) + dp(36) + subH + dp(18);
        configText(14f, bold, searching ? 0xFFF1F1F8 : ACCENT_FG, 0f);
        float labelW = textPaint.measureText(buttonText);
        float btnW = labelW + dp(50);
        float btnH = dp(44);
        emptyButtonRect.set(cx - btnW / 2f, btnTop, cx + btnW / 2f, btnTop + btnH);
        float press = pressValue("empty");
        float scale = 1f - 0.08f * press;
        c.save();
        c.scale(scale, scale, cx, btnTop + btnH / 2f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(searching ? withAlpha(0xFFFFFFFF, 0.08f + 0.05f * press) : ACCENT);
        c.drawRoundRect(emptyButtonRect, dp(15), dp(15), paint);
        if (searching) {
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(1));
            stroke.setColor(withAlpha(0xFFFFFFFF, 0.17f));
            c.drawRoundRect(emptyButtonRect, dp(15), dp(15), stroke);
        }
        configText(14f, bold, searching ? 0xFFF1F1F8 : ACCENT_FG, 0f);
        float cyBtn = btnTop + btnH / 2f;
        float contentW = dp(15) + dp(8) + labelW;
        float startX = cx - contentW / 2f;
        if (searching) {
            drawX(c, startX + dp(7.5f), cyBtn, dp(15), 0xFFF1F1F8, dp(2.1f));
        } else {
            drawPlus(c, startX + dp(7.5f), cyBtn, dp(15), ACCENT_FG, dp(2.1f));
        }
        drawTextCenteredY(c, buttonText, startX + dp(15) + dp(8), cyBtn);
        c.restore();
    }

    private void drawEditorContent(Canvas c, float t) {
        Note note = store.find(activeId);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF0A0A12, 0.82f));
        c.drawRect(0, 0, W, H, paint);

        float r = dp(380);
        if (tintMix < 0.999f) {
            drawShaderCircle(c, tintGlowShader(prevTintKey), W - dp(30), dp(40), r, 0.19f * (1f - tintMix));
        }
        drawShaderCircle(c, tintGlowShader(editorTintKey), W - dp(30), dp(40), r, 0.19f * Math.min(1f, tintMix));

        // Top bar: back, save badge, pin, trash.
        drawCircleButton(c, backRect, pressValue("back"), 0xFFD2D2E0, false, 0);
        drawChevronLeft(c, backRect.centerX(), backRect.centerY(), dp(16), 0xFFD2D2E0, dp(2.0f));

        float epress = pressValue("more_editor");
        float ecx = editorMoreRect.centerX();
        float ecy = editorMoreRect.centerY();
        c.save();
        c.scale(1f - 0.12f * epress, 1f - 0.12f * epress, ecx, ecy);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFFFFFFF, 0.055f + 0.05f * epress));
        c.drawCircle(ecx, ecy, dp(18f), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(0xFFFFFFFF, 0.10f));
        c.drawCircle(ecx, ecy, dp(17.5f), stroke);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFFFFFFF, 0.82f));
        c.drawCircle(ecx - dp(5.5f), ecy, dp(1.7f), paint);
        c.drawCircle(ecx, ecy, dp(1.7f), paint);
        c.drawCircle(ecx + dp(5.5f), ecy, dp(1.7f), paint);
        c.restore();

        if (!zenMode) {
            tmpRect.set(dp(12), tintCenterY - dp(23), W - dp(12), tintCenterY + dp(23));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(0xFFFFFFFF, 0.045f));
            c.drawRoundRect(tmpRect, dp(23), dp(23), paint);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(1));
            stroke.setColor(withAlpha(0xFFFFFFFF, 0.085f));
            c.drawRoundRect(tmpRect, dp(23), dp(23), stroke);
        }
        if (!zenMode) {
        drawSavePill(c, note);

        int tintColor = colorForTint(note == null ? editorTintKey : note.tint);
        drawCircleButton(c, pinRect, pressValue("pin"), note != null && note.pinned ? tintColor : 0xFFB9B9C8,
                note != null && note.pinned, tintColor);
        drawPin(c, pinRect.centerX(), pinRect.centerY(), dp(17),
                note != null && note.pinned ? tintColor : 0xFFB9B9C8, dp(1.7f));

        drawCircleButton(c, trashRect, pressValue("trash"), 0xFFC6C6D4, false, 0);
        drawTrash(c, trashRect.centerX(), trashRect.centerY(), dp(17), 0xFFC6C6D4, dp(1.7f));

        // Tint palette row.
        for (int i = 0; i < TINT_KEYS.length; i++) {
            String key = TINT_KEYS[i];
            RectF rect = tintRects.get(i);
            float cx = rect.centerX();
            float cy = rect.centerY();
            int color = colorForTint(key);
            boolean chosen = note != null && key.equals(note.tint);
            float press = pressValue("tint" + i);
            float scale = 1f - 0.18f * press;
            c.save();
            c.scale(scale, scale, cx, cy);
            paint.setStyle(Paint.Style.FILL);
            float bgAlpha = chosen ? 0.20f * Math.min(1f, tintMix) : 0.12f * press;
            if (bgAlpha > 0.001f) {
                paint.setColor(withAlpha(color, bgAlpha));
                c.drawCircle(cx, cy, dp(13.5f), paint);
            }
            paint.setColor(color);
            c.drawCircle(cx, cy, dp(chosen ? 5.2f : 4.6f), paint);
            if (chosen) {
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeWidth(dp(1.5f));
                stroke.setColor(withAlpha(color, Math.min(1f, tintMix)));
                c.drawCircle(cx, cy, dp(8.6f), stroke);
            }
            c.restore();
        }

        drawAgentPill(c);
        }

        if (zenMode) return;

        // Kind pill (tap cycles Note → Code → Checklist) + stats + edited date.
        String kind = note == null || note.kind == null ? "text" : note.kind;
        String kindLabel = "code".equals(kind) ? "</>  Code" : ("checklist".equals(kind) ? "☑  List" : "Aa  Note");
        float kpress = pressValue("kind");
        float kscale = 1f - 0.08f * kpress;
        c.save();
        c.scale(kscale, kscale, kindRect.centerX(), kindRect.centerY());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(ACCENT, 0.12f + 0.08f * kpress));
        c.drawRoundRect(kindRect, dp(14), dp(14), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(ACCENT, 0.34f));
        c.drawRoundRect(kindRect, dp(14), dp(14), stroke);
        configText(11f, bold, ACCENT, 0f);
        drawTextCenteredX(c, kindLabel, kindRect.centerX(), kindRect.centerY());
        c.restore();

        String bodyText = note == null || note.body == null ? "" : note.body;
        int words = wordCount(bodyText);
        int chars = bodyText.length();
        int minutes = Math.max(1, (int) Math.ceil(words / 200.0));
        configText(11.5f, sans, TEXT_DIM, 0f);
        String wordLabel = words + "w  ·  " + chars + "c  ·  " + minutes + "m";
        drawTextCenteredY(c, wordLabel, kindRect.right + dp(10), footerBaseline);
        if (note != null) {
            String edited = "Edited " + dateLabel(note.updatedAt);
            float tw = textPaint.measureText(edited);
            drawTextCenteredY(c, edited, W - dp(22) - tw, footerBaseline);
        }
    }

    private void drawAgentPill(Canvas c) {
        float press = pressValue("agent");
        float cx = agentPillRect.centerX();
        float cy = agentPillRect.centerY();
        float scale = 1f - 0.10f * press;
        c.save();
        c.scale(scale, scale, cx, cy);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(ACCENT, 0.12f + 0.10f * press));
        c.drawRoundRect(agentPillRect, dp(15), dp(15), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(ACCENT, 0.36f));
        c.drawRoundRect(agentPillRect, dp(15), dp(15), stroke);
        drawSparkles(c, agentPillRect.left + dp(17), cy, dp(7.5f), ACCENT, 1f);
        configText(12f, bold, ACCENT, 0f);
        drawTextCenteredY(c, "Agent", agentPillRect.left + dp(29), cy);
        c.restore();
    }

    private void drawCircleButton(Canvas c, RectF rect, float press, int iconColor, boolean active, int activeColor) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float radius = rect.width() / 2f;
        float scale = 1f - 0.12f * press;
        c.save();
        c.scale(scale, scale, cx, cy);
        paint.setStyle(Paint.Style.FILL);
        if (active) {
            paint.setColor(withAlpha(activeColor, 0.16f));
        } else {
            paint.setColor(withAlpha(0xFFFFFFFF, 0.055f + 0.05f * press));
        }
        c.drawCircle(cx, cy, radius, paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(active ? withAlpha(activeColor, 0.32f) : withAlpha(0xFFFFFFFF, 0.10f));
        c.drawCircle(cx, cy, radius - dp(0.5f), stroke);
        c.restore();
    }

    private void drawSavePill(Canvas c, Note note) {
        String label = isDirty ? "Saving…" : "Saved";
        configText(12f, mediumType, isDirty ? 0xFF9C9CB0 : 0xFFD7D7E4, 0f);
        float textW = textPaint.measureText(label);
        float pillH = dp(30);
        float pillW = dp(12) + dp(14) + dp(6) + textW + dp(12);
        float right = pinRect.left - dp(8);
        float left = right - pillW;
        float top = topBarTop + (topBarH - pillH) / 2f;
        float cy = top + pillH / 2f;
        float flash = (float) Math.sin(savedPulse * Math.PI);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFFFFFFF, 0.045f + 0.07f * flash));
        c.drawRoundRect(left, top, right, top + pillH, dp(12), dp(12), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(isDirty ? withAlpha(0xFFFFFFFF, 0.09f) : withAlpha(ACCENT, 0.20f + 0.55f * flash));
        c.drawRoundRect(left, top, right, top + pillH, dp(12), dp(12), stroke);

        float iconX = left + dp(12) + dp(7);
        if (isDirty) {
            float a = 0.3f + 0.7f * (0.5f + 0.5f * (float) Math.sin(SystemClock.uptimeMillis() / 1000f * 5f));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(ACCENT, a));
            c.drawCircle(iconX, cy, dp(3.2f), paint);
        } else {
            float pop = 1f + 0.25f * flash;
            c.save();
            c.scale(pop, pop, iconX, cy);
            drawCheck(c, iconX, cy, dp(13), ACCENT, dp(2.0f));
            c.restore();
        }
        configText(12f, mediumType, isDirty ? 0xFF9C9CB0 : 0xFFD7D7E4, 0f);
        drawTextCenteredY(c, label, iconX + dp(7) + dp(6), cy);
    }

    private void drawErrorBanner(Canvas c) {
        String err = store.getError();
        if (err == null || err.isEmpty()) return;
        float pad = dp(12);
        float maxW = W - dp(64);
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTextSize(sp(12.5f));
        tp.setTypeface(sans);
        tp.setColor(0xFFFFD9D9);
        StaticLayout layout = StaticLayout.Builder.obtain(err, 0, err.length(), tp, (int) Math.max(dp(60), maxW))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .build();
        float h = layout.getHeight() + pad * 2;
        float left = dp(32);
        float right = W - dp(32);
        float top = dp(10);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xEE3B171C);
        c.drawRoundRect(left, top, right, top + h, dp(14), dp(14), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(0xFFFF453A, 0.6f));
        c.drawRoundRect(left, top, right, top + h, dp(14), dp(14), stroke);
        c.save();
        c.translate(left + pad, top + pad);
        layout.draw(c);
        c.restore();
    }

    private void drawToast(Canvas c) {
        if (!toastActive && toastSlide <= 0.001f) return;
        String message = "Deleted “" + toastTitle + "”";
        configText(13.5f, mediumType, 0xFFEFEFF6, 0f);
        float toastW = Math.min(W - dp(32), dp(390));
        float toastH = dp(56);
        float x = (W - toastW) / 2f;
        float yTarget = H - dp(14) - dp(64) - dp(10) - toastH;
        float slide = Math.max(0f, Math.min(1.25f, toastSlide));
        float y = yTarget + (1f - slide) * dp(32);
        float alpha = Math.max(0f, Math.min(1f, slide));
        toastRect.set(x, y, x + toastW, y + toastH);

        float undoTextW;
        configText(12.5f, bold, ACCENT, 0f);
        undoTextW = textPaint.measureText("Undo");
        float undoW = dp(11) + dp(13) + dp(5) + undoTextW + dp(11);
        float undoH = dp(30);
        float undoLeft = x + toastW - dp(14) - undoW;
        float undoTop = y + (toastH - undoH) / 2f;
        toastUndoRect.set(undoLeft, undoTop, undoLeft + undoW, undoTop + undoH);

        int layer = c.saveLayerAlpha(0, (int) Math.max(0, y - dp(24)), W,
                (int) Math.min(H, y + toastH + dp(24)), (int) (255 * alpha));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF000000, 0.5f));
        c.drawRoundRect(x + dp(1), y + dp(5), x + toastW - dp(1), y + toastH + dp(5), dp(20), dp(20), paint);
        paint.setColor(0xFF1B1B28);
        c.drawRoundRect(x, y, x + toastW, y + toastH, dp(20), dp(20), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(0xFFFFFFFF, 0.12f));
        c.drawRoundRect(x, y, x + toastW, y + toastH, dp(20), dp(20), stroke);

        // Progress hairline along the bottom, clipped to the toast shape.
        path.reset();
        path.addRoundRect(new RectF(x, y, x + toastW, y + toastH), dp(20), dp(20), Path.Direction.CW);
        c.save();
        c.clipPath(path);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(ACCENT, 0.78f));
        c.drawRect(x, y + toastH - dp(2), x + toastW * Math.max(0f, toastProgress), y + toastH, paint);
        c.restore();

        drawTrash(c, x + dp(26), y + toastH / 2f, dp(16), 0xFFFF6B6B, dp(1.6f));
        configText(13.5f, mediumType, 0xFFEFEFF6, 0f);
        float textLeft = x + dp(46);
        float textRight = undoLeft - dp(10);
        String fitted = ellipsizeText(message, Math.max(dp(40), textRight - textLeft));
        drawTextCenteredY(c, fitted, textLeft, y + toastH / 2f);

        float press = pressValue("undo");
        float scale = 1f - 0.10f * press;
        c.save();
        c.scale(scale, scale, undoLeft + undoW / 2f, undoTop + undoH / 2f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(ACCENT, undoPressed ? 0.30f : 0.16f + 0.10f * press));
        c.drawRoundRect(undoLeft, undoTop, undoLeft + undoW, undoTop + undoH, dp(10), dp(10), paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1));
        stroke.setColor(withAlpha(ACCENT, 0.42f));
        c.drawRoundRect(undoLeft, undoTop, undoLeft + undoW, undoTop + undoH, dp(10), dp(10), stroke);
        drawUndo(c, undoLeft + dp(11) + dp(6.5f), undoTop + undoH / 2f, dp(13), ACCENT, dp(1.8f));
        configText(12.5f, bold, ACCENT, 0f);
        drawTextCenteredY(c, "Undo", undoLeft + dp(11) + dp(13) + dp(5), undoTop + undoH / 2f);
        c.restore();
        c.restoreToCount(layer);
    }

    private int wordCount(String text) {
        if (text == null) return 0;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return 0;
        return trimmed.split("\\s+").length;
    }

    private String dateLabel(long ms) {
        if (ms <= 0) return "";
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(ms);
        DateFormat format;
        if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
            format = android.text.format.DateFormat.getTimeFormat(context);
        } else {
            format = android.text.format.DateFormat.getDateFormat(context);
        }
        return format.format(new Date(ms));
    }

    // ---------------------------------------------------------- text helpers

    private void configText(float sizeSp, Typeface typeface, int color, float letterSpacing) {
        textPaint.setTextSize(sp(sizeSp));
        textPaint.setTypeface(typeface);
        textPaint.setColor(color);
        textPaint.setLetterSpacing(letterSpacing);
        textPaint.setStyle(Paint.Style.FILL);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setShader(null);
    }

    private void drawTextCenteredY(Canvas c, String text, float x, float centerY) {
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = centerY - (fm.ascent + fm.descent) / 2f;
        c.drawText(text, x, baseline, textPaint);
    }

    private void drawTextCenteredX(Canvas c, String text, float cx, float centerY) {
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = centerY - (fm.ascent + fm.descent) / 2f;
        float width = textPaint.measureText(text);
        c.drawText(text, cx - width / 2f, baseline, textPaint);
    }

    private String ellipsizeText(String text, float maxWidth) {
        ellipsisPaint.set(textPaint);
        return TextUtils.ellipsize(text, ellipsisPaint, Math.max(0f, maxWidth), TextUtils.TruncateAt.END).toString();
    }

    // ------------------------------------------------------------ icon paths

    private void drawPlus(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(color);
        float h = size / 2f;
        c.drawLine(cx - h, cy, cx + h, cy, stroke);
        c.drawLine(cx, cy - h, cx, cy + h, stroke);
    }

    private void drawX(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(color);
        float h = size / 2f;
        c.drawLine(cx - h, cy - h, cx + h, cy + h, stroke);
        c.drawLine(cx + h, cy - h, cx - h, cy + h, stroke);
    }

    private void drawCheck(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(color);
        path.reset();
        path.moveTo(cx - size * 0.36f, cy + size * 0.02f);
        path.lineTo(cx - size * 0.08f, cy + size * 0.30f);
        path.lineTo(cx + size * 0.44f, cy - size * 0.30f);
        c.drawPath(path, stroke);
    }

    private void drawSearchIcon(Canvas c, float cx, float cy, float r, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(color);
        c.drawCircle(cx, cy, r, stroke);
        float d = r * 0.72f;
        c.drawLine(cx + d, cy + d, cx + d + r * 0.72f, cy + d + r * 0.72f, stroke);
    }

    private void drawChevronLeft(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(color);
        path.reset();
        path.moveTo(cx + size * 0.18f, cy - size * 0.38f);
        path.lineTo(cx - size * 0.20f, cy);
        path.lineTo(cx + size * 0.18f, cy + size * 0.38f);
        c.drawPath(path, stroke);
    }

    private void drawPin(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        c.save();
        c.rotate(-45f, cx, cy);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(color);
        float s = size;
        path.reset();
        path.moveTo(cx - s * 0.24f, cy - s * 0.52f);
        path.lineTo(cx + s * 0.24f, cy - s * 0.52f);
        path.lineTo(cx + s * 0.24f, cy - s * 0.14f);
        path.lineTo(cx + s * 0.46f, cy + s * 0.08f);
        path.lineTo(cx - s * 0.46f, cy + s * 0.08f);
        path.lineTo(cx - s * 0.24f, cy - s * 0.14f);
        path.close();
        path.moveTo(cx, cy + s * 0.08f);
        path.lineTo(cx, cy + s * 0.56f);
        c.drawPath(path, stroke);
        c.restore();
    }

    private void drawTrash(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(color);
        float u = size / 20f;
        path.reset();
        path.moveTo(cx - 8f * u, cy - 5.5f * u);
        path.lineTo(cx + 8f * u, cy - 5.5f * u);
        path.moveTo(cx - 3f * u, cy - 5.5f * u);
        path.lineTo(cx - 3f * u, cy - 8f * u);
        path.lineTo(cx + 3f * u, cy - 8f * u);
        path.lineTo(cx + 3f * u, cy - 5.5f * u);
        path.moveTo(cx - 6f * u, cy - 5.5f * u);
        path.lineTo(cx - 5f * u, cy + 8f * u);
        path.lineTo(cx + 5f * u, cy + 8f * u);
        path.lineTo(cx + 6f * u, cy - 5.5f * u);
        path.moveTo(cx - 2f * u, cy - 2f * u);
        path.lineTo(cx - 2f * u, cy + 4.5f * u);
        path.moveTo(cx + 2f * u, cy - 2f * u);
        path.lineTo(cx + 2f * u, cy + 4.5f * u);
        c.drawPath(path, stroke);
    }

    private void drawUndo(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(color);
        float s = size;
        path.reset();
        path.moveTo(cx - s * 0.20f, cy - s * 0.42f);
        path.lineTo(cx - s * 0.62f, cy);
        path.lineTo(cx - s * 0.20f, cy + s * 0.42f);
        path.moveTo(cx - s * 0.62f, cy);
        path.lineTo(cx + s * 0.05f, cy);
        path.arcTo(new RectF(cx - s * 0.25f, cy - s * 0.05f, cx + s * 0.38f, cy + s * 0.58f), -90f, 180f, false);
        c.drawPath(path, stroke);
    }

    private void drawKeyIcon(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(color);
        float s = size;
        c.drawCircle(cx - s * 0.22f, cy - s * 0.05f, s * 0.19f, stroke);
        c.drawLine(cx - s * 0.04f, cy + s * 0.08f, cx + s * 0.42f, cy + s * 0.08f, stroke);
        c.drawLine(cx + s * 0.24f, cy + s * 0.08f, cx + s * 0.24f, cy + s * 0.28f, stroke);
        c.drawLine(cx + s * 0.39f, cy + s * 0.08f, cx + s * 0.39f, cy + s * 0.24f, stroke);
    }

    private void drawGlobeIcon(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setColor(color);
        float s = size;
        float r = s * 0.44f;
        c.drawCircle(cx, cy, r, stroke);
        tmpRect.set(cx - r, cy - r * 0.46f, cx + r, cy + r * 0.46f);
        c.drawOval(tmpRect, stroke);
        c.drawLine(cx, cy - r, cx, cy + r, stroke);
        c.drawLine(cx - r, cy, cx + r, cy, stroke);
    }

    private void drawDownloadIcon(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(color);
        float s = size;
        c.drawLine(cx, cy - s * 0.40f, cx, cy + s * 0.14f, stroke);
        path.reset();
        path.moveTo(cx - s * 0.24f, cy - s * 0.06f);
        path.lineTo(cx, cy + s * 0.18f);
        path.lineTo(cx + s * 0.24f, cy - s * 0.06f);
        c.drawPath(path, stroke);
        c.drawLine(cx - s * 0.36f, cy + s * 0.36f, cx + s * 0.36f, cy + s * 0.36f, stroke);
    }

    private void drawPaletteIcon(Canvas c, float cx, float cy, float size, int color, float strokeW) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        stroke.setColor(color);
        float s = size;
        float r = s * 0.44f;
        c.drawCircle(cx, cy, r, stroke);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawCircle(cx - s * 0.16f, cy - s * 0.10f, s * 0.07f, paint);
        c.drawCircle(cx + s * 0.10f, cy - s * 0.16f, s * 0.07f, paint);
        c.drawCircle(cx + s * 0.16f, cy + s * 0.10f, s * 0.07f, paint);
        c.drawCircle(cx - s * 0.10f, cy + s * 0.15f, s * 0.07f, paint);
    }

    private void drawSparkles(Canvas c, float cx, float cy, float r, int color, float alpha) {
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(withAlpha(color, alpha));
        drawStar(c, cx, cy, r);
        drawStar(c, cx + r * 0.92f, cy - r * 0.85f, r * 0.48f);
        drawStar(c, cx - r * 0.82f, cy + r * 0.92f, r * 0.34f);
    }

    private void drawStar(Canvas c, float cx, float cy, float r) {
        path.reset();
        path.moveTo(cx, cy - r);
        path.quadTo(cx + r * 0.14f, cy - r * 0.14f, cx + r, cy);
        path.quadTo(cx + r * 0.14f, cy + r * 0.14f, cx, cy + r);
        path.quadTo(cx - r * 0.14f, cy + r * 0.14f, cx - r, cy);
        path.quadTo(cx - r * 0.14f, cy - r * 0.14f, cx, cy - r);
        c.drawPath(path, fillPaint);
    }

    // --------------------------------------------------------------- touches

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (openAnimator != null && openAnimator.isRunning()) return true;
        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                activePointerId = e.getPointerId(0);
                float x = e.getX();
                float y = e.getY();
                touchDownX = x;
                touchDownY = y;
                lastTouchY = y;
                trackingList = false;
                draggingList = false;
                pressedCardId = null;
                pressedControl = null;
                undoPressed = false;
                if (toastActive) {
                    if (toastUndoRect.contains(x, y)) {
                        undoPressed = true;
                        setPressed("undo", true);
                        return true;
                    }
                    if (toastRect.contains(x, y)) return true;
                }
                if (editorOpen) {
                    if (backRect.contains(x, y)) { pressedControl = "back"; setPressed("back", true); return true; }
                    if (editorMoreRect.contains(x, y)) { pressedControl = "more_editor"; setPressed("more_editor", true); return true; }
                    if (zenMode) return true;
                    if (pinRect.contains(x, y)) { pressedControl = "pin"; setPressed("pin", true); return true; }
                    if (trashRect.contains(x, y)) { pressedControl = "trash"; setPressed("trash", true); return true; }
                    for (int i = 0; i < tintRects.size(); i++) {
                        if (tintRects.get(i).contains(x, y)) {
                            pressedControl = "tint" + i;
                            setPressed(pressedControl, true);
                            return true;
                        }
                    }
                    if (agentPillRect.contains(x, y)) {
                        pressedControl = "agent";
                        setPressed("agent", true);
                        return true;
                    }
                    if (kindRect.contains(x, y)) {
                        pressedControl = "kind";
                        setPressed("kind", true);
                        return true;
                    }
                    return true;
                }
                if (dockRect.contains(x, y)) {
                    if (dockVaultRect.contains(x, y)) pressedControl = "dock_vault";
                    else if (dockAgentRect.contains(x, y)) pressedControl = "dock_agent";
                    else if (dockWebRect.contains(x, y)) pressedControl = "dock_web";
                    else if (dockThemesRect.contains(x, y)) pressedControl = "dock_themes";
                    else if (dockUpdateRect.contains(x, y)) pressedControl = "dock_update";
                    if (pressedControl != null) {
                        setPressed(pressedControl, true);
                        return true;
                    }
                }
                if (moreRect.contains(x, y)) { pressedControl = "more"; setPressed("more", true); return true; }
                if (templateRect.contains(x, y)) { pressedControl = "templates"; setPressed("templates", true); return true; }
                if (composeRect.contains(x, y)) { pressedControl = "compose"; setPressed("compose", true); return true; }
                if (!query.isEmpty() && clearRect.contains(x, y)) { pressedControl = "clear"; setPressed("clear", true); return true; }
                if (searchRect.contains(x, y)) {
                    searchEdit.requestFocus();
                    showKeyboard(searchEdit);
                    return true;
                }
                if (cards.isEmpty() && emptyButtonRect.contains(x, y)) { pressedControl = "empty"; setPressed("empty", true); return true; }
                if (y >= listTop && y <= listBottom && !cards.isEmpty()) {
                    float contentY = y + scrollY - listTop;
                    CardLayout hit = cardAtContentY(contentY, x);
                    if (hit != null) {
                        pressedCardId = hit.note.id;
                        setPressed(pressedCardId, true);
                    }
                    trackingList = true;
                    velocityTracker = VelocityTracker.obtain();
                    velocityTracker.addMovement(e);
                    return true;
                }
                if (searchEdit.hasFocus()) {
                    searchEdit.clearFocus();
                    hideKeyboard();
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                int index = e.findPointerIndex(activePointerId);
                if (index < 0) return true;
                float x = e.getX(index);
                float y = e.getY(index);
                if (trackingList) {
                    if (!draggingList && Math.abs(y - touchDownY) > touchSlop) {
                        draggingList = true;
                        if (pressedCardId != null) {
                            setPressed(pressedCardId, false);
                            pressedCardId = null;
                        }
                    }
                    if (draggingList) {
                        scroller.abortAnimation();
                        float dy = y - lastTouchY;
                        scrollY = Math.max(0f, Math.min(maxScroll, scrollY - dy));
                        lastTouchY = y;
                        if (velocityTracker != null) velocityTracker.addMovement(e);
                        invalidate();
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int index = e.findPointerIndex(activePointerId);
                float x = index >= 0 ? e.getX(index) : e.getX();
                float y = index >= 0 ? e.getY(index) : e.getY();
                if (undoPressed) {
                    undoPressed = false;
                    setPressed("undo", false);
                    if (toastUndoRect.contains(x, y)) undoDelete();
                    return true;
                }
                if (pressedControl != null) {
                    String ctrl = pressedControl;
                    pressedControl = null;
                    setPressed(ctrl, false);
                    if ("back".equals(ctrl) && backRect.contains(x, y)) {
                        closeEditor();
                    } else if ("more_editor".equals(ctrl) && editorMoreRect.contains(x, y)) {
                        showEditorMore();
                    } else if ("more".equals(ctrl) && moreRect.contains(x, y)) {
                        showListMore();
                    } else if ("pin".equals(ctrl) && pinRect.contains(x, y)) {
                        togglePin();
                    } else if ("trash".equals(ctrl) && trashRect.contains(x, y)) {
                        deleteActive();
                    } else if (ctrl.startsWith("tint") && tintRects.get(Integer.parseInt(ctrl.substring(4))).contains(x, y)) {
                        setTint(Integer.parseInt(ctrl.substring(4)));
                    } else if ("kind".equals(ctrl) && kindRect.contains(x, y)) {
                        cycleKind();
                    } else if ("templates".equals(ctrl) && templateRect.contains(x, y)) {
                        showTemplatePicker();
                    } else if ("compose".equals(ctrl) && composeRect.contains(x, y)) {
                        newNote();
                    } else if ("clear".equals(ctrl) && clearRect.contains(x, y)) {
                        clearSearch(true);
                    } else if ("empty".equals(ctrl) && emptyButtonRect.contains(x, y)) {
                        if (!query.trim().isEmpty()) clearSearch(true);
                        else newNote();
                    } else if ("agent".equals(ctrl) && agentPillRect.contains(x, y)) {
                        launchAgent(activeId);
                    } else if ("dock_vault".equals(ctrl) && dockVaultRect.contains(x, y)) {
                        openScreen(VaultActivity.class);
                    } else if ("dock_agent".equals(ctrl) && dockAgentRect.contains(x, y)) {
                        launchAgent(null);
                    } else if ("dock_web".equals(ctrl) && dockWebRect.contains(x, y)) {
                        openScreen(BrowserActivity.class);
                    } else if ("dock_themes".equals(ctrl) && dockThemesRect.contains(x, y)) {
                        openScreen(ThemesActivity.class);
                    } else if ("dock_update".equals(ctrl) && dockUpdateRect.contains(x, y)) {
                        openScreen(UpdatesActivity.class);
                    }
                    return true;
                }
                if (trackingList) {
                    trackingList = false;
                    if (draggingList) {
                        draggingList = false;
                        if (velocityTracker != null) {
                            velocityTracker.addMovement(e);
                            velocityTracker.computeCurrentVelocity(1000);
                            float vy = velocityTracker.getYVelocity(activePointerId);
                            velocityTracker.recycle();
                            velocityTracker = null;
                            scroller.fling(0, (int) scrollY, 0, (int) -vy, 0, 0, 0, (int) maxScroll);
                            postInvalidateOnAnimation();
                        }
                    } else {
                        if (velocityTracker != null) {
                            velocityTracker.recycle();
                            velocityTracker = null;
                        }
                        if (pressedCardId != null) {
                            String id = pressedCardId;
                            pressedCardId = null;
                            setPressed(id, false);
                            Note note = store.find(id);
                            if (note != null && y >= listTop && y <= listBottom + dp(6)) openNoteFromList(note);
                        }
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                cancelPresses();
                return true;
            }
        }
        return true;
    }

    private CardLayout cardAtContentY(float contentY, float x) {
        for (CardLayout cl : cards) {
            if (contentY >= cl.top && contentY <= cl.top + cl.height
                    && x >= cl.left && x <= cl.left + cl.width) return cl;
        }
        return null;
    }

    private void cancelPresses() {
        if (pressedCardId != null) {
            setPressed(pressedCardId, false);
            pressedCardId = null;
        }
        if (pressedControl != null) {
            setPressed(pressedControl, false);
            pressedControl = null;
        }
        if (undoPressed) {
            undoPressed = false;
            setPressed("undo", false);
        }
        trackingList = false;
        draggingList = false;
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollY = Math.max(0f, Math.min(maxScroll, scroller.getCurrY()));
            invalidate();
            if (!scroller.isFinished()) postInvalidateOnAnimation();
        }
    }

}
