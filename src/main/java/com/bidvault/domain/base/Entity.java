package com.bidvault.domain.base;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.UUID;

public abstract class Entity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    protected String id;

    protected LocalDateTime createdAt;

    protected LocalDateTime updatedAt;

    public Entity(String id) {
        this.id        = (id != null && !id.isBlank()) ? id : UUID.randomUUID().toString();
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Entity() {
        this(UUID.randomUUID().toString());
    }

    public abstract void printInfo();

    public String getId() { return id; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }

    protected void markUpdated() {
        this.updatedAt = LocalDateTime.now();
    }

    @Override
    public String toString() {
        return "Entity{id='" + id + "', createdAt=" + createdAt + '}';
    }
}
