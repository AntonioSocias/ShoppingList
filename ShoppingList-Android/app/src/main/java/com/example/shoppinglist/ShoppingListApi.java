package com.example.shoppinglist;

import androidx.annotation.WorkerThread;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSink;

/** A standalone REST client. Requests are synchronous and must run off the main thread. */
public final class ShoppingListApi {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final HttpUrl baseUrl;
    private final HttpUrl productsUrl;
    private final HttpUrl syncUrl;
    private final OkHttpClient httpClient;

    /** Uses the server URL configured for the current build. */
    public ShoppingListApi() {
        this(BuildConfig.SHOPPING_LIST_SERVER_URL);
    }

    public ShoppingListApi(String serverUrl) {
        this(serverUrl, new OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build());
    }

    ShoppingListApi(String serverUrl, OkHttpClient httpClient) {
        if (serverUrl == null || serverUrl.isEmpty()) {
            throw new IllegalArgumentException("A shopping list server URL must be configured");
        }
        HttpUrl baseUrl = HttpUrl.get(serverUrl);
        if (!"/".equals(baseUrl.encodedPath()) || baseUrl.query() != null
                || baseUrl.fragment() != null || !baseUrl.username().isEmpty()
                || !baseUrl.password().isEmpty()) {
            throw new IllegalArgumentException("The server URL must be an HTTP(S) origin");
        }
        if (!BuildConfig.DEBUG && !baseUrl.isHttps()) {
            throw new IllegalArgumentException("The server URL must use HTTPS in release builds");
        }
        this.baseUrl = baseUrl;
        productsUrl = baseUrl.newBuilder().addPathSegments("api/v1/products").build();
        syncUrl = baseUrl.newBuilder().addPathSegments("api/v1/sync").build();
        this.httpClient = httpClient.newBuilder()
                .retryOnConnectionFailure(false)
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
    }

    @WorkerThread
    public ShoppingListSnapshot getProducts() throws ShoppingListApiException {
        return SnapshotJsonReader.read(execute(request(productsUrl).get().build()));
    }

    /**
     * Sets the final purchased state. A timeout or connection loss leaves the outcome uncertain.
     * A later GET can read the current state, but cannot confirm this specific operation.
     */
    @WorkerThread
    public ShoppingListSnapshot setPurchased(String productId, boolean purchased)
            throws ShoppingListApiException {
        SnapshotJsonReader.parsePositiveBigint(productId);
        HttpUrl url = productsUrl.newBuilder().addPathSegment(productId).build();
        String json = "{\"purchased\":" + purchased + "}";
        return SnapshotJsonReader.read(execute(request(url).patch(new SingleSendJsonBody(json)).build()));
    }

    String serverOrigin() {
        return baseUrl.toString();
    }

    @WorkerThread
    SyncResponse sync(SyncOperation operation) throws ShoppingListApiException {
        SnapshotJsonReader.parsePositiveBigint(operation.productId);
        String json = "{\"operation_id\":\"" + operation.id + "\",\"product_id\":\""
                + operation.productId + "\",\"purchased\":" + operation.purchased + "}";
        Request request = request(syncUrl).post(new SingleSendJsonBody(json)).build();
        return SnapshotJsonReader.readSyncResponse(execute(request), operation.id);
    }

    private Request.Builder request(HttpUrl url) {
        return new Request.Builder().url(url).header("Accept", "application/json");
    }

    private String execute(Request request) throws ShoppingListApiException {
        try (Response response = httpClient.newCall(request).execute()) {
            if (response.code() != 200) {
                throw ShoppingListApiException.http(response.code());
            }
            ResponseBody body = response.body();
            MediaType contentType = body == null ? null : body.contentType();
            if (contentType == null || !"application".equals(contentType.type())
                    || !"json".equals(contentType.subtype())) {
                throw ShoppingListApiException.invalidResponse(null);
            }
            return decodeJson(body);
        } catch (ShoppingListApiException e) {
            throw e;
        } catch (InterruptedIOException e) {
            throw ShoppingListApiException.transport(ShoppingListApiException.Kind.TIMEOUT, e);
        } catch (IOException e) {
            throw ShoppingListApiException.transport(ShoppingListApiException.Kind.NETWORK, e);
        }
    }

    private String decodeJson(ResponseBody body) throws IOException {
        byte[] bytes = body.bytes();
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw ShoppingListApiException.invalidResponse(e);
        }
    }

    private static final class SingleSendJsonBody extends RequestBody {
        private final byte[] json;

        SingleSendJsonBody(String json) {
            this.json = json.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public MediaType contentType() {
            return JSON;
        }

        @Override
        public long contentLength() {
            return json.length;
        }

        @Override
        public boolean isOneShot() {
            // Blocks follow-up writes such as a 503 with Retry-After: 0.
            return true;
        }

        @Override
        public void writeTo(BufferedSink sink) throws IOException {
            sink.write(json);
        }
    }
}
