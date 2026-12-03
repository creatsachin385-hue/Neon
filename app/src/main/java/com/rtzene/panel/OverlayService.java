package com.rtzene.panel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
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

public class OverlayService extends Service {

    private static final String CHANNEL_ID = "rt_zene_overlay_channel";
    private static final String PREFS_NAME = "rt_zene_prefs";
    private static boolean isRunning = false;

    private WindowManager windowManager;
    private SharedPreferences prefs;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private View panelView;
    private TextView floatingBadgeView;
    private EspOverlayView espOverlayView;
    private TextView targetDotView;

    private WindowManager.LayoutParams panelParams;
    private WindowManager.LayoutParams badgeParams;
    private WindowManager.LayoutParams dotParams;

    private boolean dragHeadshotEnabled = false;
    private boolean isDotLocked = false;
    private boolean isSwiping = false;

    private float dragDistancePx = 380f;
    private int dragDurationMs = 75;

    @Override
    public void onCreate() {
        super.onCreate();
        if (isRunning) {
            stopSelf();
            return;
        }
        isRunning = true;

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        dragDistancePx = prefs.getFloat("drag_power", 380f);

        startForegroundServiceNotification();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        setupEspCanvasLayer();
        setupFloatingPanel();
        setupFloatingBadge();
        setupDraggableTargetDot();
    }

    private void startForegroundServiceNotification() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "RT ZENE Overlay", NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(channel);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("RT ZENE Active")
                .setContentText("Accessibility Touch Engine Running")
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

    private void setupFloatingBadge() {
        floatingBadgeView = new TextView(this);
        floatingBadgeView.setText("RT");
        floatingBadgeView.setTextColor(Color.WHITE);
        floatingBadgeView.setTextSize(15f);
        floatingBadgeView.setGravity(Gravity.CENTER);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(Color.parseColor("#E60A0A0E"));
        badgeBg.setStroke(4, Color.parseColor("#FF1E2D"));
        floatingBadgeView.setBackground(badgeBg);
        floatingBadgeView.setVisibility(View.GONE);

        badgeParams = new WindowManager.LayoutParams(
                115, 115,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        badgeParams.gravity = Gravity.TOP | Gravity.START;
        badgeParams.x = 40;
        badgeParams.y = 180;

        floatingBadgeView.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = badgeParams.x;
                        initY = badgeParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        downTime = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        badgeParams.x = initX + (int) (event.getRawX() - touchX);
                        badgeParams.y = initY + (int) (event.getRawY() - touchY);
                        windowManager.updateViewLayout(floatingBadgeView, badgeParams);
                        return true;
                    case MotionEvent.ACTION_UP:
                        float dx = Math.abs(event.getRawX() - touchX);
                        float dy = Math.abs(event.getRawY() - touchY);
                        if (dx < 15 && dy < 15 && (System.currentTimeMillis() - downTime) < 300) {
                            floatingBadgeView.setVisibility(View.GONE);
                            panelView.setVisibility(View.VISIBLE);
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(floatingBadgeView, badgeParams);
    }

    private void setupDraggableTargetDot() {
        targetDotView = new TextView(this);
        targetDotView.setText("+");
        targetDotView.setTextColor(Color.WHITE);
        targetDotView.setTextSize(18f);
        targetDotView.setGravity(Gravity.CENTER);
        updateDotAppearance();
        targetDotView.setVisibility(View.GONE);

        dotParams = new WindowManager.LayoutParams(
                115, 115,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        dotParams.gravity = Gravity.TOP | Gravity.START;
        dotParams.x = prefs.getInt("dot_x", 500);
        dotParams.y = prefs.getInt("dot_y", 400);

        targetDotView.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;
            private boolean triggeredOnMove;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (isSwiping) return false;

                if (isDotLocked) {
                    // LOCKED MODE: Slight upward flick or tap triggers instant boosted drag
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            touchX = event.getRawX();
                            touchY = event.getRawY();
                            triggeredOnMove = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            if (!triggeredOnMove && (touchY - event.getRawY()) > 12f) {
                                triggeredOnMove = true;
                                triggerDragAtDot();
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (!triggeredOnMove) {
                                triggerDragAtDot();
                            }
                            return true;
                    }
                    return false;
                }

                // UNLOCKED MODE: Drag to place on game's Fire Button
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = dotParams.x;
                        initY = dotParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        dotParams.x = initX + (int) (event.getRawX() - touchX);
                        dotParams.y = initY + (int) (event.getRawY() - touchY);
                        windowManager.updateViewLayout(targetDotView, dotParams);
                        return true;
                    case MotionEvent.ACTION_UP:
                        prefs.edit()
                                .putInt("dot_x", dotParams.x)
                                .putInt("dot_y", dotParams.y)
                                .apply();
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(targetDotView, dotParams);
    }

    private void updateDotAppearance() {
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        if (isDotLocked) {
            circle.setColor(Color.parseColor("#5500F0FF"));
            circle.setStroke(4, Color.parseColor("#FF1E2D"));
        } else {
            circle.setColor(Color.parseColor("#88FF1E2D"));
            circle.setStroke(4, Color.parseColor("#00F0FF"));
        }
        targetDotView.setBackground(circle);
    }

    private void triggerDragAtDot() {
        if (!dragHeadshotEnabled || isSwiping) return;
        DragAccessibilityService service = DragAccessibilityService.getInstance();
        if (service == null) {
            Toast.makeText(this, "Accessibility Service ON kar bro!", Toast.LENGTH_SHORT).show();
            return;
        }
        isSwiping = true;

        int[] loc = new int[2];
        targetDotView.getLocationOnScreen(loc);
        final float centerX = loc[0] + (targetDotView.getWidth() / 2f);
        final float centerY = loc[1] + (targetDotView.getHeight() / 2f);

        targetDotView.setVisibility(View.INVISIBLE);
        dotParams.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        windowManager.updateViewLayout(targetDotView, dotParams);

        mainHandler.postDelayed(() -> {
            service.performDragHeadshot(centerX, centerY, dragDistancePx, dragDurationMs);

            mainHandler.postDelayed(() -> {
                if (targetDotView != null && windowManager != null) {
                    dotParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                    try {
                        windowManager.updateViewLayout(targetDotView, dotParams);
                        if (dragHeadshotEnabled) {
                            targetDotView.setVisibility(View.VISIBLE);
                        }
                    } catch (Exception ignored) {
                    }
                }
                isSwiping = false;
            }, dragDurationMs + 45);
        }, 20);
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

        Switch swLockDot = panelView.findViewById(R.id.swLockDot);
        swLockDot.setOnCheckedChangeListener((btn, checked) -> {
            isDotLocked = checked;
            updateDotAppearance();
        });

        Switch swCrosshair = panelView.findViewById(R.id.swCrosshair);
        swCrosshair.setOnCheckedChangeListener((btn, checked) -> {
            espOverlayView.showCrosshair = checked;
            espOverlayView.postInvalidate();
        });

        SeekBar seekDragPower = panelView.findViewById(R.id.seekDragPower);
        TextView tvDragPower = panelView.findViewById(R.id.tvDragPowerVal);
        seekDragPower.setProgress((int) dragDistancePx);
        tvDragPower.setText(String.valueOf((int) dragDistancePx));
        seekDragPower.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                dragDistancePx = Math.max(100, progress);
                tvDragPower.setText(String.valueOf((int) dragDistancePx));
                prefs.edit().putFloat("drag_power", dragDistancePx).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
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

        panelView.findViewById(R.id.btnMinimize).setOnClickListener(v -> {
            panelView.setVisibility(View.GONE);
            floatingBadgeView.setVisibility(View.VISIBLE);
        });

        panelView.findViewById(R.id.btnClose).setOnClickListener(v -> stopSelf());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        mainHandler.removeCallbacksAndMessages(null);
        if (windowManager != null) {
            if (panelView != null) windowManager.removeView(panelView);
            if (floatingBadgeView != null) windowManager.removeView(floatingBadgeView);
            if (espOverlayView != null) windowManager.removeView(espOverlayView);
            if (targetDotView != null) windowManager.removeView(targetDotView);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
