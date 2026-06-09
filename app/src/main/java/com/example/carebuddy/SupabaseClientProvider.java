package com.example.carebuddy;

import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;

public class SupabaseClientProvider {
    private static OkHttpClient instance;

    private SupabaseClientProvider() {}

    public static synchronized OkHttpClient getInstance() {
        if (instance == null) {
            instance = new OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .writeTimeout(10, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .build();
        }
        return instance;
    }
}