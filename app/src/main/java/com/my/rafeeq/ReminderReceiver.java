package com.my.rafeeq;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

public class ReminderReceiver extends BroadcastReceiver {

    private static final String[][] SMART_COMMANDS = {
        {"💧 أمر شرب الماء", "اشرب كوباً من الماء الآن، ولا تهمل ترطيب جسمك.", "water"},
        {"🚶‍♂️ نهي عن الجلوس الطويل", "طال جلوسك، قم وتحرك وامشِ لدقيقتين لتنشيط دورتك الدموية.", "move"},
        {"📿 صلِّ على الحبيب ﷺ", "اللهم صلِّ وسلم على نبينا محمد، لا تغفل عن ذكر الله والصلاة على رسوله.", "salawat"},
        {"🌬️ لحظة تنفس وهدوء", "توقف قليلاً، لا تتوتر، خذ نفساً عميقاً وأخرجه ببطء.", "breath"},
        {"🍽️ توجيه الوجبات الصحية", "تناول وجبتك الصحية بانتظام، وتجنب الأكل الدسم المتأخر قبل النوم.", "food"},
        {"😴 موعد النوم المبكر", "حان وقت النوم، لا تسهر طويلاً، أغلق شاشة الهاتف واستعد لراحة جسمك.", "sleep"}
    };

    @Override
    public void onReceive(Context context, Intent intent) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            PowerManager.WakeLock wl = pm.newWakeLock(
                    PowerManager.FULL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "Rafeeq:WakeLock");
            wl.acquire(5000);
        }

        boolean isPeriodic = intent.getBooleanExtra("is_periodic", false);
        String title = intent.getStringExtra("title");
        String message = intent.getStringExtra("message");
        String audio = intent.getStringExtra("audio");
        int notifId = intent.getIntExtra("id", 100);

        SharedPreferences prefs = context.getSharedPreferences("RafeeqPrefs", Context.MODE_PRIVATE);

        if (isPeriodic) {
            int step = prefs.getInt("periodic_step", 0);
            String[] cmd = SMART_COMMANDS[step % SMART_COMMANDS.length];
            title = cmd[0];
            message = cmd[1];
            audio = cmd[2];
            prefs.edit().putInt("periodic_step", step + 1).apply();

            boolean fastDemo = prefs.getBoolean("fast_demo_mode", false);
            long intervalMillis = fastDemo ? (60 * 1000L) : (15 * 60 * 1000L);
            scheduleNextPeriodicAlarm(context, intervalMillis);
        }

        if (title == null) title = "تذكير من الرفيق اليومي";
        if (message == null) message = "حان الآن موعد مهمتك اليومية";
        if (audio == null) audio = "";

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)) {
            Intent bannerIntent = new Intent(context, BannerOverlayService.class);
            bannerIntent.putExtra("title", title);
            bannerIntent.putExtra("message", message);
            bannerIntent.putExtra("audio", audio);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(bannerIntent);
            } else {
                context.startService(bannerIntent);
            }
            return;
        }

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        String channelId = "rafeeq_fallback_channel";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
            NotificationChannel channel = new NotificationChannel(
                    channelId, "تنبيهات الرفيق اليومي", NotificationManager.IMPORTANCE_HIGH);
            manager.createNotificationChannel(channel);
        }

        Intent openAppIntent = new Intent(context, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pendingIntent = PendingIntent.getActivity(context, notifId, openAppIntent, flags);

        Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(context, channelId)
                : new Notification.Builder(context);

        builder.setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title)
                .setContentText(message)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        if (manager != null) {
            manager.notify(notifId, builder.build());
        }
    }

    public static void scheduleNextPeriodicAlarm(Context context, long delayMillis) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.putExtra("id", 900);
        intent.putExtra("is_periodic", true);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pendingIntent = PendingIntent.getBroadcast(context, 900, intent, flags);

        long triggerTime = System.currentTimeMillis() + delayMillis;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent);
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent);
        }
    }
}