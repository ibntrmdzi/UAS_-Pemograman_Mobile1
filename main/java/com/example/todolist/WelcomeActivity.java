package com.example.todolist; // sesuaikan package

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.View;
import android.view.animation.AlphaAnimation;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WelcomeActivity extends AppCompatActivity {
    private static final String TAG = "WelcomeActivity";
    private static final int LOCATION_PERMISSION_CODE = 1001;
    private static final int SPLASH_DELAY_MS = 2200;

    private ImageView ivFlag;
    private TextView tvWelcome;
    private View phoneContainer;

    private FusedLocationProviderClient fusedClient;
    private LocationCallback locationCallback;
    private ExecutorService executor;

    private String currentCountryIso = "";
    private boolean finishScheduled = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_welcome);
        } catch (Exception e) {
            Log.e(TAG, "setContentView failed: " + e.getMessage(), e);
            // bail out gracefully if layout not found
            finish();
            return;
        }

        // safe view binding (guard against missing ids)
        ivFlag = safeFindViewById(R.id.iv_flag, ImageView.class);
        tvWelcome = safeFindViewById(R.id.tv_welcome_title, TextView.class);
        phoneContainer = findViewById(R.id.phone_container); // can be null

        // init executor
        executor = Executors.newSingleThreadExecutor();

        // check Google Play Services availability (FusedLocation requires it)
        int gms = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this);
        if (gms != ConnectionResult.SUCCESS) {
            Log.w(TAG, "Google Play Services not available: " + gms);
            // we will fallback to locale
            applyFallbackLocaleAndShow();
            return;
        }

        // init fused client (guard in try)
        try {
            fusedClient = LocationServices.getFusedLocationProviderClient(this);
        } catch (Exception e) {
            Log.e(TAG, "Failed to get FusedLocationProviderClient: " + e.getMessage(), e);
            fusedClient = null;
        }

        // hide UI until resolved
        if (ivFlag != null) ivFlag.setVisibility(View.INVISIBLE);
        if (tvWelcome != null) tvWelcome.setVisibility(View.INVISIBLE);

        // permission check and request
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdatesSafely();
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    LOCATION_PERMISSION_CODE);
        }
    }

    // generic safe findViewById with casting
    @SuppressWarnings("unchecked")
    private <T> T safeFindViewById(int id, Class<T> cls) {
        try {
            View v = findViewById(id);
            if (v == null) return null;
            return (T) v;
        } catch (ClassCastException ex) {
            Log.w(TAG, "View cast failed for id=" + id + ": " + ex.getMessage());
            return null;
        }
    }

    private void startLocationUpdatesSafely() {
        if (fusedClient == null) {
            Log.w(TAG, "fusedClient is null — cannot request location updates");
            applyFallbackLocaleAndShow();
            return;
        }

        // build request
        LocationRequest req;
        try {
            req = LocationRequest.create()
                    .setInterval(5000)
                    .setFastestInterval(2000)
                    .setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);
        } catch (NoSuchMethodError | Exception e) {
            // some older Play Services versions may not support builder methods exactly; fallback conservative
            req = LocationRequest.create();
            req.setInterval(5000);
            req.setFastestInterval(2000);
            req.setPriority(LocationRequest.PRIORITY_BALANCED_POWER_ACCURACY);
        }

        // callback
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                try {
                    Location loc = locationResult.getLastLocation();
                    if (loc != null) {
                        handleNewLocation(loc);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "onLocationResult error: " + e.getMessage(), e);
                }
            }
        };

        // request updates, wrapped in try/catch for safety
        try {
            fusedClient.requestLocationUpdates(req, locationCallback, getMainLooper());
            fusedClient.getLastLocation().addOnSuccessListener(loc -> {
                if (loc != null) handleNewLocation(loc);
            }).addOnFailureListener(e -> {
                Log.w(TAG, "getLastLocation failed: " + e.getMessage(), e);
            });
        } catch (SecurityException se) {
            Log.e(TAG, "Missing location permission: " + se.getMessage());
            applyFallbackLocaleAndShow();
        } catch (Exception e) {
            Log.e(TAG, "Exception requesting location updates: " + e.getMessage(), e);
            applyFallbackLocaleAndShow();
        }
    }

    private void handleNewLocation(Location loc) {
        if (loc == null) return;
        final double lat = loc.getLatitude();
        final double lon = loc.getLongitude();

        // geocoding off main thread
        executor.submit(() -> {
            String countryIso = null;
            try {
                Geocoder geocoder = new Geocoder(WelcomeActivity.this, Locale.getDefault());
                List<Address> addrs = geocoder.getFromLocation(lat, lon, 1);
                if (addrs != null && !addrs.isEmpty()) {
                    Address a = addrs.get(0);
                    countryIso = a.getCountryCode();
                    Log.d(TAG, "Geocoder country: " + countryIso);
                } else {
                    Log.w(TAG, "Geocoder returned empty list");
                }
            } catch (IOException io) {
                Log.e(TAG, "Geocoder IOException: " + io.getMessage(), io);
            } catch (Exception ex) {
                Log.e(TAG, "Geocoder other exception: " + ex.getMessage(), ex);
            }

            if (countryIso == null || countryIso.isEmpty()) {
                countryIso = Locale.getDefault().getCountry();
                Log.d(TAG, "Fallback to locale: " + countryIso);
            }
            final String resolved = countryIso != null ? countryIso.toUpperCase(Locale.US) : "";

            runOnUiThread(() -> {
                try {
                    if (!resolved.equalsIgnoreCase(currentCountryIso)) {
                        currentCountryIso = resolved;
                        showWelcomeForCountry(resolved);
                    }
                    if (!finishScheduled) {
                        finishScheduled = true;
                        scheduleFinish();
                    }
                } catch (Exception e) {
                    Log.e(TAG, "UI update failed: " + e.getMessage(), e);
                }
            });
        });
    }

    private void showWelcomeForCountry(String countryCode) {
        if (tvWelcome == null || ivFlag == null) {
            Log.w(TAG, "tvWelcome or ivFlag is null — cannot update UI");
            return;
        }

        String welcomeText;
        String drawableName;

        switch (countryCode) {
            case "ID":
                setAppLocale("id");
                welcomeText = "Selamat Datang!";
                drawableName = "ic_flag";
                break;
            case "US":
                setAppLocale("en");
                welcomeText = "Welcome!";
                drawableName = "ic_flag_us";
                break;
            case "JP":
                setAppLocale("ja");
                welcomeText = "ようこそ!";
                drawableName = "ic_flag_jp";
                break;
            case "KR":
                setAppLocale("ko");
                welcomeText = "환영합니다!";
                drawableName = "ic_flag_kr";
                break;
            case "CN":
                setAppLocale("zh");
                welcomeText = "欢迎光临!";
                drawableName = "ic_flag_cn";
                break;
            case "TH":
                setAppLocale("th");
                welcomeText = "ยินดีต้อนรับ!";
                drawableName = "ic_flag_th";
                break;
            default:
                setAppLocale("id");
                welcomeText = "Selamat Datang!";
                drawableName = "ic_flag";
                break;
        }

        int res = getDrawableByName(drawableName);
        if (res != 0) {
            try {
                ivFlag.setImageResource(res);
            } catch (Exception e) {
                Log.w(TAG, "setImageResource failed: " + e.getMessage(), e);
            }
        } else {
            int fallback = getDrawableByName("ic_flag");
            if (fallback != 0) ivFlag.setImageResource(fallback);
        }

        // show text & flag with fade-in
        tvWelcome.setText(welcomeText);
        fadeInView(tvWelcome, 350);
        fadeInView(ivFlag, 350);
    }

    private int getDrawableByName(String name) {
        try {
            if (name == null || name.trim().isEmpty()) return 0;
            return getResources().getIdentifier(name, "drawable", getPackageName());
        } catch (Exception e) {
            Log.w(TAG, "getDrawableByName failed for " + name + ": " + e.getMessage());
            return 0;
        }
    }

    private void setAppLocale(String lang) {
        try {
            Locale locale = new Locale(lang);
            Locale.setDefault(locale);
            android.content.res.Configuration config = new android.content.res.Configuration();
            config.setLocale(locale);
            getResources().updateConfiguration(config, getResources().getDisplayMetrics());
        } catch (Exception e) {
            Log.w(TAG, "setAppLocale failed: " + e.getMessage());
        }
    }

    private void fadeInView(View v, long durationMs) {
        if (v == null) return;
        try {
            v.setVisibility(View.VISIBLE);
            AlphaAnimation anim = new AlphaAnimation(0f, 1f);
            anim.setDuration(durationMs);
            anim.setFillAfter(true);
            v.startAnimation(anim);
        } catch (Exception e) {
            Log.w(TAG, "fadeInView failed: " + e.getMessage());
        }
    }

    private void applyFallbackLocaleAndShow() {
        String country = Locale.getDefault().getCountry();
        if (country == null) country = "";
        showWelcomeForCountry(country.toUpperCase(Locale.US));
        if (!finishScheduled) {
            finishScheduled = true;
            scheduleFinish();
        }
    }

    private void scheduleFinish() {
        new Handler().postDelayed(() -> {
            try {
                Intent i = new Intent(WelcomeActivity.this, MainActivity.class);
                startActivity(i);
                finish();
            } catch (Exception e) {
                Log.e(TAG, "Failed to start MainActivity: " + e.getMessage(), e);
            }
        }, SPLASH_DELAY_MS);
    }

    // permission result
    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        try {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults);
            if (requestCode == LOCATION_PERMISSION_CODE) {
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    startLocationUpdatesSafely();
                } else {
                    Toast.makeText(this, "Location permission denied. Using locale fallback.", Toast.LENGTH_SHORT).show();
                    applyFallbackLocaleAndShow();
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "onRequestPermissionsResult error: " + e.getMessage(), e);
            applyFallbackLocaleAndShow();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            if (fusedClient != null && locationCallback != null) {
                fusedClient.removeLocationUpdates(locationCallback);
            }
        } catch (Exception e) {
            Log.w(TAG, "onPause removeLocationUpdates error: " + e.getMessage());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (executor != null) executor.shutdownNow();
        } catch (Exception e) {
            Log.w(TAG, "onDestroy executor shutdown: " + e.getMessage());
        }
    }
}
