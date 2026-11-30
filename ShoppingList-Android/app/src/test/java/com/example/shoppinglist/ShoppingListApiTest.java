package com.example.shoppinglist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import okio.Buffer;

import org.junit.Rule;
import org.junit.Test;

public class ShoppingListApiTest {
    private static final String EMPTY_SNAPSHOT = "{\"version\":\"1\",\"products\":[]}";
    private static final String SNAPSHOT = "{\"version\":\"9223372036854775807\",\"products\":["
            + "{\"id\":\"2\",\"name\":\"Manzanas\",\"purchased\":false},"
            + "{\"id\":\"10\",\"name\":\"Pan\",\"purchased\":true},"
            + "{\"id\":\"9223372036854775807\",\"name\":\"Café\",\"purchased\":false}]}";

    @Rule
    public final MockWebServer server = new MockWebServer();

    @Test
    public void getReadsCompleteSnapshotInServerOrderWithoutLosingPrecision() throws Exception {
        server.enqueue(jsonResponse(SNAPSHOT));

        ShoppingListSnapshot snapshot = api().getProducts();

        assertEquals(Long.MAX_VALUE, snapshot.getVersion());
        assertEquals(3, snapshot.getProducts().size());
        assertEquals("2", snapshot.getProducts().get(0).id);
        assertFalse(snapshot.getProducts().get(0).purchased);
        assertEquals("10", snapshot.getProducts().get(1).id);
        assertTrue(snapshot.getProducts().get(1).purchased);
        assertEquals("9223372036854775807", snapshot.getProducts().get(2).id);
        assertEquals("Café", snapshot.getProducts().get(2).name);
        assertThrows(UnsupportedOperationException.class, () -> snapshot.getProducts().clear());

        RecordedRequest request = takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/products", request.getPath());
        assertEquals("application/json", request.getHeader("Accept"));
        assertEquals(0L, request.getBodySize());
    }

    @Test
    public void patchSendsFinalBooleanAndReadsFullSnapshotIncludingNoOp() throws Exception {
        String purchasedSnapshot = SNAPSHOT.replace("\"version\":\"9223372036854775807\"", "\"version\":\"6\"");
        server.enqueue(jsonResponse(purchasedSnapshot));
        server.enqueue(jsonResponse(purchasedSnapshot));
        ShoppingListApi api = api();

        for (int i = 0; i < 2; i++) {
            ShoppingListSnapshot snapshot = api.setPurchased("10", true);
            assertEquals(6L, snapshot.getVersion());
            assertEquals(3, snapshot.getProducts().size());
            assertTrue(snapshot.getProducts().get(1).purchased);
            assertPatch(takeRequest(), "10", true);
        }

        server.enqueue(jsonResponse(purchasedSnapshot.replace("\"version\":\"6\"", "\"version\":\"7\"")
                .replace("\"id\":\"10\",\"name\":\"Pan\",\"purchased\":true",
                        "\"id\":\"10\",\"name\":\"Pan\",\"purchased\":false")));
        ShoppingListSnapshot unpurchasedSnapshot = api.setPurchased("10", false);
        assertEquals(7L, unpurchasedSnapshot.getVersion());
        assertFalse(unpurchasedSnapshot.getProducts().get(1).purchased);
        assertPatch(takeRequest(), "10", false);
    }

    @Test
    public void acceptsExplicitEmptySnapshot() throws Exception {
        server.enqueue(jsonResponse(EMPTY_SNAPSHOT));
        ShoppingListSnapshot snapshot = api().getProducts();
        assertEquals(1L, snapshot.getVersion());
        assertTrue(snapshot.getProducts().isEmpty());
    }

    @Test
    public void rejectsMissingDuplicateAndMalformedSnapshotFields() {
        assertInvalidSnapshots(
                "",
                "{}",
                "[]",
                "{\"version\":\"1\"}",
                "{\"products\":[]}",
                "{\"version\":\"1\",\"products\":null}",
                "{\"version\":\"1\",\"products\":{}}",
                "{\"version\":\"1\",\"version\":\"2\",\"products\":[]}",
                "{'version':'1','products':[]}",
                "{\"version\":\"1\",\"products\":[]} true",
                "{\"version\":\"1\",\"products\": [",
                "{} // comment");
    }

    @Test
    public void rejectsNonCanonicalOrOverflowingIdsAndVersions() {
        String[] invalidValues = {"1", "null", "\"\"", "\"0\"", "\"01\"", "\"-1\"",
                "\"+1\"", "\" 1\"", "\"1.0\"", "\"1e2\"", "\"9223372036854775808\""};
        for (String value : invalidValues) {
            assertInvalidSnapshots(
                    "{\"version\":" + value + ",\"products\":[]}",
                    "{\"version\":\"1\",\"products\":["
                            + "{\"id\":" + value + ",\"name\":\"Pan\",\"purchased\":true}]}");
        }
    }

    @Test
    public void rejectsInvalidProductShapesAndWrongOrder() {
        assertInvalidSnapshots(
                wrapProducts("[null]"),
                wrapProducts("[{}]"),
                wrapProducts("[{\"id\":\"1\",\"name\":\"Pan\"}]"),
                wrapProducts("[{\"id\":\"1\",\"name\":\"  \\t\",\"purchased\":true}]"),
                wrapProducts("[{\"id\":\"1\",\"name\":null,\"purchased\":true}]"),
                wrapProducts("[{\"id\":\"1\",\"name\":2,\"purchased\":true}]"),
                wrapProducts("[{\"id\":\"1\",\"name\":\"Pan\",\"purchased\":false,\"purchased\":true}]"),
                wrapProducts("[{\"id\":\"1\",\"name\":\"Pan\",\"purchased\":\"true\"}]"),
                wrapProducts("[{\"id\":\"1\",\"name\":\"Pan\",\"purchased\":1}]"),
                wrapProducts("[{\"id\":\"1\",\"name\":\"Pan\",\"purchased\":null}]"),
                SNAPSHOT.replace("\"id\":\"10\"", "\"id\":\"2\""),
                SNAPSHOT.replace("\"id\":\"2\"", "\"id\":\"11\""));
    }

    @Test
    public void rejectsWrongMediaTypeAndInvalidUtf8() {
        server.enqueue(new MockResponse().setHeader("Content-Type", "text/plain").setBody(EMPTY_SNAPSHOT));
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json")
                .setBody(new Buffer().writeUtf8("{\"version\":\"1\",\"products\":[{\"id\":\"1\",\"name\":\"")
                        .writeByte(0xff).writeUtf8("\",\"purchased\":true}]}")));

        ShoppingListApi api = api();
        assertInvalidResponse(api);
        assertInvalidResponse(api);
    }

    @Test
    public void reportsHttpStatusRegardlessOfErrorBody() {
        ShoppingListApi api = api();
        for (int status : new int[]{404, 422, 500, 503, 204}) {
            MockResponse response = status == 204 ? new MockResponse() : jsonResponse(EMPTY_SNAPSHOT);
            server.enqueue(response.setResponseCode(status));
            ShoppingListApiException error = assertThrows(
                    ShoppingListApiException.class, api::getProducts);
            assertEquals(ShoppingListApiException.Kind.HTTP, error.getKind());
            assertEquals(Integer.valueOf(status), error.getHttpStatus());
        }
    }

    @Test
    public void patchDoesNotFollowRedirectsOrServerRetryInstructions() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(307).setHeader("Location", "/unexpected"));
        server.enqueue(new MockResponse().setResponseCode(503).setHeader("Retry-After", "0"));
        server.enqueue(jsonResponse(SNAPSHOT));
        ShoppingListApi api = api();

        for (int status : new int[]{307, 503}) {
            ShoppingListApiException error = assertThrows(
                    ShoppingListApiException.class, () -> api.setPurchased("10", true));
            assertEquals(ShoppingListApiException.Kind.HTTP, error.getKind());
            assertEquals(Integer.valueOf(status), error.getHttpStatus());
            assertPatch(takeRequest(), "10", true);
        }
        assertEquals(2, server.getRequestCount());
    }

    @Test
    public void patchTimeoutIsReportedWithoutResending() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
        server.enqueue(jsonResponse(SNAPSHOT));
        OkHttpClient transport = new OkHttpClient.Builder().readTimeout(500, TimeUnit.MILLISECONDS).build();
        ShoppingListApi api = new ShoppingListApi(server.url("/").toString(), transport);

        ShoppingListApiException error = assertThrows(
                ShoppingListApiException.class, () -> api.setPurchased("10", true));

        assertEquals(ShoppingListApiException.Kind.TIMEOUT, error.getKind());
        assertPatch(takeRequest(), "10", true);
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void patchDisconnectIsReportedWithoutResending() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(jsonResponse(SNAPSHOT));

        ShoppingListApiException error = assertThrows(
                ShoppingListApiException.class, () -> api().setPurchased("10", true));

        assertEquals(ShoppingListApiException.Kind.NETWORK, error.getKind());
        assertPatch(takeRequest(), "10", true);
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void rejectsInvalidOriginsAndPatchIdsBeforeSending() {
        for (String url : new String[]{"", "ftp://localhost", "http://localhost/api",
                "http://localhost/?test=1", "http://localhost/#fragment", "http://name@localhost"}) {
            assertThrows(IllegalArgumentException.class, () -> new ShoppingListApi(url));
        }
        ShoppingListApi api = api();
        for (String id : new String[]{null, "01", "0", "../2", "9223372036854775808"}) {
            assertThrows(IllegalArgumentException.class, () -> api.setPurchased(id, false));
        }
        assertEquals(0, server.getRequestCount());
    }

    private ShoppingListApi api() {
        return new ShoppingListApi(server.url("/").toString());
    }

    private RecordedRequest takeRequest() throws InterruptedException {
        RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(request);
        return request;
    }

    private static MockResponse jsonResponse(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json; charset=utf-8").setBody(body);
    }

    private static void assertPatch(RecordedRequest request, String id, boolean purchased) {
        assertEquals("PATCH", request.getMethod());
        assertEquals("/api/v1/products/" + id, request.getPath());
        assertEquals("application/json; charset=utf-8", request.getHeader("Content-Type"));
        assertEquals("{\"purchased\":" + purchased + "}", request.getBody().readUtf8());
    }

    private static String wrapProducts(String products) {
        return "{\"version\":\"1\",\"products\":" + products + "}";
    }

    private void assertInvalidSnapshots(String... snapshots) {
        ShoppingListApi api = api();
        for (String snapshot : snapshots) {
            server.enqueue(jsonResponse(snapshot));
            assertInvalidResponse(api);
        }
    }

    private static void assertInvalidResponse(ShoppingListApi api) {
        ShoppingListApiException error = assertThrows(ShoppingListApiException.class, api::getProducts);
        assertEquals(ShoppingListApiException.Kind.INVALID_RESPONSE, error.getKind());
    }
}
