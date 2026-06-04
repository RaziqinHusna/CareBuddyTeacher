package com.example.carebuddy;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.widget.LinearLayout;
import com.bumptech.glide.Glide;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.util.Calendar;
import java.text.SimpleDateFormat;
import java.util.Locale;
import android.view.View;

public class DashboardActivity extends BaseActivity {

    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private ImageView ivMenuToggle;
    private TextView tvWelcomeName;
    private TextView btnSignOut;
    private ImageView ivTeacherProfile;
    private ImageView ivNotification;

    private RecyclerView rvClasses;
    private ClassAdapter classAdapter;
    private List<ClassModel> classList;

    private SharedPreferences prefs;
    private OkHttpClient client;

    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        drawerLayout = findViewById(R.id.drawerLayout);
        navigationView = findViewById(R.id.navigationView);
        ivMenuToggle = findViewById(R.id.ivMenuToggle);
        tvWelcomeName = findViewById(R.id.tvWelcomeName);
        btnSignOut = findViewById(R.id.btnSignOut);
        ivTeacherProfile = findViewById(R.id.ivTeacherProfile);
        ivNotification = findViewById(R.id.ivNotification);

        ivNotification.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, NotificationActivity.class);
            startActivity(intent);
        });

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        // UI header setup
        String teacherName = prefs.getString("teacher_name", "Teacher");
        tvWelcomeName.setText("Welcome, Teacher " + teacherName + "!");

        String avatarUrl = prefs.getString("teacher_avatar", "");
        if (!avatarUrl.isEmpty()) {
            Glide.with(this).load(avatarUrl).circleCrop().into(ivTeacherProfile);
        }

        setupWeekRange();
        setupRequirementsToggle();

        // dynamic class list setup based on assigned teacher ID
        rvClasses = findViewById(R.id.rvClasses);
        rvClasses.setLayoutManager(new LinearLayoutManager(this));
        classList = new ArrayList<>();
        classAdapter = new ClassAdapter(this, classList);
        rvClasses.setAdapter(classAdapter);

        ivMenuToggle.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        btnSignOut.setOnClickListener(v -> signOutUser());

        setupNavigationDrawer();
    }

    // calculates current week range for the dashboard display
    private void setupWeekRange() {
        TextView tvWeekRange = findViewById(R.id.tvWeekRange);
        Calendar calendar = Calendar.getInstance();
        calendar.setFirstDayOfWeek(Calendar.SUNDAY);
        int currentDay = calendar.get(Calendar.DAY_OF_WEEK);
        calendar.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - currentDay);

        SimpleDateFormat monthDayFormat = new SimpleDateFormat("MMMM d", Locale.getDefault());
        String startOfWeek = monthDayFormat.format(calendar.getTime());

        calendar.add(Calendar.DAY_OF_YEAR, 6);
        SimpleDateFormat fullDateFormat = new SimpleDateFormat("MMMM d, yyyy", Locale.getDefault());
        String endOfWeek = fullDateFormat.format(calendar.getTime());

        tvWeekRange.setText("Week of\n" + startOfWeek + " - " + endOfWeek);
    }

    private void showUrgentAlert(String title, String message) {
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("UNDERSTOOD", (dialog, which) -> dialog.dismiss())
                .setIcon(R.drawable.logo) // Stay on brand!
                .show();
    }

    private String getTodayDateString() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
    }

    // expandable requirements guide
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
            }
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // background protection to re-verify session on resume
        fetchClasses();
    }

    // fetching classes assigned to teacher
    private void fetchClasses() {
        String teacherId = prefs.getString("teacher_id", "");
        String accessToken = prefs.getString("access_token", "");

        if (teacherId.isEmpty() || accessToken.isEmpty()) {
            showTimeoutDialog();
            return;
        }

        String url = SUPABASE_URL + "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=*";
        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("CAREBUDDY_DASH", "Failed to fetch classes", e);
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        String responseData = response.body().string();
                        JSONArray jsonArray = new JSONArray(responseData);

                        // --- NEW ASSIGNMENT NOTIFICATION LOGIC ---
                        int savedClassCount = prefs.getInt("class_count", 0);
                        int currentClassCount = jsonArray.length();

                        if (currentClassCount > savedClassCount && savedClassCount != 0) {
                            // This indicates a new class was added by the admin since the last check
                            runOnUiThread(() -> {
                                Toast.makeText(DashboardActivity.this,
                                        "New Class Assigned! Check your notifications.",
                                        Toast.LENGTH_LONG).show();

                                // If you have a red dot for notifications, show it here
                                if (findViewById(R.id.vNotificationDot) != null) {
                                    findViewById(R.id.vNotificationDot).setVisibility(View.VISIBLE);
                                }
                            });
                        }

                        // Update the saved count for the next check
                        prefs.edit().putInt("class_count", currentClassCount).apply();
                        // ------------------------------------------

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
                            fetchStudentsForDashboard(classIdsBuilder.toString());
                        } else {
                            // Handle empty class state if necessary
                            runOnUiThread(() -> classAdapter.notifyDataSetChanged());
                        }

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                } else if (response.code() == 401 || response.code() == 403) {
                    runOnUiThread(() -> showTimeoutDialog());
                }
            }
        });
    }

    private void showCustomSystemDialog(String diseaseOrCount) {
        runOnUiThread(() -> {
            String todayKey = "reminded_friday_" + getTodayDateString();
            if (prefs.getBoolean(todayKey, false)) return;

            Dialog dialog = new Dialog(this);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setContentView(R.layout.dialog_friday_reminder);

            TextView tvPendingCount = dialog.findViewById(R.id.tvPendingCount);
            Button btnGoToChecklist = dialog.findViewById(R.id.btnGoToChecklist);
            TextView tvDismissFriday = dialog.findViewById(R.id.tvDismissFriday);

            if (tvPendingCount != null) tvPendingCount.setText(diseaseOrCount + " Checks Pending");
            if (btnGoToChecklist != null) btnGoToChecklist.setOnClickListener(v -> dialog.dismiss());
            if (tvDismissFriday != null) tvDismissFriday.setOnClickListener(v -> dialog.dismiss());

            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.setCancelable(false);
            dialog.show();
        });
    }

    // fetch students for class
    private void fetchStudentsForDashboard(String classIds) {
        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/student?class_id=in.(" + classIds + ")&select=id,class_id";
        Request request = new Request.Builder().url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        java.util.HashMap<String, List<String>> classToStudentsMap = new java.util.HashMap<>();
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
                        if (studentIdsBuilder.length() > 0) fetchHealthRecordsForDashboard(studentIdsBuilder.toString(), classToStudentsMap);
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
        });
    }

    // health check overview: calculation (1 student = 3 tasks)
    private void fetchHealthRecordsForDashboard(String studentIds, java.util.HashMap<String, List<String>> classToStudentsMap) {
        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.SUNDAY);
        cal.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - cal.get(Calendar.DAY_OF_WEEK));
        String startOfWeekDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/health_records?student_id=in.(" + studentIds + ")&created_at=gte." + startOfWeekDate + "&select=student_id,type,result";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try (ResponseBody responseBody = response.body()) {
                        JSONArray jsonArray = new JSONArray(responseBody.string());
                        java.util.HashMap<String, java.util.HashSet<String>> studentToChecksMap = new java.util.HashMap<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            String sId = record.optString("student_id");
                            String type = record.optString("type");
                            studentToChecksMap.putIfAbsent(sId, new java.util.HashSet<>());
                            studentToChecksMap.get(sId).add(type);
                        }

                        int totalPossibleChecksOverall = 0; //Node 1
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
                                    java.util.HashSet<String> checksDone = studentToChecksMap.get(sId);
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

                        // Node 2: totalPossibleChecksOverall == 0
                        // Node 3: ? 0
                        int finalOverallProgress = (totalPossibleChecksOverall == 0) ? 0 :
                                (int) (((float) totalCompletedChecksOverall / totalPossibleChecksOverall) * 100); //Node 4

                        int finalCompletedClasses = fullyCompletedClasses;
                        int finalPending = totalPossibleChecksOverall - totalCompletedChecksOverall;

                        runOnUiThread(() -> { // Node 5
                            classAdapter.notifyDataSetChanged();
                            checkFridayReminder(finalPending);
                            ((ProgressBar) findViewById(R.id.pbOverallProgress)).setProgress(finalOverallProgress);

                            ((TextView) findViewById(R.id.tvOverallPercentage)).setText(finalOverallProgress + "%");
                            ((TextView) findViewById(R.id.tvClassesCompleted)).setText(finalCompletedClasses + "/" + classList.size() + " Class Completed");
                        });

                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
        });
    }

    private void checkFridayReminder(int totalPending) {
        Calendar calendar = Calendar.getInstance();
        int dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK);
        String todayStr = getTodayDateString();
        String alertKey = "friday_notif_sent_" + todayStr;
        boolean alreadySent = prefs.getBoolean(alertKey, false);

        // Triggers explicitly on Friday if any child health checks are missing for the week
        if (dayOfWeek == Calendar.FRIDAY && totalPending > 0 && !alreadySent) {
            // 1. Fire the custom visual pop-up modal on login/screen layout initialization
            showCustomSystemDialog(String.valueOf(totalPending));

            // 2. Build explicit content string configurations to match your app standard
            String title = "Pending Weekly Health Checks";
            String message = "You have " + totalPending + " student health checks remaining for this week. Please finish them before the weekend.";

            // 3. Write record row directly to Supabase to update notification counts and the main Bell dot
            pushFridayAlertToCloud(title, message);

            // Prevent multiple network execution requests or spam loops within the current tracking session day
            prefs.edit().putBoolean(alertKey, true).apply();
        }
    }

    private void pushFridayAlertToCloud(String title, String message) {
        String teacherId = prefs.getString("teacher_id", "");
        String accessToken = prefs.getString("access_token", "");
        String savedKindergartenId = prefs.getString("kindergarten_id", "");

        try {
            JSONObject payload = new JSONObject();
            payload.put("teacher_id", teacherId);
            payload.put("title", title);
            payload.put("message", message);
            payload.put("type", "SYSTEM");
            payload.put("priority", "NORMAL");
            payload.put("is_read", false);

            if (savedKindergartenId != null && !savedKindergartenId.trim().isEmpty()) {
                payload.put("kindergarten_id", savedKindergartenId);
            }

            okhttp3.RequestBody body = okhttp3.RequestBody.create(payload.toString(), okhttp3.MediaType.parse("application/json; charset=utf-8"));
            Request request = new Request.Builder()
                    .url(SUPABASE_URL + "/rest/v1/notifications")
                    .post(body)
                    .addHeader("apikey", SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + accessToken)
                    .addHeader("Prefer", "resolution=merge-duplicates") // Merge-duplicates constraint bypass protection
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    if (response.isSuccessful()) {
                        Log.d("CAREBUDDY_FRIDAY", "Friday checklist notification synced to database successfully.");
                        // Force update local layout view layer notification elements immediately
                        runOnUiThread(() -> {
                            if (findViewById(R.id.vNotificationDot) != null) {
                                findViewById(R.id.vNotificationDot).setVisibility(View.VISIBLE);
                            }
                        });
                    } else {
                        Log.e("CAREBUDDY_FRIDAY", "Failed syncing Friday checklist notification: " + response.code());
                    }
                }
                @Override public void onFailure(Call call, IOException e) {
                    Log.e("CAREBUDDY_FRIDAY", "Network connectivity exception routing reminder alerts", e);
                }
            });
        } catch (Exception e) { e.printStackTrace(); }
    }


    private void signOutUser() {
        SharedPreferences.Editor editor = prefs.edit();
        editor.clear();
        editor.apply();
        Intent intent = new Intent(DashboardActivity.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}