package com.example.carebuddy;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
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

        // LOAD CLASS IMAGE WITH GLIDE
        if (currentClass.getImageUrl() != null && !currentClass.getImageUrl().isEmpty()) {
            Glide.with(context)
                    .load(currentClass.getImageUrl())
                    .circleCrop() // Makes the image circular automatically!
                    .into(holder.ivClassIcon);
        } else {
            // Fallback icon if no picture was uploaded
            holder.ivClassIcon.setImageResource(android.R.drawable.btn_star_big_on);
        }

        // CLICK LISTENER TO GO TO STUDENT LIST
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
        TextView tvClassName;
        ImageView ivClassIcon;

        public ClassViewHolder(@NonNull View itemView) {
            super(itemView);
            tvClassName = itemView.findViewById(R.id.tvClassName);
            ivClassIcon = itemView.findViewById(R.id.ivClassIcon);
        }
    }
}