package com.example.carebuddy;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import java.util.List;

public class AttendanceAdapter extends RecyclerView.Adapter<AttendanceAdapter.ViewHolder> {

    private Context context;
    private List<AttendanceStudentModel> studentList;

    public AttendanceAdapter(Context context, List<AttendanceStudentModel> studentList) {
        this.context = context;
        this.studentList = studentList;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_attendance_student, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AttendanceStudentModel student = studentList.get(position);

        holder.tvAttName.setText(student.getFullName());

        // Glide image loading with encoding fix
        if (student.getImageUrl() != null && !student.getImageUrl().trim().isEmpty()) {
            String safeUrl = student.getImageUrl().replace(" ", "%20");
            Glide.with(context).load(safeUrl).placeholder(R.drawable.ic_default_person).circleCrop().into(holder.ivAttPhoto);
        } else {
            Glide.with(context).load(R.drawable.ic_default_person).into(holder.ivAttPhoto);
        }

        // prevent radio button recycling bugs
        holder.rgAttendance.setOnCheckedChangeListener(null);
        holder.etRemarks.setOnFocusChangeListener(null);

        // dynamic field visibility: remarks only appear for Late/Absent status
        String status = student.getStatus();
        if (status.equals("Present")) {
            holder.rgAttendance.check(R.id.rbPresent);
            holder.etRemarks.setVisibility(View.GONE);
        } else if (status.equals("Absent") || status.equals("Late")) {
            holder.rgAttendance.check(status.equals("Absent") ? R.id.rbAbsent : R.id.rbLate);
            holder.etRemarks.setVisibility(View.VISIBLE);
        } else {
            holder.rgAttendance.clearCheck();
            holder.etRemarks.setVisibility(View.GONE);
        }

        holder.etRemarks.setText(student.getRemarks() != null ? student.getRemarks() : "");

        // handle attendance state changes
        holder.rgAttendance.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbPresent) {
                student.setStatus("Present");
                holder.etRemarks.setVisibility(View.GONE);
                student.setRemarks("");
                holder.etRemarks.setText("");
            } else if (checkedId == R.id.rbAbsent || checkedId == R.id.rbLate) {
                student.setStatus(checkedId == R.id.rbAbsent ? "Absent" : "Late");
                holder.etRemarks.setVisibility(View.VISIBLE);
            }
        });

        // save typed remarks to model when focus is lost
        holder.etRemarks.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) student.setRemarks(holder.etRemarks.getText().toString().trim());
        });
    }

    @Override
    public int getItemCount() { return studentList.size(); }

    public List<AttendanceStudentModel> getStudentList() { return studentList; }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvAttName;
        ImageView ivAttPhoto;
        RadioGroup rgAttendance;
        EditText etRemarks;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvAttName = itemView.findViewById(R.id.tvAttName);
            ivAttPhoto = itemView.findViewById(R.id.ivAttPhoto);
            rgAttendance = itemView.findViewById(R.id.rgAttendance);
            etRemarks = itemView.findViewById(R.id.etRemarks);
        }
    }
}