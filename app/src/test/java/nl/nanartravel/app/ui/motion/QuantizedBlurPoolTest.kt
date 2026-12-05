package nl.nanartravel.app.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuantizedBlurPoolTest {

    @Test
    fun bucketForQuantizesIntoBoundedStepsAndZeroWhenSharp() {
        assertEquals(0, QuantizedBlurMath.bucketFor(0f))
        assertEquals(0, QuantizedBlurMath.bucketFor(0.49f))
        assertEquals(1, QuantizedBlurMath.bucketFor(0.5f))
        assertEquals(QuantizedBlurMath.STEPS, QuantizedBlurMath.bucketFor(10f))
        assertEquals(QuantizedBlurMath.STEPS, QuantizedBlurMath.bucketFor(25f))
        for (i in 0..100) {
            val b = QuantizedBlurMath.bucketFor(i * 0.1f, 10f)
            assertTrue("bucket stays in 0..STEPS", b in 0..QuantizedBlurMath.STEPS)
        }
    }

    @Test
    fun openingAndClosingBlurCurvesClearBeforeRestAndPeakAtOrigin() {
        assertEquals(10f, QuantizedBlurMath.openingBlurDp(0f, 10f), 0.001f)
        val midOpen = QuantizedBlurMath.openingBlurDp(0.5f, 10f)
        assertTrue("mid-open blur is visibly active ($midOpen)", midOpen in 2.5f..5.0f)
        val lateOpen = QuantizedBlurMath.openingBlurDp(0.75f, 10f)
        assertTrue("optical focus-in stays visible through p=0.75 ($lateOpen)", lateOpen > 0.9f)
        assertEquals(0f, QuantizedBlurMath.openingBlurDp(0.94f, 10f), 0.001f)
        assertEquals(0f, QuantizedBlurMath.openingBlurDp(1f, 10f), 0.001f)

        assertEquals(7f, QuantizedBlurMath.closingBlurDp(0f, 7f), 0.001f)
        assertTrue("mid-close softly un-focuses", QuantizedBlurMath.closingBlurDp(0.55f, 7f) > 1.5f)
        assertTrue("closing starts un-focusing by p=0.80", QuantizedBlurMath.closingBlurDp(0.80f, 7f) >= 0.5f)
        assertEquals(0f, QuantizedBlurMath.closingBlurDp(0.95f, 7f), 0.001f)
        assertEquals(0f, QuantizedBlurMath.closingBlurDp(1f, 7f), 0.001f)
    }

    @Test
    fun radiusDpForBucketIsMonotonic() {
        var prev = 0f
        assertEquals(0f, QuantizedBlurMath.radiusDpForBucket(0, 10f), 0.001f)
        for (bucket in 1..QuantizedBlurMath.STEPS) {
            val r = QuantizedBlurMath.radiusDpForBucket(bucket, 10f)
            assertTrue("bucket $bucket radius ($r) > prev ($prev)", r > prev)
            prev = r
        }
        assertEquals(10f, prev, 0.001f)
    }
}
