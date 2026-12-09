package com.xq.dialoglogshow.core.custom;

import android.app.Dialog;
import android.view.ViewGroup;

import androidx.annotation.NonNull;

/**
 * 自定义扩展面板提供者接口。
 * 为什么不使用 default 方法：避免老项目 AGP 3.5.4 + Booster ASM 6.0 对接口静态桥接合成类（$-CC）的潜在兼容风险。
 */
public interface CustomPanelProvider {

    /**
     * 在 SDK 提供的承载父布局中填充业务自定义 UI。
     *
     * @param parent SDK 提供的承载父布局
     * @param dialog 当前 ShowLog 调试弹框对象，业务方可调用 dismiss() 关闭弹框
     */
    void onCreateView(@NonNull ViewGroup parent, @NonNull Dialog dialog);

    /**
     * 面板销毁或调试弹框关闭时的清理回调，用于释放监听器、定时器或请求。
     */
    void onDestroyView();
}
