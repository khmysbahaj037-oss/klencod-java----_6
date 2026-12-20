package com.my.rafeeq;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;

public class SpeechService extends Service implements TextToSpeech.OnInitListener {

    private TextToSpeech tts;
    private String textToSpeak;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            textToSpeak = intent.getStringExtra("speak_text");
        }
        if (textToSpeak != null && !textToSpeak.isEmpty()) {
            tts = new TextToSpeech(this, this);
        } else {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS && tts != null) {
            int res = tts.setLanguage(new Locale("ar"));
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault());
            }
            tts.setSpeechRate(0.95f);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {}

                @Override
                public void onDone(String utteranceId) {
                    stopSelf();
                }

                @Override
                public void onError(String utteranceId) {
                    stopSelf();
                }
            });
            tts.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, "RafeeqUtterance");
        } else {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}