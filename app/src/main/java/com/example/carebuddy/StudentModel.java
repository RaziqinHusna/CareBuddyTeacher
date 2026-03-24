package com.example.carebuddy;

public class StudentModel {
    private String id;
    private String fullName; // Changed from name
    private String imageUrl;

    public StudentModel(String id, String fullName, String imageUrl) {
        this.id = id;
        this.fullName = fullName;
        this.imageUrl = imageUrl;
    }

    public String getId() { return id; }
    public String getFullName() { return fullName; } // Updated getter
    public String getImageUrl() { return imageUrl; }
}