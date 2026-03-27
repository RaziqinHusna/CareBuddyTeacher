package com.example.carebuddy;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import java.util.List;

public class StudentAdapter extends RecyclerView.Adapter<StudentAdapter.StudentViewHolder> {

    private Context context;
    private List<StudentModel> studentList;

    public StudentAdapter(Context context, List<StudentModel> studentList) {
        this.context = context;
        this.studentList = studentList;
    }

    @NonNull
    @Override
    public StudentViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_student, parent, false);
        return new StudentViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull StudentViewHolder holder, int position) {
        StudentModel student = studentList.get(position);

        holder.tvStudentName.setText(student.getFullName());

        // --- NEW: DYNAMIC STATUS UI UPDATES ---
        int colorGreen = Color.parseColor("#2E7D32");
        int colorRed = Color.parseColor("#C62828");

        // 1. Attendance
        if (student.isPresentToday()) {
            holder.tvStatusAttendance.setText("✅ Today's Attendance");
            holder.tvStatusAttendance.setTextColor(colorGreen);
        } else {
            holder.tvStatusAttendance.setText("❌ Today's Attendance");
            holder.tvStatusAttendance.setTextColor(colorRed);
        }

        // 2. Visual Check (Requires BOTH Scalp and Skin)
        boolean hasVisual = student.hasScalp() && student.hasSkin();
        if (hasVisual) {
            holder.tvStatusVisual.setText("✅ Visual Symptom Check");
            holder.tvStatusVisual.setTextColor(colorGreen);
        } else {
            holder.tvStatusVisual.setText("❌ Visual Symptom Check");
            holder.tvStatusVisual.setTextColor(colorRed);
        }

        // 3. Non-Visual Check (Requires Flu)
        if (student.hasFlu()) {
            holder.tvStatusNonVisual.setText("✅ Non-Visual Symptom Check");
            holder.tvStatusNonVisual.setTextColor(colorGreen);
        } else {
            holder.tvStatusNonVisual.setText("❌ Non-Visual Symptom Check");
            holder.tvStatusNonVisual.setTextColor(colorRed);
        }

        LinearLayout btnHealthCheck = holder.itemView.findViewById(R.id.btnHealthCheck);
        btnHealthCheck.setOnClickListener(v -> {
            Intent intent = new Intent(context, HealthCheckActivity.class);
            intent.putExtra("STUDENT_ID", student.getId());
            context.startActivity(intent);
        });

        if (student.getImageUrl() != null && !student.getImageUrl().trim().isEmpty()) {
            String safeUrl = student.getImageUrl().replace(" ", "%20");
            Glide.with(context)
                    .load(safeUrl)
                    .placeholder(R.drawable.ic_default_person)
                    .error(R.drawable.ic_default_person)
                    .into(holder.ivStudentPhoto);
        } else {
            Glide.with(context).load(R.drawable.ic_default_person).into(holder.ivStudentPhoto);
        }
    }

    @Override
    public int getItemCount() {
        return studentList.size();
    }

    public static class StudentViewHolder extends RecyclerView.ViewHolder {
        TextView tvStudentName;
        ImageView ivStudentPhoto;

        // --- ADDED THE TEXTVIEWS HERE ---
        TextView tvStatusAttendance;
        TextView tvStatusVisual;
        TextView tvStatusNonVisual;

        public StudentViewHolder(@NonNull View itemView) {
            super(itemView);
            tvStudentName = itemView.findViewById(R.id.tvStudentName);
            ivStudentPhoto = itemView.findViewById(R.id.ivStudentPhoto);

            tvStatusAttendance = itemView.findViewById(R.id.tvStatusAttendance);
            tvStatusVisual = itemView.findViewById(R.id.tvStatusVisual);
            tvStatusNonVisual = itemView.findViewById(R.id.tvStatusNonVisual);
        }
    }
}