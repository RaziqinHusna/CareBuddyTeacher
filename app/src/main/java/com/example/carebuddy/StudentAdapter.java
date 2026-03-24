package com.example.carebuddy;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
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
        holder.tvStudentName.setText(student.getName());

        // Load Student Photo
        if (student.getImageUrl() != null && !student.getImageUrl().isEmpty()) {
            Glide.with(context)
                    .load(student.getImageUrl())
                    .circleCrop()
                    .into(holder.ivStudentPhoto);
        } else {
            // Placeholder if no photo exists
            holder.ivStudentPhoto.setImageResource(android.R.drawable.ic_menu_myplaces);
        }

        // (We will hook up the green/red status checks in the next phase!)
    }

    @Override
    public int getItemCount() {
        return studentList.size();
    }

    public static class StudentViewHolder extends RecyclerView.ViewHolder {
        TextView tvStudentName;
        ImageView ivStudentPhoto;

        public StudentViewHolder(@NonNull View itemView) {
            super(itemView);
            tvStudentName = itemView.findViewById(R.id.tvStudentName);
            ivStudentPhoto = itemView.findViewById(R.id.ivStudentPhoto);
        }
    }
}