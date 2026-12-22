# RTW Task

`RtwTask` runs a Commons read-transform-write pipeline as a Tempo task. Put the
same engine configuration used by `coyote.RtwJob` in the task's `config` object.
For example, the following reads one static frame and writes it to the container
console as JSON every five minutes:

```json
{
  "tasks": {
    "example": {
      "class": "RtwTask",
      "cron": "*/5 * * * *",
      "config": {
        "name": "example-pipeline",
        "reader": { "class": "StaticReader", "fields": { "message": "Hello" } },
        "writer": { "class": "ConsoleWriter", "format": "json" }
      }
    }
  }
}
```

Use the fully qualified class `com.sdcote.tempo.task.RtwTask` if preferred.
The engine sections can alternatively be placed in a `configuration` object inside
`config`, as with `RtwJob`. Section names are case-insensitive. Commons supports
`reader`, `preload`, `filter`, `validate`, `transform`, `mapper`, `aggregator`,
`writer`, `preprocess` (or `task`), `postprocess`, `listener`, `context`, and
`vault`; their settings and component classes are defined by Commons. Multiple
writers can be configured as an array of writer objects. Components must be
available on the runtime classpath. Commons may log component configuration or
loading errors rather than fail startup, so inspect the logs when deploying.

Tempo's `cron`, not an RTW `schedule` or `repeat` setting, controls execution.
Omit `cron` to run once; see [task configuration](tasks.md) for scheduling and
the outer task settings. A new engine is initialized for each execution and
closed after it finishes; overlapping executions of the same task are skipped.
Each instance has a generated scheduler name, independent of the RTW `name`, so
multiple pipelines can be configured. Set an RTW `name` to identify the engine
and its job directory in logs and templates.

The Commons engine uses `app.home` and `app.work` system properties for its home
and work directories; defaults are the current directory and its `wrk` child.
Use container-mounted storage for input, output, or work data that must persist.
Tempo supplies its environment, system-property, and command-line symbols to
the engine. RTW components have their own path and template resolution rules.

Choose readers that finish or provide their own cooperative shutdown. The
Commons engine's shutdown methods do not stop a running reader, and Tempo's
shutdown timeout and interruption cannot guarantee that such a pipeline stops.