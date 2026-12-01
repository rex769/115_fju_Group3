package com.example.smartfridge

import com.example.smartfridge.ui.Motion
import org.junit.Assert.assertEquals
import org.junit.Test

class MotionTest {
    /** 兩段接起來的 Overshoot 要在起點、峰值、終點都和 Jitter 編輯器一致，而且接縫連續。 */
    @Test fun overshootMatchesJitterPreset() {
        val e = Motion.Overshoot
        assertEquals(0f, e.transform(0f), 1e-4f)
        assertEquals(1.2f, e.transform(0.25f), 1e-3f)
        assertEquals(1f, e.transform(1f), 1e-4f)
        assertEquals(e.transform(0.2499f), e.transform(0.2501f), 1e-2f)
        val peak = (0..1000).maxOf { e.transform(it / 1000f) }
        assertEquals(1.2f, peak, 1e-3f)
        assertEquals(1.125f, (0..1000).maxOf { Motion.SoftOvershoot.transform(it / 1000f) }, 1e-3f)
    }

    /** Impulse：先退到 -0.05（17% 時）再到 1，中間不能跳。 */
    @Test fun impulseDipsThenFinishes() {
        val e = Motion.Impulse
        assertEquals(-0.05f, (0..1000).minOf { e.transform(it / 1000f) }, 1e-3f)
        assertEquals(-0.05f, e.transform(0.17f), 1e-3f)
        assertEquals(1f, e.transform(1f), 1e-4f)
        assertEquals(e.transform(0.1699f), e.transform(0.1701f), 1e-2f)
    }
}
