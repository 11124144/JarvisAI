package com.stark.jarvis;

import android.app.*;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

public class JarvisBgService extends Service {
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            String chId = "jarvis_bg";
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(chId, "J.A.R.V.I.S. Core", NotificationManager.IMPORTANCE_LOW);
                getSystemService(NotificationManager.class).createNotificationChannel(ch);
            }
            Notification notif = new Notification.Builder(this, chId)
                    .setContentTitle("Д.Ж.А.Р.В.И.С. активен")
                    .setContentText("Системы в штатном режиме, сэр.")
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .build();
            startForeground(101, notif);
        } catch (Exception ignored) {}
        return START_STICKY;
    }
    @Override
    public IBinder onBind(Intent intent) { return null; }
}
