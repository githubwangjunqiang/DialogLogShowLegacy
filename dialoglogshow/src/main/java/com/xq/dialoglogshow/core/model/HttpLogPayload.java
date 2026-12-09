package com.xq.dialoglogshow.core.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONObject;

import java.util.Map;

/**
 * 非 OkHttp 或自定义网络库统一上报契约接口。
 * 为什么全部采用纯抽象方法：不依赖 Java 8 interface default desugaring，老宿主可直接一键实现全部字段。
 */
public interface HttpLogPayload {

    @NonNull
    String getUrl();

    @NonNull
    String getMethod();

    int getHttpCode();

    @NonNull
    String getMessage();

    boolean isSuccess();

    long getDurationMs();

    @Nullable
    Map<String, String> getRequestHeaders();

    @Nullable
    Map<String, String> getResponseHeaders();

    @Nullable
    JSONObject getRequestBody();

    @Nullable
    JSONObject getResponseBody();

    @Nullable
    Throwable getThrowable();
}
