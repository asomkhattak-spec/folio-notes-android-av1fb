package dev.folio.notes;

import android.text.Editable;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lightweight syntax coloring for code notes (comments, strings, keywords, numbers). */
public final class CodeHighlighter {
    private static final Pattern STRINGS = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|`(?:\\\\.|[^`\\\\])*`", Pattern.DOTALL);
    private static final Pattern COMMENTS = Pattern.compile("//[^\\n]*|#[^\\n]*|/\\*[\\s\\S]*?\\*/");
    private static final Pattern KEYWORDS = Pattern.compile(
            "\\b(abstract|as|async|await|break|case|catch|class|const|continue|def|default|delete|do|else|enum|export|extends|false|final|finally|fn|for|from|fun|function|if|implements|import|in|instanceof|interface|let|new|null|None|nil|of|package|pass|private|protected|public|return|self|static|struct|super|switch|this|throw|throws|true|True|False|try|type|typeof|val|var|void|while|with|yield|SELECT|FROM|WHERE|INSERT|UPDATE|DELETE|JOIN|CREATE|TABLE)\\b");
    private static final Pattern NUMBERS = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b");
    private static final int COLOR_STRING = 0xFFA6E3A1;
    private static final int COLOR_COMMENT = 0xFF6F7C8F;
    private static final int COLOR_NUMBER = 0xFFFFB86C;

    private CodeHighlighter() {}

    public static class CodeSpan extends ForegroundColorSpan {
        public CodeSpan(int color) { super(color); }
    }

    public static void clear(Editable editable) {
        if (editable == null) return;
        CodeSpan[] spans = editable.getSpans(0, editable.length(), CodeSpan.class);
        for (CodeSpan span : spans) editable.removeSpan(span);
    }

    public static void apply(Editable editable, int accentColor) {
        if (editable == null) return;
        clear(editable);
        String text = editable.toString();
        if (text.isEmpty() || text.length() > 250000) return;
        boolean[] used = new boolean[text.length()];
        applyPattern(editable, text, used, STRINGS, COLOR_STRING);
        applyPattern(editable, text, used, COMMENTS, COLOR_COMMENT);
        applyPattern(editable, text, used, KEYWORDS, accentColor);
        applyPattern(editable, text, used, NUMBERS, COLOR_NUMBER);
    }

    private static void applyPattern(Editable editable, String text, boolean[] used, Pattern pattern, int color) {
        Matcher matcher = pattern.matcher(text);
        int guard = 0;
        while (matcher.find() && guard++ < 4000) {
            int start = matcher.start();
            int end = matcher.end();
            if (start >= end || end > used.length) continue;
            boolean overlap = false;
            for (int i = start; i < end; i++) {
                if (used[i]) { overlap = true; break; }
            }
            if (overlap) continue;
            for (int i = start; i < end; i++) used[i] = true;
            if (!(editable.getSpans(start, end, CodeSpan.class).length > 0)) {
                editable.setSpan(new CodeSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }
}
