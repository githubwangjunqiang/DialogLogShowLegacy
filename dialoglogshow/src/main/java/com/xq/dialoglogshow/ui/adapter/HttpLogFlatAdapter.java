package com.xq.dialoglogshow.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.xq.dialoglogshow.R;
import com.xq.dialoglogshow.core.model.HttpLogRecord;
import com.xq.dialoglogshow.ui.dialog.HttpLogDetailDialog;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 扁平瀑布流日志列表适配器（兼容 recyclerview:1.0.0，使用 getAdapterPosition()）。
 */
public final class HttpLogFlatAdapter extends RecyclerView.Adapter<HttpLogFlatAdapter.ViewHolder> {

    private static final long THROTTLE_MS = 500L;
    private long mLastClickTime = 0L;

    private final List<HttpLogRecord> mData = new ArrayList<>();
    private final SimpleDateFormat mTimeFormatter = new SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault());
    private OnItemLongClickListener mLongClickListener;

    public interface OnItemLongClickListener {
        void onItemLongClick(@NonNull View view, @NonNull HttpLogRecord record, int position);
    }

    public void setData(@NonNull List<HttpLogRecord> list) {
        mData.clear();
        mData.addAll(list);
        notifyDataSetChanged();
    }

    public void addFirst(@NonNull HttpLogRecord record) {
        mData.add(0, record);
        notifyItemInserted(0);
    }

    public void setOnItemLongClickListener(OnItemLongClickListener listener) {
        this.mLongClickListener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.show_item_http_log_flat, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
        final HttpLogRecord record = mData.get(position);
        final Context context = holder.itemView.getContext();

        holder.tvSuccess.setText(record.success ? R.string.showlog_success : R.string.showlog_failure);
        holder.tvSuccess.setTextColor(ContextCompat.getColor(context,
                record.success ? R.color.showlog_status_2xx : R.color.showlog_status_5xx));

        holder.tvMethod.setText(record.method);
        holder.tvTimestamp.setText(mTimeFormatter.format(new Date(record.timestamp)));

        String fullUrl = record.url;
        if (fullUrl == null || fullUrl.trim().isEmpty()) {
            String host = record.host != null ? record.host : "";
            String path = record.path != null ? record.path : "";
            fullUrl = host + path;
        }
        holder.tvFullUrl.setText(fullUrl == null || fullUrl.trim().isEmpty()
                ? context.getString(R.string.showlog_path_root) : fullUrl);

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long now = System.currentTimeMillis();
                if (now - mLastClickTime < THROTTLE_MS) {
                    return;
                }
                mLastClickTime = now;
                new HttpLogDetailDialog(context, record).show();
            }
        });

        holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                int adapterPos = holder.getAdapterPosition();
                if (mLongClickListener != null && adapterPos != RecyclerView.NO_POSITION) {
                    mLongClickListener.onItemLongClick(v, record, adapterPos);
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    public int getItemCount() {
        return mData.size();
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvSuccess;
        final TextView tvMethod;
        final TextView tvTimestamp;
        final TextView tvFullUrl;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvSuccess = itemView.findViewById(R.id.tv_success);
            tvMethod = itemView.findViewById(R.id.tv_method);
            tvTimestamp = itemView.findViewById(R.id.tv_timestamp);
            tvFullUrl = itemView.findViewById(R.id.tv_full_url);
        }
    }
}
