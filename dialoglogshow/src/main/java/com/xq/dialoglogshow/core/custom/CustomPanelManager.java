package com.xq.dialoglogshow.core.custom;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 自定义扩展面板管理器。
 */
public final class CustomPanelManager {

    private static volatile CustomPanelManager sInstance;

    private volatile Registration mRegistration = new Registration("自定义扩展", null);

    private CustomPanelManager() {
    }

    @NonNull
    public static CustomPanelManager getInstance() {
        if (sInstance == null) {
            synchronized (CustomPanelManager.class) {
                if (sInstance == null) {
                    sInstance = new CustomPanelManager();
                }
            }
        }
        return sInstance;
    }

    public synchronized void registerCustomPanel(@Nullable String title, @NonNull CustomPanelProvider provider) {
        Registration current = mRegistration;
        String resolvedTitle = title != null && !title.trim().isEmpty()
                ? title.trim()
                : current.title;
        mRegistration = new Registration(resolvedTitle, provider);
    }

    public synchronized void unregisterCustomPanel() {
        mRegistration = new Registration("自定义扩展", null);
    }

    @NonNull
    public Registration getRegistration() {
        return mRegistration;
    }

    public boolean hasCustomPanel() {
        return mRegistration.provider != null;
    }

    public static final class Registration {
        @NonNull
        public final String title;
        @Nullable
        public final CustomPanelProvider provider;

        private Registration(@NonNull String title, @Nullable CustomPanelProvider provider) {
            this.title = title;
            this.provider = provider;
        }
    }
}
