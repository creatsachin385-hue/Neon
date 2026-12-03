package com.rtzene.panel;

import android.os.RemoteException;
import java.io.IOException;
import java.util.Locale;

public class ShizukuInputService extends IShizukuInputService.Stub {

    @Override
    public void performDragHeadshot(float startX, float startY, float dragDistancePx, int durationMs) throws RemoteException {
        float endY = Math.max(0f, startY - dragDistancePx);
        String cmd = String.format(
                Locale.US,
                "input swipe %.1f %.1f %.1f %.1f %d",
                startX, startY, startX, endY, Math.max(20, durationMs)
        );
        try {
            Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd});
        } catch (IOException ignored) {
        }
    }

    @Override
    public void destroy() throws RemoteException {
        System.exit(0);
    }
}
