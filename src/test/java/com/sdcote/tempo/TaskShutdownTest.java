package com.sdcote.tempo;

import coyote.commons.cfg.Config;
import coyote.commons.CronEntry;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskShutdownTest {
    /** Verifies the base class publishes the stop request to task implementations. */
    @Test
    void baseTaskExposesStopRequest() {
        class PollingTask extends AbstractTempoTask {
            @Override
            public String name() { return "polling"; }

            @Override
            public void execute() { }

            /** Returns the current stop flag. */
            boolean stopping() { return isStopRequested(); }
        }
        PollingTask task = new PollingTask();
        assertFalse(task.stopping());
        task.requestStop();
        assertTrue(task.stopping());
    }

    /** Verifies an unexecuted configured cron task is removed during shutdown. */
    @Test
    void cancelsConfiguredCronTask() throws Exception {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);
        AtomicBoolean ran = new AtomicBoolean();
        TempoTask task = new AbstractTempoTask() {
            @Override
            public String name() { return "pending-cron"; }

            @Override
            public void execute() { ran.set(true); }
        };
        try {
            Main.scheduleWithGuard(scheduler, task, new Config(), CronEntry.parse("* * * * *"));
            assertFalse(scheduler.getQueue().isEmpty());
            shutdownExecutor(scheduler);
            assertTrue(scheduler.isTerminated());
            assertTrue(scheduler.getQueue().isEmpty());
            assertFalse(ran.get());
        } finally {
            scheduler.shutdownNow();
        }
    }
    /** Verifies delayed work is cancelled instead of executed during shutdown. */
    @Test
    void cancelsQueuedDelayedWork() throws Exception {
        ScheduledExecutorService scheduler = new ScheduledThreadPoolExecutor(1);
        AtomicBoolean ran = new AtomicBoolean();
        try {
            ScheduledFuture<?> queued = scheduler.schedule(() -> ran.set(true), 1, TimeUnit.HOURS);
            shutdownExecutor(scheduler);
            assertTrue(scheduler.isTerminated());
            assertTrue(queued.isCancelled());
            assertFalse(ran.get());
        } finally {
            scheduler.shutdownNow();
        }
    }

    /** Verifies shutdown requests a running task to stop and waits until it finishes. */
    @Test
    void signalsRunningTaskAndWaitsForCompletion() throws Exception {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        ExecutorService caller = Executors.newSingleThreadExecutor();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch stopRequested = new CountDownLatch(1);
        CountDownLatch allowCompletion = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        TempoTask task = new AbstractTempoTask() {
            @Override
            public String name() { return "shutdown-test"; }

            @Override
            public void execute() throws Exception {
                started.countDown();
                try {
                    allowCompletion.await();
                } finally {
                    completed.countDown();
                }
            }

            public void requestStop() { stopRequested.countDown(); }
        };
        try {
            Main.scheduleWithGuard(scheduler, task, new Config(), null);
            assertTrue(started.await(5, TimeUnit.SECONDS));
            Future<?> shutdown = caller.submit(() -> {
                try {
                    shutdownExecutor(scheduler);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            assertTrue(stopRequested.await(5, TimeUnit.SECONDS), "running task was not signaled");
            assertThrows(TimeoutException.class, () -> shutdown.get(200, TimeUnit.MILLISECONDS));
            assertFalse(scheduler.isTerminated());
            allowCompletion.countDown();
            shutdown.get(5, TimeUnit.SECONDS);
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            assertTrue(scheduler.isTerminated());
        } finally {
            allowCompletion.countDown();
            scheduler.shutdownNow();
            caller.shutdownNow();
        }
    }

    /** Invokes the expected package-private static shutdown entry point. */
    private static void shutdownExecutor(ScheduledExecutorService scheduler) throws Exception {
        Method method = Main.class.getDeclaredMethod("shutdownExecutor", ScheduledExecutorService.class);
        int modifiers = method.getModifiers();
        assertTrue(Modifier.isStatic(modifiers));
        assertFalse(Modifier.isPublic(modifiers) || Modifier.isProtected(modifiers) || Modifier.isPrivate(modifiers));
        method.invoke(null, scheduler);
    }
}