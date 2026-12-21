package com.sdcote.tempo;

import coyote.commons.Log;

public class SyncJob implements ScheduledJob {
    @Override
    public String name() {
        return "data-sync";
    }

    @Override
    public void execute() throws Exception {
        Log.info("Starting synchronization...");
        // Place synchronization logic here
        Thread.sleep(1000);
        Log.info("Synchronization complete");
    }
}
