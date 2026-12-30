package com.oguz.satirarasi;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Claude Messages API'ye akışlı istek gönderir. Android'e bağımlı değildir. */
final class ApiClient {
    static final String ENDPOINT = "https://api.anthropic.com/v1/messages";

    interface Listener {
        /** SSE "data:" satırının JSON gövdesi. */
        void onData(String json);
        /** Bağlantı düzgün kapandı. */
        void onEnd();
        /** status 0 ise ağ hatasıdır; aksi halde HTTP kodu ve sunucunun gövdesi. */
        void onError(int status, String body);
    }

    private final String endpoint;
    private volatile boolean cancelled;
    private volatile HttpURLConnection connection;

    ApiClient(String endpoint) {
        this.endpoint = endpoint;
    }

    void cancel() {
        cancelled = true;
        HttpURLConnection c = connection;
        if (c != null) c.disconnect();
    }

    /** Bloklar; arka plan iş parçacığında çağrılmalı. İptalden sonra dinleyici çağrılmaz. */
    void send(String apiKey, String body, Listener listener) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
            connection = c;
            c.setRequestMethod("POST");
            c.setConnectTimeout(20_000);
            c.setReadTimeout(180_000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("x-api-key", apiKey);
            c.setRequestProperty("anthropic-version", "2026-10-21");
            c.setRequestProperty("anthropic-beta", "server-side-fallback-2026-07-01");
            if (cancelled) return;
            try (OutputStream out = c.getOutputStream()) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int status = c.getResponseCode();
            if (status != 200) {
                String error = readAll(c.getErrorStream());
                if (!cancelled) listener.onError(status, error);
                return;
            }
            try (BufferedReader r = reader(c.getInputStream())) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (cancelled) return;
                    if (line.startsWith("data:")) listener.onData(line.substring(5).trim());
                }
            }
            if (!cancelled) listener.onEnd();
        } catch (IOException e) {
            if (!cancelled) listener.onError(0, String.valueOf(e.getMessage()));
        } finally {
            HttpURLConnection c = connection;
            if (c != null) c.disconnect();
        }
    }

    private static BufferedReader reader(InputStream in) {
        return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = reader(in)) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }
}
