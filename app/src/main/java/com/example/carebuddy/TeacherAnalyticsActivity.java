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
import com.google.android.material.navigation.NavigationView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class TeacherAnalyticsActivity extends BaseActivity {

    // Sidebar & Header UI
    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private ImageView ivMenuToggle, ivTeacherProfile;
    private TextView tvWelcomeName, btnSignOut;

    // Outbreak Banner
    private CardView cvOutbreakWarning;
    private TextView tvOutbreakDetails;
    private ImageView ivNotification;

    // Charts
    private PieChart pieChartIllness;
    private BarChart barChartHealth;
    private LineChart lineChartAttendance;

    // Time Toggles
    private Button btnTimeWeek, btnTimeMonth, btnTimeYear;
    private String currentTimeframe = "WEEK"; // Default analytic by week

    private OkHttpClient client;
    private SharedPreferences prefs;

    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    // Theme Colors: Self Note: Delete after Optimization
    private final int COLOR_RED = Color.parseColor("#d1544e");
    private final int COLOR_ORANGE = Color.parseColor("#E67E22");
    private final int COLOR_BLUE = Color.parseColor("#5A7184");
    private final int COLOR_GREEN = Color.parseColor("#2E7D32");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teacher_analytics);

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        // Binder
        // Sidebar & Header UI
        drawerLayout = findViewById(R.id.drawerLayout);
        navigationView = findViewById(R.id.navigationView);
        ivMenuToggle = findViewById(R.id.ivMenuToggle);
        ivTeacherProfile = findViewById(R.id.ivTeacherProfile);
        tvWelcomeName = findViewById(R.id.tvWelcomeName);
        btnSignOut = findViewById(R.id.btnSignOut);
        ivNotification = findViewById(R.id.ivNotification);
        ivNotification.setOnClickListener(v -> startActivity(new Intent(this, NotificationActivity.class)));

        // Analytics UI
        cvOutbreakWarning = findViewById(R.id.cvOutbreakWarning);
        tvOutbreakDetails = findViewById(R.id.tvOutbreakDetails);
        pieChartIllness = findViewById(R.id.pieChartIllness);
        barChartHealth = findViewById(R.id.barChartHealth);
        lineChartAttendance = findViewById(R.id.lineChartAttendance);
        btnTimeWeek = findViewById(R.id.btnTimeWeek);
        btnTimeMonth = findViewById(R.id.btnTimeMonth);
        btnTimeYear = findViewById(R.id.btnTimeYear);

        setupHeaderData();
        setupSidebarNavigation();
        setupChartsAppearance();
        setupTimeToggles();
        // Fetch data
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

    // pretty chart
    private void setupChartsAppearance() {
        Description desc = new Description();
        desc.setText("");

        pieChartIllness.setDescription(desc);
        barChartHealth.setDescription(desc);
        lineChartAttendance.setDescription(desc);

        // pie chart for illness
        pieChartIllness.setDrawHoleEnabled(true);
        pieChartIllness.setHoleColor(Color.WHITE);
        pieChartIllness.setCenterText("Active\nCases");
        pieChartIllness.setCenterTextColor(Color.parseColor("#714320"));
        pieChartIllness.getLegend().setEnabled(false);

        // bar chart for health
        barChartHealth.getAxisRight().setEnabled(false);
        barChartHealth.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        barChartHealth.getXAxis().setDrawGridLines(false);
        barChartHealth.getAxisLeft().setGranularity(1f);

        // line chart for attendance
        lineChartAttendance.getAxisRight().setEnabled(false);
        lineChartAttendance.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        lineChartAttendance.getXAxis().setDrawGridLines(false);
        lineChartAttendance.getAxisLeft().setAxisMinimum(0f);
        lineChartAttendance.getAxisLeft().setAxisMaximum(100f);
    }

    // time filter
    private void setupTimeToggles() {
        btnTimeWeek.setOnClickListener(v -> switchTimeframe("WEEK", btnTimeWeek, btnTimeMonth, btnTimeYear));
        btnTimeMonth.setOnClickListener(v -> switchTimeframe("MONTH", btnTimeMonth, btnTimeWeek, btnTimeYear));
        btnTimeYear.setOnClickListener(v -> switchTimeframe("YEAR", btnTimeYear, btnTimeWeek, btnTimeMonth));
    }

    // also for time filter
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

    // start date starting from Sunday. Note to self: update when we have the setting to toggle date start from Monday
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

    // fetching class of assigned teacher only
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

    // take student data from supabase to create the analytic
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

    // student health record data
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
        int fluCount = 0, hfmdCount = 0, liceCount = 0, totalFlags = 0;

        for (int i = 0; i < records.length(); i++) {
            JSONObject record = records.getJSONObject(i);
            String type = record.optString("type", "");
            String result = record.optString("result", "").toLowerCase();

            if (result.contains("high risk") || result.contains("monitor") || result.contains("anomaly")) {
                totalFlags++;
                if (type.equals("FLU")) fluCount++;
                else if (type.equals("SKIN")) hfmdCount++;
                else if (type.equals("SCALP")) liceCount++;
            }
        }

        int finalFlu = fluCount, finalHfmd = hfmdCount, finalLice = liceCount, finalTotalFlags = totalFlags;

        runOnUiThread(() -> {
            // Update Pie Chart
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
                pieChartIllness.setCenterText("Active\nCases");
                pieChartIllness.invalidate();
            }

            // Outbreak Logic
            if (finalHfmd >= 3) {
                cvOutbreakWarning.setVisibility(View.VISIBLE);
                tvOutbreakDetails.setText(finalHfmd + " cases of HFMD flagged. Deep cleaning recommended.");
            } else if (finalFlu >= 3) {
                cvOutbreakWarning.setVisibility(View.VISIBLE);
                tvOutbreakDetails.setText(finalFlu + " cases of Flu flagged. Ensure mask protocols.");
            } else if (finalLice >= 3) {
                cvOutbreakWarning.setVisibility(View.VISIBLE);
                tvOutbreakDetails.setText(finalLice + " cases of Head Lice flagged. Notify parents.");
            } else {
                cvOutbreakWarning.setVisibility(View.GONE);
            }

            // Update Bar Chart
            ArrayList<BarEntry> barEntries = new ArrayList<>();
            barEntries.add(new BarEntry(1f, finalTotalFlags));
            BarDataSet barDataSet = new BarDataSet(barEntries, "Total Health Flags");
            barDataSet.setColor(COLOR_RED);
            barChartHealth.setData(new BarData(barDataSet));
            barChartHealth.invalidate();

            // Mock Line Chart
            ArrayList<Entry> lineEntries = new ArrayList<>();
            lineEntries.add(new Entry(1f, 95f));
            lineEntries.add(new Entry(2f, 92f));
            lineEntries.add(new Entry(3f, 88f));
            lineEntries.add(new Entry(4f, 94f));
            LineDataSet lineDataSet = new LineDataSet(lineEntries, "Avg Attendance %");
            lineDataSet.setColor(COLOR_GREEN);
            lineDataSet.setLineWidth(3f);
            lineChartAttendance.setData(new LineData(lineDataSet));
            lineChartAttendance.invalidate();
        });
    }

    // sign out for side bar menu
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