# Logging Operator Guide

Tempo reads logging settings from the `logging` object in its global JSON
configuration. The default file is `tempo.cfg`, relative to the working
directory. Choose another file with `-f path/to/tempo.cfg` or
`--file path/to/tempo.cfg`. Restart Tempo after changing the file.

## Configuration

```json
{
  "logging": {
    "categories": "INFO,NOTICE,WARN,ERROR,FATAL",
    "formatter": "default"
  }
}
```

Both settings are optional. If the `logging` object or a setting is omitted,
Tempo uses the defaults shown above. The example configuration in
`cfg/tempo.cfg` explicitly specifies these defaults when selected.

### Categories

`categories` is a comma-separated string of independent category names, not a
severity threshold. Names are case-insensitive and surrounding whitespace is
ignored. Built-in categories are `TRACE`, `DEBUG`, `INFO`, `NOTICE`, `WARN`,
`ERROR`, and `FATAL`; custom category names can also be enabled. An empty
string disables all categories. For example, to include diagnostic messages:

```json
{"logging": {"categories": "DEBUG,INFO,WARN,ERROR,FATAL"}}
```

Only explicitly listed categories are enabled, so the example does not enable
`NOTICE` or `TRACE`.

### Formatter

`formatter` accepts the following case-insensitive names; surrounding whitespace
is ignored. An unrecognized value prevents startup.

- `default` uses `coyote.commons.log.DefaultFormatter`. Each entry includes a
  timestamp with time zone, thread, category, timing information, and message.
  `DEBUG` and `TRACE` also include source location information.
- `console` uses `coyote.commons.log.ConsoleFormatter` for compact entries
  beginning with the category and message. Diagnostic entries include source
  location information.

For compact output, configure `"formatter": "console"` in the `logging` object.
If omitted, `default` is used.

## Viewing logs

Tempo writes log entries to standard output; the formatter does not change the
destination. For the provided Docker Compose deployment, view them with:

```bash
docker compose logs -f
```