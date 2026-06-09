package com.example.carebuddy;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import com.bumptech.glide.Glide;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.Description;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.navigation.NavigationView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;

public class TeacherAnalyticsActivity extends BaseActivity {

    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private ImageView ivMenuToggle, ivTeacherProfile, ivNotification;
    private TextView tvWelcomeName, btnSignOut, tvOutbreakDetails, tvBarChartTitle, tvLineChartTitle;
    private CardView cvOutbreakWarning;
    private PieChart pieChartIllness;
    private BarChart barChartTrend;
    private LineChart lineChartAttendance;
    private Button btnTimeWeek, btnTimeMonth, btnTimeYear;
    private String currentTimeframe = "WEEK";

    private final int COLOR_RED = Color.parseColor("#d1544e");
    private final int COLOR_ORANGE = Color.parseColor("#E67E22");
    private final int COLOR_BLUE = Color.parseColor("#5A7184");
    private final int COLOR_GREEN = Color.parseColor("#2E7D32");

    private JSONArray sharedHealthRecords = new JSONArray();

    @Override
    protected void onCreate(Bundle Bundle) {
        super.onCreate(Bundle);
        setContentView(R.layout.activity_teacher_analytics);

        drawerLayout = findViewById(R.id.drawerLayout);
        navigationView = findViewById(R.id.navigationView);
        ivMenuToggle = findViewById(R.id.ivMenuToggle);
        ivTeacherProfile = findViewById(R.id.ivTeacherProfile);
        tvWelcomeName = findViewById(R.id.tvWelcomeName);
        btnSignOut = findViewById(R.id.btnSignOut);
        ivNotification = findViewById(R.id.ivNotification);
        cvOutbreakWarning = findViewById(R.id.cvOutbreakWarning);
        tvOutbreakDetails = findViewById(R.id.tvOutbreakDetails);
        pieChartIllness = findViewById(R.id.pieChartIllness);
        barChartTrend = findViewById(R.id.barChartHealth);
        lineChartAttendance = findViewById(R.id.lineChartAttendance);
        tvBarChartTitle = findViewById(R.id.tvBarChartTitle);
        tvLineChartTitle = findViewById(R.id.tvLineChartTitle);
        btnTimeWeek = findViewById(R.id.btnTimeWeek);
        btnTimeMonth = findViewById(R.id.btnTimeMonth);
        btnTimeYear = findViewById(R.id.btnTimeYear);

        ivNotification.setOnClickListener(v -> startActivity(new Intent(this, NotificationActivity.class)));

        setupHeaderData();
        setupSidebarNavigation();
        setupChartsAppearance();
        setupTimeToggles();
        startAnalyticsFetchChain();
    }

    @Override
    protected void onResume() {
        super.onResume();
        showLoadingSpinner(true);
        startAnalyticsFetchChain();
    }

    private void setupHeaderData() {
        String teacherName = prefs.getString("teacher_name", "Teacher");
        tvWelcomeName.setText("Welcome, Teacher " + teacherName + "!");
        String avatarUrl = prefs.getString("teacher_avatar", "");
        if (!avatarUrl.isEmpty()) {
            Glide.with(this).load(avatarUrl).circleCrop().into(ivTeacherProfile);
        }
        ivMenuToggle.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        btnSignOut.setOnClickListener(v -> signOutUser());
    }

    // REPLACE the setupSidebarNavigation() method inside TeacherAnalyticsActivity.java with this:
    private void setupSidebarNavigation() {
        navigationView.setCheckedItem(R.id.nav_analytics);
        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                drawerLayout.closeDrawer(GravityCompat.START);
                startActivity(new Intent(TeacherAnalyticsActivity.this, DashboardActivity.class));
                finish();
            } else if (id == R.id.nav_analytics) {
                drawerLayout.closeDrawer(GravityCompat.START);
            } else if (id == R.id.nav_settings) { // <-- ADDED THIS BLOCK
                drawerLayout.closeDrawer(GravityCompat.START);
                startActivity(new Intent(TeacherAnalyticsActivity.this, SettingsActivity.class));
                finish();
            }
            return true;
        });
    }

    private void setupChartsAppearance() {
        Description desc = new Description();
        desc.setText("");
        pieChartIllness.setDescription(desc);
        barChartTrend.setDescription(desc);
        lineChartAttendance.setDescription(desc);

        pieChartIllness.setDrawHoleEnabled(true);
        pieChartIllness.setHoleColor(Color.WHITE);
        pieChartIllness.setCenterText("Disease\nDistribution");
        pieChartIllness.setCenterTextColor(Color.parseColor("#714320"));

        barChartTrend.getAxisRight().setEnabled(false);
        barChartTrend.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        barChartTrend.getXAxis().setDrawGridLines(false);
        barChartTrend.getAxisLeft().setGranularity(1f);
        barChartTrend.getAxisLeft().setAxisMinimum(0f);

        lineChartAttendance.getAxisRight().setEnabled(false);
        lineChartAttendance.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        lineChartAttendance.getXAxis().setDrawGridLines(false);
        lineChartAttendance.getAxisLeft().setAxisMinimum(0f);
        lineChartAttendance.getAxisLeft().setAxisMaximum(100f);
    }

    private void setupTimeToggles() {
        btnTimeWeek.setOnClickListener(v -> switchTimeframe("WEEK", btnTimeWeek, btnTimeMonth, btnTimeYear));
        btnTimeMonth.setOnClickListener(v -> switchTimeframe("MONTH", btnTimeMonth, btnTimeWeek, btnTimeYear));
        btnTimeYear.setOnClickListener(v -> switchTimeframe("YEAR", btnTimeYear, btnTimeWeek, btnTimeMonth));
    }

    @Override
    protected void onPageSwipedToRefresh() {
        Log.d("CAREBUDDY_ANALYTICS", "Refreshing Trend...");
        startAnalyticsFetchChain();
    }

    private void switchTimeframe(String timeframe, Button activeBtn, Button inactive1, Button inactive2) {
        if (currentTimeframe.equals(timeframe)) return;
        currentTimeframe = timeframe;

        activeBtn.setBackgroundTintList(ColorStateList.valueOf(COLOR_RED));
        activeBtn.setTextColor(Color.WHITE);

        activeBtn.setBackgroundTintList(ColorStateList.valueOf(COLOR_RED));
        activeBtn.setTextColor(Color.WHITE);
        inactive1.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        inactive1.setTextColor(Color.parseColor("#714320"));
        inactive2.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        inactive2.setTextColor(Color.parseColor("#714320"));

        if (timeframe.equals("WEEK")) {
            tvBarChartTitle.setText("Health Flags (Weekly)");
            tvLineChartTitle.setText("Attendance Trend (Weekly)");
        } else if (timeframe.equals("MONTH")) {
            tvBarChartTitle.setText("Health Flags (Monthly)");
            tvLineChartTitle.setText("Attendance Trend (Monthly)");
        } else {
            tvBarChartTitle.setText("Health Flags (Yearly)");
            tvLineChartTitle.setText("Attendance Trend (Yearly)");
        }

        startAnalyticsFetchChain();
    }

    private String calculateStartDateString() {
        Calendar cal = Calendar.getInstance();
        if (currentTimeframe.equals("WEEK")) {
            cal.setFirstDayOfWeek(Calendar.SUNDAY);
            cal.add(Calendar.DAY_OF_YEAR, Calendar.SUNDAY - cal.get(Calendar.DAY_OF_WEEK));
        } else if (currentTimeframe.equals("MONTH")) {
            cal.set(Calendar.DAY_OF_MONTH, 1);
        } else if (currentTimeframe.equals("YEAR")) {
            cal.set(Calendar.DAY_OF_YEAR, 1);
        }
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());
    }

    private void startAnalyticsFetchChain() {
        String teacherId = prefs.getString("teacher_id", "");
        String accessToken = prefs.getString("access_token", "");
        if (teacherId.isEmpty() || accessToken.isEmpty()) {
            showLoadingSpinner(false);
            hideSwipeRefreshRing();
            return;
        }

        repository.fetchClasses(teacherId, accessToken, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_ANALYTICS", "Failed fetching classes network stack", e);
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        JSONArray classes = new JSONArray(resp.body().string());
                        StringBuilder classIds = new StringBuilder();
                        for (int i = 0; i < classes.length(); i++) {
                            classIds.append(classes.getJSONObject(i).optString("id"));
                            if (i < classes.length() - 1) classIds.append(",");
                        }
                        if (classIds.length() > 0) {
                            fetchStudentsForAnalytics(classIds.toString(), accessToken);
                        } else {
                            runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
                        }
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

    private void fetchStudentsForAnalytics(String classIds, String token) {
        repository.fetchStudents(classIds, token, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_ANALYTICS", "Failed fetching student rosters", e);
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        JSONArray students = new JSONArray(resp.body().string());
                        StringBuilder studentIds = new StringBuilder();
                        for (int i = 0; i < students.length(); i++) {
                            studentIds.append(students.getJSONObject(i).optString("id"));
                            if (i < students.length() - 1) studentIds.append(",");
                        }
                        if (studentIds.length() > 0) {
                            fetchHealthRecords(studentIds.toString(), token);
                        } else {
                            runOnUiThread(() -> { showLoadingSpinner(false); hideSwipeRefreshRing(); });
                        }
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

    private void fetchHealthRecords(String studentIds, String token) {
        String startDate = calculateStartDateString();
        repository.fetchHealthRecords(studentIds, startDate, token, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_ANALYTICS", "Failed fetching baseline health records", e);
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        sharedHealthRecords = new JSONArray(resp.body().string());
                        fetchAttendanceRecords(studentIds, token);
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

    private void fetchAttendanceRecords(String studentIds, String token) {
        String startDate = calculateStartDateString();
        repository.fetchAttendanceRecords(studentIds, startDate, token, new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e("CAREBUDDY_ANALYTICS", "Failed fetching attendance indices", e);
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        JSONArray attendanceRecords = new JSONArray(resp.body().string());
                        processAllAnalyticsData(sharedHealthRecords, attendanceRecords);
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

    private void processAllAnalyticsData(JSONArray healthRecords, JSONArray attendanceRecords) throws Exception {
        int fluCount = 0, hfmdCount = 0, liceCount = 0;
        HashMap<String, Integer> healthTrendMap = new HashMap<>();
        HashMap<String, Integer> attendanceTotalMap = new HashMap<>();
        HashMap<String, Integer> attendancePresentMap = new HashMap<>();

        for (int i = 0; i < healthRecords.length(); i++) {
            JSONObject record = healthRecords.getJSONObject(i);
            String type = record.optString("type", "");
            String result = record.optString("result", "").toLowerCase();
            String createdAt = record.optString("created_at", "");

            if (result.contains("high risk") || result.contains("anomaly") || result.contains("verified")) {
                if (type.equals("FLU")) fluCount++;
                else if (type.equals("SKIN")) hfmdCount++;
                else if (type.equals("SCALP")) liceCount++;

                if (!createdAt.isEmpty()) {
                    String dateKey = createdAt.substring(0, 10);
                    healthTrendMap.put(dateKey, healthTrendMap.getOrDefault(dateKey, 0) + 1);
                }
            }
        }

        for (int i = 0; i < attendanceRecords.length(); i++) {
            JSONObject record = attendanceRecords.getJSONObject(i);
            String status = record.optString("status", "");
            String date = record.optString("date", "");

            if (!date.isEmpty()) {
                attendanceTotalMap.put(date, attendanceTotalMap.getOrDefault(date, 0) + 1);
                if (status.equalsIgnoreCase("Present") || status.equalsIgnoreCase("Late")) {
                    attendancePresentMap.put(date, attendancePresentMap.getOrDefault(date, 0) + 1);
                }
            }
        }

        int finalFlu = fluCount, finalHfmd = hfmdCount, finalLice = liceCount;

        runOnUiThread(() -> {
            ArrayList<PieEntry> pieEntries = new ArrayList<>();
            if (finalFlu > 0) pieEntries.add(new PieEntry(finalFlu, "Flu"));
            if (finalHfmd > 0) pieEntries.add(new PieEntry(finalHfmd, "HFMD"));
            if (finalLice > 0) pieEntries.add(new PieEntry(finalLice, "Lice"));

            if (pieEntries.isEmpty()) {
                pieChartIllness.clear();
                pieChartIllness.setCenterText("Zero\nCases! 🎉");
            } else {
                PieDataSet pieDataSet = new PieDataSet(pieEntries, "");
                ArrayList<Integer> colors = new ArrayList<>();
                colors.add(COLOR_RED); colors.add(COLOR_ORANGE); colors.add(COLOR_BLUE);
                pieDataSet.setColors(colors);
                pieDataSet.setValueTextColor(Color.WHITE);
                pieChartIllness.setData(new PieData(pieDataSet));
                pieChartIllness.setCenterText("Infection\nSpread");
                pieChartIllness.invalidate();
            }

            if (finalHfmd >= 3) {
                cvOutbreakWarning.setVisibility(View.VISIBLE);
                tvOutbreakDetails.setText(finalHfmd + " cases of HFMD flagged. Immediate containment needed.");
            } else if (finalFlu >= 3) {
                cvOutbreakWarning.setVisibility(View.VISIBLE);
                tvOutbreakDetails.setText(finalFlu + " cases of Flu flagged. Ensure masking rules.");
            } else {
                cvOutbreakWarning.setVisibility(View.GONE);
            }

            ArrayList<BarEntry> barEntries = new ArrayList<>();
            ArrayList<Entry> lineEntries = new ArrayList<>();
            ArrayList<String> axisLabels = new ArrayList<>();

            Calendar cal = Calendar.getInstance();
            SimpleDateFormat queryFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

            if (currentTimeframe.equals("WEEK")) {
                cal.setFirstDayOfWeek(Calendar.SUNDAY);
                cal.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY);
                SimpleDateFormat labelFormat = new SimpleDateFormat("EEE", Locale.getDefault());
                for (int i = 0; i < 7; i++) {
                    String dateStr = queryFormat.format(cal.getTime());
                    axisLabels.add(labelFormat.format(cal.getTime()));
                    barEntries.add(new BarEntry((float) i, (float) healthTrendMap.getOrDefault(dateStr, 0)));

                    int total = attendanceTotalMap.getOrDefault(dateStr, 0);
                    int present = attendancePresentMap.getOrDefault(dateStr, 0);
                    float rate = (total == 0) ? 100f : ((float) present / total) * 100f;
                    lineEntries.add(new Entry((float) i, rate));
                    cal.add(Calendar.DAY_OF_YEAR, 1);
                }
            } else if (currentTimeframe.equals("MONTH")) {
                Calendar monthCal = Calendar.getInstance();
                monthCal.set(Calendar.DAY_OF_MONTH, 1);
                int maxDays = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH);

                for (int w = 0; w < 5; w++) {
                    int weekHealthFlags = 0, weekTotalAtt = 0, weekPresentAtt = 0;
                    for (int d = 0; d < 7; d++) {
                        int currentDayOfMonth = w * 7 + d + 1;
                        if (currentDayOfMonth <= maxDays) {
                            monthCal.set(Calendar.DAY_OF_MONTH, currentDayOfMonth);
                            String dateStr = queryFormat.format(monthCal.getTime());
                            weekHealthFlags += healthTrendMap.getOrDefault(dateStr, 0);
                            weekTotalAtt += attendanceTotalMap.getOrDefault(dateStr, 0);
                            weekPresentAtt += attendancePresentMap.getOrDefault(dateStr, 0);
                        }
                    }
                    axisLabels.add("Wk " + (w + 1));
                    barEntries.add(new BarEntry((float) w, (float) weekHealthFlags));
                    float rate = (weekTotalAtt == 0) ? 100f : ((float) weekPresentAtt / weekTotalAtt) * 100f;
                    lineEntries.add(new Entry((float) w, rate));
                }
            } else {
                String[] months = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
                int currentMonth = Calendar.getInstance().get(Calendar.MONTH);

                for (int m = 0; m <= currentMonth; m++) {
                    Calendar yearCal = Calendar.getInstance();
                    yearCal.set(Calendar.MONTH, m);
                    yearCal.set(Calendar.DAY_OF_MONTH, 1);

                    int monthHealthFlags = 0, monthTotalAtt = 0, monthPresentAtt = 0;
                    int daysInMonth = yearCal.getActualMaximum(Calendar.DAY_OF_MONTH);

                    for (int d = 1; d <= daysInMonth; d++) {
                        yearCal.set(Calendar.DAY_OF_MONTH, d);
                        String dateStr = queryFormat.format(yearCal.getTime());
                        monthHealthFlags += healthTrendMap.getOrDefault(dateStr, 0);
                        monthTotalAtt += attendanceTotalMap.getOrDefault(dateStr, 0);
                        monthPresentAtt += attendancePresentMap.getOrDefault(dateStr, 0);
                    }
                    axisLabels.add(months[m]);
                    barEntries.add(new BarEntry((float) m, (float) monthHealthFlags));
                    float rate = (monthTotalAtt == 0) ? 100f : ((float) monthPresentAtt / monthTotalAtt) * 100f;
                    lineEntries.add(new Entry((float) m, rate));
                }
            }

            XAxis barX = barChartTrend.getXAxis();
            barX.setValueFormatter(new IndexAxisValueFormatter(axisLabels));
            barX.setLabelCount(axisLabels.size());
            barX.setCenterAxisLabels(false);
            barX.setGranularity(1f);

            BarDataSet barDataSet = new BarDataSet(barEntries, "Logged Incidents");
            barDataSet.setColor(COLOR_RED);
            barDataSet.setValueTextSize(10f);
            barChartTrend.setData(new BarData(barDataSet));
            barChartTrend.invalidate();

            XAxis lineX = lineChartAttendance.getXAxis();
            lineX.setValueFormatter(new IndexAxisValueFormatter(axisLabels));
            lineX.setLabelCount(axisLabels.size());
            lineX.setGranularity(1f);

            LineDataSet lineDataSet = new LineDataSet(lineEntries, "Attendance Rate %");
            lineDataSet.setColor(COLOR_GREEN);
            lineDataSet.setLineWidth(3f);
            lineDataSet.setCircleColor(COLOR_GREEN);
            lineDataSet.setCircleRadius(4f);
            lineDataSet.setDrawCircleHole(false);
            lineDataSet.setValueTextSize(10f);
            lineChartAttendance.setData(new LineData(lineDataSet));
            lineChartAttendance.invalidate();

            showLoadingSpinner(false);   // Shuts down central overlay
            hideSwipeRefreshRing();
        });
    }

    private void signOutUser() {
        prefs.edit().clear().apply();
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}