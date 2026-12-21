package com.sdcote.tempo;

import coyote.commons.Log;
import coyote.commons.network.http.HTTPD;
import coyote.commons.network.http.HTTPSession;
import coyote.commons.network.http.Response;
import coyote.commons.network.http.Status;

import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class Main {
    private static final int HTTP_PORT = 55290;

    public static void main(String[] args) throws IOException {
        Log.info("Starting Tempo service...");

        StatusServer server = new StatusServer(HTTP_PORT);
        try {
            server.start();
        } catch (IOException e) {
            server.stop();
            throw e;
        }
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);

        scheduleWithGuard(scheduler, new HeartbeatJob(), 0, 30, TimeUnit.SECONDS);
        scheduleWithGuard(scheduler, new SyncJob(), 5, 60, TimeUnit.SECONDS);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Log.info("Shutdown signal received. Stopping scheduler...");
            server.stop();
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(25, TimeUnit.SECONDS)) {
                    System.err.println("Forced shutdown after timeout.");
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
            Log.info("Tempo service stopped cleanly.");
        }));
    }

    private static void scheduleWithGuard(
            ScheduledExecutorService scheduler,
            ScheduledJob job,
            long initialDelay,
            long delay,
            TimeUnit unit) {
        AtomicBoolean running = new AtomicBoolean(false);
        scheduler.scheduleWithFixedDelay(() -> {
            if (!running.compareAndSet(false, true)) {
                Log.info("[" + job.name() + "] Skipped overlapping execution.");
                return;
            }
            try {
                job.execute();
            } catch (Throwable t) {
                System.err.println("[" + job.name() + "] Job failed: " + t.getMessage());
                t.printStackTrace(System.err);
            } finally {
                running.set(false);
            }
        }, initialDelay, delay, unit);
    }

    static class StatusServer extends HTTPD {
        StatusServer(int port) {
            super(port);
            setDefaultAllow(true);
        }

        @Override
        public Response serve(HTTPSession session) {
            if ("/status".equals(session.getUri())) {
                return Response.createFixedLengthResponse(Status.OK, "application/json", "{\"status\":\"healthy\"}");
            }
            return Response.createFixedLengthResponse(Status.NOT_FOUND, "text/plain", "Not Found");
        }
    }
}
