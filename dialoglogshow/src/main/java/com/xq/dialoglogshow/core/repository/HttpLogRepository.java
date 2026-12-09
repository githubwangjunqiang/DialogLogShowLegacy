package com.xq.dialoglogshow.core.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.xq.dialoglogshow.ShowLog;
import com.xq.dialoglogshow.core.config.ShowLogConfig;
import com.xq.dialoglogshow.core.db.HttpLogDbHelper;
import com.xq.dialoglogshow.core.model.HttpLogRecord;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 全局网络日志双层仓储（内存无锁队列 + SQLite 定时批量落盘）。
 * 为什么这样做：上报仅做内存入队不阻塞调用线程；所有磁盘读写与定时落盘统一在单线程调度器串行执行，消除落盘与清空/删除的竞态。
 */
public final class HttpLogRepository {

    private static volatile HttpLogRepository sInstance;

    private final HttpLogDbHelper mDbHelper;
    private volatile ShowLogConfig mConfig;
    private final ConcurrentLinkedQueue<HttpLogRecord> mPendingQueue = new ConcurrentLinkedQueue<>();
    private final AtomicLong mTempIdGenerator = new AtomicLong(-1L);
    private final ScheduledExecutorService mIoScheduler = Executors.newSingleThreadScheduledExecutor();
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());

    private final List<WeakReference<OnNewLogListener>> mListeners = new ArrayList<>();

    public interface OnNewLogListener {
        void onNewLog(@NonNull HttpLogRecord record);
    }

    public interface QueryCallback {
        void onSuccess(@NonNull List<HttpLogRecord> records);

        void onError(@NonNull Throwable throwable);
    }

    private HttpLogRepository(@NonNull Context context, @NonNull ShowLogConfig config) {
        this.mDbHelper = new HttpLogDbHelper(context);
        this.mConfig = config;
        mIoScheduler.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                flushPendingToDiskInternal();
            }
        }, 500, 500, TimeUnit.MILLISECONDS);
    }

    public static void initialize(@NonNull Context context, @NonNull ShowLogConfig config) {
        if (sInstance == null) {
            synchronized (HttpLogRepository.class) {
                if (sInstance == null) {
                    sInstance = new HttpLogRepository(context, config);
                } else {
                    sInstance.updateConfig(config);
                }
            }
        } else {
            sInstance.updateConfig(config);
        }
    }

    public void updateConfig(@NonNull ShowLogConfig config) {
        this.mConfig = config;
    }

    @NonNull
    public static HttpLogRepository getInstance() {
        if (sInstance == null) {
            throw new IllegalStateException("HttpLogRepository is not initialized! Please call ShowLog.init() first.");
        }
        return sInstance;
    }

    public void enqueueLog(@NonNull HttpLogRecord record) {
        if (!ShowLog.isEnabled()) {
            return;
        }
        HttpLogRecord queuedRecord = record.id == 0L ? record.withId(mTempIdGenerator.getAndDecrement()) : record;
        mPendingQueue.add(queuedRecord);
        notifyLiveListeners(queuedRecord);
    }

    public synchronized void registerNewLogListener(@NonNull OnNewLogListener listener) {
        cleanDeadListeners();
        mListeners.add(new WeakReference<>(listener));
    }

    public synchronized void unregisterNewLogListener(@NonNull OnNewLogListener listener) {
        Iterator<WeakReference<OnNewLogListener>> iterator = mListeners.iterator();
        while (iterator.hasNext()) {
            OnNewLogListener target = iterator.next().get();
            if (target == null || target == listener) {
                iterator.remove();
            }
        }
    }

    private synchronized void notifyLiveListeners(@NonNull final HttpLogRecord record) {
        if (mListeners.isEmpty()) {
            return;
        }
        cleanDeadListeners();
        for (WeakReference<OnNewLogListener> ref : mListeners) {
            final OnNewLogListener listener = ref.get();
            if (listener != null) {
                mMainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onNewLog(record);
                    }
                });
            }
        }
    }

    private void cleanDeadListeners() {
        Iterator<WeakReference<OnNewLogListener>> iterator = mListeners.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().get() == null) {
                iterator.remove();
            }
        }
    }

    public void flushPendingToDisk() {
        mIoScheduler.execute(new Runnable() {
            @Override
            public void run() {
                flushPendingToDiskInternal();
            }
        });
    }

    private void flushPendingToDiskInternal() {
        if (mPendingQueue.isEmpty()) {
            return;
        }
        List<HttpLogRecord> batch = new ArrayList<>();
        HttpLogRecord item;
        while ((item = mPendingQueue.poll()) != null) {
            batch.add(item);
        }
        if (batch.isEmpty()) {
            return;
        }
        try {
            ShowLogConfig config = mConfig;
            mDbHelper.insertBatch(batch);
            mDbHelper.trimToLimit(config.maxDatabaseLogLimit);
        } catch (Throwable ignored) {
        }
    }

    public void queryLogsAsync(final long startTime, final long endTime, final boolean isAsc,
                               @NonNull final QueryCallback callback) {
        mIoScheduler.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    List<HttpLogRecord> dbRecords = mDbHelper.queryRange(startTime, endTime, isAsc);
                    Set<String> existingTraceIds = new HashSet<>();
                    for (HttpLogRecord record : dbRecords) {
                        existingTraceIds.add(record.traceId);
                    }

                    final List<HttpLogRecord> mergedList = new ArrayList<>(dbRecords);
                    for (HttpLogRecord pending : mPendingQueue) {
                        if (pending.timestamp >= startTime && pending.timestamp <= endTime) {
                            if (!existingTraceIds.contains(pending.traceId)) {
                                mergedList.add(pending);
                                existingTraceIds.add(pending.traceId);
                            }
                        }
                    }

                    Collections.sort(mergedList, new Comparator<HttpLogRecord>() {
                        @Override
                        public int compare(HttpLogRecord o1, HttpLogRecord o2) {
                            return isAsc
                                    ? Long.compare(o1.timestamp, o2.timestamp)
                                    : Long.compare(o2.timestamp, o1.timestamp);
                        }
                    });

                    mMainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onSuccess(mergedList);
                        }
                    });
                } catch (final Throwable t) {
                    mMainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onError(t);
                        }
                    });
                }
            }
        });
    }

    public void clearRangeAsync(final long startTime, final long endTime, @Nullable final Runnable onComplete) {
        mIoScheduler.execute(new Runnable() {
            @Override
            public void run() {
                Iterator<HttpLogRecord> iterator = mPendingQueue.iterator();
                while (iterator.hasNext()) {
                    HttpLogRecord item = iterator.next();
                    if (item.timestamp >= startTime && item.timestamp <= endTime) {
                        iterator.remove();
                    }
                }
                mDbHelper.clearRange(startTime, endTime);
                if (onComplete != null) {
                    mMainHandler.post(onComplete);
                }
            }
        });
    }

    public void clearAllAsync(@Nullable final Runnable onComplete) {
        mIoScheduler.execute(new Runnable() {
            @Override
            public void run() {
                mPendingQueue.clear();
                mDbHelper.clearAll();
                if (onComplete != null) {
                    mMainHandler.post(onComplete);
                }
            }
        });
    }

    public void deleteRecordAsync(@NonNull final HttpLogRecord record, @Nullable final Runnable onComplete) {
        mIoScheduler.execute(new Runnable() {
            @Override
            public void run() {
                Iterator<HttpLogRecord> iterator = mPendingQueue.iterator();
                while (iterator.hasNext()) {
                    HttpLogRecord item = iterator.next();
                    if ((record.traceId != null && record.traceId.equals(item.traceId))
                            || (record.id != 0L && record.id == item.id)) {
                        iterator.remove();
                        break;
                    }
                }
                mDbHelper.deleteRecord(record);
                if (onComplete != null) {
                    mMainHandler.post(onComplete);
                }
            }
        });
    }

    public void deleteRecordsBatchAsync(@NonNull final List<HttpLogRecord> records, @Nullable final Runnable onComplete) {
        if (records.isEmpty()) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }
        mIoScheduler.execute(new Runnable() {
            @Override
            public void run() {
                Set<String> traceIdSet = new HashSet<>();
                for (HttpLogRecord r : records) {
                    if (r.traceId != null) {
                        traceIdSet.add(r.traceId);
                    }
                }
                Iterator<HttpLogRecord> iterator = mPendingQueue.iterator();
                while (iterator.hasNext()) {
                    HttpLogRecord item = iterator.next();
                    if (item.traceId != null && traceIdSet.contains(item.traceId)) {
                        iterator.remove();
                    }
                }
                mDbHelper.deleteRecordsBatch(records);
                if (onComplete != null) {
                    mMainHandler.post(onComplete);
                }
            }
        });
    }
}
