package com.sdcote.tempo.task;

import com.sdcote.tempo.TempoTask;
import coyote.commons.cfg.Config;
import coyote.commons.rtw.ConfigTag;
import coyote.commons.rtw.TransformEngine;
import coyote.commons.rtw.TransformEngineFactory;

import java.util.Objects;
import java.util.UUID;

/** A scheduled read-transform-write pipeline using the Commons RTW engine. */
public class RtwTask implements TempoTask {
    private final String taskName = "rtw-" + UUID.randomUUID();
    private Config configuration;
    private String outerName;
    private TransformEngine engine;

    /** {@inheritDoc} */
    @Override
    public String name() {
        return taskName;
    }

    /** {@inheritDoc} */
    @Override
    public void configure(Config config) {
        Objects.requireNonNull(config, "config");
        outerName = config.getString(ConfigTag.NAME);
        if (config.containsIgnoreCase(ConfigTag.CONFIGURATION)) {
            configuration = config.getSection(ConfigTag.CONFIGURATION);
            if (configuration == null) {
                throw new IllegalArgumentException("RTW configuration must be an object");
            }
        } else {
            configuration = config;
        }
    }

    /** {@inheritDoc} */
    @Override
    public void initialize() throws Exception {
        if (configuration == null) {
            throw new IllegalStateException("RTW task has not been configured");
        }
        engine = createEngine();
    }

    /** {@inheritDoc} */
    @Override
    public void execute() throws Exception {
        if (configuration == null) {
            throw new IllegalStateException("RTW task has not been configured");
        }
        if (engine == null) {
            engine = createEngine();
        }
        TransformEngine current = engine;
        engine = null;
        try (current) {
            current.run();
        }
    }

    /**
     * Builds and initializes a new engine for one execution.
     *
     * @return the initialized engine
     * @throws Exception if initialization or cleanup fails
     */
    private TransformEngine createEngine() throws Exception {
        TransformEngine result = TransformEngineFactory.getInstance(configuration);
        try {
            if ((result.getName() == null || result.getName().isBlank())
                    && outerName != null && !outerName.isBlank()) {
                result.setName(outerName);
            }
            result.contextInit();
            return result;
        } catch (RuntimeException | Error failure) {
            try {
                result.close();
            } catch (Exception closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }
}