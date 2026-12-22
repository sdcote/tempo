package com.sdcote.tempo.task;

import coyote.commons.cfg.Config;
import coyote.commons.dataframe.DataFrame;
import coyote.commons.rtw.RTWConfigurationException;
import coyote.commons.rtw.context.TransactionContext;
import coyote.commons.rtw.context.TransformContext;
import coyote.commons.rtw.reader.AbstractFrameReader;
import coyote.commons.rtw.transform.AbstractFrameTransform;
import coyote.commons.rtw.writer.AbstractFrameWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class RtwTaskTest {
    private static final String VALUE = "value";
    private static final Map<String, List<String>> OUTPUT = new HashMap<>();
    private static int readersCreated;
    private static String engineName;

    /** Clears observations between independent pipeline runs. */
    @BeforeEach
    void reset() {
        OUTPUT.clear();
        readersCreated = 0;
        engineName = null;
    }

    /** Tests direct configuration, transformations, both writers and fresh readers on repeated runs. */
    @Test
    void executesDirectConfigurationRepeatedly() throws Exception {
        RtwTask task = new RtwTask();
        task.configure(new Config(pipeline()));
        task.initialize();
        assertEquals(1, readersCreated);
        assertTrue(OUTPUT.isEmpty());

        task.execute();
        assertEquals(1, readersCreated);
        assertEquals(List.of("ALPHA!", "BETA!"), OUTPUT.get("first"));
        assertEquals(List.of("ALPHA!", "BETA!"), OUTPUT.get("second"));

        task.execute();
        assertEquals(2, readersCreated);
        assertEquals(List.of("ALPHA!", "BETA!", "ALPHA!", "BETA!"), OUTPUT.get("first"));
        assertEquals(OUTPUT.get("first"), OUTPUT.get("second"));
    }

    /** Tests case-insensitive nested configuration and execution without explicit initialization. */
    @Test
    void executesNestedConfiguration() throws Exception {
        RtwTask task = new RtwTask();
        task.configure(new Config("{\"name\":\"outer-name\",\"cOnFiGuRaTiOn\":" + pipeline() + "}"));
        task.execute();
        assertEquals("outer-name", engineName);
        assertEquals(1, readersCreated);
        assertEquals(List.of("ALPHA!", "BETA!"), OUTPUT.get("first"));
        assertEquals(OUTPUT.get("first"), OUTPUT.get("second"));
    }

    /** Verifies that names are stable and distinguish separate instances. */
    @Test
    void namesAreStableAndDistinct() {
        RtwTask first = new RtwTask();
        RtwTask second = new RtwTask();
        assertNotNull(first.name());
        assertFalse(first.name().isBlank());
        assertEquals(first.name(), first.name());
        assertNotEquals(first.name(), second.name());
    }

    /** Rejects absent configuration and malformed nested sections. */
    @Test
    void rejectsInvalidLifecycleAndConfiguration() throws Exception {
        RtwTask task = new RtwTask();
        assertThrows(NullPointerException.class, () -> task.configure(null));
        assertThrows(IllegalStateException.class, task::initialize);
        assertThrows(IllegalStateException.class, task::execute);
        assertThrows(IllegalArgumentException.class,
                () -> task.configure(new Config("{\"configuration\":\"invalid\"}")));
    }

    /** Propagates factory errors instead of executing a malformed pipeline. */
    @Test
    void rejectsInvalidReaderConfiguration() throws Exception {
        RtwTask task = new RtwTask();
        task.configure(new Config("{\"reader\":{\"source\":\"unused\"}}"));
        assertThrows(RTWConfigurationException.class, task::initialize);
        assertThrows(RTWConfigurationException.class, task::execute);
        assertTrue(OUTPUT.isEmpty());
    }

    /** Builds a real RTW configuration using loadable test component names. */
    private static String pipeline() {
        return "{\"reader\":{\"class\":\"" + TestReader.class.getName() + "\"},"
                + "\"transform\":[{\"class\":\"" + TestTransform.class.getName() + "\"}],"
                + "\"writer\":[{\"class\":\"" + TestWriter.class.getName() + "\",\"target\":\"first\"},"
                + "{\"class\":\"" + TestWriter.class.getName() + "\",\"target\":\"second\"}]}";
    }

    /** Reader with per-instance state to detect attempts to reuse a completed engine. */
    public static class TestReader extends AbstractFrameReader {
        private int index;

        /** Records construction by the RTW factory. */
        public TestReader() {
            readersCreated++;
        }

        /** Records the engine name supplied to the reader. */
        @Override
        public void open(TransformContext context) {
            super.open(context);
            engineName = context.getEngine().getName();
        }

        /** Returns the next input frame. */
        @Override
        public DataFrame read(TransactionContext context) {
            DataFrame frame = new DataFrame();
            frame.put(VALUE, index++ == 0 ? "alpha" : "beta");
            return frame;
        }

        /** Indicates when both input frames have been read. */
        @Override
        public boolean eof() {
            return index >= 2;
        }
    }

    /** Changes each input value before it reaches the writers. */
    public static class TestTransform extends AbstractFrameTransform {
        /** Creates a transformer for the RTW factory. */
        public TestTransform() { }

        /** Uppercases and enriches the input value. */
        @Override
        public DataFrame process(DataFrame frame) {
            frame.put(VALUE, frame.getAsString(VALUE).toUpperCase(Locale.ROOT) + "!");
            return frame;
        }
    }

    /** Collects transformed values separately for each configured destination. */
    public static class TestWriter extends AbstractFrameWriter {
        /** Creates a writer for the RTW factory. */
        public TestWriter() { }

        /** Records the value delivered to this writer. */
        @Override
        public void write(DataFrame frame) {
            OUTPUT.computeIfAbsent(getTarget(), ignored -> new ArrayList<>()).add(frame.getAsString(VALUE));
        }
    }
}