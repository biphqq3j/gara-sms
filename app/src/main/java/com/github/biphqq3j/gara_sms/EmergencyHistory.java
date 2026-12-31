package com.github.biphqq3j.gara_sms;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;

/** Delegate to the carrier's public UI. The SMS role does not own cell broadcasts. */
final class EmergencyHistory {
    private static final String AU_PACKAGE = "com.kddi.disasterapp";

    static Intent menu(Context c) {
        Intent launch = c.getPackageManager().getLaunchIntentForPackage(AU_PACKAGE);
        if (launch == null) {
            launch = new Intent(Intent.ACTION_MAIN)
                    .setClassName(AU_PACKAGE, AU_PACKAGE + ".activity.ActivityTopScreen");
        }
        return launch;
    }

    static void open(Screen screen) {
        try {
            screen.startActivity(menu(screen));
            Desk.toast(screen, R.string.etws_guide);
        } catch (ActivityNotFoundException | SecurityException e) {
            screen.show(R.string.etws, screen.getString(R.string.etws_unavailable));
        }
    }
}
