# HTTP Operator Guide

TempoServer provides an HTTP endpoint for monitoring Tempo. Currently, `/status`
is the only application endpoint; no management operations are exposed.

## Configuration

Tempo reads the HTTP settings from the `statusServer` object in its global JSON
configuration. The default file is `cfg/tempo.cfg`, relative to the process
working directory. Select another file with `-f path/to/tempo.cfg` or
`--file path/to/tempo.cfg`. Restart Tempo after changing the configuration.

```json
{
  "statusServer": {
    "port": 55290
  }
}
```

`port` is the HTTP listening port. If the object or port is omitted, the port
defaults to `55290`, as specified in the development configuration. Set it to
an available port; an invalid value or a port already in use prevents startup.
If the selected configuration file is missing, Tempo prints a notice and uses
defaults; invalid or unreadable configuration files cause startup to fail.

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
does not check job execution, dependencies, or overall service readiness. Other
paths return HTTP `404`. The HTTP server stops during normal Tempo shutdown.

## Docker

The image uses `/app` as its working directory and loads `/app/cfg/tempo.cfg`
by default. To change the port, mount a complete replacement configuration at
that path and restart the container. Include any other required settings, such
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