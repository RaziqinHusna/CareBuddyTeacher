package com.example.carebuddy;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.google.android.material.navigation.NavigationView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class DashboardActivity extends BaseActivity {

    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private ImageView ivMenuToggle, ivTeacherProfile, ivNotification;
    private TextView tvWelcomeName, btnSignOut;
    private RecyclerView rvClasses;
    private ClassAdapter classAdapter;
    private List<ClassModel> classList;

    @Override
    protected void onCreate(Bundle Bundle) {
        super.onCreate(Bundle);
        setContentView(R.layout.activity_dashboard);

        drawerLayout = findViewById(R.id.drawerLayout);
        navigationView = findViewById(R.id.navigationView);
        ivMenuToggle = findViewById(R.id.ivMenuToggle);
        tvWelcomeName = findViewById(R.id.tvWelcomeName);
        btnSignOut = findViewById(R.id.btnSignOut);
        ivTeacherProfile = findViewById(R.id.ivTeacherProfile);
        ivNotification = findViewById(R.id.ivNotification);

        ivNotification.setOnClickListener(v -> startActivity(new Intent(DashboardActivity.this, NotificationActivity.class)));

        String teacherName = prefs.getString("teacher_name", "Teacher");
        tvWelcomeName.setText("Welcome, Teacher " + teacherName + "!");

        String avatarUrl = prefs.getString("teacher_avatar", "");
        if (!avatarUrl.isEmpty()) {
            Glide.with(this).load(avatarUrl).circleCrop().into(ivTeacherProfile);
        }

        setupWeekRange();
        setupRequirementsToggle();

        rvClasses = findViewById(R.id.rvClasses);
        rvClasses.setLayoutManager(new LinearLayoutManager(this));
        classList = new ArrayList<>();
        classAdapter = new ClassAdapter(this, classList);
        rvClasses.setAdapter(classAdapter);

        ivMenuToggle.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        btnSignOut.setOnClickListener(v -> signOutUser());

        setupNavigationDrawer();
    }

    private void setupWeekRange() {
        TextView tvWeekRange = findViewById(R.id.tvWeekRange);
        Calendar calendar = Calendar.getInstance();
        calendar.setFirstDayOfWeek(Calendar.SUNDAY);
        calendar.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - calendar.get(Calendar.DAY_OF_WEEK));

        SimpleDateFormat monthDayFormat = new SimpleDateFormat("MMMM d", Locale.getDefault());
        String startOfWeek = monthDayFormat.format(calendar.getTime());

        calendar.add(Calendar.DAY_OF_YEAR, 6);
        SimpleDateFormat fullDateFormat = new SimpleDateFormat("MMMM d, yyyy", Locale.getDefault());
        String endOfWeek = fullDateFormat.format(calendar.getTime());

        tvWeekRange.setText("Week of\n" + startOfWeek + " - " + endOfWeek);
    }

    private void setupRequirementsToggle() {
        TextView tvViewRequirementsToggle = findViewById(R.id.tvViewRequirementsToggle);
        LinearLayout layoutRequirementsDropdown = findViewById(R.id.layoutRequirementsDropdown);

        tvViewRequirementsToggle.setOnClickListener(v -> {
            if (layoutRequirementsDropdown.getVisibility() == View.GONE) {
                layoutRequirementsDropdown.setVisibility(View.VISIBLE);
                tvViewRequirementsToggle.setText("ⓘ Hide Requirements   ▲");
            } else {
                layoutRequirementsDropdown.setVisibility(View.GONE);
                tvViewRequirementsToggle.setText("ⓘ View Requirements   ▼");
            }
        });
    }

    private void setupNavigationDrawer() {
        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                drawerLayout.closeDrawer(GravityCompat.START);
            } else if (id == R.id.nav_analytics) {
                drawerLayout.closeDrawer(GravityCompat.START);
                startActivity(new Intent(DashboardActivity.this, TeacherAnalyticsActivity.class));
                finish(); // Keeps tasks lightweight
            } else if (id == R.id.nav_settings) {
                drawerLayout.closeDrawer(GravityCompat.START);
                startActivity(new Intent(DashboardActivity.this, SettingsActivity.class));
                finish(); // Routes cleanly to settings hub
            }
            return true;
        });
    }

    @Override
    protected void onPageSwipedToRefresh() {
        Log.d("CAREBUDDY_DASH", "User triggered swipe refresh, updating class indices...");
        // Re-triggers your baseline dataset synchronization pipeline
        fetchClassesData();
    }


    @Override
    protected void onResume() {
        super.onResume();
        // Displays the global material indeterminate spinner over the UI layout container
        showLoadingSpinner(true);
        fetchClassesData();
    }

    private void fetchClassesData() {
        String teacherId = prefs.getString("teacher_id", "");
        String accessToken = prefs.getString("access_token", "");

        if (teacherId.isEmpty() || accessToken.isEmpty()) {
            showTimeoutDialog();
            return;
        }

        repository.fetchClasses(teacherId, accessToken, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_DASH", "Failed to fetch classes", e);
                // --- FIX: Stop the loaders on failure ---
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    Toast.makeText(DashboardActivity.this, "Network Error: Failed to load classes", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (!resp.isSuccessful() || resp.body() == null) return;
                    String responseData = resp.body().string();
                    JSONArray jsonArray = new JSONArray(responseData);

                    int savedClassCount = prefs.getInt("class_count", 0);
                    int currentClassCount = jsonArray.length();

                    if (currentClassCount > savedClassCount && savedClassCount != 0) {
                        runOnUiThread(() -> {
                            Toast.makeText(DashboardActivity.this, "New Class Assigned!", Toast.LENGTH_LONG).show();
                            updateDotVisibility(true);
                        });
                    }
                    prefs.edit().putInt("class_count", currentClassCount).apply();

                    classList.clear();
                    StringBuilder classIdsBuilder = new StringBuilder();

                    for (int i = 0; i < currentClassCount; i++) {
                        JSONObject classObj = jsonArray.getJSONObject(i);
                        String id = classObj.optString("id");
                        classList.add(new ClassModel(
                                id,
                                classObj.optString("name", "Unnamed Class"),
                                classObj.optString("description", "Tap to view students"),
                                classObj.optString("image_url", ""),
                                0, 0, 0
                        ));
                        classIdsBuilder.append(id);
                        if (i < currentClassCount - 1) classIdsBuilder.append(",");
                    }

                    if (classList.size() > 0) {
                        fetchStudentsForDashboard(classIdsBuilder.toString(), accessToken);
                    } else {
                        runOnUiThread(() -> classAdapter.notifyDataSetChanged());
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void fetchStudentsForDashboard(String classIds, String token) {
        repository.fetchStudents(classIds, token, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_DASH", "Failed to fetch students", e);
                // --- FIX: Stop the loaders on failure ---
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    Toast.makeText(DashboardActivity.this, "Network Error: Failed to load student data", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (!resp.isSuccessful() || resp.body() == null) return;
                    JSONArray jsonArray = new JSONArray(resp.body().string());
                    HashMap<String, List<String>> classToStudentsMap = new HashMap<>();
                    StringBuilder studentIdsBuilder = new StringBuilder();

                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject studentObj = jsonArray.getJSONObject(i);
                        String studentId = studentObj.optString("id");
                        String classId = studentObj.optString("class_id");

                        classToStudentsMap.putIfAbsent(classId, new ArrayList<>());
                        classToStudentsMap.get(classId).add(studentId);
                        studentIdsBuilder.append(studentId);
                        if (i < jsonArray.length() - 1) studentIdsBuilder.append(",");
                    }

                    if (studentIdsBuilder.length() > 0) {
                        fetchHealthRecordsForDashboard(studentIdsBuilder.toString(), classToStudentsMap, token);
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void fetchHealthRecordsForDashboard(String studentIds, HashMap<String, List<String>> classToStudentsMap, String token) {
        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.SUNDAY);
        cal.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - cal.get(Calendar.DAY_OF_WEEK));
        String startOfWeekDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

        repository.fetchHealthRecords(studentIds, startOfWeekDate, token, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_DASH", "Failed to fetch health records", e);
                // --- FIX: Stop the loaders on failure ---
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    Toast.makeText(DashboardActivity.this, "Network Error: Failed to load updates", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (!resp.isSuccessful() || resp.body() == null) return;
                    JSONArray jsonArray = new JSONArray(resp.body().string());
                    HashMap<String, HashSet<String>> studentToChecksMap = new HashMap<>();

                    for (int i = 0; i < jsonArray.length(); i++) {
                        JSONObject record = jsonArray.getJSONObject(i);
                        String sId = record.optString("student_id");
                        String type = record.optString("type");
                        studentToChecksMap.putIfAbsent(sId, new HashSet<>());
                        studentToChecksMap.get(sId).add(type);
                    }

                    int totalPossibleChecksOverall = 0;
                    int totalCompletedChecksOverall = 0;
                    int fullyCompletedClasses = 0;

                    for (ClassModel classModel : classList) {
                        List<String> studentsInThisClass = classToStudentsMap.get(classModel.getId());
                        if (studentsInThisClass != null && !studentsInThisClass.isEmpty()) {
                            int totalStudentsInClass = studentsInThisClass.size();
                            int possibleChecksForClass = totalStudentsInClass * 3;
                            int completedChecksForClass = 0;
                            int fullyCheckedStudents = 0;

                            for (String sId : studentsInThisClass) {
                                HashSet<String> checksDone = studentToChecksMap.get(sId);
                                if (checksDone != null) {
                                    completedChecksForClass += checksDone.size();
                                    if (checksDone.size() == 3) fullyCheckedStudents++;
                                }
                            }

                            classModel.setProgressPercentage((int) (((float) completedChecksForClass / possibleChecksForClass) * 100));
                            classModel.setPendingStudents(totalStudentsInClass - fullyCheckedStudents);

                            totalPossibleChecksOverall += possibleChecksForClass;
                            totalCompletedChecksOverall += completedChecksForClass;
                            if (totalStudentsInClass - fullyCheckedStudents == 0) fullyCompletedClasses++;
                        }
                    }

                    int finalOverallProgress = (totalPossibleChecksOverall == 0) ? 0 :
                            (int) (((float) totalCompletedChecksOverall / totalPossibleChecksOverall) * 100);

                    int finalCompletedClasses = fullyCompletedClasses;
                    int finalPending = totalPossibleChecksOverall - totalCompletedChecksOverall;

                    runOnUiThread(() -> {
                        classAdapter.notifyDataSetChanged();
                        checkFridayReminder(finalPending, token);
                        ((ProgressBar) findViewById(R.id.pbOverallProgress)).setProgress(finalOverallProgress);
                        ((TextView) findViewById(R.id.tvOverallPercentage)).setText(finalOverallProgress + "%");
                        ((TextView) findViewById(R.id.tvClassesCompleted)).setText(finalCompletedClasses + "/" + classList.size() + " Class Completed");

                        showLoadingSpinner(false);   // Dismisses full-screen loader overlay
                        hideSwipeRefreshRing();
                    });
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void checkFridayReminder(int totalPending, String token) {
        Calendar calendar = Calendar.getInstance();
        if (calendar.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY && totalPending > 0) {
            String todayStr = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
            String alertKey = "friday_notif_sent_" + todayStr;

            if (!prefs.getBoolean(alertKey, false)) {
                showCustomSystemDialog(String.valueOf(totalPending));
                pushFridayAlertToCloud("Pending Weekly Health Checks",
                        "You have " + totalPending + " student health checks remaining for this week.", token);
                prefs.edit().putBoolean(alertKey, true).apply();
            }
        }
    }

    private void showCustomSystemDialog(String count) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_friday_reminder);
        TextView tvPendingCount = dialog.findViewById(R.id.tvPendingCount);
        if (tvPendingCount != null) tvPendingCount.setText(count + " Checks Pending");
        dialog.findViewById(R.id.btnGoToChecklist).setOnClickListener(v -> dialog.dismiss());
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setCancelable(false);
        dialog.show();
    }

    private void pushFridayAlertToCloud(String title, String message, String token) {
        try {
            JSONObject payload = new JSONObject();
            payload.put("teacher_id", prefs.getString("teacher_id", ""));
            payload.put("title", title);
            payload.put("message", message);
            payload.put("type", "SYSTEM");
            payload.put("priority", "NORMAL");
            payload.put("is_read", false);
            payload.put("kindergarten_id", prefs.getString("kindergarten_id", ""));

            RequestBody body = RequestBody.create(payload.toString(), okhttp3.MediaType.parse("application/json; charset=utf-8"));
            Request request = new Request.Builder()
                    .url(SupabaseService.SUPABASE_URL + "/rest/v1/notifications")
                    .post(body)
                    .addHeader("apikey", SupabaseService.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + token)
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) {
                    if (response.isSuccessful()) {
                        runOnUiThread(() -> updateDotVisibility(true));
                    }
                }
                @Override public void onFailure(@NonNull Call call, @NonNull IOException e) {}
            });
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void signOutUser() {
        prefs.edit().clear().apply();
        Intent intent = new Intent(DashboardActivity.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }


}