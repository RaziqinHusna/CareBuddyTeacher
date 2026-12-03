package com.example.carebuddy;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class BaseActivity extends AppCompatActivity {

    protected static HashMap<String, Boolean> acknowledgedOutbreaks = new HashMap<>();
    protected Handler inactivityHandler;
    protected Runnable inactivityRunnable;
    protected static final long INACTIVITY_TIMEOUT = 3600000; // 1 Hour
    protected SharedPreferences prefs;
    protected OkHttpClient client;

    protected CareBuddyRepository repository;

    protected static final String SUPABASE_URL = BuildConfig.SUPABASE_URL;
    protected static final String SUPABASE_ANON_KEY = BuildConfig.SUPABASE_ANON_KEY;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);
        client = new OkHttpClient();

        // --- FIXED: Initialize the repository instance ---
        repository = new CareBuddyRepository();

        inactivityHandler = new Handler(Looper.getMainLooper());
        inactivityRunnable = this::showTimeoutDialog;
        startInactivityTimer();
    }

    @Override
    protected void onStart() {
        super.onStart();
        String currentActivity = this.getClass().getSimpleName();
        if (!currentActivity.equals("MainActivity")) {
            // Run global outbreak pop-up check
            runGlobalOutbreakCheck();

            // Use a small delay for the dot to ensure any cloud
            // changes from the current page have finished
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                String teacherId = prefs.getString("teacher_id", "");
                String token = prefs.getString("access_token", "");
                if (!teacherId.isEmpty()) syncNotificationDot(teacherId, token);
            }, 600);
        }
    }

    // 1. Declare the global UI component handles at the top of BaseActivity
    protected androidx.swiperefreshlayout.widget.SwipeRefreshLayout swipeRefreshLayout;
    protected View layoutSpinnerOverlay;

    // 2. Override the default ContentView manager to wrap child layouts automatically
    @Override
    public void setContentView(int layoutResID) {
        // If it's your login page, let it pass through raw without inheriting spinners or swipe listeners
        if (this.getClass().getSimpleName().equals("MainActivity")) {
            super.setContentView(layoutResID);
            return;
        }

        // Otherwise, inflate our custom wrapped template container
        View baseLayout = getLayoutInflater().inflate(R.layout.activity_base, null);
        android.widget.FrameLayout contentFrame = baseLayout.findViewById(R.id.baseActivityContentFrame);

        // Inflate the child screen design straight into the core window frame space
        getLayoutInflater().inflate(layoutResID, contentFrame, true);
        super.setContentView(baseLayout);

        // Bind handles globally
        swipeRefreshLayout = baseLayout.findViewById(R.id.globalSwipeRefresh);
        layoutSpinnerOverlay = baseLayout.findViewById(R.id.layoutGlobalSpinnerOverlay);

        // Style the native swipe pull-down loading ring to match your CareBuddy red theme color
        if (swipeRefreshLayout != null) {
            swipeRefreshLayout.setColorSchemeColors(Color.parseColor("#d1544e"));
            swipeRefreshLayout.setOnRefreshListener(this::onPageSwipedToRefresh);
        }
    }

    // 3. Global controls you can trigger from ANY activity file instantly
    public void showLoadingSpinner(boolean show) {
        if (layoutSpinnerOverlay != null) {
            runOnUiThread(() -> layoutSpinnerOverlay.setVisibility(show ? View.VISIBLE : View.GONE));
        }
    }

    public void hideSwipeRefreshRing() {
        if (swipeRefreshLayout != null && swipeRefreshLayout.isRefreshing()) {
            runOnUiThread(() -> swipeRefreshLayout.setRefreshing(false));
        }
    }

    // 4. Overridable hook catch engine handles swipe executions gracefully
    protected void onPageSwipedToRefresh() {
        Log.d("CAREBUDDY_NAV", "Global swipe-to-refresh invoked on: " + this.getClass().getSimpleName());
        // Default backup action clears the ring loop after 1.5 seconds if the child view doesn't override it
        new Handler(Looper.getMainLooper()).postDelayed(this::hideSwipeRefreshRing, 1500);
    }

    protected String getFriendlyDiseaseName(String type) {
        if (type == null) return "Unknown Issue";
        switch (type.toUpperCase()) {
            case "SKIN": return "HFMD";
            case "SCALP": return "Head Lice";
            case "FLU": return "Influenza";
            default: return type;
        }
    }

    private void runGlobalOutbreakCheck() {
        String teacherId = prefs.getString("teacher_id", "");
        String token = prefs.getString("access_token", "");
        if (teacherId.isEmpty()) return;

        syncNotificationDot(teacherId, token);

        String url = SUPABASE_URL + "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=id,name";
        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try (ResponseBody body = response.body()) {
                        JSONArray classes = new JSONArray(body.string());
                        StringBuilder ids = new StringBuilder();
                        HashMap<String, String> classNames = new HashMap<>();

                        for (int i = 0; i < classes.length(); i++) {
                            JSONObject c = classes.getJSONObject(i);
                            String id = c.getString("id");
                            ids.append(id).append(",");
                            classNames.put(id, c.getString("name"));
                        }
                        if (ids.length() > 0) {
                            String formattedIds = ids.substring(0, ids.length() - 1);
                            scanHealthRecords(formattedIds, classNames, token);
                        }
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
            @Override public void onFailure(Call call, IOException e) {}
        });
    }

    protected void syncNotificationDot(String tId, String token) {
        String url = SUPABASE_URL + "/rest/v1/notifications?teacher_id=eq." + tId + "&is_read=eq.false&select=count";
        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .addHeader("Range", "0-0")
                .addHeader("Prefer", "count=exact")
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String range = response.header("Content-Range");
                if (range != null && range.contains("/")) {
                    try {
                        int count = Integer.parseInt(range.split("/")[1]);
                        runOnUiThread(() -> updateDotVisibility(count > 0));
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
            @Override public void onFailure(Call call, IOException e) {}
        });
    }

    private void scanHealthRecords(String classIds, HashMap<String, String> classNames, String token) {
        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.SUNDAY);
        cal.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - cal.get(Calendar.DAY_OF_WEEK));
        String startDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

        String url = SUPABASE_URL + "/rest/v1/health_records?select=type,result,student!inner(full_name,class_id)&student.class_id=in.(" + classIds + ")&created_at=gte." + startDate;

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JSONArray records = new JSONArray(response.body().string());
                        HashMap<String, HashMap<String, Integer>> tracker = new HashMap<>();

                        for (int i = 0; i < records.length(); i++) {
                            JSONObject rec = records.getJSONObject(i);
                            if (rec.optString("result", "").toLowerCase().contains("high risk")) {
                                JSONObject student = rec.getJSONObject("student");
                                String cId = student.getString("class_id");
                                String studentName = student.getString("full_name");
                                String dbType = rec.getString("type");
                                String friendlyName = getFriendlyDiseaseName(dbType);

                                // 1. Logic for Pop-up tracking
                                tracker.putIfAbsent(cId, new HashMap<>());
                                HashMap<String, Integer> diseaseCounts = tracker.get(cId);
                                diseaseCounts.put(friendlyName, diseaseCounts.getOrDefault(friendlyName, 0) + 1);

                                // 2. CRITICAL: Automatically push Individual alerts to Cloud
                                checkAndPushBackgroundNotif("High Risk: " + friendlyName,
                                        studentName + " needs attention.", "INDIVIDUAL", token);
                            }
                        }

                        // Handle Outbreak Pop-ups and Notifications
                        for (String classId : tracker.keySet()) {
                            HashMap<String, Integer> counts = tracker.get(classId);
                            for (String disease : counts.keySet()) {
                                if (counts.get(disease) >= 3) {
                                    String targetClassName = classNames.get(classId);

                                    // 1. Pop up your layout dialog modal instantly
                                    showGlobalOutbreakDialog(disease, targetClassName);

                                    // 2. FIXED STRINGS: Removed the '+' symbol to prevent URL encoding corruption
                                    checkAndPushBackgroundNotif(
                                            "OUTBREAK: " + disease,
                                            "3 or more cases detected in " + targetClassName,
                                            "OUTBREAK",
                                            token
                                    );
                                }
                            }
                        }
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
            @Override public void onFailure(Call call, IOException e) {}
        });
    }

    private void checkAndPushBackgroundNotif(String title, String message, String type, String token) {
        String teacherId = prefs.getString("teacher_id", "");
        // We are removing the check for existing notifications here.
        // It will now push EVERY time.
        pushNotificationToSupabase(title, message, type, teacherId, token);
    }

    protected void pushNotificationToSupabase(String title, String message, String type, String tId, String token) {
        // Use a persistent thread that lives outside the activity lifecycle
        new Thread(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("teacher_id", tId);
                payload.put("title", title);
                payload.put("message", message);
                payload.put("type", type);
                payload.put("priority", "URGENT");
                payload.put("is_read", false);

                String savedKindergartenId = prefs.getString("kindergarten_id", "");
                if (!savedKindergartenId.isEmpty()) {
                    payload.put("kindergarten_id", savedKindergartenId);
                }

                RequestBody body = RequestBody.create(payload.toString(), okhttp3.MediaType.parse("application/json"));
                Request req = new Request.Builder()
                        .url(SUPABASE_URL + "/rest/v1/notifications")
                        .post(body)
                        .addHeader("apikey", SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + token)
                        .addHeader("Prefer", "resolution=merge-duplicates")
                        .build();

                // .execute() is synchronous and ensures the call finishes even if the Activity stops
                try (Response response = client.newCall(req).execute()) {
                    if (response.isSuccessful()) {
                        Log.d("CAREBUDDY_BASE", "Notification pushed successfully.");
                    } else {
                        Log.e("CAREBUDDY_BASE", "Push failed: " + response.code() + " " + response.body().string());
                    }
                }
            } catch (Exception e) {
                Log.e("CAREBUDDY_BASE", "Critical push failure", e);
            }
        }).start();
    }

    protected void updateDotVisibility(boolean show) {
        // FIX: Added robust view container safety validation to prevent runtime crash variables
        final View dot = findViewById(R.id.vNotificationDot);
        if (dot != null) {
            runOnUiThread(() -> dot.setVisibility(show ? View.VISIBLE : View.GONE));
        }
    }

    protected void showGlobalOutbreakDialog(String disease, String className) {
        runOnUiThread(() -> {
            String sessionKey = className + "_" + disease;

            Calendar cal = Calendar.getInstance();
            cal.setFirstDayOfWeek(Calendar.SUNDAY);
            String dailyKey = "ack_outbreak_" + className.replace(" ", "_") + "_" + disease + "_" +
                    new SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(new Date());

            if (acknowledgedOutbreaks.containsKey(sessionKey)) return;

            //if (prefs.getBoolean(weeklyKey, false)) return;

            Dialog dialog = new Dialog(this);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setContentView(R.layout.dialog_outbreak_alert);

            TextView tvTitle = dialog.findViewById(R.id.tvAlertClassName);
            if (tvTitle != null) tvTitle.setText("Class: " + className + " (" + disease + ")");

            dialog.findViewById(R.id.btnConfirmAlert).setOnClickListener(v -> {
                // Save that we have acknowledged it for today
                prefs.edit().putBoolean(dailyKey, true).apply();
                acknowledgedOutbreaks.put(sessionKey, true);
                dialog.dismiss();
            });

            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
            dialog.setCancelable(false);
            if (!isFinishing() && !isDestroyed()) {
                dialog.show();
            }
        });
    }

    protected void showTimeoutDialog() {
        prefs.edit().remove("access_token").apply();
        Dialog dialog = new Dialog(this);
        dialog.setContentView(R.layout.dialog_timeout);
        dialog.findViewById(R.id.btnReturnLogin).setOnClickListener(v -> {
            dialog.dismiss();
            startActivity(new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setCancelable(false);
        if (!isFinishing()) dialog.show();
    }

    @Override public void onUserInteraction() { super.onUserInteraction(); resetInactivityTimer(); }
    private void startInactivityTimer() { inactivityHandler.postDelayed(inactivityRunnable, INACTIVITY_TIMEOUT); }
    private void resetInactivityTimer() { inactivityHandler.removeCallbacks(inactivityRunnable); startInactivityTimer(); }
    @Override protected void onDestroy() { super.onDestroy(); inactivityHandler.removeCallbacks(inactivityRunnable); }
}