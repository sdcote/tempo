package com.sdcote.tempo;

import coyote.commons.log.Log;
import coyote.commons.log.Logger;
import coyote.commons.log.ConsoleFormatter;
import coyote.commons.log.DefaultFormatter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LoggingTest {
    /** Verifies configuration controls actual output and replaces earlier categories. */
    @Test
    void configuresCategoriesFromGlobalConfiguration(@TempDir Path directory) throws Exception {
        Path config = directory.resolve("tempo.json");
        PrintStream original = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Field configField = Tempo.class.getDeclaredField("CONFIG");
        Field filenameField = Tempo.class.getDeclaredField("instanceConfigFileName");
        configField.setAccessible(true);
        filenameField.setAccessible(true);
        Object previousConfig = configField.get(null);
        Object previousFilename = filenameField.get(null);
        Logger previousLogger = Log.getDefaultLogger();
        try (PrintStream captured = new PrintStream(output)) {
            System.setOut(captured);
            Files.writeString(config, "{\"logging\":{\"categories\":\"INFO, WARN, CUSTOM\"}}");
            Tempo.readConfig(config.toString());
            Main.initLogging();
            Log.info("visible info");
            Log.warn("visible warning");
            Log.append("CUSTOM", "visible custom");
            Log.error("hidden error");
            assertTrue(output.toString().contains("visible info"));
            assertTrue(output.toString().contains("visible warning"));
            assertTrue(output.toString().contains("visible custom"));
            assertFalse(output.toString().contains("hidden error"));

            Files.writeString(config, "{\"logging\":{\"categories\":\"ERROR\"}}");
            Tempo.readConfig(config.toString());
            Main.initLogging();
            assertFalse(Log.isLogging(Log.INFO));
            assertTrue(Log.isLogging(Log.ERROR));

            Files.writeString(config, "{\"logging\":{\"categories\":\"\"}}");
            Tempo.readConfig(config.toString());
            Main.initLogging();
            assertFalse(Log.isLogging(Log.ERROR));

            Files.writeString(config, "{}");
            Tempo.readConfig(config.toString());
            Main.initLogging();
            assertTrue(Log.isLogging(Log.INFO));
            assertTrue(Log.isLogging(Log.WARN));
            assertFalse(Log.isLogging(Log.DEBUG));
            assertInstanceOf(DefaultFormatter.class, Log.getDefaultLogger().getFormatter());

            Files.writeString(config, "{\"logging\":{\"formatter\":\"console\"}}");
            Tempo.readConfig(config.toString());
            Main.initLogging();
            assertInstanceOf(ConsoleFormatter.class, Log.getDefaultLogger().getFormatter());
            output.reset();
            Log.info("console message");
            assertTrue(output.toString().startsWith("INFO | console message"));

            Files.writeString(config, "{\"logging\":{\"formatter\":\" DEFAULT \"}}");
            Tempo.readConfig(config.toString());
            Main.initLogging();
            assertInstanceOf(DefaultFormatter.class, Log.getDefaultLogger().getFormatter());
            output.reset();
            Log.info("default message");
            assertTrue(output.toString().contains(" | INFO | "));
            assertTrue(output.toString().contains("default message"));

            Files.writeString(config, "{\"logging\":{\"formatter\":\"unknown\"}}");
            Tempo.readConfig(config.toString());
            assertThrows(IllegalArgumentException.class, Main::initLogging);
        } finally {
            System.setOut(original);
            Log.addLogger(Log.DEFAULT_LOGGER_NAME, previousLogger);
            configField.set(null, previousConfig);
            filenameField.set(null, previousFilename);
        }
    }
}