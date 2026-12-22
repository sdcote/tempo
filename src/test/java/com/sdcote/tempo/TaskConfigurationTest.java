package com.sdcote.tempo;

import coyote.commons.cfg.Config;
import coyote.commons.log.ConsoleAppender;
import coyote.commons.log.Log;
import coyote.commons.log.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class TaskConfigurationTest {
    private static final String TASK_CLASS = RecordingTask.class.getName();
    private Method scheduleJobs;

    /** Verifies the supplied configuration schedules both jobs. */
    @Test
    void sampleConfigurationSchedulesBothJobs() throws Exception {
        CapturingScheduler scheduler = new CapturingScheduler();
        try {
            Main.scheduleJobs(scheduler, Config.read(Path.of("cfg", "tempo.cfg").toFile()));
            assertEquals(2, scheduler.commands.size());
            assertTrue(scheduler.delays.get(0) > 0 && scheduler.delays.get(0) <= 60_000);
            assertTrue(scheduler.delays.get(1) > 0 && scheduler.delays.get(1) <= 120_000);
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Resolves the required entry point before each contract test. */
    @BeforeEach
    void findScheduler() throws Exception {
        scheduleJobs = Main.class.getDeclaredMethod("scheduleJobs", ScheduledExecutorService.class, Config.class);
        assertTrue(Modifier.isStatic(scheduleJobs.getModifiers()));
        scheduleJobs.setAccessible(true);
    }

    /** Verifies configuration and initialization precede execution. */
    @Test
    void runsConfiguredTask() throws Exception {
        RecordingTask.calls.clear();
        RecordingTask.executed = new CountDownLatch(1);
        CapturingScheduler scheduler = new CapturingScheduler();
        try {
            schedule(scheduler, "{\"tasks\":{\"arbitrary-id\":{\"class\":\"" + TASK_CLASS
                    + "\",\"config\":{\"message\":\"hello\"}}}}");
            scheduler.commands.get(0).run();
            assertEquals(List.of("configure:hello", "initialize", "execute"), RecordingTask.calls);
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies unqualified names resolve in the default task package. */
    @Test
    void runsUnqualifiedTaskClass() throws Exception {
        RecordingTask.calls.clear();
        RecordingTask.executed = new CountDownLatch(1);
        CapturingScheduler scheduler = new CapturingScheduler();
        try {
            schedule(scheduler, "{\"tasks\":{\"job\":{\"class\":\"  ShortNameTask  \"}}}");
            scheduler.commands.get(0).run();
            assertEquals(List.of("configure:null", "initialize", "execute"), RecordingTask.calls);
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies the default package contains the documented heartbeat task. */
    @Test
    void loadsUnqualifiedHeartbeat() throws Exception {
        CapturingScheduler scheduler = new CapturingScheduler();
        try {
            schedule(scheduler, "{\"tasks\":{\"heartbeat\":{\"class\":\"Heartbeat\"}}}");
            assertEquals(1, scheduler.commands.size());
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies absent task configuration is supplied as an empty configuration. */
    @Test
    void suppliesEmptyOptionalConfig() throws Exception {
        RecordingTask.calls.clear();
        RecordingTask.executed = new CountDownLatch(1);
        CapturingScheduler scheduler = new CapturingScheduler();
        try {
            schedule(scheduler, "{\"tasks\":{\"other\":{\"class\":\"" + TASK_CLASS
                    + "\"}}}");
            scheduler.commands.get(0).run();
            assertEquals(List.of("configure:null", "initialize", "execute"), RecordingTask.calls);
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies missing and empty task collections schedule no work. */
    @Test
    void missingOrEmptyTasksScheduleNothing() throws Exception {
        CapturingScheduler scheduler = new CapturingScheduler();
        try {
            schedule(scheduler, "{}");
            schedule(scheduler, "{\"tasks\":{}}");
            assertTrue(scheduler.commands.isEmpty());
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Duplicate task names must not be configured or scheduled, including on later loads. */
    @Test
    void skipsDuplicateNamesAndContinuesLoading() throws Exception {
        RecordingTask.calls.clear();
        CapturingScheduler scheduler = new CapturingScheduler();
        Logger previousLogger = Log.getDefaultLogger();
        PrintStream original = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        String definition = "\"class\":\"" + TASK_CLASS + "\",\"cron\":\"* * * * *\"";
        try (PrintStream captured = new PrintStream(output)) {
            System.setOut(captured);
            Log.addLogger(Log.DEFAULT_LOGGER_NAME, new ConsoleAppender(Log.getCode(Log.ERROR)));
            schedule(scheduler, "{\"tasks\":{\"first\":{" + definition + "},\"duplicate\":{" + definition
                    + "},\"heartbeat\":{\"class\":\"com.sdcote.tempo.task.Heartbeat\","
                    + "\"cron\":\"* * * * *\"}}}");
            schedule(scheduler, "{\"tasks\":{\"later\":{" + definition + "}}}");
            assertEquals(List.of("configure:null", "initialize"), RecordingTask.calls);
            assertEquals(2, scheduler.commands.size());
            assertTrue(output.toString().contains("Duplicate task name: recording"));
        } finally {
            System.setOut(original);
            Log.addLogger(Log.DEFAULT_LOGGER_NAME, previousLogger);
            scheduler.shutdownNow();
        }
    }

    /** Verifies invalid structures, required fields, types and bounds are rejected. */
    @Test
    void rejectsMalformedSettings() throws Exception {
        String prefix = "{\"tasks\":{\"job\":{";
        String suffix = "}}}";
        String type = "\"class\":\"" + TASK_CLASS + "\",";
        List<String> invalid = List.of(
                "{\"tasks\":42}", "{\"tasks\":{\"job\":42}}", prefix + suffix,
                prefix + "\"class\":\"MissingTask\"" + suffix,
                prefix + "\"class\":\"missing.Task\"" + suffix,
                prefix + "\"class\":\"java.lang.String\"" + suffix,
                prefix + type + "\"cron\":42" + suffix,
                prefix + type + "\"cron\":null" + suffix,
                prefix + type + "\"cron\":\"  \"" + suffix,
                prefix + type + "\"cron\":\"invalid\"" + suffix,
                prefix + type + "\"cron\":\"* * * * * *\"" + suffix,
                prefix + type + "\"initialDelaySeconds\":0" + suffix,
                prefix + type + "\"delaySeconds\":1" + suffix,
                prefix + type + "\"config\":42" + suffix);
        ScheduledExecutorService scheduler = new CapturingScheduler();
        try {
            for (String json : invalid) {
                assertThrows(RuntimeException.class, () -> schedule(scheduler, json), json);
            }
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies a one-shot task executes once without scheduling another run. */
    @Test
    void oneShotDoesNotRepeat() throws Exception {
        RecordingTask.calls.clear();
        RecordingTask.executed = new CountDownLatch(1);
        CapturingScheduler scheduler = new CapturingScheduler();
        try {
            schedule(scheduler, "{\"tasks\":{\"job\":{\"class\":\"" + TASK_CLASS + "\"}}}");
            assertEquals(List.of(0L), scheduler.delays);
            scheduler.commands.get(0).run();
            assertEquals(List.of("configure:null", "initialize", "execute"), RecordingTask.calls);
            assertEquals(1, scheduler.commands.size());
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies recurring work is rescheduled after execution, including failure. */
    @Test
    void cronRepeatsAfterExecutionAndFailure() throws Exception {
        RecordingTask.calls.clear();
        RecordingTask.executed = new CountDownLatch(2);
        RecordingTask.fail = false;
        CapturingScheduler scheduler = new CapturingScheduler();
        try {
            schedule(scheduler, "{\"tasks\":{\"job\":{\"class\":\"" + TASK_CLASS
                    + "\",\"cron\":\"* * * * *\",\"config\":{\"message\":\"hello\",\"cron\":\"unchanged\"}}}}");
            assertEquals(1, scheduler.commands.size());
            assertEquals("unchanged", RecordingTask.config.getString("cron"));
            List<Integer> observed = new ArrayList<>();
            RecordingTask.duringExecution = () -> observed.add(scheduler.commands.size());
            scheduler.commands.get(0).run();
            assertEquals(2, scheduler.commands.size());
            RecordingTask.fail = true;
            scheduler.commands.get(1).run();
            assertEquals(3, scheduler.commands.size());
            assertEquals(List.of(1, 2), observed);
            assertEquals(List.of("configure:hello", "initialize", "execute", "execute"), RecordingTask.calls);
            scheduler.delays.forEach(delay -> assertTrue(delay > 0 && delay <= 60_000));
        } finally {
            RecordingTask.fail = false;
            RecordingTask.duringExecution = null;
            scheduler.shutdownNow();
        }
    }

    /** Captures scheduling requests without executing them on worker threads. */
    private static class CapturingScheduler extends ScheduledThreadPoolExecutor {
        final List<Runnable> commands = new ArrayList<>();
        final List<Long> delays = new ArrayList<>();

        /** Creates an idle executor. */
        CapturingScheduler() { super(1); }

        /** Records the command and its delay in milliseconds. */
        @Override
        public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
            commands.add(command);
            delays.add(unit.toMillis(delay));
            return null;
        }
    }

    /** Invokes the configuration entry point and exposes its original failure. */
    private void schedule(ScheduledExecutorService scheduler, String json) throws Exception {
        try {
            scheduleJobs.invoke(null, scheduler, new Config(json));
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        }
    }

    /** Public task used to verify reflective construction and lifecycle order. */
    public static class RecordingTask extends AbstractTempoTask {
        static final List<String> calls = new ArrayList<>();
        static CountDownLatch executed;
        static Config config;
        static boolean fail;
        static Runnable duringExecution;

        /** Returns the test task name. */
        @Override
        public String name() { return "recording"; }

        /** Records the task-specific configuration. */
        @Override
        public void configure(Config config) {
            assertNotNull(config);
            RecordingTask.config = config;
            calls.add("configure:" + config.getString("message"));
        }

        /** Records initialization. */
        @Override
        public void initialize() { calls.add("initialize"); }

        /** Records execution and releases the waiting test. */
        @Override
        public void execute() {
            calls.add("execute");
            if (duringExecution != null) duringExecution.run();
            executed.countDown();
            if (fail) throw new IllegalStateException("test failure");
        }
    }
}