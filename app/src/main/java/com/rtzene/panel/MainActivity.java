package com.rtzene.panel;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private TextView tvStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvShizukuStatus);
        Button btnLaunch = findViewById(R.id.btnLaunchPanel);

        btnLaunch.setOnClickListener(v -> checkPermissionsAndStart());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusUI();
    }

    private void updateStatusUI() {
        if (DragAccessibilityService.isRunning()) {
            tvStatus.setText("TOUCH ENGINE: CONNECTED & READY");
            tvStatus.setTextColor(Color.parseColor("#00FF88"));
        } else {
            tvStatus.setText("TOUCH ENGINE: OFF (TAP LAUNCH TO ENABLE)");
            tvStatus.setTextColor(Color.parseColor("#FF4D5A"));
        }
    }

    private void checkPermissionsAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            return;
        }

        if (!DragAccessibilityService.isRunning()) {
            Toast.makeText(this, "Installed Apps -> RT ZENE Touch Engine ON kar bro!", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            return;
        }

        Intent serviceIntent = new Intent(this, OverlayService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }
}
