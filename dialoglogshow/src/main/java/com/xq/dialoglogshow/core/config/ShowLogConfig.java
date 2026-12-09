package com.xq.dialoglogshow.core.config;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 全局 SDK 运行配置。
 * 为什么这样做：对数据库上限和单条报文读取长度做安全钳制，防止老机型 OOM 或磁盘占满。
 */
public final class ShowLogConfig {

    public static final int DEFAULT_MAX_DATABASE_LIMIT = 10000;
    public static final int MIN_DATABASE_LIMIT = 100;
    public static final int MAX_DATABASE_LIMIT = 50000;
    public static final int DEFAULT_MAX_BODY_BYTES = 256 * 1024;

    public final int maxDatabaseLogLimit;
    public final int maxBodyBytes;
    @NonNull
    public final Set<String> redactHeaders;
    public final boolean enabled;
    public final boolean showFloatingView;

    private ShowLogConfig(Builder builder) {
        this.maxDatabaseLogLimit = Math.max(MIN_DATABASE_LIMIT, Math.min(builder.maxDatabaseLogLimit, MAX_DATABASE_LIMIT));
        this.maxBodyBytes = Math.max(1024, builder.maxBodyBytes);
        this.redactHeaders = Collections.unmodifiableSet(new HashSet<>(builder.redactHeaders));
        this.enabled = builder.enabled;
        this.showFloatingView = builder.showFloatingView;
    }

    @NonNull
    public static ShowLogConfig defaultConfig() {
        return new Builder().build();
    }

    public static final class Builder {
        private int maxDatabaseLogLimit = DEFAULT_MAX_DATABASE_LIMIT;
        private int maxBodyBytes = DEFAULT_MAX_BODY_BYTES;
        private final Set<String> redactHeaders = new HashSet<>();
        private boolean enabled = true;
        private boolean showFloatingView = true;

        public Builder() {
            // 默认对常见认证头脱敏，防止调试日志泄露 Token。
            redactHeaders.add("Authorization");
            redactHeaders.add("Cookie");
            redactHeaders.add("Set-Cookie");
            redactHeaders.add("token");
            redactHeaders.add("access_token");
        }

        public Builder maxDatabaseLogLimit(int limit) {
            this.maxDatabaseLogLimit = limit;
            return this;
        }

        public Builder maxBodyBytes(int bytes) {
            this.maxBodyBytes = bytes;
            return this;
        }

        public Builder addRedactHeader(@NonNull String headerName) {
            this.redactHeaders.add(headerName);
            return this;
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder showFloatingView(boolean show) {
            this.showFloatingView = show;
            return this;
        }

        @NonNull
        public ShowLogConfig build() {
            return new ShowLogConfig(this);
        }
    }
}
