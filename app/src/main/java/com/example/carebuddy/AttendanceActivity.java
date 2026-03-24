package com.example.carebuddy;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import okhttp3.MediaType;
import okhttp3.RequestBody;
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

public class AttendanceActivity extends AppCompatActivity {

    private ImageView ivAttBack;
    private TextView tvAttClassName;
    private RecyclerView rvAttendanceList;
    private Button btnSubmitAttendance;

    private AttendanceAdapter adapter;
    private List<AttendanceStudentModel> studentList;

    private String classId;
    private String className;
    private OkHttpClient client;
    private SharedPreferences prefs;

    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_attendance);

        classId = getIntent().getStringExtra("CLASS_ID");
        className = getIntent().getStringExtra("CLASS_NAME");

        ivAttBack = findViewById(R.id.ivAttBack);
        tvAttClassName = findViewById(R.id.tvAttClassName);
        rvAttendanceList = findViewById(R.id.rvAttendanceList);
        btnSubmitAttendance = findViewById(R.id.btnSubmitAttendance);

        if (className != null) tvAttClassName.setText(className);

        ivAttBack.setOnClickListener(v -> finish());

        rvAttendanceList.setLayoutManager(new LinearLayoutManager(this));
        studentList = new ArrayList<>();
        adapter = new AttendanceAdapter(this, studentList);
        rvAttendanceList.setAdapter(adapter);

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        fetchStudentsForAttendance();

        btnSubmitAttendance.setOnClickListener(v -> submitAttendanceData());
    }

    private void fetchStudentsForAttendance() {
        if (classId == null) return;
        String accessToken = prefs.getString("access_token", "");

        String url = SUPABASE_URL + "/rest/v1/student?class_id=eq." + classId + "&select=*";
        Request request = new Request.Builder().url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        studentList.clear();
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject obj = jsonArray.getJSONObject(i);
                            String id = obj.optString("id");
                            String fullName = obj.optString("full_name", "Unknown");
                            String imageUrl = obj.optString("image_url", "");
                            studentList.add(new AttendanceStudentModel(id, fullName, imageUrl));
                        }
                        runOnUiThread(() -> adapter.notifyDataSetChanged());
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void submitAttendanceData() {
        List<AttendanceStudentModel> finalData = adapter.getStudentList();

        for (AttendanceStudentModel student : finalData) {
            if (student.getStatus().equals("None")) {
                Toast.makeText(this, "Please mark attendance for all students!", Toast.LENGTH_LONG).show();
                return; // Stop the save process
            }
        }

        // 1. Disable button so teacher doesn't double-click it
        runOnUiThread(() -> {
            btnSubmitAttendance.setEnabled(false);
            btnSubmitAttendance.setText("Saving...");
        });

        // 2. Build the JSON Array Payload for Bulk Insert
        JSONArray payloadArray = new JSONArray();
        try {
            for (AttendanceStudentModel student : finalData) {
                JSONObject record = new JSONObject();
                record.put("class_id", classId);
                record.put("student_id", student.getId());
                record.put("status", student.getStatus());
                record.put("remarks", student.getRemarks());

                payloadArray.put(record);
            }
        } catch (Exception e) {
            Log.e("CAREBUDDY_ATTENDANCE", "Error building JSON", e);
            return;
        }

        // 3. Send to Supabase via POST
        String accessToken = prefs.getString("access_token", "");

        // THE FIX 1: If your login token expired, fallback to the Anon Key to prevent 401 errors!
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        String url = SUPABASE_URL + "/rest/v1/attendance";

        MediaType JSON = MediaType.parse("application/json; charset=utf-8");
        RequestBody body = RequestBody.create(payloadArray.toString(), JSON);

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(body)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("CAREBUDDY_ATTENDANCE", "Network Error", e);
                runOnUiThread(() -> {
                    Toast.makeText(AttendanceActivity.this, "Network Error! Try again.", Toast.LENGTH_SHORT).show();
                    btnSubmitAttendance.setEnabled(true);
                    btnSubmitAttendance.setText("Save Attendance");
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    runOnUiThread(() -> {
                        Toast.makeText(AttendanceActivity.this, "Attendance Saved Successfully! ✅", Toast.LENGTH_LONG).show();
                        finish(); // Closes the attendance screen and goes back to the class list
                    });
                } else {
                    // THE FIX 2: Read the actual error from Supabase and show it in the Toast
                    String errText = response.body().string();
                    Log.e("CAREBUDDY_ATTENDANCE", "Database Error: " + errText);

                    runOnUiThread(() -> {
                        String shortError = "Failed to save.";
                        try {
                            // Try to grab the exact "message" from the Supabase JSON error
                            JSONObject errObj = new JSONObject(errText);
                            shortError = errObj.optString("message", errText);
                        } catch (Exception ignored) {}

                        Toast.makeText(AttendanceActivity.this, "Error: " + shortError, Toast.LENGTH_LONG).show();
                        btnSubmitAttendance.setEnabled(true);
                        btnSubmitAttendance.setText("Save Attendance");
                    });
                }
            }
        });
    }
}