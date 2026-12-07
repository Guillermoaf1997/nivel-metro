@file:Suppress("DEPRECATION")

package com.guille.nivelmetro

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.Camera
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class MainActivity : Activity(), SensorEventListener, SurfaceHolder.Callback {

    private lateinit var sensorManager: SensorManager
    private var sensor: Sensor? = null
    private val g = FloatArray(3)
    private var hasData = false

    private lateinit var levelPage: FrameLayout
    private lateinit var measurePage: FrameLayout
    private lateinit var levelView: LevelView
    private lateinit var surface: SurfaceView
    private lateinit var tabLevel: Button
    private lateinit var tabMeasure: Button
    private lateinit var heightInput: EditText
    private lateinit var resultText: TextView
    private lateinit var infoText: TextView
    private lateinit var fixButton: Button

    private var camera: Camera? = null
    private var surfaceReady = false
    private var measuring = false

    // Calibración del nivel
    private var offX = 0f
    private var offY = 0f
    private var offEdge = 0f
    private var wasLeveled = false

    // Medición
    private var phoneHeightM = 1.5
    private var fixedDistance: Double? = null
    private var currentDistance: Double? = null

    private val prefs by lazy { getSharedPreferences("ajustes", Context.MODE_PRIVATE) }
    private val dp get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.parseColor("#1F2933")
        window.navigationBarColor = Color.parseColor("#1F2933")

        offX = prefs.getFloat("offX", 0f)
        offY = prefs.getFloat("offY", 0f)
        offEdge = prefs.getFloat("offEdge", 0f)
        phoneHeightM = prefs.getFloat("alturaMovil", 1.5f).toDouble()

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        setContentView(buildUi())
        showLevel()
    }

    // ---------- Interfaz ----------

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1F2933"))
        }
        val content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        // Página nivel
        levelPage = FrameLayout(this)
        levelView = LevelView(this)
        levelPage.addView(levelView, FrameLayout.LayoutParams(-1, -1))
        val calib = button("Calibrar (apoya en superficie plana)") { calibrate() }
        levelPage.addView(calib, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (24 * dp).toInt()
        })
        val reset = TextView(this).apply {
            text = "Borrar calibración"
            setTextColor(Color.parseColor("#9AA5B1"))
            textSize = 14f
            setPadding((12 * dp).toInt(), (8 * dp).toInt(), (12 * dp).toInt(), (8 * dp).toInt())
            setOnClickListener { offX = 0f; offY = 0f; offEdge = 0f; saveCalib(); toast("Calibración borrada") }
        }
        levelPage.addView(reset, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (84 * dp).toInt()
        })
        content.addView(levelPage, FrameLayout.LayoutParams(-1, -1))

        // Página medir
        measurePage = FrameLayout(this)
        surface = SurfaceView(this)
        surface.holder.addCallback(this)
        measurePage.addView(surface, FrameLayout.LayoutParams(-1, -1))
        measurePage.addView(CrosshairView(this), FrameLayout.LayoutParams(-1, -1))
        measurePage.addView(buildPanel(), FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        content.addView(measurePage, FrameLayout.LayoutParams(-1, -1))

        // Pestañas
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabLevel = tab("Nivel") { showLevel() }
        tabMeasure = tab("Medir") { showMeasure() }
        tabs.addView(tabLevel, LinearLayout.LayoutParams(0, (56 * dp).toInt(), 1f))
        tabs.addView(tabMeasure, LinearLayout.LayoutParams(0, (56 * dp).toInt(), 1f))
        root.addView(tabs, LinearLayout.LayoutParams(-1, -2))
        return root
    }

    private fun buildPanel(): View {
        val pad = (16 * dp).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(200, 20, 26, 32))
            setPadding(pad, pad, pad, pad)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(TextView(this).apply {
            text = "Altura del móvil (cm): "
            setTextColor(Color.WHITE); textSize = 16f
        })
        heightInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText((phoneHeightM * 100).roundToInt().toString())
            setTextColor(Color.WHITE); textSize = 18f
            minEms = 3
        }
        heightInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val cm = s?.toString()?.toDoubleOrNull() ?: return
                if (cm in 10.0..400.0) {
                    phoneHeightM = cm / 100.0
                    prefs.edit().putFloat("alturaMovil", phoneHeightM.toFloat()).apply()
                }
            }
        })
        row.addView(heightInput)
        panel.addView(row)

        resultText = TextView(this).apply {
            setTextColor(Color.parseColor("#F5B700")); textSize = 34f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        panel.addView(resultText, LinearLayout.LayoutParams(-1, -2))
        infoText = TextView(this).apply {
            setTextColor(Color.parseColor("#CBD2D9")); textSize = 14f; gravity = Gravity.CENTER
        }
        panel.addView(infoText, LinearLayout.LayoutParams(-1, -2))

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fixButton = button("Fijar distancia") { fixDistance() }
        val clear = button("Borrar") { fixedDistance = null; updateFixButton() }
        buttons.addView(fixButton, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = (8 * dp).toInt() })
        buttons.addView(clear, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(buttons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * dp).toInt() })
        return panel
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor("#1F2933"))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#F5B700")); cornerRadius = 12 * dp
        }
        setPadding((18 * dp).toInt(), 0, (18 * dp).toInt(), 0)
        setOnClickListener { onClick() }
    }

    private fun tab(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 17f
        setBackgroundColor(Color.parseColor("#323F4B"))
        setOnClickListener { onClick() }
    }

    private fun setTabs(levelActive: Boolean) {
        tabLevel.setTextColor(if (levelActive) Color.parseColor("#F5B700") else Color.parseColor("#9AA5B1"))
        tabMeasure.setTextColor(if (!levelActive) Color.parseColor("#F5B700") else Color.parseColor("#9AA5B1"))
    }

    private fun showLevel() {
        measuring = false
        levelPage.visibility = View.VISIBLE
        measurePage.visibility = View.GONE
        setTabs(true)
        closeCamera()
    }

    private fun showMeasure() {
        measuring = true
        levelPage.visibility = View.GONE
        measurePage.visibility = View.VISIBLE
        setTabs(false)
        updateFixButton()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        } else openCamera()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) openCamera()
        else toast("Sin cámara: puedes medir igual, pero sin ver dónde apuntas")
    }

    // ---------- Sensores ----------

    override fun onResume() {
        super.onResume()
        sensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        if (measuring) openCamera()
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        closeCamera()
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val a = 0.12f // filtro paso bajo
        if (!hasData) {
            for (i in 0..2) g[i] = e.values[i]; hasData = true
        } else for (i in 0..2) g[i] += a * (e.values[i] - g[i])

        if (measuring) updateMeasure() else updateLevel()
    }

    private fun norm() = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]).coerceAtLeast(0.01f)

    private fun deg(r: Double) = Math.toDegrees(r).toFloat()

    private fun rawFlatX() = deg(asin((g[0] / norm()).toDouble().coerceIn(-1.0, 1.0)))
    private fun rawFlatY() = deg(asin((g[1] / norm()).toDouble().coerceIn(-1.0, 1.0)))
    private fun rawEdge(): Float {
        val a = deg(atan2(g[0].toDouble(), g[1].toDouble()))
        return a - (a / 90f).roundToInt() * 90f
    }

    private fun isFlat() = abs(g[2]) / norm() > 0.8f

    private fun updateLevel() {
        val flat = isFlat()
        levelView.flat = flat
        val leveled: Boolean
        if (flat) {
            levelView.angleX = rawFlatX() - offX
            levelView.angleY = rawFlatY() - offY
            leveled = abs(levelView.angleX) < 0.3f && abs(levelView.angleY) < 0.3f
        } else {
            levelView.angleEdge = rawEdge() - offEdge
            leveled = abs(levelView.angleEdge) < 0.3f
        }
        levelView.leveled = leveled
        if (leveled && !wasLeveled) vibrate()
        wasLeveled = leveled
        levelView.invalidate()
    }

    private fun calibrate() {
        if (isFlat()) { offX = rawFlatX(); offY = rawFlatY() } else offEdge = rawEdge()
        saveCalib()
        toast("Calibrado")
    }

    private fun saveCalib() {
        prefs.edit().putFloat("offX", offX).putFloat("offY", offY).putFloat("offEdge", offEdge).apply()
    }

    // ---------- Medición por trigonometría ----------
    // La cámara trasera mira hacia -Z del móvil. El ángulo entre esa dirección y la
    // vertical hacia abajo es θ = acos(gz/|g|). Distancia horizontal = h · tan(θ).

    private fun updateMeasure() {
        val theta = acos((g[2] / norm()).toDouble().coerceIn(-1.0, 1.0)) // rad, 0 = mirando al suelo
        val thetaDeg = Math.toDegrees(theta)
        val h = phoneHeightM
        val fixed = fixedDistance

        if (fixed == null) {
            if (thetaDeg >= 88.0) {
                currentDistance = null
                resultText.text = "—"
                infoText.text = "Apunta con la cruz a la BASE del objeto (donde toca el suelo)"
            } else {
                val d = h * tan(theta)
                currentDistance = d
                resultText.text = fmt(d)
                infoText.text = "Distancia en el suelo · inclinación %.1f° bajo la horizontal".format(90 - thetaDeg)
            }
        } else {
            // Altura del objeto: apunta a la parte de arriba
            val alpha = theta - Math.PI / 2 // ángulo sobre la horizontal (negativo si mira abajo)
            val objH = h + fixed * tan(alpha)
            resultText.text = if (abs(cos(alpha)) < 0.02 || objH < 0) "—" else "Alto: " + fmt(objH)
            infoText.text = "Distancia fijada %s · apunta a la PARTE DE ARRIBA del objeto · %.1f°"
                .format(fmt(fixed), Math.toDegrees(alpha))
        }
    }

    private fun fixDistance() {
        val d = currentDistance
        if (d == null) { toast("Primero apunta a la base del objeto"); return }
        fixedDistance = d
        vibrate()
        updateFixButton()
    }

    private fun updateFixButton() {
        fixButton.text = if (fixedDistance == null) "Fijar distancia" else "Distancia fijada ✓"
        fixButton.isEnabled = fixedDistance == null
    }

    private fun fmt(m: Double) = if (m < 1) "%.0f cm".format(m * 100) else "%.2f m".format(m)

    // ---------- Cámara ----------

    override fun surfaceCreated(h: SurfaceHolder) { surfaceReady = true; if (measuring) openCamera() }
    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {}
    override fun surfaceDestroyed(h: SurfaceHolder) { surfaceReady = false; closeCamera() }

    private fun openCamera() {
        if (camera != null || !surfaceReady) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        try {
            val cam = Camera.open() ?: return
            cam.setDisplayOrientation(90)
            val p = cam.parameters
            if (p.supportedFocusModes?.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) == true) {
                p.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                cam.parameters = p
            }
            cam.setPreviewDisplay(surface.holder)
            cam.startPreview()
            camera = cam
        } catch (e: Exception) {
            toast("No se pudo abrir la cámara")
        }
    }

    private fun closeCamera() {
        camera?.let {
            try { it.stopPreview() } catch (_: Exception) {}
            it.release()
        }
        camera = null
    }

    // ---------- Utilidades ----------

    private fun vibrate() {
        val v = getSystemService(VIBRATOR_SERVICE) as? Vibrator ?: return
        v.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
