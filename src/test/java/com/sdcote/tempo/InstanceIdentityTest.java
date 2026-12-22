package com.sdcote.tempo;

import coyote.commons.log.Log;
import coyote.commons.log.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InstanceIdentityTest {
    /** Checks identity, precedence, anonymous operation, and startup log messages. */
    @Test
    void resolvesAndLogsIdentity(@TempDir Path directory) throws Exception {
        Field configField = Tempo.class.getDeclaredField("CONFIG");
        Field filenameField = Tempo.class.getDeclaredField("instanceConfigFileName");
        Field nameField = Tempo.class.getDeclaredField("instanceName");
        configField.setAccessible(true);
        filenameField.setAccessible(true);
        nameField.setAccessible(true);
        Object previousConfig = configField.get(null);
        Object previousFilename = filenameField.get(null);
        Object previousName = nameField.get(null);
        String previousProperty = System.getProperty("instance.name");
        Logger previousLogger = Log.getDefaultLogger();
        PrintStream original = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PrintStream captured = new PrintStream(output)) {
            System.setOut(captured);
            System.clearProperty("instance.name");
            Path file = directory.resolve("tempo.json");
            Files.writeString(file, "{\"name\":\"ServiceDeskSync\"}");
            Tempo.readConfig(file.toString());
            Main.initLogging();
            Tempo.initInstanceName();
            assertEquals("ServiceDeskSync", Tempo.getInstanceName());
            String id = Tempo.getInstanceId();
            assertEquals(id, UUID.fromString(id).toString());
            assertEquals(id, Main.getStatBoard().getId());
            Main.logInstanceIdentity();
            assertTrue(output.toString().contains("Instance identifier: " + id));
            assertTrue(output.toString().contains("Instance name: ServiceDeskSync"));

            System.setProperty("instance.name", " override ");
            Tempo.initInstanceName();
            assertEquals("override", Tempo.getInstanceName());
            System.setProperty("instance.name", " ");
            Tempo.initInstanceName();
            assertNull(Tempo.getInstanceName());
            output.reset();
            Main.logInstanceIdentity();
            assertTrue(output.toString().contains("Instance identifier: " + id));
            assertFalse(output.toString().contains("Instance name:"));

            System.clearProperty("instance.name");
            Tempo.useDefaultConfig();
            Tempo.initInstanceName();
            assertNull(Tempo.getInstanceName());
            assertEquals(id, Tempo.getInstanceId());
        } finally {
            System.setOut(original);
            Log.addLogger(Log.DEFAULT_LOGGER_NAME, previousLogger);
            configField.set(null, previousConfig);
            filenameField.set(null, previousFilename);
            nameField.set(null, previousName);
            if (previousProperty == null) System.clearProperty("instance.name");
            else System.setProperty("instance.name", previousProperty);
        }
    }
}