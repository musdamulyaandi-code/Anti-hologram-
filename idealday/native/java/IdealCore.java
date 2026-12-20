package com.musdamulyaandi.idealday;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Inti notifikasi Ideal Day.
 *
 * Aplikasi web menghitung jadwal (langkah, jeda, jam tidur, alarm) lalu mengirimnya ke sini.
 * Jadwal disimpan di SharedPreferences. Dua rantai alarm berjalan tanpa aplikasi terbuka:
 *  - rantai status: memperbarui satu kartu panel (sekarang, berikutnya, belum ditandai)
 *  - rantai alarm: membunyikan alarm untuk langkah yang dipilih
 * Hanya alarm berikutnya yang dipasang; setiap kali berbunyi, alarm sesudahnya dipasang lagi.
 */
public final class IdealCore {
    static final String PREFS = "idealday_notif";
    static final String K_ITEMS = "items";
    static final String K_SNZ = "snz";
    static final String K_DS = "ds";
    static final String K_DA = "da";
    static final String K_DONE = "done";
    static final String K_ACTS = "acts";
    static final String K_OPEN = "open";
    static final String K_PIN = "pin";
    static final String K_RING = "ring";

    static final String CH_STEP = "idd_langkah";
    static final String CH_PANEL = "idd_panel";
    static final String CH_ALARM = "idd_alarm";

    static final int ID_PANEL = 7101;
    static final int ID_PRE = 7102;
    static final int ID_ALARM = 7103;
    static final int ID_TEST = 7104;

    static final int RC_S = 7201;
    static final int RC_A = 7202;
    static final int RC_SHOW = 7203;
    static final int RC_OPEN = 7301;
    static final int RC_DONE = 7310;
    static final int RC_FULL = 7320;
    static final int RC_OFF = 7321;
    static final int RC_SNOOZE = 7322;

    static final String PKG = "com.musdamulyaandi.idealday";
    static final String ACT_FIRE_S = PKG + ".FIRE_S";
    static final String ACT_FIRE_A = PKG + ".FIRE_A";
    static final String ACT_DONE = PKG + ".DONE";
    static final String ACT_OFF = PKG + ".ALARM_OFF";
    static final String ACT_SNOOZE = PKG + ".ALARM_SNOOZE";
    static final String ACT_OPEN = PKG + ".OPEN";
    static final String EXTRA_OPEN = "idealday_open";

    static final long MIN = 60000L;
    static final int COLOR = 0xFFFF7A5C;
    static final int SNOOZE_MIN = 5;

    private IdealCore() {
    }

    // ------------------------------------------------------------------ penyimpanan

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static JSONArray arr(Context c, String k) {
        try {
            return new JSONArray(prefs(c).getString(k, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static JSONObject obj(Context c, String k) {
        try {
            return new JSONObject(prefs(c).getString(k, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static String hm(long ms) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d.%02d", k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE));
    }

    static String ymd(long ms) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(ms);
        return String.format(Locale.US, "%04d-%02d-%02d", k.get(Calendar.YEAR), k.get(Calendar.MONTH) + 1, k.get(Calendar.DAY_OF_MONTH));
    }

    static int piFlags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
        return f;
    }

    /** Jadwal baru dari aplikasi. Item yang waktunya sudah lewat tidak dibunyikan ulang. */
    static synchronized void save(Context c, JSONArray items, boolean pin) {
        long now = System.currentTimeMillis();
        SharedPreferences p = prefs(c);
        long ds = Math.max(p.getLong(K_DS, 0), now - 5000L);
        long da = Math.max(p.getLong(K_DA, 0), now - MIN);
        JSONObject done = obj(c, K_DONE);
        String cut = ymd(now - 4L * 24 * 60 * MIN);
        JSONObject keep = new JSONObject();
        Iterator<String> it = done.keys();
        while (it.hasNext()) {
            String d = it.next();
            if (d.compareTo(cut) >= 0) {
                try {
                    keep.put(d, done.opt(d));
                } catch (Exception ignored) {
                }
            }
        }
        p.edit()
                .putString(K_ITEMS, items.toString())
                .putLong(K_DS, ds)
                .putLong(K_DA, da)
                .putBoolean(K_PIN, pin)
                .putString(K_DONE, keep.toString())
                .commit();
    }

    /** Semua notifikasi dan alarm Ideal Day dihentikan (notifikasi dimatikan di aplikasi). */
    static synchronized void clear(Context c) {
        prefs(c).edit().putString(K_ITEMS, "[]").putString(K_SNZ, "[]").remove(K_RING).commit();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            am.cancel(chainIntent(c, true));
            am.cancel(chainIntent(c, false));
        }
        cancel(c, ID_PANEL);
        cancel(c, ID_PRE);
        cancel(c, ID_ALARM);
    }

    static Set<String> doneSet(Context c, String d) {
        Set<String> s = new HashSet<>();
        JSONArray a = obj(c, K_DONE).optJSONArray(d);
        if (a != null) for (int i = 0; i < a.length(); i++) s.add(a.optString(i));
        return s;
    }

    static synchronized void addAct(Context c, JSONObject a) {
        JSONArray q = arr(c, K_ACTS);
        q.put(a);
        if (q.length() > 200) {
            JSONArray t = new JSONArray();
            for (int i = q.length() - 200; i < q.length(); i++) t.put(q.opt(i));
            q = t;
        }
        prefs(c).edit().putString(K_ACTS, q.toString()).commit();
    }

    /** Diambil aplikasi saat dibuka: tanda ✓ dari notifikasi dan notifikasi yang diketuk. */
    static synchronized JSONObject consume(Context c) {
        JSONObject r = new JSONObject();
        try {
            r.put("acts", arr(c, K_ACTS));
            String o = prefs(c).getString(K_OPEN, null);
            if (o != null) r.put("open", o);
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString(K_ACTS, "[]").remove(K_OPEN).commit();
        return r;
    }

    static void setOpen(Context c, String v) {
        if (v == null || v.isEmpty()) return;
        prefs(c).edit().putString(K_OPEN, v).commit();
    }

    // ------------------------------------------------------------------ rantai alarm

    static PendingIntent chainIntent(Context c, boolean status) {
        Intent i = new Intent(c, IdealReceiver.class).setAction(status ? ACT_FIRE_S : ACT_FIRE_A);
        return PendingIntent.getBroadcast(c, status ? RC_S : RC_A, i, piFlags());
    }

    static Intent appIntent(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return i;
    }

    static boolean canExact(AlarmManager am) {
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
    }

    static void setExact(AlarmManager am, long when, PendingIntent pi) {
        try {
            if (!canExact(am)) {
                if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
                else am.set(AlarmManager.RTC_WAKEUP, when, pi);
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, when, pi);
            }
        } catch (SecurityException e) {
            am.set(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }

    static boolean isAlarm(JSONObject it) {
        return it != null && "a".equals(it.optString("k"));
    }

    /** Pasang alarm untuk pembaruan kartu berikutnya. */
    static void armS(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = chainIntent(c, true);
        long ds = prefs(c).getLong(K_DS, 0), next = Long.MAX_VALUE;
        JSONArray items = arr(c, K_ITEMS);
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null || isAlarm(it)) continue;
            long at = it.optLong("at", 0);
            if (at > ds && at < next) next = at;
        }
        if (next == Long.MAX_VALUE) {
            am.cancel(pi);
            return;
        }
        setExact(am, Math.max(next, System.currentTimeMillis() + 500L), pi);
    }

    static List<JSONObject> alarmItems(Context c) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray items = arr(c, K_ITEMS);
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (isAlarm(it)) out.add(it);
        }
        JSONArray snz = arr(c, K_SNZ);
        for (int i = 0; i < snz.length(); i++) {
            JSONObject it = snz.optJSONObject(i);
            if (isAlarm(it)) out.add(it);
        }
        return out;
    }

    /** Pasang alarm berikutnya sebagai alarm jam (ikon alarm muncul di bilah status). */
    static void armA(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = chainIntent(c, false);
        long now = System.currentTimeMillis(), da = prefs(c).getLong(K_DA, 0), next = Long.MAX_VALUE;
        for (JSONObject it : alarmItems(c)) {
            long at = it.optLong("at", 0);
            if (at > da && at > now - 10 * MIN && at < next) next = at;
        }
        if (next == Long.MAX_VALUE) {
            am.cancel(pi);
            return;
        }
        long when = Math.max(next, now + 1000L);
        try {
            if (!canExact(am)) {
                setExact(am, when, pi);
            } else {
                PendingIntent show = PendingIntent.getActivity(c, RC_SHOW, appIntent(c), piFlags());
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(when, show), pi);
            }
        } catch (SecurityException e) {
            setExact(am, when, pi);
        }
    }

    /** Setelah HP menyala ulang, aplikasi diperbarui, atau jam diubah. */
    static void restore(Context c) {
        armS(c);
        armA(c);
        JSONObject cur = current(c);
        if (cur != null) postPanel(c, cur, false);
    }

    /** Rantai status berbunyi: pasang kartu yang berlaku sekarang. */
    static void fireS(Context c) {
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis(), ds = p.getLong(K_DS, 0), max = ds;
        JSONObject st = null, pre = null;
        JSONArray items = arr(c, K_ITEMS);
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null || isAlarm(it)) continue;
            long at = it.optLong("at", 0);
            if (at <= ds || at > now + 3000L) continue;
            if (at > max) max = at;
            if ("p".equals(it.optString("k"))) {
                if (pre == null || at >= pre.optLong("at", 0)) pre = it;
            } else if (st == null || at >= st.optLong("at", 0)) {
                st = it;
            }
        }
        p.edit().putLong(K_DS, max).commit();
        if (st != null) {
            boolean fresh = now - st.optLong("at", 0) < 10 * MIN;
            postPanel(c, st, fresh && st.optBoolean("loud", false));
            if (pre == null || pre.optLong("at", 0) <= st.optLong("at", 0)) cancel(c, ID_PRE);
        }
        if (pre != null && (st == null || pre.optLong("at", 0) > st.optLong("at", 0)) && now - pre.optLong("at", 0) < 10 * MIN) {
            postPre(c, pre);
        }
        armS(c);
    }

    /** Rantai alarm berbunyi. */
    static void fireA(Context c) {
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis(), da = p.getLong(K_DA, 0), max = da;
        JSONObject best = null;
        for (JSONObject it : alarmItems(c)) {
            long at = it.optLong("at", 0);
            if (at <= da || at > now + 3000L) continue;
            if (at > max) max = at;
            if (now - at < 10 * MIN && (best == null || at >= best.optLong("at", 0))) best = it;
        }
        JSONArray snz = arr(c, K_SNZ), keep = new JSONArray();
        for (int i = 0; i < snz.length(); i++) {
            JSONObject it = snz.optJSONObject(i);
            if (it != null && it.optLong("at", 0) > now - 60 * MIN) keep.put(it);
        }
        p.edit().putLong(K_DA, max).putString(K_SNZ, keep.toString()).commit();
        if (best != null) postAlarm(c, best);
        armA(c);
    }

    /** Kartu yang berlaku sekarang: item status terakhir yang waktunya sudah lewat. */
    static JSONObject current(Context c) {
        long now = System.currentTimeMillis() + 1000L;
        JSONObject best = null;
        JSONArray items = arr(c, K_ITEMS);
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            String k = it.optString("k");
            if (!("s".equals(k) || "g".equals(k) || "e".equals(k))) continue;
            long at = it.optLong("at", 0);
            if (at <= now && (best == null || at >= best.optLong("at", 0))) best = it;
        }
        return best;
    }

    // ------------------------------------------------------------------ aksi dari notifikasi

    static synchronized void markDone(Context c, String d, String sid) {
        if (d == null || sid == null || d.isEmpty() || sid.isEmpty()) return;
        try {
            JSONObject done = obj(c, K_DONE);
            JSONArray a = done.optJSONArray(d);
            if (a == null) a = new JSONArray();
            boolean has = false;
            for (int i = 0; i < a.length(); i++) if (sid.equals(a.optString(i))) has = true;
            if (!has) a.put(sid);
            done.put(d, a);
            prefs(c).edit().putString(K_DONE, done.toString()).commit();
            JSONObject act = new JSONObject();
            act.put("t", "ok");
            act.put("d", d);
            act.put("sid", sid);
            act.put("at", System.currentTimeMillis());
            addAct(c, act);
        } catch (Exception ignored) {
        }
        JSONObject cur = current(c);
        if (cur != null) postPanel(c, cur, false);
        if (sid.equals(ringing(c).optString("sid")) && d.equals(ringing(c).optString("d"))) alarmOff(c);
    }

    static JSONObject ringing(Context c) {
        try {
            String s = prefs(c).getString(K_RING, null);
            return s == null ? new JSONObject() : new JSONObject(s);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static void alarmOff(Context c) {
        prefs(c).edit().remove(K_RING).commit();
        cancel(c, ID_ALARM);
    }

    /** Tunda alarm yang sedang berbunyi beberapa menit. */
    static synchronized void snooze(Context c) {
        JSONObject r = ringing(c);
        alarmOff(c);
        try {
            long at = System.currentTimeMillis() + SNOOZE_MIN * MIN;
            JSONObject it = new JSONObject();
            it.put("k", "a");
            it.put("at", at);
            it.put("d", r.optString("d", ymd(at)));
            it.put("sid", r.optString("sid", ""));
            it.put("ti", r.optString("ti", "Alarm"));
            it.put("tm", hm(at));
            it.put("q", r.optString("q", ""));
            it.put("snz", true);
            JSONArray snz = arr(c, K_SNZ);
            snz.put(it);
            prefs(c).edit().putString(K_SNZ, snz.toString()).commit();
        } catch (Exception ignored) {
        }
        armA(c);
    }

    /** Alarm uji: berbunyi beberapa detik lagi. */
    static synchronized void testAlarm(Context c, int sec) {
        try {
            long at = System.currentTimeMillis() + Math.max(3, sec) * 1000L;
            JSONObject it = new JSONObject();
            it.put("k", "a");
            it.put("at", at);
            it.put("d", ymd(at));
            it.put("sid", "");
            it.put("ti", "Tes alarm");
            it.put("tm", hm(at));
            it.put("q", "Kalau alarm ini berbunyi, langkah ber-alarm akan membangunkanmu.");
            it.put("snz", true);
            JSONArray snz = arr(c, K_SNZ);
            snz.put(it);
            prefs(c).edit().putString(K_SNZ, snz.toString()).commit();
        } catch (Exception ignored) {
        }
        armA(c);
    }

    // ------------------------------------------------------------------ notifikasi

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CH_PANEL) == null) {
            NotificationChannel ch = new NotificationChannel(CH_PANEL, "Panel status", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Langkah sekarang, berikutnya, dan yang belum ditandai (tanpa bunyi)");
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setShowBadge(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CH_STEP) == null) {
            NotificationChannel ch = new NotificationChannel(CH_STEP, "Langkah dimulai", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Berbunyi saat langkah Ideal Day dimulai");
            ch.enableVibration(true);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CH_ALARM) == null) {
            NotificationChannel ch = new NotificationChannel(CH_ALARM, "Alarm", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Alarm untuk langkah yang kamu pilih, berdering sampai dimatikan");
            Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            ch.setSound(u, aa);
            ch.enableVibration(true);
            ch.setVibrationPattern(new long[] {0, 700, 400, 700, 400, 700});
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
    }

    static boolean canPost(Context c) {
        try {
            return NotificationManagerCompat.from(c).areNotificationsEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    static void notify(Context c, int id, Notification n) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            nm.notify(id, n);
        } catch (Exception ignored) {
        }
    }

    static void cancel(Context c, int id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            nm.cancel(id);
        } catch (Exception ignored) {
        }
    }

    static PendingIntent openPI(Context c, String d, String sid) {
        Intent i = appIntent(c);
        i.setAction(ACT_OPEN);
        i.putExtra(EXTRA_OPEN, (d == null ? "" : d) + "|" + (sid == null ? "" : sid));
        return PendingIntent.getActivity(c, RC_OPEN, i, piFlags());
    }

    static PendingIntent donePI(Context c, String d, String sid, int slot) {
        Intent i = new Intent(c, IdealReceiver.class).setAction(ACT_DONE + "_" + slot);
        i.putExtra("d", d);
        i.putExtra("sid", sid);
        return PendingIntent.getBroadcast(c, RC_DONE + slot, i, piFlags());
    }

    static PendingIntent simplePI(Context c, String action, int rc) {
        Intent i = new Intent(c, IdealReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, rc, i, piFlags());
    }

    static String clip(String s, int n) {
        if (s == null) return "";
        s = s.trim();
        return s.length() > n ? s.substring(0, n - 1) + "…" : s;
    }

    /** Kartu panel: langkah sekarang, berikutnya, dan yang belum ditandai. */
    static void postPanel(Context c, JSONObject it, boolean loud) {
        postPanel(c, it, loud, ID_PANEL);
    }

    static void postPanel(Context c, JSONObject it, boolean loud, int nid) {
        if (it == null || !canPost(c)) return;
        channels(c);
        String k = it.optString("k"), d = it.optString("d"), sid = it.optString("sid");
        Set<String> done = doneSet(c, d);
        boolean hasCur = "s".equals(k) && !sid.isEmpty();
        boolean curDone = hasCur && (it.optBoolean("ok", false) || done.contains(sid));
        List<String[]> pend = new ArrayList<>();
        JSONArray pd = it.optJSONArray("pd");
        if (pd != null) {
            for (int i = 0; i < pd.length(); i++) {
                JSONArray e = pd.optJSONArray(i);
                if (e == null) continue;
                String id = e.optString(0), nm = e.optString(1);
                if (!id.isEmpty() && !done.contains(id) && !(hasCur && id.equals(sid))) pend.add(new String[] {id, nm});
            }
        }
        String ti = it.optString("ti", "Ideal Day"), tm = it.optString("tm", ""), q = it.optString("q", ""), nx = it.optString("nx", "");
        String icon = "e".equals(k) ? "🌙 " : "g".equals(k) ? "💤 " : curDone ? "✓ " : "▶ ";
        String title = icon + (tm.isEmpty() ? "" : tm + " · ") + ti;

        StringBuilder big = new StringBuilder();
        if (curDone) big.append(it.optString("qd", "Beres, mantap!"));
        else if (!q.isEmpty()) big.append(q);
        if (!nx.isEmpty()) {
            if (big.length() > 0) big.append('\n');
            big.append("⏭ Berikutnya ").append(nx);
        }
        String pendTxt = "";
        if (!pend.isEmpty()) {
            StringBuilder names = new StringBuilder();
            int n = 0;
            for (String[] e : pend) {
                if (n == 4) {
                    names.append(", …");
                    break;
                }
                if (n > 0) names.append(", ");
                names.append(e[1]);
                n++;
            }
            pendTxt = "⚠ Belum ditandai (" + pend.size() + "): " + names;
            if (big.length() > 0) big.append('\n');
            big.append(pendTxt);
        }
        String text = !pend.isEmpty() ? "⚠ " + pend.size() + " belum ditandai" + (nx.isEmpty() ? "" : " · Berikutnya " + nx)
                : !nx.isEmpty() ? "Berikutnya " + nx : q;

        boolean pin = prefs(c).getBoolean(K_PIN, true) && nid == ID_PANEL;
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, loud ? CH_STEP : CH_PANEL)
                .setSmallIcon(R.drawable.ic_stat_idealday)
                .setColor(COLOR)
                .setContentTitle(clip(title, 120))
                .setContentText(clip(text, 160))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(big.toString()))
                .setOngoing(pin)
                .setAutoCancel(false)
                .setOnlyAlertOnce(!loud)
                .setShowWhen(true)
                .setWhen(it.optLong("at", System.currentTimeMillis()))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(loud ? NotificationCompat.PRIORITY_HIGH : NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openPI(c, d, sid));
        if (!pend.isEmpty()) {
            String[] last = pend.get(pend.size() - 1);
            b.addAction(0, clip("✓ " + last[1], 22), donePI(c, d, last[0], 1));
        }
        if (hasCur && !curDone) b.addAction(0, clip("✓ " + it.optString("sn", "Selesai"), 22), donePI(c, d, sid, 2));
        b.addAction(0, "Buka", openPI(c, d, sid));
        notify(c, nid, b.build());
    }

    /** Pengingat sebelum langkah mulai. */
    static void postPre(Context c, JSONObject it) {
        if (!canPost(c)) return;
        channels(c);
        String title = "⏳ " + it.optString("tm", "") + " · " + it.optString("ti", "Langkah");
        String q = it.optString("q", "");
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_STEP)
                .setSmallIcon(R.drawable.ic_stat_idealday)
                .setColor(COLOR)
                .setContentTitle(clip(title, 120))
                .setContentText(q)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(q))
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setTimeoutAfter(30 * MIN)
                .setContentIntent(openPI(c, it.optString("d"), it.optString("sid")));
        notify(c, ID_PRE, b.build());
    }

    /** Alarm: layar penuh (kalau diizinkan), berdering berulang sampai dimatikan atau 10 menit. */
    static void postAlarm(Context c, JSONObject it) {
        prefs(c).edit().putString(K_RING, it.toString()).commit();
        if (!canPost(c)) return;
        channels(c);
        Intent full = new Intent(c, AlarmActivity.class);
        full.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPI = PendingIntent.getActivity(c, RC_FULL, full, piFlags());
        String title = "⏰ " + it.optString("tm", "") + " · " + it.optString("ti", "Alarm");
        String q = it.optString("q", "");
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_ALARM)
                .setSmallIcon(R.drawable.ic_stat_idealday_alarm)
                .setColor(COLOR)
                .setContentTitle(clip(title, 120))
                .setContentText(q)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(q))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setTimeoutAfter(10 * MIN)
                .setFullScreenIntent(fullPI, true)
                .setContentIntent(fullPI)
                .addAction(0, "Matikan", simplePI(c, ACT_OFF, RC_OFF))
                .addAction(0, "Tunda " + SNOOZE_MIN + " menit", simplePI(c, ACT_SNOOZE, RC_SNOOZE));
        if (Build.VERSION.SDK_INT < 26) {
            Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (u != null) b.setSound(u, AudioManager.STREAM_ALARM);
            b.setVibrate(new long[] {0, 700, 400, 700, 400, 700});
        }
        Notification n = b.build();
        n.flags |= Notification.FLAG_INSISTENT;
        notify(c, ID_ALARM, n);
    }

    /** Notifikasi uji dengan bunyi, terpisah dari kartu panel. */
    static void testPanel(Context c) {
        try {
            long now = System.currentTimeMillis();
            JSONObject it = new JSONObject();
            it.put("k", "s");
            it.put("at", now);
            it.put("d", ymd(now));
            it.put("sid", "");
            it.put("ti", "Tes notifikasi");
            it.put("tm", hm(now));
            it.put("q", "Kalau ini muncul dengan bunyi, notifikasi langkah sudah jalan di HP ini.");
            it.put("nx", "langkah berikutnya tampil di sini");
            postPanel(c, it, true, ID_TEST);
        } catch (Exception ignored) {
        }
    }
}
