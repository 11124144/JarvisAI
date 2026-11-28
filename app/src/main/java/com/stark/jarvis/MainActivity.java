package com.stark.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.util.Base64;
import android.webkit.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;

public class MainActivity extends Activity {
    private ValueCallback<Uri[]> filePathCallback;
    private MediaPlayer mp;
    private WebView wv;
    private volatile boolean isSpeaking = false;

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
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wv = new WebView(this);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        wv.addJavascriptInterface(new JarvisBridge(), "AndroidJarvis");
        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                filePathCallback = cb;
                startActivityForResult(p.createIntent(), 100);
                return true;
            }
        });
        setContentView(wv);
        wv.loadUrl("file:///android_asset/index.html");

        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else {
            Intent sv = new Intent(this, JarvisBgService.class); if (Build.VERSION.SDK_INT >= 26) startForegroundService(sv); else startService(sv);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) Intent sv = new Intent(this, JarvisBgService.class); if (Build.VERSION.SDK_INT >= 26) startForegroundService(sv); else startService(sv);
    }

    private void startDirectMic() {
        new Thread(() -> {
            int rate = 16000;
            int minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord rec = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, 4096));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) return;
            rec.startRecording();
            runOnUiThread(() -> wv.evaluateJavascript("document.getElementById('stateTag').innerText='МИКРОФОН АКТИВЕН';", null));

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

                if (avg > 450) {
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
                        if (audioData.length > 6400) recognizeWav(audioData);
                    }
                }
            }
        }).start();
    }
    private void recognizeWav(byte[] pcm) {
        try {
            URL url = new URL("https://google.com");
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "audio/l16; rate=16000;");
            c.setDoOutput(true);
            try (OutputStream os = c.getOutputStream()) { os.write(pcm); }
            if (c.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                String line, best = "";
                while ((line = br.readLine()) != null) {
                    int idx = line.indexOf("\"transcript\":\"");
                    if (idx != -1) {
                        int end = line.indexOf("\"", idx + 14);
                        if (end > idx) { best = line.substring(idx + 14, end); break; }
                    }
                }
                if (!best.isEmpty()) {
                    final String heard = best.replace("'", "");
                    runOnUiThread(() -> wv.evaluateJavascript("onVoiceHeard('" + heard + "');", null));
                }
            }
        } catch (Exception ignored) {}
    }

    public class JarvisBridge {
        @JavascriptInterface
        public void speak(final String text) {
            new Thread(() -> {
                isSpeaking = true;
                File f = new File(getCacheDir(), "jarvis_dub_" + Math.abs(text.hashCode()) + ".mp3");
                String lastErr = "нет ответа";
                if (!f.exists() || f.length() < 400) {
                    String apiUrl = new String(Base64.decode("aHR0cHM6Ly9hcGkuZmlzaC5hdWRpby92MS90dHM=", 0));
                    String[] models = {"s1", "speech-1.6", "speech-1.5"};
                    outer:
                    for (String k : KEYS) {
                        for (String m : models) {
                            try {
                                HttpURLConnection c = (HttpURLConnection) new URL(apiUrl).openConnection();
                                c.setRequestMethod("POST");
                                c.setRequestProperty("Authorization", "Bearer " + k);
                                c.setRequestProperty("Content-Type", "application/json");
                                c.setRequestProperty("model", m);
                                c.setConnectTimeout(6000);
                                c.setReadTimeout(8000);
                                c.setDoOutput(true);
                                String body = "{\"text\":\"" + text.replace("\"", "") + "\",\"reference_id\":\"4c3eaacc1a0545cdb0295bfddf3e3785\",\"format\":\"mp3\"}";
                                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                                int code = c.getResponseCode();
                                lastErr = "HTTP " + code;
                                if (code == 200) {
                                    try (InputStream is = c.getInputStream(); FileOutputStream fos = new FileOutputStream(f)) {
                                        is.transferTo(fos);
                                    }
                                    if (f.length() > 400) break outer;
                                }
                            } catch (Exception e) {
                                lastErr = e.getClass().getSimpleName();
                            }
                        }
                    }
                }
                final String statusMsg = lastErr;
                runOnUiThread(() -> {
                    try {
                        if (f.exists() && f.length() > 400) {
                            if (mp != null) mp.release();
                            mp = new MediaPlayer();
                            mp.setDataSource(f.getAbsolutePath());
                            mp.setOnCompletionListener(m -> isSpeaking = false);
                            mp.prepare();
                            mp.start(); wv.evaluateJavascript("document.getElementById('subStatus').innerText='ГОЛОС ДЖАРВИСА (" + f.length() + " байт)';", null);
                        } else {
                            isSpeaking = false;
                            wv.evaluateJavascript("document.getElementById('subStatus').innerText='Ошибка звука: " + statusMsg + "';", null);
                        }
                    } catch (Exception e) {
                        isSpeaking = false;
                        wv.evaluateJavascript("document.getElementById('subStatus').innerText='Ошибка плеера: " + e.getClass().getSimpleName() + "';", null);
                    }
                });
            }).start();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 100 && filePathCallback != null) {
            filePathCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            filePathCallback = null;
        }
    }
}
