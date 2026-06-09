package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONObject;
import java.io.IOException;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity {

    private EditText etEmail, etPassword;
    private Button btnLogin;
    private CheckBox cbRememberMe;
    private OkHttpClient client;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        androidx.core.splashscreen.SplashScreen.installSplashScreen(this);

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);
        long sessionExpiry = prefs.getLong("session_expiry", 0);

        if (System.currentTimeMillis() < sessionExpiry) {
            goToDashboard();
            return;
        }

        setContentView(R.layout.activity_main);

        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);
        cbRememberMe = findViewById(R.id.cbRememberMe);

        client = SupabaseClientProvider.getInstance();

        String savedEmail = prefs.getString("saved_email", "");
        if (!savedEmail.isEmpty()) {
            etEmail.setText(savedEmail);
            cbRememberMe.setChecked(true);
        }

        btnLogin.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();
            String password = etPassword.getText().toString().trim();

            if (!email.isEmpty() && !password.isEmpty()) {
                loginTeacher(email, password);
            } else {
                Toast.makeText(MainActivity.this, "Please fill in all fields", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loginTeacher(String email, String password) {
        btnLogin.setEnabled(false);
        btnLogin.setText("Signing In...");

        try {
            MediaType JSON = MediaType.parse("application/json; charset=utf-8");
            JSONObject jsonBody = new JSONObject();
            jsonBody.put("email", email);
            jsonBody.put("password", password);

            RequestBody body = RequestBody.create(jsonBody.toString(), JSON);
            Request request = new Request.Builder()
                    .url(SupabaseService.SUPABASE_URL + "/auth/v1/token?grant_type=password")
                    .addHeader("apikey", SupabaseService.SUPABASE_ANON_KEY)
                    .addHeader("Content-Type", "application/json")
                    .post(body)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    Log.e("CAREBUDDY_LOGIN", "Network Failure: " + e.getMessage());
                    runOnUiThread(() -> {
                        Toast.makeText(MainActivity.this, "Network Error", Toast.LENGTH_LONG).show();
                        resetButton();
                    });
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                    try (Response resp = response) {
                        if (resp.body() == null) return;
                        String responseData = resp.body().string();

                        runOnUiThread(() -> {
                            try {
                                if (resp.isSuccessful()) {
                                    JSONObject jsonResponse = new JSONObject(responseData);
                                    JSONObject user = jsonResponse.optJSONObject("user");
                                    JSONObject metadata = user != null ? user.optJSONObject("user_metadata") : null;
                                    String role = metadata != null ? metadata.optString("role", "none") : "none";

                                    if ("teacher".equals(role)) {
                                        String accessToken = jsonResponse.optString("access_token", "");
                                        String teacherId = user.optString("id", "");
                                        String teacherName = metadata.optString("name", metadata.optString("full_name", "Teacher"));
                                        String avatarUrl = metadata.optString("avatar_url", "");
                                        String kindergartenId = metadata.optString("kindergarten_id", "");

                                        SharedPreferences.Editor editor = prefs.edit();
                                        editor.putString("access_token", accessToken);
                                        editor.putString("teacher_name", teacherName);
                                        editor.putString("teacher_id", teacherId);
                                        editor.putString("teacher_avatar", avatarUrl);
                                        editor.putString("kindergarten_id", kindergartenId);

                                        long expiryTime = System.currentTimeMillis() + (1L * 60 * 60 * 1000);
                                        editor.putLong("session_expiry", expiryTime);

                                        if (cbRememberMe.isChecked()) {
                                            editor.putString("saved_email", email);
                                        } else {
                                            editor.remove("saved_email");
                                        }
                                        editor.apply();

                                        Toast.makeText(MainActivity.this, "Welcome Back!", Toast.LENGTH_SHORT).show();
                                        goToDashboard();
                                    } else {
                                        Toast.makeText(MainActivity.this, "Access Denied: Teachers only.", Toast.LENGTH_LONG).show();
                                    }
                                } else {
                                    Toast.makeText(MainActivity.this, "Invalid email or password", Toast.LENGTH_LONG).show();
                                }
                            } catch (Exception e) {
                                Log.e("CAREBUDDY_LOGIN", "JSON Parsing Error: " + e.getMessage());
                                Toast.makeText(MainActivity.this, "Error parsing server data.", Toast.LENGTH_SHORT).show();
                            } finally {
                                resetButton();
                            }
                        });
                    }
                }
            });
        } catch (Exception e) {
            resetButton();
        }
    }

    private void goToDashboard() {
        Intent intent = new Intent(MainActivity.this, DashboardActivity.class);
        startActivity(intent);
        finish();
    }

    private void resetButton() {
        btnLogin.setEnabled(true);
        btnLogin.setText("Sign In");
    }
}