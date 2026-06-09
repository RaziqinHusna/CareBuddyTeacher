package com.example.carebuddy;

import okhttp3.Request;
import okhttp3.RequestBody;

public class SupabaseService {
    public static final String SUPABASE_URL = "***REMOVED***";
    public static final String SUPABASE_ANON_KEY = "***REMOVED***";

    public static Request buildGetRequest(String endpoint, String token) {
        return new Request.Builder()
                .url(SUPABASE_URL + endpoint)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .build();
    }

    public static Request buildPostRequest(String endpoint, RequestBody body, String token) {
        return new Request.Builder()
                .url(SUPABASE_URL + endpoint)
                .post(body)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .addHeader("Content-Type", "application/json")
                .build();
    }
}