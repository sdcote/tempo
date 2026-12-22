# Task Configuration

Tempo reads global JSON configuration from `tempo.cfg` in the working directory
by default. Select a different file with `-f path/to/tempo.cfg` or
`--file path/to/tempo.cfg`, and restart Tempo after changing it.

```json
{
  "tasks": {
    "heartbeat": {
      "class": "com.sdcote.tempo.task.Heartbeat",
      "cron": "* * * * *",
      "config": {}
    }
  }
}
```

`tasks` is an object keyed by arbitrary task IDs. Each value is an object with:

- `class`: required class name of a `TempoTask` implementation available on the
  runtime classpath and constructible with a no-argument constructor. An unqualified
  name is resolved in `com.sdcote.tempo.task`; for example, `Heartbeat` means
  `com.sdcote.tempo.task.Heartbeat`. Fully qualified names are used as supplied.
- `cron`: optional nonblank, valid five-field cron string (minute, hour, day of
  month, month, day of week), such as `* * * * *` for every minute.
- `config`: optional object passed to the task's `configure` method; when omitted,
  the task receives an empty configuration. Place any task-specific delays here;
  their meaning and units are defined by the task implementation.

Each task is configured and initialized before execution. Without `cron`, the
task runs once immediately. With `cron`, it runs at the next matching minute;
after each execution finishes, the next matching occurrence is scheduled, so
occurrences missed while the task runs are skipped. The schedule continues
after execution failures. If `tasks` is absent or empty, no tasks are scheduled.
Malformed task settings fail startup. The former top-level `initialDelaySeconds`
and `delaySeconds` settings are no longer supported and are rejected.

Cron uses the container's local time zone and minute resolution. Fields support
`*`, `?`, numeric values, lists, ranges, and steps; weekdays are `0` (Sunday)
through `6` (Saturday). Day-of-month and day-of-week restrictions must both
match. For example, `0 3 * * 2` runs on Tuesdays at 03:00. The former
30-second heartbeat interval cannot be represented; the sample runs it every
minute instead.

Each task implementation supplies its name through `name()`, independently of
its configuration ID. Names are case-sensitive and must be nonblank and unique
within the scheduler. A duplicate or blank name is logged as an error and the
task is not configured, initialized, or scheduled; other tasks continue loading.

On shutdown, Tempo cancels pending executions, logs the names of running tasks,
requests that they stop, and waits for them to finish before closing the vault.
Tasks should respond promptly and finish safely; shutdown has no timeout and can
wait indefinitely for a task that does not terminate. Implementations may override
`requestStop()` with a thread-safe, nonblocking signal. Tasks extending
`AbstractTempoTask` can instead periodically check `isStopRequested()` during
execution and release their resources before returning.

See [RTW Task](rtw-task.md) for configuring read-transform-write pipelines.