package com.rtzene.panel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.os.RemoteException;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;

import rikka.shizuku.Shizuku;

public class OverlayService extends Service {

    private static final String CHANNEL_ID = "rt_zene_overlay_channel";
    private static boolean isRunning = false;

    private WindowManager windowManager;
    private View panelView;
    private EspOverlayView espOverlayView;
    private WindowManager.LayoutParams panelParams;

    private IShizukuInputService shizukuInputService;
    private boolean dragHeadshotEnabled = false;

    // Uncalibrated defaults for Galaxy Tab A7 Lite landscape (1340x800)
    private float fireBtnX = 1120f;
    private float fireBtnY = 580f;
    private float dragDistancePx = 180f;
    private int dragDurationMs = 65;

    private final Shizuku.UserServiceArgs userServiceArgs =
            new Shizuku.UserServiceArgs(new ComponentName(BuildConfig.APPLICATION_ID, ShizukuInputService.class.getName()))
                    .daemon(false)
                    .processNameSuffix("shizuku_input")
                    .debuggable(false)
                    .version(1);

    private final ServiceConnection shizukuConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            shizukuInputService = IShizukuInputService.Stub.asInterface(service);
            Toast.makeText(OverlayService.this, "Shizuku Touch Engine Connected", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            shizukuInputService = null;
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        if (isRunning) {
            stopSelf();
            return;
        }
        isRunning = true;

        startForegroundServiceNotification();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        setupEspCanvasLayer();
        setupFloatingPanel();
        bindShizukuService();
    }

    private void startForegroundServiceNotification() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "RT ZENE Overlay", NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(channel);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("RT ZENE Active")
                .setContentText("Shizuku Floating Panel Running")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(101, notification);
        }
    }

    private void setupEspCanvasLayer() {
        espOverlayView = new EspOverlayView(this);
        WindowManager.LayoutParams canvasParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        windowManager.addView(espOverlayView, canvasParams);
    }

    private void setupFloatingPanel() {
        panelView = LayoutInflater.from(this).inflate(R.layout.layout_floating_panel, null);
        panelParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = 60;
        panelParams.y = 120;

        windowManager.addView(panelView, panelParams);
        wirePanelControls();
    }

    private void wirePanelControls() {
        View headerBar = panelView.findViewById(R.id.headerBar);
        headerBar.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = panelParams.x;
                        initY = panelParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        panelParams.x = initX + (int) (event.getRawX() - touchX);
                        panelParams.y = initY + (int) (event.getRawY() - touchY);
                        windowManager.updateViewLayout(panelView, panelParams);
                        return true;
                }
                return false;
            }
        });

        // Tabs
        TextView tabAim = panelView.findViewById(R.id.tabAim);
        TextView tabVisual = panelView.findViewById(R.id.tabVisual);
        TextView tabBrutal = panelView.findViewById(R.id.tabBrutal);
        View secAim = panelView.findViewById(R.id.sectionAim);
        View secVisual = panelView.findViewById(R.id.sectionVisual);
        View secBrutal = panelView.findViewById(R.id.sectionBrutal);

        View.OnClickListener tabClick = v -> {
            secAim.setVisibility(v == tabAim ? View.VISIBLE : View.GONE);
            secVisual.setVisibility(v == tabVisual ? View.VISIBLE : View.GONE);
            secBrutal.setVisibility(v == tabBrutal ? View.VISIBLE : View.GONE);

            tabAim.setBackgroundResource(v == tabAim ? R.drawable.bg_tab_active : R.drawable.bg_tab_inactive);
            tabVisual.setBackgroundResource(v == tabVisual ? R.drawable.bg_tab_active : R.drawable.bg_tab_inactive);
            tabBrutal.setBackgroundResource(v == tabBrutal ? R.drawable.bg_tab_active : R.drawable.bg_tab_inactive);
        };
        tabAim.setOnClickListener(tabClick);
        tabVisual.setOnClickListener(tabClick);
        tabBrutal.setOnClickListener(tabClick);

        // Drag Headshot Toggle
        Switch swDragHeadshot = panelView.findViewById(R.id.swDragHeadshot);
        swDragHeadshot.setOnCheckedChangeListener((btn, checked) -> {
            dragHeadshotEnabled = checked;
            if (checked && shizukuInputService != null) {
                triggerDragTest();
            }
        });

        // Aim FOV Slider
        SeekBar seekFov = panelView.findViewById(R.id.seekAimFov);
        TextView tvFov = panelView.findViewById(R.id.tvAimFovVal);
        seekFov.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tvFov.setText(String.valueOf(progress));
                espOverlayView.aimFovRadius = progress;
                espOverlayView.postInvalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        // Close Button
        panelView.findViewById(R.id.btnClose).setOnClickListener(v -> stopSelf());
    }

    public void triggerDragTest() {
        if (!dragHeadshotEnabled || shizukuInputService == null) return;
        try {
            shizukuInputService.performDragHeadshot(fireBtnX, fireBtnY, dragDistancePx, dragDurationMs);
        } catch (RemoteException ignored) {
        }
    }

    private void bindShizukuService() {
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Shizuku.bindUserService(userServiceArgs, shizukuConnection);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        if (shizukuInputService != null) {
            try {
                Shizuku.unbindUserService(userServiceArgs, shizukuConnection, true);
            } catch (Exception ignored) {}
        }
        if (windowManager != null) {
            if (panelView != null) windowManager.removeView(panelView);
            if (espOverlayView != null) windowManager.removeView(espOverlayView);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
