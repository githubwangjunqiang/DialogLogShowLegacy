package com.xq.dialoglogshow.core.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.xq.dialoglogshow.core.config.ShowLogConfig;

import java.io.PrintWriter;
import java.io.Serializable;
import java.io.StringWriter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * HTTP/HTTPS 网络日志不可变实体。
 * 为什么这样做：全量 final 字段保证拦截器线程、SQLite 写库线程与主线程渲染之间完全线程安全。
 */
public final class HttpLogRecord implements Serializable {

    private static final long serialVersionUID = 2L;

    public final long id;
    @NonNull
    public final String traceId;
    @NonNull
    public final String url;
    @NonNull
    public final String host;
    @NonNull
    public final String path;
    @NonNull
    public final String method;
    public final int statusCode;
    public final int httpCode;
    public final boolean success;
    @NonNull
    public final String message;
    @Nullable
    public final String requestHeaders;
    @Nullable
    public final String requestBody;
    @Nullable
    public final String responseHeaders;
    @Nullable
    public final String responseBody;
    @Nullable
    public final String contentType;
    public final long requestSize;
    public final long responseSize;
    public final long durationMs;
    public final long timestamp;
    @Nullable
    public final String errorMessage;
    public final boolean isFailed;

    private HttpLogRecord(Builder builder) {
        this.id = builder.id;
        this.traceId = builder.traceId != null ? builder.traceId : UUID.randomUUID().toString();
        this.url = builder.url != null ? builder.url : "";
        this.host = builder.host != null ? builder.host : "";
        this.path = builder.path != null ? builder.path : "";
        this.method = builder.method != null ? builder.method.toUpperCase(Locale.ROOT) : "GET";
        this.statusCode = builder.statusCode;
        this.httpCode = builder.httpCode != 0 ? builder.httpCode : builder.statusCode;
        this.success = builder.success;
        this.message = builder.message != null ? builder.message : (builder.success ? "OK" : "FAILED");
        this.requestHeaders = builder.requestHeaders;
        this.requestBody = builder.requestBody;
        this.responseHeaders = builder.responseHeaders;
        this.responseBody = builder.responseBody;
        this.contentType = builder.contentType;
        this.requestSize = builder.requestSize;
        this.responseSize = builder.responseSize;
        this.durationMs = builder.durationMs;
        this.timestamp = builder.timestamp > 0L ? builder.timestamp : System.currentTimeMillis();
        this.errorMessage = builder.errorMessage;
        this.isFailed = !builder.success;
    }

    @NonNull
    public HttpLogRecord withId(long newId) {
        return new Builder(this).id(newId).build();
    }

    @NonNull
    public static HttpLogRecord fromPayload(@NonNull HttpLogPayload payload) {
        return fromPayload(payload, null);
    }

    @NonNull
    public static HttpLogRecord fromPayload(@NonNull HttpLogPayload payload, @Nullable ShowLogConfig config) {
        ShowLogConfig effectiveConfig = config != null ? config : ShowLogConfig.defaultConfig();
        String url = payload.getUrl();
        String host = "";
        String path = "";
        try {
            URI uri = URI.create(url);
            host = uri.getHost() != null ? uri.getHost() : "";
            path = uri.getPath() != null ? uri.getPath() : "";
        } catch (Throwable ignored) {
            host = "unknown";
            path = url;
        }

        String requestBodyRaw = null;
        if (payload.getRequestBody() != null) {
            try {
                requestBodyRaw = payload.getRequestBody().toString(2);
            } catch (Throwable ignored) {
                requestBodyRaw = payload.getRequestBody().toString();
            }
        }

        String responseBodyRaw = null;
        if (payload.getResponseBody() != null) {
            try {
                responseBodyRaw = payload.getResponseBody().toString(2);
            } catch (Throwable ignored) {
                responseBodyRaw = payload.getResponseBody().toString();
            }
        }

        byte[] reqBytes = requestBodyRaw != null ? requestBodyRaw.getBytes(StandardCharsets.UTF_8) : null;
        byte[] resBytes = responseBodyRaw != null ? responseBodyRaw.getBytes(StandardCharsets.UTF_8) : null;
        long reqSize = reqBytes != null ? reqBytes.length : 0L;
        long resSize = resBytes != null ? resBytes.length : 0L;

        String requestBodyStr = truncateBodySafe(requestBodyRaw, reqBytes, effectiveConfig.maxBodyBytes);
        String responseBodyStr = truncateBodySafe(responseBodyRaw, resBytes, effectiveConfig.maxBodyBytes);

        String reqHeadersStr = formatHeaderMap(payload.getRequestHeaders(), effectiveConfig.redactHeaders);
        String resHeadersStr = formatHeaderMap(payload.getResponseHeaders(), effectiveConfig.redactHeaders);

        String errorMsg = null;
        if (payload.getThrowable() != null) {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            payload.getThrowable().printStackTrace(pw);
            pw.flush();
            errorMsg = sw.toString();
        } else if (!payload.isSuccess()) {
            errorMsg = payload.getMessage();
        }

        return new Builder()
                .url(url)
                .host(host)
                .path(path)
                .method(payload.getMethod())
                .statusCode(payload.getHttpCode())
                .httpCode(payload.getHttpCode())
                .success(payload.isSuccess())
                .message(payload.getMessage())
                .requestHeaders(reqHeadersStr)
                .requestBody(requestBodyStr)
                .responseHeaders(resHeadersStr)
                .responseBody(responseBodyStr)
                .durationMs(payload.getDurationMs())
                .timestamp(System.currentTimeMillis())
                .requestSize(reqSize)
                .responseSize(resSize)
                .errorMessage(errorMsg)
                .isFailed(!payload.isSuccess())
                .build();
    }

    @Nullable
    private static String truncateBodySafe(@Nullable String body, @Nullable byte[] bytes, int maxBytes) {
        if (body == null || bytes == null || maxBytes <= 0 || bytes.length <= maxBytes) {
            return body;
        }
        int end = Math.min(bytes.length, maxBytes);
        // 避免在 UTF-8 多字节字符中间截断导致末尾乱码（回退连续字节 10xxxxxx）。
        while (end > 0 && end < bytes.length && (bytes[end] & 0xC0) == 0x80) {
            end--;
        }
        String truncated = new String(bytes, 0, end, StandardCharsets.UTF_8);
        return truncated + "\n\n... [Content truncated: Total " + bytes.length + " bytes, preserved first " + end + " bytes] ...";
    }

    @Nullable
    private static String formatHeaderMap(@Nullable Map<String, String> headers, @Nullable Set<String> redactHeaders) {
        if (headers == null || headers.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key != null && isRedactHeader(key, redactHeaders)) {
                value = "****** [REDACTED]";
            }
            sb.append(key).append(": ").append(value).append("\n");
        }
        return sb.toString().trim();
    }

    private static boolean isRedactHeader(@NonNull String headerName, @Nullable Set<String> redactHeaders) {
        if (redactHeaders == null || redactHeaders.isEmpty()) {
            return false;
        }
        for (String redact : redactHeaders) {
            if (redact != null && redact.equalsIgnoreCase(headerName)) {
                return true;
            }
        }
        return false;
    }

    public static final class Builder {
        private long id = 0L;
        private String traceId;
        private String url = "";
        private String host = "";
        private String path = "";
        private String method = "GET";
        private int statusCode = 200;
        private int httpCode = 200;
        private boolean success = true;
        private String message = "OK";
        private String requestHeaders;
        private String requestBody;
        private String responseHeaders;
        private String responseBody;
        private String contentType;
        private long requestSize = 0L;
        private long responseSize = 0L;
        private long durationMs = 0L;
        private long timestamp = 0L;
        private String errorMessage;
        private boolean isFailed = false;

        public Builder() {
        }

        public Builder(@NonNull HttpLogRecord copy) {
            this.id = copy.id;
            this.traceId = copy.traceId;
            this.url = copy.url;
            this.host = copy.host;
            this.path = copy.path;
            this.method = copy.method;
            this.statusCode = copy.statusCode;
            this.httpCode = copy.httpCode;
            this.success = copy.success;
            this.message = copy.message;
            this.requestHeaders = copy.requestHeaders;
            this.requestBody = copy.requestBody;
            this.responseHeaders = copy.responseHeaders;
            this.responseBody = copy.responseBody;
            this.contentType = copy.contentType;
            this.requestSize = copy.requestSize;
            this.responseSize = copy.responseSize;
            this.durationMs = copy.durationMs;
            this.timestamp = copy.timestamp;
            this.errorMessage = copy.errorMessage;
            this.isFailed = copy.isFailed;
        }

        public Builder id(long id) {
            this.id = id;
            return this;
        }

        public Builder traceId(String traceId) {
            this.traceId = traceId;
            return this;
        }

        public Builder url(String url) {
            this.url = url;
            return this;
        }

        public Builder host(String host) {
            this.host = host;
            return this;
        }

        public Builder path(String path) {
            this.path = path;
            return this;
        }

        public Builder method(String method) {
            this.method = method;
            return this;
        }

        public Builder statusCode(int statusCode) {
            this.statusCode = statusCode;
            this.httpCode = statusCode;
            return this;
        }

        public Builder httpCode(int httpCode) {
            this.httpCode = httpCode;
            this.statusCode = httpCode;
            return this;
        }

        public Builder success(boolean success) {
            this.success = success;
            this.isFailed = !success;
            return this;
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public Builder requestHeaders(String requestHeaders) {
            this.requestHeaders = requestHeaders;
            return this;
        }

        public Builder requestBody(String requestBody) {
            this.requestBody = requestBody;
            return this;
        }

        public Builder responseHeaders(String responseHeaders) {
            this.responseHeaders = responseHeaders;
            return this;
        }

        public Builder responseBody(String responseBody) {
            this.responseBody = responseBody;
            return this;
        }

        public Builder contentType(String contentType) {
            this.contentType = contentType;
            return this;
        }

        public Builder requestSize(long requestSize) {
            this.requestSize = requestSize;
            return this;
        }

        public Builder responseSize(long responseSize) {
            this.responseSize = responseSize;
            return this;
        }

        public Builder durationMs(long durationMs) {
            this.durationMs = durationMs;
            return this;
        }

        public Builder timestamp(long timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Builder errorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
            return this;
        }

        public Builder isFailed(boolean isFailed) {
            this.isFailed = isFailed;
            this.success = !isFailed;
            return this;
        }

        @NonNull
        public HttpLogRecord build() {
            return new HttpLogRecord(this);
        }
    }
}
