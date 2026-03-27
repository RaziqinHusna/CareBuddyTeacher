package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class StudentListActivity extends AppCompatActivity {

    private ImageView ivBackButton;
    private TextView tvHeaderClassName;
    private TextView tvStudentCount;
    private Button btnTakeAttendance;

    private RecyclerView rvStudents;
    private StudentAdapter studentAdapter;
    private List<StudentModel> studentList;

    private String classId;
    private String className;

    private OkHttpClient client;
    private SharedPreferences prefs;
    private ProgressBar pbClassProgress;
    private TextView tvProgressText;

    // --- NEW HEALTH PROGRESS VARIABLES ---
    private ProgressBar healthProgress;
    private TextView healthProgressText;

    // --- PASTE YOUR SUPABASE CREDENTIALS HERE ---
    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_list);

        classId = getIntent().getStringExtra("CLASS_ID");
        className = getIntent().getStringExtra("CLASS_NAME");

        ivBackButton = findViewById(R.id.ivBackButton);
        tvHeaderClassName = findViewById(R.id.tvHeaderClassName);
        tvStudentCount = findViewById(R.id.tvStudentCount);
        btnTakeAttendance = findViewById(R.id.btnTakeAttendance);
        pbClassProgress = findViewById(R.id.pbClassProgress);
        tvProgressText = findViewById(R.id.tvProgressText);

        // --- BIND NEW VIEWS ---
        healthProgress = findViewById(R.id.healthProgress);
        healthProgressText = findViewById(R.id.healthProgressText);

        if (className != null) {
            tvHeaderClassName.setText(className);
        }

        ivBackButton.setOnClickListener(v -> finish());

        // FIRES DIRECTLY TO ATTENDANCE ACTIVITY (No Popup)
        btnTakeAttendance.setOnClickListener(v -> {
            Intent intent = new Intent(StudentListActivity.this, AttendanceActivity.class);
            intent.putExtra("CLASS_ID", classId);
            intent.putExtra("CLASS_NAME", className);
            startActivity(intent);
        });

        rvStudents = findViewById(R.id.rvStudents);
        rvStudents.setLayoutManager(new LinearLayoutManager(this));
        studentList = new ArrayList<>();
        studentAdapter = new StudentAdapter(this, studentList);
        rvStudents.setAdapter(studentAdapter);

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        fetchStudents();
    }

    private void fetchStudents() {
        if (classId == null || classId.isEmpty()) return;

        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/student?class_id=eq." + classId + "&select=*";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("CAREBUDDY_STUDENTS", "Network error fetching students", e);
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    String responseData = response.body().string();
                    try {
                        JSONArray jsonArray = new JSONArray(responseData);
                        studentList.clear();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject studentObj = jsonArray.getJSONObject(i);
                            String id = studentObj.optString("id");
                            String fullName = studentObj.optString("full_name", "Unknown Student");
                            String imageUrl = studentObj.optString("image_url", "");

                            studentList.add(new StudentModel(id, fullName, imageUrl));
                        }

                        runOnUiThread(() -> {
                            studentAdapter.notifyDataSetChanged();
                            tvStudentCount.setText(studentList.size() + " Student(s)");

                            // Trigger both progress calculations
                            fetchTodayAttendanceProgress();
                            fetchWeeklyHealthProgress();
                        });

                    } catch (Exception e) {
                        Log.e("CAREBUDDY_STUDENTS", "JSON Parsing Error", e);
                    }
                } else {
                    runOnUiThread(() -> Toast.makeText(StudentListActivity.this, "Failed to load students", Toast.LENGTH_SHORT).show());
                }
            }
        });
    }

    private void fetchTodayAttendanceProgress() {
        int totalStudents = studentList.size();
        if (totalStudents == 0) {
            runOnUiThread(() -> updateProgressUI(0, 0));
            return;
        }

        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String accessToken = prefs.getString("access_token", "");

        // THE FIX: Changed 'select=id' to 'select=student_id' so we know exactly WHO attended
        String url = SUPABASE_URL + "/rest/v1/attendance?class_id=eq." + classId + "&date=eq." + todayDate + "&select=student_id";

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

                        // Map out who is present today
                        HashSet<String> attendedStudentIds = new HashSet<>();
                        for (int i = 0; i < jsonArray.length(); i++) {
                            attendedStudentIds.add(jsonArray.getJSONObject(i).optString("student_id"));
                        }

                        // Update our student models!
                        for (StudentModel student : studentList) {
                            student.setPresentToday(attendedStudentIds.contains(student.getId()));
                        }

                        int recordsFound = attendedStudentIds.size();
                        if (recordsFound > totalStudents) recordsFound = totalStudents;

                        int finalRecordsFound = recordsFound;
                        runOnUiThread(() -> {
                            updateProgressUI(finalRecordsFound, totalStudents);
                            studentAdapter.notifyDataSetChanged(); // Refresh the visual ticks!
                        });

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void updateProgressUI(int attendedCount, int totalStudents) {
        int progress = (totalStudents == 0) ? 0 : (int) (((float) attendedCount / totalStudents) * 100);

        pbClassProgress.setProgress(progress);
        tvProgressText.setText(progress + "%");

        if (totalStudents > 0 && attendedCount >= totalStudents) {
            btnTakeAttendance.setText("Update Today's Attendance (" + attendedCount + "/" + totalStudents + ")");
            // THE FIX: Much lighter, softer gray
            btnTakeAttendance.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#CFD8DC")));
        } else {
            btnTakeAttendance.setText("Take Today's Attendance (" + attendedCount + "/" + totalStudents + ")");
            btnTakeAttendance.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#d1544e"))); // CareBuddy Red
        }
    }

    private void fetchWeeklyHealthProgress() {
        int totalStudents = studentList.size();
        if (totalStudents == 0) {
            runOnUiThread(() -> updateHealthProgressUI(0, 0));
            return;
        }

        StringBuilder studentIdsBuilder = new StringBuilder();
        for (int i = 0; i < studentList.size(); i++) {
            studentIdsBuilder.append(studentList.get(i).getId());
            if (i < studentList.size() - 1) studentIdsBuilder.append(",");
        }
        String studentIds = studentIdsBuilder.toString();

        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setFirstDayOfWeek(java.util.Calendar.SUNDAY);
        int currentDay = cal.get(java.util.Calendar.DAY_OF_WEEK);
        cal.add(java.util.Calendar.DAY_OF_YEAR, java.util.Calendar.SUNDAY - currentDay);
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
            public void onFailure(Call call, IOException e) { }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());

                        // student_id -> Set of completed tasks (e.g. "SCALP", "SKIN")
                        java.util.HashMap<String, HashSet<String>> healthMap = new java.util.HashMap<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            String sId = record.optString("student_id");
                            String type = record.optString("type");

                            healthMap.putIfAbsent(sId, new HashSet<>());
                            healthMap.get(sId).add(type);
                        }

                        // Now distribute those tasks to our student models
                        for (StudentModel student : studentList) {
                            HashSet<String> tasksDone = healthMap.get(student.getId());
                            if (tasksDone != null) {
                                student.setHasScalp(tasksDone.contains("SCALP"));
                                student.setHasSkin(tasksDone.contains("SKIN"));
                                student.setHasFlu(tasksDone.contains("FLU"));
                            } else {
                                student.setHasScalp(false);
                                student.setHasSkin(false);
                                student.setHasFlu(false);
                            }
                        }

                        // Calculate total unique tasks for the progress bar
                        int completedChecks = 0;
                        for (HashSet<String> checks : healthMap.values()) {
                            completedChecks += checks.size();
                        }
                        int totalPossibleChecks = totalStudents * 3; // 3 Checks per student (Scalp, Skin, Flu)

                        int finalCompletedChecks = completedChecks;
                        runOnUiThread(() -> {
                            updateHealthProgressUI(finalCompletedChecks, totalPossibleChecks);
                            studentAdapter.notifyDataSetChanged(); // Refresh the visual ticks!
                        });

                    } catch (Exception e) {
                        Log.e("CAREBUDDY_PROGRESS", "Error parsing health progress", e);
                    }
                }
            }
        });
    }

    private void updateHealthProgressUI(int completedChecks, int totalPossibleChecks) {
        int progress = (totalPossibleChecks == 0) ? 0 : (int) (((float) completedChecks / totalPossibleChecks) * 100);

        healthProgress.setProgress(progress);
        healthProgressText.setText(progress + "%");
    }
}