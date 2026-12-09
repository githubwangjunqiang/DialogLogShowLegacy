package com.xq.dialoglogshow.ui.dialog;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.xq.dialoglogshow.R;

/**
 * 网络日志关键字搜索弹框。
 */
public final class SearchKeywordDialog extends Dialog {

    public interface OnSearchActionListener {
        void onConfirm(@NonNull String keyword);

        void onClear();

        void onCancel();
    }

    private final String mInitialKeyword;
    private final OnSearchActionListener mListener;
    private boolean mActionDispatched;

    public SearchKeywordDialog(@NonNull Context context,
                               @Nullable String initialKeyword,
                               @Nullable OnSearchActionListener listener) {
        super(context);
        mInitialKeyword = initialKeyword != null ? initialKeyword : "";
        mListener = listener;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.show_dialog_search_keyword);

        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getContext().getResources().getDisplayMetrics().widthPixels * 0.88);
            window.setAttributes(params);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        final EditText input = findViewById(R.id.et_search_keyword_input);
        input.setText(mInitialKeyword);
        input.setSelection(input.getText().length());
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    confirm(input);
                    return true;
                }
                return false;
            }
        });

        findViewById(R.id.btn_search_confirm).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirm(input);
            }
        });
        findViewById(R.id.btn_search_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!beginAction()) {
                    return;
                }
                dismiss();
                if (mListener != null) {
                    mListener.onClear();
                }
            }
        });
        findViewById(R.id.btn_search_cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!beginAction()) {
                    return;
                }
                dismiss();
                if (mListener != null) {
                    mListener.onCancel();
                }
            }
        });

        input.post(new Runnable() {
            @Override
            public void run() {
                input.requestFocus();
                InputMethodManager imm = (InputMethodManager) getContext()
                        .getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                }
            }
        });
    }

    private void confirm(@NonNull EditText input) {
        if (!beginAction()) {
            return;
        }
        String keyword = input.getText() != null ? input.getText().toString().trim() : "";
        dismiss();
        if (mListener != null) {
            mListener.onConfirm(keyword);
        }
    }

    private boolean beginAction() {
        if (mActionDispatched) {
            return false;
        }
        mActionDispatched = true;
        return true;
    }
}
