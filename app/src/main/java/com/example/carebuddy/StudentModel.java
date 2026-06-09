package com.example.carebuddy;

public class StudentModel {
    private final String id;
    private final String fullName;
    private final String imageUrl;
    private boolean isPresentToday = false;
    private boolean hasScalp = false;
    private boolean hasSkin = false;
    private boolean hasFlu = false;

    public StudentModel(String id, String fullName, String imageUrl) {
        this.id = id;
        this.fullName = fullName;
        this.imageUrl = imageUrl;
    }

    public String getId() { return id; }
    public String getFullName() { return fullName; }
    public String getImageUrl() { return imageUrl; }

    public boolean isPresentToday() { return isPresentToday; }
    public void setPresentToday(boolean presentToday) { isPresentToday = presentToday; }

    public boolean hasScalp() { return hasScalp; }
    public void setHasScalp(boolean hasScalp) { this.hasScalp = hasScalp; }

    public boolean hasSkin() { return hasSkin; }
    public void setHasSkin(boolean hasSkin) { this.hasSkin = hasSkin; }

    public boolean hasFlu() { return hasFlu; }
    public void setHasFlu(boolean hasFlu) { this.hasFlu = hasFlu; }
}