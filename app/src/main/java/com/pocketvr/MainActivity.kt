package com.pocketvr

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import android.opengl.GLSurfaceView

class MainActivity : Activity(), SensorEventListener {
    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: VrRenderer
    private lateinit var sensorManager: SensorManager
    private lateinit var root: LinearLayout
    private lateinit var appStrip: HorizontalScrollView
    private lateinit var status: TextView
    private var handTracker: HandTracker? = null
    private var rotation = FloatArray(16)
    private val cameraPermissionCode = 42

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager

        renderer = VrRenderer()
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF050817.toInt())
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(22, 12, 22, 8)
            setBackgroundColor(0xCC07152C.toInt())
        }
        val title = TextView(this).apply {
            text = "POCKET VR  •  CARDboard MODE"
            textSize = 16f
            setTextColor(0xFF65D9FF.toInt())
        }
        status = TextView(this).apply {
            text = "GYRO: ready  •  HANDS: waiting for camera"
            textSize = 11f
            setTextColor(0xFFB6C9E8.toInt())
            setPadding(18, 0, 0, 0)
        }
        header.addView(title)
        header.addView(status)
        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        root.addView(glView, LinearLayout.LayoutParams(-1, 0, 1f))

        appStrip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(0xEE08152B.toInt())
        }
        val appRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12, 10, 12, 10)
        }
        appStrip.addView(appRow)
        root.addView(appStrip, LinearLayout.LayoutParams(-1, 76))
        setContentView(root)

        populateApps(appRow)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startHandTracking()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), cameraPermissionCode)
        }
    }

    private fun populateApps(row: LinearLayout) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        for (info in apps) {
            val label = info.loadLabel(packageManager).toString()
            val button = Button(this).apply {
                text = label
                textSize = 11f
                isAllCaps = false
                setTextColor(0xFFFFFFFF.toInt())
                setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF12618C.toInt()))
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                    if (launch != null) startActivity(launch)
                    else Toast.makeText(this@MainActivity, "Не удалось открыть $label", Toast.LENGTH_SHORT).show()
                }
            }
            val params = LinearLayout.LayoutParams(-2, -1)
            params.setMargins(5, 0, 5, 0)
            row.addView(button, params)
        }
        if (apps.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Приложения не найдены"
                setTextColor(0xFFFFFFFF.toInt())
            }
            row.addView(empty)
        }
    }

    private fun startHandTracking() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                handTracker = HandTracker(this) { pinch ->
                    runOnUiThread {
                        if (pinch) {
                            renderer.togglePanel()
                            status.text = "GYRO: active  •  HANDS: pinch detected"
                        } else {
                            status.text = "GYRO: active  •  HANDS: tracking"
                        }
                    }
                }
                handTracker?.bind(provider, this as LifecycleOwner)
            } catch (e: Exception) {
                status.text = "HAND TRACKING: unavailable"
                Toast.makeText(this, "Камера недоступна: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == cameraPermissionCode && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startHandTracking()
        } else if (requestCode == cameraPermissionCode) {
            status.text = "HAND TRACKING: camera permission denied"
        }
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    override fun onResume() {
        super.onResume()
        if (::glView.isInitialized) glView.onResume()
        sensorManager.registerListener(this, sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR), SensorManager.SENSOR_DELAY_GAME)
    }

    override fun onPause() {
        sensorManager.unregisterListener(this)
        if (::glView.isInitialized) glView.onPause()
        super.onPause()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            renderer.setHeadRotation(rotation.clone())
        }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
