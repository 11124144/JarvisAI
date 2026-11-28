package com.stark.jarvis;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaPlayer;
import android.os.*;
import android.speech.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;

public class JarvisBgService extends Service {
    private SpeechRecognizer sr;
    private MediaPlayer mp;
    private final String[] KEYS = {
        "sk-fish-rxFhWzKUiM3AsCC31ZLC7XhXBtjFCfWSZouE09Mpwt0",
        "sk-fish-yaKTwrulYzkcicRhQeYrrX8XWFjh6rEskrW_LCsP97Q",
        "sk-fish-_4aMPGagH1jOmFPnf4adVLBtaHAilaXOJCMksTfabIU",
        "sk-fish-HZ_P4qZg6B8lBhFeHbfGbx8wAcmCFkMJ4hF2pKhunjo",
        "sk-fish-O2QYVeqQnRG0IRAolio-R6si56DGy4h-zRJed_xNe6o",
        "sk-fish-WNh2lmsKHKliuOkSCJs0BM4ow2N9waykO5te_VUWViU",
        "sk-fish-cdpJPGg7pD6U0ZWGoTk0G4LZAwA48f0B0vF1Zeb9Nr0"
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String chId = "jarvis_core";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(chId, "J.A.R.V.I.S. Background", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        Notification n = new Notification.Builder(this, chId)
                .setContentTitle("J.A.R.V.I.S. активен")
                .setContentText("Постоянный голосовой канал в фоне, сэр.")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(1, n);
        } catch (Exception ignored) {}

        if (sr == null) initBgMic();
        return START_STICKY;
    }

    private void initBgMic() {
        try {
            sr = SpeechRecognizer.createSpeechRecognizer(this);
            sr.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float r) {}
                @Override public void onBufferReceived(byte[] b) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onPartialResults(Bundle p) {}
                @Override public void onEvent(int t, Bundle b) {}
                @Override public void onError(int e) { restartMic(); }
                @Override public void onResults(Bundle r) {
                    ArrayList<String> list = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) handleSpeech(list.get(0));
                    restartMic();
                }
            });
            restartMic();
        } catch (Exception ignored) {}
    }

    private void restartMic() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU");
                sr.startListening(i);
            } catch (Exception ignored) {}
        }, 250);
    }

    private void handleSpeech(String raw) {
        String low = raw.toLowerCase();
        if (!low.contains("джарвис") && !low.contains("арвис") && !low.contains("jarvis")) return;
        String q = low.replace("джарвис", "").replace("арвис", "").replace("jarvis", "").trim();
        if (q.isEmpty()) { speakJarvis("Да, сэр?"); return; }
        if (q.contains("создан") || q.contains("создал")) speakJarvis("Меня создали и запрограммировали лично вы, сэр.");
        else if (q.contains("боевой") || q.contains("протокол")) speakJarvis("Боевой протокол активирован, сэр.");
        else if (q.contains("брат") || q.contains("поздоровайся")) speakJarvis("Приветствую вас в мастерской, сэр.");
        else if (q.contains("погода") || q.contains("актау")) speakJarvis("В Актау сейчас прохладно, около шести градусов тепла, сэр.");
        else speakJarvis("Системы работают в штатном режиме, сэр.");
    }

    private void speakJarvis(String text) {
        new Thread(() -> {
            File f = new File(getCacheDir(), "bg_" + Math.abs(text.hashCode()) + ".mp3");
            if (!f.exists() || f.length() < 400) {
                for (String k : KEYS) {
                    try {
                        HttpURLConnection c = (HttpURLConnection) new URL("https://fish.audio").openConnection();
                        c.setRequestMethod("POST");
                        c.setRequestProperty("Authorization", "Bearer " + k);
                        c.setRequestProperty("Content-Type", "application/json");
                        c.setRequestProperty("model", "s1");
                        c.setDoOutput(true);
                        String body = "{\"text\":\"" + text + "\",\"reference_id\":\"4c3eaacc1a0545cdb0295bfddf3e3785\",\"format\":\"mp3\"}";
                        try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                        if (c.getResponseCode() == 200) {
                            try (InputStream is = c.getInputStream(); FileOutputStream fos = new FileOutputStream(f)) {
                                int b;
                                while ((b = is.read()) != -1) fos.write(b);
                            }
                            if (f.length() > 400) break;
                        }
                    } catch (Exception ignored) {}
                }
            }
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    if (f.exists() && f.length() > 400) {
                        if (mp != null) mp.release();
                        mp = new MediaPlayer();
                        mp.setDataSource(f.getAbsolutePath());
                        mp.prepare();
                        mp.start();
                    }
                } catch (Exception ignored) {}
            });
        }).start();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
