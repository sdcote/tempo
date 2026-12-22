package com.sdcote.tempo;

import coyote.commons.cfg.Config;
import coyote.commons.cli.ArgumentException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TempoTest {
    /** Verifies configuration is published only after a successful read. */
    @Test
    void loadsAndPreservesConfiguration(@TempDir Path directory) throws Exception {
        assertThrows(IllegalStateException.class, Tempo::getConfig);

        Main.parseArgs(new String[0]);
        assertNull(Main.configurationFileName);
        Main.loadConfiguration(Main.configurationFileName);
        assertNotNull(Tempo.getConfig());

        Path configFile = directory.resolve("settings.json");
        Files.writeString(configFile, "{\"name\":\"tempo\"}");
        Main.parseArgs(new String[]{"-f", configFile.toString()});
        assertEquals(configFile.toString(), Main.configurationFileName);
        Main.loadConfiguration(Main.configurationFileName);
        Config config = Tempo.getConfig();
        assertNotNull(config);
        assertEquals("tempo", config.getString("name"));
        assertSame(config, Tempo.getConfig());

        Main.parseArgs(new String[]{"--file", configFile.toString()});
        Main.loadConfiguration(Main.configurationFileName);
        assertEquals("tempo", Tempo.getConfig().getString("name"));
        Main.parseArgs(new String[]{"--file=" + configFile});
        Main.loadConfiguration(Main.configurationFileName);
        config = Tempo.getConfig();
        assertEquals("tempo", config.getString("name"));
        assertThrows(ArgumentException.class, () -> Main.parseArgs(new String[]{"-f"}));
        assertThrows(ArgumentException.class, () -> Main.parseArgs(new String[]{"--unknown"}));
        assertThrows(IllegalArgumentException.class, () -> Main.parseArgs(new String[]{"settings.json"}));
        Main.parseArgs(new String[0]);
        assertNull(Main.configurationFileName);
        assertThrows(IllegalStateException.class, () -> Tempo.readConfig(directory.resolve("missing.json").toString()));
        assertSame(config, Tempo.getConfig());

        Path invalid = directory.resolve("invalid.json");
        Files.writeString(invalid, "{invalid");
        assertThrows(IllegalStateException.class, () -> Tempo.readConfig(invalid.toString()));
        assertThrows(IllegalStateException.class, () -> Main.loadConfiguration(invalid.toString()));
        assertSame(config, Tempo.getConfig());

        Tempo.saveConfig();
        assertTrue(Files.readString(configFile).contains("tempo"));
        assertFalse(Files.exists(directory.resolve("missing.json")));

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (PrintStream console = new PrintStream(output)) {
            System.setOut(console);
            Main.parseArgs(new String[]{"--file", directory.resolve("missing.json").toString()});
            Main.loadConfiguration(Main.configurationFileName);
        } finally {
            System.setOut(original);
        }
        assertTrue(output.toString().contains("No configuration found"));
        assertNotNull(Tempo.getConfig());
        assertNull(Tempo.getConfig().getString("name"));
        Tempo.saveConfig();
        assertFalse(Files.exists(directory.resolve("missing.json")));
        Main.initLogging();
        TempoServer server = new TempoServer();
        try {
            server.start();
            assertTrue(server.isAlive());
        } finally {
            server.stop();
        }
    }
}