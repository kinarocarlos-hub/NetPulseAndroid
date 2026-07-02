package com.onesmus.netpulse;

import android.content.Context;
import android.content.Intent;

import com.onesmus.netpulse.notification.AppContext;
import com.onesmus.netpulse.notification.NotificationHelper;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

public class PacketStore {

    private static final PacketStore INSTANCE = new PacketStore();
    public static PacketStore get() { return INSTANCE; }

    private static final int BUFFER = 1000;
    private static final int TOP_N  = 10;

    private final LinkedBlockingDeque<PacketData> packets = new LinkedBlockingDeque<>(BUFFER);
    private final ConcurrentHashMap<String, Integer> ipStats = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong lastBroadcast = new java.util.concurrent.atomic.AtomicLong(0);
    private static final long BROADCAST_INTERVAL_MS = 500;

    public final AtomicLong total = new AtomicLong();
    public final AtomicLong tcp   = new AtomicLong();
    public final AtomicLong udp   = new AtomicLong();
    public final AtomicLong other = new AtomicLong();

    private volatile boolean capturing = false;

    public void add(PacketData p) {
        if (!packets.offerLast(p)) {
            packets.pollFirst();
            packets.offerLast(p);
        }
        ipStats.merge(p.sourceIp, 1, Integer::sum);
        notifyPacketAdded(p);
    }

    private void notifyPacketAdded(PacketData p) {
        Context ctx = AppContext.getContext();
        if (ctx == null) return;
        long now = System.currentTimeMillis();
        if (now - lastBroadcast.get() < BROADCAST_INTERVAL_MS) return;
        if (!lastBroadcast.compareAndSet(now - BROADCAST_INTERVAL_MS, now)) return;
        if (NotificationHelper.isNotificationsEnabled(ctx)) {
            NotificationHelper.showPacketNotification(ctx, p);
        }
        Intent i = new Intent("com.onesmus.netpulse.PACKET_ADDED");
        ctx.sendBroadcast(i);
    }

    public List<PacketData> recent(int limit) {
        List<PacketData> list = new ArrayList<>(packets);
        int from = Math.max(0, list.size() - limit);
        return list.subList(from, list.size());
    }

    public Map<String, Integer> topTalkers() {
        return ipStats.entrySet().stream()
                .sorted(Comparator.comparingInt(Map.Entry<String, Integer>::getValue).reversed())
                .limit(TOP_N)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> a, LinkedHashMap::new));
    }

    public void reset() {
        packets.clear();
        ipStats.clear();
        total.set(0); tcp.set(0); udp.set(0); other.set(0);
    }

    public boolean isCapturing()          { return capturing; }
    public void setCapturing(boolean v)   { capturing = v; }
}
