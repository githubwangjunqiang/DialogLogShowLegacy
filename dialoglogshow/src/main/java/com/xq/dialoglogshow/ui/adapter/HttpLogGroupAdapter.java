package com.xq.dialoglogshow.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.xq.dialoglogshow.R;
import com.xq.dialoglogshow.core.model.HttpLogGroupItem;
import com.xq.dialoglogshow.core.model.HttpLogRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * 接口名（Path）聚合分组折叠列表适配器（兼容 recyclerview:1.0.0，使用 getAdapterPosition()）。
 */
public final class HttpLogGroupAdapter extends RecyclerView.Adapter<HttpLogGroupAdapter.GroupViewHolder> {

    private static final long THROTTLE_MS = 300L;
    private long mLastClickTime = 0L;

    private final List<HttpLogGroupItem> mGroups = new ArrayList<>();
    private OnGroupLongClickListener mGroupLongClickListener;
    private HttpLogFlatAdapter.OnItemLongClickListener mChildLongClickListener;

    public interface OnGroupLongClickListener {
        void onGroupLongClick(@NonNull View view, @NonNull HttpLogGroupItem group, int position);
    }

    public void setData(@NonNull List<HttpLogGroupItem> list) {
        mGroups.clear();
        mGroups.addAll(list);
        notifyDataSetChanged();
    }

    public void setOnGroupLongClickListener(OnGroupLongClickListener listener) {
        this.mGroupLongClickListener = listener;
    }

    public void setOnChildLongClickListener(HttpLogFlatAdapter.OnItemLongClickListener listener) {
        this.mChildLongClickListener = listener;
    }

    @NonNull
    @Override
    public GroupViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.show_item_http_log_group, parent, false);
        return new GroupViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final GroupViewHolder holder, int position) {
        final HttpLogGroupItem group = mGroups.get(position);
        Context context = holder.itemView.getContext();

        holder.tvGroupMethod.setText(group.method);
        holder.tvGroupPath.setText(group.path.isEmpty() ? "/" : group.path);
        holder.tvGroupHost.setText(group.host);
        holder.tvGroupCount.setText(context.getString(R.string.showlog_group_calls, group.totalCount));
        holder.tvGroupLatestInfo.setText(context.getString(R.string.showlog_group_latest, group.latestStatusCode, group.latestDurationMs));
        holder.tvGroupLatestInfo.setTextColor(ContextCompat.getColor(context,
                group.latestSuccess ? R.color.showlog_text_secondary : R.color.showlog_status_5xx));

        holder.tvExpandIndicator.setText(group.isExpanded ? "▲" : "▼");
        holder.rvChildren.setVisibility(group.isExpanded ? View.VISIBLE : View.GONE);

        if (group.isExpanded) {
            if (holder.childAdapter == null) {
                holder.childAdapter = new HttpLogFlatAdapter();
                holder.rvChildren.setLayoutManager(new LinearLayoutManager(context));
                holder.rvChildren.setAdapter(holder.childAdapter);
            }
            holder.childAdapter.setData(group.records);
            holder.childAdapter.setOnItemLongClickListener(new HttpLogFlatAdapter.OnItemLongClickListener() {
                @Override
                public void onItemLongClick(@NonNull View view, @NonNull HttpLogRecord record, int pos) {
                    if (mChildLongClickListener != null) {
                        mChildLongClickListener.onItemLongClick(view, record, pos);
                    }
                }
            });
        }

        holder.layoutHeader.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long now = System.currentTimeMillis();
                if (now - mLastClickTime < THROTTLE_MS) {
                    return;
                }
                mLastClickTime = now;
                int adapterPos = holder.getAdapterPosition();
                if (adapterPos != RecyclerView.NO_POSITION) {
                    group.isExpanded = !group.isExpanded;
                    notifyItemChanged(adapterPos);
                }
            }
        });

        holder.layoutHeader.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                int adapterPos = holder.getAdapterPosition();
                if (mGroupLongClickListener != null && adapterPos != RecyclerView.NO_POSITION) {
                    mGroupLongClickListener.onGroupLongClick(v, group, adapterPos);
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    public int getItemCount() {
        return mGroups.size();
    }

    static final class GroupViewHolder extends RecyclerView.ViewHolder {
        final View layoutHeader;
        final TextView tvGroupMethod;
        final TextView tvGroupPath;
        final TextView tvGroupHost;
        final TextView tvGroupCount;
        final TextView tvGroupLatestInfo;
        final TextView tvExpandIndicator;
        final RecyclerView rvChildren;
        HttpLogFlatAdapter childAdapter;

        GroupViewHolder(@NonNull View itemView) {
            super(itemView);
            layoutHeader = itemView.findViewById(R.id.layout_group_header);
            tvGroupMethod = itemView.findViewById(R.id.tv_group_method);
            tvGroupPath = itemView.findViewById(R.id.tv_group_path);
            tvGroupHost = itemView.findViewById(R.id.tv_group_host);
            tvGroupCount = itemView.findViewById(R.id.tv_group_count);
            tvGroupLatestInfo = itemView.findViewById(R.id.tv_group_latest_info);
            tvExpandIndicator = itemView.findViewById(R.id.tv_expand_indicator);
            rvChildren = itemView.findViewById(R.id.rv_group_children);
        }
    }
}
