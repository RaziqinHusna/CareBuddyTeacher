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

public class StudentListActivity extends BaseActivity {

    private ImageView ivBackButton;
    private TextView tvHeaderClassName, tvStudentCount, tvProgressText, healthProgressText;
    private Button btnTakeAttendance;
    private ProgressBar pbClassProgress, healthProgress;

    private RecyclerView rvStudents;
    private StudentAdapter studentAdapter;
    private List<StudentModel> studentList;

    private String classId, className;
    private OkHttpClient client;
    private SharedPreferences prefs;

    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_list);

        classId = getIntent().getStringExtra("CLASS_ID");
        className = getIntent().getStringExtra("CLASS_NAME");

        // UI Binding
        ivBackButton = findViewById(R.id.ivBackButton);
        tvHeaderClassName = findViewById(R.id.tvHeaderClassName);
        tvStudentCount = findViewById(R.id.tvStudentCount);
        btnTakeAttendance = findViewById(R.id.btnTakeAttendance);
        pbClassProgress = findViewById(R.id.pbClassProgress);
        tvProgressText = findViewById(R.id.tvProgressText);
        healthProgress = findViewById(R.id.healthProgress);
        healthProgressText = findViewById(R.id.healthProgressText);

        if (className != null) tvHeaderClassName.setText(className);
        ivBackButton.setOnClickListener(v -> finish());

        // navigation to attendance module
        btnTakeAttendance.setOnClickListener(v -> {
            Intent intent = new Intent(StudentListActivity.this, AttendanceActivity.class);
            intent.putExtra("CLASS_ID", classId);
            intent.putExtra("CLASS_NAME", className);
            startActivity(intent);
        });

        // dynamic student list setup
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
        // single source of truth: fetch latest data from Supabase on screen resume
        fetchStudents();
    }

    // pulls student roster for the selected class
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
                Log.e("CAREBUDDY_STUDENTS", "Network error", e);
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        studentList.clear();
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject studentObj = jsonArray.getJSONObject(i);
                            studentList.add(new StudentModel(studentObj.optString("id"), studentObj.optString("full_name", "Unknown"), studentObj.optString("image_url", "")));
                        }
                        runOnUiThread(() -> {
                            studentAdapter.notifyDataSetChanged();
                            tvStudentCount.setText(studentList.size() + " Student(s)");
                            fetchTodayAttendanceProgress();
                            fetchWeeklyHealthProgress();
                        });
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
        });
    }

    // tracking today's attendance state
    private void fetchTodayAttendanceProgress() {
        int totalStudents = studentList.size();
        if (totalStudents == 0) return;

        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/attendance?class_id=eq." + classId + "&date=eq." + todayDate + "&select=student_id";

        Request request = new Request.Builder().url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        HashSet<String> attendedStudentIds = new HashSet<>();
                        for (int i = 0; i < jsonArray.length(); i++) {
                            attendedStudentIds.add(jsonArray.getJSONObject(i).optString("student_id"));
                        }

                        for (StudentModel student : studentList) {
                            student.setPresentToday(attendedStudentIds.contains(student.getId()));
                        }

                        runOnUiThread(() -> {
                            updateProgressUI(attendedStudentIds.size(), totalStudents);
                            studentAdapter.notifyDataSetChanged();
                        });
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
        });
    }

    // handles attendance progress bar and button text
    private void updateProgressUI(int attendedCount, int totalStudents) {
        int progress = (totalStudents == 0) ? 0 : (int) (((float) attendedCount / totalStudents) * 100);
        pbClassProgress.setProgress(progress);
        tvProgressText.setText(progress + "%");

        if (totalStudents > 0 && attendedCount >= totalStudents) {
            btnTakeAttendance.setText("Update Today's Attendance (" + attendedCount + "/" + totalStudents + ")");
            btnTakeAttendance.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#CFD8DC")));
        } else {
            btnTakeAttendance.setText("Take Today's Attendance (" + attendedCount + "/" + totalStudents + ")");
            btnTakeAttendance.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#d1544e")));
        }
    }

    // triple-check system: SCALP, SKIN, and FLU (custom HashSets)
    private void fetchWeeklyHealthProgress() {
        int totalStudents = studentList.size();
        if (totalStudents == 0) return;

        StringBuilder studentIdsBuilder = new StringBuilder();
        for (int i = 0; i < studentList.size(); i++) {
            studentIdsBuilder.append(studentList.get(i).getId());
            if (i < studentList.size() - 1) studentIdsBuilder.append(",");
        }

        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setFirstDayOfWeek(java.util.Calendar.SUNDAY);
        cal.add(java.util.Calendar.DAY_OF_YEAR, java.util.Calendar.SUNDAY - cal.get(java.util.Calendar.DAY_OF_WEEK));
        String startOfWeekDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/health_records?student_id=in.(" + studentIdsBuilder.toString() + ")&created_at=gte." + startOfWeekDate + "&select=student_id,type";

        Request request = new Request.Builder().url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) { }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        java.util.HashMap<String, HashSet<String>> healthMap = new java.util.HashMap<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            String sId = record.optString("student_id");
                            healthMap.putIfAbsent(sId, new HashSet<>());
                            healthMap.get(sId).add(record.optString("type"));
                        }

                        // distributing task data to student models for visual ticks
                        int completedChecks = 0;
                        for (StudentModel student : studentList) {
                            HashSet<String> tasksDone = healthMap.get(student.getId());
                            if (tasksDone != null) {
                                student.setHasScalp(tasksDone.contains("SCALP"));
                                student.setHasSkin(tasksDone.contains("SKIN"));
                                student.setHasFlu(tasksDone.contains("FLU"));
                                completedChecks += tasksDone.size();
                            } else {
                                student.setHasScalp(false); student.setHasSkin(false); student.setHasFlu(false);
                            }
                        }

                        int finalCompletedChecks = completedChecks;
                        runOnUiThread(() -> {
                            updateHealthProgressUI(finalCompletedChecks, totalStudents * 3);
                            studentAdapter.notifyDataSetChanged();
                        });
                    } catch (Exception e) { e.printStackTrace(); }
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