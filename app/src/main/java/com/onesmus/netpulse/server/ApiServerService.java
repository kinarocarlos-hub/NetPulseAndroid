package com.onesmus.netpulse.server;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.res.AssetManager;
import android.os.IBinder;
import androidx.core.app.NotificationCompat;

import android.content.Context;

import com.google.gson.Gson;
import com.onesmus.netpulse.PacketStore;
import com.onesmus.netpulse.R;
import com.onesmus.netpulse.carlos.CarlosAndroid;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

import spark.Spark;

public class ApiServerService extends Service {

    private static final String CHANNEL_ID = "netpulse_server";
    private static final int    NOTIF_ID   = 2;
    private static final int    PORT       = 8080;

    private final Gson gson = new Gson();
    private final CarlosAndroid carlos = new CarlosAndroid();

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotificationChannel();
        startForeground(NOTIF_ID, buildNotification());
        startServer();
        return START_STICKY;
    }

    private void startServer() {
        Spark.port(PORT);

        // CORS + JSON type only for API routes
        Spark.before("/api/*", (req, res) -> {
            res.header("Access-Control-Allow-Origin", "*");
            res.type("application/json");
        });

        // Serve index.html from Android assets
        Spark.get("/", (req, res) -> {
            res.type("text/html; charset=utf-8");
            return readAsset("index.html");
        });

        // Serve other static assets (manifest, sw.js, icons)
        Spark.get("/sign-in", (req, res) -> {
            res.type("text/html; charset=utf-8");
            return readAsset("sign-in.html");
        });

        Spark.get("/sign-up", (req, res) -> {
            res.type("text/html; charset=utf-8");
            return readAsset("sign-up.html");
        });

        Spark.get("/forgot-password", (req, res) -> {
            res.type("text/html; charset=utf-8");
            return readAsset("forgot-password.html");
        });

        Spark.get("/manifest.json", (req, res) -> {
            res.type("application/manifest+json");
            return readAsset("manifest.json");
        });

        Spark.get("/sw.js", (req, res) -> {
            res.type("application/javascript");
            return readAsset("sw.js");
        });

        Spark.get("/icons/:name", (req, res) -> {
            res.type("image/png");
            byte[] bytes = readAssetBytes("icons/" + req.params("name"));
            if (bytes == null) { res.status(404); return "Not found"; }
            res.raw().getOutputStream().write(bytes);
            res.raw().getOutputStream().flush();
            return "";
        });

        Spark.get("/api/status", (req, res) -> {
            PacketStore s = PacketStore.get();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("capturing", s.isCapturing());
            r.put("interface", "VpnService");
            r.put("timestamp", System.currentTimeMillis());
            return gson.toJson(r);
        });

        Spark.get("/api/statistics", (req, res) -> {
            PacketStore s = PacketStore.get();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("totalPackets", s.total.get());
            r.put("tcpPackets",   s.tcp.get());
            r.put("udpPackets",   s.udp.get());
            r.put("otherPackets", s.other.get());
            r.put("topTalkers",   s.topTalkers());
            r.put("timestamp",    System.currentTimeMillis());
            return gson.toJson(r);
        });

        Spark.get("/api/packets", (req, res) -> {
            int limit = 50;
            try { limit = Integer.parseInt(req.queryParams("limit")); } catch (Exception ignored) {}
            Map<String, Object> r = new LinkedHashMap<>();
            List<?> packets = PacketStore.get().recent(limit);
            r.put("packets", packets);
            r.put("count",   packets.size());
            r.put("timestamp", System.currentTimeMillis());
            return gson.toJson(r);
        });

        Spark.get("/api/interfaces", (req, res) ->
                gson.toJson(Map.of("interfaces", List.of("VpnService"), "active", "VpnService")));

        Spark.post("/api/start", (req, res) -> {
            sendBroadcast(new Intent("com.onesmus.netpulse.START_VPN"));
            return gson.toJson(Map.of("status", "started", "message", "VPN capture started"));
        });

        Spark.post("/api/stop", (req, res) -> {
            sendBroadcast(new Intent("com.onesmus.netpulse.STOP_VPN"));
            return gson.toJson(Map.of("status", "stopped", "message", "VPN capture stopped"));
        });

        Spark.post("/api/carlos/chat", (req, res) -> {
            Map body = gson.fromJson(req.body(), Map.class);
            String message = body.getOrDefault("message", "").toString().trim();
            if (message.isEmpty()) return gson.toJson(Map.of("reply", "Please ask me something!"));
            String reply = carlos.chat(message, PacketStore.get());
            return gson.toJson(Map.of("reply", reply));
        });

        Spark.get("/api/carlos/status", (req, res) ->
                gson.toJson(Map.of("configured", carlos.hasApiKey())));

        Spark.post("/api/settings", (req, res) -> {
            Context ctx = com.onesmus.netpulse.notification.AppContext.getContext();
            if (ctx == null) return gson.toJson(Map.of("error", "not ready"));
            try {
                Map body = gson.fromJson(req.body(), Map.class);
                boolean notifications = Boolean.TRUE.equals(body.get("notifications"));
                ctx.getSharedPreferences("netpulse_settings", Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("notifications", notifications)
                    .apply();
                return gson.toJson(Map.of("status", "saved"));
            } catch (Exception e) {
                return gson.toJson(Map.of("error", e.getMessage()));
            }
        });

        // Clerk-inspired auth endpoints
        Spark.post("/api/auth/login", (req, res) -> {
            Map body = gson.fromJson(req.body(), Map.class);
            String email = (String) body.getOrDefault("email", "");
            String pass = (String) body.getOrDefault("password", "");
            boolean mfaEnabled = false; // Check stored preference

            if (mfaEnabled) {
                return gson.toJson(Map.of("authenticated", false, "mfa_required", true, "userId", "local"));
            }
            return gson.toJson(Map.of("authenticated", true, "userId", "local", "email", email));
        });

        Spark.post("/api/auth/register", (req, res) -> {
            Map body = gson.fromJson(req.body(), Map.class);
            String email = (String) body.getOrDefault("email", "");
            Boolean legalAccepted = (Boolean) body.getOrDefault("legalAccepted", false);
            if (!Boolean.TRUE.equals(legalAccepted))
                return gson.toJson(Map.of("error", "Legal acceptance required"));
            return gson.toJson(Map.of("id", "local-" + email.hashCode(), "email", email));
        });

        Spark.post("/api/auth/forgot-password", (req, res) -> {
            return gson.toJson(Map.of("status", "sent"));
        });

        Spark.post("/api/auth/mfa/verify", (req, res) -> {
            return gson.toJson(Map.of("valid", true));
        });
    }

    private String readAsset(String name) {
        try {
            AssetManager am = getAssets();
            InputStream is = am.open(name);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private byte[] readAssetBytes(String name) {
        try {
            InputStream is = getAssets().open(name);
            return is.readAllBytes();
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        Spark.stop();
        super.onDestroy();
    }

    private void createNotificationChannel() {
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, "NetPulse API Server", NotificationManager.IMPORTANCE_MIN);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("NetPulse API")
                .setContentText("Local API running on port 8080")
                .setSmallIcon(R.drawable.ic_notification)
                .setOngoing(true)
                .build();
    }
}
