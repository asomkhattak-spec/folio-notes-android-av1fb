package dev.folio.notes;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.URLEncoder;

/** Native WebView browser with one-tap save of the current page into a note. */
public class BrowserActivity extends Activity {
    public static final String EXTRA_URL = "url";

    private WebView webView;
    private EditText urlEdit;
    private TextView titleText;
    private TextView saveButton;
    private ProgressBar progressBar;
    private String themeId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Glass.applyTheme(this);
        themeId = Glass.THEME_ID;
        Glass.styleWindow(this);

        FrameLayout root = new FrameLayout(this);
        root.addView(new Glass.AuroraBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(Glass.dpi(this, 12f), Glass.dpi(this, 10f), Glass.dpi(this, 12f), 0);

        // Row 1: back, URL bar, go.
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = Glass.text(this, "‹", 28f, Glass.TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        int btnSize = Glass.dpi(this, 40f);
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(btnSize, btnSize);
        backParams.rightMargin = Glass.dpi(this, 8f);
        nav.addView(back, backParams);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (webView != null && webView.canGoBack()) webView.goBack();
                else finish();
            }
        });

        urlEdit = Glass.input(this, "Search or enter URL", true);
        urlEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlEdit.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        urlEdit.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        urlEdit.setBackground(Glass.glass(this, 20f, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f));
        int padH = Glass.dpi(this, 14f);
        int padV = Glass.dpi(this, 10f);
        urlEdit.setPadding(padH, padV, padH, padV);
        urlEdit.setTextSize(14f);
        urlEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                go();
                return true;
            }
        });
        LinearLayout.LayoutParams urlParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        urlParams.rightMargin = Glass.dpi(this, 8f);
        nav.addView(urlEdit, urlParams);

        TextView go = Glass.text(this, "→", 20f, Glass.ACCENT_FG, true);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Glass.ripple(Glass.circle(this, Glass.ACCENT, 0, 0),
                Glass.withAlpha(0xFFFFFFFF, 0.35f)));
        nav.addView(go, new LinearLayout.LayoutParams(btnSize, btnSize));
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { go(); }
        });
        column.addView(nav);

        // Row 2: page title and Save to Note.
        LinearLayout infoRow = new LinearLayout(this);
        infoRow.setOrientation(LinearLayout.HORIZONTAL);
        infoRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        infoParams.topMargin = Glass.dpi(this, 8f);
        infoParams.bottomMargin = Glass.dpi(this, 8f);
        infoRow.setLayoutParams(infoParams);

        titleText = Glass.text(this, "Loading…", 12f, Glass.MUTED, false);
        titleText.setSingleLine(true);
        titleText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        infoRow.addView(titleText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        saveButton = Glass.smallButton(this, "Save to Note", false);
        saveButton.setTextColor(Glass.ACCENT);
        saveButton.setBackground(Glass.ripple(Glass.glass(this, 14f,
                Glass.withAlpha(Glass.ACCENT, 0.12f), Glass.withAlpha(Glass.ACCENT, 0.32f), 1f),
                Glass.withAlpha(Glass.ACCENT, 0.22f)));
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveParams.leftMargin = Glass.dpi(this, 10f);
        infoRow.addView(saveButton, saveParams);
        saveButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { savePageToNote(); }
        });
        column.addView(infoRow);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Glass.ACCENT));
        progressBar.setIndeterminate(false);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Glass.dpi(this, 3f));
        progressParams.bottomMargin = Glass.dpi(this, 6f);
        column.addView(progressBar, progressParams);

        webView = new WebView(this);
        webView.setBackgroundColor(Glass.withAlpha(Glass.BG, 0.88f));
        webView.setAlpha(1f);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }

            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                progressBar.setVisibility(View.VISIBLE);
                progressBar.setProgress(5);
                titleText.setText("Loading…");
                urlEdit.setText(url == null ? "" : url);
                saveButton.setEnabled(false);
                saveButton.setAlpha(0.55f);
            }

            @Override public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
                if (url != null) urlEdit.setText(url);
                saveButton.setEnabled(true);
                saveButton.setAlpha(1f);
                String title = view.getTitle();
                if (title != null && !title.trim().isEmpty()) titleText.setText(title);
                else titleText.setText(url);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    titleText.setText("Couldn't load page: " + (error == null ? "network error" : error.getDescription()));
                    saveButton.setEnabled(true);
                    saveButton.setAlpha(1f);
                    progressBar.setVisibility(View.GONE);
                }
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                if (newProgress >= 100) progressBar.setVisibility(View.GONE);
            }

            @Override public void onReceivedTitle(WebView view, String title) {
                if (title != null && !title.trim().isEmpty()) titleText.setText(title);
            }
        });
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        column.addView(webView, webParams);

        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        String initial = getIntent().getStringExtra(EXTRA_URL);
        if (initial == null || initial.trim().isEmpty()) initial = "https://lite.duckduckgo.com/lite/";
        webView.loadUrl(initial);
    }

    private void go() {
        String input = urlEdit.getText().toString().trim();
        if (input.isEmpty()) return;
        String url = normalize(input);
        hideKeyboard();
        urlEdit.clearFocus();
        load(url);
    }

    private void load(String raw) {
        String url = normalize(raw);
        if (url == null) return;
        urlEdit.setText(url);
        webView.loadUrl(url);
    }

    private String normalize(String input) {
        if (input == null) return null;
        String text = input.trim();
        if (text.isEmpty()) return null;
        String lower = text.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) return text;
        boolean looksLikeHost = !text.contains(" ") && (text.contains(".") || text.startsWith("localhost"));
        if (looksLikeHost) return "https://" + text;
        try {
            return "https://lite.duckduckgo.com/lite/?q=" + URLEncoder.encode(text, "UTF-8");
        } catch (Exception e) {
            return "https://lite.duckduckgo.com/lite/?q=" + text;
        }
    }

    private void savePageToNote() {
        if (webView == null || webView.getUrl() == null) return;
        saveButton.setEnabled(false);
        saveButton.setText("Saving…");
        String script = "(function(){try{"
                + "var t=document.title||location.hostname;"
                + "var u=location.href;"
                + "var x=document.body?document.body.innerText:'';"
                + "x=x.replace(/\\s+\\n/g,'\\n').replace(/\\n{3,}/g,'\\n\\n').trim();"
                + "if(x.length>14000)x=x.slice(0,14000)+'\\n…';"
                + "return JSON.stringify({title:t,url:u,text:x});"
                + "}catch(e){return JSON.stringify({title:document.title||'',url:location.href,text:''});}})()";
        webView.evaluateJavascript(script, new ValueCallback<String>() {
            @Override public void onReceiveValue(String value) {
                try {
                    String json = null;
                    if (value != null && !"null".equals(value)) {
                        Object decoded = new JSONTokener(value).nextValue();
                        if (decoded instanceof String) json = (String) decoded;
                    }
                    String title = "";
                    String url = webView.getUrl();
                    String text = "";
                    if (json != null) {
                        JSONObject object = new JSONObject(json);
                        title = object.optString("title", "");
                        String jsUrl = object.optString("url", "");
                        if (!jsUrl.isEmpty()) url = jsUrl;
                        text = object.optString("text", "");
                    }
                    if (title.trim().isEmpty() && url != null) title = Uri.parse(url).getHost();
                    title = title == null ? "Web page" : title.trim();
                    if (title.length() > 90) title = title.substring(0, 90) + "…";
                    if (title.isEmpty()) title = "Web page";
                    StringBuilder body = new StringBuilder();
                    body.append(title).append('\n');
                    if (url != null) body.append(url).append('\n');
                    if (text != null && !text.trim().isEmpty()) body.append('\n').append(text.trim());
                    NoteStore store = new NoteStore(getFilesDir(), false);
                    Note note = store.createNote();
                    note.title = title;
                    note.body = body.toString();
                    note.tint = "blue";
                    note.updatedAt = System.currentTimeMillis();
                    if (store.saveNow()) {
                        Toast.makeText(BrowserActivity.this, "Saved to Folio notes", Toast.LENGTH_SHORT).show();
                        saveButton.setText("Saved ✓");
                    } else {
                        Toast.makeText(BrowserActivity.this,
                                store.getError() == null ? "Couldn't save note" : store.getError(),
                                Toast.LENGTH_LONG).show();
                        saveButton.setText("Save to Note");
                    }
                } catch (Exception e) {
                    Toast.makeText(BrowserActivity.this, "Couldn't extract page: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                    saveButton.setText("Save to Note");
                }
                saveButton.setEnabled(true);
                saveButton.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (saveButton != null && "Saved ✓".equals(saveButton.getText().toString()))
                            saveButton.setText("Save to Note");
                    }
                }, 2200);
            }
        });
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(urlEdit.getWindowToken(), 0);
        urlEdit.clearFocus();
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

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
