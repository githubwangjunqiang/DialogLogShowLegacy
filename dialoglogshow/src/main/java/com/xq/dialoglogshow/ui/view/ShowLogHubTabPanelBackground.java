package com.xq.dialoglogshow.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.xq.dialoglogshow.R;

/**
 * 主中枢 Tab 与内容面板的一体化背景。
 * 为什么这样做：使用单条 Path 联合绘制选中页签与内容面板轮廓，在连接处形成平滑内凹圆角。
 */
public final class ShowLogHubTabPanelBackground extends View {

    private static final float JOINT_EPSILON_PX = 0.5f;

    private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();

    private final float mPanelTop;
    private final float mTabCorner;
    private final float mJointCorner;
    private final float mBottomCorner;

    private float mSelectedTabLeft;
    private float mSelectedTabRight;

    public ShowLogHubTabPanelBackground(@NonNull Context context) {
        this(context, null);
    }

    public ShowLogHubTabPanelBackground(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ShowLogHubTabPanelBackground(@NonNull Context context,
                                        @Nullable AttributeSet attrs,
                                        int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mFillPaint.setStyle(Paint.Style.FILL);
        mFillPaint.setColor(ContextCompat.getColor(context, R.color.showlog_bg_surface));

        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(context.getResources().getDimension(R.dimen.dp_1));
        mStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        mStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        mStrokePaint.setColor(ContextCompat.getColor(context, R.color.showlog_bg_card_stroke));

        mPanelTop = context.getResources().getDimension(R.dimen.dp_36);
        mTabCorner = context.getResources().getDimension(R.dimen.dp_10);
        mJointCorner = context.getResources().getDimension(R.dimen.dp_6);
        mBottomCorner = context.getResources().getDimension(R.dimen.dp_12);
    }

    public void setSelectedTab(float tabLeft, float tabRight) {
        float safeLeft = Math.max(0f, Math.min(tabLeft, getWidth()));
        float safeRight = Math.max(safeLeft, Math.min(tabRight, getWidth()));
        if (mSelectedTabLeft == safeLeft && mSelectedTabRight == safeRight) {
            return;
        }
        mSelectedTabLeft = safeLeft;
        mSelectedTabRight = safeRight;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        buildJointPath(width, height);
        canvas.drawPath(mPath, mFillPaint);
        canvas.drawPath(mPath, mStrokePaint);
    }

    private void buildJointPath(int width, int height) {
        float strokeInset = mStrokePaint.getStrokeWidth() / 2f;
        float left = strokeInset;
        float right = width - strokeInset;
        float bottom = height - strokeInset;
        float panelTop = mPanelTop;
        float tabTop = strokeInset;
        float tabCorner = mTabCorner;
        float jointCorner = mJointCorner;
        float bottomCorner = mBottomCorner;

        float tabLeft = Math.max(left, Math.min(mSelectedTabLeft, right));
        float tabRight = Math.max(tabLeft, Math.min(mSelectedTabRight, right));

        mPath.reset();
        mPath.moveTo(left, panelTop);

        boolean hasLeftJoint = tabLeft > left + JOINT_EPSILON_PX;
        if (hasLeftJoint) {
            float jointStart = Math.max(left, tabLeft - jointCorner);
            mPath.lineTo(jointStart, panelTop);
            if (tabLeft > jointStart + JOINT_EPSILON_PX) {
                mPath.quadTo(tabLeft, panelTop, tabLeft, panelTop - jointCorner);
            } else {
                mPath.lineTo(tabLeft, panelTop - jointCorner);
            }
            mPath.lineTo(tabLeft, tabTop + tabCorner);
        } else {
            mPath.lineTo(left, tabTop + tabCorner);
        }

        mPath.quadTo(tabLeft, tabTop, tabLeft + tabCorner, tabTop);
        mPath.lineTo(tabRight - tabCorner, tabTop);
        mPath.quadTo(tabRight, tabTop, tabRight, tabTop + tabCorner);

        boolean hasRightJoint = tabRight < right - JOINT_EPSILON_PX;
        if (hasRightJoint) {
            mPath.lineTo(tabRight, panelTop - jointCorner);
            float jointEnd = Math.min(right, tabRight + jointCorner);
            if (jointEnd > tabRight + JOINT_EPSILON_PX) {
                mPath.quadTo(tabRight, panelTop, jointEnd, panelTop);
            } else {
                mPath.lineTo(jointEnd, panelTop);
            }
            mPath.lineTo(right, panelTop);
        } else {
            mPath.lineTo(right, panelTop);
        }

        mPath.lineTo(right, bottom - bottomCorner);
        mPath.quadTo(right, bottom, right - bottomCorner, bottom);
        mPath.lineTo(left + bottomCorner, bottom);
        mPath.quadTo(left, bottom, left, bottom - bottomCorner);
        mPath.close();
    }

    @Override
    public void onRtlPropertiesChanged(int layoutDirection) {
        super.onRtlPropertiesChanged(layoutDirection);
        invalidate();
    }
}
