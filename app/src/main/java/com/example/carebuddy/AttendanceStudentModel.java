package com.example.carebuddy;

public class AttendanceStudentModel {
    private String id;
    private String fullName;
    private String imageUrl;

    // THE FIX: Change default from "Present" to "None"
    private String status = "None";
    private String remarks = "";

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
}