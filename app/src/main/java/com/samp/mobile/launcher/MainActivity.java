package com.samp.mobile.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQUEST_STORAGE_PERMISSION = 1001;

    private static final String PREFS_NAME = "travis_launcher_prefs";
    private static final String PREF_NICKNAME = "nickname";

    private static final String GAME_ROOT = "/storage/emulated/0/GTA";
    private static final String SERVER_HOST = "178.130.53.123";
    private static final int SERVER_PORT = 1153;

    private EditText nicknameInput;
    private TextView cacheStatusText;
    private Button startButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Полноэкранный режим: скрываем статус-бар и панель навигации.
        getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                        | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        );

        setContentView(com.samp.mobile.R.layout.activity_travis_main);

        nicknameInput = findViewById(com.samp.mobile.R.id.nicknameInput);
        cacheStatusText = findViewById(com.samp.mobile.R.id.cacheStatusText);
        startButton = findViewById(com.samp.mobile.R.id.startButton);

        Button btnVk = findViewById(com.samp.mobile.R.id.btnVk);
        Button btnTg = findViewById(com.samp.mobile.R.id.btnTg);

        loadNickname();

        btnVk.setOnClickListener(v -> openUrl("https://vk.ru/trv_rp"));
        btnTg.setOnClickListener(v -> openUrl("https://t.me/trv_rp"));

        startButton.setOnClickListener(v -> onStartGameClicked());

        requestStorageAccessIfNeeded();
        refreshCacheStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Пользователь мог вернуться из системных настроек разрешения.
        if (nicknameInput != null) {
            refreshCacheStatus();
        }
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadNickname() {
        SharedPreferences preferences =
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        String savedNickname = preferences.getString(PREF_NICKNAME, "");
        nicknameInput.setText(savedNickname);
    }

    private void saveNickname(String nickname) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(PREF_NICKNAME, nickname)
                .apply();
    }

    private boolean isNicknameValid(String nickname) {
        return nickname != null
                && nickname.trim().length() >= 3
                && nickname.contains("_");
    }

    private void onStartGameClicked() {
        String nickname = nicknameInput.getText().toString().trim();

        if (!isNicknameValid(nickname)) {
            nicknameInput.setError("Минимум 3 символа и знак \"_\"");
            nicknameInput.requestFocus();
            return;
        }

        saveNickname(nickname);

        if (!hasStorageAccess()) {
            requestStorageAccessIfNeeded();
            Toast.makeText(
                    this,
                    "Предоставьте доступ к файлам и повторите запуск",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        if (!isGameCacheValid()) {
            refreshCacheStatus();
            Toast.makeText(
                    this,
                    "Папка GTA не найдена или в ней отсутствует data/texdb",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        if (!writeSettings(nickname)) {
            Toast.makeText(
                    this,
                    "Не удалось записать settings.ini",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        launchGame();
    }

    private void requestStorageAccessIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    Intent intent = new Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + getPackageName())
                    );
                    startActivity(intent);
                } catch (Exception e) {
                    Intent intent = new Intent(
                            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION
                    );
                    startActivity(intent);
                }
            }
        } else {
            List<String> permissionsToRequest = new ArrayList<>();

            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }

            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
                    && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }

            if (!permissionsToRequest.isEmpty()) {
                requestPermissions(
                        permissionsToRequest.toArray(new String[0]),
                        REQUEST_STORAGE_PERMISSION
                );
            }
        }
    }

    private boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }

        boolean readGranted = checkSelfPermission(
                Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED;

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            boolean writeGranted = checkSelfPermission(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED;
            return readGranted && writeGranted;
        }

        return readGranted;
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_STORAGE_PERMISSION) {
            refreshCacheStatus();

            if (!hasStorageAccess()) {
                Toast.makeText(
                        this,
                        "Для работы лаунчера требуется доступ к файлам",
                        Toast.LENGTH_LONG
                ).show();
            }
        }
    }

    private boolean isGameCacheValid() {
        File gameDirectory = new File(GAME_ROOT);

        if (!gameDirectory.isDirectory()) {
            return false;
        }

        File dataDirectory = new File(gameDirectory, "data");
        File texdbDirectory = new File(gameDirectory, "texdb");

        return dataDirectory.isDirectory() || texdbDirectory.isDirectory();
    }

    private void refreshCacheStatus() {
        if (cacheStatusText == null) {
            return;
        }

        if (!hasStorageAccess()) {
            cacheStatusText.setText("● Нет разрешения на доступ к файлам");
            cacheStatusText.setTextColor(Color.rgb(251, 191, 36));
            return;
        }

        if (isGameCacheValid()) {
            cacheStatusText.setText("● Кэш игры найден");
            cacheStatusText.setTextColor(Color.rgb(134, 239, 172));
        } else {
            cacheStatusText.setText("● Кэш игры не найден (проверьте папку GTA)");
            cacheStatusText.setTextColor(Color.rgb(248, 113, 113));
        }
    }

    private boolean writeSettings(String nickname) {
        File sampDirectory = new File(GAME_ROOT, "SAMP");
        File settingsFile = new File(sampDirectory, "settings.ini");

        try {
            if (!sampDirectory.exists() && !sampDirectory.mkdirs()) {
                return false;
            }

            List<String> lines = new ArrayList<>();

            if (settingsFile.isFile()) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(
                                new FileInputStream(settingsFile),
                                StandardCharsets.UTF_8
                        ))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        lines.add(line);
                    }
                }
            }

            // Удаляем прежнюю секцию [client], сохраняя остальные секции.
            List<String> updatedLines = new ArrayList<>();
            boolean insideClientSection = false;
            boolean clientSectionWritten = false;

            for (String line : lines) {
                String trimmed = line.trim();

                if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                    if (insideClientSection) {
                        insideClientSection = false;
                    }

                    if ("[client]".equalsIgnoreCase(trimmed)) {
                        if (!clientSectionWritten) {
                            appendClientSection(updatedLines, nickname);
                            clientSectionWritten = true;
                        }
                        insideClientSection = true;
                        continue;
                    }
                }

                if (!insideClientSection) {
                    updatedLines.add(line);
                }
            }

            if (!clientSectionWritten) {
                if (!updatedLines.isEmpty()
                        && !TextUtils.isEmpty(updatedLines.get(updatedLines.size() - 1))) {
                    updatedLines.add("");
                }
                appendClientSection(updatedLines, nickname);
            }

            StringBuilder output = new StringBuilder();
            for (String line : updatedLines) {
                output.append(line).append('\n');
            }

            try (FileOutputStream stream = new FileOutputStream(settingsFile, false)) {
                stream.write(output.toString().getBytes(StandardCharsets.UTF_8));
                stream.flush();
            }

            return true;

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private void appendClientSection(List<String> lines, String nickname) {
        lines.add("[client]");
        lines.add("name = " + nickname);
        lines.add("host = " + SERVER_HOST);
        lines.add("port = " + SERVER_PORT);
    }

    private void launchGame() {
        try {
            Intent intent = new Intent();
            intent.setClassName(
                    "com.samp.mobile",
                    "com.samp.mobile.game.SAMP"
            );
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(
                    this,
                    "Не удалось запустить игровой экран. Проверьте регистрацию SAMP в манифесте.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }
    }
