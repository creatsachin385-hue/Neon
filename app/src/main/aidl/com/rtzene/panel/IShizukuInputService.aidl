package com.rtzene.panel;

interface IShizukuInputService {
    void performDragHeadshot(float startX, float startY, float dragDistancePx, int durationMs);
    void destroy();
}
