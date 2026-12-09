package com.xq.dialoglogshow.ui.dialog;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.TouchDelegate;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.xq.dialoglogshow.R;
import com.xq.dialoglogshow.core.custom.CustomPanelManager;
import com.xq.dialoglogshow.ui.view.CustomPanelPageView;
import com.xq.dialoglogshow.ui.view.HttpLogConsoleView;
import com.xq.dialoglogshow.ui.view.ShowLogHubTabPanelBackground;

/**
 * ShowLog 统一调试中枢主弹窗（老版本兼容精简版）。
 * 为什么这样做：
 * 1. 只保留「🌐 网络日志」与「🧩 自定义扩展」两个核心 Tab；
 * 2. 用原生 FrameLayout 替代 ViewPager2 切换页面，彻底移除 viewpager2 依赖并避免拉高 RecyclerView 版本；
 * 3. 关闭挂钩和矢量图标通过 AppCompatResources.getDrawable() 加载，兼容 API 19。
 */
public final class ShowLogHubDialog extends Dialog {

    public static final int TAB_NETWORK = 0;
    public static final int TAB_CUSTOM = 1;

    private static final int TAB_COUNT = 2;
    private static final long THROTTLE_MS = 350L;
    private static int sLastSelectedTab = TAB_NETWORK;

    private long mLastClickTime = 0L;
    private final int mInitialTab;
    private int mCurrentTab;
    private final CustomPanelManager.Registration mCustomPanelRegistration;

    private TextView mTabHubNetwork;
    private TextView mTabHubCustom;
    private HorizontalScrollView mTabScrollView;
    private FrameLayout mContainerPages;
    private ShowLogHubTabPanelBackground mTabPanelBackground;

    private HttpLogConsoleView mNetworkView;
    private CustomPanelPageView mCustomView;

    public ShowLogHubDialog(@NonNull Context context) {
        this(context, sLastSelectedTab);
    }

    public ShowLogHubDialog(@NonNull Context context, int initialTab) {
        super(context);
        this.mInitialTab = (initialTab >= TAB_NETWORK && initialTab < TAB_COUNT) ? initialTab : TAB_NETWORK;
        this.mCurrentTab = this.mInitialTab;
        sLastSelectedTab = this.mInitialTab;
        this.mCustomPanelRegistration = CustomPanelManager.getInstance().getRegistration();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.show_dialog_hub);

        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getContext().getResources().getDisplayMetrics().widthPixels * 0.96);
            params.height = (int) (getContext().getResources().getDisplayMetrics().heightPixels * 0.90);
            window.setAttributes(params);
        }

        initViews();
        setupPages();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mCustomView != null && mCurrentTab == TAB_CUSTOM) {
            mCustomView.renderCustomContent();
        }
    }

    @Override
    public void dismiss() {
        if (mCustomView != null) {
            mCustomView.release();
        }
        super.dismiss();
    }

    private void initViews() {
        mTabHubNetwork = findViewById(R.id.tab_hub_network);
        mTabHubCustom = findViewById(R.id.tab_hub_custom);
        mTabScrollView = findViewById(R.id.scroll_hub_tab_bar);
        mContainerPages = findViewById(R.id.container_hub_pages);
        mTabPanelBackground = findViewById(R.id.v_tab_panel_background);

        mTabScrollView.getViewTreeObserver().addOnScrollChangedListener(new ViewTreeObserver.OnScrollChangedListener() {
            @Override
            public void onScrollChanged() {
                TextView selectedTab = getTabAt(mCurrentTab);
                if (selectedTab != null && selectedTab.getWidth() > 0) {
                    updateSelectedTabOutline(selectedTab);
                }
            }
        });

        // 通过 AppCompatResources 安全加载矢量背景与关闭图标，兼容 API 19。
        View closeHook = findViewById(R.id.btn_close_hub_container);
        Drawable hookBg = AppCompatResources.getDrawable(getContext(), R.drawable.bg_showlog_close_hook);
        if (hookBg != null) {
            closeHook.setBackground(hookBg);
        }
        ImageView closeIcon = findViewById(R.id.btn_close_hub);
        Drawable closeDrawable = AppCompatResources.getDrawable(getContext(), R.drawable.ic_showlog_close);
        if (closeDrawable != null) {
            Drawable tinted = DrawableCompat.wrap(closeDrawable.mutate());
            DrawableCompat.setTint(tinted, ContextCompat.getColor(getContext(), R.color.showlog_status_5xx));
            closeIcon.setImageDrawable(tinted);
        }

        closeHook.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        expandCloseHookTouchArea(closeHook);

        String customTitle = mCustomPanelRegistration.title;
        if (customTitle != null && !customTitle.isEmpty()) {
            mTabHubCustom.setText(customTitle.startsWith("🧩") ? customTitle : ("🧩 " + customTitle));
        }

        mTabHubNetwork.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled() || mCurrentTab == TAB_NETWORK) return;
                selectTab(TAB_NETWORK);
            }
        });

        mTabHubCustom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled() || mCurrentTab == TAB_CUSTOM) return;
                selectTab(TAB_CUSTOM);
            }
        });
    }

    private void setupPages() {
        mNetworkView = new HttpLogConsoleView(getContext());
        mCustomView = new CustomPanelPageView(getContext());
        mCustomView.setRegistration(mCustomPanelRegistration);
        mCustomView.setHostDialog(this);

        FrameLayout.LayoutParams matchParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        mContainerPages.removeAllViews();
        mContainerPages.addView(mNetworkView, matchParams);
        mContainerPages.addView(mCustomView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        selectTab(mInitialTab);
    }

    private void selectTab(int position) {
        mCurrentTab = position;
        sLastSelectedTab = position;

        mNetworkView.setVisibility(position == TAB_NETWORK ? View.VISIBLE : View.GONE);
        mCustomView.setVisibility(position == TAB_CUSTOM ? View.VISIBLE : View.GONE);

        if (position == TAB_CUSTOM) {
            mCustomView.renderCustomContent();
        }

        updateSegmentedTabsUI(position);
    }

    private void updateSegmentedTabsUI(int selectedPosition) {
        resetTab(mTabHubNetwork);
        resetTab(mTabHubCustom);

        if (selectedPosition == TAB_NETWORK) {
            highlightTab(mTabHubNetwork);
        } else {
            highlightTab(mTabHubCustom);
        }

        if (mTabPanelBackground != null) {
            mTabScrollView.post(new Runnable() {
                @Override
                public void run() {
                    final TextView selectedTab = getTabAt(mCurrentTab);
                    if (selectedTab == null || selectedTab.getVisibility() != View.VISIBLE) {
                        return;
                    }
                    selectedTab.requestRectangleOnScreen(
                            new Rect(0, 0, selectedTab.getWidth(), selectedTab.getHeight()), true);
                    selectedTab.post(new Runnable() {
                        @Override
                        public void run() {
                            updateSelectedTabOutline(selectedTab);
                        }
                    });
                }
            });
        }
    }

    @Nullable
    private TextView getTabAt(int position) {
        if (position == TAB_NETWORK) {
            return mTabHubNetwork;
        } else if (position == TAB_CUSTOM) {
            return mTabHubCustom;
        }
        return null;
    }

    private void updateSelectedTabOutline(@NonNull TextView selectedTab) {
        if (mTabPanelBackground.getWidth() <= 0) {
            return;
        }
        int[] tabLocation = new int[2];
        int[] backgroundLocation = new int[2];
        selectedTab.getLocationOnScreen(tabLocation);
        mTabPanelBackground.getLocationOnScreen(backgroundLocation);
        float tabLeft = tabLocation[0] - backgroundLocation[0];
        float tabRight = tabLeft + selectedTab.getWidth();
        mTabPanelBackground.setSelectedTab(tabLeft, tabRight);
    }

    private void resetTab(TextView tab) {
        tab.setBackgroundResource(0);
        tab.setTextColor(ContextCompat.getColor(getContext(), R.color.showlog_text_secondary));
        tab.setTypeface(null, Typeface.NORMAL);
    }

    private void highlightTab(TextView tab) {
        tab.setBackgroundResource(0);
        tab.setTextColor(ContextCompat.getColor(getContext(), R.color.showlog_action_btn));
        tab.setTypeface(null, Typeface.BOLD);
    }

    private void expandCloseHookTouchArea(@NonNull final View hook) {
        final View root = findViewById(R.id.root_hub);
        if (root == null) {
            return;
        }
        root.post(new Runnable() {
            @Override
            public void run() {
                Rect hitRect = new Rect();
                hook.getHitRect(hitRect);
                int expandHorizontal = dpToPx(6);
                int expandBottom = dpToPx(8);
                hitRect.inset(-expandHorizontal, 0);
                hitRect.bottom += expandBottom;
                root.setTouchDelegate(new TouchDelegate(hitRect, hook));
            }
        });
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getContext().getResources().getDisplayMetrics().density);
    }

    private boolean isThrottled() {
        long now = System.currentTimeMillis();
        if (now - mLastClickTime < THROTTLE_MS) {
            return true;
        }
        mLastClickTime = now;
        return false;
    }
}
