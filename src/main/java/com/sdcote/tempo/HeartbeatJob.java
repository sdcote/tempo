package com.sdcote.tempo;

import coyote.commons.log.Log;


public class HeartbeatJob extends AbstractTempoTask {
    @Override
    public String name() {
        return "heartbeat";
    }

    @Override
    public void execute() {
        Log.info("Heartbeat");
    }
}
