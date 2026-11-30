package com.example.shoppinglist;

import java.io.IOException;

/** A failed API call. HTTP responses retain their status independently of any error body. */
public final class ShoppingListApiException extends IOException {

    public enum Kind {
        HTTP,
        TIMEOUT,
        NETWORK,
        INVALID_RESPONSE
    }

    private final Kind kind;
    private final Integer httpStatus;

    private ShoppingListApiException(Kind kind, String message, Integer httpStatus, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.httpStatus = httpStatus;
    }

    public Kind getKind() {
        return kind;
    }

    /** Returns the status for HTTP failures, or null for other failures. */
    public Integer getHttpStatus() {
        return httpStatus;
    }

    static ShoppingListApiException http(int status) {
        return new ShoppingListApiException(Kind.HTTP, "Unexpected HTTP status " + status, status, null);
    }

    static ShoppingListApiException transport(Kind kind, IOException cause) {
        return new ShoppingListApiException(kind, "Could not complete the server request", null, cause);
    }

    static ShoppingListApiException invalidResponse(Throwable cause) {
        return new ShoppingListApiException(
                Kind.INVALID_RESPONSE, "Invalid shopping list snapshot", null, cause);
    }
}
