# Vault Configuration

Tempo loads an optional JVault provider from the global JSON configuration before starting the server. If the configuration or `vault` section is missing or empty, `vault.provider` is missing or blank, or the Local provider's `vault.password` system property is missing or blank, Tempo logs an error and continues with a no-op vault; all lookups return no entry. If a specified provider is invalid or cannot open its vault for another reason, startup fails.

Without `-f` or `--file`, Tempo looks for `tempo.cfg` in the working directory.

## Local encrypted vault

The example `cfg/tempo.cfg` selects the Commons `Local` provider when explicitly selected:

```json
"vault": {
  "provider": "Local",
  "properties": {
    "filename": "tempo.vault"
  }
}
```

`Local` is a case-insensitive shorthand for `coyote.commons.vault.provider.Local`; the fully qualified class name also works.

Create an encrypted MiniVault file using the Commons MiniVault tool, and place it at the configured path. `filename` is required and relative paths are resolved against the process working directory, not the configuration file. The process must have permission to access the file. Supply its master password as the Java system property `vault.password`; it is passed to the provider as `password`. For example:

```bash
java -Dvault.password='your-password' -jar target/tempo.jar -f cfg/tempo.cfg
```

Avoid putting passwords in configuration files, shell history, image layers, or source control. JVM command-line arguments and environment variables can be visible to other users or tooling; restrict access appropriately. The `password` property in `vault.properties` is ignored, even when the system property is absent.

## Docker

The container runs from `/app`, so the sample filename resolves to `/app/tempo.vault`. Mount a configuration selecting the Local provider at `/app/tempo.cfg` and an existing vault at `/app/tempo.vault`, both readable by the container's `appuser`. Provide the Java system property using your deployment's secret management facilities. For example, the following illustrates the wiring; replace the placeholders using a secure deployment mechanism:

```bash
docker run --mount type=bind,src=/secure/tempo.cfg,dst=/app/tempo.cfg,readonly \
  --mount type=bind,src=/secure/tempo.vault,dst=/app/tempo.vault,readonly \
  -e 'JAVA_TOOL_OPTIONS=-Dvault.password=your-password' your-tempo-image
```

Without a command-line file option, Tempo looks for `/app/tempo.cfg`, relative to the container's working directory. The image does not supply this file. A missing configuration file causes Tempo to use an empty configuration and the no-op vault.

## Other providers

Set `provider` to a provider class available on the runtime classpath. Apart from the `Local` shorthand, simple class names are resolved case-sensitively in `coyote.commons.vault.provider`; a fully qualified class name supports external providers. CyberArk and Azure shorthands are not currently defined. The class must implement `coyote.commons.vault.Provider` and expose a public no-argument constructor. Add external provider dependencies to the runtime image or application classpath.

When using `java -jar`, the JVM ignores a separate `-cp` option. Package the provider and its dependencies in the application JAR, or launch `com.sdcote.tempo.Main` with a classpath containing `tempo.jar` and the provider JARs.

```json
"vault": {
  "provider": "com.example.RemoteProvider",
  "method": "HTTPS",
  "properties": {
    "endpoint": "https://vault.example.com"
  }
}
```

`method` is optional and its meaning is provider-specific. Each string in `properties` is passed to the provider by name, except `password`, which comes exclusively from `vault.password` if set. Consult the provider's documentation for supported methods, properties, authentication, and lifecycle requirements. `VaultBuilder` invokes the provider factory; Tempo does not call `open()` a second time and closes the resulting vault on shutdown.