package com.sdcote.tempo;

import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {
    @Test
    void servesStatusAndStops() throws Exception {
        Main.StatusServer server = new Main.StatusServer(0);
        server.start();
        int port = server.getListeningPort();
        try {
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/status?check=1"))
                    .timeout(Duration.ofSeconds(5)).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
            assertEquals("{\"status\":\"healthy\"}", response.body());

            HttpRequest missing = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/missing"))
                    .timeout(Duration.ofSeconds(5)).build();
            assertEquals(404, client.send(missing, HttpResponse.BodyHandlers.ofString()).statusCode());
        } finally {
            server.stop();
        }
        assertFalse(server.isAlive());
        try (ServerSocket socket = new ServerSocket(port)) {
            assertTrue(socket.isBound());
        }
    }

    @Test
    void startupFailsWhenPortIsOccupied() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            Main.StatusServer server = new Main.StatusServer(socket.getLocalPort());
            try {
                assertThrows(java.io.IOException.class, server::start);
            } finally {
                server.stop();
            }
        }
    }
}