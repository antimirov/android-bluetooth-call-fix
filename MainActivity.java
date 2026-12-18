package local.btrestore;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.companion.AssociationInfo;
import android.companion.AssociationRequest;
import android.companion.BluetoothDeviceFilter;
import android.companion.CompanionDeviceManager;
import android.content.Intent;
import android.content.IntentSender;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends Activity {
    private static final String SCAN = "ble_scan_always_enabled";
    private static final String TAG = "BTRestore";
    private static final AtomicBoolean busy = new AtomicBoolean();
    private BluetoothAdapter radio;
    private CompanionDeviceManager companions;
    private SharedPreferences prefs;
    private TextView status;
    private Button settings;

    // The shortcut and notification actions use this private one-tap entry point.
    public static final class Restore extends MainActivity {
        @Override protected void onNewIntent(Intent intent) {
            super.onNewIntent(intent);
            if (!busy.get()) startCycle();
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        radio = getSystemService(BluetoothManager.class).getAdapter();
        companions = getSystemService(CompanionDeviceManager.class);
        prefs = getSharedPreferences("recovery", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        column.setPadding(pad, 3 * pad, pad, pad);
        scroll.addView(column);
        setContentView(scroll);
        text(column, "BT Restore", 31).setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.restore, 0, 0);
        status = text(column, "", 18);
        text(column, "Disconnects all Bluetooth devices for about 10 seconds. "
                + "Calls may switch to speaker. Keep this screen open.", 15);
        if (!(this instanceof Restore)) {
            button(column, "Link Buds4 Pro", v -> associate());
            button(column, "Reconnect Buds only", v -> runRestore(false));
            button(column, "Add one-tap shortcut", v -> pin());
            button(column, "Restore now", v -> startCycle());
            Button monitor = button(column, "", v -> {
                boolean enabled = !CallMonitor.enabled(this);
                if (enabled && !CallMonitor.allowed(this)) {
                    show("Allow notifications and Nearby devices to monitor calls.");
                    return;
                }
                prefs.edit().putBoolean("monitor", enabled).apply();
                if (enabled) CallMonitor.startIfEnabled(this);
                else stopService(new Intent(this, CallMonitor.class));
                ((Button) v).setText(monitorLabel());
            });
            monitor.setText(monitorLabel());
        }
        settings = button(column, "Bluetooth settings",
                v -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        settings.setVisibility(View.GONE);
        if (!ready()) return;
        CallMonitor.startIfEnabled(this);
        if (busy.get()) {
            show("A restore is already running.");
        } else if (prefs.contains(SCAN) || (this instanceof Restore && state == null)) {
            startCycle();
        } else {
            show(buds() == null ? "Link your paired Buds for automatic reconnection."
                    : "Buds4 Pro linked. Ready to restore.");
        }

    }

    private String monitorLabel() {
        return CallMonitor.enabled(this) ? "Stop monitoring" : "Start monitoring";
    }

    private TextView text(LinearLayout column, String value, int size) {
        TextView view = new TextView(this);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(0xff123a55);
        view.setTextSize(size);
        view.setText(value);
        view.setPadding(0, 12, 0, 32);
        column.addView(view);
        return view;
    }

    private Button button(LinearLayout column, String label, View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(click);
        column.addView(button, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        return button;
    }

    private void show(String message) {
        Log.i(TAG, message);
        runOnUiThread(() -> status.setText(message));
    }

    private boolean ready() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            show("Missing Nearby devices or secure settings access. Run the two ADB grants in the README.");
            return false;
        }
        return true;
    }

    private BluetoothDevice buds() {
        for (AssociationInfo association : companions.getMyAssociations()) {
            if (association.getDeviceMacAddress() != null) {
                BluetoothDevice device = radio.getRemoteDevice(association.getDeviceMacAddress().toByteArray());
                if (device.getBondState() == BluetoothDevice.BOND_BONDED) return device;
            }
        }
        return null;
    }

    private void associate() {
        if (busy.get() || !ready()) return;
        if (buds() != null) {
            show("Buds4 Pro already linked.");
            return;
        }
        boolean requested = radio.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
            @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                try {
                    if (!isFinishing() && !isDestroyed()) linkConnectedBuds(proxy);
                } finally {
                    radio.closeProfileProxy(profile, proxy);
                }
            }
            @Override public void onServiceDisconnected(int profile) {
                show("Bluetooth disconnected. Reconnect the Buds and try again.");
            }
        }, BluetoothProfile.HEADSET);
        if (!requested) show("Cannot check connected headsets. Is Bluetooth on?");
    }

    private void linkConnectedBuds(BluetoothProfile handsFree) {
        BluetoothDevice target = null;
        for (BluetoothDevice device : handsFree.getConnectedDevices()) {
            if (String.valueOf(device.getAlias()).contains("Buds4 Pro")
                    || String.valueOf(device.getName()).contains("Buds4 Pro")) {
                if (target != null) {
                    show("Disconnect all but one Buds4 Pro headset, then try again.");
                    return;
                }
                target = device;
            }
        }
        if (target == null) {
            show("Connect your paired Buds4 Pro in Bluetooth settings first.");
            settings.setVisibility(View.VISIBLE);
            return;
        }
        AssociationRequest request = new AssociationRequest.Builder().setSingleDevice(true)
                .addDeviceFilter(new BluetoothDeviceFilter.Builder().setAddress(target.getAddress()).build())
                .build();
        show("Approve the Buds4 Pro in Android's prompt.");
        companions.associate(request, getMainExecutor(), new CompanionDeviceManager.Callback() {
            @Override public void onAssociationPending(IntentSender sender) {
                try {
                    startIntentSenderForResult(sender, 1, null, 0, 0, 0);
                } catch (IntentSender.SendIntentException e) {
                    show("Cannot open Android approval: " + e.getMessage());
                }
            }
            @Override public void onAssociationCreated(AssociationInfo info) {
                show("Buds4 Pro linked. Add the one-tap shortcut.");
            }
            @Override public void onFailure(CharSequence reason) {
                show("Not linked: " + reason + ". Manual reconnect is still available.");
            }
        });
    }

    private void pin() {
        if (busy.get() || !ready()) return;
        ShortcutManager manager = getSystemService(ShortcutManager.class);
        ShortcutInfo shortcut = new ShortcutInfo.Builder(this, "restore")
                .setShortLabel("Fix BT calls")
                .setIcon(Icon.createWithResource(this, R.drawable.restore))
                .setIntent(new Intent(this, Restore.class).setAction(Intent.ACTION_VIEW))
                .build();
        if (!manager.requestPinShortcut(shortcut, null)) {
            show("Launcher declined the shortcut. Use Restore now instead.");
        }
    }

    final void startCycle() {
        runRestore(true);
    }

    private void runRestore(boolean cycleRadio) {
        if (!ready() || !busy.compareAndSet(false, true)) return;
        CallMonitor.dismiss(this);
        settings.setVisibility(View.GONE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread(() -> {
            boolean restored = false;
            try {
                String pending = prefs.getString(SCAN, null);
                if (cycleRadio && pending != null) {
                    // Finish an interrupted run without starting another power cycle.
                    restoreSettings(pending);
                    reportResult("Bluetooth and scanning settings restored.");
                    return;
                }
                if (!radio.isEnabled()) throw new IllegalStateException("Turn Bluetooth on first.");
                BluetoothDevice target = buds();
                // A saved pairing or BLE presence doesn't mean the Buds were in use.
                boolean skipBuds = cycleRadio && target != null
                        && !target.isConnected(BluetoothDevice.TRANSPORT_BREDR);
                if (cycleRadio) {
                    cycle();
                    restored = true;
                }
                if (target == null) {
                    runOnUiThread(() -> settings.setVisibility(View.VISIBLE));
                    reportResult("Bluetooth on. No linked Buds. Reconnect manually.");
                } else if (skipBuds) {
                    reportResult("Bluetooth restored. Buds were not connected, so reconnection was skipped.");
                } else {
                    if (cycleRadio) SystemClock.sleep(2000);
                    reportResult(reconnect(target));
                }
            } catch (SecurityException | IllegalStateException e) {
                String summary = restored ? "Bluetooth restored. Buds reconnect failed."
                        : cycleRadio ? "Restore incomplete." : "Buds reconnect failed.";
                Log.e(TAG, summary, e);
                show(summary + " " + e.getMessage());
                CallMonitor.report(this, summary);
                runOnUiThread(() -> settings.setVisibility(View.VISIBLE));
            } finally {
                busy.set(false);
                runOnUiThread(() -> getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            }
        }, "Bluetooth restore").start();
    }

    private void reportResult(String result) {
        show(result);
        CallMonitor.report(this, result);
        if (this instanceof Restore) status.postDelayed(this::finish, 5000);
    }

    static boolean restoring() {
        return busy.get();
    }

    private void scanning(String value) {
        if (!Settings.Global.putString(getContentResolver(), SCAN, value)
                || !value.equals(Settings.Global.getString(getContentResolver(), SCAN))) {
            throw new IllegalStateException("Could not set Bluetooth scanning to " + value);
        }
    }

    private boolean waitFor(int state) {
        long end = SystemClock.elapsedRealtime() + 15000;
        while (radio.getState() != state) {
            if (SystemClock.elapsedRealtime() >= end) return false;
            SystemClock.sleep(250);
        }
        return true;
    }

    @SuppressWarnings("deprecation")
    private void cycle() {
        String original = Settings.Global.getString(getContentResolver(), SCAN);
        if (!"0".equals(original) && !"1".equals(original)) {
            throw new IllegalStateException("Cannot read the Bluetooth scanning setting.");
        }
        if (!prefs.edit().putString(SCAN, original).commit()) {
            throw new IllegalStateException("Could not save the original setting.");
        }
        try {
            show("Pausing scanning and turning Bluetooth off...");
            if ("1".equals(original)) scanning("0");
            if (!radio.disable() || !waitFor(BluetoothAdapter.STATE_OFF)) {
                throw new IllegalStateException("Bluetooth did not turn off.");
            }
            show("Bluetooth off. Waiting 10 seconds...");
            SystemClock.sleep(10000);
        } finally {
            restoreSettings(original);
        }
    }

    @SuppressWarnings("deprecation")
    private void restoreSettings(String original) {
        show("Restoring Bluetooth and scanning...");
        try {
            if (!radio.isEnabled() && (!radio.enable() || !waitFor(BluetoothAdapter.STATE_ON))) {
                throw new IllegalStateException("Turn Bluetooth back on in Settings, then reopen BT Restore.");
            }
        } finally {
            if (!original.equals(Settings.Global.getString(getContentResolver(), SCAN))) scanning(original);
        }
        if (!prefs.edit().remove(SCAN).commit()) {
            throw new IllegalStateException("Could not clear the recovery record.");
        }
    }

    private String reconnect(BluetoothDevice target) {
        show("Reconnecting Buds4 Pro...");
        int result = target.connect();
        BluetoothProfile.ServiceListener listener = new BluetoothProfile.ServiceListener() {
            @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                headset = proxy;
            }
            @Override public void onServiceDisconnected(int profile) {
                headset = null;
            }
        };
        if (!radio.getProfileProxy(this, listener, BluetoothProfile.HEADSET)) {
            throw new IllegalStateException("Cannot check the hands-free connection.");
        }
        try {
            for (int i = 0; i < 60; i++) {
                BluetoothProfile proxy = headset;
                if (proxy != null && proxy.getConnectedDevices().contains(target)) {
                    return "Bluetooth on. Buds4 Pro connected for calls.";
                }
                SystemClock.sleep(250);
            }
            String reason = result == BluetoothStatusCodes.SUCCESS ? "Connection timed out." : "Android status " + result + ".";
            throw new IllegalStateException(reason + " Select the Buds manually.");
        } finally {
            BluetoothProfile proxy = headset;
            if (proxy != null) radio.closeProfileProxy(BluetoothProfile.HEADSET, proxy);
            headset = null;
        }
    }

    private volatile BluetoothProfile headset;
}
