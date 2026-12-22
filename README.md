# Tempo

Containerized Java 21 background service and job runner supervised by `supervisord`.

## Build and run

Run `mvn package` to build the executable fat JAR, then start it with:

```bash
java -jar target/tempo.jar
```

By default, Tempo reads `tempo.cfg` from the working directory. To select a
different configuration file, use `-f path/to/config.json` or
`--file path/to/config.json`.
Files in `cfg/`, including `cfg/tempo.cfg`, are examples and are not loaded
unless explicitly selected or copied to the working directory as `tempo.cfg`.
If the selected file is missing, Tempo prints a notice and continues with an
empty configuration and the defaults described below. Invalid or unreadable
configuration files still cause startup to fail.

Each runtime has a generated instance identifier and can optionally be named.
See the [instance operator guide](docs/instance.md) for configuration and Docker examples.

The example `cfg/tempo.cfg` selects a local vault; enabling it requires a vault file
and the `vault.password` Java system property. See the
[vault operator guide](docs/vault.md) for setup, Docker, and other providers.

The global configuration's `logging.categories` is a comma-separated string of
independent, case-insensitive category names. Logs go to standard output. The
default is `INFO,NOTICE,WARN,ERROR,FATAL`; an empty string disables all
categories. Custom category names are also supported.
The `logging.formatter` setting selects `default` (the default) or `console`.
See the [logging operator guide](docs/logging.md) for examples and details.

The `statusServer.port` setting controls the HTTP health server's listening
port and defaults to `55290`. Its `/status` endpoint returns healthy JSON, and
`/statistics` exposes task and runtime metrics as JSON.
See the [HTTP operator guide](docs/http.md) for configuration and Docker access.

See the [task configuration guide](docs/tasks.md) for task settings and known
implementation limitations.

## Build and Push via GitHub Actions
1. Create a new GitHub repository and push this folder to the `main` branch.
2. GitHub Actions will run `.github/workflows/docker-build.yml`, build `target/tempo.jar`, and push the container image to `ghcr.io/<owner>/<repo>:latest`.

## Test in GitHub Codespaces (Without Local Docker)
1. On GitHub, open **Code > Codespaces > Create codespace on main**.
2. Run:
   ```bash
   mvn package -DskipTests
   docker compose up -d --build
   docker compose logs -f
   ```
3. Test automatic restart:
   ```bash
   docker exec tempo pkill -9 -f tempo.jar
   docker compose logs --tail=20
   ```
