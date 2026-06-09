package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;

import org.json.JSONObject;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class ResetPasswordActivity extends BaseActivity {

    private ImageView ivBack;
    private EditText etCurrentPassword, etNewPassword, etConfirmNewPassword;
    private Button btnSubmit;
    private TextView tvTooltip;
    private String backupAccessToken = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reset_password);

        ivBack = findViewById(R.id.ivResetBack);
        etCurrentPassword = findViewById(R.id.etCurrentPassword);
        etNewPassword = findViewById(R.id.etNewPassword);
        etConfirmNewPassword = findViewById(R.id.etConfirmNewPassword);
        btnSubmit = findViewById(R.id.btnSubmitNewPassword);
        tvTooltip = findViewById(R.id.tvPasswordTooltip);

        ivBack.setOnClickListener(v -> finish());

        if (tvTooltip != null) {
            tvTooltip.setText("⚠️ Requirements: Minimum 6 characters, 1 uppercase, 1 lowercase, 1 digit, and 1 special symbol.");
        }

        // --- DEEP LINK INTERCEPTION LOOP ---
        // If opened via the email recovery link, extract the access token out of the URL fragment hash
        Intent intent = getIntent();
        if (intent != null && intent.getData() != null) {
            Uri data = intent.getData();
            String fragment = data.getFragment(); // Extracts parameters behind the '#' symbol
            if (fragment != null && fragment.contains("access_token=")) {
                backupAccessToken = extractParam(fragment, "access_token");
                // Disable current password field since they verified identity via email link
                etCurrentPassword.setEnabled(false);
                etCurrentPassword.setHint("Verified via Email Link");
            }
        }

        btnSubmit.setOnClickListener(v -> executePasswordUpdate());
    }

    private String extractParam(String fragment, String key) {
        for (String param : fragment.split("&")) {
            String[] pair = param.split("=");
            if (pair.length > 1 && pair[0].equals(key)) {
                return pair[1];
            }
        }
        return "";
    }

    private void executePasswordUpdate() {
        String current = etCurrentPassword.getText().toString();
        String nPass = etNewPassword.getText().toString();
        String cPass = etConfirmNewPassword.getText().toString();

        String passwordPattern = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&]{6,}$";

        if (etCurrentPassword.isEnabled() && current.isEmpty()) {
            Toast.makeText(this, "Please input your current password.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (nPass.isEmpty() || cPass.isEmpty()) {
            Toast.makeText(this, "Please complete all field requirements.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!nPass.equals(cPass)) {
            Toast.makeText(this, "New passwords do not match!", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!nPass.matches(passwordPattern)) {
            Toast.makeText(this, "Password does not meet complexity requirements!", Toast.LENGTH_LONG).show();
            return;
        }

        btnSubmit.setEnabled(false);
        btnSubmit.setText("Updating credentials...");

        // Resolve active authorization string tokens
        String activeToken = backupAccessToken.isEmpty() ? prefs.getString("access_token", "") : backupAccessToken;

        try {
            JSONObject jsonBody = new JSONObject();
            jsonBody.put("password", nPass);

            RequestBody body = RequestBody.create(jsonBody.toString(), MediaType.parse("application/json; charset=utf-8"));
            Request request = new Request.Builder()
                    .url(SUPABASE_URL + "/auth/v1/user")
                    .addHeader("apikey", SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + activeToken)
                    .put(body)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) {
                    runOnUiThread(() -> {
                        if (response.isSuccessful()) {
                            Toast.makeText(ResetPasswordActivity.this, "Password updated successfully! ✅", Toast.LENGTH_SHORT).show();

                            // Route back safely
                            if (!backupAccessToken.isEmpty()) {
                                Intent loginIntent = new Intent(ResetPasswordActivity.this, MainActivity.class);
                                loginIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(loginIntent);
                            }
                            finish();
                        } else {
                            Toast.makeText(ResetPasswordActivity.this, "Reset failed. Link may be expired.", Toast.LENGTH_LONG).show();
                            btnSubmit.setEnabled(true);
                            btnSubmit.setText("Apply Password Reset");
                        }
                    });
                }
                @Override public void onFailure(@NonNull Call call, @NonNull IOException e) {}
            });
        } catch (Exception e) { e.printStackTrace(); }
    }
}