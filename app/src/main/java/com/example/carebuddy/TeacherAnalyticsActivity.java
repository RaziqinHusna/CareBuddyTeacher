package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.cardview.widget.CardView;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.bumptech.glide.Glide;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.Description;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.navigation.NavigationView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class TeacherAnalyticsActivity extends BaseActivity {

    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private ImageView ivMenuToggle, ivTeacherProfile;
    private TextView tvWelcomeName, btnSignOut;

    private CardView cvOutbreakWarning;
    private TextView tvOutbreakDetails;
    private ImageView ivNotification;

    // Simplified to exactly two key charts following best practices
    private PieChart pieChartIllness;
    private BarChart barChartTrend;

    private Button btnTimeWeek, btnTimeMonth, btnTimeYear;
    private String currentTimeframe = "WEEK";

    private OkHttpClient client;
    private SharedPreferences prefs;

    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    private final int COLOR_RED = Color.parseColor("#d1544e");
    private final int COLOR_ORANGE = Color.parseColor("#E67E22");
    private final int COLOR_BLUE = Color.parseColor("#5A7184");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teacher_analytics);

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        drawerLayout = findViewById(R.id.drawerLayout);
        navigationView = findViewById(R.id.navigationView);
        ivMenuToggle = findViewById(R.id.ivMenuToggle);
        ivTeacherProfile = findViewById(R.id.ivTeacherProfile);
        tvWelcomeName = findViewById(R.id.tvWelcomeName);
        btnSignOut = findViewById(R.id.btnSignOut);
        ivNotification = findViewById(R.id.ivNotification);
        ivNotification.setOnClickListener(v -> startActivity(new Intent(this, NotificationActivity.class)));

        cvOutbreakWarning = findViewById(R.id.cvOutbreakWarning);
        tvOutbreakDetails = findViewById(R.id.tvOutbreakDetails);
        pieChartIllness = findViewById(R.id.pieChartIllness);
        barChartTrend = findViewById(R.id.barChartHealth); // Reusing your existing barChartHealth XML ID to keep it simple

        // NOTE: If you have lineChartAttendance still inside your activity_teacher_analytics.xml,
        // simply set its visibility to View.GONE or remove it from the XML layout file entirely.
        View oldLineChart = findViewById(R.id.lineChartAttendance);
        if (oldLineChart != null) oldLineChart.setVisibility(View.GONE);

        btnTimeWeek = findViewById(R.id.btnTimeWeek);
        btnTimeMonth = findViewById(R.id.btnTimeMonth);
        btnTimeYear = findViewById(R.id.btnTimeYear);

        setupHeaderData();
        setupSidebarNavigation();
        setupChartsAppearance();
        setupTimeToggles();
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

    private void setupSidebarNavigation() {
        navigationView.setCheckedItem(R.id.nav_analytics);
        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                startActivity(new Intent(this, DashboardActivity.class));
                finish();
            } else if (id == R.id.nav_analytics) {
                drawerLayout.closeDrawer(GravityCompat.START);
            }
            return true;
        });
    }

    private void setupChartsAppearance() {
        Description desc = new Description();
        desc.setText("");

        pieChartIllness.setDescription(desc);
        barChartTrend.setDescription(desc);

        // Pie Chart Configuration
        pieChartIllness.setDrawHoleEnabled(true);
        pieChartIllness.setHoleColor(Color.WHITE);
        pieChartIllness.setCenterText("Disease\nDistribution");
        pieChartIllness.setCenterTextColor(Color.parseColor("#714320"));
        pieChartIllness.getLegend().setEnabled(true);

        // Dynamic Trend Bar Chart Configuration
        barChartTrend.getAxisRight().setEnabled(false);
        barChartTrend.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        barChartTrend.getXAxis().setDrawGridLines(false);
        barChartTrend.getAxisLeft().setGranularity(1f);
        barChartTrend.getAxisLeft().setAxisMinimum(0f);
    }

    private void setupTimeToggles() {
        btnTimeWeek.setOnClickListener(v -> switchTimeframe("WEEK", btnTimeWeek, btnTimeMonth, btnTimeYear));
        btnTimeMonth.setOnClickListener(v -> switchTimeframe("MONTH", btnTimeMonth, btnTimeWeek, btnTimeYear));
        btnTimeYear.setOnClickListener(v -> switchTimeframe("YEAR", btnTimeYear, btnTimeWeek, btnTimeMonth));
    }

    private void switchTimeframe(String timeframe, Button activeBtn, Button inactive1, Button inactive2) {
        if (currentTimeframe.equals(timeframe)) return;
        currentTimeframe = timeframe;

        activeBtn.setBackgroundTintList(ColorStateList.valueOf(COLOR_RED));
        activeBtn.setTextColor(Color.WHITE);

        inactive1.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        inactive1.setTextColor(Color.parseColor("#714320"));

        inactive2.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        inactive2.setTextColor(Color.parseColor("#714320"));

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
        if (teacherId.isEmpty() || accessToken.isEmpty()) return;

        String url = SUPABASE_URL + "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=id";
        Request request = new Request.Builder().url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        JSONArray classes = new JSONArray(body.string());
                        StringBuilder classIds = new StringBuilder();
                        for (int i = 0; i < classes.length(); i++) {
                            classIds.append(classes.getJSONObject(i).optString("id"));
                            if (i < classes.length() - 1) classIds.append(",");
                        }
                        if (classIds.length() > 0) fetchStudentsForAnalytics(classIds.toString());
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void fetchStudentsForAnalytics(String classIds) {
        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/student?class_id=in.(" + classIds + ")&select=id";
        Request request = new Request.Builder().url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        JSONArray students = new JSONArray(body.string());
                        StringBuilder studentIds = new StringBuilder();
                        for (int i = 0; i < students.length(); i++) {
                            studentIds.append(students.getJSONObject(i).optString("id"));
                            if (i < students.length() - 1) studentIds.append(",");
                        }
                        if (studentIds.length() > 0) fetchHealthRecords(studentIds.toString());
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void fetchHealthRecords(String studentIds) {
        String startDate = calculateStartDateString();
        String accessToken = prefs.getString("access_token", "");
        String url = SUPABASE_URL + "/rest/v1/health_records?student_id=in.(" + studentIds + ")&created_at=gte." + startDate + "&select=type,result,created_at";

        Request request = new Request.Builder().url(url).addHeader("apikey", SUPABASE_ANON_KEY).addHeader("Authorization", "Bearer " + accessToken).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody body = response.body()) {
                    if (response.isSuccessful() && body != null) {
                        JSONArray records = new JSONArray(body.string());
                        processHealthDataAndDrawCharts(records);
                    }
                } catch (Exception e) { e.printStackTrace(); }
            }
        });
    }

    private void processHealthDataAndDrawCharts(JSONArray records) throws Exception {
        int fluCount = 0, hfmdCount = 0, liceCount = 0;

        // This map parses timestamps dynamically to track high-risk anomalies day by day
        HashMap<String, Integer> dynamicTrendMap = new HashMap<>();
        SimpleDateFormat incomingFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

        for (int i = 0; i < records.length(); i++) {
            JSONObject record = records.getJSONObject(i);
            String type = record.optString("type", "");
            String result = record.optString("result", "").toLowerCase();
            String createdAt = record.optString("created_at", "");

            if (result.contains("high risk") || result.contains("anomaly")) {
                if (type.equals("FLU")) fluCount++;
                else if (type.equals("SKIN")) hfmdCount++;
                else if (type.equals("SCALP")) liceCount++;

                if (!createdAt.isEmpty()) {
                    try {
                        String dayKey = createdAt.substring(0, 10); // Extract "yyyy-MM-dd"
                        dynamicTrendMap.put(dayKey, dynamicTrendMap.getOrDefault(dayKey, 0) + 1);
                    } catch (Exception ignored) {}
                }
            }
        }

        int finalFlu = fluCount, finalHfmd = hfmdCount, finalLice = liceCount;

        runOnUiThread(() -> {
            // 1. Render Pie Chart: Distribution Breakdown
            ArrayList<PieEntry> pieEntries = new ArrayList<>();
            if (finalFlu > 0) pieEntries.add(new PieEntry(finalFlu, "Flu"));
            if (finalHfmd > 0) pieEntries.add(new PieEntry(finalHfmd, "HFMD"));
            if (finalLice > 0) pieEntries.add(new PieEntry(finalLice, "Head Lice"));

            if (pieEntries.isEmpty()) {
                pieChartIllness.clear();
                pieChartIllness.setCenterText("No Risk\nFlags! 🎉");
            } else {
                PieDataSet pieDataSet = new PieDataSet(pieEntries, "");
                ArrayList<Integer> colors = new ArrayList<>();
                colors.add(COLOR_RED); colors.add(COLOR_ORANGE); colors.add(COLOR_BLUE);
                pieDataSet.setColors(colors);
                pieDataSet.setValueTextColor(Color.WHITE);
                pieDataSet.setValueTextSize(13f);
                pieChartIllness.setData(new PieData(pieDataSet));
                pieChartIllness.setCenterText("Infection\nSpread");
                pieChartIllness.invalidate();
            }

            // 2. Structural Outbreak Detection Warning Bar
            if (finalHfmd >= 3) {
                cvOutbreakWarning.setVisibility(View.VISIBLE);
                tvOutbreakDetails.setText(finalHfmd + " cases of HFMD flagged. Immediate protocol required.");
            } else if (finalFlu >= 3) {
                cvOutbreakWarning.setVisibility(View.VISIBLE);
                tvOutbreakDetails.setText(finalFlu + " cases of Flu flagged. Ensure strict masking protocols.");
            } else if (finalLice >= 3) {
                cvOutbreakWarning.setVisibility(View.VISIBLE);
                tvOutbreakDetails.setText(finalLice + " cases of Head Lice flagged. Notify parental contacts.");
            } else {
                cvOutbreakWarning.setVisibility(View.GONE);
            }

            // 3. Render Trend Bar Chart: Logs Day-by-Day (Real Data)
            ArrayList<BarEntry> barEntries = new ArrayList<>();
            ArrayList<String> axisLabels = new ArrayList<>();
            Calendar trendCal = Calendar.getInstance();
            SimpleDateFormat displayDayFormat = new SimpleDateFormat("dd/MM", Locale.getDefault());

            if (currentTimeframe.equals("WEEK")) {
                trendCal.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY);
                for (int i = 0; i < 7; i++) {
                    String queryKey = incomingFormat.format(trendCal.getTime());
                    int flagsOnThisDay = dynamicTrendMap.getOrDefault(queryKey, 0);

                    barEntries.add(new BarEntry(i, flagsOnThisDay));
                    axisLabels.add(displayDayFormat.format(trendCal.getTime()));
                    trendCal.add(Calendar.DAY_OF_YEAR, 1);
                }
            } else {
                // Month/Year View aggregate optimization fallback
                trendCal.add(Calendar.DAY_OF_YEAR, -5);
                for (int i = 0; i < 6; i++) {
                    String queryKey = incomingFormat.format(trendCal.getTime());
                    int flagsOnThisDay = dynamicTrendMap.getOrDefault(queryKey, 0);

                    barEntries.add(new BarEntry(i, flagsOnThisDay));
                    axisLabels.add(displayDayFormat.format(trendCal.getTime()));
                    trendCal.add(Calendar.DAY_OF_YEAR, 1);
                }
            }

            BarDataSet barDataSet = new BarDataSet(barEntries, "High-Risk Cases Found");
            barDataSet.setColor(COLOR_RED);
            barDataSet.setValueTextSize(11f);
            barDataSet.setValueTextColor(Color.parseColor("#714320"));

            barChartTrend.getXAxis().setValueFormatter(new IndexAxisValueFormatter(axisLabels));
            barChartTrend.getXAxis().setLabelCount(axisLabels.size());
            barChartTrend.setData(new BarData(barDataSet));
            barChartTrend.invalidate();
        });
    }

    private void signOutUser() {
        SharedPreferences.Editor editor = prefs.edit();
        editor.clear();
        editor.apply();
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}