package com.bidvault.model;

public class User {
    private String id;
    private String username;
    private String email;
    private Role role;

    public User(String id, String username, String email, Role role) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.role = role;
    }

    // ── Getters ──────────────────────────────────────────
    public String getId()       { return id; }
    public String getUsername() { return username; }
    public String getEmail()    { return email; }
    public Role   getRole()     { return role; }
}