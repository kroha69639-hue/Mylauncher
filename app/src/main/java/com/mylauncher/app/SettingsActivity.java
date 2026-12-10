package com.mylauncher.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

public class SettingsActivity extends Activity {

    private static final int RAM_STEP = 128;   // шаг ползунка в МБ
    private static final int RAM_MIN = 512;

    private Prefs prefs;
    private SeekBar seekRam, seekScale;
    private TextView txtRam, txtScale, txtGameDir;
    private CheckBox chkFps;
    private File gameDir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        prefs = new Prefs(this);
        gameDir = MainActivity.getGameDir(this);

        seekRam = findViewById(R.id.seekRam);
        seekScale = findViewById(R.id.seekScale);
        txtRam = findViewById(R.id.txtRam);
        txtScale = findViewById(R.id.txtScale);
        txtGameDir = findViewById(R.id.txtGameDir);
        chkFps = findViewById(R.id.chkFps);
        TextView txtRamHint = findViewById(R.id.txtRamHint);

        // ОЗУ: максимум — половина памяти телефона
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        int totalMb = (int) (mi.totalMem / (1024 * 1024));
        int maxRam = Math.max(RAM_MIN + RAM_STEP, totalMb / 2);
        seekRam.setMax((maxRam - RAM_MIN) / RAM_STEP);
        seekRam.setProgress(Math.max(0, (prefs.getRamMb() - RAM_MIN) / RAM_STEP));
        txtRamHint.setText("В телефоне " + totalMb + " МБ. Больше половины ставить нельзя — Android закроет игру.");
        updateRamText();
        seekRam.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { updateRamText(); }
        });

        // Масштаб разрешения 25%…100%
        seekScale.setProgress(prefs.getScalePercent() - 25);
        updateScaleText();
        seekScale.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { updateScaleText(); }
        });

        chkFps.setChecked(prefs.getShowFps());
        updateDirText();

        findViewById(R.id.btnClear).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("Удалить файлы игры?")
                        .setMessage("Все скачанные версии будут удалены. Миры в папке saves тоже!")
                        .setPositiveButton("Удалить", (d, w) -> {
                            FileUtil.deleteRecursive(gameDir);
                            gameDir.mkdirs();
                            updateDirText();
                        })
                        .setNegativeButton("Отмена", null)
                        .show());

        findViewById(R.id.btnSave).setOnClickListener(v -> {
            prefs.setRamMb(ramValue());
            prefs.setScalePercent(seekScale.getProgress() + 25);
            prefs.setShowFps(chkFps.isChecked());
            Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private int ramValue() {
        return RAM_MIN + seekRam.getProgress() * RAM_STEP;
    }

    private void updateRamText() {
        txtRam.setText(ramValue() + " МБ");
    }

    private void updateScaleText() {
        txtScale.setText((seekScale.getProgress() + 25) + "%");
    }

    private void updateDirText() {
        long mb = FileUtil.dirSize(gameDir) / (1024 * 1024);
        txtGameDir.setText(gameDir.getAbsolutePath() + "\nЗанято: " + mb + " МБ");
    }

    /** Чтобы не писать пустые методы каждый раз. */
    private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar s) {}
        @Override public void onStopTrackingTouch(SeekBar s) {}
    }
}
