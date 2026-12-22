package com.sdcote.tempo;

import coyote.commons.cfg.Config;

/** A task configured and initialized once before it is executed. */
public interface TempoTask extends ScheduledJob {
    /**
     * Configures this task before initialization.
     *
     * @param config task-specific configuration
     * @throws Exception if configuration fails
     */
    void configure(Config config) throws Exception;

    /**
     * Prepares this task for execution after configuration.
     *
     * @throws Exception if initialization fails
     */
    void initialize() throws Exception;

    /**
     * Requests cooperative termination of an ongoing execution. Implementations
     * should return promptly and arrange for execute to finish safely.
     */
    default void requestStop() {
    }
}