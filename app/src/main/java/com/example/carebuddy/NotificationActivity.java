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



    protected static final String SUPABASE_URL = BuildConfig.SUPABASE_URL;
    protected static final String SUPABASE_ANON_KEY = BuildConfig.SUPABASE_ANON_KEY;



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



        showLoadingSpinner(true);
        fetchCloudNotifications();
        fetchTeacherClassesForNewAlerts();

    }

    @Override
    protected void onPageSwipedToRefresh() {
        fetchCloudNotifications();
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
        String kindergartenId = prefs.getString("kindergarten_id", "");
        String accessToken = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE).getString("access_token", "");

        String url = SUPABASE_URL + "/rest/v1/notifications?or=(teacher_id.eq." + teacherId + ",kindergarten_id.eq." + kindergartenId + ")&select=*&order=created_at.desc";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", getString(R.string.supabase_anon_key))
                .addHeader("Authorization", "Bearer " + accessToken)
                .build();

        new okhttp3.OkHttpClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("CAREBUDDY_NOTIF", "Cloud fetch failed", e);
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    Toast.makeText(NotificationActivity.this, "Network error. Please check your connection and refresh.", Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        JSONArray jsonArray = new JSONArray(body.string());
                        // Clear existing notifications
                        allNotifications.clear();

                        // Log all titles for debugging
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject obj = jsonArray.getJSONObject(i);
                            String title = obj.optString("title", "");
                            Log.d("NOTIF_TITLE", "Fetched notification title: " + title);
                        }

                        // Filter and add all notifications, including high-risk alerts
                        // REPLACE the for-loop inside fetchCloudNotifications with this:
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject obj = jsonArray.getJSONObject(i);
                            String title = obj.optString("title", "");
                            String message = obj.optString("message", "");

                            // LOG EVERYTHING FOR DEBUGGING
                            Log.d("DEBUG_NOTIF", "Processing: " + title + " | " + message);

                            // ONLY filter out specific unwanted macro alerts.
                            // If you want ALL high-risk alerts, remove the complex filter.
                            if (title.contains("SCHOOL-WIDE CRITICAL ALERT")) {
                                continue;
                            }

                            JSONObject metadata = obj.optJSONObject("metadata");
                            Date date;
                            // Replace the previous parsing block with this:
                            try {
                                SimpleDateFormat dbFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault());
                                dbFormat.setTimeZone(java.util.TimeZone.getTimeZone("UTC")); // Parse from UTC
                                Date utcDate = dbFormat.parse(obj.getString("created_at").substring(0, 19));

                                // Do NOT create a new Date object. Just keep the long timestamp.
                                // We will handle the timezone display in the Adapter or format it right here.
                                SimpleDateFormat malaysiaFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
                                malaysiaFormat.setTimeZone(java.util.TimeZone.getTimeZone("GMT+8")); // Force Malaysia Time

                                // Parse it back to a Date object that reflects the +8 offset
                                date = malaysiaFormat.parse(malaysiaFormat.format(utcDate));
                            } catch (Exception e) {
                                date = new Date();
                            }


                            allNotifications.add(new NotificationModel(
                                    obj.optString("id"),
                                    title,
                                    message,
                                    obj.optString("priority", "NORMAL"),
                                    obj.optString("type", "SYSTEM"),
                                    date,
                                    metadata != null ? metadata.optString("student_id") : null,
                                    metadata != null ? metadata.optString("class_name") : null,
                                    metadata != null ? metadata.optString("db_type") : null,
                                    obj.optBoolean("is_read", false)
                            ));
                        }

                        runOnUiThread(() -> {
                            applyFilters();
                            showLoadingSpinner(false);
                            hideSwipeRefreshRing();
                        });
                    } else {
                        runOnUiThread(() -> {
                            showLoadingSpinner(false);
                            hideSwipeRefreshRing();
                        });
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    runOnUiThread(() -> {
                        showLoadingSpinner(false);
                        hideSwipeRefreshRing();
                    });
                }
            }
        });
    }


// Inside NotificationActivity.java



    private void fetchTeacherClassesForNewAlerts() {

        String teacherId = prefs.getString("teacher_id", "");

        String accessToken = prefs.getString("access_token", "");



        String url = SUPABASE_URL + "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=*";



        new okhttp3.OkHttpClient().newCall(new Request.Builder().url(url).addHeader("apikey", getString(R.string.supabase_anon_key)).build()).enqueue(new Callback() {

            @Override

            public void onResponse(Call call, Response response) throws IOException {

                if (response.isSuccessful() && response.body() != null) {

                    try {

                        JSONArray classes = new JSONArray(response.body().string());

                        SimpleDateFormat dbFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault());

                        dbFormat.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));

                        long fortyEightHoursAgo = System.currentTimeMillis() - (48L * 60 * 60 * 1000);



                        for (int i = 0; i < classes.length(); i++) {

                            JSONObject classObj = classes.getJSONObject(i);

                            Date createdAt = dbFormat.parse(classObj.getString("created_at"));



                            if (createdAt != null && createdAt.getTime() > fortyEightHoursAgo) {

                                String title = "New Class Assigned";

                                String message = "Admin has assigned you to " + classObj.getString("name");



// Check if this specific alert is already in our list (read or unread)

                                NotificationModel model = new NotificationModel(null, title, message, "NORMAL", "NEW_CLASS", createdAt, null, null, null, false);
                                pushNotificationToCloud(model);

                            }

                        }

                    } catch (Exception e) { e.printStackTrace(); }

                }

            }

            @Override public void onFailure(Call call, IOException e) {}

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



// Inside NotificationActivity.java

    private void pushNotificationToCloud(NotificationModel model) {

        String teacherId = prefs.getString("teacher_id", "");

        String accessToken = prefs.getString("access_token", "");



// CHANGE: Removed "&is_read=eq.false" from the check.

// If it exists in the database at all (even as Read), don't push it again.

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

                        if (existing.length() > 0) return; // Already exists in history, skip.



                        actuallyPushToCloud(model, teacherId, accessToken);

                    }

                } catch (Exception e) { e.printStackTrace(); }

            }

            @Override public void onFailure(Call call, IOException e) {}

        });

    }



    private void actuallyPushToCloud(NotificationModel model, String teacherId, String accessToken) {

        try {

            String savedKindergartenId = prefs.getString("kindergarten_id", "");

            Log.d("CAREBUDDY_DEBUG", "Retrieved Kindergarten ID from Prefs: '" + savedKindergartenId + "'");



            JSONObject payload = new JSONObject();

            payload.put("teacher_id", teacherId);

            if (savedKindergartenId != null && !savedKindergartenId.trim().isEmpty()) {

                payload.put("kindergarten_id", savedKindergartenId);

            }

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