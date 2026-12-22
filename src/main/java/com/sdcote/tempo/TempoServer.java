package com.sdcote.tempo;

import com.sdcote.tempo.responders.StatisticsResponder;
import coyote.commons.cfg.Config;
import coyote.commons.network.http.HTTPD;
import coyote.commons.network.http.HTTPSession;
import coyote.commons.network.http.Response;
import coyote.commons.network.http.Status;

/**
 * HTTP server exposing a variety of endpoints to monitor and manage the service.
 */
class TempoServer extends HTTPD {
    private static final String CONFIG_SECTION = "statusServer";
    private static final String PORT = "port";
    private static final String STATISTICS_PATH = "statisticsPath";
    private static final String DEFAULT_STATISTICS_PATH = "/statistics";
    private static final int DEFAULT_PORT = 55290;
    private final String statisticsPath;

    /** Creates a server using the global Tempo configuration. */
    TempoServer() {
        this(configuredPort(), configuredStatisticsPath());
    }

    /**
     * Creates a server on the given port.
     *
     * @param port the listening port
     */
    TempoServer(int port) {
        this(port, DEFAULT_STATISTICS_PATH);
    }

    /** Creates a server with a port and an exact statistics endpoint path. */
    private TempoServer(int port, String path) {
        super(port);
        statisticsPath = path;
        setDefaultAllow(true);
    }

    /**
     * Reads the configured port, falling back to the standard service port.
     *
     * @return the configured listening port
     */
    private static int configuredPort() {
        Config config = Tempo.getConfig().getSection(CONFIG_SECTION);
        return config == null || config.getString(PORT) == null ? DEFAULT_PORT : config.getInt(PORT);
    }

    /** Returns the configured statistics path, rejecting invalid or conflicting paths. */
    private static String configuredStatisticsPath() {
        Config config = Tempo.getConfig().getSection(CONFIG_SECTION);
        String path = config == null ? null : config.getString(STATISTICS_PATH);
        if (path == null) return DEFAULT_STATISTICS_PATH;
        if (!path.startsWith("/") || path.contains("?") || path.contains("#") || path.isBlank() || "/status".equals(path)) {
            throw new IllegalArgumentException("Invalid statusServer.statisticsPath: " + path);
        }
        return path;
    }

    /** {@inheritDoc} */
    @Override
    public Response serve(HTTPSession session) {
        if ("/status".equals(session.getUri())) {
            return Response.createFixedLengthResponse(Status.OK, "application/json", "{\"status\":\"healthy\"}");
        }
        if (statisticsPath.equals(session.getUri())) {
            return new StatisticsResponder().respond();
        }
        return Response.createFixedLengthResponse(Status.NOT_FOUND, "text/plain", "Not Found");
    }

}