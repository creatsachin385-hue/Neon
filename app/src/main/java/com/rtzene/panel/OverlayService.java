package com.rtzene.panel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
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
    private static final String PREFS_NAME = "rt_zene_prefs";
    private static boolean isRunning = false;

    private WindowManager windowManager;
    private SharedPreferences prefs;

    private View panelView;
    private EspOverlayView espOverlayView;
    private TextView targetDotView;

    private WindowManager.LayoutParams panelParams;
    private WindowManager.LayoutParams dotParams;

    private IShizukuInputService shizukuInputService;
    private boolean dragHeadshotEnabled = false;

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
            Toast.makeText(OverlayService.this, "Shizuku Engine Ready", Toast.LENGTH_SHORT).show();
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

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        startForegroundServiceNotification();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        setupEspCanvasLayer();
        setupFloatingPanel();
        setupDraggableTargetDot();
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

    private void setupDraggableTargetDot() {
        targetDotView = new TextView(this);
        targetDotView.setText("+");
        targetDotView.setTextColor(Color.WHITE);
        targetDotView.setTextSize(18f);
        targetDotView.setGravity(Gravity.CENTER);

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.parseColor("#88FF1E2D"));
        circle.setStroke(4, Color.parseColor("#00F0FF"));
        targetDotView.setBackground(circle);
        targetDotView.setVisibility(View.GONE);

        dotParams = new WindowManager.LayoutParams(
                110, 110,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        dotParams.gravity = Gravity.TOP | Gravity.START;
        dotParams.x = prefs.getInt("dot_x", 500);
        dotParams.y = prefs.getInt("dot_y", 400);

        targetDotView.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = dotParams.x;
                        initY = dotParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        downTime = System.currentTimeMillis();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        dotParams.x = initX + (int) (event.getRawX() - touchX);
                        dotParams.y = initY + (int) (event.getRawY() - touchY);
                        windowManager.updateViewLayout(targetDotView, dotParams);
                        return true;

                    case MotionEvent.ACTION_UP:
                        float dx = Math.abs(event.getRawX() - touchX);
                        float dy = Math.abs(event.getRawY() - touchY);
                        if (dx < 12 && dy < 12 && (System.currentTimeMillis() - downTime) < 250) {
                            // Single tap -> Trigger Shizuku Drag Headshot at Dot Center
                            triggerDragAtDot();
                        } else {
                            // Save new Fire Button position
                            prefs.edit()
                                    .putInt("dot_x", dotParams.x)
                                    .putInt("dot_y", dotParams.y)
                                    .apply();
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(targetDotView, dotParams);
    }

    private void triggerDragAtDot() {
        if (!dragHeadshotEnabled || shizukuInputService == null) return;
        float centerX = dotParams.x + 55f;
        float centerY = dotParams.y + 55f;
        try {
            shizukuInputService.performDragHeadshot(centerX, centerY, dragDistancePx, dragDurationMs);
        } catch (RemoteException ignored) {
        }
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

        Switch swDragHeadshot = panelView.findViewById(R.id.swDragHeadshot);
        swDragHeadshot.setOnCheckedChangeListener((btn, checked) -> {
            dragHeadshotEnabled = checked;
            targetDotView.setVisibility(checked ? View.VISIBLE : View.GONE);
        });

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

        panelView.findViewById(R.id.btnClose).setOnClickListener(v -> stopSelf());
    }

    private void bindShizukuService() {
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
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
            if (targetDotView != null) windowManager.removeView(targetDotView);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
