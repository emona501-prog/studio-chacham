package com.chaiapps.memir;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.io.File;
import java.io.FileInputStream;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** "טקסט לשמע" with the phone's own voice: the speech engine of the phone writes each piece of text to a WAV file,
 *  and the page takes it from /__tts/out/<id>. Free, no key, works without internet (with an installed Hebrew voice). */
class Tts {
    static TextToSpeech tts;
    static boolean ready;
    static Locale he;
    static File dir;
    static final Handler ui = new Handler(Looper.getMainLooper());

    static void init(Context c, Nn.Tell t) {
        ui.post(() -> {
            if (ready && tts != null) { t.js("window.__ttsN&&window.__ttsN('ready'," + JSONObject.quote(voices()) + ")"); return; }
            dir = new File(c.getCacheDir(), "tts");
            dir.mkdirs();
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();
            try {
                tts = new TextToSpeech(c.getApplicationContext(), st -> ui.post(() -> {
                    if (st != TextToSpeech.SUCCESS) { tts = null; t.js("window.__ttsN&&window.__ttsN('err','noengine')"); return; }
                    he = null;
                    for (Locale l : new Locale[]{ new Locale("he", "IL"), new Locale("iw", "IL"), new Locale("he"), new Locale("iw") }) {
                        int a = tts.isLanguageAvailable(l);
                        if (a >= TextToSpeech.LANG_AVAILABLE) { he = l; break; }
                    }
                    if (he == null) { t.js("window.__ttsN&&window.__ttsN('err','nolang')"); return; }
                    tts.setLanguage(he);
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String id) { }
                        @Override public void onDone(String id) { t.js("window.__ttsDone&&window.__ttsDone(" + JSONObject.quote(id) + ",null)"); }
                        @Override public void onError(String id) { t.js("window.__ttsDone&&window.__ttsDone(" + JSONObject.quote(id) + ",'err')"); }
                        @Override public void onError(String id, int code) { t.js("window.__ttsDone&&window.__ttsDone(" + JSONObject.quote(id) + ",'err " + code + "')"); }
                    });
                    ready = true;
                    t.js("window.__ttsN&&window.__ttsN('ready'," + JSONObject.quote(voices()) + ")");
                }));
            } catch (Throwable e) {
                tts = null;
                t.js("window.__ttsN&&window.__ttsN('err','noengine')");
            }
        });
    }

    /** the Hebrew voices installed on the phone (name, quality, needs internet) */
    static String voices() {
        JSONArray a = new JSONArray();
        try {
            for (Voice v : tts.getVoices()) {
                String lang = v.getLocale().getLanguage();
                if (!"he".equals(lang) && !"iw".equals(lang)) continue;
                if (v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                JSONObject o = new JSONObject();
                o.put("n", v.getName());
                o.put("q", v.getQuality());
                o.put("net", v.isNetworkConnectionRequired());
                a.put(o);
            }
        } catch (Throwable e) { }
        return a.toString();
    }

    static void synth(String id, String text, String voice, float rate, Nn.Tell t) {
        ui.post(() -> {
            if (!ready || tts == null) { t.js("window.__ttsDone&&window.__ttsDone(" + JSONObject.quote(id) + ",'notready')"); return; }
            try {
                Voice pick = null;
                if (voice != null && !voice.isEmpty()) for (Voice v : tts.getVoices()) if (voice.equals(v.getName())) { pick = v; break; }
                if (pick != null) tts.setVoice(pick); else tts.setLanguage(he);
                tts.setSpeechRate(rate > 0 ? rate : 1f);
                File f = new File(dir, safe(id) + ".wav");
                Bundle b = new Bundle();
                int r = tts.synthesizeToFile(text, b, f, id);
                if (r != TextToSpeech.SUCCESS) t.js("window.__ttsDone&&window.__ttsDone(" + JSONObject.quote(id) + ",'synth')");
            } catch (Throwable e) {
                t.js("window.__ttsDone&&window.__ttsDone(" + JSONObject.quote(id) + "," + JSONObject.quote("x " + e.getMessage()) + ")");
            }
        });
    }

    static int maxLen() { try { return TextToSpeech.getMaxSpeechInputLength(); } catch (Throwable e) { return 4000; } }

    static String safe(String id) { return id.replaceAll("[^A-Za-z0-9_-]", ""); }

    /** the WAV of one piece, read once and then removed */
    static byte[] take(String id) {
        if (dir == null) return null;
        File f = new File(dir, safe(id) + ".wav");
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int o = 0, k;
            while (o < b.length && (k = in.read(b, o, b.length - o)) > 0) o += k;
            return b;
        } catch (Exception e) { return null; }
        finally { f.delete(); }
    }
}
