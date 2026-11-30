package com.example.shoppinglist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

import org.junit.Rule;
import org.junit.Test;

public class ShoppingListSyncApiTest {
    private static final UUID ID = UUID.fromString("a84b3e29-1e62-4f9b-95fa-c657192cb204");
    private static final SyncOperation OPERATION = new SyncOperation(ID, "2", false, null);
    private static final String SNAPSHOT = "{\"version\":\"8\",\"products\":["
            + "{\"id\":\"2\",\"name\":\"Pan\",\"purchased\":true}]}";
    private static final String RESPONSE = "{\"ack\":{\"operation_id\":\"" + ID
            + "\",\"applied_version\":\"6\"},\"snapshot\":" + SNAPSHOT + "}";

    @Rule public final MockWebServer server = new MockWebServer();

    @Test
    public void postsFinalValueAndReadsHistoricalAckWithNewerServerState() throws Exception {
        server.enqueue(json(RESPONSE));
        SyncResponse response = api().sync(OPERATION);
        assertEquals(ID, response.operationId);
        assertEquals(6L, response.appliedVersion);
        assertEquals(8L, response.snapshot.getVersion());
        assertTrue(response.snapshot.getProducts().get(0).purchased);

        RecordedRequest request = takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/api/v1/sync", request.getPath());
        assertEquals("application/json; charset=utf-8", request.getHeader("Content-Type"));
        assertEquals("{\"operation_id\":\"" + ID
                + "\",\"product_id\":\"2\",\"purchased\":false}", request.getBody().readUtf8());
    }

    @Test
    public void rejectsInvalidAckOrSnapshotBeforeReturningEither() {
        ShoppingListApi api = api();
        String[] invalid = {SNAPSHOT, "{}",
                RESPONSE.replace(ID.toString(), ID.toString().toUpperCase(java.util.Locale.ROOT)),
                RESPONSE.replace(ID.toString(), "7a6ec440-646a-4c01-a57a-9d942c9c8c0b"),
                RESPONSE.replace("\"6\"", "\"9\""),
                RESPONSE.replace("\"6\"", "\"0\""),
                RESPONSE.replace("\"6\"", "6"),
                RESPONSE.replace("\"applied_version\":\"6\"", "\"applied_version\":\"6\",\"applied_version\":\"6\""),
                RESPONSE.replace("true", "1"), RESPONSE + "{}"};
        for (String body : invalid) {
            server.enqueue(json(body));
            ShoppingListApiException error = assertThrows(ShoppingListApiException.class, () -> api.sync(OPERATION));
            assertEquals(ShoppingListApiException.Kind.INVALID_RESPONSE, error.getKind());
        }
    }

    @Test
    public void returnsRejectionAndTemporaryHttpCodesWithoutResending() {
        ShoppingListApi api = api();
        for (int code : new int[]{404, 409, 422, 500, 503}) {
            server.enqueue(new MockResponse().setResponseCode(code).setHeader("Retry-After", "0"));
            ShoppingListApiException error = assertThrows(ShoppingListApiException.class, () -> api.sync(OPERATION));
            assertEquals(ShoppingListApiException.Kind.HTTP, error.getKind());
            assertEquals(Integer.valueOf(code), error.getHttpStatus());
        }
        assertEquals(5, server.getRequestCount());
    }

    @Test
    public void explicitRetryAfterLostResponseUsesIdenticalUuidAndValue() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(RESPONSE));
        ShoppingListApi api = api();
        ShoppingListApiException error = assertThrows(ShoppingListApiException.class, () -> api.sync(OPERATION));
        assertEquals(ShoppingListApiException.Kind.NETWORK, error.getKind());
        assertEquals(1, server.getRequestCount());
        assertEquals(ID, api.sync(OPERATION).operationId);
        assertEquals(takeRequest().getBody().readUtf8(), takeRequest().getBody().readUtf8());
    }

    private ShoppingListApi api() {
        return new ShoppingListApi(server.url("/").toString());
    }

    private RecordedRequest takeRequest() throws InterruptedException {
        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(request);
        return request;
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }
}
