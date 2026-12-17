package dev.folio.notes;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Glass bottom-sheet picker with developer-focused note templates. */
public final class TemplatePicker {
    public static class Template {
        public final String glyph;
        public final String name;
        public final String description;
        public final String title;
        public final String body;
        public final String tint;
        public final String kind;

        Template(String glyph, String name, String description, String title, String body, String tint, String kind) {
            this.glyph = glyph;
            this.name = name;
            this.description = description;
            this.title = title;
            this.body = body;
            this.tint = tint;
            this.kind = kind;
        }
    }

    public interface Callback {
        void onPick(Template template);
    }

    private TemplatePicker() {}

    public static List<Template> templates() {
        List<Template> list = new ArrayList<>();
        list.add(new Template("＋", "Blank note", "Start with an empty page",
                "", "", "accent", "text"));
        list.add(new Template("</>", "Code snippet", "Monospace code note with syntax highlighting",
                "Code snippet", "// Write code here\n\npublic class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello, Folio\");\n    }\n}\n",
                "blue", "code"));
        list.add(new Template("!", "Bug report", "Summary, repro steps, expected, actual, environment",
                "Bug report",
                "## Summary\n\n## Steps to reproduce\n1. \n2. \n\n## Expected\n\n## Actual\n\n## Environment\n- OS:\n- App version:\n- Device:\n\n## Logs / screenshots\n```\n\n```\n",
                "pink", "text"));
        list.add(new Template("{ }", "API request", "Endpoint, headers, payload and response",
                "API request",
                "## Endpoint\n`GET https://api.example.com/v1/resource`\n\n## Headers\n```json\n{\n  \"Authorization\": \"Bearer ...\",\n  \"Content-Type\": \"application/json\"\n}\n```\n\n## Body\n```json\n{}\n```\n\n## Response / notes\n",
                "orange", "text"));
        list.add(new Template("☑", "Checklist", "Track tasks with interactive checkbox previews",
                "Checklist", "- [ ] First task\n- [ ] Second task\n- [ ] Third task\n",
                "green", "checklist"));
        list.add(new Template("◎", "Meeting notes", "Attendees, agenda, decisions and action items",
                "Meeting notes",
                "## Attendees\n- \n\n## Agenda\n- \n- \n\n## Decisions\n- \n\n## Action items\n- [ ] \n- [ ] \n",
                "purple", "text"));
        list.add(new Template("MD", "Project README", "Overview, features, setup and usage",
                "README",
                "# Project name\n\nOne-line description of the project.\n\n## Features\n- \n- \n\n## Setup\n```bash\ngit clone https://github.com/you/project.git\ncd project\n```\n\n## Usage\n```bash\n./run.sh\n```\n\n## Notes\n",
                "blue", "text"));
        list.add(new Template("▤", "Reading notes", "Source, key ideas, quotes and takeaways",
                "Reading notes",
                "## Source\n- Title:\n- Author:\n- Link:\n\n## Key ideas\n- \n\n## Quotes\n> \n\n## Takeaways\n- \n",
                "accent", "text"));
        list.add(new Template("◷", "Daily dev log", "Done, in progress, blockers and tomorrow",
                "Daily log",
                "## Done\n- \n\n## In progress\n- \n\n## Blockers\n- \n\n## Tomorrow\n- [ ] \n- [ ] \n",
                "green", "text"));
        return list;
    }

    public static void show(final Activity activity, final Callback callback) {
        Glass.applyTheme(activity);
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final List<Template> templates = templates();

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
        FrameLayout.LayoutParams sheetParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sheet.setLayoutParams(sheetParams);

        // Grab handle
        View handle = new View(activity);
        handle.setBackground(Glass.glass(activity, 3f, Glass.withAlpha(0xFFFFFFFF, 0.22f), 0, 0));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(Glass.dpi(activity, 42f), Glass.dpi(activity, 5f));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin = Glass.dpi(activity, 14f);
        sheet.addView(handle, handleParams);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = Glass.text(activity, "NEW NOTE FROM TEMPLATE", 10f, Glass.ACCENT, true);
        eyebrow.setLetterSpacing(0.10f);
        header.addView(eyebrow);
        TextView title = Glass.text(activity, "What are you writing?", 22f, Glass.TEXT, true);
        title.setLetterSpacing(-0.01f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = Glass.dpi(activity, 6f);
        header.addView(title, titleParams);
        TextView sub = Glass.text(activity, "Developer-ready structures — edit everything after creating.", 12f, Glass.MUTED, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = Glass.dpi(activity, 5f);
        subParams.bottomMargin = Glass.dpi(activity, 14f);
        header.addView(sub, subParams);
        sheet.addView(header);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT));
        // Cap the scroll height so the sheet floats nicely above the keyboard-free screen.
        int maxHeight = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.62f);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight));

        for (int i = 0; i < templates.size(); i++) {
            final Template template = templates.get(i);
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int rpad = Glass.dpi(activity, 12f);
            row.setPadding(rpad, rpad, rpad, rpad);
            row.setBackground(Glass.ripple(Glass.glass(activity, 18f,
                    Glass.withAlpha(0xFFFFFFFF, 0.075f), Glass.withAlpha(0xFFFFFFFF, 0.20f), 1.2f),
                    Glass.withAlpha(Glass.ACCENT, 0.20f)));
            row.setClickable(true);

            TextView badge = Glass.text(activity, template.glyph,
                    template.glyph.length() > 2 ? 10f : 14f, Glass.ACCENT, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Glass.circle(activity, Glass.withAlpha(Glass.ACCENT, 0.14f),
                    Glass.withAlpha(Glass.ACCENT, 0.32f), 1f));
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                    Glass.dpi(activity, 38f), Glass.dpi(activity, 38f));
            badgeParams.rightMargin = Glass.dpi(activity, 12f);
            row.addView(badge, badgeParams);

            LinearLayout texts = new LinearLayout(activity);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = Glass.text(activity, template.name, 14.5f, Glass.TEXT, true);
            texts.addView(name);
            TextView desc = Glass.text(activity, template.description, 11.5f, Glass.MUTED, false);
            desc.setSingleLine(true);
            desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            descParams.topMargin = Glass.dpi(activity, 3f);
            texts.addView(desc, descParams);
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView chevron = Glass.text(activity, "›", 22f, Glass.DIM, false);
            LinearLayout.LayoutParams chevParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chevParams.leftMargin = Glass.dpi(activity, 8f);
            row.addView(chevron, chevParams);

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dialog.dismiss();
                    callback.onPick(template);
                }
            });
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rowParams.topMargin = Glass.dpi(activity, 8f);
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
