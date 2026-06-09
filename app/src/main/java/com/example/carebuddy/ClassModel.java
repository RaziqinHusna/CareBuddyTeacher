package com.example.carebuddy;

public class ClassModel {
    private final String id;
    private final String name;
    private final String description;
    private final String imageUrl;
    private int studentCount;
    private int progressPercentage;
    private int pendingStudents;

    public ClassModel(String id, String name, String description, String imageUrl, int studentCount, int progressPercentage, int pendingStudents) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.imageUrl = imageUrl;
        this.studentCount = studentCount;
        this.progressPercentage = progressPercentage;
        this.pendingStudents = pendingStudents;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getImageUrl() { return imageUrl; }

    public int getStudentCount() { return studentCount; }
    public void setStudentCount(int studentCount) { this.studentCount = studentCount; }

    public int getProgressPercentage() { return progressPercentage; }
    public void setProgressPercentage(int progressPercentage) { this.progressPercentage = progressPercentage; }

    public int getPendingStudents() { return pendingStudents; }
    public void setPendingStudents(int pendingStudents) { this.pendingStudents = pendingStudents; }
}