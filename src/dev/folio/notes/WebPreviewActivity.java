package dev.folio.notes;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/** Live preview for websites and HTML files created by Folio Agent. */
public class WebPreviewActivity extends Activity {
    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_TITLE = "title";

    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Glass.applyTheme(this);
        Glass.styleWindow(this);

        String path = getIntent().getStringExtra(EXTRA_PATH);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (title == null || title.trim().isEmpty()) title = "Website preview";

        File root = AgentTools.workspaceDir(this);
        File file;
        try {
            file = AgentTools.resolve(root, path == null ? "" : path);
        } catch (Exception e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (!file.exists()) {
            Toast.makeText(this, "Preview file not found", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        FrameLayout rootView = new FrameLayout(this);
        rootView.addView(new Glass.AuroraBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(Glass.dpi(this, 12f), Glass.dpi(this, 10f), Glass.dpi(this, 12f), 0);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.bottomMargin = Glass.dpi(this, 10f);
        bar.setLayoutParams(barParams);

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
        TextView titleView = Glass.text(this, title, 16f, Glass.TEXT, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(titleView);
        TextView pathView = Glass.text(this, "agent_workspace/" + path, 10.5f, Glass.DIM, false);
        pathView.setTypeface(Typeface.MONOSPACE);
        pathView.setSingleLine(true);
        pathView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams pathParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pathParams.topMargin = Glass.dpi(this, 3f);
        titles.addView(pathView, pathParams);
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView reload = Glass.text(this, "↻", 20f, Glass.TEXT, true);
        reload.setGravity(Gravity.CENTER);
        reload.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        LinearLayout.LayoutParams reloadParams = new LinearLayout.LayoutParams(size, size);
        reloadParams.leftMargin = Glass.dpi(this, 8f);
        bar.addView(reload, reloadParams);
        reload.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (webView != null) webView.reload();
            }
        });
        column.addView(bar);

        webView = new WebView(this);
        webView.setBackgroundColor(Glass.BG);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        webView.setWebViewClient(new WebViewClient());
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        column.addView(webView, webParams);

        rootView.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(rootView);
        webView.loadUrl("file://" + file.getAbsolutePath());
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
