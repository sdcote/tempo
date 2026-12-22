package com.sdcote.tempo;

import coyote.commons.cfg.Config;
import coyote.commons.i13n.StatBoard;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskInstrumentationTest {
    /** Verifies repeated executions of a base task are counted and timed. */
    @Test
    void recordsSuccessfulExecutions() throws Exception {
        StatBoard board = Main.getStatBoard();
        TempoTask task = new AbstractTempoTask() {
            @Override
            public String name() { return "instrumentation.success"; }

            @Override
            public void execute() { }
        };

        AbstractTempoTask.executeInstrumented(task);
        AbstractTempoTask.executeInstrumented(task);

        assertEquals(2, board.getCounter("instrumentation.success.executions").getValue());
        assertEquals(0, board.getTimerMaster("instrumentation.success.executionTime").getCurrentActive());
    }

    /** Verifies direct task implementations propagate exceptions and record failures. */
    @Test
    void recordsExceptionsFromDirectTasks() {
        StatBoard board = Main.getStatBoard();
        Exception failure = new Exception("failure");
        TempoTask task = new TempoTask() {
            @Override
            public String name() { return "instrumentation.failure"; }

            @Override
            public void configure(Config config) { }

            @Override
            public void initialize() { }

            @Override
            public void execute() throws Exception { throw failure; }
        };

        assertSame(failure, assertThrows(Exception.class, () -> AbstractTempoTask.executeInstrumented(task)));
        assertEquals(1, board.getCounter("instrumentation.failure.executions").getValue());
        assertEquals(1, board.getGauge("instrumentation.failure.exceptions").getTotal());
        assertEquals(0, board.getTimerMaster("instrumentation.failure.executionTime").getCurrentActive());
    }
}