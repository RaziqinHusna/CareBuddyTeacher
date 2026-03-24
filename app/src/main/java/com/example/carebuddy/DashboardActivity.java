package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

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

    // --- PASTE YOUR SUPABASE CREDENTIALS HERE ---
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
    }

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
                Log.e("CAREBUDDY_DASHBOARD", "Network error fetching classes", e);
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    String responseData = response.body().string();
                    try {
                        JSONArray jsonArray = new JSONArray(responseData);
                        classList.clear();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject classObj = jsonArray.getJSONObject(i);
                            String id = classObj.optString("id");
                            String name = classObj.optString("name", "Unnamed Class");
                            // FIX: Grab the image URL from Supabase
                            String imageUrl = classObj.optString("image_url", "");

                            classList.add(new ClassModel(id, name, imageUrl));
                        }

                        runOnUiThread(() -> classAdapter.notifyDataSetChanged());

                    } catch (Exception e) {
                        Log.e("CAREBUDDY_DASHBOARD", "JSON Parsing Error", e);
                    }
                } else {
                    Log.e("CAREBUDDY_DASHBOARD", "Supabase Error: " + response.code());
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