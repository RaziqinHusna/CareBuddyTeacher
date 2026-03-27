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

        // 3. Temporarily remove listeners to prevent recycling bugs
        holder.rgAttendance.setOnCheckedChangeListener(null);
        holder.etRemarks.setOnFocusChangeListener(null);

        // 4. Set the initial UI state based on the saved model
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
            holder.rgAttendance.clearCheck();
            holder.etRemarks.setVisibility(View.GONE);
        }

        // Only set text if it's not null to avoid null pointer crashes
        holder.etRemarks.setText(student.getRemarks() != null ? student.getRemarks() : "");

        // 5. ATTACH THE MISSING LISTENER: Handle user clicks dynamically
        holder.rgAttendance.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbPresent) {
                student.setStatus("Present");
                holder.etRemarks.setVisibility(View.GONE);
                student.setRemarks(""); // Clear remarks if switched back to Present
                holder.etRemarks.setText("");
            } else if (checkedId == R.id.rbAbsent) {
                student.setStatus("Absent");
                holder.etRemarks.setVisibility(View.VISIBLE);
            } else if (checkedId == R.id.rbLate) {
                student.setStatus("Late");
                holder.etRemarks.setVisibility(View.VISIBLE);
            }
        });

        // 6. Safely save typed remarks when the user clicks away from the text box
        holder.etRemarks.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) { // They finished typing and tapped somewhere else
                student.setRemarks(holder.etRemarks.getText().toString().trim());
            }
        });
    }

    @Override
    public int getItemCount() {
        return studentList.size();
    }

    public List<AttendanceStudentModel> getStudentList() {
        // Force the EditText to clear focus so the last typed remark is saved before submission
        return studentList;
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