package com.campusconnect.websocket;

import jakarta.servlet.http.HttpSession;
import jakarta.websocket.HandshakeResponse;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.ServerEndpointConfig;
import java.util.List;

/**
 * Runs during the WebSocket handshake: copies the logged-in user from the HttpSession
 * so the endpoint knows who connected. Also rejects cross-site handshakes (Origin check).
 */
public class HttpSessionConfigurator extends ServerEndpointConfig.Configurator {

    @Override
    public void modifyHandshake(ServerEndpointConfig config, HandshakeRequest request, HandshakeResponse response) {
        config.getUserProperties().remove("user");
        if (!sameOrigin(request)) {
            return;
        }
        Object httpSession = request.getHttpSession();
        if (httpSession instanceof HttpSession session) {
            Object user = session.getAttribute("user");
            if (user != null) {
                config.getUserProperties().put("user", user);
            }
        }
    }

    private boolean sameOrigin(HandshakeRequest request) {
        List<String> origins = request.getHeaders().get("Origin");
        List<String> hosts = request.getHeaders().get("Host");
        if (origins == null || origins.isEmpty()) {
            return true; // not a browser request
        }
        if (hosts == null || hosts.isEmpty()) {
            return false;
        }
        return origins.get(0).endsWith("//" + hosts.get(0));
    }
}
