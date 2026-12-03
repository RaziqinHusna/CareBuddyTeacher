package com.example.carebuddy;

import okhttp3.Request;
import okhttp3.RequestBody;

public class SupabaseService {
    protected static final String SUPABASE_URL = BuildConfig.SUPABASE_URL;
    protected static final String SUPABASE_ANON_KEY = BuildConfig.SUPABASE_ANON_KEY;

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