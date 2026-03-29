package com.example.carebuddy;

import java.util.Date;

public class HealthReceiptModel {
    private String type;
    private String result;
    private int confidence;
    private String imageUrl;
    private String displayDate;
    private Date rawDate;

    public HealthReceiptModel(String type, String result, int confidence, String imageUrl, String displayDate, Date rawDate) {
        this.type = type;
        this.result = result;
        this.confidence = confidence;
        this.imageUrl = imageUrl;
        this.displayDate = displayDate;
        this.rawDate = rawDate;
    }

    public String getType() { return type; }
    public String getResult() { return result; }
    public int getConfidence() { return confidence; }
    public String getImageUrl() { return imageUrl; }
    public String getDisplayDate() { return displayDate; }
    public Date getRawDate() { return rawDate; }
}