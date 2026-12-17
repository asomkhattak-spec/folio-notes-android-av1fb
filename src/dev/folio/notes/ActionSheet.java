package dev.folio.notes;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Reusable glass bottom-sheet with selectable actions (sort, view, editor actions, library). */
public final class ActionSheet {
    public static class Action {
        public final int id;
        public final String glyph;
        public final String title;
        public final String description;
        public final boolean selected;
        public final boolean enabled;
        public final boolean isHeader;

        public Action(int id, String glyph, String title, String description, boolean selected, boolean enabled) {
            this.id = id;
            this.glyph = glyph;
            this.title = title;
            this.description = description;
            this.selected = selected;
            this.enabled = enabled;
            this.isHeader = false;
        }

        private Action(String sectionTitle) {
            this.id = -1;
            this.glyph = "";
            this.title = sectionTitle;
            this.description = "";
            this.selected = false;
            this.enabled = false;
            this.isHeader = true;
        }

        public static Action header(String title) { return new Action(title); }
    }

    public interface Callback {
        void onAction(int id);
    }

    private ActionSheet() {}

    public static void show(final Activity activity, String titleText, String subtitleText,
                            final List<Action> actions, final Callback callback) {
        Glass.applyTheme(activity);
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout wrapper = new FrameLayout(activity);
        int margin = Glass.dpi(activity, 12f);
        wrapper.setPadding(margin, 0, margin, margin);
        LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(Glass.gradientGlass(activity, 28f,
                Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.12f), Glass.withAlpha(Glass.ACCENT, 0.10f), 0.35f),
                Glass.blend(Glass.withAlpha(0xFFFFFFFF, 0.055f), Glass.withAlpha(Glass.ACCENT, 0.055f), 0.35f),
                Glass.withAlpha(0xFFFFFFFF, 0.26f), 1.4f));
        int pad = Glass.dpi(activity, 18f);
        sheet.setPadding(pad, Glass.dpi(activity, 14f), pad, Glass.dpi(activity, 18f));
        sheet.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View handle = new View(activity);
        handle.setBackground(Glass.glass(activity, 3f, Glass.withAlpha(0xFFFFFFFF, 0.22f), 0, 0));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(
                Glass.dpi(activity, 42f), Glass.dpi(activity, 5f));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin = Glass.dpi(activity, 14f);
        sheet.addView(handle, handleParams);

        TextView title = Glass.text(activity, titleText, 21f, Glass.TEXT, true);
        sheet.addView(title);
        if (subtitleText != null && !subtitleText.isEmpty()) {
            TextView sub = Glass.text(activity, subtitleText, 12f, Glass.MUTED, false);
            LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subParams.topMargin = Glass.dpi(activity, 5f);
            subParams.bottomMargin = Glass.dpi(activity, 14f);
            sheet.addView(sub, subParams);
        } else {
            sheet.addView(new View(activity), new LinearLayout.LayoutParams(1, Glass.dpi(activity, 14f)));
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int maxHeight = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.62f);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight));

        for (int i = 0; i < actions.size(); i++) {
            final Action action = actions.get(i);
            if (action.isHeader) {
                TextView section = Glass.text(activity, action.title, 10f, Glass.ACCENT, true);
                section.setLetterSpacing(0.10f);
                int top = Glass.dpi(activity, rows.getChildCount() == 0 ? 0f : 14f);
                section.setPadding(Glass.dpi(activity, 4f), top, 0, Glass.dpi(activity, 6f));
                rows.addView(section);
                continue;
            }
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int rpad = Glass.dpi(activity, 11f);
            row.setPadding(rpad, rpad, rpad, rpad);
            row.setBackground(Glass.ripple(Glass.glass(activity, 18f,
                    action.selected ? Glass.withAlpha(Glass.ACCENT, 0.16f) : Glass.withAlpha(0xFFFFFFFF, 0.075f),
                    action.selected ? Glass.withAlpha(Glass.ACCENT, 0.58f) : Glass.withAlpha(0xFFFFFFFF, 0.20f),
                    action.selected ? 1.2f : 1f), Glass.withAlpha(Glass.ACCENT, 0.20f)));
            row.setClickable(true);
            row.setEnabled(action.enabled);
            row.setAlpha(action.enabled ? 1f : 0.42f);

            TextView badge = Glass.text(activity, action.glyph, action.glyph.length() > 2 ? 9.5f : 13f,
                    Glass.ACCENT, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Glass.circle(activity, Glass.withAlpha(Glass.ACCENT, 0.14f),
                    Glass.withAlpha(Glass.ACCENT, 0.32f), 1f));
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                    Glass.dpi(activity, 34f), Glass.dpi(activity, 34f));
            badgeParams.rightMargin = Glass.dpi(activity, 11f);
            row.addView(badge, badgeParams);

            LinearLayout texts = new LinearLayout(activity);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = Glass.text(activity, action.title, 14f, Glass.TEXT, true);
            texts.addView(name);
            if (action.description != null && !action.description.isEmpty()) {
                TextView desc = Glass.text(activity, action.description, 11.5f, Glass.MUTED, false);
                desc.setSingleLine(true);
                desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                descParams.topMargin = Glass.dpi(activity, 2f);
                texts.addView(desc, descParams);
            }
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (action.selected) {
                TextView check = Glass.text(activity, "✓", 15f, Glass.ACCENT, true);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.leftMargin = Glass.dpi(activity, 8f);
                row.addView(check, cp);
            } else {
                TextView chevron = Glass.text(activity, "›", 21f, Glass.DIM, false);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.leftMargin = Glass.dpi(activity, 8f);
                row.addView(chevron, cp);
            }

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (!action.enabled) return;
                    dialog.dismiss();
                    callback.onAction(action.id);
                }
            });
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0 && !actions.get(i - 1).isHeader) rowParams.topMargin = Glass.dpi(activity, 10f);
            rows.addView(row, rowParams);
        }
        sheet.addView(scroll);

        wrapper.addView(sheet);
        dialog.setContentView(wrapper);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
            window.setDimAmount(0.62f);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setWindowAnimations(R.style.BottomSheetDialogAnimation);
            window.setStatusBarColor(Glass.BG);
            window.setNavigationBarColor(Glass.BG);
        }
        dialog.show();
    }
}
