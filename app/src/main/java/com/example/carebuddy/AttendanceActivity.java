package com.example.carebuddy;

import android.app.Dialog;
import android.content.Intent;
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
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import okhttp3.MediaType;
import okhttp3.RequestBody;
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

        ivAttBack.setOnClickListener(v -> checkUnsavedChangesAndExit());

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

        fetchStudentsForAttendance();

        btnSubmitAttendance.setOnClickListener(v -> submitAttendanceData());
    }

    @Override
    protected void onResume() {
        super.onResume();
        showLoadingSpinner(true);
        fetchStudentsForAttendance();
    }

    @Override
    protected void onPageSwipedToRefresh() {
        Log.d("CAREBUDDY_ATTENDANCE", "Reloading attendance lists...");
        fetchStudentsForAttendance();
    }

    public void openFilePickerForStudent(int position) {
        this.targetStudentPositionMapping = position;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        String[] mimeTypes = {"image/*", "application/pdf"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        startActivityForResult(Intent.createChooser(intent, "Select Medical Certificate"), FILE_PICKER_REQUEST_CODE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_PICKER_REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            Uri selectedFileUri = data.getData();
            if (selectedFileUri != null && targetStudentPositionMapping != -1) {
                studentList.get(targetStudentPositionMapping).setMcFileUri(selectedFileUri);
                if (adapter != null) {
                    adapter.notifyItemChanged(targetStudentPositionMapping);
                }
                Toast.makeText(this, "MC linked successfully!", Toast.LENGTH_SHORT).show();
            }
        }
    }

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
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.findViewById(R.id.btnCancelExit).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnConfirmExit).setOnClickListener(v -> {
            dialog.dismiss();
            finish();
        });
        dialog.show();
    }

    private void fetchStudentsForAttendance() {
        if (classId == null) {
            showLoadingSpinner(false);
            hideSwipeRefreshRing();
            return;
        }
        String accessToken = prefs.getString("access_token", "");

        repository.fetchDetailedStudentsByClass(classId, accessToken, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_ATT", "Failed to fetch student list", e);
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    Toast.makeText(AttendanceActivity.this, "Failed to load students.", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        JSONArray jsonArray = new JSONArray(resp.body().string());
                        studentList.clear();
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject obj = jsonArray.getJSONObject(i);
                            studentList.add(new AttendanceStudentModel(
                                    obj.optString("id"),
                                    obj.optString("full_name", "Unknown"),
                                    obj.optString("image_url", "")
                            ));
                        }
                        fetchExistingAttendance(accessToken);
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

    private void fetchExistingAttendance(String token) {
        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        repository.fetchAttendanceByClassAndDateAll(classId, todayDate, token, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_ATT", "Failed loading present history keys", e);
                runOnUiThread(() -> {
                    adapter.notifyDataSetChanged();
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        JSONArray jsonArray = new JSONArray(resp.body().string());
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);
                            String sId = record.optString("student_id");
                            for (AttendanceStudentModel student : studentList) {
                                if (student.getId().equals(sId)) {
                                    student.setStatus(record.optString("status", "None"));
                                    student.setRemarks(record.optString("remarks", ""));
                                    break;
                                }
                            }
                        }
                    }
                } catch (Exception e) { e.printStackTrace(); }
                runOnUiThread(() -> {
                    adapter.notifyDataSetChanged();
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                });
            }
        });
    }

    private void submitAttendanceData() {
        List<AttendanceStudentModel> finalData = adapter.getStudentList();
        for (AttendanceStudentModel student : finalData) {
            if (student.getStatus() == null || student.getStatus().equals("None")) {
                Toast.makeText(this, "Please mark all students!", Toast.LENGTH_LONG).show();
                return;
            }
        }

        btnSubmitAttendance.setEnabled(false);
        btnSubmitAttendance.setText("Saving...");
        showLoadingSpinner(true); // Fire foreground overlay blocker

        String accessToken = prefs.getString("access_token", "");
        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        JSONArray payloadArray = new JSONArray();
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
        } catch (Exception e) {
            resetButton();
            showLoadingSpinner(false);
            return;
        }

        RequestBody body = RequestBody.create(payloadArray.toString(), MediaType.parse("application/json; charset=utf-8"));
        repository.upsertAttendanceRecords(body, accessToken, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_ATT", "Failed pushing modifications upward", e);
                runOnUiThread(() -> {
                    resetButton();
                    showLoadingSpinner(false);
                    Toast.makeText(AttendanceActivity.this, "Network Error.", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    runOnUiThread(() -> {
                        showLoadingSpinner(false);
                        if (resp.isSuccessful()) {
                            Toast.makeText(AttendanceActivity.this, "Attendance Saved! ✅", Toast.LENGTH_LONG).show();
                            finish();
                        } else {
                            resetButton();
                            Toast.makeText(AttendanceActivity.this, "Database Error.", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        });
    }

    private void resetButton() {
        btnSubmitAttendance.setEnabled(true);
        btnSubmitAttendance.setText("Save Attendance");
    }
}