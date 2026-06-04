package com.example.carebuddy;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class NotificationAdapter extends RecyclerView.Adapter<NotificationAdapter.ViewHolder> {

    private List<NotificationModel> list;
    private Context context;
    private OnNotificationClickListener listener;

    // Interface to handle cloud updates from Activity
    public interface OnNotificationClickListener {
        void onNotificationClick(NotificationModel item);
    }

    public NotificationAdapter(Context context, List<NotificationModel> list, OnNotificationClickListener listener) {
        this.context = context;
        this.list = list;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_notification, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        NotificationModel item = list.get(position);

        holder.tvTitle.setText(item.getTitle());
        holder.tvMessage.setText(item.getMessage());
        holder.tvTime.setText(getRelativeTime(item.getTimestamp()));

        // --- UNREAD DOT LOGIC ---
        holder.viewUnreadDot.setVisibility(item.isRead() ? View.GONE : View.VISIBLE);

        // --- RESET DEFAULTS ---
        holder.cardRoot.setCardBackgroundColor(Color.WHITE);
        holder.tvTitle.setTextColor(Color.parseColor("#1E293B"));
        holder.btnAction.setVisibility(View.GONE);

        String type = item.getType();

        // --- COLOR LOGIC ---
        if ("OUTBREAK".equals(type)) {
            holder.cardRoot.setCardBackgroundColor(Color.parseColor("#FFF1F1"));
            holder.viewPriorityIndicator.setBackgroundColor(Color.parseColor("#EF4444"));
            holder.tvTitle.setTextColor(Color.parseColor("#B91C1C"));
        } else if ("INDIVIDUAL".equals(type)) {
            holder.viewPriorityIndicator.setBackgroundColor(Color.parseColor("#EF4444"));
            holder.btnAction.setVisibility(View.VISIBLE);
            holder.btnAction.setText("VIEW STUDENT HEALTH →");
        } else if ("SYSTEM".equals(type)) {
            if (item.getTitle().contains("Pending")) {
                holder.viewPriorityIndicator.setBackgroundColor(Color.parseColor("#F59E0B")); // Friday Orange
            } else {
                holder.viewPriorityIndicator.setBackgroundColor(Color.parseColor("#94A3B8")); // Monday Grey
            }
        } else if ("NEW_CLASS".equals(type)) {
            holder.viewPriorityIndicator.setBackgroundColor(Color.parseColor("#10B981")); // Green
            holder.btnAction.setVisibility(View.VISIBLE);
            holder.btnAction.setText("VIEW CLASS →");
        }
        else {
            // Fallback default catch-all to prevent any bleeding issues entirely
            holder.viewPriorityIndicator.setBackgroundColor(Color.parseColor("#94A3B8")); // Neutral Grey
        }

        // --- CLICK LOGIC ---
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onNotificationClick(item);
                item.setRead(true);
                notifyItemChanged(position); // Hide the red dot immediately
            }

            // Navigation
            if ("INDIVIDUAL".equals(type) && item.getStudentId() != null) {
                Intent intent = new Intent(context, HealthCheckActivity.class);
                intent.putExtra("STUDENT_ID", item.getStudentId());
                context.startActivity(intent);
            }
        });
    }

    private String getRelativeTime(java.util.Date date) {
        if (date == null) return "";
        long time = date.getTime();
        return DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
    }

    @Override
    public int getItemCount() { return list.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle, tvMessage, tvTime, btnAction;
        View viewPriorityIndicator, viewUnreadDot;
        CardView cardRoot;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            cardRoot = (CardView) itemView;
            tvTitle = itemView.findViewById(R.id.tvNotifTitle);
            tvMessage = itemView.findViewById(R.id.tvNotifMessage);
            tvTime = itemView.findViewById(R.id.tvNotifTime);
            viewPriorityIndicator = itemView.findViewById(R.id.viewPriorityIndicator);
            btnAction = itemView.findViewById(R.id.btnAction);
            viewUnreadDot = itemView.findViewById(R.id.viewUnreadDot); // New ID
        }
    }
}