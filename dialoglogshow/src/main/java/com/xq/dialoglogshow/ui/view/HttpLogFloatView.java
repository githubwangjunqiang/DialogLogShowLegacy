package com.xq.dialoglogshow.ui.view;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.xq.dialoglogshow.ShowLog;

/**
 * 免权限轻量拖拽悬浮球。
 * 为什么这样做：挂载到当前 Activity 的 DecorView，免除 SYSTEM_ALERT_WINDOW 权限，支持边界钳制、松手贴边与跨页面位置记忆。
 */
public final class HttpLogFloatView extends FrameLayout {

    private static final int FLOAT_SIZE_DP = 52;
    private static final int EDGE_MARGIN_DP = 8;
    private static final int BOTTOM_SAFE_MARGIN_DP = 16;
    private static final long CLICK_THRESHOLD_MS = 400L;
    private static final float MOVE_THRESHOLD_PX = 30f;

    // 跨 Activity 记忆悬浮球贴边方向与纵向比例，避免切页面重置回角落。
    private static boolean sHasSavedPosition = false;
    private static boolean sSavedOnLeft = false;
    private static float sSavedYRatio = 0.75f;

    private float mDownRawX;
    private float mDownRawY;
    private float mTouchStartX;
    private float mTouchStartY;
    private long mDownTime;
    private boolean mPositionRestored = false;

    public HttpLogFloatView(@NonNull Context context) {
        super(context);
        init();
    }

    private void init() {
        int sizePx = dp2px(getContext(), FLOAT_SIZE_DP);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(sizePx, sizePx);
        params.gravity = Gravity.BOTTOM | Gravity.END;
        params.setMargins(0, 0, dp2px(getContext(), 16), dp2px(getContext(), 100));
        setLayoutParams(params);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#E622262C"));
        bg.setStroke(dp2px(getContext(), 1.5f), Color.parseColor("#7EB2D9"));
        setBackground(bg);

        setClickable(true);
        setFocusable(false);

        TextView tv = new TextView(getContext());
        tv.setText("LOG");
        tv.setTextColor(Color.parseColor("#7EB2D9"));
        tv.setTextSize(13);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setClickable(false);
        tv.setFocusable(false);

        FrameLayout.LayoutParams tvParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        addView(tv, tvParams);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (!mPositionRestored && sHasSavedPosition && getWidth() > 0 && getHeight() > 0) {
            mPositionRestored = true;
            restoreSavedPosition();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float rawX = event.getRawX();
        float rawY = event.getRawY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                animate().cancel();
                mDownTime = System.currentTimeMillis();
                mDownRawX = rawX;
                mDownRawY = rawY;
                mTouchStartX = getX() - rawX;
                mTouchStartY = getY() - rawY;
                return true;

            case MotionEvent.ACTION_MOVE:
                setX(clampX(rawX + mTouchStartX));
                setY(clampY(rawY + mTouchStartY));
                return true;

            case MotionEvent.ACTION_UP:
                long duration = System.currentTimeMillis() - mDownTime;
                float dx = Math.abs(rawX - mDownRawX);
                float dy = Math.abs(rawY - mDownRawY);
                if (duration < CLICK_THRESHOLD_MS && dx < MOVE_THRESHOLD_PX && dy < MOVE_THRESHOLD_PX) {
                    performClick();
                } else {
                    autoSnapToEdge();
                }
                return true;

            case MotionEvent.ACTION_CANCEL:
                autoSnapToEdge();
                return true;

            default:
                break;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        Activity activity = findActivity(getContext());
        if (activity != null) {
            ShowLog.show(activity);
        }
        return true;
    }

    @Nullable
    private static Activity findActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private void restoreSavedPosition() {
        int parentWidth = getContainerWidth();
        int edgeMargin = dp2px(getContext(), EDGE_MARGIN_DP);
        float targetX = sSavedOnLeft
                ? edgeMargin
                : Math.max(edgeMargin, parentWidth - getWidth() - edgeMargin);

        float minY = getMinY();
        float maxY = getMaxY();
        float targetY = minY + Math.max(0f, maxY - minY) * clampRatio(sSavedYRatio);

        setX(targetX);
        setY(targetY);
    }

    private void autoSnapToEdge() {
        int parentWidth = getContainerWidth();
        int edgeMargin = dp2px(getContext(), EDGE_MARGIN_DP);
        boolean snapLeft = (getX() + getWidth() / 2f < parentWidth / 2f);
        float targetX = snapLeft
                ? edgeMargin
                : Math.max(edgeMargin, parentWidth - getWidth() - edgeMargin);
        float targetY = clampY(getY());

        float minY = getMinY();
        float maxY = getMaxY();
        float spanY = maxY - minY;
        sSavedOnLeft = snapLeft;
        sSavedYRatio = spanY > 0f ? clampRatio((targetY - minY) / spanY) : 0f;
        sHasSavedPosition = true;

        animate().x(targetX).y(targetY).setDuration(200).start();
    }

    private float clampX(float x) {
        float maxX = Math.max(0f, getContainerWidth() - getWidth());
        return Math.max(0f, Math.min(x, maxX));
    }

    private float clampY(float y) {
        float minY = getMinY();
        float maxY = getMaxY();
        return Math.max(minY, Math.min(y, maxY));
    }

    private float getMinY() {
        return getStatusBarHeight(getContext()) + dp2px(getContext(), 4);
    }

    private float getMaxY() {
        float minY = getMinY();
        int parentHeight = getContainerHeight();
        return Math.max(minY, parentHeight - getHeight() - dp2px(getContext(), BOTTOM_SAFE_MARGIN_DP));
    }

    private int getContainerWidth() {
        if (getParent() instanceof View) {
            int w = ((View) getParent()).getWidth();
            if (w > 0) {
                return w;
            }
        }
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int getContainerHeight() {
        if (getParent() instanceof View) {
            int h = ((View) getParent()).getHeight();
            if (h > 0) {
                return h;
            }
        }
        return getResources().getDisplayMetrics().heightPixels;
    }

    private static int getStatusBarHeight(@NonNull Context context) {
        int resId = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (resId > 0) {
            return context.getResources().getDimensionPixelSize(resId);
        }
        return dp2px(context, 24);
    }

    private static float clampRatio(float ratio) {
        return Math.max(0f, Math.min(ratio, 1f));
    }

    private static int dp2px(@NonNull Context context, float dp) {
        float scale = context.getResources().getDisplayMetrics().density;
        return (int) (dp * scale + 0.5f);
    }
}
