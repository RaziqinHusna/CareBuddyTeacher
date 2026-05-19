package com.example.carebuddy;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class FluCheckActivity extends BaseActivity {

    private CheckBox cbFever, cbAches, cbFatigue, cbRunnyNose, cbSneezing, cbSoreThroat, cbCough;
    private Button btnCalculateFlu;
    private String studentId;
    private ImageView ivHCBack;

    private OkHttpClient client;
    private SharedPreferences prefs;

    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flu_check);

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        studentId = getIntent().getStringExtra("STUDENT_ID");

        ivHCBack = findViewById(R.id.ivHCBack);
        cbFever = findViewById(R.id.cbFever);
        cbAches = findViewById(R.id.cbAches);
        cbFatigue = findViewById(R.id.cbFatigue);
        cbRunnyNose = findViewById(R.id.cbRunnyNose);
        cbSneezing = findViewById(R.id.cbSneezing);
        cbSoreThroat = findViewById(R.id.cbSoreThroat);
        cbCough = findViewById(R.id.cbCough);
        btnCalculateFlu = findViewById(R.id.btnCalculateFlu);

        ivHCBack.setOnClickListener(v -> finish());
        btnCalculateFlu.setOnClickListener(v -> calculateDiagnosis());
    }

    private void calculateDiagnosis() {
        double fluScore = 0;
        double coldScore = 0;

        double maxFluScore = 10.0;
        double maxColdScore = 8.0;

        // High Flu Indicators
        if (cbFever.isChecked()) fluScore += 4;
        if (cbAches.isChecked()) fluScore += 3;
        if (cbFatigue.isChecked()) fluScore += 2;

        // High Cold Indicators
        if (cbRunnyNose.isChecked()) { coldScore += 3; fluScore += 0.5; }
        if (cbSneezing.isChecked()) { coldScore += 2; }

        // Shared Symptoms
        if (cbSoreThroat.isChecked()) { coldScore += 2; fluScore += 0.5; }
        if (cbCough.isChecked()) { coldScore += 1; fluScore += 1; }

        int fluPercentage = (int) ((fluScore / maxFluScore) * 100);
        int coldPercentage = (int) ((coldScore / maxColdScore) * 100);

        String diagnosis;
        String action;
        String titleColor;

        if (fluScore == 0 && coldScore == 0) {
            diagnosis = "Clear: No Symptoms Detected";
            action = "Child is healthy. No action required.";
            titleColor = "#2E7D32"; // Green
        } else if (fluPercentage > 40 && fluPercentage > coldPercentage) {
            diagnosis = "High Risk: Possible Influenza";
            action = "Isolate child and contact parents to seek medical attention.";
            titleColor = "#C62828"; // Red
        } else if (coldPercentage >= fluPercentage) {
            diagnosis = "Monitor: Common Cold Symptoms";
            action = "Monitor child. Ensure hydration and rest. Not highly critical unless fever develops.";
            titleColor = "#E65100"; // Orange
        } else {
            diagnosis = "Monitor: Mild Viral Symptoms";
            action = "Monitor child closely for worsening symptoms.";
            titleColor = "#E65100"; // Orange
        }

        int finalConfidence = Math.max(fluPercentage, coldPercentage);
        if (finalConfidence == 0) finalConfidence = 100;

        showCustomFluDialog(diagnosis, action, fluPercentage, coldPercentage, finalConfidence, titleColor);
    }

    private void showCustomFluDialog(String diagnosis, String action, int fluPct, int coldPct, int finalConfidence, String titleColor) {
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_flu_result);

        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);

        TextView tvTitle = dialog.findViewById(R.id.tvFluDialogTitle);
        TextView tvFluProb = dialog.findViewById(R.id.tvFluProb);
        TextView tvColdProb = dialog.findViewById(R.id.tvColdProb);
        TextView tvAction = dialog.findViewById(R.id.tvFluAction);
        Button btnConfirmSave = dialog.findViewById(R.id.btnConfirmSave);
        Button btnCancel = dialog.findViewById(R.id.btnCancel);

        tvTitle.setText("Diagnosis: " + diagnosis.split(":")[0]);
        tvTitle.setTextColor(Color.parseColor(titleColor));

        tvFluProb.setText("Flu Probability: " + fluPct + "%");
        tvColdProb.setText("Cold Probability: " + coldPct + "%");
        tvAction.setText(action);

        btnConfirmSave.setOnClickListener(v -> {
            btnConfirmSave.setText("Saving...");
            btnConfirmSave.setEnabled(false);
            saveRecordToSupabase(diagnosis, finalConfidence, dialog);
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        dialog.setCancelable(false);
        dialog.show();
    }

    private void saveRecordToSupabase(String finalDiagnosis, int confidenceScore, android.app.Dialog dialog) {
        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        try {
            JSONObject record = new JSONObject();
            record.put("student_id", studentId);
            record.put("type", "FLU");
            record.put("result", finalDiagnosis);
            record.put("confidence", confidenceScore);
            record.put("image_url", "");

            RequestBody body = RequestBody.create(record.toString(), okhttp3.MediaType.parse("application/json; charset=utf-8"));
            String insertUrl = SUPABASE_URL + "/rest/v1/health_records";

            Request request = new Request.Builder()
                    .url(insertUrl)
                    .addHeader("apikey", SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + validAuthToken)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .post(body)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    runOnUiThread(() -> {
                        Toast.makeText(FluCheckActivity.this, "Network Error", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    });
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    if (response.isSuccessful()) {
                        // --- INTEGRATED TRIGGER CHECKPOINT ---
                        // If it's a critical threat, dispatch an administrative warning immediately
                        if (finalDiagnosis.contains("High Risk")) {
                            pushAlertToAdmin(finalDiagnosis);
                        }

                        runOnUiThread(() -> {
                            Toast.makeText(FluCheckActivity.this, "Flu Check Saved! ✅", Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                            finish();
                        });
                    } else {
                        Log.e("CAREBUDDY_FLU", "Insert Error: " + response.body().string());
                        runOnUiThread(() -> {
                            Toast.makeText(FluCheckActivity.this, "Database Error", Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                        });
                    }
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
            dialog.dismiss();
        }
    }

    // --- AUTOMATED ADMINISTRATIVE CROSS-ROUTING WORKER ---
    private void pushAlertToAdmin(String evaluationResult) {
        String teacherId = prefs.getString("teacher_id", "");
        String kindergartenId = prefs.getString("kindergarten_id", "");
        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;
        String teacherName = prefs.getString("teacher_name", "A teacher");

        try {
            JSONObject payload = new JSONObject();
            payload.put("teacher_id", teacherId);
            payload.put("kindergarten_id", kindergartenId);
            payload.put("title", "High-Risk Student Flagged");
            payload.put("message", teacherName + " logs a critical evaluation: " + evaluationResult);
            payload.put("priority", "URGENT");
            payload.put("type", "INDIVIDUAL");
            payload.put("is_read", false);

            JSONObject metadata = new JSONObject();
            metadata.put("student_id", studentId);
            metadata.put("db_type", "FLU");
            payload.put("metadata", metadata);

            RequestBody body = RequestBody.create(payload.toString(), okhttp3.MediaType.parse("application/json; charset=utf-8"));
            String notifUrl = SUPABASE_URL + "/rest/v1/notifications";

            Request request = new Request.Builder()
                    .url(notifUrl)
                    .addHeader("apikey", SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + validAuthToken)
                    .addHeader("Content-Type", "application/json")
                    .post(body)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    if (response.isSuccessful()) {
                        Log.d("CAREBUDDY_CLOUD_NOTIF", "Admin alert submitted successfully!");
                    } else {
                        Log.e("CAREBUDDY_CLOUD_NOTIF", "Admin alert rejected: " + response.code());
                    }
                }

                @Override
                public void onFailure(Call call, IOException e) {
                    Log.e("CAREBUDDY_CLOUD_NOTIF", "Failed to reach cloud notification table: " + e.getMessage());
                }
            });
        } catch (Exception e) {
            Log.e("CAREBUDDY_CLOUD_NOTIF", "Payload generation error: " + e.getMessage());
        }
    }
}