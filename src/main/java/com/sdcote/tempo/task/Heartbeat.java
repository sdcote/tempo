package com.sdcote.tempo.task;

import com.sdcote.tempo.AbstractTempoTask;
import coyote.commons.log.Log;


public class Heartbeat extends AbstractTempoTask {
    @Override
    public String name() {
        return "heartbeat";
    }

    @Override
    public void execute() {
        Log.info("Heartbeat");
    }
}
