package dev.miyonlama.agentwidget.bridgeqa;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.Log;

public final class AgentApiProbe extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String nonce = getIntent().getStringExtra("nonce");
        boolean denied = false;
        try (ParcelFileDescriptor ignored = getContentResolver().openFileDescriptor(
                Uri.parse("content://dev.miyonlama.agentwidget.agent/v1/responses/" + nonce), "r")) {
            Log.e("AgentApiProbe", nonce + " UNEXPECTED_PROVIDER_ACCESS");
        } catch (SecurityException expected) {
            denied = true;
        } catch (Exception unexpected) {
            Log.e("AgentApiProbe", nonce + " WRONG_FAILURE " + unexpected.getClass().getName());
        }
        sendBroadcast(new Intent("dev.miyonlama.agentwidget.SET")
                .setComponent(new ComponentName("dev.miyonlama.agentwidget",
                        "dev.miyonlama.agentwidget.AgentWidgetProvider"))
                .putExtra("appWidgetId", getIntent().getIntExtra("invalidId", -1938475621))
                .putExtra("key", "security.probe").putExtra("value", nonce));
        if (denied && checkSelfPermission("android.permission.DUMP") == PackageManager.PERMISSION_DENIED) {
            Log.i("AgentApiProbe", nonce + " PROVIDER_DENIED_AND_LEGACY_SENT");
        }
        finish();
    }
}
