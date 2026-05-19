package com.example.carebuddy;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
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

public class AttendanceActivity extends BaseActivity {

    private int targetStudentPositionMapping = -1;
    private static final int FILE_PICKER_REQUEST_CODE = 4222;
    private ImageView ivAttBack;
    private TextView tvAttClassName;
    private RecyclerView rvAttendanceList;
    private Button btnSubmitAttendance;

    private AttendanceAdapter adapter;
    private List<AttendanceStudentModel> studentList;

    private String classId, className;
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

        // Back button
        ivAttBack.setOnClickListener(v -> checkUnsavedChangesAndExit());

        // back button/swipe safeguard to prevent data loss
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

    public void openFilePickerForStudent(int position) {
        this.targetStudentPositionMapping = position;

        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*"); // Accepts image documents (png/jpg) as well as pdf configurations
        String[] mimeTypes = {"image/*", "application/pdf"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);

        startActivityForResult(Intent.createChooser(intent, "Select Medical Certificate"), FILE_PICKER_REQUEST_CODE);
    }

    // Add this platform callback structure to capture output streams smoothly
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_PICKER_REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            Uri selectedFileUri = data.getData();
            if (selectedFileUri != null && targetStudentPositionMapping != -1) {
                // Push selection references down into data structures natively
                studentList.get(targetStudentPositionMapping).setMcFileUri(selectedFileUri);

                // Notify adapter to map selection label strings neatly
                if (adapter != null) {
                    adapter.notifyItemChanged(targetStudentPositionMapping);
                }
                Toast.makeText(this, "MC linked successfully!", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // verification check before leaving the activity
    private void checkUnsavedChangesAndExit() {
        boolean hasChanges = false;
        if (adapter != null && adapter.getStudentList() != null) {
            for (AttendanceStudentModel student : adapter.getStudentList()) {
                if (student.getStatus() != null && !student.getStatus().equals("None")) {
                    hasChanges = true;
                    break;
                }
            }
        }

        if (hasChanges) showUnsavedWarningDialog();
        else finish();
    }

    private void showUnsavedWarningDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_unsaved_warning);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);

        dialog.findViewById(R.id.btnCancelExit).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnConfirmExit).setOnClickListener(v -> {
            dialog.dismiss();
            finish();
        });

        dialog.show();
    }

    // pulls the student roster for the class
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
                            studentList.add(new AttendanceStudentModel(obj.optString("id"), obj.optString("full_name", "Unknown"), obj.optString("image_url", "")));
                        }
                        fetchExistingAttendance();
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
        });
    }

    // pre-populates the list if attendance was already recorded today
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
                runOnUiThread(() -> adapter.notifyDataSetChanged());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            for (AttendanceStudentModel student : studentList) {
                                if (student.getId().equals(record.optString("student_id"))) {
                                    student.setStatus(record.optString("status", "None"));
                                    student.setRemarks(record.optString("remarks", ""));
                                    break;
                                }
                            }
                        }
                    } catch (Exception e) { e.printStackTrace(); }
                }
                runOnUiThread(() -> adapter.notifyDataSetChanged());
            }
        });
    }

    // Delete-then-Insert pattern
    private void submitAttendanceData() {
        List<AttendanceStudentModel> finalData = adapter.getStudentList();
        for (AttendanceStudentModel student : finalData) {
            if (student.getStatus() == null || student.getStatus().equals("None")) {
                Toast.makeText(this, "Please mark all students!", Toast.LENGTH_LONG).show();
                return;
            }
        }

        runOnUiThread(() -> {
            btnSubmitAttendance.setEnabled(false);
            btnSubmitAttendance.setText("Saving...");
        });

        String accessToken = prefs.getString("access_token", "");
        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        // Delete existing records for today
        String deleteUrl = SUPABASE_URL + "/rest/v1/attendance?class_id=eq."
                + classId + "&date=eq." + todayDate;
        Request deleteRequest = new Request.Builder()
                .url(deleteUrl)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + accessToken)
                .delete()
                .build();

        client.newCall(deleteRequest).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> resetButton());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                // Batch insert new clean records
                insertUpdatedAttendance(finalData, accessToken);
            }
        });
    }

    private void insertUpdatedAttendance(List<AttendanceStudentModel> finalData, String accessToken) {
        JSONArray payloadArray = new JSONArray();
        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        try {
            for (AttendanceStudentModel student : finalData) {
                JSONObject record = new JSONObject();
                record.put("class_id", classId);
                record.put("student_id", student.getId());
                record.put("status", student.getStatus());
                record.put("remarks", student.getRemarks());
                record.put("date", todayDate);
                payloadArray.put(record);
            }
        } catch (Exception e) { return; }

        RequestBody body = RequestBody.create(payloadArray.toString(), MediaType.parse("application/json; charset=utf-8"));
        Request request = new Request.Builder()
                .url(SUPABASE_URL + "/rest/v1/attendance")
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + accessToken)
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> resetButton());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                runOnUiThread(() -> {
                    if (response.isSuccessful()) {
                        Toast.makeText(AttendanceActivity.this, "Attendance Saved! ✅", Toast.LENGTH_LONG).show();
                        finish();
                    } else {
                        resetButton();
                        Toast.makeText(AttendanceActivity.this, "Database Error.", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void resetButton() {
        btnSubmitAttendance.setEnabled(true);
        btnSubmitAttendance.setText("Save Attendance");
    }
}