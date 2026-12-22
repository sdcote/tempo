package com.sdcote.tempo;

import coyote.commons.cfg.Config;
import coyote.commons.network.http.HTTPD;
import coyote.commons.network.http.HTTPSession;
import coyote.commons.network.http.Response;
import coyote.commons.network.http.Status;

/**
 * HTTP server exposing the a variety of endpoints to monitor and manage the service.
 */
class TempoServer extends HTTPD {
    private static final String CONFIG_SECTION = "statusServer";
    private static final String PORT = "port";
    private static final int DEFAULT_PORT = 55290;

    /** Creates a server using the global Tempo configuration. */
    TempoServer() {
        this(configuredPort());
    }

    /**
     * Creates a server on the given port.
     *
     * @param port the listening port
     */
    TempoServer(int port) {
        super(port);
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

    /** {@inheritDoc} */
    @Override
    public Response serve(HTTPSession session) {
        if ("/status".equals(session.getUri())) {
            return Response.createFixedLengthResponse(Status.OK, "application/json", "{\"status\":\"healthy\"}");
        }
        return Response.createFixedLengthResponse(Status.NOT_FOUND, "text/plain", "Not Found");
    }

}