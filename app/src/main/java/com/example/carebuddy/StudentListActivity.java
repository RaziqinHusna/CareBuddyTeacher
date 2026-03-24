package com.example.carebuddy;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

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

public class StudentListActivity extends AppCompatActivity {

    private ImageView ivBackButton;
    private TextView tvHeaderClassName;
    private TextView tvStudentCount;

    private RecyclerView rvStudents;
    private StudentAdapter studentAdapter;
    private List<StudentModel> studentList;

    private String classId;
    private String className;

    private OkHttpClient client;
    private SharedPreferences prefs;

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

        if (className != null) {
            tvHeaderClassName.setText(className);
        }

        ivBackButton.setOnClickListener(v -> finish());

        // Setup Recycler View
        rvStudents = findViewById(R.id.rvStudents);
        rvStudents.setLayoutManager(new LinearLayoutManager(this));
        studentList = new ArrayList<>();
        studentAdapter = new StudentAdapter(this, studentList);
        rvStudents.setAdapter(studentAdapter);

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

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
                            String name = studentObj.optString("name", "Unknown Student");
                            String imageUrl = studentObj.optString("image_url", "");

                            studentList.add(new StudentModel(id, name, imageUrl));
                        }

                        // Update the UI
                        runOnUiThread(() -> {
                            studentAdapter.notifyDataSetChanged();
                            // Dynamically set the student count text!
                            tvStudentCount.setText(studentList.size() + " students");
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
}