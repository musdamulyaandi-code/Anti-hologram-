package com.musdamulyaandi.idealday;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** HP menyala ulang, aplikasi diperbarui, atau jam/zona waktu berubah: pasang ulang notifikasi dan alarm. */
public class IdealBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            IdealCore.restore(context.getApplicationContext());
        } catch (Exception ignored) {
        }
    }
}
