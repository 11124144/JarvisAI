package com.stark.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.webkit.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

public class MainActivity extends Activity {
    private ValueCallback<Uri[]> filePathCallback;
    private MediaPlayer mp;
    private TextToSpeech tts;
    private WebView wv;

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
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        Intent svc = new Intent(this, JarvisBgService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc);
        else startService(svc);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("ru", "RU"));
                tts.setPitch(0.85f);
                tts.setSpeechRate(1.1f);
            }
        });

        wv = new WebView(this);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        wv.addJavascriptInterface(new JarvisBridge(), "AndroidJarvis");

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.grant(request.getResources());
            }
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                filePathCallback = cb;
                startActivityForResult(params.createIntent(), 100);
                return true;
            }
        });
        setContentView(wv);
        wv.loadUrl("file:///android_asset/index.html");
    }

    public class JarvisBridge {
        @JavascriptInterface
        public void speak(final String text) {
            new Thread(() -> {
                File cacheFile = new File(getCacheDir(), "v2_" + Math.abs(text.hashCode()) + ".mp3");
                if (!cacheFile.exists() || cacheFile.length() < 400) {
                    String[] models = {"speech-1.5", "speech-1.6", "s1"};
                    outer:
                    for (String k : KEYS) {
                        for (String m : models) {
                            try {
                                URL url = new URL("https://fish.audio");
                                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                                conn.setRequestMethod("POST");
                                conn.setRequestProperty("Authorization", "Bearer " + k);
                                conn.setRequestProperty("Content-Type", "application/json");
                                conn.setRequestProperty("model", m);
                                conn.setConnectTimeout(4000);
                                conn.setReadTimeout(5000);
                                conn.setDoOutput(true);
                                String safeText = text.replace("\"", "").replace("\n", " ");
                                String body = "{\"text\":\"" + safeText + "\",\"reference_id\":\"4c3eaacc1a0545cdb0295bfddf3e3785\",\"format\":\"mp3\"}";
                                try (OutputStream os = conn.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                                int code = conn.getResponseCode();
                                if (code == 200) {
                                    try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(cacheFile)) {
                                        byte[] buf = new byte[4096];
                                        int len;
                                        while ((len = is.read(buf)) != -1) fos.write(buf, 0, len);
                                    }
                                    if (cacheFile.length() > 400) break outer;
                                } else if (code == 401 || code == 402 || code == 429) {
                                    break;
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                }
                runOnUiThread(() -> {
                    try {
                        if (cacheFile.exists() && cacheFile.length() > 400) {
                            if (mp != null) { mp.release(); }
                            mp = new MediaPlayer();
                            mp.setDataSource(cacheFile.getAbsolutePath());
                            mp.setOnCompletionListener(m -> wv.evaluateJavascript("document.getElementById('core').className='reactor listening';", null));
                            mp.prepare();
                            mp.start();
                        } else {
                            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
                            wv.evaluateJavascript("document.getElementById('core').className='reactor listening';", null);
                        }
                    } catch (Exception e) {
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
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
