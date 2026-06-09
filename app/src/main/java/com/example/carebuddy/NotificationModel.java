package com.example.carebuddy;

import java.util.Date;

public class NotificationModel {
    private final String id;
    private final String title;
    private final String message;
    private final String priority;
    private final String type;
    private final Date timestamp;
    private final String studentId;
    private final String className;
    private final String dbType;
    private boolean isRead;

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