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
import java.util.Date;
import java.util.List;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class StudentAnalyticsActivity extends BaseActivity {

    private ImageView ivBack, ivFilterReceipts;
    private TextView tvAttendanceRate, tvHealthFlags;
    private RecyclerView rvHealthReceipts;

    private HealthReceiptAdapter adapter;
    private List<HealthReceiptModel> allReceiptList; // Holds ALL data securely
    private List<HealthReceiptModel> displayReceiptList; // Holds FILTERED data

    private String studentId;
    private OkHttpClient client;
    private SharedPreferences prefs;

    // Filter States
    private String currentFilterType = "ALL";
    private String currentFilterTime = "ALL";

    protected static final String SUPABASE_URL = BuildConfig.SUPABASE_URL;
    protected static final String SUPABASE_ANON_KEY = BuildConfig.SUPABASE_ANON_KEY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_analytics);

        studentId = getIntent().getStringExtra("STUDENT_ID");

        ivBack = findViewById(R.id.ivBack);
        ivFilterReceipts = findViewById(R.id.ivFilterReceipts);
        tvAttendanceRate = findViewById(R.id.tvAttendanceRate);
        tvHealthFlags = findViewById(R.id.tvHealthFlags);
        rvHealthReceipts = findViewById(R.id.rvHealthReceipts);

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        ivBack.setOnClickListener(v -> finish());
        ivFilterReceipts.setOnClickListener(v -> showFilterDialog());

        rvHealthReceipts.setLayoutManager(new LinearLayoutManager(this));
        allReceiptList = new ArrayList<>();
        displayReceiptList = new ArrayList<>();
        adapter = new HealthReceiptAdapter(this, displayReceiptList);
        rvHealthReceipts.setAdapter(adapter);

        fetchAttendanceRate();
        fetchHealthReceipts();
    }

    @Override
    protected void onResume() {
        super.onResume();
        showLoadingSpinner(true);
        fetchAttendanceRate();
        fetchHealthReceipts();
    }

    @Override
    protected void onPageSwipedToRefresh() {
        fetchAttendanceRate();
        fetchHealthReceipts();
    }

    private void showFilterDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_filter_receipts);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);

        RadioGroup rgType = dialog.findViewById(R.id.rgFilterType);
        RadioGroup rgTime = dialog.findViewById(R.id.rgFilterTime);
        Button btnCancel = dialog.findViewById(R.id.btnFilterCancel);
        Button btnApply = dialog.findViewById(R.id.btnFilterApply);

        // Pre-select current filters
        if (currentFilterType.equals("SCALP")) rgType.check(R.id.rbTypeScalp);
        else if (currentFilterType.equals("SKIN")) rgType.check(R.id.rbTypeSkin);
        else if (currentFilterType.equals("FLU")) rgType.check(R.id.rbTypeFlu);
        else rgType.check(R.id.rbTypeAll);

        if (currentFilterTime.equals("TODAY")) rgTime.check(R.id.rbTimeToday);
        else if (currentFilterTime.equals("WEEK")) rgTime.check(R.id.rbTimeWeek);
        else if (currentFilterTime.equals("MONTH")) rgTime.check(R.id.rbTimeMonth);
        else rgTime.check(R.id.rbTimeAll);

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnApply.setOnClickListener(v -> {
            int selectedType = rgType.getCheckedRadioButtonId();
            if (selectedType == R.id.rbTypeScalp) currentFilterType = "SCALP";
            else if (selectedType == R.id.rbTypeSkin) currentFilterType = "SKIN";
            else if (selectedType == R.id.rbTypeFlu) currentFilterType = "FLU";
            else currentFilterType = "ALL";

            int selectedTime = rgTime.getCheckedRadioButtonId();
            if (selectedTime == R.id.rbTimeToday) currentFilterTime = "TODAY";
            else if (selectedTime == R.id.rbTimeWeek) currentFilterTime = "WEEK";
            else if (selectedTime == R.id.rbTimeMonth) currentFilterTime = "MONTH";
            else currentFilterTime = "ALL";

            applyFilters();
            dialog.dismiss();
        });

        dialog.show();
    }

    private void applyFilters() {
        displayReceiptList.clear();
        Calendar now = Calendar.getInstance();

        for (HealthReceiptModel receipt : allReceiptList) {
            boolean matchesType = currentFilterType.equals("ALL") || receipt.getType().equalsIgnoreCase(currentFilterType);
            boolean matchesTime = true;

            if (receipt.getRawDate() != null && !currentFilterTime.equals("ALL")) {
                Calendar recordCal = Calendar.getInstance();
                recordCal.setTime(receipt.getRawDate());

                if (currentFilterTime.equals("TODAY")) {
                    matchesTime = (now.get(Calendar.YEAR) == recordCal.get(Calendar.YEAR) &&
                            now.get(Calendar.DAY_OF_YEAR) == recordCal.get(Calendar.DAY_OF_YEAR));
                } else if (currentFilterTime.equals("WEEK")) {
                    matchesTime = (now.get(Calendar.YEAR) == recordCal.get(Calendar.YEAR) &&
                            now.get(Calendar.WEEK_OF_YEAR) == recordCal.get(Calendar.WEEK_OF_YEAR));
                } else if (currentFilterTime.equals("MONTH")) {
                    matchesTime = (now.get(Calendar.YEAR) == recordCal.get(Calendar.YEAR) &&
                            now.get(Calendar.MONTH) == recordCal.get(Calendar.MONTH));
                }
            }

            if (matchesType && matchesTime) {
                displayReceiptList.add(receipt);
            }
        }
        adapter.notifyDataSetChanged();

        if (displayReceiptList.isEmpty()) {
            Toast.makeText(this, "No records found for this filter.", Toast.LENGTH_SHORT).show();
        }
    }

    private void fetchAttendanceRate() {
        String currentYear = new SimpleDateFormat("yyyy", Locale.getDefault()).format(new Date());
        String accessToken = prefs.getString("access_token", "");

        // Correctly queries records starting from Jan 1st of the current calendar year
        String url = SUPABASE_URL + "/rest/v1/attendance?student_id=eq." + studentId + "&date=gte." + currentYear + "-01-01&select=status";
        Request request = new Request.Builder()
                .url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    Toast.makeText(StudentAnalyticsActivity.this, "Network error. Please check your connection and refresh.", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody responseBody = response.body()) {
                    if (response.isSuccessful() && responseBody != null) {
                        JSONArray jsonArray = new JSONArray(responseBody.string());
                        int totalDays = jsonArray.length();
                        int attendedDays = 0;

                        for (int i = 0; i < totalDays; i++) {
                            String status = jsonArray.getJSONObject(i).optString("status");
                            if (status.equalsIgnoreCase("Present") || status.equalsIgnoreCase("Late")) {
                                java.lang.Boolean.valueOf(true);
                                attendedDays++;
                            }
                        }

                        // Protect layout views against division by zero parameters
                        final int percentage = (totalDays == 0) ? 100 : (int) (((float) attendedDays / totalDays) * 100);
                        runOnUiThread(() -> tvAttendanceRate.setText(percentage + "%"));
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        });
    }

    private void fetchHealthReceipts() {
        String currentYear = new SimpleDateFormat("yyyy", Locale.getDefault()).format(new Date());
        String accessToken = prefs.getString("access_token", "");

        // FIX: Added chronological timestamp boundaries to ensure flag counts filter strictly YTD
        String url = SUPABASE_URL + "/rest/v1/health_records?student_id=eq." + studentId +
                "&created_at=gte." + currentYear + "-01-01T00:00:00.000Z&order=created_at.desc";

        Request request = new Request.Builder()
                .url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    Toast.makeText(StudentAnalyticsActivity.this, "Network error. Please check your connection and refresh again.", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody responseBody = response.body()) {
                    if (response.isSuccessful() && responseBody != null) {
                        JSONArray jsonArray = new JSONArray(responseBody.string());

                        allReceiptList.clear();
                        int flagCount = 0;

                        SimpleDateFormat dbFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault());
                        SimpleDateFormat displayFormat = new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault());

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject record = jsonArray.getJSONObject(i);

                            String type = record.optString("type");
                            String result = record.optString("result");
                            int confidence = record.optInt("confidence", 0);
                            String imageUrl = record.optString("image_url", "");
                            String rawDateStr = record.optString("created_at");

                            String formattedDate = rawDateStr;
                            Date rawDateObj = null;
                            try {
                                rawDateObj = dbFormat.parse(rawDateStr);
                                formattedDate = displayFormat.format(rawDateObj);
                            } catch (Exception ignored) {}

                            // Bounded count accurately records anomaly statuses logged this year
                            if (result.toLowerCase().contains("high risk") || result.toLowerCase().contains("monitor") || result.toLowerCase().contains("anomaly")) {
                                flagCount++;
                            }

                            allReceiptList.add(new HealthReceiptModel(type, result, confidence, imageUrl, formattedDate, rawDateObj));
                        }

                        int finalFlagCount = flagCount;
                        runOnUiThread(() -> {
                            tvHealthFlags.setText(String.valueOf(finalFlagCount));
                            displayReceiptList.clear();
                            displayReceiptList.addAll(allReceiptList); // Show all by default
                            adapter.notifyDataSetChanged();
                            showLoadingSpinner(false);
                            hideSwipeRefreshRing();
                        });
                    } else {
                        runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
                    }
                } catch (Exception e) {
                    runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
                }
            }
        });
    }
}