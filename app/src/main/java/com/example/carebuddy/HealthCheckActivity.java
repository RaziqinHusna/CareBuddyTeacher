package com.example.carebuddy;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.view.Window;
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
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
import okhttp3.ResponseBody;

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
import android.media.ExifInterface;
import android.graphics.Matrix;

import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.common.FileUtil;
import org.tensorflow.lite.support.image.ImageProcessor;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.support.image.ops.ResizeOp;
import java.nio.MappedByteBuffer;

public class HealthCheckActivity extends BaseActivity {

    private String globalParent1Phone = "";
    private ImageView ivHCBack, ivHCProfilePhoto;
    private TextView tvHCName, tvHCMyKid, tvHCHealthIssue, tvHCParent1Details, tvHCParent2Details;
    private Button btnScalpScan, btnSkinScan, btnFluCheck;

    private String studentId;
    private OkHttpClient client;
    private SharedPreferences prefs;
    private String className;
    private TextView tvHCClassName, tvHCDaysPresent, tvParentInfoToggle, tvTodayStatus;
    private android.widget.LinearLayout layoutParentDetails;
    private androidx.cardview.widget.CardView cvStatusPill;

    // --- CAMERA VARIABLES ---
    private String currentPhotoPath;
    private Uri photoURI;
    private String currentScanType = "";

    private Button btnViewAnalytics;
    private ImageView ivScalpStatus, ivSkinStatus, ivFluStatus;
    private TextView tvScalpNotCompleted, tvScalpDate, tvScalpResult;
    private TextView tvSkinNotCompleted, tvSkinDate, tvSkinResult;
    private TextView tvFluNotCompleted, tvFluDate, tvFluResult;
    private android.widget.LinearLayout layoutScalpCompleted, layoutSkinCompleted, layoutFluCompleted;

    private TextView tvP1Name, tvP1Phone, tvP1Email;
    private TextView tvP2Name, tvP2Phone, tvP2Email;
    private ImageView ivCopyP1Phone, ivCopyP1Email, ivCopyP2Phone, ivCopyP2Email;
    private android.widget.LinearLayout layoutParent2;

    protected static final String SUPABASE_URL = BuildConfig.SUPABASE_URL;
    protected static final String SUPABASE_ANON_KEY = BuildConfig.SUPABASE_ANON_KEY;

    // camera result launcher
    private final ActivityResultLauncher<Intent> takeSkinPictureLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) {
                    Log.d("CAREBUDDY_CAMERA", "Saved to: " + currentPhotoPath);

                    censorEyesAndUpload(currentPhotoPath);

                } else {
                    Toast.makeText(this, "Scan cancelled.", Toast.LENGTH_SHORT).show();
                }
            }
    );

    // gallery result launcher
    private final ActivityResultLauncher<Intent> pickGalleryPictureLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri selectedImageUri = result.getData().getData();
                    if (selectedImageUri != null) {
                        Log.d("CAREBUDDY_GALLERY", "Selected URI: " + selectedImageUri);

                        // copy the gallery image to a temp file so Supabase can read it
                        String copiedFilePath = copyUriToTempFile(selectedImageUri);

                        if (copiedFilePath != null) {
                            // censor eyes first
                            censorEyesAndUpload(copiedFilePath);
                        } else {
                            Toast.makeText(this, "Failed to load image from gallery.", Toast.LENGTH_SHORT).show();
                        }
                    }
                }
            }
    );

    // permission launcher
    private final ActivityResultLauncher<String> requestCameraPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (isGranted) {
                    // Permission granted
                    dispatchTakePictureIntent();
                } else {
                    Toast.makeText(this, "Camera permission is required to scan for HFMD!", Toast.LENGTH_LONG).show();
                }
            }
    );



    // resize image to avoid network timeout
    private Bitmap getResizedBitmap(Bitmap image, int maxSize) {
        int width = image.getWidth();
        int height = image.getHeight();
        float bitmapRatio = (float) width / (float) height;
        if (bitmapRatio > 1) {
            width = maxSize;
            height = (int) (width / bitmapRatio);
        } else {
            height = maxSize;
            width = (int) (height * bitmapRatio);
        }
        return Bitmap.createScaledBitmap(image, width, height, true);
    }

    //  high resolution picture in supabase
    private void uploadImageAndSaveRecord(String filePath, String scanType, String finalDiagnosis, int confidenceScore) {
        File file = new File(filePath);
        if (!file.exists()) return;

        RequestBody requestBody = RequestBody.create(file, okhttp3.MediaType.parse("image/jpeg"));
        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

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
                runOnUiThread(() -> Toast.makeText(HealthCheckActivity.this, "Upload failed.", Toast.LENGTH_SHORT).show());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    String publicImageUrl = SUPABASE_URL + "/storage/v1/object/public/health_scans/" + fileName;
                    insertHealthRecordIntoDatabase(scanType, finalDiagnosis, confidenceScore, publicImageUrl, validAuthToken);
                } else {
                    runOnUiThread(() -> Toast.makeText(HealthCheckActivity.this, "Storage Error.", Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void insertHealthRecordIntoDatabase(String scanType, String finalDiagnosis, int confidenceScore, String imageUrl, String validAuthToken) {
        try {
            JSONObject record = new JSONObject();
            record.put("student_id", studentId);
            record.put("type", scanType);
            record.put("result", finalDiagnosis);
            record.put("confidence", confidenceScore);
            record.put("image_url", imageUrl);

            RequestBody body = RequestBody.create(record.toString(), okhttp3.MediaType.parse("application/json; charset=utf-8"));
            String insertUrl = SUPABASE_URL + "/rest/v1/health_records";

            Request request = new Request.Builder()
                    .url(insertUrl)
                    .addHeader("apikey", SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + validAuthToken)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .post(body)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {}

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    if (response.isSuccessful()) {
                        // --- FIXED TRIGGER CHECKPOINT ---
                        // Intercepts verified high risk diagnostics and sends them up to the Web Admin panel
                        if (finalDiagnosis.toLowerCase().contains("high risk")) {
                            pushRiskAlertToAdmin(scanType, finalDiagnosis);
                        }

                        runOnUiThread(() -> {
                            Toast.makeText(HealthCheckActivity.this, "Health Check Saved! ✅", Toast.LENGTH_LONG).show();
                            fetchWeeklyHealthChecks();
                        });
                    } else {
                        Log.e("CAREBUDDY_DB", "Insert Error: " + response.body().string());
                    }
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // --- ADD THIS HELPER WORKER METHOD TO HEALTHCHECKACTIVITY ---
    private void pushRiskAlertToAdmin(String scanType, String evaluationResult) {
        String teacherId = prefs.getString("teacher_id", "");
        String kindergartenId = prefs.getString("kindergarten_id", "");
        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        String studentName = tvHCName.getText().toString().trim();
        if (studentName.isEmpty()) studentName = "A student";

        try {
            JSONObject payload = new JSONObject();
            payload.put("teacher_id", teacherId);
            payload.put("kindergarten_id", kindergartenId);
            payload.put("title", scanType.equals("SCALP") ? "High-Risk Scalp Alert" : "High-Risk Skin Alert");
            payload.put("message", studentName + " has been flagged with critical signs: " + evaluationResult);
            payload.put("priority", "URGENT");
            payload.put("type", "INDIVIDUAL");
            payload.put("is_read", false);

            JSONObject metadata = new JSONObject();
            metadata.put("student_id", studentId);
            metadata.put("db_type", scanType);
            payload.put("metadata", metadata);

            RequestBody body = RequestBody.create(payload.toString(), okhttp3.MediaType.parse("application/json; charset=utf-8"));
            String notifUrl = SUPABASE_URL + "/rest/v1/notifications";

            Request request = new Request.Builder()
                    .url(notifUrl)
                    .addHeader("apikey", SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + validAuthToken)
                    .addHeader("Content-Type", "application/json")
                    .post(body)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    if (response.isSuccessful()) {
                        Log.d("CAREBUDDY_SCAN_NOTIF", "Admin warning routed successfully!");
                    } else {
                        Log.e("CAREBUDDY_SCAN_NOTIF", "Admin warning rejected: " + response.code());
                    }
                }

                @Override
                public void onFailure(Call call, IOException e) {
                    Log.e("CAREBUDDY_SCAN_NOTIF", "Failed to reach backend notification logs: " + e.getMessage());
                }
            });
        } catch (Exception e) {
            Log.e("CAREBUDDY_SCAN_NOTIF", "Failed to compile structured request body payload: " + e.getMessage());
        }
    }

    private double calculateImageSharpness(Bitmap bitmap) {
        Bitmap smallBitmap = Bitmap.createScaledBitmap(bitmap, 200, 200, false);
        int width = smallBitmap.getWidth();
        int height = smallBitmap.getHeight();
        int[] pixels = new int[width * height];
        smallBitmap.getPixels(pixels, 0, width, 0, 0, width, height);

        double[] grays = new double[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            grays[i] = 0.299 * ((p >> 16) & 0xff) + 0.587 * ((p >> 8) & 0xff) + 0.114 * (p & 0xff);
        }

        double mean = 0;
        double[] laplacian = new double[pixels.length];
        for (int y = 1; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                int idx = y * width + x;
                double lap = (grays[idx] * -4) + grays[idx - 1] + grays[idx + 1] + grays[idx - width] + grays[idx + width];
                laplacian[idx] = lap;
                mean += lap;
            }
        }
        mean /= pixels.length;
        double variance = 0;
        for (double v : laplacian) variance += Math.pow(v - mean, 2);
        return variance / pixels.length;
    }

    // Use this to completely isolate the AI input from the Privacy processing
    private void censorEyesAndUpload(String filePath) {
        showLoadingSpinner(true);
        //Toast.makeText(this, "Analyzing image...", Toast.LENGTH_SHORT).show();

        try {
            File imgFile = new File(filePath);
            Bitmap originalBitmap = BitmapFactory.decodeFile(imgFile.getAbsolutePath());

            if (originalBitmap == null) {
                showLoadingSpinner(false);
                Toast.makeText(this, "Failed to load image file.", Toast.LENGTH_SHORT).show();
                return;
            }

            // Now run the check
            double sharpness = calculateImageSharpness(originalBitmap);
            Log.d("BLUR_CHECK", "Sharpness: " + sharpness);

            if (calculateImageSharpness(originalBitmap) < 12.0) {
                showLoadingSpinner(false);
                Toast.makeText(this, "Image is too blurry! Please retake.", Toast.LENGTH_LONG).show();
                return;
            }

            // 1. AI PATH: The original, untouched bitmap
            Bitmap pureImageForAI = originalBitmap.copy(originalBitmap.getConfig(), true);

            // 2. PRIVACY PATH: Process the censorship only for the storage file
            InputImage image = InputImage.fromBitmap(originalBitmap, 0);
            FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                    .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                    .build();
            FaceDetector detector = FaceDetection.getClient(options);

            detector.process(image).addOnSuccessListener(faces -> {
                Bitmap censoredBitmapForDB = originalBitmap.copy(Bitmap.Config.ARGB_8888, true);
                Canvas canvas = new Canvas(censoredBitmapForDB);
                Paint paint = new Paint();
                paint.setColor(Color.BLACK);
                paint.setStyle(Paint.Style.FILL);

                int padding = 25;
                for (Face face : faces) {
                    FaceLandmark leftEye = face.getLandmark(FaceLandmark.LEFT_EYE);
                    FaceLandmark rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE);
                    if (leftEye != null && rightEye != null) {
                        canvas.drawRect(leftEye.getPosition().x - padding, leftEye.getPosition().y - padding,
                                leftEye.getPosition().x + padding, leftEye.getPosition().y + padding, paint);
                        canvas.drawRect(rightEye.getPosition().x - padding, rightEye.getPosition().y - padding,
                                rightEye.getPosition().x + padding, rightEye.getPosition().y + padding, paint);
                    }
                }

                // Save ONLY the censored version to the file system
                try (FileOutputStream out = new FileOutputStream(imgFile)) {
                    censoredBitmapForDB.compress(Bitmap.CompressFormat.JPEG, 95, out);
                } catch (IOException e) { Log.e("CAREBUDDY_PRIVACY", "Save error", e); }

                // 3. TRIGGER AI: Pass the PURE bitmap
                if (currentScanType.equals("SKIN")) {
                    runAIDetection(pureImageForAI, filePath);
                } else {
                    runLiceDetection(pureImageForAI, filePath);
                }
            }).addOnFailureListener(e -> {
                // If face detection fails, still run AI on the pure image
                if (currentScanType.equals("SKIN")) {
                    runAIDetection(pureImageForAI, filePath);
                } else {
                    runLiceDetection(pureImageForAI, filePath);
                }
            });
        } catch (Exception e) {
            showLoadingSpinner(false);
            Toast.makeText(this, "Image processing failed.", Toast.LENGTH_SHORT).show();
        }
    }


    // AI inference for skin
    private void showImageSourceDialog() {
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_image_source);

        dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);

        TextView tvSourceTitle = dialog.findViewById(R.id.tvSourceTitle);
        TextView tvInstructions = dialog.findViewById(R.id.tvInstructions);
        Button btnCamera = dialog.findViewById(R.id.btnCamera);
        Button btnGallery = dialog.findViewById(R.id.btnGallery);

        if (currentScanType.equals("SCALP")) {
            tvSourceTitle.setText("Scalp & Lice Scan");
            tvInstructions.setText(
                    "• This feature uses an Object Detection AI to locate head lice.\n" +
                            "• Aim directly at the top of the child's head, close to the roots.\n" +
                            "• Ensure good lighting: Not too dark, but avoid harsh glares that make hair shine.\n" +
                            "• Aiming at non-hair surfaces will return improper results."
            );
        } else {
            tvSourceTitle.setText("Skin Disease Scan");
            tvInstructions.setText(
                    "• This feature checks for contagious diseases like HFMD, Measles, or Chickenpox.\n" +
                            "• Aim directly at the skin around the face (particularly the mouth), arms, or legs.\n" +
                            "• Ensure good lighting: Avoid heavy shadows or extreme brightness."
            );
        }

        btnCamera.setOnClickListener(v -> {
            dialog.dismiss();
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                dispatchTakePictureIntent();
            } else {
                requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            }
        });

        btnGallery.setOnClickListener(v -> {
            dialog.dismiss();
            Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            pickGalleryPictureLauncher.launch(intent);
        });

        dialog.show();
    }

    // AI inference for skin (Image Classification)
    private void runAIDetection(Bitmap pureBitmapForAI, String filePath) {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        // Just compress the raw image. Do NOT manually resize.
        pureBitmapForAI.compress(Bitmap.CompressFormat.JPEG, 90, baos);
        String base64Image = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP);

        new Thread(() -> {
            try {
                okhttp3.OkHttpClient aiClient = new OkHttpClient.Builder().connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS).build();
                String url = "https://classify.roboflow.com/hfmd-scanner/6?api_key=Aqq6tfzaFLA5C6I4br2d";

                okhttp3.RequestBody body = RequestBody.create(base64Image, okhttp3.MediaType.parse("application/x-www-form-urlencoded"));
                okhttp3.Request request = new okhttp3.Request.Builder().url(url).post(body).build();
                okhttp3.Response response = aiClient.newCall(request).execute();


                String responseData = response.body().string();
                JSONObject json = new JSONObject(responseData);
                // ... (Parsing logic remains the same)
                String topClass = json.has("top") ? json.getString("top") : "Unknown";
                int topPercentage = json.has("confidence") ? (int) (json.getDouble("confidence") * 100) : 0;

                runOnUiThread(() -> {
                    if (topClass.equalsIgnoreCase("Noise")) {
                        Toast.makeText(this, "Failed to detect skin. Please try again.", Toast.LENGTH_LONG).show();
                    } else {
                        showHITLDialog("SKIN", topClass, "Confidence: " + topPercentage + "%", topPercentage, filePath, topPercentage < 60);
                    }
                });
            } catch (Exception e) { e.printStackTrace(); }
        }).start();
    }

    // AI inference for scalp (Object Detection - REVERTED)
    private void runLiceDetection(android.graphics.Bitmap censoredBitmap, String filePath) {
        // Reverted to your exact original working Base64 logic
        Bitmap resizedBitmap = getResizedBitmap(censoredBitmap, 800);
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        resizedBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, baos);
        String base64Image = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.DEFAULT);

        new Thread(() -> {
            try {
                okhttp3.OkHttpClient aiClient = new okhttp3.OkHttpClient.Builder()
                        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                        .build();

                String url = "https://detect.roboflow.com/lice-and-nits/1?api_key=QnYknv8RcvW0ZVKIiboi&confidence=25";
                okhttp3.RequestBody body = okhttp3.RequestBody.create(base64Image, okhttp3.MediaType.parse("application/x-www-form-urlencoded"));
                okhttp3.Request request = new okhttp3.Request.Builder().url(url).post(body).build();
                okhttp3.Response response = aiClient.newCall(request).execute();

                String responseData = response.body().string();
                org.json.JSONObject json = new org.json.JSONObject(responseData);

                int maxConfidence = 0;
                String displayResult = "No Lice Detected";

                if (json.has("predictions") && json.getJSONArray("predictions").length() > 0) {
                    org.json.JSONArray predictions = json.getJSONArray("predictions");
                    for (int i = 0; i < predictions.length(); i++) {
                        org.json.JSONObject pred = predictions.getJSONObject(i);
                        int conf = (int) (pred.getDouble("confidence") * 100);
                        if (conf > maxConfidence) {
                            maxConfidence = conf;
                        }
                    }
                    displayResult = "Lice/Nits Found";
                }

                final int finalPct = maxConfidence;
                final boolean isAmbiguous = (finalPct > 0 && finalPct < 40);
                final String confidenceText = finalPct > 0 ? "Highest Confidence: " + finalPct + "%" : "Clear Scalp";
                final String finalDisplayResult = displayResult;

                runOnUiThread(() -> showHITLDialog("SCALP", finalDisplayResult, confidenceText, finalPct, filePath, isAmbiguous));

            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Scalp AI Scan Failed. Check internet.", Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    // UPDATED SIGNATURE: Added boolean isAmbiguous
    private void showHITLDialog(String scanType, String aiDiagnosis, String confidenceText, int confidenceScore, String filePath, boolean isAmbiguous) {

        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_hitl_verification);

        dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);

        TextView tvAiResult = dialog.findViewById(R.id.tvAiResult);
        androidx.cardview.widget.CardView cvAmbiguousWarning = dialog.findViewById(R.id.cvAmbiguousWarning);
        android.widget.CheckBox cbQ1 = dialog.findViewById(R.id.cbQ1);
        android.widget.CheckBox cbQ2 = dialog.findViewById(R.id.cbQ2);
        Button btnVerifySave = dialog.findViewById(R.id.btnVerifySave);
        Button btnRescan = dialog.findViewById(R.id.btnRescan);

        // Show the yellow warning box if threshold failed
        if (isAmbiguous) {
            cvAmbiguousWarning.setVisibility(android.view.View.VISIBLE);
            tvAiResult.setText("AI Scan: Ambiguous Result\n" + confidenceText);
        } else {
            cvAmbiguousWarning.setVisibility(android.view.View.GONE);
            tvAiResult.setText("AI Scan: " + aiDiagnosis + "\n" + confidenceText);
        }

        if (scanType.equals("SKIN")) {
            cbQ1.setText("Are there visible blisters/rashes on hands, feet, or mouth?");
            cbQ2.setText("Does the child have a fever?");
        } else {
            cbQ1.setText("Are there white specks firmly attached to the hair shaft?");
            cbQ2.setText("Is the child scratching their head frequently?");
        }

        btnVerifySave.setOnClickListener(v -> {
            boolean isQ1Checked = cbQ1.isChecked();
            boolean isQ2Checked = cbQ2.isChecked();

            String finalDiagnosis = aiDiagnosis;

            // Updated Human-in-the-Loop Logic: Human overrides AI completely
            if (scanType.equals("SKIN")) {
                if (isQ1Checked) {
                    // Q1 is the primary symptom. If checked, it is High Risk regardless of AI.
                    finalDiagnosis = "High Risk: HFMD Symptoms Verified";
                } else if (isQ2Checked) {
                    // No blisters, but child has a fever. Human overrules AI.
                    finalDiagnosis = "Monitor: Fever / Non-Specific Symptoms";
                } else {
                    // No blisters, no fever. Human completely dismisses the AI result.
                    finalDiagnosis = "Clear: AI False Positive Dismissed";
                }
            } else if (scanType.equals("SCALP")) {
                if (isQ1Checked) {
                    // Nits are firmly attached. High Risk regardless of AI.
                    finalDiagnosis = "High Risk: Head Lice Verified";
                } else if (isQ2Checked) {
                    // Itchy, but nits are NOT attached (Safely catches Dandruff/Eczema).
                    finalDiagnosis = "Monitor: Itchy Scalp (Potential Dandruff)";
                } else {
                    // Not attached, not itchy. Human completely dismisses the AI result.
                    finalDiagnosis = "Clear: AI False Positive Dismissed";
                }
            }

            // Force override if it was originally ambiguous but user forces save without checking boxes
            if (isAmbiguous && !isQ1Checked && !isQ2Checked) {
                finalDiagnosis = "Clear: Override Ambiguous Scan";
            }

            Toast.makeText(this, "Saving...", Toast.LENGTH_SHORT).show();
            uploadImageAndSaveRecord(filePath, scanType, finalDiagnosis, confidenceScore);
            dialog.dismiss();

            // Trigger WhatsApp quarantine alert only on verified High Risk
            if (finalDiagnosis.contains("High Risk")) {
                String diseaseName = scanType.equals("SCALP") ? "Head Lice" : "HFMD (Hand, Foot, and Mouth Disease)";
                promptWhatsAppRedirection(tvHCName.getText().toString().trim(), diseaseName);
            }
        });

        btnRescan.setOnClickListener(v -> {
            dialog.dismiss();
            showImageSourceDialog();
        });

        dialog.setCancelable(false);
        dialog.show();
    }
    private void promptWhatsAppRedirection(String studentName, String diseaseName) {
        if (globalParent1Phone == null || globalParent1Phone.isEmpty() || globalParent1Phone.equals("N/A")) {
            Toast.makeText(this, "Cannot open WhatsApp: Parent contact missing.", Toast.LENGTH_LONG).show();
            return;
        }

        String standardizedPhone = globalParent1Phone.trim().replace("-", "").replace(" ", "");
        if (standardizedPhone.startsWith("0")) {
            standardizedPhone = "6" + standardizedPhone;
        }

        String parentNameStr = tvP1Name.getText().toString().trim();
        String safeParentName = (!parentNameStr.isEmpty() && !parentNameStr.equals("N/A")) ? parentNameStr : "Parent";

        // Structured message template using exact formatting criteria
        String messageTemplate = "Dear *" + safeParentName + "*,\n\n" +
                "your child, *" + studentName + "*, is flagged with potential symptom of *" + diseaseName + "*. " +
                "for the health and safety of all children, please *collect your child from the kindergarten and seek medical attention IMMEDIATELY.* " +
                "Your child is currently being quarantined to prevent the risk of the disease spreading.\n\n" +
                "Thank you for your attention.\n\n" +
                "_CareBuddy_";

        String finalPhone = standardizedPhone;

        runOnUiThread(() -> {
            Dialog dialog = new Dialog(this);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setContentView(R.layout.dialog_whatsapp_redirect);

            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                dialog.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            }

            Button btnConfirm = dialog.findViewById(R.id.btnConfirmWhatsApp);


            if (btnConfirm != null) {
                btnConfirm.setOnClickListener(v -> {
                    dialog.dismiss();
                    try {
                        String whatsappUrl = "https://api.whatsapp.com/send?phone=" + finalPhone + "&text=" + Uri.encode(messageTemplate);
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl));
                        startActivity(intent);

                        Toast.makeText(HealthCheckActivity.this, "Redirecting to WhatsApp.", Toast.LENGTH_LONG).show();

                        // REMOVE THE finish(); LINE BELOW
                        // finish();

                    } catch (Exception e) {
                        Toast.makeText(HealthCheckActivity.this, "WhatsApp not installed.", Toast.LENGTH_SHORT).show();
                    }
                    // By removing finish(), the user remains on HealthCheckActivity
                });
            }

            dialog.setCancelable(false);
            if (!isFinishing() && !isDestroyed()) {
                dialog.show();
            }
        });
    }

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_health_check);

        // INITIALIZE PREFS AND CLIENT FIRST
        client = new OkHttpClient();
        prefs = getSharedPreferences("CareBuddyPrefs", MODE_PRIVATE);

        studentId = getIntent().getStringExtra("STUDENT_ID");
        className = getIntent().getStringExtra("CLASS_NAME");

        ivHCBack = findViewById(R.id.ivHCBack);
        ivHCProfilePhoto = findViewById(R.id.ivHCProfilePhoto);
        tvHCName = findViewById(R.id.tvHCName);
        tvHCClassName = findViewById(R.id.tvHCClassName);
        tvHCMyKid = findViewById(R.id.tvHCMyKid);
        tvHCHealthIssue = findViewById(R.id.tvHCHealthIssue);

        tvP1Name = findViewById(R.id.tvP1Name);
        tvP1Phone = findViewById(R.id.tvP1Phone);
        tvP1Email = findViewById(R.id.tvP1Email);
        tvP2Name = findViewById(R.id.tvP2Name);
        tvP2Phone = findViewById(R.id.tvP2Phone);
        tvP2Email = findViewById(R.id.tvP2Email);

        ivCopyP1Phone = findViewById(R.id.ivCopyP1Phone);
        ivCopyP1Email = findViewById(R.id.ivCopyP1Email);
        ivCopyP2Phone = findViewById(R.id.ivCopyP2Phone);
        ivCopyP2Email = findViewById(R.id.ivCopyP2Email);
        layoutParent2 = findViewById(R.id.layoutParent2);

        tvHCDaysPresent = findViewById(R.id.tvHCDaysPresent);
        tvParentInfoToggle = findViewById(R.id.tvParentInfoToggle);
        layoutParentDetails = findViewById(R.id.layoutParentDetails);
        tvTodayStatus = findViewById(R.id.tvTodayStatus);
        cvStatusPill = findViewById(R.id.cvStatusPill);

        btnScalpScan = findViewById(R.id.btnScalpScan);
        btnSkinScan = findViewById(R.id.btnSkinScan);
        btnFluCheck = findViewById(R.id.btnFluCheck);

        btnViewAnalytics = findViewById(R.id.btnViewAnalytics);

        ivScalpStatus = findViewById(R.id.ivScalpStatus);
        tvScalpNotCompleted = findViewById(R.id.tvScalpNotCompleted);
        tvScalpDate = findViewById(R.id.tvScalpDate);
        tvScalpResult = findViewById(R.id.tvScalpResult);
        layoutScalpCompleted = findViewById(R.id.layoutScalpCompleted);

        ivSkinStatus = findViewById(R.id.ivSkinStatus);
        tvSkinNotCompleted = findViewById(R.id.tvSkinNotCompleted);
        tvSkinDate = findViewById(R.id.tvSkinDate);
        tvSkinResult = findViewById(R.id.tvSkinResult);
        layoutSkinCompleted = findViewById(R.id.layoutSkinCompleted);

        ivFluStatus = findViewById(R.id.ivFluStatus);
        tvFluNotCompleted = findViewById(R.id.tvFluNotCompleted);
        tvFluDate = findViewById(R.id.tvFluDate);
        tvFluResult = findViewById(R.id.tvFluResult);
        layoutFluCompleted = findViewById(R.id.layoutFluCompleted);

        if (className != null && !className.isEmpty()) {
            tvHCClassName.setText(className);
        } else {
            tvHCClassName.setText("Loading Class..."); // Better UX while fetching
        }

        ivHCBack.setOnClickListener(v -> finish());

        tvParentInfoToggle.setOnClickListener(v -> {
            if (layoutParentDetails.getVisibility() == android.view.View.GONE) {
                layoutParentDetails.setVisibility(android.view.View.VISIBLE);
                tvParentInfoToggle.setText("Hide Parent Information  ▲");
            } else {
                layoutParentDetails.setVisibility(android.view.View.GONE);
                tvParentInfoToggle.setText("View Parent Information  ▼");
            }
        });

        btnViewAnalytics.setOnClickListener(v -> {
            Intent intent = new Intent(HealthCheckActivity.this, StudentAnalyticsActivity.class);
            intent.putExtra("STUDENT_ID", studentId);
            startActivity(intent);
        });

        btnFluCheck.setOnClickListener(v -> {
            Intent intent = new Intent(HealthCheckActivity.this, FluCheckActivity.class);
            intent.putExtra("STUDENT_ID", studentId);
            intent.putExtra("STUDENT_NAME", tvHCName.getText().toString().trim());
            intent.putExtra("PARENT_PHONE", globalParent1Phone); // <-- Send the number along!
            intent.putExtra("PARENT_NAME", tvP1Name.getText().toString().trim()); // <-- Add this line!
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

        // FETCH ALL DATA
        fetchStudentDetails();
        fetchYearlyAttendance();
        fetchTodayStatus();
        fetchWeeklyHealthChecks();
        fetchYearlyHealthIssuesCount();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Start spinner only when we are actually performing the network tasks
        showLoadingSpinner(true);
        fetchWeeklyHealthChecks();
        fetchTodayStatus();
    }

    private void fetchClassName(String classId) {
        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        String url = SUPABASE_URL + "/rest/v1/class?id=eq." + classId + "&select=name";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) { }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        if (jsonArray.length() > 0) {
                            JSONObject classData = jsonArray.getJSONObject(0);

                            // Grab the name
                            String fetchedClassName = classData.optString("name", "Unknown Class");

                            // Update the UI
                            runOnUiThread(() -> tvHCClassName.setText(fetchedClassName));
                        }
                    } catch (Exception e) {
                        Log.e("CAREBUDDY_CLASS", "JSON Parse Error", e);
                    }
                }
            }
        });
    }

    private void fetchYearlyHealthIssuesCount() {
        if (studentId == null) return;

        // Reset tracking boundaries on the first day of every year dynamically
        String currentYearStr = new SimpleDateFormat("yyyy", Locale.getDefault()).format(new Date());
        String trackingStartDate = currentYearStr + "-01-01T00:00:00.000Z";

        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        // Query criteria selects high risk variables since Jan 1st
        String url = SUPABASE_URL + "/rest/v1/health_records?student_id=eq." + studentId +
                "&result=ilike.*high%20risk*&created_at=gte." + trackingStartDate + "&select=id";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) { Log.e("CAREBUDDY_ANALYTICS", "Failed to reach health counters"); }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JSONArray incidentsArray = new JSONArray(response.body().string());
                        int criticalIncidentCount = incidentsArray.length();

                        runOnUiThread(() -> {
                            // Find the custom layout widget inside your CardView container stack
                            TextView tvYearlyHealthIssues = findViewById(R.id.layoutStatsRow)
                                    .findViewWithTag("yearly_health_count_text");

                            // Fallback programmatically finding it by matching its index row constraints if a tag isn't declared
                            if (tvYearlyHealthIssues == null) {
                                // Direct lookup via standard layout casting hierarchies
                                android.widget.LinearLayout statsLayout = findViewById(R.id.layoutStatsRow);
                                if (statsLayout != null && statsLayout.getChildCount() > 1) {
                                    androidx.cardview.widget.CardView issuesCard = (androidx.cardview.widget.CardView) statsLayout.getChildAt(1);
                                    android.widget.LinearLayout innerLayout = (android.widget.LinearLayout) issuesCard.getChildAt(0);
                                    tvYearlyHealthIssues = (TextView) innerLayout.getChildAt(1);
                                }
                            }

                            if (tvYearlyHealthIssues != null) {
                                tvYearlyHealthIssues.setText(criticalIncidentCount + " times");
                            }
                        });
                    } catch (Exception e) { e.printStackTrace(); }
                }
            }
        });
    }

    private void fetchWeeklyHealthChecks() {
        if (studentId == null) return;

        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setFirstDayOfWeek(java.util.Calendar.SUNDAY);
        int currentDay = cal.get(java.util.Calendar.DAY_OF_WEEK);
        cal.add(java.util.Calendar.DAY_OF_YEAR, java.util.Calendar.SUNDAY - currentDay);

        String startOfWeekDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

        String accessToken = prefs.getString("access_token", "");
        String validAuthToken = accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken;

        String url = SUPABASE_URL + "/rest/v1/health_records?student_id=eq." + studentId + "&created_at=gte." + startOfWeekDate;

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + validAuthToken)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) { }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        String jsonString = response.body().string();
                        Log.d("CAREBUDDY_WEEKLY", "Weekly Data from Supabase: " + jsonString);

                        JSONArray records = new JSONArray(jsonString);

                        boolean scalpDone = false;
                        boolean skinDone = false;
                        boolean fluDone = false;

                        SimpleDateFormat dbFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault());
                        SimpleDateFormat displayFormat = new SimpleDateFormat("'Checked:' EEE, d MMM", Locale.getDefault());

                        for (int i = 0; i < records.length(); i++) {
                            JSONObject record = records.getJSONObject(i);
                            String type = record.optString("type");
                            String resultText = record.optString("result", "Clear");
                            String rawDate = record.optString("created_at");

                            // Grab the confidence as an integer
                            int confScore = record.optInt("confidence", 0);

                            String formattedDate = "Checked: Today";
                            try {
                                Date dateObj = dbFormat.parse(rawDate);
                                formattedDate = displayFormat.format(dateObj);
                            } catch (Exception ignored) {}

                            // Append the confidence to the date line for the UI
                            if (confScore > 0) {
                                formattedDate = formattedDate + " | AI: " + confScore + "%";
                            }

                            // Since we want the data for the UI block, we capture the final variables
                            final String finalDate = formattedDate;
                            final String finalResult = resultText;

                            if (type.equals("SCALP")) {
                                scalpDone = true;
                                runOnUiThread(() -> updateCardUI("SCALP", true, finalDate, finalResult));
                            } else if (type.equals("SKIN")) {
                                skinDone = true;
                                runOnUiThread(() -> updateCardUI("SKIN", true, finalDate, finalResult));
                            } else if (type.equals("FLU")) {
                                fluDone = true;
                                runOnUiThread(() -> updateCardUI("FLU", true, finalDate, finalResult));
                            }
                        }

                        final boolean fScalp = scalpDone;
                        final boolean fSkin = skinDone;
                        final boolean fFlu = fluDone;

                        runOnUiThread(() -> {
                            if (!fScalp) updateCardUI("SCALP", false, "", "");
                            if (!fSkin) updateCardUI("SKIN", false, "", "");
                            if (!fFlu) updateCardUI("FLU", false, "", "");
                        });

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                } else {
                    Log.e("CAREBUDDY_WEEKLY", "Supabase Error: " + response.body().string());
                }
            }
        });
    }

    // Helper method to toggle the Views, Colors, and Button text
    private void updateCardUI(String type, boolean isCompleted, String date, String result) {
        // Dynamic Color Palettes
        int colorGreen = android.graphics.Color.parseColor("#2E7D32"); // Task Done
        int colorOrange = android.graphics.Color.parseColor("#E65100"); // Monitor
        int colorRed = android.graphics.Color.parseColor("#C62828");   // High Risk / Not Done
        int colorTheme = android.graphics.Color.parseColor("#d1544e"); // CareBuddy Theme

        int resultColor;
        String resultPrefix;

        // Determine the Risk Level from the text for the inner box
        String lowerResult = result.toLowerCase();
        if (lowerResult.contains("clear") || lowerResult.contains("healthy")) {
            resultColor = colorGreen;
            resultPrefix = "✅ ";
        } else if (lowerResult.contains("monitor")) {
            resultColor = colorOrange;
            resultPrefix = "⚠️ ";
        } else {
            resultColor = colorRed;
            resultPrefix = "❌ ";
        }

        if (type.equals("SCALP")) {
            if (isCompleted) {
                tvScalpNotCompleted.setVisibility(android.view.View.GONE);
                layoutScalpCompleted.setVisibility(android.view.View.VISIBLE);
                tvScalpDate.setText(date);
                tvScalpResult.setText(resultPrefix + result);
                tvScalpResult.setTextColor(resultColor);

                ivScalpStatus.setImageResource(R.drawable.ic_check);
                ivScalpStatus.setImageTintList(android.content.res.ColorStateList.valueOf(colorGreen));

                btnScalpScan.setText("Scan Again");
                btnScalpScan.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E8DFD8")));
                btnScalpScan.setTextColor(colorTheme);
            } else {
                tvScalpNotCompleted.setVisibility(android.view.View.VISIBLE);
                layoutScalpCompleted.setVisibility(android.view.View.GONE);

                ivScalpStatus.setImageResource(R.drawable.ic_clear);
                ivScalpStatus.setImageTintList(android.content.res.ColorStateList.valueOf(colorTheme));

                btnScalpScan.setText("Scan Now");
                btnScalpScan.setBackgroundTintList(android.content.res.ColorStateList.valueOf(colorTheme));
                btnScalpScan.setTextColor(Color.WHITE);
            }
        }
        else if (type.equals("SKIN")) {
            if (isCompleted) {
                tvSkinNotCompleted.setVisibility(android.view.View.GONE);
                layoutSkinCompleted.setVisibility(android.view.View.VISIBLE);
                tvSkinDate.setText(date);
                tvSkinResult.setText(resultPrefix + result);
                tvSkinResult.setTextColor(resultColor);

                ivSkinStatus.setImageResource(R.drawable.ic_check);
                ivSkinStatus.setImageTintList(android.content.res.ColorStateList.valueOf(colorGreen));

                btnSkinScan.setText("Scan Again");
                btnSkinScan.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E8DFD8")));
                btnSkinScan.setTextColor(colorTheme);
            } else {
                tvSkinNotCompleted.setVisibility(android.view.View.VISIBLE);
                layoutSkinCompleted.setVisibility(android.view.View.GONE);

                ivSkinStatus.setImageResource(R.drawable.ic_clear);
                ivSkinStatus.setImageTintList(android.content.res.ColorStateList.valueOf(colorTheme));

                btnSkinScan.setText("Scan Now");
                btnSkinScan.setBackgroundTintList(android.content.res.ColorStateList.valueOf(colorTheme));
                btnSkinScan.setTextColor(Color.WHITE);
            }
        }
        else if (type.equals("FLU")) {
            if (isCompleted) {
                tvFluNotCompleted.setVisibility(android.view.View.GONE);
                layoutFluCompleted.setVisibility(android.view.View.VISIBLE);
                tvFluDate.setText(date);
                tvFluResult.setText(resultPrefix + result);
                tvFluResult.setTextColor(resultColor);

                ivFluStatus.setImageResource(R.drawable.ic_check);
                ivFluStatus.setImageTintList(android.content.res.ColorStateList.valueOf(colorGreen));

                btnFluCheck.setText("Update Info");
                btnFluCheck.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E8DFD8")));
                btnFluCheck.setTextColor(colorTheme);
            } else {
                tvFluNotCompleted.setVisibility(android.view.View.VISIBLE);
                layoutFluCompleted.setVisibility(android.view.View.GONE);

                ivFluStatus.setImageResource(R.drawable.ic_clear);
                ivFluStatus.setImageTintList(android.content.res.ColorStateList.valueOf(colorTheme));

                btnFluCheck.setText("Start Now");
                btnFluCheck.setBackgroundTintList(android.content.res.ColorStateList.valueOf(colorTheme));
                btnFluCheck.setTextColor(Color.WHITE);
            }
        }
    }

    private void fetchYearlyAttendance() {
        if (studentId == null) return;

        String currentYear = new SimpleDateFormat("yyyy", Locale.getDefault()).format(new Date());
        String accessToken = prefs.getString("access_token", "");

        String url = SUPABASE_URL + "/rest/v1/attendance?student_id=eq." + studentId +
                "&status=in.(Present,Late)&date=gte." + currentYear + "-01-01&select=id";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + (accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken))
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {}

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        int daysPresent = jsonArray.length();

                        runOnUiThread(() -> tvHCDaysPresent.setText(daysPresent + " days"));
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void fetchTodayStatus() {
        if (studentId == null) return;

        // Trigger the loading spinner if this is part of the initial page load chain
        showLoadingSpinner(true);

        String todayDate = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String accessToken = prefs.getString("access_token", "");

        String url = SUPABASE_URL + "/rest/v1/attendance?student_id=eq." + studentId + "&date=eq." + todayDate + "&select=status";

        Request request = new Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + (accessToken.isEmpty() ? SUPABASE_ANON_KEY : accessToken))
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    showLoadingSpinner(false);
                    hideSwipeRefreshRing();
                    cvStatusPill.setVisibility(android.view.View.GONE);
                    Toast.makeText(HealthCheckActivity.this, "Network error. Please check your connection and refresh again.", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (ResponseBody responseBody = response.body()) {
                    if (response.isSuccessful() && responseBody != null) {
                        JSONArray jsonArray = new JSONArray(responseBody.string());

                        runOnUiThread(() -> {
                            showLoadingSpinner(false);
                            hideSwipeRefreshRing();

                            if (jsonArray.length() > 0) {
                                JSONObject firstRecord = jsonArray.optJSONObject(0);
                                String finalStatus = firstRecord != null ? firstRecord.optString("status", "None") : "None";

                                cvStatusPill.setVisibility(android.view.View.VISIBLE);

                                if (finalStatus.equalsIgnoreCase("Present")) {
                                    cvStatusPill.setCardBackgroundColor(android.graphics.Color.parseColor("#E8F5E9"));
                                    tvTodayStatus.setTextColor(android.graphics.Color.parseColor("#2E7D32"));
                                    tvTodayStatus.setText("✅ Present");
                                } else if (finalStatus.equalsIgnoreCase("Absent")) {
                                    cvStatusPill.setCardBackgroundColor(android.graphics.Color.parseColor("#FFEBEE"));
                                    tvTodayStatus.setTextColor(android.graphics.Color.parseColor("#C62828"));
                                    tvTodayStatus.setText("❌ Absent");
                                } else {
                                    cvStatusPill.setVisibility(android.view.View.GONE);
                                }
                            } else {
                                cvStatusPill.setVisibility(android.view.View.VISIBLE);
                                cvStatusPill.setCardBackgroundColor(android.graphics.Color.parseColor("#F1F5F9"));
                                tvTodayStatus.setTextColor(android.graphics.Color.parseColor("#64748B"));
                                tvTodayStatus.setText("⚪ Unmarked");
                            }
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

    // CAMERA LOGIC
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

                    // Explicitly grant the external Camera app permission to write to this secure file!
                    takePictureIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    takePictureIntent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

                    takeSkinPictureLauncher.launch(takePictureIntent);

                } catch (IllegalArgumentException e) {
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

    // GALLERY HELPER FUNCTION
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

            return tempFile.getAbsolutePath();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    // function to copy text
    private void copyToClipboard(String text) {
        if (text == null || text.isEmpty() || text.equals("N/A")) return;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("CareBuddy Contact", text);
        clipboard.setPrimaryClip(clip);
        Toast.makeText(this, "Copied to clipboard!", Toast.LENGTH_SHORT).show();
    }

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
            public void onFailure(Call call, IOException e) { }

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

                            String p1Name = studentData.optString("parent1_name", "N/A");
                            String p1Phone = studentData.optString("parent1_phone", "N/A");
                            String rawP1Email = studentData.optString("parent1_email", "N/A");
                            String p1Email = (rawP1Email.isEmpty() || rawP1Email.equalsIgnoreCase("null")) ? "N/A" : rawP1Email;

                            String p2Name = studentData.optString("parent2_name", "N/A");
                            String p2Phone = studentData.optString("parent2_phone", "N/A");
                            String rawP2Email = studentData.optString("parent2_email", "N/A");
                            String p2Email = (rawP2Email.isEmpty() || rawP2Email.equalsIgnoreCase("null")) ? "N/A" : rawP2Email;

                            String fetchedClassId = studentData.optString("class_id", "");

                            runOnUiThread(() -> {
                                tvHCName.setText(fullName);
                                tvHCMyKid.setText("MyKid: " + myKid);
                                tvHCHealthIssue.setText("⚠ Allergies: " + healthIssue);

                                // Populate Parent 1
                                tvP1Name.setText(p1Name);
                                tvP1Phone.setText(p1Phone);
                                tvP1Email.setText(p1Email);

                                ivCopyP1Phone.setOnClickListener(v -> copyToClipboard(p1Phone));
                                ivCopyP1Email.setOnClickListener(v -> copyToClipboard(p1Email));

                                globalParent1Phone = p1Phone; // <-- Capture this for our WhatsApp intent layer

                                // Populate Parent 2 if it exists
                                if (!p2Name.isEmpty() && !p2Name.equals("null")) {
                                    layoutParent2.setVisibility(android.view.View.VISIBLE);
                                    tvP2Name.setText(p2Name);
                                    tvP2Phone.setText(p2Phone);
                                    tvP2Email.setText(p2Email);

                                    ivCopyP2Phone.setOnClickListener(v -> copyToClipboard(p2Phone));
                                    ivCopyP2Email.setOnClickListener(v -> copyToClipboard(p2Email));
                                } else {
                                    layoutParent2.setVisibility(android.view.View.GONE);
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

                            if (!fetchedClassId.isEmpty() && !fetchedClassId.equals("null")) {
                                fetchClassName(fetchedClassId);
                            }
                        }
                    } catch (Exception e) {
                        Log.e("CAREBUDDY_HC", "JSON Parse Error", e);
                    }
                }
            }
        });
    }
}