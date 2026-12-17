package dev.folio.notes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Set;

/** Developer key vault: save, test, copy, edit, and delete provider API keys. */
public class VaultActivity extends Activity {
    private static final int MODE_LIST = 0;
    private static final int MODE_FORM = 1;

    private ApiKeyStore store;
    private ScrollView scroll;
    private LinearLayout content;
    private int mode = MODE_LIST;
    private ApiKey editing = null;
    private boolean formIsNew = true;
    private int selectedProviderIndex = 0;
    private int previousProviderIndex = 0;
    private final Set<String> testingIds = new HashSet<>();
    private String themeId;

    private EditText labelEdit;
    private EditText keyEdit;
    private EditText modelEdit;
    private EditText baseEdit;
    private CheckBox showKeyCheck;
    private Spinner providerSpinner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Glass.applyTheme(this);
        themeId = Glass.THEME_ID;
        Glass.styleWindow(this);
        store = new ApiKeyStore(this);
        FrameLayout root = new FrameLayout(this);
        Glass.AuroraBackgroundView background = new Glass.AuroraBackgroundView(this);
        root.addView(background, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dpi(this, 18f);
        content.setPadding(pad, Glass.dpi(this, 14f), pad, Glass.dpi(this, 24f));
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

    @Override
    public void onBackPressed() {
        if (mode == MODE_FORM) {
            mode = MODE_LIST;
            editing = null;
            render();
            return;
        }
        super.onBackPressed();
    }

    private void render() {
        final int previousScroll = scroll.getScrollY();
        content.removeAllViews();
        content.addView(buildTopBar());
        if (mode == MODE_LIST) buildList();
        else buildForm();
        scroll.post(new Runnable() {
            @Override public void run() {
                scroll.scrollTo(0, mode == MODE_LIST ? previousScroll : 0);
            }
        });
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
        back.setLayoutParams(backParams);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (mode == MODE_FORM) {
                    mode = MODE_LIST;
                    editing = null;
                    render();
                } else {
                    finish();
                }
            }
        });
        bar.addView(back);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        String title = mode == MODE_FORM
                ? (formIsNew ? "Add API key" : "Edit API key") : "Key Vault";
        TextView titleView = Glass.text(this, title, 25f, Glass.TEXT, true);
        titleView.setLetterSpacing(-0.01f);
        titleCol.addView(titleView);
        String subtitle = mode == MODE_FORM
                ? "Encrypted locally · never synced"
                : store.getKeys().size() + (store.getKeys().size() == 1 ? " key" : " keys")
                  + " · AES-256-GCM · Android Keystore";
        TextView subtitleView = Glass.text(this, subtitle, 12f, Glass.MUTED, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = Glass.dpi(this, 4f);
        titleCol.addView(subtitleView, subParams);
        bar.addView(titleCol, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    private void buildList() {
        String storeError = store.getError();
        if (storeError != null && !storeError.isEmpty()) addNoteCard(storeError, Glass.DANGER);

        TextView add = Glass.button(this, "＋  Add API Key", true);
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Glass.dpi(this, 48f));
        addParams.bottomMargin = Glass.dpi(this, 14f);
        add.setLayoutParams(addParams);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openForm(null); }
        });
        content.addView(add);

        if (store.getKeys().isEmpty()) {
            LinearLayout empty = card();
            TextView heading = Glass.text(this, "No API keys yet", 18f, Glass.TEXT, true);
            empty.addView(heading);
            TextView body = Glass.text(this,
                    "Save OpenAI, Anthropic, Gemini, Groq, OpenRouter, or any OpenAI-compatible key. "
                            + "Test it in one tap, then connect it to the agent inside your notes.",
                    14f, Glass.TEXT_BODY, false);
            body.setLineSpacing(0f, 1.18f);
            LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bodyParams.topMargin = Glass.dpi(this, 10f);
            empty.addView(body, bodyParams);
            TextView hint = Glass.text(this,
                    "Keys are encrypted on this device with Android Keystore and never leave it except "
                            + "when you test or chat with the provider you chose.",
                    12f, Glass.DIM, false);
            hint.setLineSpacing(0f, 1.15f);
            LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hintParams.topMargin = Glass.dpi(this, 12f);
            empty.addView(hint, hintParams);
            content.addView(empty);
        } else {
            for (final ApiKey key : store.getKeys()) {
                content.addView(buildKeyCard(key));
            }
        }

        TextView footer = Glass.text(this,
                "Requests go directly from this device to the provider you choose. No middleman server sees your keys.",
                11.5f, Glass.DIM, false);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = Glass.dpi(this, 10f);
        content.addView(footer, footerParams);
    }

    private void addNoteCard(String message, int color) {
        LinearLayout card = card();
        TextView text = Glass.text(this, message, 13f, color, false);
        text.setLineSpacing(0f, 1.15f);
        card.addView(text);
        content.addView(card);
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

    private View buildKeyCard(final ApiKey key) {
        LinearLayout card = card();
        boolean testing = testingIds.contains(key.id);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView providerTag = Glass.text(this, ProviderClient.displayName(key.provider).toUpperCase(),
                10f, Glass.ACCENT, true);
        providerTag.setLetterSpacing(0.08f);
        providerTag.setPadding(Glass.dpi(this, 8f), Glass.dpi(this, 3f),
                Glass.dpi(this, 8f), Glass.dpi(this, 3f));
        providerTag.setBackground(Glass.glass(this, 9f, Glass.withAlpha(Glass.ACCENT, 0.13f),
                Glass.withAlpha(Glass.ACCENT, 0.32f), 1f));
        topRow.addView(providerTag);

        TextView label = Glass.text(this, key.label == null || key.label.trim().isEmpty()
                ? "Untitled key" : key.label, 16f, Glass.TEXT, true);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = Glass.dpi(this, 8f);
        topRow.addView(label, labelParams);
        card.addView(topRow);

        TextView masked = Glass.text(this, maskKey(key.key), 12.5f, Glass.MUTED, false);
        masked.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams maskedParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        maskedParams.topMargin = Glass.dpi(this, 11f);
        card.addView(masked, maskedParams);

        String endpoint = ProviderClient.effectiveBase(key);
        TextView meta = Glass.text(this,
                "Model: " + ProviderClient.effectiveModel(key) + "\nEndpoint: " + endpoint,
                11.5f, Glass.DIM, false);
        meta.setLineSpacing(0f, 1.2f);
        meta.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = Glass.dpi(this, 6f);
        card.addView(meta, metaParams);

        String statusText;
        int statusColor;
        if (testing) {
            statusText = "● Testing key…";
            statusColor = Glass.ACCENT;
        } else if ("ok".equals(key.lastStatus)) {
            statusText = "✓ " + (key.lastMessage.isEmpty() ? "Key works" : key.lastMessage);
            statusColor = Glass.SUCCESS;
        } else if ("error".equals(key.lastStatus)) {
            statusText = "✕ " + (key.lastMessage.isEmpty() ? "Test failed" : key.lastMessage);
            statusColor = Glass.DANGER;
        } else {
            statusText = "○ Not tested yet";
            statusColor = Glass.DIM;
        }
        TextView status = Glass.text(this, statusText, 12f, statusColor, "ok".equals(key.lastStatus));
        status.setLineSpacing(0f, 1.12f);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = Glass.dpi(this, 10f);
        card.addView(status, statusParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = Glass.dpi(this, 13f);
        card.addView(actions, actionParams);

        final TextView testButton = Glass.smallButton(this, testing ? "Testing…" : "Test", true);
        final TextView copyButton = Glass.smallButton(this, "Copy", false);
        final TextView editButton = Glass.smallButton(this, "Edit", false);
        final TextView deleteButton = Glass.smallButton(this, "Delete", false);
        deleteButton.setTextColor(Glass.DANGER);
        testButton.setEnabled(!testing);
        testButton.setAlpha(testing ? 0.55f : 1f);
        addAction(actions, testButton, 1f, 0);
        addAction(actions, copyButton, 1f, 6);
        addAction(actions, editButton, 1f, 6);
        addAction(actions, deleteButton, 1f, 6);

        testButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startTest(key); }
        });
        copyButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("Folio API key", key.key));
                Toast.makeText(VaultActivity.this, "Key copied", Toast.LENGTH_SHORT).show();
            }
        });
        editButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openForm(key); }
        });
        deleteButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmDelete(key); }
        });
        return card;
    }

    private void addAction(LinearLayout row, View view, float weight, int startMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        if (startMarginDp > 0) params.leftMargin = Glass.dpi(this, startMarginDp);
        row.addView(view, params);
    }

    private void startTest(final ApiKey key) {
        if (key.key == null || key.key.trim().isEmpty()) {
            Toast.makeText(this, "Add a key before testing", Toast.LENGTH_SHORT).show();
            return;
        }
        if (testingIds.contains(key.id)) return;
        testingIds.add(key.id);
        render();
        ProviderClient.testKey(key, new ProviderClient.TestCallback() {
            @Override public void done(boolean ok, String message) {
                testingIds.remove(key.id);
                key.lastStatus = ok ? "ok" : "error";
                key.lastMessage = message;
                key.lastTestedAt = System.currentTimeMillis();
                store.saveNow();
                if (mode == MODE_LIST) render();
                Toast.makeText(VaultActivity.this, ok ? "Key works" : "Test failed", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmDelete(final ApiKey key) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Delete key?")
                .setMessage("Remove “" + key.label + "”? This can't be undone.")
                .setPositiveButton("Delete", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        store.delete(key.id);
                        store.saveNow();
                        render();
                        Toast.makeText(VaultActivity.this, "Key deleted", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openForm(ApiKey key) {
        editing = key;
        formIsNew = key == null;
        selectedProviderIndex = key == null ? 0 : ProviderClient.providerIndex(key.provider);
        previousProviderIndex = selectedProviderIndex;
        mode = MODE_FORM;
        render();
    }

    private TextView fieldLabel(String text) {
        TextView label = Glass.text(this, text.toUpperCase(), 11f, Glass.MUTED, true);
        label.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Glass.dpi(this, 12f);
        params.bottomMargin = Glass.dpi(this, 6f);
        label.setLayoutParams(params);
        return label;
    }

    private void buildForm() {
        LinearLayout card = card();
        card.setPadding(Glass.dpi(this, 16f), Glass.dpi(this, 10f), Glass.dpi(this, 16f), Glass.dpi(this, 18f));

        card.addView(fieldLabel("Label"));
        labelEdit = Glass.input(this, "e.g. Personal OpenAI", true);
        if (editing != null) labelEdit.setText(editing.label);
        card.addView(labelEdit);

        card.addView(fieldLabel("Provider"));
        providerSpinner = new Spinner(this);
        providerSpinner.setBackground(Glass.glass(this, 14f, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f));
        final int spinnerPadH = Glass.dpi(this, 10f);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, ProviderClient.DISPLAY_NAMES) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                view.setTextColor(Glass.TEXT);
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                view.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                view.setPadding(spinnerPadH, Glass.dpi(this.getContext(), 12f), spinnerPadH,
                        Glass.dpi(this.getContext(), 12f));
                view.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getDropDownView(position, convertView, parent);
                view.setTextColor(Glass.TEXT);
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                view.setBackgroundColor(0xFF1B1B28);
                view.setPadding(spinnerPadH, Glass.dpi(this.getContext(), 12f), spinnerPadH,
                        Glass.dpi(this.getContext(), 12f));
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        providerSpinner.setAdapter(adapter);
        providerSpinner.setSelection(selectedProviderIndex);
        card.addView(providerSpinner);

        card.addView(fieldLabel("API key"));
        keyEdit = Glass.input(this, "sk-…", true);
        keyEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyEdit.setTransformationMethod(PasswordTransformationMethod.getInstance());
        keyEdit.setTypeface(Typeface.MONOSPACE);
        if (editing != null) keyEdit.setText(editing.key);
        card.addView(keyEdit);

        showKeyCheck = new CheckBox(this);
        showKeyCheck.setText("Show key");
        showKeyCheck.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        showKeyCheck.setTextColor(Glass.MUTED);
        showKeyCheck.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{Glass.ACCENT, 0xFF8F8FA3}));
        LinearLayout.LayoutParams showParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        showParams.topMargin = Glass.dpi(this, 4f);
        card.addView(showKeyCheck, showParams);
        showKeyCheck.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                if (keyEdit == null) return;
                keyEdit.setTransformationMethod(isChecked ? null : PasswordTransformationMethod.getInstance());
                keyEdit.setSelection(keyEdit.length());
            }
        });

        card.addView(fieldLabel("Model"));
        modelEdit = Glass.input(this, ProviderClient.defaultModel(ProviderClient.PROVIDERS[selectedProviderIndex]), true);
        modelEdit.setTypeface(Typeface.MONOSPACE);
        modelEdit.setText(editing != null ? editing.model : ProviderClient.defaultModel(ProviderClient.PROVIDERS[selectedProviderIndex]));
        card.addView(modelEdit);

        card.addView(fieldLabel("Base URL"));
        baseEdit = Glass.input(this, ProviderClient.defaultBase(ProviderClient.PROVIDERS[selectedProviderIndex]),
                true);
        baseEdit.setTypeface(Typeface.MONOSPACE);
        if (editing != null) baseEdit.setText(editing.baseUrl);
        card.addView(baseEdit);
        TextView baseHint = Glass.text(this, "Leave blank to use the provider's default endpoint. Editable for proxies and local models.", 11.5f, Glass.DIM, false);
        baseHint.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = Glass.dpi(this, 6f);
        card.addView(baseHint, hintParams);

        providerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (baseEdit == null || modelEdit == null) return;
                String oldDefaultBase = ProviderClient.defaultBase(ProviderClient.PROVIDERS[previousProviderIndex]);
                String newDefaultBase = ProviderClient.defaultBase(ProviderClient.PROVIDERS[position]);
                String oldDefaultModel = ProviderClient.defaultModel(ProviderClient.PROVIDERS[previousProviderIndex]);
                String newDefaultModel = ProviderClient.defaultModel(ProviderClient.PROVIDERS[position]);
                String base = baseEdit.getText().toString().trim();
                if (base.isEmpty() || base.equals(oldDefaultBase)) baseEdit.setText(newDefaultBase);
                baseEdit.setHint(newDefaultBase.isEmpty() ? "https://api.example.com/v1" : newDefaultBase);
                String model = modelEdit.getText().toString().trim();
                if (model.isEmpty() || model.equals(oldDefaultModel)) modelEdit.setText(newDefaultModel);
                modelEdit.setHint(newDefaultModel);
                previousProviderIndex = position;
                selectedProviderIndex = position;
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        content.addView(card);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsParams.bottomMargin = Glass.dpi(this, 12f);
        content.addView(buttons, buttonsParams);

        TextView cancel = Glass.button(this, "Cancel", false);
        TextView save = Glass.button(this, formIsNew ? "Save & Test" : "Save Changes", true);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                mode = MODE_LIST;
                editing = null;
                render();
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveForm(); }
        });
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(0, Glass.dpi(this, 46f), 1f);
        cancelParams.rightMargin = Glass.dpi(this, 8f);
        buttons.addView(cancel, cancelParams);
        buttons.addView(save, new LinearLayout.LayoutParams(0, Glass.dpi(this, 46f), 1.6f));

        TextView secure = Glass.text(this,
                "AES-256-GCM encryption via Android Keystore. The decrypted key stays in memory only while this app is open.",
                11.5f, Glass.DIM, false);
        secure.setGravity(Gravity.CENTER);
        secure.setLineSpacing(0f, 1.15f);
        content.addView(secure);
    }

    private void saveForm() {
        String label = labelEdit.getText().toString().trim();
        String keyValue = keyEdit.getText().toString().trim();
        String provider = ProviderClient.PROVIDERS[selectedProviderIndex];
        String model = modelEdit.getText().toString().trim();
        String base = baseEdit.getText().toString().trim();
        if (label.isEmpty()) label = ProviderClient.displayName(provider) + " key";
        if (keyValue.isEmpty()) {
            Toast.makeText(this, "Enter an API key", Toast.LENGTH_SHORT).show();
            return;
        }
        if (model.isEmpty()) model = ProviderClient.defaultModel(provider);
        if (editing == null) {
            editing = store.add(label, provider, keyValue, base, model);
        } else {
            editing.label = label;
            editing.provider = provider;
            editing.key = keyValue;
            editing.baseUrl = base;
            editing.model = model;
            editing.lastStatus = "";
            editing.lastMessage = "";
        }
        final ApiKey saved = editing;
        if (!store.saveNow()) {
            Toast.makeText(this, store.getError() == null ? "Couldn't save key" : store.getError(),
                    Toast.LENGTH_LONG).show();
            return;
        }
        editing = null;
        mode = MODE_LIST;
        render();
        startTest(saved);
    }

    private static String maskKey(String key) {
        if (key == null || key.isEmpty()) return "••••••••";
        if (key.length() <= 10) return "••••••••";
        return key.substring(0, Math.min(5, key.length())) + "••••••"
                + key.substring(key.length() - 4);
    }
}
