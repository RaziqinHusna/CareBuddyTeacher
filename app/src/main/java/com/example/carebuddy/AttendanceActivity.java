package com.example.carebuddy;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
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
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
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

        // 1. Handle UI Back Button Click
        ivAttBack.setOnClickListener(v -> checkUnsavedChangesAndExit());

        // 2. Handle Physical Phone Back Button/Swipe
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                checkUnsavedChangesAndExit();
            }
        });

        rvAttendanceList.setLayoutManager(new LinearLayoutManager(this));
        studentList = new ArrayList<>();
        adapter = new AttendanceAdapter(this, studentList);
        rvAttendanceList.setAdapter(adapter);

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        fetchStudentsForAttendance();

        btnSubmitAttendance.setOnClickListener(v -> submitAttendanceData());
    }

    // --- NEW LOGIC: Check for changes before leaving ---
    private void checkUnsavedChangesAndExit() {
        boolean hasChanges = false;

        // Look through the list. If any student is NOT "None", they made a change.
        if (adapter != null && adapter.getStudentList() != null) {
            for (AttendanceStudentModel student : adapter.getStudentList()) {
                if (student.getStatus() != null && !student.getStatus().equals("None")) {
                    hasChanges = true;
                    break;
                }
            }
        }

        if (hasChanges) {
            showUnsavedWarningDialog();
        } else {
            finish(); // No changes made, safe to just leave
        }
    }

    private void showUnsavedWarningDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_unsaved_warning);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);

        Button btnCancel = dialog.findViewById(R.id.btnCancelExit);
        Button btnConfirm = dialog.findViewById(R.id.btnConfirmExit);

        btnCancel.setOnClickListener(v -> dialog.dismiss()); // Go back to editing

        btnConfirm.setOnClickListener(v -> {
            dialog.dismiss();
            finish(); // Force exit
        });

        dialog.show();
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

                        // Once students are loaded, check if attendance was already taken today!
                        fetchExistingAttendance();

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void fetchExistingAttendance() {
        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String accessToken = prefs.getString("access_token", "");

        String url = SUPABASE_URL + "/rest/v1/attendance?class_id=eq." + classId + "&date=eq." + todayDate + "&select=*";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // If it fails, just show the blank student list
                runOnUiThread(() -> adapter.notifyDataSetChanged());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());

                        // Loop through saved records and match them to our students
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            String studentId = record.optString("student_id");
                            String status = record.optString("status", "None");
                            String remarks = record.optString("remarks", "");

                            for (AttendanceStudentModel student : studentList) {
                                if (student.getId().equals(studentId)) {
                                    student.setStatus(status);
                                    student.setRemarks(remarks);
                                    break;
                                }
                            }
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
                // Update the UI so the adapter selects the correct radio buttons
                runOnUiThread(() -> adapter.notifyDataSetChanged());
            }
        });
    }

    private void submitAttendanceData() {
        List<AttendanceStudentModel> finalData = adapter.getStudentList();

        for (AttendanceStudentModel student : finalData) {
            if (student.getStatus() == null || student.getStatus().equals("None")) {
                Toast.makeText(this, "Please mark attendance for all students!", Toast.LENGTH_LONG).show();
                return;
            }
        }

        runOnUiThread(() -> {
            btnSubmitAttendance.setEnabled(false);
            btnSubmitAttendance.setText("Saving...");
        });

        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;
        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        // STEP 1: Delete any existing attendance records for TODAY to prevent duplicate rows
        String deleteUrl = SUPABASE_URL + "/rest/v1/attendance?class_id=eq." + classId + "&date=eq." + todayDate;

        Request deleteRequest = new Request.Builder()
                .url(deleteUrl)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .delete() // Send a DELETE request
                .build();

        client.newCall(deleteRequest).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    Toast.makeText(AttendanceActivity.this, "Network Error!", Toast.LENGTH_SHORT).show();
                    btnSubmitAttendance.setEnabled(true);
                    btnSubmitAttendance.setText("Save Attendance");
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                // STEP 2: Now that the old data is cleared, insert the updated data
                insertUpdatedAttendance(finalData, validAuthToken);
            }
        });
    }

    private void insertUpdatedAttendance(List<AttendanceStudentModel> finalData, String validAuthToken) {
        JSONArray payloadArray = new JSONArray();
        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        try {
            for (AttendanceStudentModel student : finalData) {
                JSONObject record = new JSONObject();
                record.put("class_id", classId);
                record.put("student_id", student.getId());
                record.put("status", student.getStatus());
                record.put("remarks", student.getRemarks());
                record.put("date", todayDate); // Make sure date is explicitly sent

                payloadArray.put(record);
            }
        } catch (Exception e) {
            return;
        }

        MediaType JSON = MediaType.parse("application/json; charset=utf-8");
        RequestBody body = RequestBody.create(payloadArray.toString(), JSON);
        String insertUrl = SUPABASE_URL + "/rest/v1/attendance";

        Request request = new Request.Builder()
                .url(insertUrl)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(body)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    Toast.makeText(AttendanceActivity.this, "Save Failed!", Toast.LENGTH_SHORT).show();
                    btnSubmitAttendance.setEnabled(true);
                    btnSubmitAttendance.setText("Save Attendance");
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                runOnUiThread(() -> {
                    if (response.isSuccessful()) {
                        Toast.makeText(AttendanceActivity.this, "Attendance Saved! ✅", Toast.LENGTH_LONG).show();
                        finish();
                    } else {
                        Toast.makeText(AttendanceActivity.this, "Database Error. Try again.", Toast.LENGTH_LONG).show();
                        btnSubmitAttendance.setEnabled(true);
                        btnSubmitAttendance.setText("Save Attendance");
                    }
                });
            }
        });
    }
}