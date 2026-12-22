package com.sdcote.tempo;

import coyote.commons.CoyoteEnvironment;
import coyote.commons.CronEntry;
import coyote.commons.cfg.Config;
import coyote.commons.cli.ArgumentException;
import coyote.commons.cli.ArgumentList;
import coyote.commons.cli.Options;
import coyote.commons.cli.PosixParser;
import coyote.commons.dataframe.DataField;
import coyote.commons.dataframe.DataFrame;
import coyote.commons.i13n.StatBoard;
import coyote.commons.i13n.StatBoardImpl;
import coyote.commons.log.ConsoleAppender;
import coyote.commons.log.ConsoleFormatter;
import coyote.commons.log.DefaultFormatter;
import coyote.commons.log.Log;
import coyote.commons.rtw.Symbols;
import coyote.commons.rtw.TransformEngineFactory;
import coyote.commons.rtw.context.OperationalContext;
import coyote.commons.template.SymbolTable;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class Main {
    /**
     * A symbol table to support basic template functions
     */
    protected static final SymbolTable symbols = new SymbolTable();
    private static final String LOGGING_SECTION = "logging";
    private static final String CATEGORIES = "categories";
    private static final String FORMATTER = "formatter";
    private static final String DEFAULT_FORMATTER = "default";
    private static final String CONSOLE_FORMATTER = "console";
    private static final String DEFAULT_CATEGORIES = "INFO,NOTICE,WARN,ERROR,FATAL";
    private static final String TASKS = "tasks";
    private static final String TASK_CLASS = "class";
    private static final String DEFAULT_TASK_PACKAGE = "com.sdcote.tempo.task.";
    private static final String CRON = "cron";
    private static final String TASK_CONFIG = "config";
    private static final Map<ScheduledExecutorService, Set<String>> TASK_NAMES = new WeakHashMap<>();
    private static final Map<ScheduledExecutorService, TaskState> TASK_STATES = new WeakHashMap<>();

    /** State protected by the Main class monitor. */
    private static class TaskState {
        final Set<TempoTask> running = new HashSet<>();
        final Set<ScheduledFuture<?>> scheduled = new HashSet<>();
        boolean stopping;
    }
    /**
     * The command line arguments used to invoke the system
     */
    private static String[] commandLineArguments = null;
    static String configurationFileName;
    private static ScheduledExecutorService scheduler;
    /**
     * The component responsible for tracking operational statistics for all the components in this runtime
     */
    private static final StatBoard stats = new StatBoardImpl();
    static {
        stats.setId(Tempo.getInstanceId());
        stats.enableTiming(true);
        stats.enableGauges(true);
    }

    /** Returns the statistics board shared by the service and its tasks. */
    public static StatBoard getStatBoard() {
        return stats;
    }
    /**
     * The operational context for this job, providing a shared space for job components to communicate.
     */
    private final OperationalContext context = new OperationalContext();

    protected static final String DEFAULT_HOME = System.getProperty("user.dir");


    public static void main(String[] args) throws IOException, ArgumentException {
        parseArgs(args);
        loadConfiguration(configurationFileName);
        initLogging();
        Tempo.initInstanceName();
        logInstanceIdentity();
        initSymbols();
        Tempo.initVault();

        Log.info("Starting Tempo Server...");

        TempoServer server = new TempoServer();
        try {
            server.start();
        } catch (IOException e) {
            server.stop();
            Tempo.closeVault();
            throw e;
        }

        // create the scheduler
        ScheduledThreadPoolExecutor taskExecutor = new ScheduledThreadPoolExecutor(2);
        taskExecutor.prestartAllCoreThreads();
        scheduler = taskExecutor;

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Log.info("Shutdown signal received. Stopping scheduler...");
            server.stop();
            shutdownExecutor(scheduler);
            Tempo.closeVault();
            Log.info("Tempo service stopped cleanly.");
        }));

        try {
            scheduleJobs(scheduler, Tempo.getConfig());
        } catch (RuntimeException e) {
            shutdownExecutor(scheduler);
            server.stop();
            Tempo.closeVault();
            throw e;
        }
    }

    /** Logs the runtime identity after logging and configuration are initialized. */
    static void logInstanceIdentity() {
        Log.info("Instance identifier: " + Tempo.getInstanceId());
        if (Tempo.getInstanceName() != null) {
            Log.info("Instance name: " + Tempo.getInstanceName());
        }
    }

    /**
     * Parses and stores the command-line options for this invocation.
     *
     * @param args command-line options
     * @throws ArgumentException if the options are invalid
     */
    static void parseArgs(String[] args) throws ArgumentException {
        Options options = new Options().addOption("f", "file", true, "Configuration file");
        ArgumentList arguments = new PosixParser().parse(options, args);
        if (!arguments.getArgList().isEmpty()) {
            throw new IllegalArgumentException("Unexpected command-line arguments: " + arguments.getArgList());
        }
        configurationFileName = arguments.getOptionValue("f");
        commandLineArguments = args;
    }

    /**
     * Loads and schedules each task defined in the global configuration.
     *
     * @param executor executor on which tasks run
     * @param configuration global configuration
     */
    static void scheduleJobs(ScheduledExecutorService executor, Config configuration) {
        Config tasks = objectSection(configuration, TASKS);
        if (tasks == null) {
            return;
        }
        for (String id : tasks.getNames()) {
            Config definition = objectSection(tasks, id);
            if (definition == null) {
                throw new IllegalArgumentException("Task definition must be an object: " + id);
            }
            String className = definition.getString(TASK_CLASS);
            if (className == null || className.isBlank()) {
                throw new IllegalArgumentException("Task class is required: " + id);
            }
            CronEntry cron = taskCron(definition, id);
            Config taskConfig = objectSection(definition, TASK_CONFIG);
            try {
                String resolvedClassName = className.trim();
                if (!resolvedClassName.contains(".")) {
                    resolvedClassName = DEFAULT_TASK_PACKAGE + resolvedClassName;
                }
                TempoTask task = Class.forName(resolvedClassName).asSubclass(TempoTask.class)
                        .getConstructor().newInstance();
                scheduleWithGuard(executor, task, taskConfig == null ? new Config() : taskConfig, cron);
            } catch (ReflectiveOperationException | ClassCastException e) {
                throw new IllegalArgumentException("Could not load task " + id + ": " + className, e);
            }
        }
    }

    /**
     * Reads and validates the optional cron pattern.
     *
     * @param definition task definition
     * @param id task identifier for diagnostics
     * @return parsed schedule, or null for a one-shot task
     */
    private static CronEntry taskCron(Config definition, String id) {
        for (DataField field : definition.getFields()) {
            if ("initialDelaySeconds".equalsIgnoreCase(field.getName()) || "delaySeconds".equalsIgnoreCase(field.getName())) {
                throw new IllegalArgumentException("Fixed-delay scheduling is no longer supported: " + id);
            }
        }
        for (DataField field : definition.getFields()) {
            if (CRON.equalsIgnoreCase(field.getName())) {
                Object value = field.getObjectValue();
                if (!(value instanceof String pattern) || pattern.isBlank() || pattern.trim().split("\\s+").length != 5) {
                    throw new IllegalArgumentException("Invalid cron pattern for task: " + id);
                }
                try {
                    CronEntry cron = CronEntry.parse(pattern);
                    if (cron.getNextTime() == Long.MAX_VALUE) {
                        throw new IllegalArgumentException("Cron pattern has no matching date: " + id);
                    }
                    return cron;
                } catch (ParseException e) {
                    throw new IllegalArgumentException("Invalid cron pattern for task: " + id, e);
                }
            }
        }
        return null;
    }

    /**
     * Returns an optional object section, rejecting non-object values.
     *
     * @param parent parent configuration
     * @param name section name
     * @return the section or null if absent
     */
    private static Config objectSection(Config parent, String name) {
        for (DataField field : parent.getFields()) {
            if (name.equalsIgnoreCase(field.getName())) {
                if (field.isFrame() && field.isNull()) {
                    return new Config();
                }
                Object value = field.getObjectValue();
                if (!(value instanceof DataFrame frame) || frame.isArray()) {
                    throw new IllegalArgumentException(name + " must be an object");
                }
                return parent.getSection(name);
            }
        }
        return null;
    }

    /**
     * Populate the symbol table with useful value.
     */
    protected static void initSymbols() {
        symbols.readEnvironmentVariables();
        symbols.readSystemProperties();
        if (commandLineArguments != null) {
            for (int x = 0; x < commandLineArguments.length; x++) {
                symbols.put(Symbols.COMMAND_LINE_ARG_PREFIX + x, commandLineArguments[x]);
            }
        }
        symbols.put(Symbols.JOB_DIRECTORY, System.getProperty(CoyoteEnvironment.APP_HOME));
        symbols.put(Symbols.WORK_DIRECTORY, System.getProperty(CoyoteEnvironment.APP_WORK));
        TransformEngineFactory.setSymbols(symbols);
    }
    
    /**
     * Loads the default configuration or the file selected on the command line.
     *
     * @param filename selected configuration file, or null for the default
     */
    static void loadConfiguration(String filename) {
        try {
            if (filename == null) {
                Tempo.readConfig();
            } else {
                Tempo.readConfig(filename);
            }
        } catch (IllegalStateException e) {
            if (!(e.getCause() instanceof NoSuchFileException missing)) {
                throw e;
            }
            System.out.println("No configuration found: " + missing.getFile() + "; using defaults.");
            Tempo.useDefaultConfig();
        }
    }

    /**
     * Configures console logging from the loaded global configuration.
     */
    static void initLogging() {
        Config cfg = Tempo.getConfig();
        Config logging = cfg.getSection(LOGGING_SECTION);
        String formatter = logging == null ? null : logging.getString(FORMATTER);
        if (formatter == null) {
            formatter = DEFAULT_FORMATTER;
        }
        formatter = formatter.trim();
        if (!DEFAULT_FORMATTER.equalsIgnoreCase(formatter) && !CONSOLE_FORMATTER.equalsIgnoreCase(formatter)) {
            throw new IllegalArgumentException("Unsupported logging.formatter: " + formatter);
        }
        String categories = logging == null ? null : logging.getString(CATEGORIES);
        if (categories == null) {
            categories = DEFAULT_CATEGORIES;
        }
        long mask = Log.NO_EVENTS;
        for (String category : categories.split(",")) {
            if (!category.isBlank()) {
                mask |= Log.getCode(category.trim());
            }
        }
        ConsoleAppender appender = new ConsoleAppender(mask);
        appender.setFormatter(CONSOLE_FORMATTER.equalsIgnoreCase(formatter) ? new ConsoleFormatter() : new DefaultFormatter());
        Log.addLogger(Log.DEFAULT_LOGGER_NAME, appender);

    }

    /**
     * Configures, initializes and schedules a task with its supplied configuration.
     *
     * @param scheduler executor used to run the task
     * @param job task to schedule
     * @param config task-specific configuration
     * @param cron schedule, or null for a single immediate execution
     */
    static synchronized void scheduleWithGuard(
            ScheduledExecutorService scheduler,
            TempoTask job,
            Config config,
            CronEntry cron) {
        TaskState state = TASK_STATES.computeIfAbsent(scheduler, ignored -> new TaskState());
        if (state.stopping || scheduler.isShutdown()) {
            throw new RejectedExecutionException("Scheduler is shutting down");
        }
        String name = job.name();
        if (name == null || name.isBlank()) {
            Log.error("Task name must not be blank; task not loaded.");
            return;
        }
        Set<String> names = TASK_NAMES.computeIfAbsent(scheduler, ignored -> new HashSet<>());
        if (names.contains(name)) {
            Log.error("Duplicate task name: " + name + "; task not loaded.");
            return;
        }
        try {
            job.configure(config);
            job.initialize();
        } catch (Exception e) {
            throw new IllegalStateException("Could not initialize task: " + job.name(), e);
        }
        AtomicBoolean running = new AtomicBoolean(false);
        Runnable execution = () -> {
            synchronized (Main.class) {
                if (state.stopping) {
                    return;
                }
                if (!running.compareAndSet(false, true)) {
                    Log.info("[" + job.name() + "] Skipped overlapping execution.");
                    return;
                }
                state.running.add(job);
            }
            try {
                AbstractTempoTask.executeInstrumented(job);
            } catch (Throwable t) {
                Log.error("[" + job.name() + "] Job failed", t);
            } finally {
                synchronized (Main.class) {
                    state.running.remove(job);
                    running.set(false);
                }
            }
        };
        if (cron == null) {
            rememberScheduled(state, scheduler.schedule(execution, 0, TimeUnit.MILLISECONDS));
        } else {
            scheduleNext(scheduler, state, cron, execution);
        }
        names.add(name);
    }

    /**
     * Schedules the next matching minute, skipping occurrences missed while a task runs.
     *
     * @param scheduler executor used to run the task
     * @param cron task schedule
     * @param execution guarded task execution
     */
    private static synchronized void scheduleNext(ScheduledExecutorService scheduler, TaskState state, CronEntry cron, Runnable execution) {
        long next = cron.getNextTime();
        if (next == Long.MAX_VALUE || state.stopping || scheduler.isShutdown()) {
            return;
        }
        try {
            rememberScheduled(state, scheduler.schedule(() -> {
                try {
                    execution.run();
                } finally {
                    scheduleNext(scheduler, state, cron, execution);
                }
            }, Math.max(0, next - System.currentTimeMillis()), TimeUnit.MILLISECONDS));
        } catch (RejectedExecutionException e) {
            if (!scheduler.isShutdown()) {
                throw e;
            }
        }
    }

    /** Records a pending execution, discarding completed futures. Caller holds the class monitor. */
    private static void rememberScheduled(TaskState state, ScheduledFuture<?> future) {
        state.scheduled.removeIf(ScheduledFuture::isDone);
        if (future != null) {
            state.scheduled.add(future);
        }
    }

    /** Cancels pending executions, signals running tasks and waits for their completion. */
    static void shutdownExecutor(ScheduledExecutorService executor) {
        List<TempoTask> running;
        synchronized (Main.class) {
            TaskState state = TASK_STATES.computeIfAbsent(executor, ignored -> new TaskState());
            state.stopping = true;
            for (ScheduledFuture<?> future : state.scheduled) {
                future.cancel(false);
            }
            state.scheduled.clear();
            if (executor instanceof ScheduledThreadPoolExecutor scheduledExecutor) {
                scheduledExecutor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
                scheduledExecutor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
            }
            executor.shutdown();
            running = new ArrayList<>(state.running);
        }
        if (running.isEmpty()) {
            Log.info("No tasks are running.");
        }
        for (TempoTask task : running) {
            Log.info("Requesting termination of running task: " + task.name());
            try {
                task.requestStop();
            } catch (Throwable t) {
                Log.error("[" + task.name() + "] Stop request failed", t);
            }
        }
        boolean interrupted = false;
        while (!executor.isTerminated()) {
            try {
                executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

}
