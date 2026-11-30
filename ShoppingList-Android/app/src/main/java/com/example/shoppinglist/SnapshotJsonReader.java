package com.example.shoppinglist;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

final class SnapshotJsonReader {
    private static final Pattern POSITIVE_DECIMAL = Pattern.compile("[1-9][0-9]{0,18}");

    private SnapshotJsonReader() {}

    static ShoppingListSnapshot read(String json) throws ShoppingListApiException {
        return parse(json, SnapshotJsonReader::readSnapshot);
    }

    static SyncResponse readSyncResponse(String json, UUID expectedId) throws ShoppingListApiException {
        return parse(json, reader -> {
            ShoppingListSnapshot snapshot = null;
            long appliedVersion = 0;
            Set<String> fields = new HashSet<>();
            reader.beginObject();
            while (reader.hasNext()) {
                switch (readField(reader, fields)) {
                    case "ack":
                        appliedVersion = readAcknowledgement(reader, expectedId);
                        break;
                    case "snapshot":
                        snapshot = readSnapshot(reader);
                        break;
                    default:
                        reader.skipValue();
                }
            }
            reader.endObject();
            if (snapshot == null || appliedVersion == 0) {
                throw new IllegalArgumentException("Expected an ACK and a complete snapshot");
            }
            return new SyncResponse(expectedId, appliedVersion, snapshot);
        });
    }

    private static long readAcknowledgement(JsonReader reader, UUID expectedId) throws IOException {
        String operationId = null;
        long appliedVersion = 0;
        Set<String> fields = new HashSet<>();
        reader.beginObject();
        while (reader.hasNext()) {
            switch (readField(reader, fields)) {
                case "operation_id":
                    operationId = readString(reader);
                    break;
                case "applied_version":
                    appliedVersion = parsePositiveBigint(readString(reader));
                    break;
                default:
                    reader.skipValue();
            }
        }
        reader.endObject();
        if (!expectedId.toString().equals(operationId) || appliedVersion == 0) {
            throw new IllegalArgumentException("Expected an ACK for the sent operation");
        }
        return appliedVersion;
    }

    private static ShoppingListSnapshot readSnapshot(JsonReader reader) throws IOException {
        long version = 0;
        List<ShoppingItem> products = null;
        Set<String> fields = new HashSet<>();
        reader.beginObject();
        while (reader.hasNext()) {
            switch (readField(reader, fields)) {
                case "version":
                    version = parsePositiveBigint(readString(reader));
                    break;
                case "products":
                    products = readProducts(reader);
                    break;
                default:
                    reader.skipValue();
            }
        }
        reader.endObject();
        if (version == 0 || products == null) {
            throw new IllegalArgumentException("Expected one complete snapshot");
        }
        return new ShoppingListSnapshot(version, products);
    }

    private static <T> T parse(String json, Reader<T> parser) throws ShoppingListApiException {
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setStrictness(Strictness.STRICT);
            T result = parser.read(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Unexpected JSON after response");
            }
            return result;
        } catch (IOException | IllegalStateException | IllegalArgumentException e) {
            throw ShoppingListApiException.invalidResponse(e);
        }
    }

    private interface Reader<T> {
        T read(JsonReader reader) throws IOException;
    }

    private static List<ShoppingItem> readProducts(JsonReader reader) throws IOException {
        List<ShoppingItem> products = new ArrayList<>();
        long previousId = 0;
        reader.beginArray();
        while (reader.hasNext()) {
            ShoppingItem product = readProduct(reader);
            long id = parsePositiveBigint(product.id);
            if (id <= previousId) {
                throw new IllegalArgumentException("Product IDs must be unique and ascending");
            }
            products.add(product);
            previousId = id;
        }
        reader.endArray();
        return products;
    }

    private static ShoppingItem readProduct(JsonReader reader) throws IOException {
        String id = null;
        String name = null;
        Boolean purchased = null;
        Set<String> fields = new HashSet<>();
        reader.beginObject();
        while (reader.hasNext()) {
            switch (readField(reader, fields)) {
                case "id":
                    id = readString(reader);
                    break;
                case "name":
                    name = readString(reader);
                    break;
                case "purchased":
                    if (reader.peek() != JsonToken.BOOLEAN) {
                        throw new IllegalArgumentException("Expected a JSON boolean");
                    }
                    purchased = reader.nextBoolean();
                    break;
                default:
                    reader.skipValue();
            }
        }
        reader.endObject();
        if (id == null || name == null || purchased == null || isBlank(name)) {
            throw new IllegalArgumentException("Expected a product with id, name and purchased");
        }
        return new ShoppingItem(id, name, purchased);
    }

    private static String readField(JsonReader reader, Set<String> fields) throws IOException {
        String field = reader.nextName();
        if (!fields.add(field)) {
            throw new IllegalArgumentException("Duplicate JSON field");
        }
        return field;
    }

    private static String readString(JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.STRING) {
            throw new IllegalArgumentException("Expected a JSON string");
        }
        return reader.nextString();
    }

    private static boolean isBlank(String value) {
        return value.codePoints().allMatch(cp -> Character.isWhitespace(cp) || Character.isSpaceChar(cp));
    }

    static long parsePositiveBigint(String value) {
        if (value == null || !POSITIVE_DECIMAL.matcher(value).matches()) {
            throw new IllegalArgumentException("Expected a canonical positive BIGINT string");
        }
        return Long.parseLong(value);
    }
}
