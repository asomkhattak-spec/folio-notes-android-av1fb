package dev.folio.notes;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

/** Lightweight Markdown-to-Spannable renderer for agent replies and notes. */
public final class MarkdownRenderer {
    private MarkdownRenderer() {}

    public static CharSequence render(String markdown, int accentColor) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        if (markdown == null || markdown.isEmpty()) return out;
        String[] lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean inCode = false;
        int codeStart = -1;
        StringBuilder codeBuffer = new StringBuilder();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();
            if (trimmed.startsWith("```")) {
                if (!inCode) {
                    inCode = true;
                    codeStart = out.length();
                    codeBuffer.setLength(0);
                } else {
                    inCode = false;
                    if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') out.append("\n");
                    int start = out.length();
                    out.append(codeBuffer.toString().trim());
                    if (out.length() > start) {
                        out.setSpan(new TypefaceSpan("monospace"), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        out.setSpan(new BackgroundColorSpan(0xFF13131E), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        out.setSpan(new ForegroundColorSpan(0xFFECECF8), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        out.setSpan(new RelativeSizeSpan(0.90f), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    out.append("\n");
                }
                continue;
            }
            if (inCode) {
                if (codeBuffer.length() > 0) codeBuffer.append('\n');
                codeBuffer.append(line);
                continue;
            }
            if (trimmed.isEmpty()) {
                out.append("\n");
                continue;
            }
            if (trimmed.equals("---") || trimmed.equals("***")) {
                out.append("──────────\n");
                continue;
            }
            boolean heading = false;
            String content = line;
            if (trimmed.startsWith("#")) {
                int h = 0;
                while (h < trimmed.length() && trimmed.charAt(h) == '#') h++;
                if (h > 0 && h <= 4 && h < trimmed.length() && trimmed.charAt(h) == ' ') {
                    heading = true;
                    content = trimmed.substring(h + 1);
                }
            }
            if (!heading && (trimmed.startsWith("- ") || trimmed.startsWith("* "))) {
                String indent = line.substring(0, line.indexOf(trimmed.charAt(0)));
                content = indent + "•  " + trimmed.substring(2);
            }
            int lineStart = out.length();
            appendInline(out, content, accentColor);
            int lineEnd = out.length();
            if (heading && lineEnd > lineStart) {
                out.setSpan(new StyleSpan(Typeface.BOLD), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(1.22f), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new ForegroundColorSpan(accentColor), lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            out.append("\n");
        }
        if (inCode && codeBuffer.length() > 0) {
            int start = out.length();
            out.append(codeBuffer.toString());
            out.setSpan(new TypefaceSpan("monospace"), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.setSpan(new BackgroundColorSpan(0xFF13131E), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.setSpan(new ForegroundColorSpan(0xFFECECF8), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        while (out.length() > 0 && out.charAt(out.length() - 1) == '\n') out.delete(out.length() - 1, out.length());
        return out;
    }

    private static void appendInline(SpannableStringBuilder out, String text, int accentColor) {
        int i = 0;
        while (i < text.length()) {
            char ch = text.charAt(i);
            if (ch == '`') {
                int end = text.indexOf('`', i + 1);
                if (end > i) {
                    int start = out.length();
                    out.append(text, i + 1, end);
                    int finish = out.length();
                    if (finish > start) {
                        out.setSpan(new TypefaceSpan("monospace"), start, finish, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        out.setSpan(new BackgroundColorSpan(0xFF1A1A28), start, finish, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        out.setSpan(new ForegroundColorSpan(accentColor), start, finish, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        out.setSpan(new RelativeSizeSpan(0.92f), start, finish, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = end + 1;
                    continue;
                }
            }
            if (ch == '*' && i + 1 < text.length() && text.charAt(i + 1) == '*') {
                int end = text.indexOf("**", i + 2);
                if (end > i + 2) {
                    int start = out.length();
                    out.append(text, i + 2, end);
                    int finish = out.length();
                    if (finish > start)
                        out.setSpan(new StyleSpan(Typeface.BOLD), start, finish, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            }
            if (ch == '[') {
                int close = text.indexOf(']', i + 1);
                if (close > i && close + 1 < text.length() && text.charAt(close + 1) == '(') {
                    int paren = text.indexOf(')', close + 2);
                    if (paren > close) {
                        int start = out.length();
                        out.append(text, i + 1, close);
                        int finish = out.length();
                        if (finish > start) {
                            out.setSpan(new ForegroundColorSpan(accentColor), start, finish, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                            out.setSpan(new android.text.style.UnderlineSpan(), start, finish, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        }
                        i = paren + 1;
                        continue;
                    }
                }
            }
            out.append(ch);
            i++;
        }
    }
}
