package com.chat.server;

import javax.websocket.*;
import javax.websocket.server.ServerEndpoint;
import com.chat.queue.QueueManager;
import com.chat.model.ChatMessage;
import java.net.InetAddress;

@ServerEndpoint("/chat")
public class ChatWebSocketHandler {

    private static QueueManager queueManager;
    private static String serverId;
    private static final String RABBITMQ_HOST = "98.94.145.211";

    static {
        try {
            serverId = InetAddress.getLocalHost().getHostName();
            System.out.println("Server ID: " + serverId);

            queueManager = QueueManager.getInstance(RABBITMQ_HOST);
            System.out.println("QueueManager initialized successfully");

        } catch (Exception e) {
            System.err.println("Failed to initialize QueueManager!");
            e.printStackTrace();
        }
    }

    @OnOpen
    public void onOpen(Session session) {
        System.out.println("WebSocket opened: " + session.getId());
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        try {
            String[] parts = message.split("\\|", 4);

            if (parts.length < 4) {
                System.err.println("Invalid message format: " + message);
                return;
            }

            String roomId = parts[0];
            String userId = parts[1];
            String username = parts[2];
            String messageText = parts[3];

            String clientIp = "unknown";
            try {
                Object ipObj = session.getUserProperties().get("clientIp");
                if (ipObj != null) {
                    clientIp = ipObj.toString();
                }
            } catch (Exception e) {
            }

            ChatMessage chatMessage = new ChatMessage(
                    roomId,
                    userId,
                    username,
                    messageText,
                    "TEXT",
                    serverId,
                    clientIp
            );

            queueManager.publishMessage(chatMessage);

        } catch (Exception e) {
            System.err.println("Error processing message: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @OnClose
    public void onClose(Session session, CloseReason reason) {
        System.out.println("WebSocket closed: " + session.getId() +
                ", Reason: " + reason.getReasonPhrase());
    }

    @OnError
    public void onError(Session session, Throwable throwable) {
        System.err.println("WebSocket error for session: " + session.getId());
        throwable.printStackTrace();
    }
}