package com.onesmus.netpulse.carlos;

import com.onesmus.netpulse.BuildConfig;
import com.onesmus.netpulse.PacketData;
import com.onesmus.netpulse.PacketStore;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class CarlosAndroid {

    private static final String GEMINI_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=";

    private static final String SYSTEM_PROMPT =
            "You are Carlos, an expert AI network security assistant built into NetPulse — a real-time packet analyzer. " +
            "You help users understand their network traffic, detect threats, and explain network concepts clearly. " +
            "Be concise, friendly, and professional. Use bullet points for lists. " +
            "When analyzing traffic data, highlight anomalies, suspicious patterns, or security concerns first. " +
            "Always sign off responses naturally as Carlos.";

    private final String apiKey = BuildConfig.GEMINI_API_KEY;

    public boolean hasApiKey() { return apiKey != null && !apiKey.isEmpty(); }

    public String chat(String userMessage, PacketStore store) {
        if (!hasApiKey()) return "Please set your Gemini API key first — tap the key icon in the Carlos panel.";

        String context = buildContext(store);
        String prompt  = context + "\n\nUser: " + userMessage;
        String body    = buildRequestBody(prompt);

        try {
            URL url = new URL(GEMINI_URL + apiKey);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }

            int status = conn.getResponseCode();
            InputStream is = status == 200 ? conn.getInputStream() : conn.getErrorStream();
            String response = new String(is.readAllBytes(), StandardCharsets.UTF_8);

            if (status == 200) return extractText(response);
            if (status == 400 || status == 403) return "Invalid API key. Please check your Gemini API key.";
            return "Carlos couldn't reach Gemini (HTTP " + status + "). Try again.";

        } catch (Exception e) {
            return "Carlos couldn't reach Gemini: " + e.getMessage();
        }
    }

    private String buildContext(PacketStore store) {
        StringBuilder sb = new StringBuilder("=== Live Network Context ===\n");
        sb.append("Total: ").append(store.total.get())
          .append(" | TCP: ").append(store.tcp.get())
          .append(" | UDP: ").append(store.udp.get())
          .append(" | Other: ").append(store.other.get()).append("\n");

        store.topTalkers().entrySet().stream().limit(5).forEach(e ->
                sb.append("Top talker: ").append(e.getKey()).append(" (").append(e.getValue()).append(" pkts)\n"));

        List<PacketData> recent = store.recent(10);
        recent.forEach(p -> sb.append(p.protocol).append(" ")
                .append(p.sourceIp).append(":").append(p.sourcePort)
                .append("->").append(p.destIp).append(":").append(p.destPort)
                .append(" ").append(p.bytes).append("B\n"));
        return sb.toString();
    }

    private String buildRequestBody(String prompt) {
        return "{\"system_instruction\":{\"parts\":[{\"text\":" + jsonString(SYSTEM_PROMPT) + "}]}," +
               "\"contents\":[{\"parts\":[{\"text\":" + jsonString(prompt) + "}]}]," +
               "\"generationConfig\":{\"temperature\":0.4,\"maxOutputTokens\":512}}";
    }

    private String extractText(String json) {
        int start = json.indexOf("\"text\":");
        if (start == -1) return "Carlos received an unexpected response.";
        start = json.indexOf("\"", start + 7) + 1;
        int end = json.indexOf("\"", start);
        while (end > 0 && json.charAt(end - 1) == '\\') end = json.indexOf("\"", end + 1);
        if (start < 1 || end < 0) return "Carlos received an unexpected response.";
        return json.substring(start, end)
                .replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private String jsonString(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"")
                       .replace("\n", "\\n").replace("\r", "") + "\"";
    }
}
