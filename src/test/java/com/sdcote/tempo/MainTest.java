package com.sdcote.tempo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {
    /** Verifies startup reads the working-directory configuration instead of the example directory. */
    @Test
    void startsWithoutArgumentsOrVaultPassword(@TempDir Path directory) throws Exception {
        Path configDirectory = Files.createDirectory(directory.resolve("cfg"));
        String config = Files.readString(Path.of("cfg", "tempo.cfg")).replace("\"port\": 55290", "\"port\": 0");
        Files.writeString(configDirectory.resolve("tempo.cfg"), "{\"name\":\"wrong-config\"}");
        Files.writeString(directory.resolve("tempo.cfg"), config.replaceFirst("\\{", "{\"name\":\"working-config\","));
        String classpath = Arrays.stream(System.getProperty("java.class.path").split(java.util.regex.Pattern.quote(File.pathSeparator)))
                .map(entry -> Path.of(entry).toAbsolutePath().toString()).collect(Collectors.joining(File.pathSeparator));
        ProcessBuilder builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", classpath, Main.class.getName()).directory(directory.toFile())
                .redirectErrorStream(true);
        builder.environment().remove("JAVA_TOOL_OPTIONS");
        builder.environment().remove("JDK_JAVA_OPTIONS");
        builder.environment().remove("_JAVA_OPTIONS");
        Process process = builder.start();
        try {
            if (process.waitFor(3, TimeUnit.SECONDS)) {
                throw new AssertionError("Main exited instead of continuing to run: "
                        + new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        } finally {
            process.destroyForcibly();
            process.waitFor();
        }
        String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(output.contains("Instance name: working-config"), output);
        assertFalse(output.contains("wrong-config"), output);
    }
    @Test
    void servesStatusAndStops() throws Exception {
        TempoServer server = new TempoServer(0);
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
            TempoServer server = new TempoServer(socket.getLocalPort());
            try {
                assertThrows(java.io.IOException.class, server::start);
            } finally {
                server.stop();
            }
        }
    }
}