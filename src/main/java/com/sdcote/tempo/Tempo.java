package com.sdcote.tempo;

import coyote.commons.ExceptionUtil;
import coyote.commons.cfg.Config;
import coyote.commons.cfg.ConfigurationException;
import coyote.commons.cfg.ConfigUtil;
import coyote.commons.dataframe.marshal.MarshalException;
import coyote.commons.log.Log;
import coyote.commons.vault.NullVault;
import coyote.commons.vault.ProviderLoadException;
import coyote.commons.vault.Vault;
import coyote.commons.vault.VaultBuilder;
import coyote.commons.vault.VaultException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * This is a static fixture that all classes in this project can use to share common constants and methods.
 */
public class Tempo {
    private static final String INSTANCE_ID = UUID.randomUUID().toString();
    private static final String INSTANCE_NAME_PROPERTY = "instance.name";
    private static final String NAME = "name";
    private static final String DEFAULT_CFG_FILENAME = "tempo.cfg";
    private static final String VAULT_SECTION = "vault";
    private static final String PROVIDER = "provider";
    private static final String METHOD = "method";
    private static final String PROPERTIES = "properties";
    private static final String PASSWORD = "password";
    private static final String VAULT_PASSWORD = "vault.password";
    private static final String LOCAL_PROVIDER = "coyote.commons.vault.provider.Local";
    private static final Map<String, String> VAULT_PROVIDERS = Map.of(
            "local", LOCAL_PROVIDER);
    private static Config CONFIG;
    private static Vault vaultInstance;
    private static String instanceConfigFileName = null;
    private static volatile String instanceName;

    /** Returns the identifier generated for this runtime. */
    public static String getInstanceId() {
        return INSTANCE_ID;
    }

    /** Returns the configured instance name, or null for an anonymous instance. */
    public static String getInstanceName() {
        return instanceName;
    }

    /** Resolves the instance name once during startup; a system property takes precedence. */
    static void initInstanceName() {
        String name = System.getProperty(INSTANCE_NAME_PROPERTY);
        if (name == null) {
            name = getConfig().getString(NAME);
        }
        instanceName = name == null || name.isBlank() ? null : name.trim();
    }


    /** Loads the default configuration relative to the current working directory. */
    public static void readConfig() {
        readConfig(DEFAULT_CFG_FILENAME);
    }


    /**
     * Loads and publishes a configuration, retaining the previous one on failure.
     *
     * @param cfgFilename path to the JSON configuration file
     * @throws IllegalStateException if the configuration cannot be read
     */
    public static synchronized void readConfig(String cfgFilename) {
        Config config;
        try (InputStream stream = Files.newInputStream(Path.of(cfgFilename))) {
            config = Config.read(stream);
        } catch (IOException | ConfigurationException | MarshalException e) {
            throw new IllegalStateException("Could not read configuration file: " + cfgFilename, e);
        }
        CONFIG = config;
        instanceConfigFileName = cfgFilename;
    }

    /** Initializes an empty configuration without associating it with a file. */
    static synchronized void useDefaultConfig() {
        CONFIG = new Config();
        instanceConfigFileName = null;
    }


    /** Saves the loaded configuration to the file from which it was read. */
    public static synchronized void saveConfig() {
        if (CONFIG != null && instanceConfigFileName != null) {
            try {
                ConfigUtil.writeConfig(CONFIG, instanceConfigFileName);
            } catch (IOException e) {
                Log.error(String.format("Could not save configuration file `%s` - %s", instanceConfigFileName, ExceptionUtil.stackTrace(e)));
            }
        }
    }

    /**
     * Returns the successfully loaded global configuration.
     *
     * @return the global configuration, never null
     * @throws IllegalStateException if configuration has not been loaded
     */
    public static synchronized Config getConfig() {
        if (CONFIG == null) {
            throw new IllegalStateException("Configuration has not been loaded");
        }
        return CONFIG;
    }

    /** Creates the configured vault, or a no-op vault if no provider or local password is specified. */
    static synchronized void initVault() {
        Config vault = getConfig().getSection(VAULT_SECTION);
        String provider = vault == null ? null : vault.getString(PROVIDER);
        if (provider == null || provider.isBlank()) {
            Log.error("No vault specified; using a no-op vault.");
            closeVault();
            vaultInstance = new NullVault();
            return;
        }
        String providerName = provider.trim();
        String providerClass = VAULT_PROVIDERS.getOrDefault(providerName.toLowerCase(Locale.ROOT), providerName);
        String password = System.getProperty(VAULT_PASSWORD);
        if (LOCAL_PROVIDER.equals(providerClass) && (password == null || password.isBlank())) {
            Log.error("Local vault password not specified; using a no-op vault.");
            closeVault();
            vaultInstance = new NullVault();
            return;
        }
        VaultBuilder builder = new VaultBuilder().setProvider(providerClass).setMethod(vault.getString(METHOD));
        Config properties = vault.getSection(PROPERTIES);
        if (properties != null) {
            for (String name : properties.getNames()) {
                if (!PASSWORD.equalsIgnoreCase(name)) {
                    builder.setProperty(name, properties.getString(name));
                }
            }
        }
        builder.setProperty(PASSWORD, password);
        try {
            Vault replacement = builder.build();
            if (replacement == null) {
                throw new IllegalStateException("Vault provider returned no vault");
            }
            closeVault();
            vaultInstance = replacement;
        } catch (coyote.commons.vault.ConfigurationException | VaultException | ProviderLoadException e) {
            throw new IllegalStateException("Could not initialize vault provider: " + provider, e);
        }
    }

    /**
     * Returns the shared vault after initialization, or null after it is closed.
     *
     * @return the configured vault
     */
    public static synchronized Vault getVault() {
        return vaultInstance;
    }

    /** Closes and clears the shared vault. */
    static synchronized void closeVault() {
        if (vaultInstance != null) {
            vaultInstance.close();
            vaultInstance = null;
        }
    }
}
