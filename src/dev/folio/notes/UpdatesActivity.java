package dev.folio.notes;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;

/** Over-the-air updater: checks the Vercel endpoint, downloads a signed APK, and opens the installer. */
public class UpdatesActivity extends Activity {
    private static final String PREFS = "folio_settings";
    private static final String PREF_ENDPOINT = "update_endpoint";
    private static final String PREF_DOWNLOADED_CODE = "ota_downloaded_code";

    private SharedPreferences prefs;
    private EditText endpointEdit;
    private TextView checkButton;
    private TextView statusText;
    private LinearLayout resultCard;
    private TextView resultTitle;
    private TextView resultNotes;
    private TextView resultMeta;
    private TextView installButton;
    private ProgressBar progressBar;
    private TextView progressText;

    private UpdateClient.UpdateInfo info;
    private boolean checking = false;
    private boolean downloading = false;
    private boolean downloaded = false;
    private boolean pendingInstall = false;
    private boolean openedSettingsForInstall = false;
    private View serverCard;
    private TextView serverToggle;
    private String themeId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Glass.applyTheme(this);
        themeId = Glass.THEME_ID;
        Glass.styleWindow(this);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        FrameLayout root = new FrameLayout(this);
        root.addView(new Glass.AuroraBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dpi(this, 18f);
        column.setPadding(pad, Glass.dpi(this, 14f), pad, Glass.dpi(this, 26f));
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        column.addView(buildTopBar());
        column.addView(buildInstalledCard());
        column.addView(buildResultCard());
        serverCard = buildServerCard();
        serverCard.setVisibility(View.GONE);
        column.addView(serverCard);

        checkForUpdates();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String current = FolioTheme.currentId(this);
        if (themeId != null && !themeId.equals(current)) {
            Glass.applyTheme(this);
            themeId = Glass.THEME_ID;
            recreate();
            return;
        }
        if (pendingInstall && downloaded) {
            boolean allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                    || getPackageManager().canRequestPackageInstalls();
            if (allowed) {
                pendingInstall = false;
                openedSettingsForInstall = false;
                installApk();
            } else {
                openedSettingsForInstall = false;
                pendingInstall = false;
                if (installButton != null) {
                    installButton.setEnabled(true);
                    installButton.setAlpha(1f);
                    installButton.setText("Install update");
                }
                if (statusText != null) {
                    statusText.setTextColor(Glass.ACCENT);
                    statusText.setText("Install permission is off — allow “Install unknown apps” for Folio, then tap Install update.");
                }
            }
        }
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
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(size, size);
        backParams.rightMargin = Glass.dpi(this, 12f);
        bar.addView(back, backParams);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = Glass.text(this, "Updates", 25f, Glass.TEXT, true);
        title.setLetterSpacing(-0.01f);
        titles.addView(title);
        TextView sub = Glass.text(this, "Over-the-air builds via Vercel", 12f, Glass.MUTED, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = Glass.dpi(this, 4f);
        titles.addView(sub, subParams);
        bar.addView(titles, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Glass.cardBackground(this, 22f));
        int pad = Glass.dpi(this, 16f);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = Glass.dpi(this, 12f);
        card.setLayoutParams(params);
        return card;
    }

    private TextView eyebrow(String text) {
        TextView label = Glass.text(this, text, 10f, Glass.ACCENT, true);
        label.setLetterSpacing(0.09f);
        return label;
    }

    private View buildInstalledCard() {
        LinearLayout card = card();
        card.addView(eyebrow("INSTALLED BUILD"));
        TextView version = Glass.text(this,
                "Folio " + AppInfo.VERSION_NAME + "  ·  build " + AppInfo.VERSION_CODE,
                19f, Glass.TEXT, true);
        LinearLayout.LayoutParams versionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        versionParams.topMargin = Glass.dpi(this, 8f);
        card.addView(version, versionParams);
        TextView detail = Glass.text(this,
                "dev.folio.notes  ·  minSdk 24  ·  targetSdk 34\n"
                        + "Signed APK. Updates download the newest signed build from your Vercel server and open Android's installer.",
                12.5f, Glass.MUTED, false);
        detail.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = Glass.dpi(this, 8f);
        card.addView(detail, detailParams);

        checkButton = Glass.button(this, "Check for updates", true);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Glass.dpi(this, 46f));
        buttonParams.topMargin = Glass.dpi(this, 14f);
        card.addView(checkButton, buttonParams);
        checkButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkForUpdates(); }
        });

        statusText = Glass.text(this, "Not checked yet", 12f, Glass.DIM, false);
        statusText.setGravity(Gravity.CENTER);
        statusText.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = Glass.dpi(this, 10f);
        card.addView(statusText, statusParams);

        serverToggle = Glass.text(this, "Update server settings ▾", 12f, Glass.MUTED, false);
        serverToggle.setGravity(Gravity.CENTER);
        serverToggle.setPadding(Glass.dpi(this, 8f), Glass.dpi(this, 10f), Glass.dpi(this, 8f), Glass.dpi(this, 4f));
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toggleParams.topMargin = Glass.dpi(this, 6f);
        card.addView(serverToggle, toggleParams);
        serverToggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (serverCard == null) return;
                boolean show = serverCard.getVisibility() != View.VISIBLE;
                serverCard.setVisibility(show ? View.VISIBLE : View.GONE);
                serverToggle.setText(show ? "Hide server settings ▴" : "Update server settings ▾");
            }
        });
        return card;
    }

    private View buildResultCard() {
        resultCard = card();
        resultCard.setVisibility(View.GONE);
        resultCard.setBackground(Glass.gradientGlass(this, 22f,
                Glass.withAlpha(Glass.ACCENT, 0.12f), Glass.withAlpha(0xFFFFFFFF, 0.035f),
                Glass.withAlpha(Glass.ACCENT, 0.34f), 1f));
        resultCard.addView(eyebrow("UPDATE AVAILABLE"));
        resultTitle = Glass.text(this, "", 19f, Glass.TEXT, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = Glass.dpi(this, 8f);
        resultCard.addView(resultTitle, titleParams);

        resultNotes = Glass.text(this, "", 13f, Glass.TEXT_BODY, false);
        resultNotes.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams notesParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        notesParams.topMargin = Glass.dpi(this, 8f);
        resultCard.addView(resultNotes, notesParams);

        resultMeta = Glass.text(this, "", 11f, Glass.DIM, false);
        resultMeta.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = Glass.dpi(this, 8f);
        resultCard.addView(resultMeta, metaParams);

        installButton = Glass.button(this, "Download & Install", true);
        LinearLayout.LayoutParams installParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Glass.dpi(this, 46f));
        installParams.topMargin = Glass.dpi(this, 14f);
        resultCard.addView(installButton, installParams);
        installButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (downloaded) installApk();
                else startDownload();
            }
        });

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Glass.ACCENT));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Glass.dpi(this, 4f));
        barParams.topMargin = Glass.dpi(this, 12f);
        progressBar.setLayoutParams(barParams);
        resultCard.addView(progressBar);

        progressText = Glass.text(this, "", 12f, Glass.MUTED, false);
        LinearLayout.LayoutParams progParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        progParams.topMargin = Glass.dpi(this, 8f);
        resultCard.addView(progressText, progParams);
        return resultCard;
    }

    private View buildServerCard() {
        LinearLayout card = card();
        card.addView(eyebrow("UPDATE SERVER"));
        TextView help = Glass.text(this,
                "Vercel endpoint returning { versionCode, versionName, apkUrl, sha256, notes }. "
                        + "Deploy new APKs to the same server and every installed app can update itself.",
                12.5f, Glass.MUTED, false);
        help.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams helpParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        helpParams.topMargin = Glass.dpi(this, 8f);
        card.addView(help, helpParams);

        endpointEdit = Glass.input(this, UpdateClient.DEFAULT_ENDPOINT, true);
        endpointEdit.setTypeface(Typeface.MONOSPACE);
        endpointEdit.setTextSize(12f);
        endpointEdit.setText(prefs.getString(PREF_ENDPOINT, UpdateClient.DEFAULT_ENDPOINT));
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        editParams.topMargin = Glass.dpi(this, 12f);
        card.addView(endpointEdit, editParams);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = Glass.dpi(this, 10f);
        card.addView(buttons, rowParams);

        TextView save = Glass.smallButton(this, "Save endpoint", false);
        save.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String value = endpointEdit.getText().toString().trim();
                if (value.isEmpty()) value = UpdateClient.DEFAULT_ENDPOINT;
                if (!value.startsWith("http://") && !value.startsWith("https://")) {
                    Toast.makeText(UpdatesActivity.this, "Endpoint must start with http:// or https://",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                prefs.edit().putString(PREF_ENDPOINT, value).apply();
                endpointEdit.setText(value);
                Toast.makeText(UpdatesActivity.this, "Endpoint saved", Toast.LENGTH_SHORT).show();
                checkForUpdates();
            }
        });
        buttons.addView(save);

        TextView reset = Glass.smallButton(this, "Default", false);
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f);
        resetParams.leftMargin = Glass.dpi(this, 8f);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().putString(PREF_ENDPOINT, UpdateClient.DEFAULT_ENDPOINT).apply();
                endpointEdit.setText(UpdateClient.DEFAULT_ENDPOINT);
                checkForUpdates();
            }
        });
        buttons.addView(reset, resetParams);
        return card;
    }

    private View buildHowCard() {
        LinearLayout card = card();
        card.addView(eyebrow("HOW OTA WORKS"));
        TextView steps = Glass.text(this,
                "1  Check compares your installed versionCode with the server's latest build.\n"
                        + "2  Download fetches the signed APK and verifies its SHA-256 checksum.\n"
                        + "3  Install opens Android's package installer. Your notes and encrypted keys stay in place.",
                12.5f, Glass.MUTED, false);
        steps.setLineSpacing(0f, 1.3f);
        LinearLayout.LayoutParams stepsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stepsParams.topMargin = Glass.dpi(this, 8f);
        card.addView(steps, stepsParams);
        return card;
    }

    private String endpoint() {
        String value = endpointEdit == null ? "" : endpointEdit.getText().toString().trim();
        if (value.isEmpty()) value = prefs.getString(PREF_ENDPOINT, UpdateClient.DEFAULT_ENDPOINT);
        return value;
    }

    private void checkForUpdates() {
        if (checking || downloading) return;
        String endpoint = endpoint();
        if (!endpoint.startsWith("http://") && !endpoint.startsWith("https://")) {
            statusText.setTextColor(Glass.DANGER);
            statusText.setText("Endpoint must start with http:// or https://");
            return;
        }
        checking = true;
        checkButton.setEnabled(false);
        checkButton.setAlpha(0.55f);
        checkButton.setText("Checking…");
        statusText.setTextColor(Glass.MUTED);
        statusText.setText("Contacting Vercel…");
        downloaded = false;
        resultCard.setVisibility(View.GONE);
        UpdateClient.check(endpoint, AppInfo.VERSION_CODE, new UpdateClient.CheckCallback() {
            @Override public void done(boolean ok, UpdateClient.UpdateInfo infoResult, String error) {
                checking = false;
                checkButton.setEnabled(true);
                checkButton.setAlpha(1f);
                checkButton.setText("Check for updates");
                if (!ok) {
                    statusText.setTextColor(Glass.DANGER);
                    statusText.setText("Check failed: " + error);
                    return;
                }
                info = infoResult;
                if (info.versionCode > AppInfo.VERSION_CODE) {
                    statusText.setTextColor(Glass.SUCCESS);
                    statusText.setText("Update available · " + info.versionName);
                    resultTitle.setText("Folio " + info.versionName + "  ·  build " + info.versionCode);
                    resultNotes.setText(info.notes == null || info.notes.trim().isEmpty()
                            ? "A newer signed build is ready to install." : info.notes);
                    String hash = info.sha256 == null || info.sha256.isEmpty() ? "not provided" : info.sha256;
                    if (hash.length() > 18 && !"not provided".equals(hash))
                        hash = hash.substring(0, 16) + "…";
                    resultMeta.setText("minSdk " + info.minSdk + "  ·  " + humanSize(info.size)
                            + "  ·  sha256 " + hash);
                    java.io.File cachedApk = new java.io.File(LocationHelper.updateDir(UpdatesActivity.this), "folio-update.apk");
                    boolean cached = cachedApk.exists() && cachedApk.length() > 0
                            && prefs.getInt(PREF_DOWNLOADED_CODE, -1) == info.versionCode;
                    downloaded = cached;
                    installButton.setText(cached ? "Install update" : "Download & Install");
                    installButton.setEnabled(true);
                    installButton.setAlpha(1f);
                    progressBar.setVisibility(View.GONE);
                    progressText.setVisibility(View.GONE);
                    progressText.setTextColor(Glass.MUTED);
                    if (cached) statusText.setText("Update downloaded · tap Install update");
                    resultCard.setVisibility(View.VISIBLE);
                } else {
                    statusText.setTextColor(Glass.SUCCESS);
                    statusText.setText("You're up to date · v" + info.versionName + " is the latest build.");
                    resultCard.setVisibility(View.GONE);
                }
            }
        });
    }

    private void startDownload() {
        if (info == null || info.apkUrl == null || info.apkUrl.isEmpty()) return;
        if (downloading) return;
        downloading = true;
        downloaded = false;
        installButton.setEnabled(false);
        installButton.setAlpha(0.55f);
        installButton.setText("Downloading…");
        progressBar.setVisibility(View.VISIBLE);
        progressBar.setProgress(0);
        progressText.setVisibility(View.VISIBLE);
        progressText.setTextColor(Glass.MUTED);
        progressText.setText("Starting download…");
        final String name = "folio-update.apk";
        LocationHelper.ensureDir(this);
        UpdateClient.download(info.apkUrl, LocationHelper.updateDir(this), name, info.sha256,
                new UpdateClient.DownloadCallback() {
                    @Override public void progress(int percent, long bytes, long total) {
                        if (percent >= 0) progressBar.setProgress(percent);
                        if (total > 0) {
                            progressText.setText("Downloading… " + Math.max(0, percent) + "%  ·  "
                                    + humanSize(bytes) + " / " + humanSize(total));
                        } else {
                            progressText.setText("Downloading… " + humanSize(bytes));
                        }
                    }

                    @Override public void done(boolean ok, String error) {
                        downloading = false;
                        installButton.setEnabled(true);
                        installButton.setAlpha(1f);
                        if (ok) {
                            downloaded = true;
                            pendingInstall = true;
                            prefs.edit().putInt(PREF_DOWNLOADED_CODE, info.versionCode).apply();
                            progressBar.setProgress(100);
                            progressText.setTextColor(Glass.SUCCESS);
                            progressText.setText("Download complete · checksum verified · opening installer");
                            installButton.setText("Installing…");
                            installButton.setEnabled(false);
                            installButton.setAlpha(0.6f);
                            statusText.setTextColor(Glass.SUCCESS);
                            statusText.setText("Ready to install · opening Android installer");
                            installButton.postDelayed(new Runnable() {
                                @Override public void run() {
                                    pendingInstall = false;
                                    openedSettingsForInstall = false;
                                    installApk();
                                }
                            }, 350);
                        } else {
                            downloaded = false;
                            progressText.setTextColor(Glass.DANGER);
                            progressText.setText("Download failed: " + error);
                            installButton.setText("Download & Install");
                        }
                    }
                });
    }

    private void installApk() {
        final File apk = new File(LocationHelper.updateDir(this), "folio-update.apk");
        if (!apk.exists()) {
            downloaded = false;
            startDownload();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            pendingInstall = true;
            if (!openedSettingsForInstall) {
                openedSettingsForInstall = true;
                Toast.makeText(this, "Allow installs from Folio — the installer opens automatically when you return.",
                        Toast.LENGTH_LONG).show();
                statusText.setTextColor(Glass.ACCENT);
                statusText.setText("Allow “Install unknown apps” for Folio. The install prompt opens automatically when you come back.");
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) {}
            } else {
                statusText.setTextColor(Glass.ACCENT);
                statusText.setText("Install permission is still off. Enable it in settings, then return here.");
            }
            installButton.setEnabled(true);
            installButton.setAlpha(1f);
            installButton.setText("Install update");
            return;
        }
        pendingInstall = false;
        openedSettingsForInstall = false;
        installButton.setEnabled(true);
        installButton.setAlpha(1f);
        installButton.setText("Install update");
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(UpdateProvider.uriFor("folio-update.apk"), "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            statusText.setTextColor(Glass.MUTED);
            statusText.setText("Opening Android's package installer…");
        } catch (Exception e) {
            statusText.setTextColor(Glass.DANGER);
            statusText.setText("Couldn't open installer: " + e.getMessage());
        }
    }

    private static String humanSize(long bytes) {
        if (bytes <= 0) return "size unknown";
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb);
        return String.format(Locale.US, "%.1f MB", kb / 1024.0);
    }

    /** Shared update file location; also used by the ContentProvider. */
    static final class LocationHelper {
        static File updateDir(Activity activity) {
            File dir = new File(activity.getCacheDir(), "updates");
            if (!dir.exists()) dir.mkdirs();
            return dir;
        }

        static void ensureDir(Activity activity) {
            updateDir(activity);
        }
    }
}
