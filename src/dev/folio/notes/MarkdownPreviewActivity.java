package dev.folio.notes;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Markdown preview for a note, rendered with Folio's Markdown span renderer. */
public class MarkdownPreviewActivity extends Activity {
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_BODY = "body";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Glass.applyTheme(this);
        Glass.styleWindow(this);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String body = getIntent().getStringExtra(EXTRA_BODY);
        if (title == null || title.trim().isEmpty()) title = "Untitled";
        if (body == null) body = "";

        FrameLayout root = new FrameLayout(this);
        root.addView(new Glass.AuroraBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dpi(this, 16f);
        column.setPadding(pad, Glass.dpi(this, 12f), pad, Glass.dpi(this, 18f));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.bottomMargin = Glass.dpi(this, 14f);
        bar.setLayoutParams(bp);

        TextView back = Glass.text(this, "‹", 28f, Glass.TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        int size = Glass.dpi(this, 40f);
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(size, size);
        backParams.rightMargin = Glass.dpi(this, 10f);
        bar.addView(back, backParams);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = Glass.text(this, "MARKDOWN PREVIEW", 9.5f, Glass.ACCENT, true);
        eyebrow.setLetterSpacing(0.10f);
        titles.addView(eyebrow);
        TextView titleView = Glass.text(this, title, 17f, Glass.TEXT, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Glass.dpi(this, 3f);
        titles.addView(titleView, tp);
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final String raw = body;
        final String noteTitle = title;
        TextView copy = Glass.text(this, "⧉", 18f, Glass.TEXT, true);
        copy.setGravity(Gravity.CENTER);
        copy.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(size, size);
        cp.leftMargin = Glass.dpi(this, 8f);
        bar.addView(copy, cp);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText(noteTitle, raw));
                Toast.makeText(MarkdownPreviewActivity.this, "Note copied", Toast.LENGTH_SHORT).show();
            }
        });
        column.addView(bar);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Glass.cardBackground(this, 22f));
        int cp2 = Glass.dpi(this, 18f);
        card.setPadding(cp2, cp2, cp2, cp2);
        TextView preview = Glass.text(this, "", 15f, Glass.TEXT, false);
        preview.setLineSpacing(0f, 1.3f);
        preview.setTextIsSelectable(true);
        if (body.trim().isEmpty()) {
            preview.setText("Nothing to preview yet.");
            preview.setTextColor(Glass.MUTED);
        } else {
            preview.setText(MarkdownRenderer.render(body, Glass.ACCENT));
        }
        card.addView(preview);
        scroll.addView(card, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }
}
