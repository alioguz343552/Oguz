package com.oguz.satirarasi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public class ApiClientTest {
    private final MockWebServer server = new MockWebServer();
    private final List<String> log = new CopyOnWriteArrayList<>();
    private final CountDownLatch firstData = new CountDownLatch(1);
    private final ApiClient.Listener listener = new ApiClient.Listener() {
        @Override public void onData(String json) { log.add("data " + json); firstData.countDown(); }
        @Override public void onEnd() { log.add("end"); }
        @Override public void onError(int status, String body) { log.add("error " + status + " " + body.trim()); }
    };
    private ApiClient client;

    @Before
    public void start() throws IOException {
        server.start();
        client = new ApiClient(server.url("/").toString());
    }

    @After
    public void stop() throws IOException {
        server.shutdown();
    }

    @Test
    public void streamsDataLinesInUtf8() throws Exception {
        server.enqueue(new MockResponse().setBody("event: a\ndata: {\"t\":\"ğüşıöç\"}\n\nevent: b\ndata: {}\n\n"));
        client.send("k", "çağrı", listener);
        assertEquals(List.of("data {\"t\":\"ğüşıöç\"}", "data {}", "end"), log);
        RecordedRequest r = server.takeRequest();
        assertEquals("POST", r.getMethod());
        assertEquals("k", r.getHeader("x-api-key"));
        assertEquals("2026-10-21", r.getHeader("anthropic-version"));
        assertEquals("çağrı", r.getBody().readUtf8());
    }

    @Test
    public void reportsHttpErrorWithBody() {
        server.enqueue(new MockResponse().setResponseCode(401).setBody("{\"type\":\"error\"}"));
        client.send("k", "x", listener);
        assertEquals(List.of("error 401 {\"type\":\"error\"}"), log);
    }

    @Test
    public void reportsNetworkFailureAsZero() throws Exception {
        server.shutdown();
        client.send("k", "x", listener);
        assertEquals(1, log.size());
        assertTrue(log.get(0).startsWith("error 0"));
    }

    @Test
    public void cancelStopsSilently() throws Exception {
        server.enqueue(new MockResponse().setBody("data: 1\ndata: 2\n").throttleBody(8, 3, TimeUnit.SECONDS));
        Thread t = new Thread(() -> client.send("k", "x", listener));
        t.start();
        assertTrue(firstData.await(2, TimeUnit.SECONDS));
        client.cancel();
        t.join(5000);
        assertFalse(t.isAlive());
        assertEquals(List.of("data 1"), log);
    }
}
