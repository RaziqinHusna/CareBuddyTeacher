package com.example.carebuddy;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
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

        // 1. Set Name
        holder.tvAttName.setText(student.getFullName());

        // 2. Set Image
        if (student.getImageUrl() != null && !student.getImageUrl().trim().isEmpty()) {
            String safeUrl = student.getImageUrl().replace(" ", "%20");
            Glide.with(context)
                    .load(safeUrl)
                    .placeholder(R.drawable.ic_default_person)
                    .error(R.drawable.ic_default_person)
                    .into(holder.ivAttPhoto);
        } else {
            Glide.with(context).load(R.drawable.ic_default_person).into(holder.ivAttPhoto);
        }

        // 3. Remove listeners temporarily so Recycler View recycling doesn't cause infinite loops
        holder.rgAttendance.setOnCheckedChangeListener(null);

        // 4. Set the current status
        if (student.getStatus().equals("Present")) {
            holder.rgAttendance.check(R.id.rbPresent);
            holder.etRemarks.setVisibility(View.GONE);
        } else if (student.getStatus().equals("Absent")) {
            holder.rgAttendance.check(R.id.rbAbsent);
            holder.etRemarks.setVisibility(View.VISIBLE);
        } else if (student.getStatus().equals("Late")) {
            holder.rgAttendance.check(R.id.rbLate);
            holder.etRemarks.setVisibility(View.VISIBLE);
        }

        holder.etRemarks.setText(student.getRemarks());

        // 3. Remove listeners temporarily so Recycler View recycling doesn't cause infinite loops
        holder.rgAttendance.setOnCheckedChangeListener(null);

        // 4. Set the current status
        if (student.getStatus().equals("Present")) {
            holder.rgAttendance.check(R.id.rbPresent);
            holder.etRemarks.setVisibility(View.GONE);
        } else if (student.getStatus().equals("Absent")) {
            holder.rgAttendance.check(R.id.rbAbsent);
            holder.etRemarks.setVisibility(View.VISIBLE);
        } else if (student.getStatus().equals("Late")) {
            holder.rgAttendance.check(R.id.rbLate);
            holder.etRemarks.setVisibility(View.VISIBLE);
        } else {
            // THE FIX: If "None", clear the radio buttons so none are selected!
            holder.rgAttendance.clearCheck();
            holder.etRemarks.setVisibility(View.GONE);
        }

        holder.etRemarks.setText(student.getRemarks());

        // Save typed remarks to the model
        holder.etRemarks.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                student.setRemarks(s.toString());
            }
        });
    }

    @Override
    public int getItemCount() {
        return studentList.size();
    }

    public List<AttendanceStudentModel> getStudentList() {
        return studentList; // Allows Activity to grab the final data
    }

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