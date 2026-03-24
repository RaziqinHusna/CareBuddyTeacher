package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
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
    private Button btnTakeAttendance; // Added Button reference

    private RecyclerView rvStudents;
    private StudentAdapter studentAdapter;
    private List<StudentModel> studentList;

    private String classId;
    private String className;

    private OkHttpClient client;
    private SharedPreferences prefs;
    private ProgressBar pbClassProgress;
    private TextView tvProgressText;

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
        btnTakeAttendance = findViewById(R.id.btnTakeAttendance); // Initialize Button
        pbClassProgress = findViewById(R.id.pbClassProgress);
        tvProgressText = findViewById(R.id.tvProgressText);

        if (className != null) {
            tvHeaderClassName.setText(className);
        }

        ivBackButton.setOnClickListener(v -> finish());

        // THE NEW CODE: Hook up the Attendance Button
        btnTakeAttendance.setOnClickListener(v -> {
            Intent intent = new Intent(StudentListActivity.this, AttendanceActivity.class);
            intent.putExtra("CLASS_ID", classId);
            intent.putExtra("CLASS_NAME", className);
            startActivity(intent);
        });

        // Setup Recycler View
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

        // Query: SELECT * FROM student WHERE class_id = this_class_id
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

                            // THE FIX: Look for "full_name" instead of "name"
                            String fullName = studentObj.optString("full_name", "Unknown Student");
                            String imageUrl = studentObj.optString("image_url", "");

                            studentList.add(new StudentModel(id, fullName, imageUrl));
                        }

                        // Update the UI
                        runOnUiThread(() -> {
                            studentAdapter.notifyDataSetChanged();
                            // Dynamically set the student count text!
                            tvStudentCount.setText(studentList.size() + " students");

                            fetchTodayAttendanceProgress();
                        });

                    } catch (Exception e) {
                        Log.e("CAREBUDDY_STUDENTS", "JSON Parsing Error", e);
                    }
                } else {
                    Log.e("CAREBUDDY_STUDENTS", "Supabase Error: " + response.code());
                    runOnUiThread(() -> Toast.makeText(StudentListActivity.this, "Failed to load students", Toast.LENGTH_SHORT).show());
                }
            }
        });
    }


    private void fetchTodayAttendanceProgress() {
        if (studentList.size() == 0) {
            updateProgressUI(0);
            return;
        }

        // Get Today's Date in SQL format (YYYY-MM-DD)
        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String accessToken = prefs.getString("access_token", "");

        // Query to count how many attendance rows exist for this class TODAY
        String url = SUPABASE_URL + "/rest/v1/attendance?class_id=eq." + classId + "&date=eq." + todayDate + "&select=id";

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

                        // Calculate math: (Records Today / Total Students) * 100
                        int recordsFound = jsonArray.length();
                        int totalStudents = studentList.size();

                        // Prevent going over 100% if there are duplicate saves
                        if (recordsFound > totalStudents) recordsFound = totalStudents;

                        int percentage = (int) (((float) recordsFound / totalStudents) * 100);

                        runOnUiThread(() -> updateProgressUI(percentage));

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void updateProgressUI(int progress) {
        pbClassProgress.setProgress(progress);
        tvProgressText.setText(progress + "%");

        // Optional UI Polish: Change the button text if attendance is done!
        if (progress == 100) {
            btnTakeAttendance.setText("Update Today's Attendance");
            btnTakeAttendance.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#5A7184"))); // Changed to parseColor
        } else {
            btnTakeAttendance.setText("Take Today's Attendance");
            btnTakeAttendance.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#d1544e"))); // Changed to parseColor
        }
    }
}
