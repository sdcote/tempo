package com.sdcote.tempo;

public interface ScheduledJob {
    String name();

    void execute() throws Exception;
}
