package com.sdcote.tempo.responders;

import com.sdcote.tempo.Main;
import coyote.commons.dataframe.DataFrame;
import coyote.commons.dataframe.marshal.JSONMarshaler;
import coyote.commons.i13n.AppEvent;
import coyote.commons.i13n.ArmMaster;
import coyote.commons.i13n.Counter;
import coyote.commons.i13n.Gauge;
import coyote.commons.i13n.StatBoard;
import coyote.commons.i13n.State;
import coyote.commons.i13n.TimingMaster;
import coyote.commons.network.http.Response;
import coyote.commons.network.http.Status;

import java.util.Iterator;

/** Produces a JSON snapshot of the shared statistics board. */
public class StatisticsResponder {
    /** Returns the current statistics as a JSON response. */
    public Response respond() {
        StatBoard board = Main.getStatBoard();
        DataFrame result = new DataFrame();
        synchronized (board) {
            result.put("id", board.getId());
            result.put("startedTime", board.getStartedTime());
            result.put("uptime", board.getUptimeString());
            result.put("maxHeapBytes", board.getMaxHeapSize());
            result.put("currentHeapBytes", board.getCurrentHeapSize());
            result.put("freeMemoryBytes", board.getFreeMemory());
            result.put("availableMemoryBytes", board.getAvailableMemory());
            result.put("freeHeapBytes", board.getFreeHeapSize());

            DataFrame counters = new DataFrame();
            Iterator<Counter> counterIterator = board.getCounterIterator();
            while (counterIterator.hasNext()) {
                Counter counter = counterIterator.next();
                counters.put(counter.getName(), counter.getValue());
            }
            result.put("counters", counters);

            DataFrame gauges = new DataFrame();
            Iterator<Gauge> gaugeIterator = board.getGaugeIterator();
            while (gaugeIterator.hasNext()) {
                Gauge gauge = gaugeIterator.next();
                DataFrame value = new DataFrame();
                value.put("total", gauge.getTotal());
                float rate = gauge.getValuePerSecond();
                value.put("valuePerSecond", Float.isFinite(rate) ? rate : 0.0f);
                value.put("averagePerSecond", gauge.getAvgValuePerSecond());
                value.put("minimumPerSecond", gauge.getMinValuePerSecond());
                value.put("maximumPerSecond", gauge.getMaxValuePerSecond());
                value.put("lastPerSecond", gauge.getLastValuePerSecond());
                value.put("minuteTotal", gauge.getMinuteTotal());
                value.put("elapsedSeconds", gauge.getElapsedSeconds());
                gauges.put(gauge.getName(), value);
            }
            result.put("gauges", gauges);

            DataFrame timers = new DataFrame();
            Iterator<TimingMaster> timerIterator = board.getTimerIterator();
            while (timerIterator.hasNext()) {
                TimingMaster timer = timerIterator.next();
                timers.put(timer.getName(), timer.toFrame());
            }
            result.put("timers", timers);

            DataFrame states = new DataFrame();
            Iterator<State> stateIterator = board.getStateIterator();
            while (stateIterator.hasNext()) {
                State state = stateIterator.next();
                states.put(state.getName(), state.getStringValue());
            }
            result.put("states", states);

            DataFrame arms = new DataFrame();
            Iterator<ArmMaster> armIterator = board.getArmIterator();
            while (armIterator.hasNext()) {
                DataFrame arm = armIterator.next().toFrame();
                arms.put(arm.getAsString("Name"), arm);
            }
            result.put("arm", arms);
            DataFrame versions = new DataFrame();
            board.getVersions().forEach(versions::put);
            result.put("versions", versions);
            DataFrame events = new DataFrame();
            for (AppEvent event : board.getEvents()) {
                DataFrame value = new DataFrame();
                value.put("time", event.getTime());
                value.put("message", event.getMessage());
                value.put("severity", event.getSeverity());
                value.put("category", event.getClassification());
                value.put("application", event.get_appId());
                value.put("system", event.get_sysId());
                value.put("component", event.get_cmpId());
                value.put("majorCode", event.getMajorCode());
                value.put("minorCode", event.getMinorCode());
                value.put("clearedTime", event.getTimeCleared());
                value.put("reasonCleared", event.getReasonCleared());
                events.put(Long.toString(event.getSequence()), value);
            }
            result.put("events", events);
        }
        return Response.createFixedLengthResponse(Status.OK, "application/json", JSONMarshaler.toFormattedString(result));
    }
}