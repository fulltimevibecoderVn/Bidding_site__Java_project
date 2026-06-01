package com.bidvault.networking;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

public class Message implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final MessageType type;

    private final Object payload;

    private final String senderId;

    private final LocalDateTime timestamp;

    public Message(MessageType type, Object payload, String senderId) {
        this.type      = type;
        this.payload   = payload;
        this.senderId  = senderId;
        this.timestamp = LocalDateTime.now();
    }

    public Message(MessageType type, Object payload) {
        this(type, payload, null);
    }

    public MessageType getType() { return type; }

    public Object getPayload() { return payload; }

    public String getSenderId() { return senderId; }

    public LocalDateTime getTimestamp() { return timestamp; }

    @Override
    public String toString() {
        return "Message{type=" + type + ", senderId='" + senderId
                + "', timestamp=" + timestamp + '}';
    }
}
