package com.sdcote.tempo;

import com.sdcote.tempo.task.Heartbeat;
import coyote.commons.cfg.Config;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TempoTaskTest {
    /** Verifies configuration and initialization precede execution. */
    @Test
    void runsLifecycleInOrder() throws Exception {
        List<String> calls = new ArrayList<>();
        CountDownLatch executed = new CountDownLatch(1);
        TempoTask task = new AbstractTempoTask() {
            @Override
            public String name() { return "test"; }

            @Override
            public void configure(Config config) {
                assertNotNull(config);
                calls.add("configure");
            }

            @Override
            public void initialize() { calls.add("initialize"); }

            @Override
            public void execute() {
                calls.add("execute");
                executed.countDown();
            }
        };
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            Main.scheduleWithGuard(scheduler, task, new Config(), null);
            assertTrue(executed.await(5, TimeUnit.SECONDS));
            assertEquals(List.of("configure", "initialize", "execute"), calls);
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies failed configuration does not initialize or execute the task. */
    @Test
    void doesNotScheduleAfterConfigurationFailure() {
        List<String> calls = new ArrayList<>();
        TempoTask task = new AbstractTempoTask() {
            @Override
            public String name() { return "broken"; }

            @Override
            public void configure(Config config) {
                calls.add("configure");
                throw new IllegalArgumentException("bad configuration");
            }

            @Override
            public void initialize() { calls.add("initialize"); }

            @Override
            public void execute() { calls.add("execute"); }
        };
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            assertThrows(IllegalStateException.class,
                    () -> Main.scheduleWithGuard(scheduler, task, new Config(), null));
            assertEquals(List.of("configure"), calls);
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies failed initialization prevents task execution. */
    @Test
    void doesNotScheduleAfterInitializationFailure() {
        List<String> calls = new ArrayList<>();
        TempoTask task = new AbstractTempoTask() {
            @Override
            public String name() { return "broken"; }

            @Override
            public void configure(Config config) { calls.add("configure"); }

            @Override
            public void initialize() {
                calls.add("initialize");
                throw new IllegalStateException("initialization failed");
            }

            @Override
            public void execute() { calls.add("execute"); }
        };
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try {
            assertThrows(IllegalStateException.class,
                    () -> Main.scheduleWithGuard(scheduler, task, new Config(), null));
            assertEquals(List.of("configure", "initialize"), calls);
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies the existing jobs implement the lifecycle. */
    @Test
    void builtInJobsAreTempoTasks() throws Exception {
        for (TempoTask task : List.of(new Heartbeat(), new SyncJob())) {
            assertInstanceOf(AbstractTempoTask.class, task);
            task.configure(new Config());
            task.initialize();
        }
    }
}