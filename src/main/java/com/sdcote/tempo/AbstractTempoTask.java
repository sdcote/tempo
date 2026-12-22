package com.sdcote.tempo;

import coyote.commons.cfg.Config;
import coyote.commons.i13n.StatBoard;
import coyote.commons.i13n.Timer;

import java.util.concurrent.atomic.AtomicBoolean;

/** Base class for tasks that do not need configuration or initialization. */
public abstract class AbstractTempoTask implements TempoTask {
    private final AtomicBoolean stopRequested = new AtomicBoolean();

    /**
     * Executes a task while recording its execution count, duration and exceptions.
     *
     * @param task task to execute
     * @throws Exception if the task fails
     */
    static void executeInstrumented(TempoTask task) throws Exception {
        StatBoard board = Main.getStatBoard();
        String name = task.name();
        synchronized (board) {
            board.increment(name + ".executions");
        }
        var exceptions = board.getGauge(name + ".exceptions");
        Timer timer = board.startTimer(name + ".executionTime");
        try {
            task.execute();
        } catch (Exception e) {
            exceptions.update(1);
            throw e;
        } finally {
            timer.stop();
        }
    }

    /** {@inheritDoc} */
    @Override
    public void requestStop() {
        stopRequested.set(true);
    }

    /**
     * Indicates whether this task has been asked to stop.
     *
     * @return true after a stop request
     */
    protected final boolean isStopRequested() {
        return stopRequested.get();
    }
    /** {@inheritDoc} */
    @Override
    public void configure(Config config) throws Exception {
    }

    /** {@inheritDoc} */
    @Override
    public void initialize() throws Exception {
    }
}