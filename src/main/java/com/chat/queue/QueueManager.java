package com.chat.queue;

import com.rabbitmq.client.*;
import com.google.gson.Gson;
import com.chat.model.ChatMessage;
import java.util.concurrent.*;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class QueueManager {
    private static QueueManager instance;
    private Connection connection;
    private BlockingQueue<Channel> channelPool;
    private static final int POOL_SIZE = 50;
    private static final String EXCHANGE_NAME = "chat.exchange";
    private Gson gson = new Gson();

    private QueueManager(String rabbitMQHost) throws Exception {
        System.out.println("Initializing QueueManager with host: " + rabbitMQHost);

        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(rabbitMQHost);
        factory.setUsername("admin");
        factory.setPassword("admin123");
        factory.setAutomaticRecoveryEnabled(true);
        factory.setNetworkRecoveryInterval(5000);
        factory.setConnectionTimeout(10000);

        connection = factory.newConnection();
        channelPool = new ArrayBlockingQueue<>(POOL_SIZE);

        for (int i = 0; i < POOL_SIZE; i++) {
            Channel channel = connection.createChannel();
            channelPool.offer(channel);
        }

        System.out.println("Channel pool created with " + POOL_SIZE + " channels");
        setupQueues();
        System.out.println("QueueManager initialization complete!");
    }

    public static synchronized QueueManager getInstance(String host) throws Exception {
        if (instance == null) {
            instance = new QueueManager(host);
        }
        return instance;
    }

    private void setupQueues() throws Exception {
        Channel setupChannel = connection.createChannel();
        setupChannel.exchangeDeclare(EXCHANGE_NAME, "topic", true);
        System.out.println("Exchange declared: " + EXCHANGE_NAME);

        for (int i = 1; i <= 20; i++) {
            String queueName = "room." + i;
            Map<String, Object> args = new HashMap<>();
            args.put("x-max-length", 100000);
            args.put("x-message-ttl", 3600000);

            setupChannel.queueDeclare(queueName, true, false, false, args);
            setupChannel.queueBind(queueName, EXCHANGE_NAME, "room." + i);
            System.out.println("Queue created and bound: " + queueName);
        }
        setupChannel.close();
    }

    public void publishMessage(ChatMessage message) throws Exception {
        Channel channel = null;
        try {
            channel = channelPool.poll(5, TimeUnit.SECONDS);
            if (channel == null) {
                throw new RuntimeException("No channel available from pool");
            }

            String routingKey = "room." + message.getRoomId();
            String messageJson = gson.toJson(message);

            channel.basicPublish(
                    EXCHANGE_NAME,
                    routingKey,
                    MessageProperties.PERSISTENT_TEXT_PLAIN,
                    messageJson.getBytes("UTF-8")
            );
        } finally {
            if (channel != null) {
                channelPool.offer(channel);
            }
        }
    }

    public void close() {
        System.out.println("Closing QueueManager...");
        try {
            while (!channelPool.isEmpty()) {
                Channel channel = channelPool.poll();
                if (channel != null && channel.isOpen()) {
                    channel.close();
                }
            }
            if (connection != null && connection.isOpen()) {
                connection.close();
            }
            System.out.println("QueueManager closed successfully");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}