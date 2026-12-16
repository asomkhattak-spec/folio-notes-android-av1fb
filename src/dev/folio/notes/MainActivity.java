package dev.folio.notes;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.WindowManager;

public class MainActivity extends Activity {
    private FolioView view;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.parseColor("#0B0B12"));
        getWindow().setNavigationBarColor(Color.parseColor("#0B0B12"));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        view = new FolioView(this, new NoteStore(getFilesDir(), true));
        setContentView(view);
    }

    @Override
    public void onBackPressed() {
        if (view.handleBack()) return;
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (view != null) view.refreshFromStore();
    }

    @Override
    protected void onPause() {
        super.onPause();
        view.saveNow();
    }

    @Override
    protected void onDestroy() {
        view.saveNow();
        super.onDestroy();
    }
}
