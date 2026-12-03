package com.rtzene.panel;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import rikka.shizuku.Shizuku;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_SHIZUKU = 1001;
    private TextView tvShizukuStatus;

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = () -> runOnUiThread(this::updateStatusUI);
    private final Shizuku.OnBinderDeadListener binderDeadListener = () -> runOnUiThread(this::updateStatusUI);

    private final Shizuku.OnRequestPermissionResultListener shizukuListener = (requestCode, grantResult) -> {
        if (requestCode == REQ_SHIZUKU) {
            updateStatusUI();
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Shizuku Permission Granted!", Toast.LENGTH_SHORT).show();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvShizukuStatus = findViewById(R.id.tvShizukuStatus);
        Button btnLaunch = findViewById(R.id.btnLaunchPanel);

        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
        Shizuku.addBinderDeadListener(binderDeadListener);
        Shizuku.addRequestPermissionResultListener(shizukuListener);

        updateStatusUI();
        btnLaunch.setOnClickListener(v -> checkPermissionsAndStart());
    }

    private void updateStatusUI() {
        if (Shizuku.pingBinder()) {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                tvShizukuStatus.setText("SHIZUKU: CONNECTED & READY");
                tvShizukuStatus.setTextColor(Color.parseColor("#00FF88"));
            } else {
                tvShizukuStatus.setText("SHIZUKU: RUNNING (TAP LAUNCH TO ALLOW)");
                tvShizukuStatus.setTextColor(Color.parseColor("#00F0FF"));
            }
        } else {
            tvShizukuStatus.setText("SHIZUKU: NOT DETECTED (START SHIZUKU)");
            tvShizukuStatus.setTextColor(Color.parseColor("#FF4D5A"));
        }
    }

    private void checkPermissionsAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            return;
        }

        if (!Shizuku.pingBinder()) {
            Toast.makeText(this, "Shizuku binder nahi mila! Shizuku app khol kar service check kar.", Toast.LENGTH_LONG).show();
            return;
        }

        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(REQ_SHIZUKU);
            return;
        }

        Intent serviceIntent = new Intent(this, OverlayService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Shizuku.removeBinderReceivedListener(binderReceivedListener);
        Shizuku.removeBinderDeadListener(binderDeadListener);
        Shizuku.removeRequestPermissionResultListener(shizukuListener);
    }
}
