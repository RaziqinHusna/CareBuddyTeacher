package com.example.carebuddy;

import java.util.Date;

public class NotificationModel {
    private String id;       // Supabase UUID
    private String title;
    private String message;
    private String priority;
    private String type;
    private Date timestamp;
    private String studentId;
    private String className;
    private String dbType;
    private boolean isRead;  // Track read status

    public NotificationModel(String id, String title, String message, String priority, String type, Date timestamp, String studentId, String className, String dbType, boolean isRead) {
        this.id = id;
        this.title = title;
        this.message = message;
        this.priority = priority;
        this.type = type;
        this.timestamp = timestamp;
        this.studentId = studentId;
        this.className = className;
        this.dbType = dbType;
        this.isRead = isRead;
    }

    // Getters and Setters
    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getPriority() { return priority; }
    public String getType() { return type; }
    public Date getTimestamp() { return timestamp; }
    public String getStudentId() { return studentId; }
    public String getClassName() { return className; }
    public String getDbType() { return dbType; }
    public boolean isRead() { return isRead; }
    public void setRead(boolean read) { isRead = read; }
}