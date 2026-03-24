package com.example.carebuddy;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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

        holder.tvStudentName.setText(student.getFullName());

        // Initialize the button click listener
        Button btnHealthCheck = holder.itemView.findViewById(R.id.btnHealthCheck);
        btnHealthCheck.setOnClickListener(v -> {
            Intent intent = new Intent(context, HealthCheckActivity.class);
            intent.putExtra("STUDENT_ID", student.getId()); // Pass the specific student ID!
            context.startActivity(intent);
        });

        // We removed .circleCrop() because the XML CardView forces it to be perfectly round now!
        if (student.getImageUrl() != null && !student.getImageUrl().trim().isEmpty()) {

            String safeUrl = student.getImageUrl().replace(" ", "%20");

            Glide.with(context)
                    .load(safeUrl)
                    .placeholder(R.drawable.ic_default_person) // Shows this person while loading
                    .error(R.drawable.ic_default_person)       // Shows this person if the URL fails
                    .into(holder.ivStudentPhoto);
        } else {
            // Fallback for students with absolutely no image URL
            Glide.with(context)
                    .load(R.drawable.ic_default_person)
                    .into(holder.ivStudentPhoto);
        }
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