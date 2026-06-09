package com.example.carebuddy;

import android.net.Uri;

public class AttendanceStudentModel {
    private final String id;
    private final String fullName;
    private final String imageUrl;
    private String status = "None";
    private String remarks = "";
    private Uri mcFileUri = null;

    public AttendanceStudentModel(String id, String fullName, String imageUrl) {
        this.id = id;
        this.fullName = fullName;
        this.imageUrl = imageUrl;
    }

    public String getId() { return id; }
    public String getFullName() { return fullName; }
    public String getImageUrl() { return imageUrl; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public Uri getMcFileUri() { return mcFileUri; }
    public void setMcFileUri(Uri mcFileUri) { this.mcFileUri = mcFileUri; }
}