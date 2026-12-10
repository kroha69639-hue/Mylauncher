package com.mylauncher.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private Prefs prefs;
    private File gameDir;
    private VersionManager versionManager;
    private GameDownloader downloader;

    private Spinner spinnerVersion;
    private CheckBox chkSnapshots;
    private TextView txtStatus, txtAccount;
    private ProgressBar progress;
    private Button btnPlay, btnRefresh;

    private List<VersionManager.Version> allVersions = new ArrayList<>();
    private List<VersionManager.Version> shown = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean busy = false;

    /** Папка игры (.minecraft) внутри памяти приложения. */
    public static File getGameDir(Activity a) {
        File base = a.getExternalFilesDir(null);
        if (base == null) base = a.getFilesDir();
        File dir = new File(base, ".minecraft");
        dir.mkdirs();
        return dir;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new Prefs(this);
        gameDir = getGameDir(this);
        versionManager = new VersionManager(gameDir);

        spinnerVersion = findViewById(R.id.spinnerVersion);
        chkSnapshots = findViewById(R.id.chkSnapshots);
        txtStatus = findViewById(R.id.txtStatus);
        txtAccount = findViewById(R.id.txtAccount);
        progress = findViewById(R.id.progress);
        btnPlay = findViewById(R.id.btnPlay);
        btnRefresh = findViewById(R.id.btnRefresh);

        chkSnapshots.setChecked(prefs.getShowSnapshots());
        chkSnapshots.setOnCheckedChangeListener((b, checked) -> {
            prefs.setShowSnapshots(checked);
            fillSpinner();
        });

        btnRefresh.setOnClickListener(v -> loadVersions());
        btnPlay.setOnClickListener(v -> onPlay());
        findViewById(R.id.btnSettings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.btnLogin).setOnClickListener(v -> onLogin());

        // Сначала показываем кэш, потом обновляем из интернета
        allVersions = versionManager.loadCached();
        fillSpinner();
        loadVersions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String name = prefs.getAccountName();
        txtAccount.setText(name != null ? name : getString(R.string.not_logged_in));
    }

    private void loadVersions() {
        txtStatus.setText("Загружаю список версий…");
        btnRefresh.setEnabled(false);
        new Thread(() -> {
            try {
                List<VersionManager.Version> list = versionManager.loadOnline();
                ui.post(() -> {
                    allVersions = list;
                    fillSpinner();
                    txtStatus.setText("Версий доступно: " + shown.size());
                    btnRefresh.setEnabled(true);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    txtStatus.setText(allVersions.isEmpty()
                            ? "Нет интернета: список версий не загружен"
                            : "Нет интернета — показан сохранённый список");
                    btnRefresh.setEnabled(true);
                });
            }
        }).start();
    }

    private void fillSpinner() {
        shown = VersionManager.filter(allVersions, chkSnapshots.isChecked());
        ArrayAdapter<VersionManager.Version> adapter =
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, shown);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerVersion.setAdapter(adapter);

        String last = prefs.getLastVersion();
        if (last != null) {
            for (int i = 0; i < shown.size(); i++) {
                if (shown.get(i).id.equals(last)) {
                    spinnerVersion.setSelection(i);
                    break;
                }
            }
        }
    }

    private void onPlay() {
        if (busy) {
            if (downloader != null) downloader.cancel();
            return;
        }
        Object sel = spinnerVersion.getSelectedItem();
        if (!(sel instanceof VersionManager.Version)) {
            Toast.makeText(this, "Сначала выбери версию", Toast.LENGTH_SHORT).show();
            return;
        }
        VersionManager.Version v = (VersionManager.Version) sel;
        prefs.setLastVersion(v.id);

        busy = true;
        btnPlay.setText("ОТМЕНА");
        progress.setVisibility(View.VISIBLE);
        progress.setProgress(0);

        downloader = new GameDownloader(gameDir);
        new Thread(() -> {
            try {
                downloader.downloadVersion(v, new GameDownloader.Listener() {
                    @Override public void onStatus(String text) { ui.post(() -> txtStatus.setText(text)); }
                    @Override public void onProgress(int p) { ui.post(() -> progress.setProgress(p)); }
                });
                ui.post(() -> {
                    finishBusy();
                    launchGame(v);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    finishBusy();
                    txtStatus.setText("Ошибка: " + e.getMessage());
                });
            }
        }).start();
    }

    private void finishBusy() {
        busy = false;
        btnPlay.setText(R.string.play);
        progress.setVisibility(View.GONE);
    }

    /**
     * ЭТАП 3: здесь будет запуск Java внутри телефона.
     * Пока показываем, что файлы готовы.
     */
    private void launchGame(VersionManager.Version v) {
        new AlertDialog.Builder(this)
                .setTitle("Файлы " + v.id + " готовы")
                .setMessage("Все файлы версии скачаны и проверены.\n\n"
                        + "Запуск самой игры добавим на следующем этапе: "
                        + "для него нужна Java для Android и графический переходник.\n\n"
                        + "Память для игры: " + prefs.getRamMb() + " МБ")
                .setPositiveButton("OK", null)
                .show();
    }

    /** ЭТАП 2: вход через аккаунт Microsoft. */
    private void onLogin() {
        new AlertDialog.Builder(this)
                .setTitle("Вход через Microsoft")
                .setMessage("Вход добавим на следующем этапе. "
                        + "Играть можно будет только с купленной Minecraft Java Edition.")
                .setPositiveButton("OK", null)
                .show();
    }
}
