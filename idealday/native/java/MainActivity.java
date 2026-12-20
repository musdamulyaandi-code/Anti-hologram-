package com.musdamulyaandi.idealday;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(IdealNotifPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
