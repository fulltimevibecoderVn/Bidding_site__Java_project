package com.bidvault.networking;

import java.io.Serial;
import java.io.Serializable;

public class Response implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final boolean success;

    private final String message;

    private Object data;

    private final int statusCode;

    public Response(boolean success, String message, int statusCode) {
        this.success    = success;
        this.message    = message;
        this.statusCode = statusCode;
    }

    public Response(boolean success, String message) {

        this(success, message, success ? 200 : 400);
    }

    public static Response ok(String message, Object data) {
        Response response = new Response(true, message, 200);
        response.setData(data);
        return response;
    }

    public static Response ok(String message) {
        return new Response(true, message, 200);
    }

    public static Response error(String message, int statusCode) {
        return new Response(false, message, statusCode);
    }

    public static Response error(String message) {
        return new Response(false, message, 400);
    }

    public boolean isSuccess() { return success; }

    public String getMessage() { return message; }

    public Object getData() { return data; }

    public void setData(Object data) { this.data = data; }

    public int getStatusCode() { return statusCode; }

    @Override
    public String toString() {
        return "Response{success=" + success + ", statusCode=" + statusCode
                + ", message='" + message + "'}";
    }
}
