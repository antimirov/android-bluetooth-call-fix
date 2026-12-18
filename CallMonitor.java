package local.btrestore;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.format.DateFormat;
import android.util.Log;

public final class CallMonitor extends Service {
    private static final String WATCH = "monitor";
    private static final String ALERT = "link_failure";
    private static final int FAILURE_ID = 2;
    private final Handler handler = new Handler(Looper.getMainLooper());

    static boolean enabled(Context context) {
        return context.getSharedPreferences("recovery", MODE_PRIVATE).getBoolean(WATCH, true);
    }

    static boolean allowed(Context context) {
        return context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                && context.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    static void startIfEnabled(Context context) {
        if (enabled(context) && allowed(context)) {
            context.startForegroundService(new Intent(context, CallMonitor.class));
        }
    }

    public static final class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            startIfEnabled(context);
        }
    }

    static void dismiss(Context context) {
        context.getSystemService(NotificationManager.class).cancel(FAILURE_ID);
    }

    private static Notification.Builder message(Context context, String channel, String title, String body) {
        PendingIntent restore = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.Restore.class).setAction(Intent.ACTION_VIEW),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(context, 1,
                new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(context, channel).setSmallIcon(R.drawable.restore)
                .setContentTitle(title).setContentText(body).setContentIntent(open)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(new Notification.Action.Builder(null, "Restore", restore).build());
    }

    private static Notification monitoring(Context context, String summary) {
        return message(context, WATCH, "Watching Bluetooth call audio",
                summary + " Restore disconnects all Bluetooth devices for about 10 seconds.")
                .setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true).build();
    }

    static void report(Context context, String result) {
        if (enabled(context) && allowed(context)) {
            String time = DateFormat.getTimeFormat(context).format(new java.util.Date());
            context.getSystemService(NotificationManager.class).notify(1,
                    monitoring(context, "Last run at " + time + ": " + result));
        }
    }

    private void checkFailure() {
        int mode = getSystemService(AudioManager.class).getMode();
        if (MainActivity.restoring() || !allowed(this)
                || (mode != AudioManager.MODE_IN_CALL && mode != AudioManager.MODE_IN_COMMUNICATION)) return;
        getSystemService(NotificationManager.class).notify(FAILURE_ID,
                message(this, ALERT, "Bluetooth call audio may have failed",
                        "The voice link didn't open. Audio may be on the phone. "
                        + "Restore disconnects all Bluetooth devices and may switch to speaker.")
                        .setOnlyAlertOnce(true).setTimeoutAfter(120000).build());
    }

    private final BroadcastReceiver audio = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            int oldState = intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, -1);
            int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1);
            Log.i("BTRestore", "Hands-free audio " + oldState + " -> " + state);
            if (state == BluetoothHeadset.STATE_AUDIO_CONNECTED) {
                handler.removeCallbacksAndMessages(null);
                dismiss(context);
            } else if (oldState == BluetoothHeadset.STATE_AUDIO_CONNECTING
                    && state == BluetoothHeadset.STATE_AUDIO_DISCONNECTED && !MainActivity.restoring()) {
                // Give Android time to retry the voice link before warning.
                handler.removeCallbacksAndMessages(null);
                handler.postDelayed(CallMonitor.this::checkFailure, 3000);
            }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(WATCH, "Monitoring", NotificationManager.IMPORTANCE_LOW));
        manager.createNotificationChannel(new NotificationChannel(ALERT, "Voice link failures", NotificationManager.IMPORTANCE_HIGH));
        startForeground(1, monitoring(this, "Alert only."));
        registerReceiver(audio, new IntentFilter(BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED), RECEIVER_EXPORTED);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        return START_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        unregisterReceiver(audio);
        dismiss(this);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
