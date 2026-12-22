# Instance Identity

Each Tempo runtime generates a random UUID when it starts. It remains unchanged
for that runtime and a new UUID is generated on each restart, including Docker
container restarts. It is not persisted or configurable. The identifier is logged
at INFO at startup and is also the `id` in the `/statistics` response, so it can
be used to correlate metrics with that runtime. UUID collisions are extremely
unlikely, but UUIDs do not provide an absolute uniqueness guarantee.

## Naming an instance

An optional name identifies an instance for operators; unlike the UUID, it need
not be unique and can remain the same across restarts. Add `name` at the top
level of the global JSON configuration, preserving any other settings:

```json
{
  "name": "ServiceDeskSync"
}
```

Alternatively, set the Java system property before `-jar`:

```bash
java -Dinstance.name=ServiceDeskSync -jar target/tempo.jar
```

For Docker, pass the property to the JVM using `JAVA_TOOL_OPTIONS`:

```bash
docker run -e 'JAVA_TOOL_OPTIONS=-Dinstance.name=ServiceDeskSync' your-tempo-image
```

The system property overrides the configuration, including when it is blank.
Leading and trailing whitespace is removed; an empty or whitespace-only name
means anonymous. If neither source supplies a name, the server is anonymous and
no name is used or logged, but it still has an instance identifier. A configured
name is logged in a separate INFO message at startup. INFO must be enabled in
`logging.categories` to see these messages; see the [logging guide](logging.md).
Restart the runtime to apply a name change.