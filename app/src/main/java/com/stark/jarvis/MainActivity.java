package com.stark.jarvis;

import android.app.Activity;
import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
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
        try {
            tts = new TextToSpeech(this, s -> {
                if (s == TextToSpeech.SUCCESS) {
                    tts.setLanguage(new Locale("ru", "RU"));
                    tts.setPitch(0.85f);
                }
            });
        } catch (Exception ignored) {}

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
    }
    public class JarvisBridge {
        @JavascriptInterface
        public void toggleMic() {}

        @JavascriptInterface
        public void speak(final String text) {
            new Thread(() -> {
                File f = new File(getCacheDir(), "v7_" + Math.abs(text.hashCode()) + ".mp3");
                if (!f.exists() || f.length() < 400) {
                    for (String k : KEYS) {
                        try {
                            HttpURLConnection c = (HttpURLConnection) new URL("https://fish.audio").openConnection();
                            c.setRequestMethod("POST");
                            c.setRequestProperty("Authorization", "Bearer " + k);
                            c.setRequestProperty("Content-Type", "application/json");
                            c.setRequestProperty("model", "speech-1.5");
                            c.setConnectTimeout(5000);
                            c.setDoOutput(true);
                            String body = "{\"text\":\"" + text.replace("\"", "") + "\",\"reference_id\":\"4c3eaacc1a0545cdb0295bfddf3e3785\",\"format\":\"mp3\"}";
                            try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                            if (c.getResponseCode() == 200) {
                                try (InputStream is = c.getInputStream(); FileOutputStream fos = new FileOutputStream(f)) {
                                    byte[] buf = new byte[4096];
                                    int n;
                                    while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                                }
                                if (f.length() > 400) break;
                            }
                        } catch (Exception ignored) {}
                    }
                }
                runOnUiThread(() -> {
                    try {
                        if (f.exists() && f.length() > 400) {
                            if (mp != null) mp.release();
                            mp = new MediaPlayer();
                            mp.setDataSource(f.getAbsolutePath());
                            mp.prepare();
                            mp.start();
                        } else if (tts != null) {
                            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "j");
                        }
                    } catch (Exception e) {
                        if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "j");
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
