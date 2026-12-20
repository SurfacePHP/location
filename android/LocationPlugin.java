package dev.surfacephp.plugins.location;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.provider.Settings;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import dev.surfacephp.app.SurfacePlugin;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

public final class LocationPlugin implements SurfacePlugin {
    private static final int ENABLE = 0x6e22;
    private Consumer<JSONObject> enabling;
    private LocationManager requested;

    @Override public void onActivityResult(int code, int result, Intent data) {
        if (code != ENABLE || enabling == null) return;
        Consumer<JSONObject> done = enabling;
        LocationManager manager = requested;
        enabling = null;
        requested = null;
        done.accept(enabled(manager.isLocationEnabled()));
    }

    private static final int PERMISSION_REQUEST = 4202;
    private static final long TIMEOUT_MS = 30_000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Consumer<JSONObject> pending;
    private Activity owner;
    private CancellationSignal cancellation;
    private boolean resumed;
    private boolean authorized;
    private final Runnable timeout = () -> finish(error("Location request timed out"));
    private final Application.ActivityLifecycleCallbacks lifecycle = new Application.ActivityLifecycleCallbacks() {
        @Override public void onActivityCreated(Activity activity, Bundle state) {}
        @Override public void onActivityStarted(Activity activity) {}
        @Override public void onActivityResumed(Activity activity) {
            if (activity == owner) {
                resumed = true;
                if (authorized && cancellation == null) locate(activity);
            }
        }
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
        @Override public void onActivityPaused(Activity activity) {
            if (activity == owner) {
                resumed = false;
                if (cancellation != null) finish(declined());
            }
        }
        @Override public void onActivityStopped(Activity activity) {
            if (activity == owner) finish(declined());
        }
        @Override public void onActivityDestroyed(Activity activity) {
            if (activity == owner) finish(declined());
        }
    };

    @Override
    public void call(Activity activity, String operation, JSONObject payload, Consumer<JSONObject> complete) {
        if ("requestEnable".equals(operation)) {
            if (enabling != null || pending != null) {
                complete.accept(error("Location request pending"));
                return;
            }
            LocationManager manager = activity.getSystemService(LocationManager.class);
            if (manager.isLocationEnabled()) {
                complete.accept(enabled(true));
                return;
            }
            try {
                activity.startActivityForResult(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), ENABLE);
                requested = manager;
                enabling = complete;
            } catch (RuntimeException unavailable) {
                complete.accept(error("Location settings unavailable"));
            }
            return;
        }
        if (!operation.equals("current")) {
            complete.accept(error("Unknown location operation"));
            return;
        }
        if (pending != null || !activity.hasWindowFocus()) {
            complete.accept(error("Location requires an active foreground Activity"));
            return;
        }
        owner = activity;
        pending = complete;
        resumed = true;
        activity.registerActivityLifecycleCallbacks(lifecycle);
        authorize(activity);
    }

    private boolean permitted(Activity activity) {
        return activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            || activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void authorize(Activity activity) {
        try {
            if (permitted(activity)) {
                beginLocation(activity);
            } else {
                activity.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION
                }, PERMISSION_REQUEST);
            }
        } catch (RuntimeException failure) {
            finish(error("Location permission request failed"));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode != PERMISSION_REQUEST || pending == null) return;
        Activity activity = owner;
        if (grantResults.length == 0 || !permitted(activity)) {
            finish(declined());
            return;
        }
        beginLocation(activity);
    }

    private void beginLocation(Activity activity) {
        authorized = true;
        handler.postDelayed(timeout, TIMEOUT_MS);
        if (resumed) locate(activity);
    }

    private void locate(Activity activity) {
        try {
            LocationManager manager = activity.getSystemService(LocationManager.class);
            if (!manager.isLocationEnabled()) {
                finish(error("Location services are disabled"));
                return;
            }
            String provider;
            if (manager.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                provider = LocationManager.FUSED_PROVIDER;
            } else if (activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                provider = LocationManager.GPS_PROVIDER;
            } else if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                provider = LocationManager.NETWORK_PROVIDER;
            } else {
                finish(error("No suitable location provider is enabled"));
                return;
            }
            CancellationSignal request = new CancellationSignal();
            cancellation = request;
            manager.getCurrentLocation(provider, request, activity.getMainExecutor(), location -> {
                if (cancellation == request) receive(location);
            });
        } catch (RuntimeException failure) {
            finish(error("Could not request location"));
        }
    }

    private void receive(Location location) {
        if (location == null) {
            finish(error("Current location is unavailable"));
            return;
        }
        try {
            JSONObject value = new JSONObject()
                .put("latitude", location.getLatitude())
                .put("longitude", location.getLongitude())
                .put("accuracy", location.hasAccuracy() ? location.getAccuracy() : JSONObject.NULL)
                .put("timestamp", location.getTime());
            finish(new JSONObject().put("ok", true).put("value", value));
        } catch (JSONException failure) {
            finish(error("Invalid location received"));
        }
    }

    private void finish(JSONObject result) {
        if (pending == null) return;
        Consumer<JSONObject> complete = pending;
        pending = null;
        resumed = false;
        authorized = false;
        handler.removeCallbacks(timeout);
        if (cancellation != null) {
            CancellationSignal request = cancellation;
            cancellation = null;
            request.cancel();
        }
        owner.unregisterActivityLifecycleCallbacks(lifecycle);
        owner = null;
        complete.accept(result);
    }

    private static JSONObject error(String message) {
        try {
            return new JSONObject().put("ok", false).put("error", message);
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static JSONObject declined() {
        return enabled(false);
    }

    private static JSONObject enabled(boolean value) {
        try {
            return new JSONObject().put("ok", true).put("value", value);
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
