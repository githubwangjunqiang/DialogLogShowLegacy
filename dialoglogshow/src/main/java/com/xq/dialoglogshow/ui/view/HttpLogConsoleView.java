package com.xq.dialoglogshow.ui.view;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.DatePicker;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.xq.dialoglogshow.R;
import com.xq.dialoglogshow.core.model.HttpLogGroupItem;
import com.xq.dialoglogshow.core.model.HttpLogRecord;
import com.xq.dialoglogshow.core.repository.HttpLogRepository;
import com.xq.dialoglogshow.ui.adapter.HttpLogFlatAdapter;
import com.xq.dialoglogshow.ui.adapter.HttpLogGroupAdapter;
import com.xq.dialoglogshow.ui.dialog.SearchKeywordDialog;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 网络日志调试控制台主视图组件。
 */
public final class HttpLogConsoleView extends FrameLayout implements HttpLogRepository.OnNewLogListener {

    private static final long THROTTLE_MS = 350L;
    private long mLastClickTime = 0L;

    private static final int FILTER_ALL = 0;
    private static final int FILTER_2XX = 1;
    private static final int FILTER_ERROR = 2;

    private final Calendar mCurrentCalendar = Calendar.getInstance();
    private final SimpleDateFormat mDateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    private boolean mIsSortAsc = false;
    private boolean mIsGroupMode = false;
    private int mCurrentFilter = FILTER_ALL;
    private String mSearchKeyword = "";
    private int mQueryGeneration;

    private final List<HttpLogRecord> mRawList = new ArrayList<>();
    private final List<HttpLogRecord> mFilteredList = new ArrayList<>();

    private HttpLogFlatAdapter mFlatAdapter;
    private HttpLogGroupAdapter mGroupAdapter;

    private TextView mTvCurrentDate;
    private ShowLogToggleSwitch mViewModeSwitch;
    private ShowLogToggleSwitch mSortSwitch;
    private ImageView mBtnSearch;
    private TextView mTvSearchKeyword;
    private TextView mTabFilterAll;
    private TextView mTabFilter2xx;
    private TextView mTabFilterError;
    private RecyclerView mRvLogs;
    private ProgressBar mPbLoading;
    private TextView mTvEmptyView;

    public HttpLogConsoleView(@NonNull Context context) {
        this(context, null);
    }

    public HttpLogConsoleView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HttpLogConsoleView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        LayoutInflater.from(context).inflate(R.layout.show_layout_http_log_console, this, true);
        initViews();
        setupAdapters();
        loadDataForCurrentDay();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        HttpLogRepository.getInstance().registerNewLogListener(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        HttpLogRepository.getInstance().unregisterNewLogListener(this);
    }

    private void initViews() {
        ImageView btnDatePrev = findViewById(R.id.btn_date_prev);
        ImageView btnDateNext = findViewById(R.id.btn_date_next);
        mTvCurrentDate = findViewById(R.id.tv_current_date);
        mViewModeSwitch = findViewById(R.id.btn_view_mode_switch);
        mSortSwitch = findViewById(R.id.btn_sort_switch);
        mBtnSearch = findViewById(R.id.btn_search);
        mTvSearchKeyword = findViewById(R.id.tv_search_keyword);
        mTabFilterAll = findViewById(R.id.tab_filter_all);
        mTabFilter2xx = findViewById(R.id.tab_filter_2xx);
        mTabFilterError = findViewById(R.id.tab_filter_error);
        mRvLogs = findViewById(R.id.rv_http_logs);
        mPbLoading = findViewById(R.id.pb_loading);
        mTvEmptyView = findViewById(R.id.tv_empty_view);

        // 通过 AppCompatResources 加载矢量图标，兼容 API 19。
        btnDatePrev.setImageDrawable(AppCompatResources.getDrawable(getContext(), R.drawable.ic_showlog_triangle_left));
        btnDateNext.setImageDrawable(AppCompatResources.getDrawable(getContext(), R.drawable.ic_showlog_triangle_right));
        mBtnSearch.setImageDrawable(AppCompatResources.getDrawable(getContext(), R.drawable.ic_showlog_search));

        findViewById(R.id.btn_action_clear).setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled()) return;
                showClearOptionDialog();
            }
        });

        btnDatePrev.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled()) return;
                mCurrentCalendar.add(Calendar.DAY_OF_MONTH, -1);
                loadDataForCurrentDay();
            }
        });

        btnDateNext.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled()) return;
                mCurrentCalendar.add(Calendar.DAY_OF_MONTH, 1);
                loadDataForCurrentDay();
            }
        });

        mTvCurrentDate.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled()) return;
                showDatePicker();
            }
        });

        mViewModeSwitch.setLabels(
                getContext().getString(R.string.showlog_view_flat_short),
                getContext().getString(R.string.showlog_group));
        mViewModeSwitch.setChecked(false, false);
        mViewModeSwitch.setOnCheckedChangeListener(new ShowLogToggleSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(@NonNull ShowLogToggleSwitch view, boolean isChecked) {
                if (mIsGroupMode == isChecked) return;
                mIsGroupMode = isChecked;
                applyFilterAndRender();
            }
        });

        mSortSwitch.setLabels(
                getContext().getString(R.string.showlog_sort_desc),
                getContext().getString(R.string.showlog_sort_asc));
        mSortSwitch.setChecked(false, false);
        mSortSwitch.setOnCheckedChangeListener(new ShowLogToggleSwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(@NonNull ShowLogToggleSwitch view, boolean isChecked) {
                if (mIsSortAsc == isChecked) return;
                mIsSortAsc = isChecked;
                loadDataForCurrentDay();
            }
        });

        mBtnSearch.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled()) return;
                showSearchDialog();
            }
        });

        mTvSearchKeyword.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled()) return;
                showSearchDialog();
            }
        });

        mTabFilterAll.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled() || mCurrentFilter == FILTER_ALL) return;
                mCurrentFilter = FILTER_ALL;
                applyFilterAndRender();
            }
        });

        mTabFilter2xx.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled() || mCurrentFilter == FILTER_2XX) return;
                mCurrentFilter = FILTER_2XX;
                applyFilterAndRender();
            }
        });

        mTabFilterError.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isThrottled() || mCurrentFilter == FILTER_ERROR) return;
                mCurrentFilter = FILTER_ERROR;
                applyFilterAndRender();
            }
        });

        updateFilterTabsUI(0, 0, 0);
    }

    private void setupAdapters() {
        mFlatAdapter = new HttpLogFlatAdapter();
        mGroupAdapter = new HttpLogGroupAdapter();
        mRvLogs.setLayoutManager(new LinearLayoutManager(getContext()));
        mRvLogs.setAdapter(mFlatAdapter);

        mFlatAdapter.setOnItemLongClickListener(new HttpLogFlatAdapter.OnItemLongClickListener() {
            @Override
            public void onItemLongClick(@NonNull View view, @NonNull HttpLogRecord record, int position) {
                showDeleteSingleDialog(record);
            }
        });

        mGroupAdapter.setOnGroupLongClickListener(new HttpLogGroupAdapter.OnGroupLongClickListener() {
            @Override
            public void onGroupLongClick(@NonNull View view, @NonNull HttpLogGroupItem group, int position) {
                showDeleteGroupDialog(group);
            }
        });

        mGroupAdapter.setOnChildLongClickListener(new HttpLogFlatAdapter.OnItemLongClickListener() {
            @Override
            public void onItemLongClick(@NonNull View view, @NonNull HttpLogRecord record, int position) {
                showDeleteSingleDialog(record);
            }
        });
    }

    public void reload() {
        loadDataForCurrentDay();
    }

    private void loadDataForCurrentDay() {
        updateDateTitle();
        mPbLoading.setVisibility(View.VISIBLE);
        mTvEmptyView.setVisibility(View.GONE);

        final int generation = ++mQueryGeneration;
        long[] range = getDayRange(mCurrentCalendar);
        HttpLogRepository.getInstance().queryLogsAsync(range[0], range[1], mIsSortAsc, new HttpLogRepository.QueryCallback() {
            @Override
            public void onSuccess(@NonNull final List<HttpLogRecord> records) {
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (generation != mQueryGeneration) {
                            return;
                        }
                        mPbLoading.setVisibility(View.GONE);
                        mRawList.clear();
                        mRawList.addAll(records);
                        applyFilterAndRender();
                    }
                });
            }

            @Override
            public void onError(@NonNull final Throwable throwable) {
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (generation != mQueryGeneration) {
                            return;
                        }
                        mPbLoading.setVisibility(View.GONE);
                        Toast.makeText(getContext(), "加载日志异常: " + throwable.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void updateDateTitle() {
        Calendar today = Calendar.getInstance();
        boolean isToday = today.get(Calendar.YEAR) == mCurrentCalendar.get(Calendar.YEAR)
                && today.get(Calendar.DAY_OF_YEAR) == mCurrentCalendar.get(Calendar.DAY_OF_YEAR);

        String dateStr = mDateFormat.format(mCurrentCalendar.getTime());
        mTvCurrentDate.setText(getContext().getString(
                isToday ? R.string.showlog_date_today : R.string.showlog_date_selected, dateStr));
    }

    private void applyFilterAndRender() {
        mFilteredList.clear();
        int matchedTotal = 0;
        int successCount = 0;
        int failedCount = 0;
        String lowerKeyword = mSearchKeyword.toLowerCase(Locale.ROOT);

        for (HttpLogRecord record : mRawList) {
            if (!matchesSearchKeyword(record, lowerKeyword)) {
                continue;
            }

            boolean isSuccess = record.success;
            matchedTotal++;
            if (isSuccess) {
                successCount++;
            } else {
                failedCount++;
            }

            if (mCurrentFilter == FILTER_2XX && !isSuccess) {
                continue;
            }
            if (mCurrentFilter == FILTER_ERROR && isSuccess) {
                continue;
            }
            mFilteredList.add(record);
        }

        updateFilterTabsUI(matchedTotal, successCount, failedCount);
        updateSearchKeywordChip();

        if (mFilteredList.isEmpty()) {
            boolean hasActiveFilter = !mSearchKeyword.isEmpty() || mCurrentFilter != FILTER_ALL;
            mTvEmptyView.setText(hasActiveFilter
                    ? R.string.showlog_empty_filter_tip : R.string.showlog_empty_tip);
            mTvEmptyView.setVisibility(View.VISIBLE);
            mRvLogs.setVisibility(View.GONE);
            return;
        }

        mTvEmptyView.setVisibility(View.GONE);
        mRvLogs.setVisibility(View.VISIBLE);

        if (mIsGroupMode) {
            mRvLogs.setAdapter(mGroupAdapter);
            mGroupAdapter.setData(buildGroups(mFilteredList));
        } else {
            mRvLogs.setAdapter(mFlatAdapter);
            mFlatAdapter.setData(mFilteredList);
        }
    }

    private static boolean matchesSearchKeyword(@NonNull HttpLogRecord record, @NonNull String lowerKeyword) {
        if (lowerKeyword.isEmpty()) {
            return true;
        }
        boolean matchUrl = record.url != null && record.url.toLowerCase(Locale.ROOT).contains(lowerKeyword);
        boolean matchHost = record.host != null && record.host.toLowerCase(Locale.ROOT).contains(lowerKeyword);
        boolean matchPath = record.path != null && record.path.toLowerCase(Locale.ROOT).contains(lowerKeyword);
        boolean matchStatus = String.valueOf(record.statusCode).contains(lowerKeyword);
        boolean matchMsg = record.message != null && record.message.toLowerCase(Locale.ROOT).contains(lowerKeyword);
        return matchUrl || matchHost || matchPath || matchStatus || matchMsg;
    }

    private void updateFilterTabsUI(int total, int success, int error) {
        mTabFilterAll.setText(getContext().getString(R.string.showlog_filter_all_count, total));
        mTabFilter2xx.setText(getContext().getString(R.string.showlog_filter_success_count, success));
        mTabFilterError.setText(getContext().getString(R.string.showlog_filter_failure_count, error));

        mTabFilterAll.setBackgroundResource(0);
        mTabFilterAll.setTextColor(ContextCompat.getColor(getContext(), R.color.showlog_text_secondary));
        mTabFilterAll.setTypeface(null, Typeface.NORMAL);

        mTabFilter2xx.setBackgroundResource(0);
        mTabFilter2xx.setTextColor(ContextCompat.getColor(getContext(), R.color.showlog_text_secondary));
        mTabFilter2xx.setTypeface(null, Typeface.NORMAL);

        mTabFilterError.setBackgroundResource(0);
        mTabFilterError.setTextColor(error > 0
                ? ContextCompat.getColor(getContext(), R.color.showlog_status_error)
                : ContextCompat.getColor(getContext(), R.color.showlog_text_secondary));
        mTabFilterError.setTypeface(null, Typeface.NORMAL);

        switch (mCurrentFilter) {
            case FILTER_ALL:
                mTabFilterAll.setBackgroundResource(R.drawable.bg_showlog_filter_segment_selected);
                mTabFilterAll.setTextColor(ContextCompat.getColor(getContext(), R.color.showlog_text_on_accent));
                mTabFilterAll.setTypeface(null, Typeface.BOLD);
                break;
            case FILTER_2XX:
                mTabFilter2xx.setBackgroundResource(R.drawable.bg_showlog_filter_segment_selected);
                mTabFilter2xx.setTextColor(ContextCompat.getColor(getContext(), R.color.showlog_text_on_accent));
                mTabFilter2xx.setTypeface(null, Typeface.BOLD);
                break;
            case FILTER_ERROR:
                mTabFilterError.setBackgroundResource(R.drawable.bg_showlog_filter_segment_error_selected);
                mTabFilterError.setTextColor(ContextCompat.getColor(getContext(), R.color.showlog_text_primary));
                mTabFilterError.setTypeface(null, Typeface.BOLD);
                break;
            default:
                break;
        }
    }

    private void updateSearchKeywordChip() {
        if (mSearchKeyword == null || mSearchKeyword.isEmpty()) {
            mTvSearchKeyword.setVisibility(View.GONE);
            return;
        }
        mTvSearchKeyword.setVisibility(View.VISIBLE);
        mTvSearchKeyword.setText(getContext().getString(R.string.showlog_search_keyword, mSearchKeyword));
    }

    private void showSearchDialog() {
        SearchKeywordDialog dialog = new SearchKeywordDialog(
                getContext(),
                mSearchKeyword,
                new SearchKeywordDialog.OnSearchActionListener() {
                    @Override
                    public void onConfirm(@NonNull String keyword) {
                        applySearchKeyword(keyword);
                    }

                    @Override
                    public void onClear() {
                        applySearchKeyword("");
                    }

                    @Override
                    public void onCancel() {
                    }
                });
        dialog.show();
    }

    private void applySearchKeyword(@Nullable String keyword) {
        mSearchKeyword = keyword != null ? keyword.trim() : "";
        applyFilterAndRender();
    }

    @NonNull
    private List<HttpLogGroupItem> buildGroups(@NonNull List<HttpLogRecord> list) {
        Map<String, HttpLogGroupItem> groupMap = new LinkedHashMap<>();
        for (HttpLogRecord record : list) {
            String path = record.path != null ? record.path : "";
            String method = record.method != null ? record.method : "GET";
            String host = record.host != null ? record.host : "";
            String key = method + "_" + path;
            HttpLogGroupItem group = groupMap.get(key);
            if (group == null) {
                group = new HttpLogGroupItem(path, method, host);
                groupMap.put(key, group);
            }
            group.addRecord(record);
        }
        return new ArrayList<>(groupMap.values());
    }

    private void showDatePicker() {
        new DatePickerDialog(
                getContext(),
                new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker view, int year, int month, int dayOfMonth) {
                        mCurrentCalendar.set(Calendar.YEAR, year);
                        mCurrentCalendar.set(Calendar.MONTH, month);
                        mCurrentCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                        loadDataForCurrentDay();
                    }
                },
                mCurrentCalendar.get(Calendar.YEAR),
                mCurrentCalendar.get(Calendar.MONTH),
                mCurrentCalendar.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void showClearOptionDialog() {
        final Dialog dialog = new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.show_dialog_clear_confirm);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getContext().getResources().getDisplayMetrics().widthPixels * 0.88);
            window.setAttributes(params);
        }

        final String currentDateStr = mDateFormat.format(mCurrentCalendar.getTime());
        TextView btnClearToday = dialog.findViewById(R.id.btn_clear_option_today);
        TextView btnClearAll = dialog.findViewById(R.id.btn_clear_option_all);
        TextView btnCancel = dialog.findViewById(R.id.btn_clear_option_cancel);

        btnClearToday.setText(getContext().getString(R.string.showlog_clear_scope_today, currentDateStr));

        btnClearToday.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                long[] range = getDayRange(mCurrentCalendar);
                HttpLogRepository.getInstance().clearRangeAsync(range[0], range[1], new Runnable() {
                    @Override
                    public void run() {
                        post(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(getContext(), "已清理 " + currentDateStr + " 当天日志", Toast.LENGTH_SHORT).show();
                                loadDataForCurrentDay();
                            }
                        });
                    }
                });
            }
        });

        btnClearAll.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                HttpLogRepository.getInstance().clearAllAsync(new Runnable() {
                    @Override
                    public void run() {
                        post(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(getContext(), "已清空所有历史网络日志", Toast.LENGTH_SHORT).show();
                                loadDataForCurrentDay();
                            }
                        });
                    }
                });
            }
        });

        btnCancel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        dialog.show();
    }

    private void showDeleteSingleDialog(@NonNull final HttpLogRecord record) {
        final Dialog dialog = new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.show_dialog_confirm_delete);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getContext().getResources().getDisplayMetrics().widthPixels * 0.88);
            window.setAttributes(params);
        }

        TextView tvTitle = dialog.findViewById(R.id.tv_delete_dialog_title);
        TextView tvMsg = dialog.findViewById(R.id.tv_delete_dialog_message);
        TextView btnConfirm = dialog.findViewById(R.id.btn_confirm_delete);
        TextView btnCancel = dialog.findViewById(R.id.btn_cancel_delete);

        tvTitle.setText("删除单条日志");
        String pathStr = record.path != null && !record.path.isEmpty() ? record.path : record.url;
        String statusStr = record.statusCode < 0 ? "FAILED" : String.valueOf(record.statusCode);
        tvMsg.setText("确定删除这条网络日志记录吗？\n\n• 方式: " + record.method + "\n• 接口: " + pathStr + "\n• 状态: " + statusStr + " (" + record.durationMs + " ms)");

        btnConfirm.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                HttpLogRepository.getInstance().deleteRecordAsync(record, new Runnable() {
                    @Override
                    public void run() {
                        post(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(getContext(), "已删除该条日志", Toast.LENGTH_SHORT).show();
                                loadDataForCurrentDay();
                            }
                        });
                    }
                });
            }
        });

        btnCancel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        dialog.show();
    }

    private void showDeleteGroupDialog(@NonNull final HttpLogGroupItem group) {
        final Dialog dialog = new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.show_dialog_confirm_delete);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getContext().getResources().getDisplayMetrics().widthPixels * 0.88);
            window.setAttributes(params);
        }

        TextView tvTitle = dialog.findViewById(R.id.tv_delete_dialog_title);
        TextView tvMsg = dialog.findViewById(R.id.tv_delete_dialog_message);
        TextView btnConfirm = dialog.findViewById(R.id.btn_confirm_delete);
        TextView btnCancel = dialog.findViewById(R.id.btn_cancel_delete);

        String currentDateStr = mDateFormat.format(mCurrentCalendar.getTime());
        tvTitle.setText("删除分组网络日志");
        tvMsg.setText("确定删除该接口分组下的全部 " + group.totalCount + " 条日志吗？\n\n• 接口: [" + group.method + "] " + group.path + "\n• 范围: 仅删除 " + currentDateStr + " 当天该接口的日志记录。");

        btnConfirm.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                HttpLogRepository.getInstance().deleteRecordsBatchAsync(new ArrayList<>(group.records), new Runnable() {
                    @Override
                    public void run() {
                        post(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(getContext(), "已删除 [" + group.path + "] 分组下的 " + group.totalCount + " 条日志", Toast.LENGTH_SHORT).show();
                                loadDataForCurrentDay();
                            }
                        });
                    }
                });
            }
        });

        btnCancel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        dialog.show();
    }

    @Override
    public void onNewLog(@NonNull final HttpLogRecord record) {
        post(new Runnable() {
            @Override
            public void run() {
                long[] range = getDayRange(mCurrentCalendar);
                if (record.timestamp >= range[0] && record.timestamp <= range[1]) {
                    if (!mIsSortAsc && !mIsGroupMode && mSearchKeyword.isEmpty() && mCurrentFilter == FILTER_ALL) {
                        mRawList.add(0, record);
                        mFlatAdapter.addFirst(record);
                        updateFilterTabsUI(mRawList.size(), calculateSuccessCount(mRawList), calculateFailedCount(mRawList));
                        mTvEmptyView.setVisibility(View.GONE);
                        mRvLogs.setVisibility(View.VISIBLE);
                    } else {
                        if (!mIsSortAsc) {
                            mRawList.add(0, record);
                        } else {
                            mRawList.add(record);
                        }
                        applyFilterAndRender();
                    }
                }
            }
        });
    }

    private int calculateSuccessCount(@NonNull List<HttpLogRecord> list) {
        int count = 0;
        for (HttpLogRecord r : list) {
            if (r.success) count++;
        }
        return count;
    }

    private int calculateFailedCount(@NonNull List<HttpLogRecord> list) {
        int count = 0;
        for (HttpLogRecord r : list) {
            if (r.isFailed) count++;
        }
        return count;
    }

    @NonNull
    private static long[] getDayRange(@NonNull Calendar cal) {
        Calendar start = (Calendar) cal.clone();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);

        Calendar end = (Calendar) cal.clone();
        end.set(Calendar.HOUR_OF_DAY, 23);
        end.set(Calendar.MINUTE, 59);
        end.set(Calendar.SECOND, 59);
        end.set(Calendar.MILLISECOND, 999);

        return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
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
