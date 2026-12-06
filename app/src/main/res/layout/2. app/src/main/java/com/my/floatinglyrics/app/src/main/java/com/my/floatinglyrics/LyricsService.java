package com.my.floatinglyrics;

import android.app.Notification;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class LyricsService extends NotificationListenerService {
    private WindowManager windowManager;
    private TextView floatingView;
    private WindowManager.LayoutParams params;
    private String lastSong = "";

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        floatingView = new TextView(this);
        floatingView.setText("🎵 गाने का इंतज़ार है...");
        floatingView.setTextColor(Color.WHITE);
        floatingView.setBackgroundColor(Color.parseColor("#CC000000"));
        floatingView.setPadding(30, 20, 30, 20);
        floatingView.setTextSize(15f);

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = 150;

        floatingView.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x; initialY = params.y;
                        initialTouchX = event.getRawX(); initialTouchY = event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = initialX + (int) (event.getRawX() - initialTouchX);
                        params.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(floatingView, params);
                        return true;
                }
                return false;
            }
        });
        windowManager.addView(floatingView, params);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (Notification.CATEGORY_TRANSPORT.equals(sbn.getNotification().category) || sbn.getNotification().extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
            CharSequence title = sbn.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence artist = sbn.getNotification().extras.getCharSequence(Notification.EXTRA_TEXT);
            if (title != null && artist != null) {
                String songKey = title + " - " + artist;
                if (!songKey.equals(lastSong)) {
                    lastSong = songKey;
                    fetchAndSaveLyrics(title.toString(), artist.toString());
                }
            }
        }
    }

    private void fetchAndSaveLyrics(String title, String artist) {
        new Thread(() -> {
            String safeName = (title + "_" + artist).replaceAll("[^a-zA-Z0-9]", "_") + ".txt";
            File dir = new File(getExternalFilesDir(null), "SavedLyrics");
            if (!dir.exists()) dir.mkdirs();
            File file = new File(dir, safeName);

            if (file.exists()) {
                try (BufferedReader br = new BufferedReader(new FileReader(file))) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line).append("\n");
                    updateUI("💾 (Saved)\n" + sb);
                    return;
                } catch (Exception ignored) {}
            }

            updateUI("🔍 लिरिक्स खोज रहे हैं: " + title);
            try {
                String urlStr = "https://lrclib.net" + URLEncoder.encode(title, "UTF-8")
                        + "&artist_name=" + URLEncoder.encode(artist, "UTF-8");
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestProperty("User-Agent", "FloatingLyricsApp/1.0");
                if (conn.getResponseCode() == 200) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder res = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) res.append(line);
                    reader.close();
                    String lyrics = new JSONObject(res.toString()).optString("plainLyrics", "लिरिक्स नहीं मिले");
                    try (FileWriter fw = new FileWriter(file)) { fw.write(lyrics); }
                    updateUI("🎵 " + title + "\n\n" + lyrics);
                } else {
                    updateUI("❌ लिरिक्स नहीं मिले");
                }
            } catch (Exception e) {
                updateUI("⚠️ इंटरनेट एरर");
            }
        }).start();
    }

    private void updateUI(String text) {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (floatingView != null) floatingView.setText(text);
        });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (floatingView != null) windowManager.removeView(floatingView);
    }
                            }
