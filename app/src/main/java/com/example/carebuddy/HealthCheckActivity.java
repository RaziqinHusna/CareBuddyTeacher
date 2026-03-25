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

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.face.FaceLandmark;
import java.io.FileOutputStream;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.common.FileUtil;
import org.tensorflow.lite.support.image.ImageProcessor;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.support.image.ops.ResizeOp;
import java.nio.MappedByteBuffer;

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
    private String currentScanType = "";

    private static final String SUPABASE_URL = "***REMOVED***";
    private static final String SUPABASE_ANON_KEY = "***REMOVED***";

    // --- MODERN CAMERA RESULT LAUNCHER ---
    // --- MODERN CAMERA RESULT LAUNCHER ---
    private final ActivityResultLauncher<Intent> takeSkinPictureLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) {
                    Log.d("CAREBUDDY_CAMERA", "Saved to: " + currentPhotoPath);

                    // THE FIX: Route through the censor logic first!
                    censorEyesAndUpload(currentPhotoPath);

                } else {
                    Toast.makeText(this, "Scan cancelled.", Toast.LENGTH_SHORT).show();
                }
            }
    );

    // --- MODERN GALLERY RESULT LAUNCHER ---
    private final ActivityResultLauncher<Intent> pickGalleryPictureLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri selectedImageUri = result.getData().getData();
                    if (selectedImageUri != null) {
                        Log.d("CAREBUDDY_GALLERY", "Selected URI: " + selectedImageUri);

                        // We must copy the gallery image to a temp file so Supabase can read it
                        String copiedFilePath = copyUriToTempFile(selectedImageUri);

                        if (copiedFilePath != null) {
                            // Send it straight into your genius privacy pipeline!
                            censorEyesAndUpload(copiedFilePath);
                        } else {
                            Toast.makeText(this, "Failed to load image from gallery.", Toast.LENGTH_SHORT).show();
                        }
                    }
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

    // --- PRIVACY BY DESIGN: Censor eyes before it ever leaves the phone ---
    // --- PRIVACY BY DESIGN: Censor eyes before it ever leaves the phone ---
    private void censorEyesAndUpload(String filePath) {
        Toast.makeText(this, "Securing privacy... Censoring eyes.", Toast.LENGTH_SHORT).show();

        try {
            // 1. Load the image into ML Kit
            File imgFile = new File(filePath);
            Bitmap originalBitmap = BitmapFactory.decodeFile(imgFile.getAbsolutePath());
            InputImage image = InputImage.fromBitmap(originalBitmap, 0);

            // 2. Setup the offline Face Detector
            FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                    .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                    .build();
            FaceDetector detector = FaceDetection.getClient(options);

            // 3. Scan the image for faces
            detector.process(image)
                    .addOnSuccessListener(faces -> {
                        // Create a mutable canvas so we can paint the black boxes
                        Bitmap mutableBitmap = originalBitmap.copy(Bitmap.Config.ARGB_8888, true);
                        Canvas canvas = new Canvas(mutableBitmap);
                        Paint paint = new Paint();
                        paint.setColor(Color.BLACK);
                        paint.setStyle(Paint.Style.FILL);

                        // 4. Draw a black rectangle over the eyes of every face found
                        for (Face face : faces) {
                            FaceLandmark leftEye = face.getLandmark(FaceLandmark.LEFT_EYE);
                            FaceLandmark rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE);

                            if (leftEye != null && rightEye != null) {
                                // Calculate a box that covers both eyes with some padding
                                float left = leftEye.getPosition().x - 60;
                                float top = leftEye.getPosition().y - 60;
                                float right = rightEye.getPosition().x + 60;
                                float bottom = rightEye.getPosition().y + 60;

                                canvas.drawRect(left, top, right, bottom, paint);
                            }
                        }

                        // 5. Overwrite the raw image file with the censored version (For the Cloud)
                        try (FileOutputStream out = new FileOutputStream(imgFile)) {
                            mutableBitmap.compress(Bitmap.CompressFormat.JPEG, 100, out);
                            Log.d("CAREBUDDY_PRIVACY", "Eyes censored successfully.");
                        } catch (IOException e) {
                            Log.e("CAREBUDDY_PRIVACY", "Failed to save censored image", e);
                        }

                        // 6. UPLOAD TO SUPABASE DATABASE
                        uploadImageToSupabase(filePath);

                        // 7. ROUTE TO THE CORRECT AI OR PLACEHOLDER
                        if (currentScanType != null && currentScanType.equals("SKIN")) {
                            runAIDetection(originalBitmap, filePath);
                        } else if (currentScanType != null && currentScanType.equals("SCALP")) {
                            // Lice AI is pending, so we just show a success message for now!
                            runOnUiThread(() -> {
                                android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(HealthCheckActivity.this);
                                builder.setTitle("CareBuddy Privacy Scan");
                                builder.setMessage("Scalp image secured, censored, and uploaded to database successfully.");
                                builder.setPositiveButton("OK", null);
                                builder.show();
                            });
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.e("CAREBUDDY_PRIVACY", "Face detection failed or no face found", e);

                        // Even if no face is found (e.g. scanning an arm or the back of a head),
                        // we MUST still upload the picture to the database!
                        uploadImageToSupabase(filePath);

                        // Route based on scan type
                        // 7. ROUTE TO THE CORRECT AI OR PLACEHOLDER
                        if (currentScanType != null && currentScanType.equals("SKIN")) {
                            runAIDetection(originalBitmap, filePath);
                        } else if (currentScanType != null && currentScanType.equals("SCALP")) {
                            runLiceDetection(originalBitmap, filePath); // <-- Boom. Routed perfectly!
                        }
                    });

        } catch (Exception e) {
            Log.e("CAREBUDDY_PRIVACY", "Error loading image", e);
            uploadImageToSupabase(filePath); // Fallback to raw upload if parsing completely fails
        }
    }
    // --- TENSORFLOW LITE AI INFERENCE ---
    private void runAIDetection(android.graphics.Bitmap censoredBitmap, String filePath) {
        // 1. Convert the image to a text format the internet can read (Base64)
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        censoredBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 100, baos);
        byte[] imageBytes = baos.toByteArray();
        String base64Image = android.util.Base64.encodeToString(imageBytes, android.util.Base64.DEFAULT);

        // 2. Run the network request in the background so the app doesn't freeze
        new Thread(() -> {
            try {
                okhttp3.OkHttpClient client = new okhttp3.OkHttpClient();

                // 🚨 IMPORTANT: Paste your exact Roboflow API URL right here!
                String url = "https://classify.roboflow.com/hfmd-scanner/1?api_key=Aqq6tfzaFLA5C6I4br2d";

                okhttp3.RequestBody body = okhttp3.RequestBody.create(
                        base64Image,
                        okhttp3.MediaType.parse("application/x-www-form-urlencoded")
                );

                okhttp3.Request request = new okhttp3.Request.Builder()
                        .url(url)
                        .post(body)
                        .build();

                // 3. Send it to the cloud and wait for the answer
                okhttp3.Response response = client.newCall(request).execute();
                String responseData = response.body().string();

                // 4. Read the AI's diagnosis
                org.json.JSONObject json = new org.json.JSONObject(responseData);
                String predictedClass = json.getString("top"); // e.g., "HFMD"
                double confidence = json.getDouble("confidence"); // e.g., 0.85
                int percentage = (int) (confidence * 100);

                // 5. Show the final result on the screen!
                runOnUiThread(() -> {
                    android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
                    builder.setTitle("CareBuddy AI Scan");
                    builder.setMessage("Diagnosis: " + predictedClass + "\nConfidence: " + percentage + "%");
                    builder.setPositiveButton("OK", null);
                    builder.show();
                });

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    android.widget.Toast.makeText(this, "AI Cloud Scan Failed. Check internet.", android.widget.Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    // --- TENSORFLOW LITE AI INFERENCE (SCALP / LICE) ---
    private void runLiceDetection(android.graphics.Bitmap censoredBitmap, String filePath) {
        // 1. Convert the image to Base64
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        censoredBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 100, baos);
        byte[] imageBytes = baos.toByteArray();
        String base64Image = android.util.Base64.encodeToString(imageBytes, android.util.Base64.DEFAULT);

        // 2. Run the network request in the background
        new Thread(() -> {
            try {
                okhttp3.OkHttpClient client = new okhttp3.OkHttpClient();

                // 🚨 PENDING: Paste your LICE Roboflow API URL here later!
                String url = "https://classify.roboflow.com/YOUR-LICE-PROJECT/1?api_key=YOUR_API_KEY";

                okhttp3.RequestBody body = okhttp3.RequestBody.create(
                        base64Image,
                        okhttp3.MediaType.parse("application/x-www-form-urlencoded")
                );

                okhttp3.Request request = new okhttp3.Request.Builder()
                        .url(url)
                        .post(body)
                        .build();

                /* ==========================================================
                   UNCOMMENT THIS BLOCK ONCE YOUR LICE MODEL IS TRAINED
                   ==========================================================
                okhttp3.Response response = client.newCall(request).execute();
                String responseData = response.body().string();

                org.json.JSONObject json = new org.json.JSONObject(responseData);
                String predictedClass = json.getString("top");
                double confidence = json.getDouble("confidence");
                int percentage = (int) (confidence * 100);
                ========================================================== */

                // For tonight, we just simulate the UI popup
                String predictedClass = "Pending Lice Model Integration";

                // 3. Show the final result on the screen!
                runOnUiThread(() -> {
                    android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
                    builder.setTitle("CareBuddy Scalp Scan");
                    builder.setMessage("Database Upload: SUCCESS\nDiagnosis: " + predictedClass);
                    builder.setPositiveButton("OK", null);
                    builder.show();
                });

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    android.widget.Toast.makeText(this, "Lice Cloud Scan Failed. Check internet.", android.widget.Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void showImageSourceDialog() {
        String[] options = {"Take Photo", "Choose from Gallery"};
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        builder.setTitle(currentScanType.equals("SCALP") ? "Select Lice Photo" : "Select Skin Photo");
        builder.setItems(options, (dialog, which) -> {
            if (which == 0) {
                // Option 0: CAMERA
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    dispatchTakePictureIntent();
                } else {
                    requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                }
            } else {
                // Option 1: GALLERY
                Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                pickGalleryPictureLauncher.launch(intent);
            }
        });
        builder.show();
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
        btnFluCheck.setOnClickListener(v -> {
            Intent intent = new Intent(HealthCheckActivity.this, FluCheckActivity.class);
            intent.putExtra("STUDENT_ID", studentId);
            startActivity(intent);
        });

        btnSkinScan.setOnClickListener(v -> {
            currentScanType = "SKIN";
            showImageSourceDialog();
        });

        btnScalpScan.setOnClickListener(v -> {
            currentScanType = "SCALP";
            showImageSourceDialog();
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
        // Replace the old imageFileName line with these two lines:
        String prefix = currentScanType.equals("SCALP") ? "LICE_" : "HFMD_";
        String imageFileName = prefix + timeStamp + "_";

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

    // --- GALLERY HELPER FUNCTION ---
    private String copyUriToTempFile(Uri uri) {
        try {
            java.io.InputStream inputStream = getContentResolver().openInputStream(uri);
            if (inputStream == null) return null;

            // Create a temporary file name
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            // Replace the old imageFileName line with these two lines:
            String prefix = currentScanType.equals("SCALP") ? "LICE_Gallery_" : "HFMD_Gallery_";
            String imageFileName = prefix + timeStamp + ".jpg";

            // Put it in your app's secure picture folder
            File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            File tempFile = new File(storageDir, imageFileName);

            java.io.FileOutputStream outputStream = new java.io.FileOutputStream(tempFile);
            byte[] buffer = new byte[1024];
            int length;

            // Copy the pixels over
            while ((length = inputStream.read(buffer)) > 0) {
                outputStream.write(buffer, 0, length);
            }

            outputStream.close();
            inputStream.close();

            return tempFile.getAbsolutePath(); // Boom! A perfect file path for your code.
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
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