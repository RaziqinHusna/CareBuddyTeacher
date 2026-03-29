package com.example.carebuddy;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import java.util.List;

public class ClassAdapter extends RecyclerView.Adapter<ClassAdapter.ClassViewHolder> {

    private List<ClassModel> classList;
    private Context context;

    public ClassAdapter(Context context, List<ClassModel> classList) {
        this.context = context;
        this.classList = classList;
    }

    @NonNull
    @Override
    public ClassViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_class, parent, false);
        return new ClassViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ClassViewHolder holder, int position) {
        ClassModel currentClass = classList.get(position);

        holder.tvClassName.setText(currentClass.getName());

        // set class description or fallback text
        if (currentClass.getDescription() != null && !currentClass.getDescription().isEmpty()) {
            holder.tvClassDescription.setText(currentClass.getDescription());
        } else {
            holder.tvClassDescription.setText("No description available");
        }

        // load class icon using Glide
        if (currentClass.getImageUrl() != null && !currentClass.getImageUrl().isEmpty()) {
            Glide.with(context).load(currentClass.getImageUrl()).circleCrop().into(holder.ivClassIcon);
        } else {
            holder.ivClassIcon.setImageResource(android.R.drawable.btn_star_big_on);
        }

        int progressPercent = currentClass.getProgressPercentage();
        int pending = currentClass.getPendingStudents();

        holder.pbClassProgress.setVisibility(View.VISIBLE);
        holder.tvProgressPercentage.setVisibility(View.VISIBLE);
        holder.pbClassProgress.setProgress(progressPercent);
        holder.tvProgressPercentage.setText(progressPercent + "%");

        // [SCRIPT HIGHLIGHT] dynamic color coding for progress visual cues
        int colorInt;
        if (progressPercent < 33) {
            colorInt = Color.parseColor("#d1544e"); // Red: High urgency
        } else if (progressPercent <= 66) {
            colorInt = Color.parseColor("#E67E22"); // Orange: In progress
        } else {
            colorInt = Color.parseColor("#27AE60"); // Green: Near completion
        }

        holder.pbClassProgress.setProgressTintList(ColorStateList.valueOf(colorInt));
        holder.tvProgressPercentage.setTextColor(colorInt);

        // conditional UI: display pending count or completion checkmark
        if (pending > 0) {
            holder.tvPendingRecords.setText(pending + " student health records pending");
            holder.tvPendingRecords.setTextColor(Color.parseColor("#d1544e"));
        } else {
            holder.tvPendingRecords.setText("All health records completed! ✅");
            holder.tvPendingRecords.setTextColor(Color.parseColor("#2E7D32"));
        }

        // click listener to view specific student list
        holder.itemView.setOnClickListener(v -> {
            Intent intent = new Intent(context, StudentListActivity.class);
            intent.putExtra("CLASS_ID", currentClass.getId());
            intent.putExtra("CLASS_NAME", currentClass.getName());
            context.startActivity(intent);
        });
    }

    @Override
    public int getItemCount() {
        return classList.size();
    }

    public static class ClassViewHolder extends RecyclerView.ViewHolder {
        TextView tvClassName, tvClassDescription, tvProgressPercentage, tvPendingRecords;
        ImageView ivClassIcon;
        ProgressBar pbClassProgress;

        public ClassViewHolder(@NonNull View itemView) {
            super(itemView);
            tvClassName = itemView.findViewById(R.id.tvClassName);
            tvClassDescription = itemView.findViewById(R.id.tvClassDescription);
            ivClassIcon = itemView.findViewById(R.id.ivClassIcon);
            tvProgressPercentage = itemView.findViewById(R.id.tvProgressPercentage);
            pbClassProgress = itemView.findViewById(R.id.pbClassProgress);
            tvPendingRecords = itemView.findViewById(R.id.tvPendingRecords);
        }
    }
}