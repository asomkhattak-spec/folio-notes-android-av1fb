package dev.folio.notes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Premium tool-using agent chat: markdown replies, animated tool cards, questions, website previews. */
public class AgentActivity extends Activity {
    public static final String EXTRA_NOTE_ID = "note_id";

    private ApiKeyStore keyStore;
    private NoteStore noteStore;
    private Note activeNote;
    private String noteId;
    private ApiKey selectedKey;
    private boolean noteIncluded = true;
    private boolean running = false;
    private boolean destroyed = false;
    private String themeId;
    private AgentEngine engine;

    private LinearLayout chipsRow;
    private TextView statusSubtitle;
    private LinearLayout chatContainer;
    private ScrollView chatScroll;
    private EditText inputEdit;
    private TextView sendButton;
    private TextView resetButton;
    private LinearLayout thinkingRow;
    private ToolCardView activeToolCard;
    private boolean hasMessages = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Glass.applyTheme(this);
        themeId = Glass.THEME_ID;
        Glass.styleWindow(this);
        keyStore = new ApiKeyStore(this);
        noteStore = new NoteStore(getFilesDir(), false);
        noteId = getIntent().getStringExtra(EXTRA_NOTE_ID);
        if (noteId != null) activeNote = noteStore.find(noteId);
        if (!keyStore.getKeys().isEmpty()) selectedKey = keyStore.getKeys().get(0);

        FrameLayout root = new FrameLayout(this);
        root.addView(new Glass.AuroraBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int side = Glass.dpi(this, 16f);
        column.setPadding(side, Glass.dpi(this, 12f), side, 0);

        column.addView(buildHeader());

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setClipToPadding(false);
        chipsRow = new LinearLayout(this);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        chipScroll.addView(chipsRow);
        LinearLayout.LayoutParams chipScrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipScrollParams.topMargin = Glass.dpi(this, 12f);
        chipScrollParams.bottomMargin = Glass.dpi(this, 8f);
        column.addView(chipScroll, chipScrollParams);
        updateChips();

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.setVerticalScrollBarEnabled(false);
        chatScroll.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        chatContainer = new LinearLayout(this);
        chatContainer.setOrientation(LinearLayout.VERTICAL);
        int chatPadTop = Glass.dpi(this, 8f);
        int chatPadBottom = Glass.dpi(this, 10f);
        chatContainer.setPadding(0, chatPadTop, 0, chatPadBottom);
        chatScroll.addView(chatContainer, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(chatScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        column.addView(buildQuickPrompts());
        column.addView(buildComposer());
        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        engine = new AgentEngine(selectedKey, buildSystemPrompt(), AgentTools.workspaceDir(this), engineListener);
        addWelcomeMessage();
        updateChips();
        updateSendState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String currentTheme = FolioTheme.currentId(this);
        if (themeId != null && !themeId.equals(currentTheme)) {
            Glass.applyTheme(this);
            themeId = Glass.THEME_ID;
            recreate();
            return;
        }
        keyStore.reload();
        if (selectedKey != null) selectedKey = keyStore.find(selectedKey.id);
        if (selectedKey == null && !keyStore.getKeys().isEmpty()) selectedKey = keyStore.getKeys().get(0);
        if (noteId != null) {
            noteStore.reload();
            Note refreshed = noteStore.find(noteId);
            if (refreshed != null) activeNote = refreshed;
        }
        if (engine != null) engine.setKey(selectedKey);
        updateChips();
    }

    @Override
    public void onBackPressed() {
        hideKeyboard();
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (engine != null) engine.cancel();
        super.onDestroy();
    }

    // ------------------------------------------------------------- header/chips

    private View buildHeader() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = Glass.text(this, "‹", 28f, Glass.TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        int btn = Glass.dpi(this, 40f);
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(btn, btn);
        backParams.rightMargin = Glass.dpi(this, 10f);
        bar.addView(back, backParams);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        TextView orb = Glass.text(this, "✦", 18f, Glass.ACCENT_FG, true);
        orb.setGravity(Gravity.CENTER);
        GradientDrawable orbBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                Glass.blend(Glass.ACCENT, 0xFFFFFFFF, 0.28f),
                Glass.blend(Glass.ACCENT, 0xFF000000, 0.12f)});
        orbBg.setShape(GradientDrawable.OVAL);
        orb.setBackground(orbBg);
        int orbSize = Glass.dpi(this, 36f);
        LinearLayout.LayoutParams orbParams = new LinearLayout.LayoutParams(orbSize, orbSize);
        orbParams.rightMargin = Glass.dpi(this, 10f);
        bar.addView(orb, orbParams);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = Glass.text(this, "Folio Agent", 23f, Glass.TEXT, true);
        title.setLetterSpacing(-0.015f);
        titles.addView(title);
        statusSubtitle = Glass.text(this, "Ready · " + AgentTools.definitions().size() + " tools", 11.5f, Glass.MUTED, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = Glass.dpi(this, 3f);
        titles.addView(statusSubtitle, subParams);
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        resetButton = Glass.text(this, "↺", 21f, Glass.TEXT, true);
        resetButton.setGravity(Gravity.CENTER);
        resetButton.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(btn, btn);
        resetParams.leftMargin = Glass.dpi(this, 8f);
        bar.addView(resetButton, resetParams);
        resetButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { newChat(); }
        });
        return bar;
    }

    private void updateChips() {
        if (chipsRow == null) return;
        chipsRow.removeAllViews();
        String keyText = selectedKey != null
                ? "●  " + ProviderClient.displayName(selectedKey.provider) + " · " + ProviderClient.effectiveModel(selectedKey) + "  ▾"
                : "＋  Add an API key  ▾";
        TextView keyChip = makeChip(keyText, true);
        keyChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { chooseKey(); }
        });
        addChip(keyChip, 0);

        if (activeNote != null) {
            String title = noteTitle(activeNote);
            if (title.length() > 20) title = title.substring(0, 20).trim() + "…";
            TextView noteChip = makeChip((noteIncluded ? "●  Note · " : "○  Note · ") + title, noteIncluded);
            noteChip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    noteIncluded = !noteIncluded;
                    updateChips();
                }
            });
            addChip(noteChip, 7);
        }

        TextView toolsChip = makeChip("⚒  " + AgentTools.definitions().size() + " tools  ▾", false);
        toolsChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showToolsInfo(); }
        });
        addChip(toolsChip, 7);
    }

    private TextView makeChip(String text, boolean active) {
        TextView chip = Glass.text(this, text, 12f, active ? Glass.TEXT : Glass.MUTED, active);
        chip.setSingleLine(true);
        chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        int padH = Glass.dpi(this, 12f);
        int padV = Glass.dpi(this, 8f);
        chip.setPadding(padH, padV, padH, padV);
        if (active) {
            chip.setBackground(Glass.ripple(Glass.glass(this, 17f,
                    Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.075f), Glass.withAlpha(Glass.ACCENT, 0.16f), 0.55f),
                    Glass.withAlpha(Glass.ACCENT, 0.38f), 1f), Glass.withAlpha(Glass.ACCENT, 0.24f)));
        } else {
            chip.setBackground(Glass.ripple(Glass.glass(this, 17f,
                    Glass.withAlpha(0xFFFFFFFF, 0.055f), Glass.withAlpha(0xFFFFFFFF, 0.11f), 1f),
                    Glass.withAlpha(0xFFFFFFFF, 0.15f)));
        }
        chip.setOnTouchListener(pressScaleTouch(0.95f, 1.04f));
        return chip;
    }

    private void addChip(View chip, int leftMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (leftMarginDp > 0) params.leftMargin = Glass.dpi(this, leftMarginDp);
        chipsRow.addView(chip, params);
    }

    private View buildQuickPrompts() {
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] prompts = {"Summarize note", "Explain code", "Build a website", "Latest AI news",
                "Search the web", "Ask me a question", "Write project files"};
        for (final String prompt : prompts) {
            TextView chip = Glass.chip(this, prompt);
            chip.setOnTouchListener(pressScaleTouch(0.94f, 1.03f));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { sendPrompt(prompt); }
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.rightMargin = Glass.dpi(this, 7f);
            row.addView(chip, params);
        }
        scroller.addView(row);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = Glass.dpi(this, 6f);
        scroller.setLayoutParams(params);
        return scroller;
    }

    private View buildComposer() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.BOTTOM);
        bar.setBackground(Glass.gradientGlass(this, 26f,
                Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.09f), Glass.withAlpha(Glass.ACCENT, 0.10f), 18f),
                Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.04f), Glass.withAlpha(Glass.ACCENT, 0.05f), 22f),
                Glass.withAlpha(0xFFFFFFFF, 0.15f), 1f));
        int pad = Glass.dpi(this, 6f);
        bar.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.bottomMargin = Glass.dpi(this, 12f);
        bar.setLayoutParams(barParams);

        inputEdit = new EditText(this);
        inputEdit.setBackground(null);
        inputEdit.setHint("Message Folio Agent…");
        inputEdit.setHintTextColor(Glass.withAlpha(0xFFFFFFFF, 0.42f));
        inputEdit.setTextColor(Glass.TEXT);
        inputEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        inputEdit.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        inputEdit.setIncludeFontPadding(false);
        inputEdit.setPadding(Glass.dpi(this, 14f), Glass.dpi(this, 10f), Glass.dpi(this, 10f), Glass.dpi(this, 10f));
        inputEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        inputEdit.setMinLines(1);
        inputEdit.setMaxLines(5);
        inputEdit.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        inputEdit.setHighlightColor(Glass.withAlpha(Glass.ACCENT, 0.35f));
        bar.addView(inputEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sendButton = Glass.text(this, "↑", 24f, Glass.ACCENT_FG, true);
        sendButton.setGravity(Gravity.CENTER);
        int size = Glass.dpi(this, 46f);
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(size, size);
        sendParams.leftMargin = Glass.dpi(this, 6f);
        sendButton.setLayoutParams(sendParams);
        GradientDrawable sendBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                Glass.blend(Glass.ACCENT, 0xFFFFFFFF, 0.22f),
                Glass.blend(Glass.ACCENT, 0xFF000000, 0.10f)});
        sendBg.setShape(GradientDrawable.OVAL);
        sendButton.setBackground(Glass.ripple(sendBg, Glass.withAlpha(0xFFFFFFFF, 0.35f)));
        sendButton.setOnTouchListener(pressScaleTouch(0.86f, 1f));
        sendButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sendFromInput(); }
        });
        bar.addView(sendButton);
        return bar;
    }

    private View.OnTouchListener pressScaleTouch(final float downScale, final float upScale) {
        return new View.OnTouchListener() {
            @Override public boolean onTouch(final View v, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(downScale).scaleY(downScale).setDuration(110)
                            .setInterpolator(new DecelerateInterpolator()).start();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(upScale).scaleY(upScale).setDuration(260)
                            .setInterpolator(new OvershootInterpolator(1.6f))
                            .withEndAction(new Runnable() {
                                @Override public void run() {
                                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                                }
                            }).start();
                }
                return false;
            }
        };
    }

    // ----------------------------------------------------------- agent events

    private final AgentEngine.Listener engineListener = new AgentEngine.Listener() {
        @Override public void onThinking(final boolean thinking) {
            if (destroyed) return;
            setStatus(thinking ? "Thinking…" : "Working…", true);
            showThinking(thinking);
        }

        @Override public void onAssistantText(final String text) {
            if (destroyed) return;
            showThinking(false);
            addAssistantMessage(text, true);
        }

        @Override public void onToolStart(final String name, final String argumentsJson) {
            if (destroyed) return;
            showThinking(false);
            setStatus(toolActiveStatus(name), true);
            ToolCardView card = new ToolCardView(AgentActivity.this, name, argumentsJson);
            activeToolCard = card;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.leftMargin = Glass.dpi(AgentActivity.this, 36f);
            params.bottomMargin = Glass.dpi(AgentActivity.this, 12f);
            chatContainer.addView(card.root, params);
            animateIn(card.root);
            scrollBottom();
            hasMessages = true;
        }

        @Override public void onToolDone(final String name, final String output, final boolean ok) {
            if (destroyed) return;
            if (activeToolCard != null) {
                activeToolCard.complete(output, ok);
                activeToolCard = null;
            }
            setStatus(running ? "Thinking…" : ("Ready · " + AgentTools.definitions().size() + " tools"), running);
            scrollBottom();
        }

        @Override public void onQuestion(final String question, final List<String> options,
                                         final AgentEngine.QuestionResponder responder) {
            if (destroyed) return;
            setStatus("Waiting for your answer", true);
            final QuestionCardView card = new QuestionCardView(AgentActivity.this, question, options,
                    new QuestionAnswer() {
                        @Override public void onAnswer(String answer) {
                            addUserMessage(answer);
                            setStatus("Thinking…", true);
                            responder.answer(answer);
                        }
                    });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.leftMargin = Glass.dpi(AgentActivity.this, 36f);
            params.bottomMargin = Glass.dpi(AgentActivity.this, 12f);
            chatContainer.addView(card.root, params);
            animateIn(card.root);
            scrollBottom();
            hasMessages = true;
        }

        @Override public void onError(final String message) {
            if (destroyed) return;
            showThinking(false);
            addErrorBubble(message);
            scrollBottom();
        }

        @Override public void onFinished() {
            if (destroyed) return;
            running = false;
            showThinking(false);
            updateSendState();
            setStatus("Ready · " + AgentTools.definitions().size() + " tools", false);
            scrollBottom();
        }
    };

    private void setStatus(String text, boolean accent) {
        if (statusSubtitle == null) return;
        statusSubtitle.setText(text);
        statusSubtitle.setTextColor(accent ? Glass.ACCENT : Glass.MUTED);
    }

    private void updateSendState() {
        if (sendButton == null) return;
        sendButton.setEnabled(!running);
        sendButton.setAlpha(running ? 0.45f : 1f);
    }

    private void showThinking(boolean show) {
        if (show) {
            if (thinkingRow != null) return;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = Glass.dpi(this, 12f);
            row.setLayoutParams(rowParams);

            TextView avatar = makeAssistantAvatar();
            LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(
                    Glass.dpi(this, 28f), Glass.dpi(this, 28f));
            avatarParams.rightMargin = Glass.dpi(this, 8f);
            avatarParams.topMargin = Glass.dpi(this, 2f);
            row.addView(avatar, avatarParams);

            LinearLayout bubble = new LinearLayout(this);
            bubble.setOrientation(LinearLayout.HORIZONTAL);
            bubble.setGravity(Gravity.CENTER_VERTICAL);
            bubble.setBackground(Glass.gradientGlass(this, 20f,
                    Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.09f), Glass.withAlpha(Glass.ACCENT, 0.07f), 0.5f),
                    Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.035f), Glass.withAlpha(Glass.ACCENT, 0.045f), 0.5f),
                    Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f));
            int pad = Glass.dpi(this, 14f);
            bubble.setPadding(pad, Glass.dpi(this, 10f), pad, Glass.dpi(this, 10f));
            TypingDotsView dots = new TypingDotsView(this);
            bubble.addView(dots, new LinearLayout.LayoutParams(Glass.dpi(this, 36f), Glass.dpi(this, 18f)));
            TextView label = Glass.text(this, "Thinking", 12f, Glass.MUTED, false);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelParams.leftMargin = Glass.dpi(this, 6f);
            bubble.addView(label, labelParams);
            row.addView(bubble);
            chatContainer.addView(row);
            thinkingRow = row;
            animateIn(row);
            scrollBottom();
        } else if (thinkingRow != null) {
            chatContainer.removeView(thinkingRow);
            thinkingRow = null;
        }
    }

    private TextView makeAssistantAvatar() {
        TextView avatar = Glass.text(this, "✦", 14f, Glass.ACCENT, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(Glass.glass(this, 14f, Glass.withAlpha(Glass.ACCENT, 0.16f),
                Glass.withAlpha(Glass.ACCENT, 0.36f), 1f));
        return avatar;
    }

    private void addWelcomeMessage() {
        String welcome = "**Hello — I'm Folio Agent.**\n\n"
                + "I work inside your notes with real tools:\n"
                + "- `search_news` — pull the latest headlines from Google News + Hacker News\n"
                + "- `web_search` & `fetch_url` — find and read pages across the web\n"
                + "- `create_website` — build a site with a live preview right here\n"
                + "- `write_file` · `read_file` · `list_files` — code in your workspace\n"
                + "- `ask_user` — ask you clear questions in an interactive question box\n\n"
                + "Pick a suggestion below or tell me what you want to build.";
        addAssistantMessage(welcome, false);
    }

    private void newChat() {
        if (running) return;
        if (engine != null) engine.clearHistory();
        chatContainer.removeAllViews();
        activeToolCard = null;
        thinkingRow = null;
        hasMessages = false;
        setStatus("Ready · " + AgentTools.definitions().size() + " tools", false);
        addWelcomeMessage();
    }

    // ------------------------------------------------------------- chat bubbles

    private void addUserMessage(String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = Glass.dpi(this, 12f);
        row.setLayoutParams(rowParams);

        TextView bubble = Glass.text(this, text, 14.5f, Glass.TEXT, false);
        bubble.setLineSpacing(0f, 1.22f);
        int padH = Glass.dpi(this, 15f);
        int padV = Glass.dpi(this, 11f);
        bubble.setPadding(padH, padV, padH, padV);
        bubble.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.78f));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                Glass.blend(Glass.withAlpha(Glass.ACCENT, 0.34f), Glass.withAlpha(0xFFFFFFFF, 0.09f), 0.25f),
                Glass.blend(Glass.withAlpha(Glass.ACCENT, 0.17f), Glass.withAlpha(0xFFFFFFFF, 0.035f), 0.25f)});
        bg.setCornerRadius(Glass.dp(this, 20f));
        bg.setStroke(Math.max(1, Glass.dpi(this, 1f)), Glass.withAlpha(Glass.ACCENT, 0.44f));
        bubble.setBackground(bg);
        row.addView(bubble);
        chatContainer.addView(row);
        animateIn(row);
        hasMessages = true;
        scrollBottom();
    }

    private void addAssistantMessage(String text, boolean withActions) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = Glass.dpi(this, 14f);
        row.setLayoutParams(rowParams);

        TextView avatar = makeAssistantAvatar();
        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(
                Glass.dpi(this, 28f), Glass.dpi(this, 28f));
        avatarParams.rightMargin = Glass.dpi(this, 8f);
        avatarParams.topMargin = Glass.dpi(this, 2f);
        row.addView(avatar, avatarParams);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.START);

        TextView bubble = Glass.text(this, "", 14.5f, Glass.TEXT, false);
        bubble.setLineSpacing(0f, 1.24f);
        int padH = Glass.dpi(this, 15f);
        int padV = Glass.dpi(this, 12f);
        bubble.setPadding(padH, padV, padH, padV);
        bubble.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.75f));
        bubble.setBackground(Glass.gradientGlass(this, 20f,
                Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.10f), Glass.withAlpha(Glass.ACCENT, 0.075f), 0.4f),
                Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.04f), Glass.withAlpha(Glass.ACCENT, 0.04f), 0.4f),
                Glass.withAlpha(0xFFFFFFFF, 0.13f), 1f));
        bubble.setText(MarkdownRenderer.render(text, Glass.ACCENT));
        column.addView(bubble);

        if (withActions) {
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            actionParams.topMargin = Glass.dpi(this, 7f);
            actions.setLayoutParams(actionParams);
            final String raw = text;
            TextView saveButton = Glass.smallButton(this,
                    activeNote != null ? "Append to note" : "Save as note", true);
            saveButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            saveButton.setOnTouchListener(pressScaleTouch(0.94f, 1.02f));
            saveButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (activeNote != null) appendToNote(raw);
                    else saveAsNewNote(raw);
                }
            });
            TextView copyButton = Glass.smallButton(this, "Copy", false);
            copyButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            copyButton.setOnTouchListener(pressScaleTouch(0.94f, 1.02f));
            copyButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText("Folio Agent reply", raw));
                    Toast.makeText(AgentActivity.this, "Copied", Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            saveParams.rightMargin = Glass.dpi(this, 6f);
            actions.addView(saveButton, saveParams);
            actions.addView(copyButton);
            actions.setAlpha(0f);
            actions.animate().alpha(1f).setStartDelay(150).setDuration(280).start();
            column.addView(actions);
        }

        row.addView(column, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        chatContainer.addView(row);
        animateIn(row);
        hasMessages = true;
        scrollBottom();
    }

    private void addErrorBubble(String message) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = Glass.dpi(this, 12f);
        row.setLayoutParams(rowParams);

        TextView badge = Glass.text(this, "!", 14f, Glass.DANGER, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Glass.circle(this, Glass.withAlpha(Glass.DANGER, 0.14f),
                Glass.withAlpha(Glass.DANGER, 0.40f), 1f));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                Glass.dpi(this, 28f), Glass.dpi(this, 28f));
        badgeParams.rightMargin = Glass.dpi(this, 8f);
        badgeParams.topMargin = Glass.dpi(this, 2f);
        row.addView(badge, badgeParams);

        TextView bubble = Glass.text(this, "Request failed: " + message, 13.5f, 0xFFFFD9D9, false);
        bubble.setLineSpacing(0f, 1.2f);
        int pad = Glass.dpi(this, 14f);
        bubble.setPadding(pad, Glass.dpi(this, 11f), pad, Glass.dpi(this, 11f));
        bubble.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.75f));
        bubble.setBackground(Glass.glass(this, 18f, Glass.withAlpha(Glass.DANGER, 0.10f),
                Glass.withAlpha(Glass.DANGER, 0.36f), 1f));
        row.addView(bubble);
        chatContainer.addView(row);
        animateIn(row);
        hasMessages = true;
    }

    private void animateIn(View view) {
        view.setAlpha(0f);
        view.setTranslationY(Glass.dp(this, 14f));
        view.setScaleX(0.96f);
        view.setScaleY(0.96f);
        view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(380).setInterpolator(new DecelerateInterpolator(1.8f)).start();
    }

    private void scrollBottom() {
        if (chatScroll == null) return;
        chatScroll.post(new Runnable() {
            @Override public void run() { chatScroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    // ----------------------------------------------------------- send/actions

    private void sendFromInput() {
        if (inputEdit == null) return;
        String prompt = inputEdit.getText().toString().trim();
        if (prompt.isEmpty()) return;
        sendPrompt(prompt);
    }

    private void sendPrompt(String rawPrompt) {
        if (running) return;
        if (keyStore.getKeys().isEmpty() || selectedKey == null || selectedKey.key == null
                || selectedKey.key.trim().isEmpty()) {
            chooseKey();
            return;
        }
        String prompt = rawPrompt.trim();
        if (prompt.isEmpty()) return;
        running = true;
        updateSendState();
        if (inputEdit != null) inputEdit.setText("");
        hideKeyboard();
        addUserMessage(prompt);
        setStatus("Thinking…", true);
        engine.setKey(selectedKey);
        engine.setSystemPrompt(buildSystemPrompt());
        boolean started = engine.send(prompt);
        if (!started) {
            running = false;
            updateSendState();
            setStatus("Ready · " + AgentTools.definitions().size() + " tools", false);
        }
    }

    private String buildSystemPrompt() {
        StringBuilder system = new StringBuilder();
        system.append("You are Folio Agent, a premium, practical developer assistant embedded in the Folio notes app. ")
                .append("Today is ").append(new java.text.SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.US)
                        .format(new java.util.Date())).append(". ")
                .append("You have real tools and should use them whenever they help:\n")
                .append("- Use search_news once with a focused query for any question about current events, latest news, recent releases or trends. It already returns a short CURATED top list (max 10, ranked for relevance, source authority and freshness) — never claim to have searched without calling the tool, and summarize only the best 3-6 stories with links instead of dumping every result.\n")
                .append("- Use web_search and fetch_url to find pages, documentation and articles, then read them before answering.\n")
                .append("- Use create_website when asked to make a site or web page; produce a polished, responsive, self-contained HTML page with strong visual design and optional CSS/JS. The user will get a live preview button.\n")
                .append("- Use write_file/read_file/list_files for code, scripts, configs, and project files in the workspace.\n")
                .append("- Use ask_user when requirements are genuinely ambiguous or when you need a decision from the user; offer 2-4 short options. Do not ask trivial questions.\n")
                .append("Format replies cleanly in Markdown: short paragraphs, bullet lists, fenced code blocks with language tags. Be concise but thorough. ")
                .append("After tools finish, summarize results and include key links or file paths when useful. Never invent facts from tools.");
        if (activeNote != null && noteIncluded) {
            String body = activeNote.body == null ? "" : activeNote.body;
            if (body.length() > 9000) body = body.substring(0, 9000) + "\n…[truncated]";
            system.append("\n\nNOTE TITLE: ").append(noteTitle(activeNote))
                    .append("\n---\n").append(body).append("\n---\n")
                    .append("Use this note as context when relevant.");
        }
        return system.toString();
    }

    private void appendToNote(String reply) {
        Note target = activeNote == null ? null : noteStore.find(activeNote.id);
        if (target == null) {
            saveAsNewNote(reply);
            return;
        }
        String body = target.body == null ? "" : target.body;
        target.body = body.isEmpty() ? reply : body + "\n\n" + reply;
        target.updatedAt = System.currentTimeMillis();
        if (!noteStore.saveNow()) {
            Toast.makeText(this, noteStore.getError() == null ? "Couldn't save note" : noteStore.getError(),
                    Toast.LENGTH_LONG).show();
            return;
        }
        activeNote = target;
        updateChips();
        Toast.makeText(this, "Added to note", Toast.LENGTH_SHORT).show();
    }

    private void saveAsNewNote(String reply) {
        Note created = noteStore.createNote();
        String title = "Agent note";
        String[] lines = reply.trim().split("\\r?\\n");
        if (lines.length > 0) {
            String first = lines[0].replaceAll("^#+\\s*", "").replaceAll("\\*\\*", "").trim();
            if (!first.isEmpty()) title = first.length() > 48 ? first.substring(0, 48).trim() + "…" : first;
        }
        created.title = title;
        created.body = reply;
        created.tint = "purple";
        created.updatedAt = System.currentTimeMillis();
        if (!noteStore.saveNow()) {
            Toast.makeText(this, noteStore.getError() == null ? "Couldn't save note" : noteStore.getError(),
                    Toast.LENGTH_LONG).show();
            return;
        }
        activeNote = created;
        noteId = created.id;
        updateChips();
        Toast.makeText(this, "Saved as a new note", Toast.LENGTH_SHORT).show();
    }

    // -------------------------------------------------------- selectors/info

    private void chooseKey() {
        keyStore.reload();
        if (selectedKey != null) selectedKey = keyStore.find(selectedKey.id);
        final List<ApiKey> keys = keyStore.getKeys();
        if (keys.isEmpty()) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("No API keys yet")
                    .setMessage("Add a provider key in the Key Vault, then come back to chat with the agent.")
                    .setPositiveButton("Open Key Vault", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) {
                            startActivity(new Intent(AgentActivity.this, VaultActivity.class));
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        final CharSequence[] items = new CharSequence[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            ApiKey key = keys.get(i);
            items[i] = key.label + " · " + ProviderClient.displayName(key.provider)
                    + " · " + ProviderClient.effectiveModel(key);
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Choose API key")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        selectedKey = keys.get(which);
                        if (engine != null) engine.setKey(selectedKey);
                        updateChips();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showToolsInfo() {
        StringBuilder builder = new StringBuilder();
        for (AgentData.ToolDef def : AgentTools.definitions()) {
            builder.append("• ").append(def.name).append("\n").append(def.description).append("\n\n");
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Folio Agent tools")
                .setMessage(builder.toString().trim())
                .setPositiveButton("Close", null)
                .show();
    }

    private String noteTitle(Note note) {
        if (note == null) return "Untitled";
        String title = note.title == null ? "" : note.title.trim();
        return title.isEmpty() ? "Untitled" : title;
    }

    private void hideKeyboard() {
        if (inputEdit == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputEdit.getWindowToken(), 0);
        inputEdit.clearFocus();
    }

    private static String toolTitle(String name) {
        if ("write_file".equals(name)) return "Writing file";
        if ("read_file".equals(name)) return "Reading file";
        if ("list_files".equals(name)) return "Listing workspace";
        if ("create_website".equals(name)) return "Building website";
        if ("ask_user".equals(name)) return "Asking you a question";
        if ("search_news".equals(name)) return "Searching latest news";
        if ("web_search".equals(name)) return "Searching the web";
        if ("fetch_url".equals(name)) return "Reading web page";
        return name;
    }

    private static String toolGlyph(String name) {
        if ("write_file".equals(name)) return "✎";
        if ("read_file".equals(name)) return "▤";
        if ("list_files".equals(name)) return "≡";
        if ("create_website".equals(name)) return "</>";
        if ("ask_user".equals(name)) return "?";
        if ("search_news".equals(name)) return "◉";
        if ("web_search".equals(name)) return "⌕";
        if ("fetch_url".equals(name)) return "↧";
        return "•";
    }

    private static String toolActiveStatus(String name) {
        if ("search_news".equals(name)) return "Scanning the latest news…";
        if ("web_search".equals(name)) return "Searching the web…";
        if ("fetch_url".equals(name)) return "Reading a web page…";
        if ("create_website".equals(name)) return "Designing your website…";
        if ("write_file".equals(name)) return "Writing to workspace…";
        if ("ask_user".equals(name)) return "Preparing a question…";
        return "Running " + name + "…";
    }

    // ---------------------------------------------------------- tool card view

    private class ToolCardView {
        final LinearLayout root;
        final TextView badge;
        final TextView title;
        final TextView subtitle;
        final TextView status;
        final TextView check;
        final AgentSpinnerView spinner;
        final LinearLayout extraContainer;
        final String name;

        ToolCardView(Context context, String name, String argsJson) {
            this.name = name;
            root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackground(Glass.gradientGlass(context, 20f,
                    Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.09f), Glass.withAlpha(Glass.ACCENT, 0.085f), 0.5f),
                    Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.03f), Glass.withAlpha(Glass.ACCENT, 0.04f), 0.5f),
                    Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f));
            int pad = Glass.dpi(context, 14f);
            root.setPadding(pad, pad, pad, pad);

            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);

            badge = Glass.text(context, toolGlyph(name), "create_website".equals(name) ? 10f : 13f,
                    Glass.ACCENT, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Glass.circle(context, Glass.withAlpha(Glass.ACCENT, 0.14f),
                    Glass.withAlpha(Glass.ACCENT, 0.32f), 1f));
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                    Glass.dpi(context, 30f), Glass.dpi(context, 30f));
            badgeParams.rightMargin = Glass.dpi(context, 10f);
            header.addView(badge, badgeParams);

            LinearLayout titles = new LinearLayout(context);
            titles.setOrientation(LinearLayout.VERTICAL);
            title = Glass.text(context, toolTitle(name), 13.5f, Glass.TEXT, true);
            titles.addView(title);
            subtitle = Glass.text(context, describeArgs(name, argsJson), 11.5f, Glass.DIM, false);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subParams.topMargin = Glass.dpi(context, 2f);
            titles.addView(subtitle, subParams);
            header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            spinner = new AgentSpinnerView(context);
            LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
                    Glass.dpi(context, 20f), Glass.dpi(context, 20f));
            spinnerParams.leftMargin = Glass.dpi(context, 8f);
            header.addView(spinner, spinnerParams);

            check = Glass.text(context, "✓", 16f, Glass.ACCENT, true);
            check.setVisibility(View.GONE);
            LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            checkParams.leftMargin = Glass.dpi(context, 8f);
            header.addView(check, checkParams);

            root.addView(header);

            status = Glass.text(context, "Working…", 12f, Glass.MUTED, false);
            LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            statusParams.topMargin = Glass.dpi(context, 9f);
            statusParams.leftMargin = Glass.dpi(context, 40f);
            root.addView(status, statusParams);

            extraContainer = new LinearLayout(context);
            extraContainer.setOrientation(LinearLayout.VERTICAL);
            root.addView(extraContainer);
        }

        void complete(String output, boolean ok) {
            spinner.setVisibility(View.GONE);
            check.setVisibility(View.VISIBLE);
            check.setText(ok ? "✓" : "!");
            check.setTextColor(ok ? Glass.ACCENT : Glass.DANGER);
            if (!ok) {
                badge.setTextColor(Glass.DANGER);
                badge.setBackground(Glass.circle(AgentActivity.this, Glass.withAlpha(Glass.DANGER, 0.12f),
                        Glass.withAlpha(Glass.DANGER, 0.32f), 1f));
            }
            String summary = summarizeTool(name, output, ok);
            status.setText(summary);
            status.setTextColor(ok ? Glass.TEXT_BODY : Glass.DANGER);
            try {
                JSONObject obj = new JSONObject(output);
                if ("create_website".equals(name) && ok) {
                    String path = obj.optString("previewPath", obj.optString("path", ""));
                    String siteTitle = obj.optString("title", "Website");
                    addWebsitePreview(siteTitle, path);
                } else if (("write_file".equals(name)) && ok) {
                    String path = obj.optString("path", "");
                    if (path.toLowerCase(Locale.US).endsWith(".html")) {
                        addOpenPreviewButton(path, path);
                    }
                } else if ("list_files".equals(name) && ok) {
                    // Nothing extra; the summary already states the count.
                }
            } catch (Exception ignored) {}
        }

        private void addOpenPreviewButton(final String path, final String title) {
            TextView open = Glass.smallButton(AgentActivity.this, "Open preview ↗", true);
            open.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openPreview(path, title); }
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = Glass.dpi(AgentActivity.this, 10f);
            params.leftMargin = Glass.dpi(AgentActivity.this, 40f);
            extraContainer.addView(open, params);
        }

        private void addWebsitePreview(final String siteTitle, final String path) {
            LinearLayout wrap = new LinearLayout(AgentActivity.this);
            wrap.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams wrapParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wrapParams.topMargin = Glass.dpi(AgentActivity.this, 12f);
            wrap.setLayoutParams(wrapParams);

            SiteThumbView thumb = new SiteThumbView(AgentActivity.this, siteTitle, Glass.ACCENT, Glass.ACCENT_FG);
            wrap.addView(thumb, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Glass.dpi(AgentActivity.this, 118f)));

            LinearLayout footer = new LinearLayout(AgentActivity.this);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            footerParams.topMargin = Glass.dpi(AgentActivity.this, 9f);
            wrap.addView(footer, footerParams);

            TextView pathView = Glass.text(AgentActivity.this, path, 10.5f, Glass.DIM, false);
            pathView.setTypeface(Typeface.MONOSPACE);
            pathView.setSingleLine(true);
            pathView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            footer.addView(pathView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView open = Glass.smallButton(AgentActivity.this, "Open live preview ↗", true);
            open.setOnTouchListener(pressScaleTouch(0.94f, 1.02f));
            open.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openPreview(path, siteTitle); }
            });
            LinearLayout.LayoutParams openParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            openParams.leftMargin = Glass.dpi(AgentActivity.this, 8f);
            footer.addView(open, openParams);

            extraContainer.addView(wrap);
            wrap.setAlpha(0f);
            wrap.setTranslationY(Glass.dp(AgentActivity.this, 10f));
            wrap.animate().alpha(1f).translationY(0f).setDuration(360)
                    .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
    }

    private void openPreview(String path, String title) {
        Intent intent = new Intent(this, WebPreviewActivity.class);
        intent.putExtra(WebPreviewActivity.EXTRA_PATH, path);
        intent.putExtra(WebPreviewActivity.EXTRA_TITLE, title);
        startActivity(intent);
    }

    private static String describeArgs(String name, String argsJson) {
        try {
            JSONObject args = new JSONObject(argsJson == null || argsJson.trim().isEmpty() ? "{}" : argsJson);
            String text;
            if ("write_file".equals(name) || "read_file".equals(name)) text = args.optString("path", "");
            else if ("create_website".equals(name)) text = args.optString("title", "website");
            else if ("search_news".equals(name) || "web_search".equals(name)) text = "\"" + args.optString("query", "") + "\"";
            else if ("fetch_url".equals(name)) text = args.optString("url", "");
            else if ("ask_user".equals(name)) text = args.optString("question", "");
            else if ("list_files".equals(name)) text = "workspace";
            else text = argsJson;
            if (text.length() > 86) text = text.substring(0, 86) + "…";
            return text;
        } catch (Exception e) {
            return "";
        }
    }

    private static String summarizeTool(String name, String output, boolean ok) {
        try {
            JSONObject obj = new JSONObject(output == null ? "{}" : output);
            if (!ok || !obj.optBoolean("ok", ok)) {
                String err = obj.optString("error", "Something went wrong");
                return "Failed · " + err;
            }
            if ("write_file".equals(name)) {
                return "Saved " + obj.optString("path", "file") + "  ·  " + formatSize(obj.optLong("bytes", 0));
            }
            if ("read_file".equals(name)) return "Read " + obj.optString("path", "file");
            if ("list_files".equals(name)) {
                JSONArray files = obj.optJSONArray("files");
                int count = files == null ? 0 : files.length();
                return count + (count == 1 ? " file in workspace" : " files in workspace");
            }
            if ("create_website".equals(name)) {
                return "Built " + obj.optString("path", "website") + "  ·  " + formatSize(obj.optLong("bytes", 0));
            }
            if ("search_news".equals(name)) {
                JSONArray results = obj.optJSONArray("results");
                int count = results == null ? 0 : results.length();
                return count + (count == 1 ? " top story curated" : " top stories curated");
            }
            if ("web_search".equals(name)) {
                JSONArray results = obj.optJSONArray("results");
                int count = results == null ? 0 : results.length();
                return count + (count == 1 ? " web result found" : " web results found");
            }
            if ("fetch_url".equals(name)) {
                String title = obj.optString("title", "");
                return title.isEmpty() ? "Page read" : "Read · " + title;
            }
            if ("ask_user".equals(name)) {
                String answer = obj.optString("answer", "");
                return answer.isEmpty() ? "Answered" : "Answer · " + answer;
            }
            return "Done";
        } catch (Exception e) {
            return ok ? "Done" : "Failed";
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
    }

    // --------------------------------------------------------- question box view

    private interface QuestionAnswer {
        void onAnswer(String answer);
    }

    private class QuestionCardView {
        final LinearLayout root;
        final QuestionAnswer callback;
        final List<TextView> optionViews = new ArrayList<>();
        EditText customEdit;
        TextView sendButton;
        boolean answered = false;

        QuestionCardView(Context context, String question, List<String> options, final QuestionAnswer callback) {
            this.callback = callback;
            root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackground(Glass.gradientGlass(context, 22f,
                    Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.10f), Glass.withAlpha(Glass.ACCENT, 0.18f), 0.55f),
                    Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.04f), Glass.withAlpha(Glass.ACCENT, 0.08f), 0.55f),
                    Glass.withAlpha(Glass.ACCENT, 0.34f), 1f));
            int pad = Glass.dpi(context, 16f);
            root.setPadding(pad, pad, pad, pad);

            TextView eyebrow = Glass.text(context, "AGENT QUESTION", 10f, Glass.ACCENT, true);
            eyebrow.setLetterSpacing(0.10f);
            root.addView(eyebrow);

            TextView questionView = Glass.text(context, question, 15.5f, Glass.TEXT, true);
            questionView.setLineSpacing(0f, 1.22f);
            LinearLayout.LayoutParams qParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            qParams.topMargin = Glass.dpi(context, 7f);
            root.addView(questionView, qParams);

            for (final String option : options) {
                final TextView optionView = Glass.text(context, option, 13.5f, 0xFFE8E8F2, false);
                optionView.setPadding(Glass.dpi(context, 13f), Glass.dpi(context, 11f),
                        Glass.dpi(context, 13f), Glass.dpi(context, 11f));
                optionView.setBackground(Glass.ripple(Glass.glass(context, 14f,
                        Glass.withAlpha(0xFFFFFFFF, 0.06f), Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f),
                        Glass.withAlpha(Glass.ACCENT, 0.25f)));
                optionView.setClickable(true);
                optionView.setOnTouchListener(pressScaleTouch(0.97f, 1f));
                LinearLayout.LayoutParams optParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                optParams.topMargin = Glass.dpi(context, 8f);
                root.addView(optionView, optParams);
                optionViews.add(optionView);
                optionView.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (answered) return;
                        selectOption(optionView);
                        submit(option);
                    }
                });
            }

            LinearLayout customRow = new LinearLayout(context);
            customRow.setOrientation(LinearLayout.HORIZONTAL);
            customRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = Glass.dpi(context, 10f);
            root.addView(customRow, rowParams);

            customEdit = Glass.input(context, "Type your own answer…", true);
            customEdit.setBackground(Glass.glass(context, 14f, Glass.withAlpha(0xFFFFFFFF, 0.055f),
                    Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f));
            customEdit.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            customEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                    submitCustom();
                    return true;
                }
            });
            customRow.addView(customEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            sendButton = Glass.smallButton(context, "Send", true);
            sendButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { submitCustom(); }
            });
            LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sendParams.leftMargin = Glass.dpi(context, 8f);
            customRow.addView(sendButton, sendParams);
        }

        private void selectOption(TextView selected) {
            for (TextView optionView : optionViews) {
                optionView.setBackground(Glass.glass(AgentActivity.this, 14f,
                        Glass.withAlpha(0xFFFFFFFF, 0.06f), Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f));
            }
            if (selected != null) {
                selected.setBackground(Glass.glass(AgentActivity.this, 14f,
                        Glass.withAlpha(Glass.ACCENT, 0.20f), Glass.withAlpha(Glass.ACCENT, 0.55f), 1.2f));
            }
        }

        private void submitCustom() {
            if (answered || customEdit == null) return;
            String value = customEdit.getText().toString().trim();
            if (value.isEmpty()) return;
            selectOption(null);
            submit(value);
        }

        private void submit(String answer) {
            if (answered) return;
            answered = true;
            for (TextView optionView : optionViews) {
                optionView.setEnabled(false);
                optionView.setAlpha(0.55f);
            }
            if (customEdit != null) {
                customEdit.setEnabled(false);
                customEdit.setAlpha(0.55f);
                customEdit.clearFocus();
            }
            if (sendButton != null) {
                sendButton.setEnabled(false);
                sendButton.setAlpha(0.5f);
            }
            TextView done = Glass.text(AgentActivity.this, "Answered  ✓", 11.5f, Glass.ACCENT, true);
            LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            doneParams.topMargin = Glass.dpi(AgentActivity.this, 10f);
            root.addView(done, doneParams);
            hideKeyboard();
            callback.onAnswer(answer);
        }
    }
}
