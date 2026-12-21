package com.sdcote.tempo;

import coyote.commons.Log;


public class HeartbeatJob implements ScheduledJob {
    @Override
    public String name() {
        return "heartbeat";
    }

    @Override
    public void execute() {
        Log.info("Service alive");
    }
}
