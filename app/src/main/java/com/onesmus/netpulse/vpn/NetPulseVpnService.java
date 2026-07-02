package com.onesmus.netpulse.vpn;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import androidx.core.app.NotificationCompat;

import com.onesmus.netpulse.PacketData;
import com.onesmus.netpulse.PacketStore;
import com.onesmus.netpulse.R;
import com.onesmus.netpulse.ui.MainActivity;

import java.io.FileInputStream;
import java.nio.ByteBuffer;

public class NetPulseVpnService extends VpnService {

    public static final String ACTION_START = "com.onesmus.netpulse.START_VPN";
    public static final String ACTION_STOP  = "com.onesmus.netpulse.STOP_VPN";

    private static final String CHANNEL_ID = "netpulse_vpn";
    private static final int    NOTIF_ID   = 1;

    private ParcelFileDescriptor vpnInterface;
    private Thread captureThread;
    private volatile boolean running = false;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopCapture();
            return START_NOT_STICKY;
        }
        startCapture();
        return START_STICKY;
    }

    private void startCapture() {
        if (running) return;
        createNotificationChannel();
        startForeground(NOTIF_ID, buildNotification());

        try {
            vpnInterface = new Builder()
                    .addAddress("10.0.0.1", 24)
                    .addRoute("0.0.0.0", 0)
                    .addDnsServer("8.8.8.8")
                    .setSession("NetPulse")
                    .setMtu(1500)
                    .establish();
        } catch (Exception e) {
            stopSelf();
            return;
        }

        running = true;
        PacketStore.get().setCapturing(true);
        captureThread = new Thread(this::readPackets, "netpulse-capture");
        captureThread.setDaemon(true);
        captureThread.start();
    }

    private void readPackets() {
        ByteBuffer buf = ByteBuffer.allocate(32767);
        try (FileInputStream in = new FileInputStream(vpnInterface.getFileDescriptor())) {
            while (running) {
                buf.clear();
                int len = in.read(buf.array());
                if (len <= 0) continue;
                buf.limit(len);
                parsePacket(buf, len);
            }
        } catch (Exception e) {
            // VPN closed
        }
    }

    private void parsePacket(ByteBuffer buf, int len) {
        if (len < 20) return;
        PacketStore store = PacketStore.get();
        store.total.incrementAndGet();

        int version = (buf.get(0) >> 4) & 0xF;
        if (version != 4) { store.other.incrementAndGet(); return; }

        int ihl      = (buf.get(0) & 0xF) * 4;
        int protocol = buf.get(9) & 0xFF;

        String srcIp = ip(buf, 12);
        String dstIp = ip(buf, 16);

        int srcPort = 0, dstPort = 0;
        String proto;

        if (protocol == 6 && len >= ihl + 4) {           // TCP
            store.tcp.incrementAndGet();
            srcPort = ((buf.get(ihl) & 0xFF) << 8) | (buf.get(ihl + 1) & 0xFF);
            dstPort = ((buf.get(ihl + 2) & 0xFF) << 8) | (buf.get(ihl + 3) & 0xFF);
            proto = appProtocol(dstPort, "TCP");
        } else if (protocol == 17 && len >= ihl + 4) {   // UDP
            store.udp.incrementAndGet();
            srcPort = ((buf.get(ihl) & 0xFF) << 8) | (buf.get(ihl + 1) & 0xFF);
            dstPort = ((buf.get(ihl + 2) & 0xFF) << 8) | (buf.get(ihl + 3) & 0xFF);
            proto = appProtocol(dstPort, "UDP");
        } else {
            store.other.incrementAndGet();
            proto = "IPv4";
        }

        store.add(new PacketData(proto, srcIp, srcPort, dstIp, dstPort, len));
    }

    private String ip(ByteBuffer buf, int offset) {
        return (buf.get(offset) & 0xFF) + "." + (buf.get(offset+1) & 0xFF) + "." +
               (buf.get(offset+2) & 0xFF) + "." + (buf.get(offset+3) & 0xFF);
    }

    private String appProtocol(int port, String fallback) {
        return switch (port) {
            case 80   -> "HTTP";
            case 443  -> "HTTPS";
            case 53   -> "DNS";
            case 67, 68 -> "DHCP";
            case 22   -> "SSH";
            case 21   -> "FTP";
            case 25   -> "SMTP";
            case 110  -> "POP3";
            case 143  -> "IMAP";
            default   -> fallback;
        };
    }

    private void stopCapture() {
        running = false;
        PacketStore.get().setCapturing(false);
        try { if (vpnInterface != null) vpnInterface.close(); } catch (Exception ignored) {}
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopCapture();
        super.onDestroy();
    }

    private void createNotificationChannel() {
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, "NetPulse Capture", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Packet capture is active");
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        PendingIntent pi = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("NetPulse")
                .setContentText("Capturing your device traffic…")
                .setSmallIcon(R.drawable.ic_notification)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }
}
