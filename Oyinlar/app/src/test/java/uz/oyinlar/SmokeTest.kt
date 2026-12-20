package uz.oyinlar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class SmokeTest {
    private fun touch(v: View, x: Float, y: Float, action: Int) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, action, x, y, 0))
    }

    @Test fun runnerStartsAndRuns() {
        val ctl = Robolectric.buildActivity(RunnerActivity::class.java).setup(); val a = ctl.get()
        val v = a.window.decorView.findViewById<View>(android.R.id.content).let { (it as android.view.ViewGroup).getChildAt(0) }
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1080, 2340)
        val bmp = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        v.draw(cv)
        touch(v, 500f, 1000f, MotionEvent.ACTION_DOWN); touch(v, 500f, 1000f, MotionEvent.ACTION_UP) // start
        for (i in 0 until 2000) {
            if (i % 40 == 0) { // random swipes
                touch(v, 500f, 1000f, MotionEvent.ACTION_DOWN)
                val (dx, dy) = listOf(300f to 0f, -300f to 0f, 0f to -300f, 0f to 300f)[(i / 40) % 4]
                touch(v, 500f + dx, 1000f + dy, MotionEvent.ACTION_MOVE)
                touch(v, 500f + dx, 1000f + dy, MotionEvent.ACTION_UP)
            }
            if (i % 300 == 299) { touch(v, 500f, 1000f, MotionEvent.ACTION_DOWN); touch(v, 500f, 1000f, MotionEvent.ACTION_UP) } // restart after crash
            Thread.sleep(0, 1); SystemClock.sleep(16)
            v.draw(cv)
        }
        ctl.pause()
        v.draw(cv)
        assertTrue(true)
    }

    @Test fun otherScreensOpen() {
        Robolectric.buildActivity(MainActivity::class.java).setup()
        Robolectric.buildActivity(MathActivity::class.java).setup()
        Robolectric.buildActivity(WordActivity::class.java).setup()
        Robolectric.buildActivity(MemoryActivity::class.java).setup()
    }
}
