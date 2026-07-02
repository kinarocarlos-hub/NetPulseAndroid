package com.onesmus.netpulse.notification;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import androidx.core.app.NotificationCompat;

import com.onesmus.netpulse.PacketData;
import com.onesmus.netpulse.R;

public class NotificationHelper {
    public static final String CHANNEL_ID = "netpulse_events";
    private static final String PREFS_NAME = "netpulse_settings";
    public static final int NOTIF_ID = 1;

    public static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "NetPulse Events",
                NotificationManager.IMPORTANCE_DEFAULT
            );
            channel.setDescription("Network capture and VPN status updates");
            context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    public static Notification buildStatusNotification(String title, String message) {
        return new NotificationCompat.Builder(AppContext.getContext(), CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build();
    }

    public static void showStatus(Context context, String status) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        nm.notify(NOTIF_ID, buildStatusNotification("NetPulse Status", status));
    }

    public static boolean isNotificationsEnabled(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return sp.getBoolean("notifications", true);
    }

    public static void showPacketNotification(Context context, PacketData packet) {
        if (!isNotificationsEnabled(context)) return;
        
        String protocol = packet.protocol != null ? packet.protocol.toUpperCase() : "UNKNOWN";
        String title = protocol + " Packet";
        String msg = packet.sourceIp + " → " + packet.destIp + (packet.bytes > 0 ? " (" + packet.bytes + "B)" : "");
        
        Notification n = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(msg)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build();
        
        context.getSystemService(NotificationManager.class).notify(NOTIF_ID + 1, n);
    }
}