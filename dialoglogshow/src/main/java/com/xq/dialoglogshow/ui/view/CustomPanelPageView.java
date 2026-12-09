package com.xq.dialoglogshow.ui.view;

import android.app.Dialog;
import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.xq.dialoglogshow.R;
import com.xq.dialoglogshow.core.custom.CustomPanelManager;
import com.xq.dialoglogshow.core.custom.CustomPanelProvider;

/**
 * 自定义扩展面板承载视图。
 */
public final class CustomPanelPageView extends FrameLayout {

    private FrameLayout mContainerCustomContent;
    private ScrollView mScrollCustomEmptyGuide;

    @Nullable
    private Dialog mHostDialog;
    @Nullable
    private CustomPanelProvider mBoundProvider;
    @Nullable
    private CustomPanelManager.Registration mRegistration;

    private boolean mBinding;
    private boolean mReleasePending;

    public CustomPanelPageView(@NonNull Context context) {
        this(context, null);
    }

    public CustomPanelPageView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public CustomPanelPageView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        LayoutInflater.from(context).inflate(R.layout.show_layout_custom_panel, this, true);
        initViews();
    }

    private void initViews() {
        mContainerCustomContent = findViewById(R.id.container_custom_content);
        mScrollCustomEmptyGuide = findViewById(R.id.scroll_custom_empty_guide);
    }

    public void setHostDialog(@NonNull Dialog hostDialog) {
        mHostDialog = hostDialog;
    }

    public void setRegistration(@NonNull CustomPanelManager.Registration registration) {
        mRegistration = registration;
    }

    public void renderCustomContent() {
        CustomPanelManager.Registration registration = mRegistration;
        CustomPanelProvider provider = registration != null ? registration.provider : null;

        if (provider == null) {
            releaseBoundPanel();
            showEmptyGuide();
            return;
        }

        if (provider == mBoundProvider) {
            return;
        }

        if (mHostDialog == null) {
            releaseBoundPanel();
            showEmptyGuide();
            return;
        }

        releaseBoundPanel();
        mBoundProvider = provider;
        mContainerCustomContent.setVisibility(VISIBLE);
        mScrollCustomEmptyGuide.setVisibility(GONE);
        mBinding = true;
        try {
            provider.onCreateView(mContainerCustomContent, mHostDialog);
        } catch (Throwable e) {
            mBinding = false;
            mReleasePending = false;
            releaseBoundPanel();
            showLoadError(e);
            return;
        } finally {
            mBinding = false;
        }

        if (mReleasePending) {
            mReleasePending = false;
            release();
        }
    }

    public void release() {
        if (mBinding) {
            mReleasePending = true;
            return;
        }
        releaseBoundPanel();
        showEmptyGuide();
    }

    private void releaseBoundPanel() {
        CustomPanelProvider provider = mBoundProvider;
        mBoundProvider = null;
        if (provider != null) {
            try {
                provider.onDestroyView();
            } catch (Throwable ignored) {
            }
        }
        mContainerCustomContent.removeAllViews();
    }

    private void showEmptyGuide() {
        mContainerCustomContent.setVisibility(GONE);
        mScrollCustomEmptyGuide.setVisibility(VISIBLE);
    }

    private void showLoadError(@NonNull Throwable e) {
        TextView errorTv = new TextView(getContext());
        errorTv.setText(getContext().getString(R.string.showlog_custom_panel_load_error, safeMessage(e)));
        errorTv.setTextColor(ContextCompat.getColor(getContext(), R.color.showlog_status_error));
        errorTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.sp_13));
        int padding = getResources().getDimensionPixelSize(R.dimen.dp_16);
        errorTv.setPadding(padding, padding, padding, padding);

        mContainerCustomContent.addView(errorTv, new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        mContainerCustomContent.setVisibility(VISIBLE);
        mScrollCustomEmptyGuide.setVisibility(GONE);
    }

    @NonNull
    private String safeMessage(@NonNull Throwable e) {
        String message = e.getMessage();
        return message != null ? message : e.getClass().getSimpleName();
    }
}
