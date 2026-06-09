package com.example.carebuddy;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import java.util.List;

public class AttendanceAdapter extends RecyclerView.Adapter<AttendanceAdapter.ViewHolder> {

    private final Context context;
    private final List<AttendanceStudentModel> studentList;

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

        if (student.getImageUrl() != null && !student.getImageUrl().trim().isEmpty()) {
            String safeUrl = student.getImageUrl().replace(" ", "%20");
            Glide.with(context).load(safeUrl).placeholder(R.drawable.ic_default_person).circleCrop().into(holder.ivAttPhoto);
        } else {
            Glide.with(context).load(R.drawable.ic_default_person).into(holder.ivAttPhoto);
        }

        holder.rgAttendance.setOnCheckedChangeListener(null);

        String status = student.getStatus();
        if ("Present".equals(status)) {
            holder.rgAttendance.check(R.id.rbPresent);
            holder.etRemarks.setVisibility(View.GONE);
            holder.layoutMcUpload.setVisibility(View.GONE);
        } else if ("Absent".equals(status)) {
            holder.rgAttendance.check(R.id.rbAbsent);
            holder.etRemarks.setVisibility(View.VISIBLE);
            holder.layoutMcUpload.setVisibility(View.VISIBLE);
        } else {
            holder.rgAttendance.clearCheck();
            holder.etRemarks.setVisibility(View.GONE);
            holder.layoutMcUpload.setVisibility(View.GONE);
        }

        holder.etRemarks.setText(student.getRemarks() != null ? student.getRemarks() : "");

        if (holder.etRemarks.getTag() instanceof TextWatcher) {
            holder.etRemarks.removeTextChangedListener((TextWatcher) holder.etRemarks.getTag());
        }

        TextWatcher remarksWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                student.setRemarks(s.toString().trim());
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        holder.etRemarks.addTextChangedListener(remarksWatcher);
        holder.etRemarks.setTag(remarksWatcher);

        holder.rgAttendance.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbPresent) {
                student.setStatus("Present");
                holder.etRemarks.setVisibility(View.GONE);
                holder.layoutMcUpload.setVisibility(View.GONE);
                student.setRemarks("");
                holder.etRemarks.setText("");
                student.setMcFileUri(null);
            } else if (checkedId == R.id.rbAbsent) {
                student.setStatus("Absent");
                holder.etRemarks.setVisibility(View.VISIBLE);
                holder.layoutMcUpload.setVisibility(View.VISIBLE);
            }
        });

        if (student.getMcFileUri() != null) {
            holder.tvMcStatus.setText("MC: " + student.getMcFileUri().getLastPathSegment());
        } else {
            holder.tvMcStatus.setText("No document uploaded");
        }

        holder.btnUploadMc.setOnClickListener(v -> {
            if (context instanceof AttendanceActivity) {
                ((AttendanceActivity) context).openFilePickerForStudent(holder.getAdapterPosition());
            }
        });
    }

    @Override
    public int getItemCount() { return studentList.size(); }

    public List<AttendanceStudentModel> getStudentList() { return studentList; }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvAttName, tvMcStatus;
        ImageView ivAttPhoto;
        RadioGroup rgAttendance;
        EditText etRemarks;
        Button btnUploadMc;
        View layoutMcUpload;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvAttName = itemView.findViewById(R.id.tvAttName);
            ivAttPhoto = itemView.findViewById(R.id.ivAttPhoto);
            rgAttendance = itemView.findViewById(R.id.rgAttendance);
            etRemarks = itemView.findViewById(R.id.etRemarks);
            btnUploadMc = itemView.findViewById(R.id.btnUploadMc);
            tvMcStatus = itemView.findViewById(R.id.tvMcStatus);
            layoutMcUpload = itemView.findViewById(R.id.layoutMcUpload);
        }
    }
}