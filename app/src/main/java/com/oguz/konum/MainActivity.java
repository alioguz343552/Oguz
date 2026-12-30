package com.oguz.konum;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.osmdroid.api.IGeoPoint;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private MapView map;
    private EditText query;
    private TextView status;
    private Button start;
    private Button stop;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // OpenStreetMap's tile policy asks each app to identify itself.
        Configuration.getInstance().setUserAgentValue(getPackageName());
        Configuration.getInstance().setOsmdroidBasePath(new File(getCacheDir(), "osmdroid"));
        Configuration.getInstance().setOsmdroidTileCache(new File(getCacheDir(), "osmdroid/tiles"));
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("konum", MODE_PRIVATE);
        map = findViewById(R.id.map);
        query = findViewById(R.id.query);
        status = findViewById(R.id.status);
        start = findViewById(R.id.start);
        stop = findViewById(R.id.stop);

        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.setMinZoomLevel(3.0);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.ALWAYS);
        map.getController().setZoom((double) prefs.getFloat("zoom", 12f));
        map.getController().setCenter(new GeoPoint(
                prefs.getFloat("lat", 41.0082f), prefs.getFloat("lon", 28.9784f)));

        findViewById(R.id.search).setOnClickListener(v -> search());
        query.setOnEditorActionListener((v, action, event) -> {
            search();
            return true;
        });
        findViewById(R.id.save).setOnClickListener(v -> askFavoriteName());
        findViewById(R.id.favorites).setOnClickListener(v -> showFavorites());
        start.setOnClickListener(v -> startMock());
        stop.setOnClickListener(v -> MockService.stop(this));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        map.onResume();
        MockService.listener = this::showStatus;
        showStatus();
    }

    @Override
    protected void onPause() {
        MockService.listener = null;
        IGeoPoint center = map.getMapCenter();
        prefs.edit()
                .putFloat("lat", (float) center.getLatitude())
                .putFloat("lon", (float) center.getLongitude())
                .putFloat("zoom", (float) map.getZoomLevelDouble())
                .apply();
        map.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        background.shutdownNow();
        super.onDestroy();
    }

    private void showStatus() {
        String point = MockService.activePoint;
        status.setText(point == null
                ? getString(R.string.status_off) : getString(R.string.status_on, point));
        start.setText(point == null ? R.string.start : R.string.move);
        stop.setEnabled(point != null);
    }

    private void startMock() {
        // Registering the providers is the reliable test of whether the setting is made.
        if (MockService.activePoint == null) {
            MockProviders probe = new MockProviders(this);
            try {
                probe.enable();
            } catch (SecurityException notSelected) {
                showSetup();
                return;
            } finally {
                probe.disable();
            }
        }
        IGeoPoint center = map.getMapCenter();
        MockService.start(this, center.getLatitude(), center.getLongitude());
    }

    private void showSetup() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.setup_title)
                .setMessage(R.string.setup_text)
                .setPositiveButton(R.string.open_settings, (d, w) -> {
                    boolean developer = Settings.Global.getInt(getContentResolver(),
                            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0;
                    try {
                        startActivity(new Intent(developer
                                ? Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
                                : Settings.ACTION_DEVICE_INFO_SETTINGS));
                    } catch (ActivityNotFoundException e) {
                        startActivity(new Intent(Settings.ACTION_SETTINGS));
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @SuppressWarnings("deprecation")
    private void search() {
        String text = query.getText().toString().trim();
        if (text.isEmpty()) return;
        getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(query.getWindowToken(), 0);
        Context app = getApplicationContext();
        background.execute(() -> {
            List<Address> found = null;
            try {
                found = new Geocoder(app, new Locale("tr", "TR")).getFromLocationName(text, 5);
            } catch (IOException | IllegalArgumentException ignored) {
                // Reported below as a failed search.
            }
            List<Address> results = found;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) showResults(results);
            });
        });
    }

    private void showResults(List<Address> results) {
        if (results == null || results.isEmpty()) {
            toast(results == null ? R.string.search_failed : R.string.not_found);
            return;
        }
        if (results.size() == 1) {
            goTo(results.get(0).getLatitude(), results.get(0).getLongitude());
            return;
        }
        String[] names = new String[results.size()];
        for (int i = 0; i < names.length; i++) {
            Address a = results.get(i);
            String line = a.getAddressLine(0);
            names[i] = line != null ? line : MockService.format(a.getLatitude(), a.getLongitude());
        }
        new AlertDialog.Builder(this)
                .setItems(names, (d, i) ->
                        goTo(results.get(i).getLatitude(), results.get(i).getLongitude()))
                .show();
    }

    private void goTo(double latitude, double longitude) {
        map.getController().setZoom(17.0);
        map.getController().setCenter(new GeoPoint(latitude, longitude));
    }

    private JSONArray loadFavorites() {
        try {
            return new JSONArray(prefs.getString("favorites", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private void askFavoriteName() {
        IGeoPoint center = map.getMapCenter();
        EditText name = new EditText(this);
        name.setHint(R.string.favorite_name);
        name.setSingleLine();
        new AlertDialog.Builder(this)
                .setTitle(R.string.save)
                .setView(name)
                .setPositiveButton(R.string.save_short, (d, w) -> {
                    String label = name.getText().toString().trim();
                    if (label.isEmpty()) {
                        label = MockService.format(center.getLatitude(), center.getLongitude());
                    }
                    try {
                        JSONArray all = loadFavorites();
                        all.put(new JSONObject()
                                .put("name", label)
                                .put("lat", center.getLatitude())
                                .put("lon", center.getLongitude()));
                        prefs.edit().putString("favorites", all.toString()).apply();
                    } catch (JSONException impossible) {
                        throw new IllegalStateException(impossible);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private String[] names(JSONArray favorites) {
        String[] names = new String[favorites.length()];
        for (int i = 0; i < names.length; i++) {
            names[i] = favorites.optJSONObject(i).optString("name");
        }
        return names;
    }

    private void showFavorites() {
        JSONArray all = loadFavorites();
        if (all.length() == 0) {
            toast(R.string.no_favorites);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.favorites)
                .setItems(names(all), (d, i) -> {
                    JSONObject f = all.optJSONObject(i);
                    goTo(f.optDouble("lat"), f.optDouble("lon"));
                })
                .setNeutralButton(R.string.delete, (d, w) -> showDelete(all))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showDelete(JSONArray all) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_which)
                .setItems(names(all), (d, i) -> {
                    all.remove(i);
                    prefs.edit().putString("favorites", all.toString()).apply();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void toast(int message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
