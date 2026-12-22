package com.sdcote.tempo;

import coyote.commons.vault.ConfigurationException;
import coyote.commons.vault.NullVault;
import coyote.commons.vault.Provider;
import coyote.commons.vault.Vault;
import coyote.commons.minivault.Entries;
import coyote.commons.minivault.data.DocumentHelper;
import coyote.commons.minivault.util.CryptUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class VaultTest {
    private static String method;
    private static Map<String, String> properties;

    /** Restores process-wide vault state after each test. */
    @AfterEach
    void cleanup() {
        Tempo.closeVault();
        System.clearProperty("vault.password");
    }

    /** Verifies provider settings and the system password reach a custom provider. */
    @Test
    void loadsConfiguredProvider(@TempDir Path directory) throws Exception {
        Path config = directory.resolve("tempo.cfg");
        Files.writeString(config, "{\"vault\":{\"provider\":\"com.sdcote.tempo.VaultTest$TestProvider\",\"method\":\"remote\",\"properties\":{\"endpoint\":\"example\",\"password\":\"ignored\"}}}");
        System.setProperty("vault.password", "secret");
        Tempo.readConfig(config.toString());
        Tempo.initVault();
        assertNotNull(Tempo.getVault());
        assertEquals("remote", method);
        assertEquals(Map.of("endpoint", "example", "password", "secret"), properties);
        Tempo.closeVault();
        assertNull(Tempo.getVault());
    }

    /** Verifies missing vault settings use a no-op vault and invalid providers fail. */
    @Test
    void handlesAbsentAndInvalidProvider(@TempDir Path directory) throws Exception {
        Path config = directory.resolve("tempo.cfg");
        for (String contents : new String[]{"", "  \n", "{}", "{\"vault\":{}}", "{\"vault\":{\"provider\":\"  \"}}"}) {
            Files.writeString(config, contents);
            Main.loadConfiguration(config.toString());
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            PrintStream original = System.out;
            try (PrintStream captured = new PrintStream(output)) {
                System.setOut(captured);
                Main.initLogging();
                Tempo.initVault();
                assertInstanceOf(NullVault.class, Tempo.getVault());
                assertNull(Tempo.getVault().getEntry("missing"));
                assertTrue(output.toString().contains("No vault specified"));
            } finally {
                System.setOut(original);
            }
        }
        Main.loadConfiguration(directory.resolve("missing.cfg").toString());
        Main.initLogging();
        Tempo.initVault();
        assertInstanceOf(NullVault.class, Tempo.getVault());
        assertNull(Tempo.getVault().getEntry("missing"));
        Files.writeString(config, "{\"vault\":{\"provider\":\"missing.Provider\"}}");
        Tempo.readConfig(config.toString());
        assertThrows(IllegalStateException.class, Tempo::initVault);
    }

    /** Verifies a local vault without a system password falls back to a no-op vault. */
    @Test
    void localProviderRequiresPassword(@TempDir Path directory) throws Exception {
        Path vault = Files.createFile(directory.resolve("tempo.vault"));
        Path config = directory.resolve("tempo.cfg");
        for (String provider : new String[]{"Local", " lOcAl ", "coyote.commons.vault.provider.Local"}) {
            Files.writeString(config, "{\"vault\":{\"provider\":\"" + provider + "\",\"properties\":{\"filename\":\"" + vault.toString().replace('\\', '/') + "\",\"password\":\"ignored\"}}}");
            Tempo.readConfig(config.toString());
            for (String password : new String[]{"", "  "}) {
                System.setProperty("vault.password", password);
                Tempo.initVault();
                assertInstanceOf(NullVault.class, Tempo.getVault());
                assertNull(Tempo.getVault().getEntry("missing"));
            }
            System.clearProperty("vault.password");
            Tempo.initVault();
            assertInstanceOf(NullVault.class, Tempo.getVault());
        }
    }

    /** Opens an encrypted MiniVault using the configured local provider. */
    @Test
    void opensLocalVault(@TempDir Path directory) throws Exception {
        Path vault = directory.resolve("tempo.vault");
        DocumentHelper.newInstance(vault.toString(), CryptUtils.getPKCS5Sha256Hash("secret".toCharArray()))
                .writeJsonDocument(new Entries(), false);
        Path config = directory.resolve("tempo.cfg");
        Files.writeString(config, "{\"vault\":{\"provider\":\"coyote.commons.vault.provider.Local\",\"properties\":{\"filename\":\"" + vault.toString().replace('\\', '/') + "\"}}}");
        Tempo.readConfig(config.toString());
        // Commons can retain an open file handle when decryption fails; isolate that path in a JVM.
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), WrongPasswordCheck.class.getName(), config.toString())
                .inheritIO().start();
        assertEquals(0, process.waitFor());
        System.setProperty("vault.password", "secret");
        Tempo.initVault();
        assertNotNull(Tempo.getVault());
        assertNull(Tempo.getVault().getEntry("missing"));
        Tempo.closeVault();
        for (String provider : new String[]{"Local", "local", "LOCAL", " lOcAl "}) {
            Files.writeString(config, "{\"vault\":{\"provider\":\"" + provider + "\",\"properties\":{\"filename\":\"" + vault.toString().replace('\\', '/') + "\"}}}");
            Tempo.readConfig(config.toString());
            Tempo.initVault();
            assertNotNull(Tempo.getVault(), provider);
            Tempo.closeVault();
        }
    }

    /** Runs the failed decryption check in an isolated process. */
    public static class WrongPasswordCheck {
        /** Checks that an incorrect master password prevents initialization. */
        public static void main(String[] args) {
            Tempo.readConfig(args[0]);
            System.setProperty("vault.password", "wrong");
            assertThrows(IllegalStateException.class, Tempo::initVault);
        }
    }

    /** Captures the settings passed through the Commons provider API. */
    public static class TestProvider implements Provider {
        /** Creates a vault and records its configuration. */
        @Override
        public Vault createVault(String selectedMethod, Map<String, String> selectedProperties) throws ConfigurationException {
            method = selectedMethod;
            properties = selectedProperties;
            return new NullVault();
        }

        /** Returns the provider name. */
        @Override
        public String getName() {
            return "test";
        }
    }
}