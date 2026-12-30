package com.oguz.konum;

import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.location.provider.ProviderProperties;
import android.os.Build;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/** Registers Android's official test providers and feeds them the chosen point. */
final class MockProviders {
    private final LocationManager manager;
    private final List<String> active = new ArrayList<>();

    MockProviders(Context context) {
        manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
    }

    /** @throws SecurityException if this app is not the selected mock location app. */
    void enable() {
        add(LocationManager.GPS_PROVIDER);
        add(LocationManager.NETWORK_PROVIDER);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(LocationManager.FUSED_PROVIDER);
        }
    }

    @SuppressWarnings("deprecation")
    private void add(String provider) {
        if (active.contains(provider)) return;
        try {
            manager.addTestProvider(provider, false, false, false, false, true, true, true,
                    ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE);
        } catch (IllegalArgumentException alreadyRegistered) {
            // Older Android versions refuse a second registration left by a killed process.
            manager.removeTestProvider(provider);
            manager.addTestProvider(provider, false, false, false, false, true, true, true,
                    ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE);
        }
        active.add(provider);
        manager.setTestProviderEnabled(provider, true);
    }

    void push(double latitude, double longitude) {
        for (String provider : active) {
            Location location = new Location(provider);
            location.setLatitude(latitude);
            location.setLongitude(longitude);
            location.setAccuracy(5f);
            location.setAltitude(0);
            location.setTime(System.currentTimeMillis());
            location.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            manager.setTestProviderLocation(provider, location);
        }
    }

    void disable() {
        for (String provider : active) {
            try {
                manager.removeTestProvider(provider);
            } catch (IllegalArgumentException | SecurityException ignored) {
                // Already gone, or the user picked another mock location app meanwhile.
            }
        }
        active.clear();
    }
}
