package com.example.carebuddy;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import com.bumptech.glide.Glide;
import com.google.android.material.navigation.NavigationView;
import org.json.JSONObject;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class SettingsActivity extends BaseActivity {

    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private ImageView ivMenuToggle, ivProfile, ivNotification;

    private TextView tvName, tvEmail, tvStaffId, tvPhoneValue, tvWelcomeName;
    private EditText etPhoneInput;
    private com.google.android.material.textfield.TextInputLayout layoutPhoneInput;
    private Button btnEditToggle, btnChangePassword; // Removed btnSidebarSignOut to prevent layout casting conflicts

    private boolean isEditMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        // 1. Structural Sidebar Layout Element Bindings
        drawerLayout = findViewById(R.id.drawerLayout);
        navigationView = findViewById(R.id.navigationView);
        ivMenuToggle = findViewById(R.id.ivMenuToggle);
        tvWelcomeName = findViewById(R.id.tvWelcomeName);
        ivNotification = findViewById(R.id.ivNotification);

        // 2. Core Profile Content Bindings
        ivProfile = findViewById(R.id.ivSettingsProfilePhoto);
        tvName = findViewById(R.id.tvSettingsName);
        tvEmail = findViewById(R.id.tvSettingsEmail);
        tvStaffId = findViewById(R.id.tvSettingsStaffId);
        tvPhoneValue = findViewById(R.id.tvSettingsPhoneValue);
        etPhoneInput = findViewById(R.id.etSettingsPhoneInput);
        layoutPhoneInput = findViewById(R.id.layoutPhoneInput);
        btnEditToggle = findViewById(R.id.btnSettingsEditToggle);
        btnChangePassword = findViewById(R.id.btnSettingsChangePassword);

        // 3. Listener Assignments with explicit validation checks
        if (ivNotification != null) {
            ivNotification.setOnClickListener(v -> startActivity(new Intent(this, NotificationActivity.class)));
        }
        if (ivMenuToggle != null) {
            ivMenuToggle.setOnClickListener(v -> {
                if (drawerLayout != null) drawerLayout.openDrawer(GravityCompat.START);
            });
        }

        if (btnChangePassword != null) {
            btnChangePassword.setOnClickListener(v -> {
                startActivity(new Intent(SettingsActivity.this, ResetPasswordActivity.class));
            });
        }

        if (btnEditToggle != null) {
            btnEditToggle.setOnClickListener(v -> {
                if (!isEditMode) {
                    isEditMode = true;
                    if (tvPhoneValue != null) tvPhoneValue.setVisibility(View.GONE);
                    if (layoutPhoneInput != null) layoutPhoneInput.setVisibility(View.VISIBLE);
                    if (etPhoneInput != null && tvPhoneValue != null) {
                        etPhoneInput.setText(tvPhoneValue.getText().toString().replace("📞  ", "").trim());
                    }
                    btnEditToggle.setText("Save Changes");
                    btnEditToggle.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#2E7D32"))); // Green
                } else {
                    savePhoneNumberToAuthMetadata();
                }
            });
        }

        // Also bind the baseline Sign Out text button if it exists as a separate layout view outside the menu resource
        View standaloneSignOut = findViewById(R.id.btnSignOut);
        if (standaloneSignOut != null) {
            standaloneSignOut.setOnClickListener(v -> signOutUser());
        }

        setupNavigationDrawer();
        loadTeacherProfileFields();
    }



    // REPLACE the setupNavigationDrawer() method inside SettingsActivity.java with this:
    private void setupNavigationDrawer() {
        if (navigationView == null) return;

        navigationView.setCheckedItem(R.id.nav_settings);
        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                if (drawerLayout != null) drawerLayout.closeDrawer(GravityCompat.START);
                startActivity(new Intent(SettingsActivity.this, DashboardActivity.class));
                finish(); // Exits settings to keep memory footprint flat
            } else if (id == R.id.nav_analytics) {
                if (drawerLayout != null) drawerLayout.closeDrawer(GravityCompat.START);
                startActivity(new Intent(SettingsActivity.this, TeacherAnalyticsActivity.class));
                finish(); // Routes cleanly to analytics
            } else if (id == R.id.nav_settings) {
                if (drawerLayout != null) drawerLayout.closeDrawer(GravityCompat.START);
            } else if (id == R.id.btnSignOut) {
                if (drawerLayout != null) drawerLayout.closeDrawer(GravityCompat.START);
                signOutUser();
            }
            return true;
        });
    }

    @Override
    protected void onPageSwipedToRefresh() {
        Log.d("CAREBUDDY_SETTINGS", "Manual profile details sync fired.");
        loadTeacherProfileFields();
        // Immediately dismiss the swipe icon wheel as fields are drawn instantaneously from memory cache
        new Handler(android.os.Looper.getMainLooper()).postDelayed(this::hideSwipeRefreshRing, 600);
    }

    private void loadTeacherProfileFields() {
        String teacherName = prefs.getString("teacher_name", "Teacher");
        String email = prefs.getString("teacher_email", "teacher@carebuddy.com");
        String staffId = prefs.getString("teacher_staff_id", "TCH-001");
        String phone = prefs.getString("teacher_phone", "N/A");
        String avatarUrl = prefs.getString("teacher_avatar", "");

        if (tvWelcomeName != null) tvWelcomeName.setText("Welcome, Teacher " + teacherName + "!");
        if (tvName != null) tvName.setText(teacherName);
        if (tvEmail != null) tvEmail.setText("✉️  " + email);
        if (tvPhoneValue != null) tvPhoneValue.setText("📞  " + phone);
        if (tvStaffId != null) tvStaffId.setText("Staff ID: " + staffId.toUpperCase());

        if (!avatarUrl.isEmpty() && ivProfile != null) {
            Glide.with(this).load(avatarUrl).circleCrop().into(ivProfile);

            if (navigationView != null && navigationView.getHeaderCount() > 0) {
                View headerView = navigationView.getHeaderView(0);
                ImageView ivHeaderProfile = headerView.findViewById(R.id.ivTeacherProfile);
                if (ivHeaderProfile != null) {
                    Glide.with(this).load(avatarUrl).circleCrop().into(ivHeaderProfile);
                }
            }
        }
    }

    private void savePhoneNumberToAuthMetadata() {
        String token = prefs.getString("access_token", "");
        String newPhone = etPhoneInput != null ? etPhoneInput.getText().toString().trim() : "";

        if (newPhone.isEmpty()) {
            Toast.makeText(this, "Phone number cannot be left blank", Toast.LENGTH_SHORT).show();
            return;
        }

        btnEditToggle.setEnabled(false);
        btnEditToggle.setText("Saving...");

        // Trigger the overlay loader to protect the page context from mid-request navigation actions
        showLoadingSpinner(true);

        try {
            JSONObject userMetaData = new JSONObject();
            userMetaData.put("phone", newPhone);

            JSONObject payload = new JSONObject();
            payload.put("data", userMetaData);

            RequestBody body = RequestBody.create(payload.toString(), MediaType.parse("application/json; charset=utf-8"));
            Request request = new Request.Builder()
                    .url(SUPABASE_URL + "/auth/v1/user")
                    .addHeader("apikey", SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .put(body)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) {
                    runOnUiThread(() -> {
                        showLoadingSpinner(false); // Stop loader overlay
                        if (response.isSuccessful()) {
                            Toast.makeText(SettingsActivity.this, "Profile updated successfully! ✅", Toast.LENGTH_SHORT).show();
                            prefs.edit().putString("teacher_phone", newPhone).apply();

                            btnEditToggle.setEnabled(true);
                            btnEditToggle.setText("Edit Profile");
                            btnEditToggle.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#d1544e")));

                            if (layoutPhoneInput != null) layoutPhoneInput.setVisibility(View.GONE);
                            if (tvPhoneValue != null) tvPhoneValue.setVisibility(View.VISIBLE);
                            isEditMode = false;
                            loadTeacherProfileFields();
                        } else {
                            btnEditToggle.setEnabled(true);
                            btnEditToggle.setText("Save Changes");
                            Toast.makeText(SettingsActivity.this, "Failed to modify settings.", Toast.LENGTH_SHORT).show();
                        }
                    });
                }

                @Override
                public void onFailure(@NonNull Call call, @NonNull java.io.IOException e) {
                    Log.e("CAREBUDDY_SETTINGS", "Failed altering user metadata path variables", e);
                    runOnUiThread(() -> {
                        btnEditToggle.setEnabled(true);
                        btnEditToggle.setText("Save Changes");
                        showLoadingSpinner(false); // Stop loader overlay
                        Toast.makeText(SettingsActivity.this, "Connection lost.", Toast.LENGTH_SHORT).show();
                    });
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
            showLoadingSpinner(false);
        }
    }
    private void signOutUser() {
        prefs.edit().clear().apply();
        Intent intent = new Intent(SettingsActivity.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}