package com.stark.jarvis;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.os.*;
import android.util.Base64;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.ByteBuffer;

public class JarvisBgService extends Service {
    private MediaPlayer mp;
    private volatile boolean isSpeaking = false;
    private volatile boolean started = false;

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
        String chId = "jarvis_bg_voice";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(chId, "J.A.R.V.I.S. Фоновый канал", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        Notification n = new Notification.Builder(this, chId)
                .setContentTitle("J.A.R.V.I.S. активен в фоне")
                .setContentText("Микрофон включён. Болтайте свободно, сэр.")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(1, n);
        } catch (Exception ignored) {}

        if (!started) {
            started = true;
            speakJarvis("Фоновый канал связи активирован. Можете запускать игру, сэр.");
            startBgMic();
        }
        return START_STICKY;
    }

    private void startBgMic() {
        new Thread(() -> {
            int rate = 16000;
            int minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord rec = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, 4096));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) return;
            rec.startRecording();

            ByteBuffer buf = ByteBuffer.allocateDirect(2048);
            ByteArrayOutputStream pcm = new ByteArrayOutputStream();
            boolean talking = false;
            int silentChunks = 0;

            while (true) {
                buf.clear();
                int read = rec.read(buf, 2048);
                if (read <= 0 || isSpeaking) { pcm.reset(); talking = false; continue; }
                long sum = 0;
                for (int i = 0; i + 1 < read; i += 2) {
                    short sample = (short) ((buf.get(i) & 0xff) | (buf.get(i + 1) << 8));
                    sum += Math.abs(sample);
                }
                double avg = sum / (double) (read / 2);

                if (avg > 420) {
                    talking = true;
                    silentChunks = 0;
                    for (int i = 0; i < read; i++) pcm.write(buf.get(i));
                } else if (talking) {
                    silentChunks++;
                    for (int i = 0; i < read; i++) pcm.write(buf.get(i));
                    if (silentChunks >= 12) {
                        byte[] audioData = pcm.toByteArray();
                        pcm.reset();
                        talking = false;
                        if (audioData.length > 6400) processVoice(audioData);
                    }
                }
            }
        }).start();
    }
    private void processVoice(byte[] pcm) {
        try {
            URL url = new URL("https://google.com");
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "audio/l16; rate=16000;");
            c.setDoOutput(true);
            try (OutputStream os = c.getOutputStream()) { os.write(pcm); }
            if (c.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                String line, heard = "";
                while ((line = br.readLine()) != null) {
                    int idx = line.indexOf("\"transcript\":\"");
                    if (idx != -1) {
                        int end = line.indexOf("\"", idx + 14);
                        if (end > idx) { heard = line.substring(idx + 14, end); break; }
                    }
                }
                if (heard.length() >= 2) {
                    String q = heard.toLowerCase();
                    String reply = "";
                    if (q.contains("создан") || q.contains("создал")) reply = "Меня создали и запрограммировали лично вы, сэр.";
                    else if (q.contains("привет") || q.contains("здравствуй")) reply = "К вашим услугам, сэр.";
                    else if (q.contains("боевой") || q.contains("протокол")) reply = "Боевой протокол активирован, сэр.";
                    else if (q.contains("погода") || q.contains("актау")) reply = "В Актау сейчас около шести градусов тепла, сэр.";
                    else if (q.contains("брат") || q.contains("друг")) reply = "Приветствую вас в игре, сэр.";
                    else {
                        try {
                            String aiUrl = "https://pollinations.ai" + URLEncoder.encode("Ты Д.Ж.А.Р.В.И.С., ИИ Тони Старка. Болтай с пользователем во время игры в Roblox, шути, обращайся на сэр. Ответь 1 коротким предложением: " + heard, "UTF-8");
                            HttpURLConnection ac = (HttpURLConnection) new URL(aiUrl).openConnection();
                            ac.setConnectTimeout(4500);
                            ac.setReadTimeout(5000);
                            if (ac.getResponseCode() == 200) {
                                BufferedReader abr = new BufferedReader(new InputStreamReader(ac.getInputStream(), "UTF-8"));
                                StringBuilder sb = new StringBuilder();
                                String al;
                                while ((al = abr.readLine()) != null) sb.append(al).append(" ");
                                String res = sb.toString().trim();
                                if (!res.isEmpty() && !res.contains("Pollinations")) reply = res;
                            }
                        } catch (Exception ignored) {}
                        if (reply.isEmpty()) reply = "Я на связи и слежу за игрой, сэр.";
                    }
                    if (!reply.toLowerCase().contains("сэр")) reply = reply.replaceAll("[.!?]+$", "") + ", сэр.";
                    speakJarvis(reply);
                }
            }
        } catch (Exception ignored) {}
    }

    private void speakJarvis(final String text) {
        new Thread(() -> {
            isSpeaking = true;
            File f = new File(getCacheDir(), "bg_v16_clean_" + Math.abs(text.hashCode()) + ".mp3");
            if (!f.exists() || f.length() < 400) {
                String apiUrl = new String(Base64.decode("aHR0cHM6Ly9hcGkuZmlzaC5hdWRpby92MS90dHM=", 0));
                for (String k : KEYS) {
                    try {
                        HttpURLConnection c = (HttpURLConnection) new URL(apiUrl).openConnection();
                        c.setRequestMethod("POST");
                        c.setRequestProperty("Authorization", "Bearer " + k);
                        c.setRequestProperty("Content-Type", "application/json");
                        c.setRequestProperty("model", "speech-1.6");
                        c.setConnectTimeout(6000);
                        c.setReadTimeout(8000);
                        c.setDoOutput(true);
                        String body = "{\"text\":\"" + text.replace("\"", "") + "\",\"reference_id\":\"4c3eaacc1a0545cdb0295bfddf3e3785\",\"format\":\"mp3\"}";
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
                        mp.setOnCompletionListener(m -> isSpeaking = false);
                        mp.prepare();
                        mp.start();
                    } else { isSpeaking = false; }
                } catch (Exception e) { isSpeaking = false; }
            });
        }).start();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
