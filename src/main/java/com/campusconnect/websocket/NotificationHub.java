package com.campusconnect.websocket;

import com.campusconnect.model.SessionUser;
import com.campusconnect.util.Json;
import jakarta.websocket.Session;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Keeps track of connected WebSocket clients and pushes live notifications to them. */
public final class NotificationHub {

    private static final Logger LOG = Logger.getLogger(NotificationHub.class.getName());
    private static final Map<Session, SessionUser> CLIENTS = new ConcurrentHashMap<>();

    private NotificationHub() {
    }

    static void register(Session session, SessionUser user) {
        CLIENTS.put(session, user);
    }

    static void unregister(Session session) {
        CLIENTS.remove(session);
    }

    public static int connectedCount() {
        return CLIENTS.size();
    }

    /** Sends to every connected user. */
    public static void broadcast(Object payload) {
        String json = Json.toJson(payload);
        CLIENTS.keySet().forEach(s -> send(s, json));
    }

    /** Sends to every connected user with the given role ("student", "teacher", "admin"). */
    public static void toRole(String role, Object payload) {
        String json = Json.toJson(payload);
        CLIENTS.forEach((s, u) -> {
            if (u.role().equals(role)) {
                send(s, json);
            }
        });
    }

    /** Sends to all browser tabs of one user. */
    public static void toUser(int userId, Object payload) {
        String json = Json.toJson(payload);
        CLIENTS.forEach((s, u) -> {
            if (u.id() == userId) {
                send(s, json);
            }
        });
    }

    static void send(Session session, String json) {
        synchronized (session) { // one message at a time per connection
            try {
                if (session.isOpen()) {
                    session.getBasicRemote().sendText(json);
                }
            } catch (IOException | IllegalStateException e) {
                LOG.log(Level.FINE, "Dropping WebSocket client", e);
                CLIENTS.remove(session);
            }
        }
    }
}
