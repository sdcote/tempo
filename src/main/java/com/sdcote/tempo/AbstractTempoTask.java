package com.sdcote.tempo;

import coyote.commons.cfg.Config;

/** Base class for tasks that do not need configuration or initialization. */
public abstract class AbstractTempoTask implements TempoTask {
    /** {@inheritDoc} */
    @Override
    public void configure(Config config) throws Exception {
    }

    /** {@inheritDoc} */
    @Override
    public void initialize() throws Exception {
    }
}