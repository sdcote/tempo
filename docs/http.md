# HTTP Operator Guide

TempoServer provides HTTP endpoints for monitoring Tempo. No management operations are exposed.

## Configuration

Tempo reads the HTTP settings from the `statusServer` object in its global JSON
configuration. The default file is `tempo.cfg`, relative to the process
working directory. Select another file with `-f path/to/tempo.cfg` or
`--file path/to/tempo.cfg`. Restart Tempo after changing the configuration.

```json
{
  "statusServer": {
    "port": 55290,
    "statisticsPath": "/statistics"
  }
}
```

`port` is the HTTP listening port. If the object or port is omitted, the port
defaults to `55290`, as specified in the development configuration. Set it to
an available port; an invalid value or a port already in use prevents startup.
If the selected configuration file is missing, Tempo prints a notice and uses
defaults; invalid or unreadable configuration files cause startup to fail.

`statisticsPath` sets the exact URL path for statistics and defaults to
`/statistics`. It must start with `/`, contain no query or fragment, and must
not conflict with `/status`.

## Monitoring

Request the endpoint from a host that can reach the server:

```bash
curl -i http://localhost:55290/status
```

A successful request returns HTTP `200`, content type `application/json`, and:

```json
{"status":"healthy"}
```

This is a static response indicating that the HTTP server is responding; it
does not check job execution, dependencies, or overall service readiness.

Request `curl http://localhost:55290/statistics` (or the configured path) for a
JSON snapshot of the shared statistics board, including uptime, heap usage,
counters, gauges, timers, states, and ARM metrics. Task metrics use the task
name as a prefix: `<name>.executions` counts attempts,
`<name>.executionTime` summarizes duration in milliseconds, and
`<name>.exceptions` reports the number of failures in its `total` field.
Metrics are cumulative for the lifetime of the process; a running task's timer
is active until it completes. Other paths return HTTP `404`. The HTTP server
stops during normal Tempo shutdown.

## Docker

The image uses `/app` as its working directory and looks for `/app/tempo.cfg`
by default; the image does not supply this file. To change the port, mount a
complete configuration at that path and restart the container. Include any other required settings, such
as the vault configuration; see the [vault guide](vault.md).

The supplied `docker-compose.yml` does not publish the HTTP port to the host.
For host-local monitoring, add a `ports` entry under the `tempo` service:

```yaml
ports:
  - "127.0.0.1:55290:55290"
```

If `statusServer.port` changes, update the container-side port in the mapping
and use the host-side port in monitoring requests. For example,
`127.0.0.1:55290:55300` maps host port `55290` to configured container port
`55300`.

## Network access

The endpoint has no application authentication or TLS configuration. Limit
access using container networking and firewall rules, and use a secured reverse
proxy if remote access is needed. Publishing on `127.0.0.1` limits the example
above to the Docker host; avoid exposing the service publicly.