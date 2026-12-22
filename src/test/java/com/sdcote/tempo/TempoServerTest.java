package com.sdcote.tempo;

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
            } finally {
                server.stop();
            }

            Files.writeString(config, "{}");
            Tempo.readConfig(config.toString());
            assertEquals(55290, new TempoServer().getPort());
            Files.writeString(config, "{\"statusServer\":{}}");
            Tempo.readConfig(config.toString());
            assertEquals(55290, new TempoServer().getPort());
            Files.writeString(config, "{\"statusServer\":{\"port\":\"invalid\"}}");
            Tempo.readConfig(config.toString());
            assertThrows(NumberFormatException.class, TempoServer::new);

            Tempo.readConfig();
            assertEquals(55290, new TempoServer().getPort());
        } finally {
            configField.set(null, previousConfig);
            filenameField.set(null, previousFilename);
        }
    }
}