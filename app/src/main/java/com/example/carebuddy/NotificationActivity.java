package com.example.carebuddy;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class NotificationActivity extends BaseActivity {

    private RecyclerView rvNotifications;
    private SharedPreferences prefs;
    private NotificationAdapter adapter;
    private List<NotificationModel> notificationList;
    private LinearLayout layoutEmptyState;
    private ImageView ivNotifBack;
    private boolean sortBySeverity = false;
    private List<NotificationModel> allNotifications = new ArrayList<>();
    private String currentTypeFilter = "ALL";
    private String currentTimeFilter = "ALL";

    private static final String SUPABASE_URL = "***REMOVED***";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notification);

        ivNotifBack = findViewById(R.id.ivNotifBack);
        rvNotifications = findViewById(R.id.rvNotifications);
        layoutEmptyState = findViewById(R.id.layoutEmptyState);
        ImageView ivFilterNotif = findViewById(R.id.ivFilterNotif);
        ivFilterNotif.setOnClickListener(v -> showFilterDialog());
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        TextView tvMarkAllRead = findViewById(R.id.tvMarkAllRead);
        tvMarkAllRead.setOnClickListener(v -> markAllAsRead());

        ivNotifBack.setOnClickListener(v -> finish());

        rvNotifications.setLayoutManager(new LinearLayoutManager(this));
        notificationList = new ArrayList<>();

        // FIX: Initialize with the click listener for Read/Unread logic
        adapter = new NotificationAdapter(this, notificationList, item -> {
            markAsReadInSupabase(item.getId());
        });

        rvNotifications.setAdapter(adapter);

        fetchCloudNotifications();
        fetchTeacherClassesForNewAlerts();
        fetchTeacherClasses();
    }

    private void showFilterDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_filter_notification);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);

        // BIND THE CORRECT IDS FROM YOUR XML
        RadioGroup rgSort = dialog.findViewById(R.id.rgSortMethod);
        RadioGroup rgTime = dialog.findViewById(R.id.rgFilterTime);

        // Pre-select current states so the teacher sees what's currently active
        if (sortBySeverity) rgSort.check(R.id.rbSortSeverity);
        else rgSort.check(R.id.rbSortLatest);

        if (currentTimeFilter.equals("TODAY")) rgTime.check(R.id.rbTimeToday);
        else if (currentTimeFilter.equals("WEEK")) rgTime.check(R.id.rbTimeWeek);
        else rgTime.check(R.id.rbTimeAll);

        dialog.findViewById(R.id.btnFilterApply).setOnClickListener(v -> {
            // 1. Update Sort State
            sortBySeverity = (rgSort.getCheckedRadioButtonId() == R.id.rbSortSeverity);

            // 2. Update Timeframe State
            int timeId = rgTime.getCheckedRadioButtonId();
            if (timeId == R.id.rbTimeToday) currentTimeFilter = "TODAY";
            else if (timeId == R.id.rbTimeWeek) currentTimeFilter = "WEEK";
            else currentTimeFilter = "ALL";

            // 3. Apply and Refresh
            applyFilters();
            dialog.dismiss();
        });

        dialog.findViewById(R.id.btnFilterCancel).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void applyFilters() {
        notificationList.clear();
        Calendar now = Calendar.getInstance();

        for (NotificationModel item : allNotifications) {
            // Filter by Time only
            boolean matchesTime = true;
            if (!currentTimeFilter.equals("ALL") && item.getTimestamp() != null) {
                Calendar itemCal = Calendar.getInstance();
                itemCal.setTime(item.getTimestamp());

                if (currentTimeFilter.equals("TODAY")) {
                    matchesTime = (now.get(Calendar.YEAR) == itemCal.get(Calendar.YEAR) &&
                            now.get(Calendar.DAY_OF_YEAR) == itemCal.get(Calendar.DAY_OF_YEAR));
                } else if (currentTimeFilter.equals("WEEK")) {
                    matchesTime = (now.get(Calendar.YEAR) == itemCal.get(Calendar.YEAR) &&
                            now.get(Calendar.WEEK_OF_YEAR) == itemCal.get(Calendar.WEEK_OF_YEAR));
                }
            }

            if (matchesTime) {
                notificationList.add(item);
            }
        }

        // Sort based on the chosen method
        if (sortBySeverity) {
            Collections.sort(notificationList, (n1, n2) -> {
                // Outbreak (0) > Urgent (1) > System/Reminder (2)
                int p1 = n1.getType().equals("OUTBREAK") ? 0 : (n1.getPriority().equals("URGENT") ? 1 : 2);
                int p2 = n2.getType().equals("OUTBREAK") ? 0 : (n2.getPriority().equals("URGENT") ? 1 : 2);
                if (p1 != p2) return p1 - p2;
                return n2.getTimestamp().compareTo(n1.getTimestamp());
            });
        } else {
            // Latest First
            Collections.sort(notificationList, (n1, n2) -> n2.getTimestamp().compareTo(n1.getTimestamp()));
        }

        adapter.notifyDataSetChanged();
        layoutEmptyState.setVisibility(notificationList.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void fetchTeacherClasses() {
        String teacherId = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE).getString("teacher_id", "");
        String accessToken = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE).getString("access_token", "");

        // Step 1: Get classes assigned to this teacher
        String url = SUPABASE_URL + "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=id";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", getString(R.string.supabase_anon_key))
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        new okhttp3.OkHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        JSONArray classes = new JSONArray(body.string());
                        StringBuilder classIds = new StringBuilder();
                        for (int i = 0; i < classes.length(); i++) {
                            classIds.append(classes.getJSONObject(i).getString("id"));
                            if (i < classes.length() - 1) classIds.append(",");
                        }
                        if (classIds.length() > 0) fetchWeeklyRecords(classIds.toString(), accessToken);
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void fetchWeeklyRecords(String classIds, String token) {
        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.SUNDAY);
        cal.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - cal.get(Calendar.DAY_OF_WEEK));
        String startDate = new java.text.SimpleDateFormat("yyyy-MM-dd").format(cal.getTime());

        // Step 2: Get all health records for these classes since Sunday
        String url = SUPABASE_URL + "/rest/v1/health_records?select=*,student(full_name,class_id)&student.class_id=in.(" + classIds + ")&created_at=gte." + startDate;

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", getString(R.string.supabase_anon_key))
                .addHeader("Authorization", "Bearer " + token)
                .build();

        new okhttp3.OkHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        processSystemAlerts(new JSONArray(body.string()));
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
            @Override
            public void onFailure(Call call, IOException e) {}
        });
    }



    private void processSystemAlerts(JSONArray records) throws Exception {
        Calendar cal = Calendar.getInstance();
        Date now = cal.getTime();
        SimpleDateFormat dbFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault());
        dbFormat.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));

        // Key fix: Map to track outbreaks by class and disease
        java.util.HashMap<String, java.util.HashMap<String, List<Date>>> outbreakMap = new java.util.HashMap<>();

        for (int i = 0; i < records.length(); i++) {
            JSONObject rec = records.getJSONObject(i);
            JSONObject student = rec.getJSONObject("student");
            String classId = student.optString("class_id");
            String dbType = rec.getString("type");
            String friendlyName = getFriendlyDiseaseName(dbType);
            String result = rec.getString("result").toLowerCase();
            String sId = student.optString("id");
            String studentName = student.optString("full_name");

            Date recordDate;
            try { recordDate = dbFormat.parse(rec.getString("created_at")); }
            catch (Exception e) { recordDate = now; }

            if (result.contains("high risk")) {
                String title = "High Risk: " + friendlyName;
                String message = studentName + " needs attention.";

                // 1. Only process if this EXACT notification isn't already in our 'allNotifications' list
                if (!isDuplicate(title, message)) {
                    NotificationModel newNotif = new NotificationModel(null, title, message,
                            "URGENT", "INDIVIDUAL", new Date(), student.optString("id"), "Class", rec.getString("type"), false);

                    allNotifications.add(newNotif);
                    pushNotificationToCloud(newNotif);
                }

                outbreakMap.putIfAbsent(classId, new java.util.HashMap<>());
                outbreakMap.get(classId).putIfAbsent(friendlyName, new ArrayList<>());
                outbreakMap.get(classId).get(friendlyName).add(recordDate);
            }
        }

        // Process Outbreaks
        for (String classId : outbreakMap.keySet()) {
            java.util.HashMap<String, List<Date>> diseases = outbreakMap.get(classId);
            for (String diseaseName : diseases.keySet()) {
                List<Date> dates = diseases.get(diseaseName);
                if (dates.size() >= 3) {
                    String title = "OUTBREAK: " + diseaseName;
                    String message = "3+ cases detected. Isolate class immediately.";

                    // 2. Only push outbreak if we haven't already added it to the list this session
                    if (!isDuplicate(title, message)) {
                        Collections.sort(dates);
                        Date triggerDate = dates.get(dates.size() - 1); // Use latest case date

                        NotificationModel outbreak = new NotificationModel(null, title, message,
                                "URGENT", "OUTBREAK", triggerDate, null, "Class", diseaseName, false);

                        allNotifications.add(outbreak);
                        pushNotificationToCloud(outbreak);
                    }
                }
            }
        }

        // Weekly Reminders
        if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY) {
            String weeklyTitle = "Weekly Health Check";
            if (!isDuplicate(weeklyTitle, "A new week has started.")) {
                allNotifications.add(new NotificationModel(null, weeklyTitle,
                        "A new week has started.", "NORMAL", "SYSTEM", now, null, null, null, false));
            }
        }

        runOnUiThread(() -> applyFilters());
    }

    // Updated Helper: Checks title AND message to be 100% sure it's a unique alert
    private boolean isDuplicate(String title, String message) {
        for (NotificationModel m : allNotifications) {
            if (m.getTitle().equals(title) && m.getMessage().equals(message)) {
                return true;
            }
        }
        return false;
    }

    private void fetchCloudNotifications() {
        String teacherId = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE).getString("teacher_id", "");
        String accessToken = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE).getString("access_token", "");

        String url = SUPABASE_URL + "/rest/v1/notifications?teacher_id=eq." + teacherId + "&select=*&order=created_at.desc";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", getString(R.string.supabase_anon_key))
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        new okhttp3.OkHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) { Log.e("CAREBUDDY_NOTIF", "Cloud fetch failed", e); }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        JSONArray jsonArray = new JSONArray(body.string());
                        allNotifications.clear();

                        SimpleDateFormat dbFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault());
                        dbFormat.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject obj = jsonArray.getJSONObject(i);
                            JSONObject metadata = obj.optJSONObject("metadata");

                            Date date;
                            try { date = dbFormat.parse(obj.getString("created_at")); }
                            catch (Exception e) { date = new Date(); }

                            // FIX: Pass the real ID and is_read status from Supabase
                            allNotifications.add(new NotificationModel(
                                    obj.getString("id"),
                                    obj.getString("title"),
                                    obj.getString("message"),
                                    obj.getString("priority"),
                                    obj.getString("type"),
                                    date,
                                    metadata != null ? metadata.optString("student_id") : null,
                                    metadata != null ? metadata.optString("class_name") : null,
                                    metadata != null ? metadata.optString("db_type") : null,
                                    obj.optBoolean("is_read", false)
                            ));
                        }
                        runOnUiThread(() -> applyFilters());
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void fetchTeacherClassesForNewAlerts() {
        String teacherId = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE).getString("teacher_id", "");
        String accessToken = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE).getString("access_token", "");

        String url = SUPABASE_URL + "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=*";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", getString(R.string.supabase_anon_key))
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        new okhttp3.OkHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        // Wrapped in try block to handle JSONException
                        try {
                            JSONArray classes = new JSONArray(body.string());

                            SimpleDateFormat dbFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault());
                            dbFormat.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                            long fortyEightHoursAgo = System.currentTimeMillis() - (48L * 60 * 60 * 1000);

                            for (int i = 0; i < classes.length(); i++) {
                                JSONObject classObj = classes.getJSONObject(i);
                                Date createdAt;
                                try {
                                    createdAt = dbFormat.parse(classObj.getString("created_at"));
                                    // Inside the loop in fetchTeacherClassesForNewAlerts
                                    if (createdAt != null && createdAt.getTime() > fortyEightHoursAgo) {
                                        allNotifications.add(new NotificationModel(
                                                null, // ID is null for generated alert
                                                "New Class Assigned",
                                                "Admin has assigned you to " + classObj.getString("name"),
                                                "NORMAL", "NEW_CLASS", createdAt, null, null, null, false
                                        ));
                                    }
                                } catch (Exception e) {
                                    e.printStackTrace();
                                }
                            }
                            runOnUiThread(() -> applyFilters());
                        } catch (Exception e) {
                            Log.e("CAREBUDDY_NOTIF", "JSON Parsing error", e);
                        }
                    }
                }
            }

            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("CAREBUDDY_NOTIF", "Network error", e);
            }
        });
    }

    // Inside NotificationActivity.java

    private void markAllAsRead() {
        String teacherId = prefs.getString("teacher_id", "");
        String accessToken = prefs.getString("access_token", "");

        JSONObject bodyJson = new JSONObject();
        try { bodyJson.put("is_read", true); } catch (Exception e) {}

        RequestBody body = RequestBody.create(bodyJson.toString(), okhttp3.MediaType.parse("application/json"));
        Request request = new Request.Builder()
                .url(SUPABASE_URL + "/rest/v1/notifications?teacher_id=eq." + teacherId + "&is_read=eq.false")
                .patch(body)
                .addHeader("apikey", getString(R.string.supabase_anon_key))
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        new okhttp3.OkHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onResponse(Call call, Response response) {
                if (response.isSuccessful()) {
                    runOnUiThread(() -> {
                        // Update local state so background scans don't re-trigger unread dot
                        for (NotificationModel m : allNotifications) {
                            m.setRead(true);
                        }
                        applyFilters();
                        // FORCE Update the bell icon dot on this page (if it exists in header)
                        View dot = findViewById(R.id.vNotificationDot);
                        if (dot != null) dot.setVisibility(View.GONE);

                        Toast.makeText(NotificationActivity.this, "All caught up!", Toast.LENGTH_SHORT).show();
                    });
                }
            }
            @Override public void onFailure(Call call, IOException e) {}
        });
    }

    private void pushNotificationToCloud(NotificationModel model) {
        String teacherId = prefs.getString("teacher_id", "");
        String accessToken = prefs.getString("access_token", "");

        // 1. Check Supabase for ANY notification (read or unread) with this title & message
        // This stops the "Unread back" issue because if a 'Read' version exists, it won't push a 'New' unread one.
        String checkUrl = SUPABASE_URL + "/rest/v1/notifications?teacher_id=eq." + teacherId
                + "&title=eq." + model.getTitle()
                + "&message=eq." + model.getMessage()
                + "&select=id";

        Request checkRequest = new Request.Builder()
                .url(checkUrl)
                .addHeader("apikey", getString(R.string.supabase_anon_key))
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        new okhttp3.OkHttpClient().newCall(checkRequest).enqueue(new Callback() {
            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        JSONArray existing = new JSONArray(body.string());
                        if (existing.length() > 0) {
                            Log.d("CAREBUDDY", "Notification already exists in DB history. Skipping.");
                            return; // DO NOT PUSH
                        }

                        // 2. Only push if it has NEVER been sent before
                        actuallyPushToCloud(model, teacherId, accessToken);
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
            @Override public void onFailure(Call call, IOException e) {}
        });
    }

    private void actuallyPushToCloud(NotificationModel model, String teacherId, String accessToken) {
        try {
            JSONObject payload = new JSONObject();
            payload.put("teacher_id", teacherId);
            payload.put("title", model.getTitle());
            payload.put("message", model.getMessage());
            payload.put("priority", model.getPriority());
            payload.put("type", model.getType());

            JSONObject metadata = new JSONObject();
            metadata.put("student_id", model.getStudentId());
            metadata.put("class_name", model.getClassName());
            metadata.put("db_type", model.getDbType());
            payload.put("metadata", metadata);

            RequestBody body = RequestBody.create(payload.toString(), okhttp3.MediaType.parse("application/json; charset=utf-8"));

            Request request = new Request.Builder()
                    .url(SUPABASE_URL + "/rest/v1/notifications")
                    .post(body)
                    .addHeader("apikey", getString(R.string.supabase_anon_key))
                    .addHeader("Authorization", "Bearer " + accessToken)
                    .addHeader("Content-Type", "application/json")
                    .build();

            new okhttp3.OkHttpClient().newCall(request).enqueue(new Callback() {
                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    if (response.isSuccessful()) {
                        Log.d("CAREBUDDY_PUSH", "Saved to cloud: " + model.getTitle());
                    }
                }
                @Override public void onFailure(Call call, IOException e) {}
            });
        } catch (Exception e) { e.printStackTrace(); }
    }
    private void markAsReadInSupabase(String notifId) {
        if (notifId == null) return; // Ignore local-only notifications

        String accessToken = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE).getString("access_token", "");

        JSONObject bodyJson = new JSONObject();
        try { bodyJson.put("is_read", true); } catch (Exception ignored) {}

        RequestBody body = RequestBody.create(bodyJson.toString(), okhttp3.MediaType.parse("application/json"));
        Request request = new Request.Builder()
                .url(SUPABASE_URL + "/rest/v1/notifications?id=eq." + notifId)
                .patch(body)
                .addHeader("apikey", getString(R.string.supabase_anon_key))
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        new okhttp3.OkHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onResponse(Call call, Response response) {}
            @Override
            public void onFailure(Call call, IOException e) {}
        });
    }

}