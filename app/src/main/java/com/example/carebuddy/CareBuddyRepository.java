package com.example.carebuddy;

import android.util.Log;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

public class CareBuddyRepository {
    private final OkHttpClient client;

    public CareBuddyRepository() {
        this.client = SupabaseClientProvider.getInstance();
    }

    public void fetchClasses(String teacherId, String token, Callback callback) {
        String endpoint = "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=*";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void fetchStudents(String classIds, String token, Callback callback) {
        String endpoint = "/rest/v1/student?class_id=in.(" + classIds + ")&select=id,class_id";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void fetchDetailedStudentsByClass(String classId, String token, Callback callback) {
        String endpoint = "/rest/v1/student?class_id=eq." + classId + "&select=*";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void fetchHealthRecords(String studentIds, String startDate, String token, Callback callback) {
        String endpoint = "/rest/v1/health_records?student_id=in.(" + studentIds + ")&created_at=gte." + startDate + "&select=type,result,student_id,created_at";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void fetchAttendanceRecords(String studentIds, String startDate, String token, Callback callback) {
        String endpoint = "/rest/v1/attendance?student_id=in.(" + studentIds + ")&date=gte." + startDate + "&select=status,date";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void fetchAttendanceByClassAndDate(String classId, String date, String token, Callback callback) {
        String endpoint = "/rest/v1/attendance?class_id=eq." + classId + "&date=eq." + date + "&select=student_id";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void fetchWeeklyHealthRecordsByStudents(String studentIds, String startDate, String token, Callback callback) {
        String endpoint = "/rest/v1/health_records?student_id=in.(" + studentIds + ")&created_at=gte." + startDate + "&select=student_id,type";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void fetchAttendanceByClassAndDateAll(String classId, String date, String token, Callback callback) {
        String endpoint = "/rest/v1/attendance?class_id=eq." + classId + "&date=eq." + date + "&select=*";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void upsertAttendanceRecords(RequestBody body, String token, Callback callback) {
        String endpoint = "/rest/v1/attendance?on_conflict=student_id,date";

        Request request = new Request.Builder()
                .url(SupabaseService.SUPABASE_URL + endpoint)
                .post(body)
                .addHeader("apikey", SupabaseService.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .build();

        client.newCall(request).enqueue(callback);
    }

    public void fetchCloudNotifications(String teacherId, String kindergartenId, String token, Callback callback) {
        String endpoint = "/rest/v1/notifications?or=(teacher_id.eq." + teacherId + ",kindergarten_id.eq." + kindergartenId + ")&select=*&order=created_at.desc";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void checkExistingNotification(String teacherId, String title, String message, String token, Callback callback) {
        try {
            String encodedTitle = java.net.URLEncoder.encode(title, "UTF-8");
            String encodedMessage = java.net.URLEncoder.encode(message, "UTF-8");

            String endpoint = "/rest/v1/notifications?teacher_id=eq." + teacherId +
                    "&title=eq." + encodedTitle +
                    "&message=eq." + encodedMessage +
                    "&select=id";

            Request request = SupabaseService.buildGetRequest(endpoint, token);
            client.newCall(request).enqueue(callback);

        } catch (java.io.UnsupportedEncodingException e) {
            Log.e("CAREBUDDY_REPO", "Encoding exception routing notification check", e);
        }
    }

    public void postNotificationToCloud(RequestBody body, String token, Callback callback) {
        String endpoint = "/rest/v1/notifications";
        Request request = SupabaseService.buildPostRequest(endpoint, body, token);
        client.newCall(request).enqueue(callback);
    }

    public void patchNotificationReadState(String queryParams, RequestBody body, String token, Callback callback) {
        String endpoint = "/rest/v1/notifications" + queryParams;
        Request request = new Request.Builder()
                .url(SupabaseService.SUPABASE_URL + endpoint)
                .patch(body)
                .addHeader("apikey", SupabaseService.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .addHeader("Content-Type", "application/json")
                .build();
        client.newCall(request).enqueue(callback);
    }

    public void fetchClassesForScanner(String teacherId, String token, Callback callback) {
        String endpoint = "/rest/v1/class?assigned_teacher=eq." + teacherId + "&select=id,name";
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }

    public void fetchHealthRecordsForScanner(String classIds, String startDate, String token, Callback callback) {
        String endpoint = "/rest/v1/health_records?select=type,result,student!inner(full_name,class_id)&student.class_id=in.(" + classIds + ")&created_at=gte." + startDate;
        Request request = SupabaseService.buildGetRequest(endpoint, token);
        client.newCall(request).enqueue(callback);
    }
}