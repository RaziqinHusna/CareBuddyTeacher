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

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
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
    }

    @Override
    protected void onResume() {
        super.onResume();
        showLoadingSpinner(true);
        fetchStudents();
    }

    @Override
    protected void onPageSwipedToRefresh() {
        Log.d("CAREBUDDY_STUDENTS", "Fired swipe refresh on student roster views.");
        fetchStudents();
    }

    private void fetchStudents() {
        if (classId == null || classId.isEmpty()) {
            showLoadingSpinner(false);
            hideSwipeRefreshRing();
            return;
        }

        String accessToken = prefs.getString("access_token", "");

        repository.fetchDetailedStudentsByClass(classId, accessToken, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_STUDENTS", "Network error fetching detailed roster", e);
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    Toast.makeText(StudentListActivity.this, "Connection error", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        JSONArray jsonArray = new JSONArray(resp.body().string());
                        studentList.clear();
                        StringBuilder studentIdsBuilder = new StringBuilder();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject studentObj = jsonArray.getJSONObject(i);
                            String sId = studentObj.optString("id");

                            studentList.add(new StudentModel(
                                    sId,
                                    studentObj.optString("full_name", "Unknown"),
                                    studentObj.optString("image_url", "")
                            ));

                            studentIdsBuilder.append(sId);
                            if (i < jsonArray.length() - 1) studentIdsBuilder.append(",");
                        }

                        runOnUiThread(() -> {
                            tvStudentCount.setText(studentList.size() + " Student(s)");
                            if (!studentList.isEmpty()) {
                                fetchTodayAttendanceProgress(accessToken);
                                fetchWeeklyHealthProgress(studentIdsBuilder.toString(), accessToken);
                            } else {
                                studentAdapter.notifyDataSetChanged();
                                showLoadingSpinner(false);
                                hideSwipeRefreshRing();
                            }
                        });
                    } else {
                        runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
                }
            }
        });
    }

    private void fetchTodayAttendanceProgress(String token) {
        int totalStudents = studentList.size();
        if (totalStudents == 0) return;

        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        repository.fetchAttendanceByClassAndDate(classId, todayDate, token, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_STUDENTS", "Failed fetching progress rates", e);
                runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        JSONArray jsonArray = new JSONArray(resp.body().string());
                        HashSet<String> attendedStudentIds = new HashSet<>();
                        for (int i = 0; i < jsonArray.length(); i++) {
                            annotationsForAttendance(jsonArray.getJSONObject(i), attendedStudentIds);
                        }

                        for (StudentModel student : studentList) {
                            student.setPresentToday(attendedStudentIds.contains(student.getId()));
                        }

                        runOnUiThread(() -> {
                            updateProgressUI(attendedStudentIds.size(), totalStudents);
                            studentAdapter.notifyDataSetChanged();
                        });
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void fetchWeeklyHealthProgress(String studentIds, String token) {
        int totalStudents = studentList.size();
        if (totalStudents == 0 || studentIds.isEmpty()) {
            runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
            return;
        }

        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.SUNDAY);
        cal.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - cal.get(Calendar.DAY_OF_WEEK));
        String startOfWeekDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

        repository.fetchWeeklyHealthRecordsByStudents(studentIds, startOfWeekDate, token, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_STUDENTS", "Failed fetching weekly health metrics summary", e);
                runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        JSONArray jsonArray = new JSONArray(resp.body().string());
                        HashMap<String, HashSet<String>> healthMap = new HashMap<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            String sId = record.optString("student_id");
                            healthMap.putIfAbsent(sId, new HashSet<>());
                            healthMap.get(sId).add(record.optString("type"));
                        }

                        int completedChecks = 0;
                        for (StudentModel student : studentList) {
                            HashSet<String> tasksDone = healthMap.get(student.getId());
                            if (tasksDone != null) {
                                student.setHasScalp(tasksDone.contains("SCALP"));
                                student.setHasSkin(tasksDone.contains("SKIN"));
                                student.setHasFlu(tasksDone.contains("FLU"));
                                completedChecks += tasksDone.size();
                            } else {
                                student.setHasScalp(false);
                                student.setHasSkin(false);
                                student.setHasFlu(false);
                            }
                        }

                        int finalCompletedChecks = completedChecks;
                        runOnUiThread(() -> {
                            updateHealthProgressUI(finalCompletedChecks, totalStudents * 3);
                            studentAdapter.notifyDataSetChanged();

                            // --- TERMINATE LOGIC SPINNER PHASES UPON FINAL PASSTHROUGH SUCCESS ---
                            showLoadingSpinner(false);
                            hideSwipeRefreshRing();
                        });
                    } else {
                        runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
                }
            }
        });
    }

    private void annotationsForAttendance(JSONObject item, HashSet<String> targetSet) {
        if (item != null) {
            targetSet.add(item.optString("student_id"));
        }
    }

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


    private void updateHealthProgressUI(int completedChecks, int totalPossibleChecks) {
        int progress = (totalPossibleChecks == 0) ? 0 : (int) (((float) completedChecks / totalPossibleChecks) * 100);
        healthProgress.setProgress(progress);
        healthProgressText.setText(progress + "%");
    }
}