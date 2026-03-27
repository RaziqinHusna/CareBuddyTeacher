package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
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

import android.os.Handler;
import android.os.Looper;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Window;
import android.widget.Button;

import java.util.Calendar;
import java.text.SimpleDateFormat;
import java.util.Locale;
import android.view.View;

public class DashboardActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private ImageView ivMenuToggle;
    private TextView tvWelcomeName;
    private TextView btnSignOut;
    private ImageView ivTeacherProfile; // ADDED THIS

    // RECYCLER VIEW VARIABLES
    private RecyclerView rvClasses;
    private ClassAdapter classAdapter;
    private List<ClassModel> classList;

    private SharedPreferences prefs;
    private OkHttpClient client;

    // --- TIMEOUT VARIABLES ---
    private Handler inactivityHandler;
    private Runnable inactivityRunnable;
    private static final long INACTIVITY_TIMEOUT = 7200000;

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
        ivTeacherProfile = findViewById(R.id.ivTeacherProfile); // LINKED THIS

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        // SET TEACHER NAME
        String teacherName = prefs.getString("teacher_name", "Teacher");
        tvWelcomeName.setText("Welcome, Teacher " + teacherName + "!");

        // LOAD TEACHER PROFILE PICTURE WITH GLIDE
        String avatarUrl = prefs.getString("teacher_avatar", "");
        if (!avatarUrl.isEmpty()) {
            Glide.with(this)
                    .load(avatarUrl)
                    .circleCrop()
                    .into(ivTeacherProfile);
        }

        TextView tvWeekRange = findViewById(R.id.tvWeekRange);
        TextView tvViewRequirementsToggle = findViewById(R.id.tvViewRequirementsToggle);
        LinearLayout layoutRequirementsDropdown = findViewById(R.id.layoutRequirementsDropdown);

        // 1. Calculate Current Week (Sunday to Saturday) safely
        Calendar calendar = Calendar.getInstance();
        calendar.setFirstDayOfWeek(Calendar.SUNDAY);

        // Find how many days to subtract to get back to Sunday
        int currentDay = calendar.get(Calendar.DAY_OF_WEEK);
        calendar.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - currentDay);

        SimpleDateFormat monthDayFormat = new SimpleDateFormat("MMMM d", Locale.getDefault());
        String startOfWeek = monthDayFormat.format(calendar.getTime());

        // Add 6 days to get to Saturday of the same week
        calendar.add(Calendar.DAY_OF_YEAR, 6);
        SimpleDateFormat fullDateFormat = new SimpleDateFormat("MMMM d, yyyy", Locale.getDefault());
        String endOfWeek = fullDateFormat.format(calendar.getTime());

        tvWeekRange.setText("Week of\n" + startOfWeek + " - " + endOfWeek);

        // 2. Handle Dropdown Toggle
        tvViewRequirementsToggle.setOnClickListener(v -> {
            if (layoutRequirementsDropdown.getVisibility() == View.GONE) {
                layoutRequirementsDropdown.setVisibility(View.VISIBLE);
                tvViewRequirementsToggle.setText("ⓘ Hide Requirements   ▲");
            } else {
                layoutRequirementsDropdown.setVisibility(View.GONE);
                tvViewRequirementsToggle.setText("ⓘ View Requirements   ▼");
            }
        });

        // SETUP RECYCLER VIEW
        rvClasses = findViewById(R.id.rvClasses);
        rvClasses.setLayoutManager(new LinearLayoutManager(this));
        classList = new ArrayList<>();
        // FIX: Passed "this" context so the adapter can use Glide and Clicks
        classAdapter = new ClassAdapter(this, classList);
        rvClasses.setAdapter(classAdapter);

        ivMenuToggle.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        btnSignOut.setOnClickListener(v -> signOutUser());

        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                drawerLayout.closeDrawer(GravityCompat.START);
            } else {
                Toast.makeText(this, item.getTitle() + " clicked", Toast.LENGTH_SHORT).show();
                drawerLayout.closeDrawer(GravityCompat.START);
            }
            return true;
        });

        fetchClasses();

        // Initialize the inactivity timer
        inactivityHandler = new Handler(Looper.getMainLooper());
        inactivityRunnable = () -> showTimeoutDialog();
        startInactivityTimer();
    }

    // --- INACTIVITY TIMER LOGIC ---
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        resetInactivityTimer(); // Resets the clock every time the user touches the screen
    }

    private void startInactivityTimer() {
        inactivityHandler.postDelayed(inactivityRunnable, INACTIVITY_TIMEOUT);
    }

    private void resetInactivityTimer() {
        inactivityHandler.removeCallbacks(inactivityRunnable);
        startInactivityTimer();
    }

    private void showTimeoutDialog() {
        // Clear session data immediately
        SharedPreferences.Editor editor = prefs.edit();
        editor.remove("access_token");
        editor.putLong("session_expiry", 0);
        editor.apply();

        // Create and show custom dialog
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_timeout);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setCancelable(false); // Forces them to click the button

        Button btnReturnLogin = dialog.findViewById(R.id.btnReturnLogin);
        btnReturnLogin.setOnClickListener(v -> {
            dialog.dismiss();
            Intent intent = new Intent(DashboardActivity.this, MainActivity.class);
            startActivity(intent);
            finish();
        });

        dialog.show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Prevent memory leaks when leaving the activity
        if (inactivityHandler != null) {
            inactivityHandler.removeCallbacks(inactivityRunnable);
        }
    }

    // 1. Fetch Classes assigned to Teacher
    private void fetchClasses() {
        String teacherId = prefs.getString("teacher_id", "");
        String accessToken = prefs.getString("access_token", "");

        if (teacherId.isEmpty() || accessToken.isEmpty()) return;

        String url = SUPABASE_URL + "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=*";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("CAREBUDDY_DASH", "Network error fetching classes", e);
            }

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
                            String name = classObj.optString("name", "Unnamed Class");
                            String imageUrl = classObj.optString("image_url", "");
                            String desc = classObj.optString("description", "Tap to view students");

                            classList.add(new ClassModel(id, name, desc, imageUrl, 0, 0, 0));

                            classIdsBuilder.append(id);
                            if (i < jsonArray.length() - 1) classIdsBuilder.append(",");
                        }

                        // Start Step 2: Fetch students for these classes
                        if (classList.size() > 0) {
                            fetchStudentsForDashboard(classIdsBuilder.toString());
                        } else {
                            runOnUiThread(() -> classAdapter.notifyDataSetChanged());
                        }

                    } catch (Exception e) {
                        Log.e("CAREBUDDY_DASH", "JSON Parsing Error", e);
                    }
                }
            }
        });
    }

    // 2. Fetch Students inside those classes
    private void fetchStudentsForDashboard(String classIds) {
        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/student?class_id=in.(" + classIds + ")&select=id,class_id";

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
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());

                        // Map Class ID -> List of Student IDs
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

                        // Start Step 3: Fetch health records for these students
                        if (studentIdsBuilder.length() > 0) {
                            fetchHealthRecordsForDashboard(studentIdsBuilder.toString(), classToStudentsMap);
                        } else {
                            runOnUiThread(() -> classAdapter.notifyDataSetChanged());
                        }

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    // 3. Fetch Records and Do the Math!
    private void fetchHealthRecordsForDashboard(String studentIds, java.util.HashMap<String, List<String>> classToStudentsMap) {
        // Calculate the start of this week (Sunday)
        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.SUNDAY);
        int currentDay = cal.get(Calendar.DAY_OF_WEEK);
        cal.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - currentDay);
        String startOfWeekDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        String url = SUPABASE_URL + "/rest/v1/health_records?student_id=in.(" + studentIds + ")&created_at=gte." + startOfWeekDate + "&select=student_id,type";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());

                        // Map Student ID -> Set of completed checks ("SCALP", "SKIN", "FLU")
                        java.util.HashMap<String, java.util.HashSet<String>> studentToChecksMap = new java.util.HashMap<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            String sId = record.optString("student_id");
                            String type = record.optString("type");

                            studentToChecksMap.putIfAbsent(sId, new java.util.HashSet<>());
                            studentToChecksMap.get(sId).add(type);
                        }

                        // --- THE MATHEMATICS ---
                        int totalPossibleChecksOverall = 0;
                        int totalCompletedChecksOverall = 0;
                        int fullyCompletedClasses = 0;

                        for (ClassModel classModel : classList) {
                            List<String> studentsInThisClass = classToStudentsMap.get(classModel.getId());

                            if (studentsInThisClass != null && !studentsInThisClass.isEmpty()) {
                                int totalStudentsInClass = studentsInThisClass.size();
                                int possibleChecksForClass = totalStudentsInClass * 3; // Scalp, Skin, Flu
                                int completedChecksForClass = 0;
                                int fullyCheckedStudents = 0;

                                for (String sId : studentsInThisClass) {
                                    java.util.HashSet<String> checksDone = studentToChecksMap.get(sId);
                                    if (checksDone != null) {
                                        completedChecksForClass += checksDone.size();
                                        if (checksDone.size() == 3) {
                                            fullyCheckedStudents++;
                                        }
                                    }
                                }

                                // Update individual class metrics
                                int classProgress = (int) (((float) completedChecksForClass / possibleChecksForClass) * 100);
                                int pendingStudents = totalStudentsInClass - fullyCheckedStudents;

                                classModel.setProgressPercentage(classProgress);
                                classModel.setPendingStudents(pendingStudents);

                                // Add to overall totals
                                totalPossibleChecksOverall += possibleChecksForClass;
                                totalCompletedChecksOverall += completedChecksForClass;

                                if (pendingStudents == 0) fullyCompletedClasses++;
                            }
                        }

                        // Calculate overall percentage
                        int finalOverallProgress = (totalPossibleChecksOverall == 0) ? 0 :
                                (int) (((float) totalCompletedChecksOverall / totalPossibleChecksOverall) * 100);

                        int finalCompletedClasses = fullyCompletedClasses;
                        int totalClasses = classList.size();

                        // --- UPDATE THE UI ---
                        runOnUiThread(() -> {
                            classAdapter.notifyDataSetChanged();

                            // Update Top Dashboard Card
                            ProgressBar pbOverallProgress = findViewById(R.id.pbOverallProgress);
                            TextView tvOverallPercentage = findViewById(R.id.tvOverallPercentage);
                            TextView tvClassesCompleted = findViewById(R.id.tvClassesCompleted); // The ID we added earlier

                            pbOverallProgress.setProgress(finalOverallProgress);
                            tvOverallPercentage.setText(finalOverallProgress + "%");
                            tvClassesCompleted.setText(finalCompletedClasses + "/" + totalClasses + " Class Completed");
                        });

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void signOutUser() {
        SharedPreferences.Editor editor = prefs.edit();
        editor.clear();
        editor.apply();

        Toast.makeText(this, "Signed out successfully", Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(DashboardActivity.this, MainActivity.class);
        startActivity(intent);
        finish();
    }
}