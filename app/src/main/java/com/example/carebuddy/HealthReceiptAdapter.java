package com.example.carebuddy;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import java.util.List;

public class HealthReceiptAdapter extends RecyclerView.Adapter<HealthReceiptAdapter.ReceiptViewHolder> {

    private Context context;
    private List<HealthReceiptModel> receiptList;

    public HealthReceiptAdapter(Context context, List<HealthReceiptModel> receiptList) {
        this.context = context;
        this.receiptList = receiptList;
    }

    @NonNull
    @Override
    public ReceiptViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_health_receipt, parent, false);
        return new ReceiptViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReceiptViewHolder holder, int position) {
        HealthReceiptModel receipt = receiptList.get(position);

        holder.tvReceiptType.setText(receipt.getType() + " SCAN");
        holder.tvReceiptDate.setText(receipt.getDisplayDate()); // FIXED variable name

        if (receipt.getConfidence() > 0) {
            holder.tvReceiptConfidence.setText("Confidence: " + receipt.getConfidence() + "%");
        } else {
            holder.tvReceiptConfidence.setText("");
        }

        // Color coding
        String lowerResult = receipt.getResult().toLowerCase();
        if (lowerResult.contains("clear") || lowerResult.contains("healthy")) {
            holder.tvReceiptResult.setText("✅ " + receipt.getResult());
            holder.tvReceiptResult.setTextColor(Color.parseColor("#2E7D32"));
        } else if (lowerResult.contains("monitor")) {
            holder.tvReceiptResult.setText("⚠️ " + receipt.getResult());
            holder.tvReceiptResult.setTextColor(Color.parseColor("#E65100"));
        } else {
            holder.tvReceiptResult.setText("❌ " + receipt.getResult());
            holder.tvReceiptResult.setTextColor(Color.parseColor("#C62828"));
        }

        // --- THE CLICK FIX ---
        // Force the overlay to ignore clicks so the main CardView handles it
        holder.ivMagnifyOverlay.setClickable(false);
        holder.ivMagnifyOverlay.setFocusable(false);

        if (receipt.getType().equals("FLU") || receipt.getImageUrl() == null || receipt.getImageUrl().isEmpty()) {
            holder.ivReceiptThumbnail.setImageResource(R.drawable.ic_check);
            holder.ivReceiptThumbnail.setPadding(15, 15, 15, 15);
            holder.ivMagnifyOverlay.setVisibility(View.GONE);
            holder.cvImageContainer.setOnClickListener(null); // Disable click
        } else {
            holder.ivReceiptThumbnail.setPadding(0, 0, 0, 0);
            holder.ivMagnifyOverlay.setVisibility(View.VISIBLE);

            String safeUrl = receipt.getImageUrl().replace(" ", "%20");
            Glide.with(context).load(safeUrl).into(holder.ivReceiptThumbnail);

            // Put the listener on the outer CardView container!
            holder.cvImageContainer.setOnClickListener(v -> showImageFullscreen(safeUrl));
        }
    }

    private void showImageFullscreen(String url) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        // Build a quick, clean fullscreen layout purely in Java to prevent crashing
        android.widget.RelativeLayout layout = new android.widget.RelativeLayout(context);
        layout.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView fullImage = new ImageView(context);
        fullImage.setLayoutParams(new android.widget.RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Glide.with(context).load(url).into(fullImage);

        // Add a close button
        ImageView closeBtn = new ImageView(context);
        android.widget.RelativeLayout.LayoutParams closeParams = new android.widget.RelativeLayout.LayoutParams(100, 100);
        closeParams.addRule(android.widget.RelativeLayout.ALIGN_PARENT_TOP);
        closeParams.addRule(android.widget.RelativeLayout.ALIGN_PARENT_END);
        closeParams.setMargins(30, 30, 30, 30);
        closeBtn.setLayoutParams(closeParams);
        closeBtn.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
        closeBtn.setBackgroundColor(Color.parseColor("#80000000")); // semi-transparent black
        closeBtn.setPadding(20, 20, 20, 20);

        layout.addView(fullImage);
        layout.addView(closeBtn);

        dialog.setContentView(layout);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);

        closeBtn.setOnClickListener(v -> dialog.dismiss());
        fullImage.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }

    @Override
    public int getItemCount() {
        return receiptList.size();
    }

    public static class ReceiptViewHolder extends RecyclerView.ViewHolder {
        CardView cvImageContainer; // THE FIX: Target the container
        ImageView ivReceiptThumbnail, ivMagnifyOverlay;
        TextView tvReceiptType, tvReceiptDate, tvReceiptResult, tvReceiptConfidence;

        public ReceiptViewHolder(@NonNull View itemView) {
            super(itemView);
            // We cast the view to CardView because it's the first element in item_health_receipt.xml
            cvImageContainer = itemView.findViewById(R.id.ivReceiptThumbnail).getParent() instanceof CardView ?
                    (CardView) itemView.findViewById(R.id.ivReceiptThumbnail).getParent() : null;

            ivReceiptThumbnail = itemView.findViewById(R.id.ivReceiptThumbnail);
            ivMagnifyOverlay = itemView.findViewById(R.id.ivMagnifyOverlay);
            tvReceiptType = itemView.findViewById(R.id.tvReceiptType);
            tvReceiptDate = itemView.findViewById(R.id.tvReceiptDate);
            tvReceiptResult = itemView.findViewById(R.id.tvReceiptResult);
            tvReceiptConfidence = itemView.findViewById(R.id.tvReceiptConfidence);
        }
    }
}