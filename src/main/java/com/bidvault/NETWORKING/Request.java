package com.bidvault.networking;

import java.io.Serial;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

public class Request implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final RequestType type;

    private final Map<String, Object> params;

    private String userId;

    public Request(RequestType type) {
        this.type   = type;
        this.params = new HashMap<>();
    }

    public void addParam(String key, Object value) {
        params.put(key, value);
    }

    public Object getParam(String key) {
        return params.get(key);
    }

    public RequestType getType() { return type; }

    public Map<String, Object> getParams() { return params; }

    public String getUserId() { return userId; }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    @Override
    public String toString() {
        return "Request{type=" + type + ", userId='" + userId + "', params=" + params + '}';
    }
}
