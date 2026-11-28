package com.dutydesk.contract.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

/** Minimal HTTP client for the contract tests. Every request sends "Time-Zone: UTC" unless told otherwise. */
public final class Http {

    static final ObjectMapper JSON = new ObjectMapper();

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private Http() {
    }

    public static Request get(String path) {
        return new Request("GET", path);
    }

    public static Request post(String path) {
        return new Request("POST", path);
    }

    public static Request put(String path) {
        return new Request("PUT", path);
    }

    public static Request delete(String path) {
        return new Request("DELETE", path);
    }

    /** Encodes one path segment, e.g. a template name with spaces or an email. */
    public static String segment(Object value) {
        return URLEncoder.encode(String.valueOf(value), StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static final class Request {

        private final String method;
        private final String path;
        private final Map<String, String> query = new LinkedHashMap<>();
        private final Map<String, String> headers = new LinkedHashMap<>();
        private String body;

        private Request(String method, String path) {
            this.method = method;
            this.path = path;
            headers.put("Accept", "application/json");
            headers.put("Time-Zone", "UTC");
        }

        public Request as(Session session) {
            return bearer(session.jwt());
        }

        public Request bearer(String token) {
            headers.put("Authorization", "Bearer " + token);
            return this;
        }

        public Request timeZone(String zoneId) {
            headers.put("Time-Zone", zoneId);
            return this;
        }

        public Request withoutTimeZone() {
            headers.remove("Time-Zone");
            return this;
        }

        public Request query(String name, Object value) {
            query.put(name, String.valueOf(value));
            return this;
        }

        /** Serializes the value as JSON. A String becomes a JSON string, a Map becomes an object. */
        public Request json(Object value) {
            try {
                return rawJson(JSON.writeValueAsString(value));
            } catch (JsonProcessingException e) {
                throw new IllegalArgumentException(e);
            }
        }

        public Request rawJson(String rawBody) {
            this.body = rawBody;
            headers.put("Content-Type", "application/json");
            return this;
        }

        public Response send() {
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri())
                    .timeout(Duration.ofSeconds(30))
                    .method(method, body == null
                            ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(body));
            headers.forEach(builder::header);
            try {
                HttpResponse<String> response = CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
                return new Response(method + " " + uri(), response.statusCode(),
                        response.headers().firstValue("Content-Type").orElse(""), response.body());
            } catch (IOException e) {
                throw new IllegalStateException("Cannot reach " + uri() + " - is the system under test running?", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }

        private URI uri() {
            StringBuilder url = new StringBuilder(Config.BASE_URL).append(path);
            if (!query.isEmpty()) {
                StringJoiner joiner = new StringJoiner("&", "?", "");
                query.forEach((k, v) -> joiner.add(k + "=" + URLEncoder.encode(v, StandardCharsets.UTF_8)));
                url.append(joiner);
            }
            return URI.create(url.toString());
        }
    }
}
