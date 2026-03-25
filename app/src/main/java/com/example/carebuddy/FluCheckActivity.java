package com.example.carebuddy;

import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

public class FluCheckActivity extends AppCompatActivity {

    private CheckBox cbFever, cbAches, cbFatigue, cbRunnyNose, cbSneezing, cbSoreThroat, cbCough;
    private Button btnCalculateFlu;
    private String studentId;
    private ImageView ivHCBack;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flu_check);

        ivHCBack = findViewById(R.id.ivHCBack);

        studentId = getIntent().getStringExtra("STUDENT_ID");

        // Initialize Views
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
        // Variables to hold our weighted scores
        double fluScore = 0;
        double coldScore = 0;

        // Maximum possible scores to calculate percentages
        double maxFluScore = 10.0;
        double maxColdScore = 8.0;

        // --- APPLY WEIGHTS ---

        // High Flu Indicators
        if (cbFever.isChecked()) fluScore += 4;
        if (cbAches.isChecked()) fluScore += 3;
        if (cbFatigue.isChecked()) fluScore += 2;

        // High Cold Indicators
        if (cbRunnyNose.isChecked()) { coldScore += 3; fluScore += 0.5; }
        if (cbSneezing.isChecked()) { coldScore += 2; }

        // Shared Symptoms (Weighted differently)
        if (cbSoreThroat.isChecked()) { coldScore += 2; fluScore += 0.5; }
        if (cbCough.isChecked()) { coldScore += 1; fluScore += 1; }

        // --- CALCULATE PERCENTAGES ---
        int fluPercentage = (int) ((fluScore / maxFluScore) * 100);
        int coldPercentage = (int) ((coldScore / maxColdScore) * 100);

        // --- DETERMINE DIAGNOSIS ---
        String diagnosis;
        String action;

        if (fluScore == 0 && coldScore == 0) {
            diagnosis = "Healthy";
            action = "No symptoms detected. Child is cleared.";
        } else if (fluPercentage > 40 && fluPercentage > coldPercentage) {
            diagnosis = "Possible Influenza (Flu)";
            action = "High risk. Isolate child and contact parents to seek medical attention.";
        } else if (coldPercentage >= fluPercentage) {
            diagnosis = "Possible Common Cold";
            action = "Monitor child. Ensure hydration and rest. Not highly critical unless fever develops.";
        } else {
            diagnosis = "Mild Viral Symptoms";
            action = "Monitor child closely.";
        }

        // --- SHOW RESULTS ---
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Diagnosis: " + diagnosis);
        builder.setMessage(
                "Flu Probability: " + fluPercentage + "%\n" +
                        "Cold Probability: " + coldPercentage + "%\n\n" +
                        "Recommended Action:\n" + action
        );
        builder.setPositiveButton("Acknowledge & Save", (dialog, which) -> {
            // TODO: Upload this result to Supabase!
            finish();
        });
        builder.setNegativeButton("Back", null);
        builder.show();
    }
}