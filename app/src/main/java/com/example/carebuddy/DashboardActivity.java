package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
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
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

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
        Request request = new Request.Builder().url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        classList.clear();
                        StringBuilder classIdsBuilder = new StringBuilder();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject classObj = jsonArray.getJSONObject(i);
                            String id = classObj.optString("id");
                            classList.add(new ClassModel(id, classObj.optString("name", "Unnamed Class"), classObj.optString("description", "Tap to view students"), classObj.optString("image_url", ""), 0, 0, 0));
                            classIdsBuilder.append(id);
                            if (i < jsonArray.length() - 1) classIdsBuilder.append(",");
                        }
                        if (classList.size() > 0) fetchStudentsForDashboard(classIdsBuilder.toString());
                    } catch (Exception e) { e.printStackTrace(); }
                } else if (response.code() == 401 || response.code() == 403) {
                    runOnUiThread(() -> showTimeoutDialog());
                }
            }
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
        int currentDay = cal.get(Calendar.DAY_OF_WEEK);
        cal.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - currentDay);
        String startOfWeekDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/health_records?student_id=in.(" + studentIds + ")&created_at=gte." + startOfWeekDate + "&select=student_id,type";

        Request request = new Request.Builder().url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        java.util.HashMap<String, java.util.HashSet<String>> studentToChecksMap = new java.util.HashMap<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            studentToChecksMap.putIfAbsent(record.optString("student_id"), new java.util.HashSet<>());
                            studentToChecksMap.get(record.optString("student_id")).add(record.optString("type"));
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

                        int finalOverallProgress = (totalPossibleChecksOverall == 0) ? 0 : (int) (((float) totalCompletedChecksOverall / totalPossibleChecksOverall) * 100);
                        int finalCompletedClasses = fullyCompletedClasses;

                        runOnUiThread(() -> {
                            classAdapter.notifyDataSetChanged();
                            ((ProgressBar) findViewById(R.id.pbOverallProgress)).setProgress(finalOverallProgress);
                            ((TextView) findViewById(R.id.tvOverallPercentage)).setText(finalOverallProgress + "%");
                            ((TextView) findViewById(R.id.tvClassesCompleted)).setText(finalCompletedClasses + "/" + classList.size() + " Class Completed");
                        });
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
        });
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