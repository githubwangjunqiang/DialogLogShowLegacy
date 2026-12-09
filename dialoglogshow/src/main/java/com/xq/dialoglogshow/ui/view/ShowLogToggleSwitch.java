package com.xq.dialoglogshow.ui.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.xq.dialoglogshow.R;

/**
 * 两态滑动开关。
 */
public final class ShowLogToggleSwitch extends FrameLayout {

    private static final long THUMB_ANIM_DURATION_MS = 160L;

    private final Drawable mThumbDrawable;
    private float mThumbFraction;

    @Nullable
    private ValueAnimator mThumbAnimator;

    private TextView mLeftText;
    private TextView mRightText;
    private boolean mChecked;
    private OnCheckedChangeListener mListener;

    public ShowLogToggleSwitch(@NonNull Context context) {
        this(context, null);
    }

    public ShowLogToggleSwitch(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ShowLogToggleSwitch(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mThumbDrawable = ContextCompat.getDrawable(context, R.drawable.bg_showlog_toggle_thumb);
        LayoutInflater.from(context).inflate(R.layout.show_view_toggle_switch, this, true);
        initViews();
    }

    private void initViews() {
        mLeftText = findViewById(R.id.toggle_left);
        mRightText = findViewById(R.id.toggle_right);

        mLeftText.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                setCheckedFromUser(false);
            }
        });
        mRightText.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                setCheckedFromUser(true);
            }
        });
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                setCheckedFromUser(!mChecked);
            }
        });
        setFocusable(true);

        updateLabelState();
    }

    public void setLabels(@NonNull CharSequence left, @NonNull CharSequence right) {
        mLeftText.setText(left);
        mRightText.setText(right);
    }

    public void setChecked(boolean checked, boolean animate) {
        if (mChecked == checked) {
            animateThumbTo(checked ? 1f : 0f, false);
            return;
        }
        mChecked = checked;
        animateThumbTo(checked ? 1f : 0f, animate);
        updateLabelState();
    }

    public boolean isChecked() {
        return mChecked;
    }

    public void setOnCheckedChangeListener(@Nullable OnCheckedChangeListener listener) {
        mListener = listener;
    }

    private void setCheckedFromUser(boolean checked) {
        if (mChecked == checked) {
            return;
        }
        mChecked = checked;
        animateThumbTo(checked ? 1f : 0f, true);
        updateLabelState();
        if (mListener != null) {
            mListener.onCheckedChanged(this, mChecked);
        }
    }

    private void animateThumbTo(float targetFraction, boolean animate) {
        cancelThumbAnimator();
        if (!animate || getWidth() == 0) {
            mThumbFraction = targetFraction;
            invalidate();
            return;
        }

        ValueAnimator animator = ValueAnimator.ofFloat(mThumbFraction, targetFraction);
        animator.setDuration(THUMB_ANIM_DURATION_MS);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                mThumbFraction = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        mThumbAnimator = animator;
        animator.start();
    }

    private void cancelThumbAnimator() {
        if (mThumbAnimator != null) {
            mThumbAnimator.cancel();
            mThumbAnimator = null;
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        drawThumb(canvas);
        super.dispatchDraw(canvas);
    }

    private void drawThumb(@NonNull Canvas canvas) {
        if (mThumbDrawable == null) {
            return;
        }
        int contentWidth = getWidth() - getPaddingLeft() - getPaddingRight();
        int contentHeight = getHeight() - getPaddingTop() - getPaddingBottom();
        if (contentWidth <= 0 || contentHeight <= 0) {
            return;
        }

        int thumbWidth = contentWidth / 2;
        int travel = contentWidth - thumbWidth;
        int offset = Math.round(travel * mThumbFraction);
        int left = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                ? getPaddingLeft() + travel - offset
                : getPaddingLeft() + offset;
        mThumbDrawable.setBounds(left, getPaddingTop(), left + thumbWidth,
                getPaddingTop() + contentHeight);
        mThumbDrawable.draw(canvas);
    }

    @Override
    public void onRtlPropertiesChanged(int layoutDirection) {
        super.onRtlPropertiesChanged(layoutDirection);
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelThumbAnimator();
        super.onDetachedFromWindow();
    }

    private void updateLabelState() {
        int selectedColor = ContextCompat.getColor(getContext(), R.color.showlog_text_on_accent);
        int normalColor = ContextCompat.getColor(getContext(), R.color.showlog_text_secondary);
        mLeftText.setTextColor(mChecked ? normalColor : selectedColor);
        mRightText.setTextColor(mChecked ? selectedColor : normalColor);
        mLeftText.setTypeface(null, mChecked ? Typeface.NORMAL : Typeface.BOLD);
        mRightText.setTypeface(null, mChecked ? Typeface.BOLD : Typeface.NORMAL);
    }

    public interface OnCheckedChangeListener {
        void onCheckedChanged(@NonNull ShowLogToggleSwitch view, boolean isChecked);
    }
}
