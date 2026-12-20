package com.musdamulyaandi.idealday;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import org.json.JSONArray;
import org.json.JSONObject;

/** Jembatan aplikasi web <-> notifikasi & alarm Ideal Day. */
@CapacitorPlugin(
        name = "IdealNotif",
        permissions = {@Permission(strings = {"android.permission.POST_NOTIFICATIONS"}, alias = "notif")}
)
public class IdealNotifPlugin extends Plugin {

    @Override
    public void load() {
        try {
            IdealCore.channels(getContext());
        } catch (Exception ignored) {
        }
        try {
            if (getActivity() != null) stash(getActivity().getIntent());
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        stash(intent);
        ping();
    }

    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        ping();
    }

    /** Notifikasi yang diketuk: dicatat supaya aplikasi membuka peta hari ini. */
    private void stash(Intent i) {
        if (i == null) return;
        String o = i.getStringExtra(IdealCore.EXTRA_OPEN);
        if (o != null) {
            IdealCore.setOpen(getContext(), o);
            i.removeExtra(IdealCore.EXTRA_OPEN);
        }
    }

    private void ping() {
        try {
            getBridge().triggerDocumentJSEvent("idealresume");
        } catch (Exception ignored) {
        }
    }

    private JSObject state() {
        Context c = getContext();
        JSObject r = new JSObject();
        r.put("notif", IdealCore.canPost(c));
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        r.put("exact", am == null || IdealCore.canExact(am));
        boolean fsi = true;
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            fsi = nm == null || nm.canUseFullScreenIntent();
        }
        r.put("fsi", fsi);
        boolean bat = true;
        if (Build.VERSION.SDK_INT >= 23) {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            bat = pm == null || pm.isIgnoringBatteryOptimizations(c.getPackageName());
        }
        r.put("battery", bat);
        r.put("sdk", Build.VERSION.SDK_INT);
        r.put("brand", Build.MANUFACTURER);
        r.put("v", 1);
        return r;
    }

    @PluginMethod
    public void info(PluginCall call) {
        call.resolve(state());
    }

    @PluginMethod
    public void requestNotif(PluginCall call) {
        if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notif") != PermissionState.GRANTED) {
            requestPermissionForAlias("notif", call, "notifCb");
        } else {
            call.resolve(state());
        }
    }

    @PermissionCallback
    private void notifCb(PluginCall call) {
        call.resolve(state());
    }

    /** Jadwal lengkap dari aplikasi: disimpan, rantai alarm dipasang, kartu panel diperbarui tanpa bunyi. */
    @PluginMethod
    public void schedule(PluginCall call) {
        try {
            Context c = getContext();
            JSArray items = call.getArray("items");
            Boolean pin = call.getBoolean("pin", true);
            JSONArray a = items == null ? new JSONArray() : new JSONArray(items.toString());
            IdealCore.save(c, a, pin == null || pin);
            IdealCore.armS(c);
            IdealCore.armA(c);
            JSONObject cur = IdealCore.current(c);
            if (cur != null) IdealCore.postPanel(c, cur, false);
            else IdealCore.cancel(c, IdealCore.ID_PANEL);
            JSObject r = state();
            r.put("n", a.length());
            call.resolve(r);
        } catch (Exception e) {
            call.reject("Jadwal tidak bisa disimpan: " + e.getMessage());
        }
    }

    @PluginMethod
    public void clear(PluginCall call) {
        IdealCore.clear(getContext());
        call.resolve(state());
    }

    @PluginMethod
    public void consume(PluginCall call) {
        try {
            call.resolve(new JSObject(IdealCore.consume(getContext()).toString()));
        } catch (Exception e) {
            call.resolve(new JSObject());
        }
    }

    @PluginMethod
    public void openSettings(PluginCall call) {
        String w = call.getString("w", "app");
        Context c = getContext();
        String pkg = c.getPackageName();
        Uri u = Uri.parse("package:" + pkg);
        Intent i = null;
        if ("notif".equals(w) && Build.VERSION.SDK_INT >= 26) {
            i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg);
        } else if ("exact".equals(w) && Build.VERSION.SDK_INT >= 31) {
            i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, u);
        } else if ("battery".equals(w) && Build.VERSION.SDK_INT >= 23) {
            i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, u);
        } else if ("fsi".equals(w) && Build.VERSION.SDK_INT >= 34) {
            i = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, u);
        }
        if (i == null) i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
        } catch (Exception e) {
            try {
                Intent f = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u);
                f.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(f);
            } catch (Exception ignored) {
            }
        }
        call.resolve();
    }

    @PluginMethod
    public void test(PluginCall call) {
        String k = call.getString("k", "panel");
        Context c = getContext();
        if ("alarm".equals(k)) {
            Integer sec = call.getInt("sec", 10);
            IdealCore.testAlarm(c, sec == null ? 10 : sec);
        } else {
            IdealCore.testPanel(c);
        }
        call.resolve(state());
    }
}
