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
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** In-app agent chat that uses a saved API key and can read or update the active note. */
public class AgentActivity extends Activity {
    public static final String EXTRA_NOTE_ID = "note_id";

    private ApiKeyStore keyStore;
    private NoteStore noteStore;
    private Note activeNote;
    private String noteId;
    private ApiKey selectedKey;
    private boolean sending = false;
    private String themeId;

    private TextView keySelector;
    private TextView contextTitle;
    private TextView contextPreview;
    private CheckBox includeNoteCheck;
    private LinearLayout chatContainer;
    private ScrollView chatScroll;
    private EditText inputEdit;
    private TextView sendButton;
    private final List<ProviderClient.Message> history = new ArrayList<>();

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
        List<ApiKey> keys = keyStore.getKeys();
        if (!keys.isEmpty()) selectedKey = keys.get(0);

        FrameLayout root = new FrameLayout(this);
        root.addView(new Glass.AuroraBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int side = Glass.dpi(this, 16f);
        column.setPadding(side, Glass.dpi(this, 12f), side, 0);

        column.addView(buildTopBar());
        column.addView(buildKeySelector());
        if (activeNote != null) column.addView(buildContextCard());
        column.addView(buildQuickPrompts());

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.setVerticalScrollBarEnabled(false);
        chatScroll.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        chatContainer = new LinearLayout(this);
        chatContainer.setOrientation(LinearLayout.VERTICAL);
        int chatPadTop = Glass.dpi(this, 6f);
        int chatPadBottom = Glass.dpi(this, 8f);
        chatContainer.setPadding(0, chatPadTop, 0, chatPadBottom);
        chatScroll.addView(chatContainer, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        column.addView(chatScroll, scrollParams);

        column.addView(buildInputRow());
        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        updateKeySelector();
        addBubble("assistant",
                "Hi — I'm your in-app agent. Pick a saved key above, optionally include this note as context, "
                        + "then ask me to summarize, explain code, draft docs, or fix a bug.", false);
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
        updateKeySelector();
        if (noteId != null) {
            noteStore.reload();
            Note refreshed = noteStore.find(noteId);
            if (refreshed != null) activeNote = refreshed;
            refreshContextCard();
        }
    }

    @Override
    public void onBackPressed() {
        hideKeyboard();
        super.onBackPressed();
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.bottomMargin = Glass.dpi(this, 12f);
        bar.setLayoutParams(barParams);

        TextView back = Glass.text(this, "‹", 28f, Glass.TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        int size = Glass.dpi(this, 40f);
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(size, size);
        backParams.rightMargin = Glass.dpi(this, 12f);
        back.setLayoutParams(backParams);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = Glass.text(this, "Folio Agent", 25f, Glass.TEXT, true);
        title.setLetterSpacing(-0.01f);
        titles.addView(title);
        TextView subtitle = Glass.text(this, "Your key · your model · your notes", 12f, Glass.MUTED, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = Glass.dpi(this, 4f);
        titles.addView(subtitle, subParams);
        bar.addView(titles, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    private View buildKeySelector() {
        keySelector = Glass.text(this, "Choose an API key ▾", 13.5f, Glass.TEXT, true);
        keySelector.setGravity(Gravity.CENTER_VERTICAL);
        keySelector.setSingleLine(true);
        keySelector.setEllipsize(android.text.TextUtils.TruncateAt.END);
        keySelector.setPadding(Glass.dpi(this, 14f), Glass.dpi(this, 11f),
                Glass.dpi(this, 14f), Glass.dpi(this, 11f));
        keySelector.setBackground(Glass.ripple(Glass.glass(this, 16f,
                Glass.withAlpha(Glass.ACCENT, 0.10f), Glass.withAlpha(Glass.ACCENT, 0.28f), 1f),
                Glass.withAlpha(Glass.ACCENT, 0.22f)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = Glass.dpi(this, 10f);
        keySelector.setLayoutParams(params);
        keySelector.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { chooseKey(); }
        });
        return keySelector;
    }

    private View buildContextCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Glass.cardBackground(this, 18f));
        int pad = Glass.dpi(this, 12f);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = Glass.dpi(this, 10f);
        card.setLayoutParams(cardParams);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Glass.text(this, "NOTE CONTEXT", 10f, Glass.ACCENT, true);
        label.setLetterSpacing(0.09f);
        top.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        includeNoteCheck = new CheckBox(this);
        includeNoteCheck.setText("Include");
        includeNoteCheck.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        includeNoteCheck.setTextColor(Glass.MUTED);
        includeNoteCheck.setChecked(true);
        includeNoteCheck.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{Glass.ACCENT, 0xFF8F8FA3}));
        top.addView(includeNoteCheck);
        card.addView(top);

        contextTitle = Glass.text(this, noteTitle(activeNote), 14f, Glass.TEXT, true);
        contextTitle.setSingleLine(true);
        contextTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = Glass.dpi(this, 2f);
        card.addView(contextTitle, titleParams);

        contextPreview = Glass.text(this, previewText(activeNote), 11.5f, Glass.DIM, false);
        contextPreview.setMaxLines(2);
        contextPreview.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        previewParams.topMargin = Glass.dpi(this, 4f);
        card.addView(contextPreview, previewParams);
        return card;
    }

    private void refreshContextCard() {
        if (contextTitle != null && activeNote != null) {
            contextTitle.setText(noteTitle(activeNote));
            contextPreview.setText(previewText(activeNote));
        }
    }

    private String noteTitle(Note note) {
        if (note == null) return "Untitled";
        String title = note.title == null ? "" : note.title.trim();
        return title.isEmpty() ? "Untitled" : title;
    }

    private String previewText(Note note) {
        if (note == null || note.body == null) return "";
        String flat = note.body.replaceAll("\\s+", " ").trim();
        if (flat.length() > 140) flat = flat.substring(0, 140) + "…";
        return flat.isEmpty() ? "Empty note" : flat;
    }

    private View buildQuickPrompts() {
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] prompts = {"Summarize note", "Improve writing", "Find TODOs", "Explain code", "Write README"};
        for (final String prompt : prompts) {
            TextView chip = Glass.chip(this, prompt);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { sendPrompt(prompt); }
            });
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chipParams.rightMargin = Glass.dpi(this, 8f);
            row.addView(chip, chipParams);
        }
        scroller.addView(row);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = Glass.dpi(this, 4f);
        scroller.setLayoutParams(params);
        return scroller;
    }

    private View buildInputRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        int padTop = Glass.dpi(this, 8f);
        int padBottom = Glass.dpi(this, 12f);
        row.setPadding(0, padTop, 0, padBottom);

        inputEdit = Glass.input(this, "Ask Folio Agent…", false);
        inputEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        inputEdit.setMinLines(1);
        inputEdit.setMaxLines(4);
        inputEdit.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        inputEdit.setBackground(Glass.glass(this, 22f, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f));
        int ip = Glass.dpi(this, 14f);
        inputEdit.setPadding(ip, Glass.dpi(this, 10f), ip, Glass.dpi(this, 10f));
        row.addView(inputEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sendButton = Glass.text(this, "↑", 24f, Glass.ACCENT_FG, true);
        sendButton.setGravity(Gravity.CENTER);
        int size = Glass.dpi(this, 44f);
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(size, size);
        sendParams.leftMargin = Glass.dpi(this, 8f);
        sendButton.setLayoutParams(sendParams);
        sendButton.setBackground(Glass.ripple(Glass.circle(this, Glass.ACCENT, 0, 0),
                Glass.withAlpha(0xFFFFFFFF, 0.35f)));
        sendButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sendFromInput(); }
        });
        row.addView(sendButton);
        return row;
    }

    private void updateKeySelector() {
        if (keySelector == null) return;
        if (selectedKey != null) {
            keySelector.setText(selectedKey.label + "  ·  " + ProviderClient.displayName(selectedKey.provider)
                    + "  ·  " + ProviderClient.effectiveModel(selectedKey) + "  ▾");
        } else if (keyStore.getKeys().isEmpty()) {
            keySelector.setText("＋ Add an API key to start  ▾");
        } else {
            keySelector.setText("Choose an API key  ▾");
        }
    }

    private void chooseKey() {
        keyStore.reload();
        if (selectedKey != null) selectedKey = keyStore.find(selectedKey.id);
        final List<ApiKey> keys = keyStore.getKeys();
        if (keys.isEmpty()) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("No API keys yet")
                    .setMessage("Add a provider key in the Key Vault, then come back to chat with the agent.")
                    .setPositiveButton("Open Vault", new DialogInterface.OnClickListener() {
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
                        updateKeySelector();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private LinearLayout addBubble(String role, String text, boolean withActions) {
        boolean user = "user".equals(role);
        boolean error = "error".equals(role);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(user ? Gravity.END : Gravity.START);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = Glass.dpi(this, 10f);
        row.setLayoutParams(rowParams);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(user ? Gravity.END : Gravity.START);
        int maxBubbleW = (int) (getResources().getDisplayMetrics().widthPixels * 0.82f);

        final TextView bubble = Glass.text(this, text, 14f, error ? 0xFFFFD9D9 : Glass.TEXT, false);
        bubble.setLineSpacing(0f, 1.22f);
        bubble.setTextIsSelectable(true);
        int pad = Glass.dpi(this, 14f);
        bubble.setPadding(pad, Glass.dpi(this, 11f), pad, Glass.dpi(this, 11f));
        bubble.setMaxWidth(maxBubbleW);
        if (user) {
            bubble.setBackground(Glass.glass(this, 18f, Glass.withAlpha(Glass.ACCENT, 0.16f),
                    Glass.withAlpha(Glass.ACCENT, 0.38f), 1f));
        } else if (error) {
            bubble.setBackground(Glass.glass(this, 18f, Glass.withAlpha(Glass.DANGER, 0.10f),
                    Glass.withAlpha(Glass.DANGER, 0.35f), 1f));
        } else {
            bubble.setBackground(Glass.cardBackground(this, 18f));
        }
        column.addView(bubble);

        if (withActions && !user && !error) {
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            actionParams.topMargin = Glass.dpi(this, 6f);
            actions.setLayoutParams(actionParams);
            final String reply = text;
            TextView saveButton = Glass.smallButton(this,
                    activeNote != null ? "Append to note" : "Save as note", true);
            saveButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (activeNote != null) appendToNote(reply);
                    else saveAsNewNote(reply);
                }
            });
            TextView copyButton = Glass.smallButton(this, "Copy", false);
            copyButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText("Folio Agent reply", reply));
                    Toast.makeText(AgentActivity.this, "Copied", Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            saveParams.rightMargin = Glass.dpi(this, 6f);
            actions.addView(saveButton, saveParams);
            actions.addView(copyButton);
            column.addView(actions);
        }

        row.addView(column, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bubble.setAlpha(0f);
        bubble.setTranslationY(Glass.dp(this, 8f));
        bubble.animate().alpha(1f).translationY(0f).setDuration(240).start();
        chatContainer.addView(row);
        scrollChat();
        return row;
    }

    private void scrollChat() {
        if (chatScroll == null) return;
        chatScroll.post(new Runnable() {
            @Override public void run() { chatScroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private void sendFromInput() {
        if (inputEdit == null) return;
        String prompt = inputEdit.getText().toString().trim();
        if (prompt.isEmpty()) return;
        sendPrompt(prompt);
    }

    private void sendPrompt(String prompt) {
        if (sending) return;
        if (keyStore.getKeys().isEmpty() || selectedKey == null || selectedKey.key == null
                || selectedKey.key.trim().isEmpty()) {
            chooseKey();
            return;
        }
        String trimmed = prompt.trim();
        if (trimmed.isEmpty()) return;
        sending = true;
        if (sendButton != null) {
            sendButton.setEnabled(false);
            sendButton.setAlpha(0.5f);
        }
        if (inputEdit != null) inputEdit.setText("");
        hideKeyboard();

        addBubble("user", trimmed, false);
        history.add(new ProviderClient.Message("user", trimmed));
        final LinearLayout thinking = addBubble("assistant", "Thinking…", false);

        StringBuilder system = new StringBuilder();
        system.append("You are Folio Agent, a concise, practical developer assistant embedded in a notes app. ")
                .append("Answer clearly and directly. Use plain text or Markdown code blocks when helpful. ")
                .append("Never invent details that are not in the note.");
        if (activeNote != null && includeNoteCheck != null && includeNoteCheck.isChecked()) {
            String body = activeNote.body == null ? "" : activeNote.body;
            if (body.length() > 9000) body = body.substring(0, 9000) + "\n…[truncated]";
            system.append("\n\nNOTE TITLE: ").append(noteTitle(activeNote))
                    .append("\n---\n").append(body).append("\n---\n")
                    .append("Use this note as context when it is relevant to the request.");
        }

        final List<ProviderClient.Message> snapshot = new ArrayList<>(history);
        ProviderClient.chat(selectedKey, system.toString(), snapshot, new ProviderClient.ChatCallback() {
            @Override public void done(boolean ok, String text, String error) {
                if (thinking != null) chatContainer.removeView(thinking);
                sending = false;
                if (sendButton != null) {
                    sendButton.setEnabled(true);
                    sendButton.setAlpha(1f);
                }
                if (ok) {
                    history.add(new ProviderClient.Message("assistant", text));
                    addBubble("assistant", text.trim(), true);
                } else {
                    if (!history.isEmpty() && "user".equals(history.get(history.size() - 1).role)) {
                        history.remove(history.size() - 1);
                    }
                    addBubble("error", "Request failed: " + error, false);
                }
                scrollChat();
            }
        });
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
        refreshContextCard();
        Toast.makeText(this, "Added to note", Toast.LENGTH_SHORT).show();
    }

    private void saveAsNewNote(String reply) {
        Note created = noteStore.createNote();
        String title = "Agent note";
        String[] lines = reply.trim().split("\\r?\\n");
        if (lines.length > 0) {
            String first = lines[0].replaceAll("^#+\\s*", "").trim();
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
        refreshContextCard();
        Toast.makeText(this, "Saved as a new note", Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        if (inputEdit == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputEdit.getWindowToken(), 0);
        inputEdit.clearFocus();
    }
}
