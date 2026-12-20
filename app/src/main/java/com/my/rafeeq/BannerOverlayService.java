package com.my.rafeeq;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

public class BannerOverlayService extends Service implements TextToSpeech.OnInitListener {

    private WindowManager windowManager;
    private View bannerView;
    private TextToSpeech tts;
    private MediaPlayer mediaPlayer;
    private String titleText = "";
    private String bodyText = "";
    private String audioName = "";
    private boolean shouldSpeak = true;
    private Handler handler = new Handler(Looper.getMainLooper());

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundServiceNotification();

        if (intent != null) {
            titleText = intent.getStringExtra("title");
            bodyText = intent.getStringExtra("message");
            audioName = intent.getStringExtra("audio");
            if (titleText == null) titleText = "تنبيه من الرفيق اليومي";
            if (bodyText == null) bodyText = "";
            if (audioName == null) audioName = "";
        }

        SharedPreferences prefs = getSharedPreferences("RafeeqPrefs", Context.MODE_PRIVATE);
        boolean appSilent = prefs.getBoolean("silent_mode", false);
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        boolean deviceSilent = (am != null && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL);

        shouldSpeak = (!appSilent && !deviceSilent);

        showTopBanner();

        if (shouldSpeak) {
            try {
                Uri bellUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                Ringtone ringtone = RingtoneManager.getRingtone(getApplicationContext(), bellUri);
                if (ringtone != null) ringtone.play();
            } catch (Exception ignored) {}

            handler.postDelayed(this::playCustomAudioOrTTS, 500);
            handler.postDelayed(this::closeBannerAndStop, 15000);
        } else {
            handler.postDelayed(this::closeBannerAndStop, 5000);
        }

        return START_NOT_STICKY;
    }

    private void startForegroundServiceNotification() {
        String channelId = "rafeeq_overlay_service";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                NotificationChannel channel = new NotificationChannel(
                        channelId, "خدمة الرفيق الصوتية", NotificationManager.IMPORTANCE_LOW);
                manager.createNotificationChannel(channel);
            }
            Notification notification = new Notification.Builder(this, channelId)
                    .setContentTitle("الرفيق اليومي نشط")
                    .setContentText("توجيه صوتي جديد")
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .build();
            startForeground(999, notification);
        }
    }

    private void playCustomAudioOrTTS() {
        int resId = 0;
        if (!audioName.isEmpty()) {
            resId = getResources().getIdentifier(audioName, "raw", getPackageName());
        }

        if (resId != 0) {
            try {
                releaseMediaPlayer();
                mediaPlayer = MediaPlayer.create(this, resId);
                if (mediaPlayer != null) {
                    mediaPlayer.setOnCompletionListener(mp -> {
                        releaseMediaPlayer();
                        handler.postDelayed(this::closeBannerAndStop, 3000);
                    });
                    mediaPlayer.start();
                    return;
                }
            } catch (Exception ignored) {}
        }

        tts = new TextToSpeech(this, this);
    }

    private void showTopBanner() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            return;
        }
        removeBannerOnly();

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setPadding(28, 48, 28, 16);
        wrapper.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(36, 30, 36, 30);

        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.parseColor("#0F292E"), Color.parseColor("#163840")}
        );
        bg.setCornerRadius(32f);
        bg.setStroke(4, Color.parseColor("#F59E0B"));
        card.setBackground(bg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            card.setElevation(24f);
        }

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(titleText);
        tvTitle.setTextColor(Color.parseColor("#FCD34D"));
        tvTitle.setTextSize(18);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnClose = new TextView(this);
        btnClose.setText("✕");
        btnClose.setTextColor(Color.parseColor("#94A3B8"));
        btnClose.setTextSize(16);
        btnClose.setPadding(16, 4, 8, 4);
        btnClose.setOnClickListener(v -> closeBannerAndStop());

        headerRow.addView(tvTitle);
        headerRow.addView(btnClose);

        TextView tvBody = new TextView(this);
        tvBody.setText(bodyText);
        tvBody.setTextColor(Color.parseColor("#FFFFFF"));
        tvBody.setTextSize(16);
        tvBody.setLineSpacing(8f, 1.2f);
        tvBody.setPadding(0, 14, 0, 12);

        TextView tvFooter = new TextView(this);
        tvFooter.setText(shouldSpeak ? "🔊 جاري تشغيل التوجيه الصوتي... (المس للإغلاق)" : "🔕 الوضع الصامت مُفعّل");
        tvFooter.setTextColor(Color.parseColor("#38BDF8"));
        tvFooter.setTextSize(12);

        card.addView(headerRow);
        card.addView(tvBody);
        card.addView(tvFooter);
        card.setOnClickListener(v -> closeBannerAndStop());

        wrapper.addView(card, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        bannerView = wrapper;

        int layoutFlag = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;

        try {
            windowManager.addView(bannerView, params);
        } catch (Exception e) {
            e.printStackTrace();
        }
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
                    handler.postDelayed(() -> closeBannerAndStop(), 3000);
                }

                @Override
                public void onError(String utteranceId) {
                    handler.postDelayed(() -> closeBannerAndStop(), 3000);
                }
            });

            String cleanSpeech = (titleText + ". " + bodyText).replaceAll("[^\\p{L}\\p{N}\\s،.؟!]", "");
            Bundle params = new Bundle();
            params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
            tts.speak(cleanSpeech, TextToSpeech.QUEUE_FLUSH, params, "RafeeqBannerSpeak");
        } else {
            handler.postDelayed(this::closeBannerAndStop, 5000);
        }
    }

    private void releaseMediaPlayer() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) mediaPlayer.stop();
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }
    }

    private void removeBannerOnly() {
        if (bannerView != null && windowManager != null) {
            try {
                windowManager.removeView(bannerView);
            } catch (Exception ignored) {}
            bannerView = null;
        }
    }

    private void closeBannerAndStop() {
        handler.removeCallbacksAndMessages(null);
        releaseMediaPlayer();
        removeBannerOnly();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        releaseMediaPlayer();
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Exception ignored) {}
        }
        removeBannerOnly();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}