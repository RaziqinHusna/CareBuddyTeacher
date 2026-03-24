package com.example.carebuddy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.content.ContextCompat;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.bumptech.glide.Glide;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class HealthCheckActivity extends AppCompatActivity {

    private ImageView ivHCBack, ivHCProfilePhoto;
    private TextView tvHCName, tvHCMyKid, tvHCHealthIssue, tvHCParent1Details, tvHCParent2Details;
    private Button btnScalpScan, btnSkinScan, btnFluCheck;

    private String studentId;
    private OkHttpClient client;
    private SharedPreferences prefs;

    // --- CAMERA VARIABLES ---
    private String currentPhotoPath;
    private Uri photoURI;

    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    // --- MODERN CAMERA RESULT LAUNCHER ---
    // --- MODERN CAMERA RESULT LAUNCHER ---
    private final ActivityResultLauncher<Intent> takeSkinPictureLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) {
                    Toast.makeText(this, "Image Captured! Uploading...", Toast.LENGTH_SHORT).show();
                    Log.d("CAREBUDDY_CAMERA", "Saved to: " + currentPhotoPath);

                    // THE FIX: Trigger the high-res upload immediately
                    uploadImageToSupabase(currentPhotoPath);
                } else {
                    Toast.makeText(this, "Scan cancelled.", Toast.LENGTH_SHORT).show();
                }
            }
    );
    // --- MODERN PERMISSION LAUNCHER ---
    private final ActivityResultLauncher<String> requestCameraPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (isGranted) {
                    // Permission granted! Fire up the camera!
                    dispatchTakePictureIntent();
                } else {
                    Toast.makeText(this, "Camera permission is required to scan for HFMD!", Toast.LENGTH_LONG).show();
                }
            }
    );

    // --- HIGH-RES SUPABASE UPLOAD LOGIC ---
    private void uploadImageToSupabase(String filePath) {
        File file = new File(filePath);
        if (!file.exists()) {
            Toast.makeText(this, "File not found on device!", Toast.LENGTH_SHORT).show();
            return;
        }

        // We use the raw file directly. Zero Android compression = Maximum AI detail.
        RequestBody requestBody = RequestBody.create(file, okhttp3.MediaType.parse("image/jpeg"));

        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        // The exact bucket name we just created + the unique timestamped filename
        String fileName = file.getName();
        String url = SUPABASE_URL + "/storage/v1/object/health_scans/" + fileName;

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .addHeader("Content-Type", "image/jpeg")
                .post(requestBody)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("CAREBUDDY_UPLOAD", "Network Error during upload", e);
                runOnUiThread(() -> Toast.makeText(HealthCheckActivity.this, "Upload failed. Check your WiFi.", Toast.LENGTH_SHORT).show());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    Log.d("CAREBUDDY_UPLOAD", "Upload Success: " + response.body().string());

                    // Generate the public URL so you can save it to your database or send it to your AI
                    String publicImageUrl = SUPABASE_URL + "/storage/v1/object/public/health_scans/" + fileName;
                    Log.d("CAREBUDDY_UPLOAD", "Public URL: " + publicImageUrl);

                    runOnUiThread(() -> {
                        Toast.makeText(HealthCheckActivity.this, "Upload Complete! ✅", Toast.LENGTH_LONG).show();
                        // Optional UX polish: You could swap a small UI icon here to show the scan is done
                    });
                } else {
                    String err = response.body().string();
                    Log.e("CAREBUDDY_UPLOAD", "Supabase Error: " + err);
                    runOnUiThread(() -> Toast.makeText(HealthCheckActivity.this, "Storage Error. Check Logcat.", Toast.LENGTH_LONG).show());
                }
            }
        });
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_health_check);

        studentId = getIntent().getStringExtra("STUDENT_ID");

        ivHCBack = findViewById(R.id.ivHCBack);
        ivHCProfilePhoto = findViewById(R.id.ivHCProfilePhoto);
        tvHCName = findViewById(R.id.tvHCName);
        tvHCMyKid = findViewById(R.id.tvHCMyKid);
        tvHCHealthIssue = findViewById(R.id.tvHCHealthIssue);
        tvHCParent1Details = findViewById(R.id.tvHCParent1Details);
        tvHCParent2Details = findViewById(R.id.tvHCParent2Details);

        btnScalpScan = findViewById(R.id.btnScalpScan);
        btnSkinScan = findViewById(R.id.btnSkinScan);
        btnFluCheck = findViewById(R.id.btnFluCheck);

        ivHCBack.setOnClickListener(v -> finish());

        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        fetchStudentDetails();

        // --- BUTTON CLICKS ---
        btnScalpScan.setOnClickListener(v -> Toast.makeText(this, "Scalp Scan not ready yet!", Toast.LENGTH_SHORT).show());
        btnFluCheck.setOnClickListener(v -> Toast.makeText(this, "Opening Manual Flu Record...", Toast.LENGTH_SHORT).show());

        // TRIGGER SKIN CAMERA
        // TRIGGER SKIN CAMERA WITH PERMISSION CHECK
        btnSkinScan.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                // We already have permission, just open the camera
                dispatchTakePictureIntent();
            } else {
                // Ask the user for permission (shows the standard Android "Allow" popup)
                requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            }
        });
    }

    // --- CAMERA LOGIC ---
    // --- CAMERA LOGIC ---
    private void dispatchTakePictureIntent() {
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);

        // Ensure that there's a camera activity to handle the intent
        if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
            File photoFile = null;
            try {
                photoFile = createImageFile();
            } catch (IOException ex) {
                Log.e("CAREBUDDY_CAMERA", "Error creating file", ex);
                Toast.makeText(this, "Storage Error. Cannot create temporary file.", Toast.LENGTH_SHORT).show();
                return; // Stop execution if file fails
            }

            if (photoFile != null) {
                try {
                    // Automatically grab your exact package name to prevent typos
                    String authority = getApplicationContext().getPackageName() + ".fileprovider";

                    photoURI = FileProvider.getUriForFile(this, authority, photoFile);

                    takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoURI);

                    // THE FIX: Explicitly grant the external Camera app permission to write to this secure file!
                    takePictureIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    takePictureIntent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

                    takeSkinPictureLauncher.launch(takePictureIntent);

                } catch (IllegalArgumentException e) {
                    // If your provider_paths.xml has a typo, it will catch the crash here!
                    Log.e("CAREBUDDY_CAMERA", "FileProvider XML Error", e);
                    Toast.makeText(this, "Developer Error: Check provider_paths.xml!", Toast.LENGTH_LONG).show();
                }
            }
        } else {
            Toast.makeText(this, "No Camera App found on this device!", Toast.LENGTH_SHORT).show();
        }
    }

    private File createImageFile() throws IOException {
        // Create an image file name based on the current timestamp
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String imageFileName = "HFMD_" + timeStamp + "_";

        // Save it to the app's private Pictures directory
        File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        File image = File.createTempFile(
                imageFileName,  /* prefix */
                ".jpg",         /* suffix */
                storageDir      /* directory */
        );

        // Save a file: path for use with ACTION_VIEW intents
        currentPhotoPath = image.getAbsolutePath();
        return image;
    }

    // --- FETCH STUDENT LOGIC (UNCHANGED) ---
    private void fetchStudentDetails() {
        if (studentId == null) return;

        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        String url = SUPABASE_URL + "/rest/v1/student?id=eq." + studentId + "&select=*";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> Toast.makeText(HealthCheckActivity.this, "Network Error", Toast.LENGTH_SHORT).show());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        if (jsonArray.length() > 0) {
                            JSONObject studentData = jsonArray.getJSONObject(0);

                            String fullName = studentData.optString("full_name", "Unknown");
                            String myKid = studentData.optString("mykid_number", "N/A");
                            String healthIssue = studentData.optString("health_issue", "None");
                            String imageUrl = studentData.optString("image_url", "");

                            String p1Name = studentData.optString("parent1_name", "");
                            String p1Phone = studentData.optString("parent1_phone", "");
                            String p1Email = studentData.optString("parent1_email", "");

                            String p2Name = studentData.optString("parent2_name", "");
                            String p2Phone = studentData.optString("parent2_phone", "");
                            String p2Email = studentData.optString("parent2_email", "");

                            runOnUiThread(() -> {
                                tvHCName.setText(fullName);
                                tvHCMyKid.setText("MyKid: " + myKid);
                                tvHCHealthIssue.setText(healthIssue);

                                tvHCParent1Details.setText(p1Name + "\n" + p1Phone + "\n" + p1Email);

                                if (!p2Name.isEmpty() && !p2Name.equals("null")) {
                                    tvHCParent2Details.setText(p2Name + "\n" + p2Phone + "\n" + p2Email);
                                } else {
                                    tvHCParent2Details.setText("N/A");
                                }

                                if (!imageUrl.isEmpty()) {
                                    String safeUrl = imageUrl.replace(" ", "%20");
                                    Glide.with(HealthCheckActivity.this)
                                            .load(safeUrl)
                                            .placeholder(R.drawable.ic_default_person)
                                            .error(R.drawable.ic_default_person)
                                            .into(ivHCProfilePhoto);
                                } else {
                                    Glide.with(HealthCheckActivity.this).load(R.drawable.ic_default_person).into(ivHCProfilePhoto);
                                }
                            });
                        }
                    } catch (Exception e) {
                        Log.e("CAREBUDDY_HC", "JSON Parse Error", e);
                    }
                }
            }
        });
    }
}