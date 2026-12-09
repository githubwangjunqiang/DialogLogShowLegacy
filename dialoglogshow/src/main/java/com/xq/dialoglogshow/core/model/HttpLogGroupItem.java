package com.xq.dialoglogshow.core.model;

import androidx.annotation.NonNull;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 接口名（Path）聚合折叠展示模型。
 */
public final class HttpLogGroupItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @NonNull
    public final String path;
    @NonNull
    public final String method;
    @NonNull
    public final String host;
    @NonNull
    public final List<HttpLogRecord> records = new ArrayList<>();

    public int totalCount;
    public int failureCount;
    public long latestTimestamp;
    public long latestDurationMs;
    public int latestStatusCode;
    public boolean latestSuccess;
    public boolean isExpanded;

    public HttpLogGroupItem(@NonNull String path, @NonNull String method, @NonNull String host) {
        this.path = path;
        this.method = method;
        this.host = host;
    }

    public void addRecord(@NonNull HttpLogRecord record) {
        records.add(record);
        totalCount++;
        if (record.isFailed) {
            failureCount++;
        }
        if (record.timestamp >= latestTimestamp) {
            latestTimestamp = record.timestamp;
            latestDurationMs = record.durationMs;
            latestStatusCode = record.statusCode;
            latestSuccess = record.success;
        }
    }
}
