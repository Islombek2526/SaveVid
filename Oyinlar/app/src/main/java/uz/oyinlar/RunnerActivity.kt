package uz.oyinlar

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager

class RunnerActivity : Activity() {
    private lateinit var view: RunnerView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        view = RunnerView(this)
        setContentView(view)
    }
    override fun onPause() { super.onPause(); view.pause() }
}
