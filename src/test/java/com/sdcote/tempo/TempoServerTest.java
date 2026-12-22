package com.sdcote.tempo;

import coyote.commons.dataframe.DataFrame;
import coyote.commons.dataframe.marshal.JSONMarshaler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TempoServerTest {
    /** Verifies the configured port is used and absent settings retain the default. */
    @Test
    void readsGlobalConfiguration(@TempDir Path directory) throws Exception {
        Field configField = Tempo.class.getDeclaredField("CONFIG");
        Field filenameField = Tempo.class.getDeclaredField("instanceConfigFileName");
        configField.setAccessible(true);
        filenameField.setAccessible(true);
        Object previousConfig = configField.get(null);
        Object previousFilename = filenameField.get(null);
        Path config = directory.resolve("tempo.cfg");
        try {
            Files.writeString(config, "{\"statusServer\":{\"port\":0}}");
            Tempo.readConfig(config.toString());
            TempoServer server = new TempoServer();
            assertEquals(0, server.getPort());
            server.start();
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getListeningPort() + "/status"))
                        .timeout(Duration.ofSeconds(5)).build();
                assertEquals(200, HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
                Main.getStatBoard().increment("serverTest.executions");
                Main.getStatBoard().updateGauge("serverTest.exceptions", 1);
                Main.getStatBoard().startTimer("serverTest.executionTime").stop();
                request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getListeningPort() + "/statistics")).build();
                HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
                assertEquals(200, response.statusCode());
                assertTrue(response.headers().firstValue("content-type").orElse("").startsWith("application/json"));
                assertTrue(response.body().matches("(?s).*\\R[ \\t]+\"id\"\\s*:.*"));
                assertTrue(response.body().matches("(?s).*\\R[ \\t]+\"serverTest.executions\"\\s*:.*"));
                DataFrame json = JSONMarshaler.marshal(response.body()).get(0);
                assertTrue(json.getAsString("id").length() > 0);
                assertTrue(response.body().contains("serverTest.executions"));
                assertTrue(response.body().contains("serverTest.exceptions"));
                assertTrue(response.body().contains("serverTest.executionTime"));
            } finally {
                server.stop();
            }

            Files.writeString(config, "{\"statusServer\":{\"port\":0,\"statisticsPath\":\"/metrics\"}}");
            Tempo.readConfig(config.toString());
            TempoServer custom = new TempoServer();
            custom.start();
            try {
                HttpClient client = HttpClient.newHttpClient();
                String base = "http://127.0.0.1:" + custom.getListeningPort();
                assertEquals(200, client.send(HttpRequest.newBuilder(URI.create(base + "/metrics")).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
                assertEquals(404, client.send(HttpRequest.newBuilder(URI.create(base + "/statistics")).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
                assertEquals(200, client.send(HttpRequest.newBuilder(URI.create(base + "/status")).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
            } finally {
                custom.stop();
            }
            Files.writeString(config, "{\"statusServer\":{\"statisticsPath\":\"/status\"}}");
            Tempo.readConfig(config.toString());
            assertThrows(IllegalArgumentException.class, TempoServer::new);

            Files.writeString(config, "{}");
            Tempo.readConfig(config.toString());
            assertEquals(55290, new TempoServer().getPort());
            Files.writeString(config, "{\"statusServer\":{}}");
            Tempo.readConfig(config.toString());
            assertEquals(55290, new TempoServer().getPort());
            Files.writeString(config, "{\"statusServer\":{\"port\":\"invalid\"}}");
            Tempo.readConfig(config.toString());
            assertThrows(NumberFormatException.class, TempoServer::new);

            Tempo.useDefaultConfig();
            assertEquals(55290, new TempoServer().getPort());
        } finally {
            configField.set(null, previousConfig);
            filenameField.set(null, previousFilename);
        }
    }
}