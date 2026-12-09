package com.xq.dialoglogshow;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.xq.dialoglogshow.core.config.ShowLogConfig;
import com.xq.dialoglogshow.core.custom.CustomPanelManager;
import com.xq.dialoglogshow.core.custom.CustomPanelProvider;
import com.xq.dialoglogshow.core.model.HttpLogPayload;
import com.xq.dialoglogshow.core.model.HttpLogRecord;
import com.xq.dialoglogshow.core.repository.HttpLogRepository;
import com.xq.dialoglogshow.ui.dialog.ShowLogHubDialog;
import com.xq.dialoglogshow.ui.view.HttpLogFloatView;

import java.lang.ref.WeakReference;

/**
 * ShowLog 唯一顶层门面类（老版本宿主兼容精简版）。
 * 为什么这样做：
 * 1. 只保留悬浮球、网络日志（SQLite + 控制台）与自定义扩展面板三项核心能力，不引入 VPN/FileProvider 等高版本依赖；
 * 2. 通过 ActivityLifecycleCallbacks 自动挂载悬浮球到 DecorView，免除 SYSTEM_ALERT_WINDOW 权限；
 * 3. 兼容 Tinker HotFixApplicationLike（宿主直接传入 getApplication() 即可完成初始化）。
 */
public final class ShowLog {

    private static final String FLOAT_VIEW_TAG = "SHOWLOG_FLOAT_VIEW_TAG";

    private static volatile Application sApplication;
    private static volatile ShowLogConfig sConfig;
    private static volatile boolean sEnabled = true;
    private static volatile boolean sLifecycleRegistered = false;
    private static volatile WeakReference<Activity> sCurrentActivityRef;

    private ShowLog() {
    }

    /**
     * 判断当前是否启用了日志调试监控（生产环境关闭时返回 false）。
     */
    public static boolean isEnabled() {
        return sEnabled;
    }

    /**
     * 动态设置是否启用日志调试监控。
     * 为什么这样做：关闭后拦截器零开销直通，悬浮球立即从当前页面隐去。
     */
    public static synchronized void setEnabled(boolean enabled) {
        sEnabled = enabled;
        if (!enabled) {
            if (sCurrentActivityRef != null) {
                Activity activity = sCurrentActivityRef.get();
                if (activity != null) {
                    detachFloatView(activity);
                }
            }
        } else {
            if (sConfig != null && sConfig.showFloatingView && sCurrentActivityRef != null) {
                Activity activity = sCurrentActivityRef.get();
                if (activity != null && !activity.isFinishing()) {
                    attachFloatView(activity);
                }
            }
        }
    }

    /**
     * 极简初始化（默认保留最新 10000 条日志，自动开启免权限悬浮球）。
     */
    public static void init(@NonNull Application application) {
        init(application, ShowLogConfig.defaultConfig());
    }

    /**
     * 自定义配置初始化。
     */
    public static synchronized void init(@NonNull Application application, @NonNull ShowLogConfig config) {
        if (application == null) {
            throw new IllegalArgumentException("Application cannot be null!");
        }
        if (config == null) {
            config = ShowLogConfig.defaultConfig();
        }

        sApplication = application;
        sConfig = config;
        sEnabled = config.enabled;

        // 1. 初始化双层网络日志仓储与 SQLite 数据库（重复调用时同步刷新配置）
        HttpLogRepository.initialize(application, config);

        // 2. 仅注册一次生命周期监听，避免重复调用 init() 导致重复挂载回调
        if (!sLifecycleRegistered) {
            sLifecycleRegistered = true;
            registerFloatingLifecycle(application);
        }
    }

    /**
     * 强契约网络日志上报入口（外部网络层实现 HttpLogPayload 传入，SDK 内部异步脱敏、截断、落盘与展示）。
     */
    public static void report(@NonNull HttpLogPayload payload) {
        if (!sEnabled || sApplication == null || payload == null) {
            return;
        }
        report(HttpLogRecord.fromPayload(payload, getConfig()));
    }

    /**
     * 直接上报构造好的网络日志记录。
     */
    public static void report(@NonNull HttpLogRecord record) {
        if (!sEnabled || sApplication == null || record == null) {
            return;
        }
        HttpLogRepository.getInstance().enqueueLog(record);
    }

    /**
     * 呼出 ShowLog 调试中枢（自动定位至上次浏览的 Tab）。
     */
    public static void show(@NonNull Activity activity) {
        if (!sEnabled || sApplication == null || activity == null || activity.isFinishing()) {
            return;
        }
        new ShowLogHubDialog(activity).show();
    }

    /**
     * 呼出 ShowLog 调试中枢并定位到指定 Tab（TAB_NETWORK / TAB_CUSTOM）。
     */
    public static void show(@NonNull Activity activity, int initialTab) {
        if (!sEnabled || sApplication == null || activity == null || activity.isFinishing()) {
            return;
        }
        new ShowLogHubDialog(activity, initialTab).show();
    }

    /**
     * 呼出网络日志控制台。
     */
    public static void showConsole(@NonNull Activity activity) {
        show(activity, ShowLogHubDialog.TAB_NETWORK);
    }

    /**
     * 呼出网络日志控制台。
     */
    public static void showNetworkLogs(@NonNull Activity activity) {
        show(activity, ShowLogHubDialog.TAB_NETWORK);
    }

    /**
     * 呼出自定义扩展面板。
     */
    public static void showCustomPanel(@NonNull Activity activity) {
        show(activity, ShowLogHubDialog.TAB_CUSTOM);
    }

    /**
     * 注册业务自定义扩展面板。
     */
    public static void registerCustomPanel(@Nullable String title, @NonNull CustomPanelProvider provider) {
        CustomPanelManager.getInstance().registerCustomPanel(title, provider);
    }

    /**
     * 注销业务自定义扩展面板。
     */
    public static void unregisterCustomPanel() {
        CustomPanelManager.getInstance().unregisterCustomPanel();
    }

    @Nullable
    public static Application getApplication() {
        return sApplication;
    }

    @NonNull
    public static ShowLogConfig getConfig() {
        return sConfig != null ? sConfig : ShowLogConfig.defaultConfig();
    }

    private static void registerFloatingLifecycle(@NonNull Application application) {
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(@NonNull Activity activity) {
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {
                sCurrentActivityRef = new WeakReference<>(activity);
                attachFloatView(activity);
            }

            @Override
            public void onActivityPaused(@NonNull Activity activity) {
                detachFloatView(activity);
                if (sCurrentActivityRef != null && sCurrentActivityRef.get() == activity) {
                    sCurrentActivityRef = null;
                }
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
                detachFloatView(activity);
                if (sCurrentActivityRef != null && sCurrentActivityRef.get() == activity) {
                    sCurrentActivityRef = null;
                }
            }
        });
    }

    private static void attachFloatView(@NonNull Activity activity) {
        try {
            ViewGroup decorView = (ViewGroup) activity.getWindow().getDecorView();
            if (!sEnabled || (sConfig != null && !sConfig.showFloatingView)) {
                detachFloatView(activity);
                return;
            }
            if (decorView.findViewWithTag(FLOAT_VIEW_TAG) == null) {
                HttpLogFloatView floatView = new HttpLogFloatView(activity);
                floatView.setTag(FLOAT_VIEW_TAG);
                decorView.addView(floatView);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void detachFloatView(@NonNull Activity activity) {
        try {
            ViewGroup decorView = (ViewGroup) activity.getWindow().getDecorView();
            HttpLogFloatView floatView = decorView.findViewWithTag(FLOAT_VIEW_TAG);
            if (floatView != null) {
                decorView.removeView(floatView);
            }
        } catch (Throwable ignored) {
        }
    }
}
