package com.campusconnect.websocket;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.Json;
import jakarta.websocket.CloseReason;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpoint;
import java.io.IOException;

/** WebSocket endpoint: ws://host/ws/notifications  (only for logged-in users). */
@ServerEndpoint(value = "/ws/notifications", configurator = HttpSessionConfigurator.class)
public class NotificationEndpoint {

    @OnOpen
    public void onOpen(Session session, EndpointConfig config) throws IOException {
        Object user = config.getUserProperties().get("user");
        if (!(user instanceof SessionUser su)) {
            session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "Login required"));
            return;
        }
        NotificationHub.register(session, su);
        NotificationHub.send(session, Json.toJson(Json.obj("type", "connected", "message", "Live notifications connected")));
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        if ("ping".equals(message)) {
            NotificationHub.send(session, Json.toJson(Json.obj("type", "pong")));
        }
    }

    @OnClose
    public void onClose(Session session) {
        NotificationHub.unregister(session);
    }

    @OnError
    public void onError(Session session, Throwable error) {
        NotificationHub.unregister(session);
    }
}
