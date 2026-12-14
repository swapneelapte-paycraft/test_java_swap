package com.paycraftsol.TA;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

@Service
public class TaApiService {
    private final TaProperties properties;
    private final ObjectMapper mapper;
    private final HttpClient httpClient;

    public TaApiService(TaProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        this.httpClient = HttpClient.newBuilder()
                .sslContext(createSslContext())
                .build();
    }

    private SSLContext createSslContext() {
        if (properties.trustStore() == null || properties.trustStore().isBlank()) {
            try {
                return SSLContext.getDefault();
            } catch (Exception exception) {
                throw new IllegalStateException("Could not initialize the default TLS context", exception);
            }
        }

        try {
            String location = properties.trustStore();
            java.io.InputStream trustStoreStream;
            if (location.startsWith("classpath:")) {
                trustStoreStream = getClass().getClassLoader().getResourceAsStream(location.substring("classpath:".length()));
                if (trustStoreStream == null) {
                    throw new IllegalStateException("TA truststore not found: " + location);
                }
            } else {
                trustStoreStream = new java.io.FileInputStream(location);
            }

            char[] password = properties.trustStorePassword() == null
                    ? new char[0]
                    : properties.trustStorePassword().toCharArray();
            KeyStore trustStore = KeyStore.getInstance("JKS");
            trustStore.load(trustStoreStream, password);
            TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init(trustStore);
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustManagerFactory.getTrustManagers(), null);
            trustStoreStream.close();
            return sslContext;
        } catch (Exception exception) {
            throw new IllegalStateException("Could not initialize TA TLS truststore: " + exception.getMessage(), exception);
        }
    }

    public UpstreamResponse createToken() {
        validateConfiguration(true);
        String hash = generateHash(properties.userId(), null, properties.secretKey());
        return sendToken(joinUrl(properties.baseUrl(), properties.tokenEndpoint()), hash);
    }

    public UpstreamResponse call(String endpoint, String token, JsonNode body) {
        return call(endpoint, token, null, body);
    }

    public UpstreamResponse call(String endpoint, String token, String sessionToken, JsonNode body) {
        validateConfiguration(false);
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("X-Token header is required");
        }
        String canonicalBody = canonicalJson(body == null ? mapper.createObjectNode() : body);
        String hash = generateHash(properties.userId(), canonicalBody, properties.secretKey());

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(URI.create(joinUrl(properties.baseUrl(), endpoint)))
                .header("Content-Type", "application/json")
                .header("X-UserID", properties.userId())
                .header("X-Hash", hash)
                .header("X-Token", token)
                .header("X-IsTokenExpire", String.valueOf(properties.isTokenExpire()));
        if (sessionToken != null && !sessionToken.isBlank()) {
            requestBuilder.header("X-SessionToken", sessionToken);
        }
        HttpRequest request = requestBuilder
                .POST(HttpRequest.BodyPublishers.ofString(canonicalBody, StandardCharsets.UTF_8))
                .build();
        return send(request);
    }

    private UpstreamResponse sendToken(String url, String hash) {
        java.net.HttpURLConnection connection = null;
        try {
            connection = (java.net.HttpURLConnection) URI.create(url).toURL().openConnection();
            if (connection instanceof javax.net.ssl.HttpsURLConnection httpsConnection) {
                httpsConnection.setSSLSocketFactory(createSslContext().getSocketFactory());
            }
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(0);
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Content-Length", "0");
            connection.setRequestProperty("X-UserID", properties.userId());
            connection.setRequestProperty("X-Hash", hash);
            connection.setRequestProperty("X-IsTokenExpire", String.valueOf(properties.isTokenExpire()));

            int status = connection.getResponseCode();
            java.io.InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = stream == null ? "" : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            if (stream != null) stream.close();
            return new UpstreamResponse(status, body);
        } catch (Exception exception) {
            throw new IllegalStateException("TA upstream request failed: " + exception.getMessage(), exception);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private UpstreamResponse send(HttpRequest request) {
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            String body = new String(response.body(), StandardCharsets.UTF_8);
            return new UpstreamResponse(response.statusCode(), body);
        } catch (Exception exception) {
            throw new IllegalStateException("TA upstream request failed: " + exception.getMessage(), exception);
        }
    }

    private void validateConfiguration(boolean requireTokenEndpoint) {
        if (isBlank(properties.baseUrl()) || isBlank(properties.userId()) || isBlank(properties.secretKey())) {
            throw new IllegalStateException("TA configuration is incomplete: base-url, user-id and secret-key are required");
        }
        if (requireTokenEndpoint && isBlank(properties.tokenEndpoint())) {
            throw new IllegalStateException("TA token-endpoint is not configured");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String joinUrl(String baseUrl, String endpoint) {
        return baseUrl.replaceAll("/$", "") + "/" + endpoint.replaceAll("^/", "");
    }

    String generateHash(String userId, String jsonBody, String secretKey) {
        String normalized = jsonBody == null ? "" : jsonBody.replace("\r", "").replace("\n", "").replace("\t", "");
        String payload = normalized.isEmpty() ? userId + "&" + secretKey : userId + "&" + normalized + "&" + secretKey;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-512").digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hash = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hash.append(String.format("%02x", value & 0xff));
            }
            return hash.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not create SHA-512 hash", exception);
        }
    }

    String canonicalJson(JsonNode node) {
        return switch (node.getNodeType()) {
            case OBJECT -> canonicalObject((ObjectNode) node);
            case ARRAY -> canonicalArray((ArrayNode) node);
            case STRING -> quote(node.textValue());
            case BOOLEAN -> Boolean.toString(node.booleanValue());
            case NUMBER -> node.asText();
            case NULL -> "null";
            default -> "";
        };
    }

    private String canonicalObject(ObjectNode node) {
        List<String> names = new ArrayList<>();
        names.addAll(node.propertyNames());
        names.sort(String::compareTo);
        StringBuilder result = new StringBuilder("{");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) result.append(',');
            result.append(quote(names.get(i))).append(':').append(canonicalJson(node.get(names.get(i))));
        }
        return result.append('}').toString();
    }

    private String canonicalArray(ArrayNode node) {
        StringBuilder result = new StringBuilder("[");
        for (int i = 0; i < node.size(); i++) {
            if (i > 0) result.append(',');
            result.append(canonicalJson(node.get(i)));
        }
        return result.append(']').toString();
    }

    private String quote(String value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize JSON string", exception);
        }
    }

    public record UpstreamResponse(int status, String body) {}
}
