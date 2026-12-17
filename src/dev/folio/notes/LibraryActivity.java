package dev.folio.notes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Archive and Recycle Bin screens with restore, delete-forever, and 30-day auto-purge info. */
public class LibraryActivity extends Activity {
    public static final String EXTRA_MODE = "mode";
    public static final String MODE_ARCHIVE = "archive";
    public static final String MODE_TRASH = "trash";

    private NoteStore store;
    private String mode;
    private String themeId;
    private FrameLayout root;
    private ScrollView scroll;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Glass.applyTheme(this);
        themeId = Glass.THEME_ID;
        Glass.styleWindow(this);
        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (!MODE_TRASH.equals(mode)) mode = MODE_ARCHIVE;
        store = new NoteStore(getFilesDir(), false);

        root = new FrameLayout(this);
        root.addView(new Glass.AuroraBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dpi(this, 18f);
        content.setPadding(pad, Glass.dpi(this, 14f), pad, Glass.dpi(this, 26f));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String current = FolioTheme.currentId(this);
        if (themeId != null && !themeId.equals(current)) {
            Glass.applyTheme(this);
            themeId = Glass.THEME_ID;
            recreate();
        }
    }

    private void render() {
        content.removeAllViews();
        content.addView(buildTopBar());
        List<Note> notes = MODE_TRASH.equals(mode) ? store.trashedNotes() : store.archivedNotes();
        if (notes.isEmpty()) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Glass.cardBackground(this, 22f));
            int p = Glass.dpi(this, 18f);
            card.setPadding(p, p, p, p);
            TextView title = Glass.text(this, MODE_TRASH.equals(mode) ? "Recycle Bin is empty" : "Nothing archived",
                    18f, Glass.TEXT, true);
            card.addView(title);
            TextView body = Glass.text(this, MODE_TRASH.equals(mode)
                            ? "Deleted notes rest here for 30 days and are then removed automatically. You can restore them any time before that."
                            : "Archive finished notes to keep them out of your main feed without deleting anything.",
                    13.5f, Glass.MUTED, false);
            body.setLineSpacing(0f, 1.2f);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.topMargin = Glass.dpi(this, 8f);
            card.addView(body, bp);
            content.addView(card);
            return;
        }
        for (Note note : notes) content.addView(buildNoteCard(note));
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.bottomMargin = Glass.dpi(this, 18f);
        bar.setLayoutParams(barParams);

        TextView back = Glass.text(this, "‹", 28f, Glass.TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        int size = Glass.dpi(this, 40f);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(size, size);
        bp.rightMargin = Glass.dpi(this, 12f);
        bar.addView(back, bp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        boolean trash = MODE_TRASH.equals(mode);
        List<Note> notes = trash ? store.trashedNotes() : store.archivedNotes();
        TextView title = Glass.text(this, trash ? "Recycle Bin" : "Archive", 25f, Glass.TEXT, true);
        title.setLetterSpacing(-0.01f);
        titles.addView(title);
        TextView sub = Glass.text(this, (trash ? notes.size() + (notes.size() == 1 ? " note · auto-purge after 30 days" : " notes · auto-purge after 30 days")
                        : notes.size() + (notes.size() == 1 ? " archived note" : " archived notes")),
                12f, Glass.MUTED, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Glass.dpi(this, 4f);
        titles.addView(sub, sp);
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return bar;
    }

    private View buildNoteCard(final Note note) {
        boolean trash = MODE_TRASH.equals(mode);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Glass.cardBackground(this, 22f));
        int p = Glass.dpi(this, 16f);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = Glass.dpi(this, 12f);
        card.setLayoutParams(cardParams);

        TextView title = Glass.text(this, noteTitle(note), 16f, Glass.TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(title);

        String preview = note.body == null ? "" : note.body.replaceAll("\\s+", " ").trim();
        if (preview.length() > 130) preview = preview.substring(0, 130) + "…";
        if (!preview.isEmpty()) {
            TextView body = Glass.text(this, preview, 13f, Glass.MUTED, false);
            body.setLineSpacing(0f, 1.15f);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.topMargin = Glass.dpi(this, 6f);
            card.addView(body, bp);
        }

        TextView meta = Glass.text(this,
                (trash ? "Deleted " + simpleDate(note.trashedAt) : "Archived · edited " + simpleDate(note.updatedAt))
                        + (note.kind != null && !"text".equals(note.kind) ? "  ·  " + note.kind : ""),
                11.5f, Glass.DIM, false);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mp.topMargin = Glass.dpi(this, 8f);
        card.addView(meta, mp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.topMargin = Glass.dpi(this, 12f);
        card.addView(actions, ap);

        TextView primary = Glass.smallButton(this, trash ? "Restore" : "Unarchive", true);
        primary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (trash) {
                    note.trashedAt = 0;
                    note.updatedAt = System.currentTimeMillis();
                    store.sortNotes();
                    store.saveNow();
                    Toast.makeText(LibraryActivity.this, "Restored to notes", Toast.LENGTH_SHORT).show();
                } else {
                    note.archived = false;
                    note.updatedAt = System.currentTimeMillis();
                    store.sortNotes();
                    store.saveNow();
                    Toast.makeText(LibraryActivity.this, "Moved back to notes", Toast.LENGTH_SHORT).show();
                }
                render();
            }
        });
        actions.addView(primary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView secondary = Glass.smallButton(this, trash ? "Delete forever" : "Move to Trash", false);
        if (trash) secondary.setTextColor(Glass.DANGER);
        secondary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (trash) confirmDelete(note);
                else {
                    note.archived = false;
                    note.trashedAt = System.currentTimeMillis();
                    note.updatedAt = System.currentTimeMillis();
                    store.sortNotes();
                    store.saveNow();
                    Toast.makeText(LibraryActivity.this, "Moved to Recycle Bin", Toast.LENGTH_SHORT).show();
                    render();
                }
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sp.leftMargin = Glass.dpi(this, 8f);
        actions.addView(secondary, sp);
        return card;
    }

    private void confirmDelete(final Note note) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Delete forever?")
                .setMessage("“" + noteTitle(note) + "” will be permanently removed. This can't be undone.")
                .setPositiveButton("Delete forever", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        store.deletePermanently(note.id);
                        store.saveNow();
                        Toast.makeText(LibraryActivity.this, "Deleted permanently", Toast.LENGTH_SHORT).show();
                        render();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String noteTitle(Note note) {
        if (note == null || note.title == null || note.title.trim().isEmpty()) return "Untitled";
        return note.title.trim();
    }

    private static String simpleDate(long ms) {
        if (ms <= 0) return "—";
        return new java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault()).format(new java.util.Date(ms));
    }
}
