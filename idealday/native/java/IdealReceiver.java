package com.musdamulyaandi.idealday;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Rantai alarm (kartu panel & alarm) dan tombol di notifikasi. Hanya bisa dipanggil dari aplikasi ini. */
public class IdealReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        Context c = context.getApplicationContext();
        String a = intent.getAction();
        try {
            if (IdealCore.ACT_FIRE_S.equals(a)) {
                IdealCore.fireS(c);
            } else if (IdealCore.ACT_FIRE_A.equals(a)) {
                IdealCore.fireA(c);
            } else if (a.startsWith(IdealCore.ACT_DONE)) {
                IdealCore.markDone(c, intent.getStringExtra("d"), intent.getStringExtra("sid"));
            } else if (IdealCore.ACT_OFF.equals(a)) {
                IdealCore.alarmOff(c);
            } else if (IdealCore.ACT_SNOOZE.equals(a)) {
                IdealCore.snooze(c);
            }
        } catch (Exception ignored) {
        }
    }
}
