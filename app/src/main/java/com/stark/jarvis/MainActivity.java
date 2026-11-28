package com.stark.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.speech.*;
import android.webkit.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private ValueCallback<Uri[]> filePathCallback;
    private MediaPlayer mp;
    private WebView wv;
    private SpeechRecognizer sr;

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
        } else startAll();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) { startAll(); }

    private void startAll() {
        try {
            Intent sv = new Intent(this, JarvisBgService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(sv);
            else startService(sv);
        } catch (Exception ignored) {}
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) return;
            sr = SpeechRecognizer.createSpeechRecognizer(this);
            sr.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float r) {}
                @Override public void onBufferReceived(byte[] b) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onPartialResults(Bundle p) {}
                @Override public void onEvent(int t, Bundle b) {}
                @Override public void onError(int e) { loopMic(); }
                @Override public void onResults(Bundle r) {
                    ArrayList<String> list = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) wv.evaluateJavascript("onVoiceHeard('" + list.get(0).replace("'", "") + "');", null);
                    loopMic();
                }
            });
            loopMic();
        } catch (Exception ignored) {}
    }

    private void loopMic() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU");
                sr.startListening(i);
            } catch (Exception ignored) {}
        }, 200);
    }

    public class JarvisBridge {
        @JavascriptInterface
        public void speak(final String text) {
            new Thread(() -> {
                File f = new File(getCacheDir(), "fa_" + Math.abs(text.hashCode()) + ".mp3");
                if (!f.exists() || f.length() < 400) {
                    String[] models = {"s1", "speech-1.6", "speech-1.5"};
                    outer:
                    for (String k : KEYS) {
                        for (String m : models) {
                            try {
                                HttpURLConnection c = (HttpURLConnection) new URL("https://fish.audio").openConnection();
                                c.setRequestMethod("POST");
                                c.setRequestProperty("Authorization", "Bearer " + k);
                                c.setRequestProperty("Content-Type", "application/json");
                                c.setRequestProperty("model", m);
                                c.setDoOutput(true);
                                String body = "{\"text\":\"" + text.replace("\"", "") + "\",\"reference_id\":\"4c3eaacc1a0545cdb0295bfddf3e3785\",\"format\":\"mp3\"}";
                                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                                if (c.getResponseCode() == 200) {
                                    try (InputStream is = c.getInputStream(); FileOutputStream fos = new FileOutputStream(f)) {
                                        int b;
                                        while ((b = is.read()) != -1) fos.write(b);
                                    }
                                    if (f.length() > 400) break outer;
                                }
                            } catch (Exception ignored) {}
                        }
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
                        }
                    } catch (Exception ignored) {}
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
                File f = new File(getCacheDir(), "fa_" + Math.abs(text.hashCode()) + ".mp3");
                if (!f.exists() || f.length() < 400) {
                    String[] models = {"s1", "speech-1.6", "speech-1.5"};
                    outer:
                    for (String k : KEYS) {
                        for (String m : models) {
                            try {
                                HttpURLConnection c = (HttpURLConnection) new URL("https://fish.audio" + "/v1/tts").openConnection();
                                c.setRequestMethod("POST");
                                c.setRequestProperty("Authorization", "Bearer " + k);
                                c.setRequestProperty("Content-Type", "application/json");
                                c.setRequestProperty("model", m);
                                c.setDoOutput(true);
                                String body = "{\"text\":\"" + text.replace("\"", "") + "\",\"reference_id\":\"4c3eaacc1a0545cdb0295bfddf3e3785\",\"format\":\"mp3\"}";
                                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                                if (c.getResponseCode() == 200) {
                                    try (InputStream is = c.getInputStream(); FileOutputStream fos = new FileOutputStream(f)) {
                                        int b;
                                        while ((b = is.read()) != -1) fos.write(b);
                                    }
                                    if (f.length() > 400) break outer;
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                }
                runOnUiThread(() -> {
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
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 100 && filePathCallback != null) {
            filePathCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            filePathCallback = null;
        }
    }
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
                File f = new File(getCacheDir(), "fa_" + Math.abs(text.hashCode()) + ".mp3");
                if (!f.exists() || f.length() < 400) {
                    String[] models = {"s1", "speech-1.6", "speech-1.5"};
                    outer:
                    for (String k : KEYS) {
                        for (String m : models) {
                            try {
                                HttpURLConnection c = (HttpURLConnection) new URL("https://fish.audio" + "/v1/tts").openConnection();
                                c.setRequestMethod("POST");
                                c.setRequestProperty("Authorization", "Bearer " + k);
                                c.setRequestProperty("Content-Type", "application/json");
                                c.setRequestProperty("model", m);
                                c.setDoOutput(true);
                                String body = "{\"text\":\"" + text.replace("\"", "") + "\",\"reference_id\":\"4c3eaacc1a0545cdb0295bfddf3e3785\",\"format\":\"mp3\"}";
                                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                                if (c.getResponseCode() == 200) {
                                    try (InputStream is = c.getInputStream(); FileOutputStream fos = new FileOutputStream(f)) {
                                        int b;
                                        while ((b = is.read()) != -1) fos.write(b);
                                    }
                                    if (f.length() > 400) break outer;
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                }
                runOnUiThread(() -> {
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
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 100 && filePathCallback != null) {
            filePathCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            filePathCallback = null;
        }
    }
}
