package com.za.facestudio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

class GLView(c: Context, val r: ZaRenderer) : GLSurfaceView(c) {
    private var lx = 0f; private var ly = 0f
    private val sd = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean { r.dist = (r.dist / d.scaleFactor).coerceIn(2f, 9f); requestRender(); return true }
    })
    init { setEGLContextClientVersion(2); setRenderer(r); renderMode = RENDERMODE_WHEN_DIRTY }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        sd.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> { lx = e.x; ly = e.y }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount == 1 && !sd.isInProgress) {
                    r.yaw += (e.x - lx) * .5f; r.pitch = (r.pitch + (e.y - ly) * .5f).coerceIn(-80f, 80f); requestRender()
                }
                lx = e.x; ly = e.y
            }
        }
        return true
    }
}

class MainActivity : ComponentActivity() {
    private val P = Params()
    private val vis = ConcurrentHashMap<String, Boolean>()
    private lateinit var rd: ZaRenderer
    private lateinit var gl: GLView
    private lateinit var img: ImageView
    private var bmp: Bitmap? = null
    private val syncs = ArrayList<() -> Unit>()
    private val cbs = HashMap<String, CheckBox>()
    private val labels = linkedMapOf("Face" to "Rosto", "Hair" to "Cabelo", "Beard" to "Barba", "Mustache" to "Bigode",
        "Eyes" to "Olhos", "Eyebrows" to "Sobrancelhas", "Neck" to "Pescoço", "Ears" to "Orelhas")

    private val pick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) loadPhoto(uri) else t("Nenhuma foto selecionada.")
    }
    private val saveL = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) saveTo(uri) }
    private val openL = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) openFrom(uri) }

    private fun t(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun changed() { rd.rebuild(); gl.requestRender() }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        for (g in labels.keys) vis[g] = true
        rd = ZaRenderer(P, vis); rd.rebuild(); gl = GLView(this, rd)
        val dp = resources.displayMetrics.density
        fun btn(txt: String, f: () -> Unit) = Button(this).apply { text = txt; isAllCaps = false; setOnClickListener { f() } }
        val bar = LinearLayout(this).apply {
            addView(btn("Importar foto") { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            addView(btn("Criar cabeça 3D") { createHead() })
            addView(btn("Frente") { rd.yaw = 0f; rd.pitch = 0f; rd.dist = 5.2f; gl.requestRender() })
            addView(btn("Salvar") { saveL.launch("jogador.zapes.json") })
            addView(btn("Abrir") { openL.launch(arrayOf("*/*")) })
            addView(btn("Exportar") { exportObj() })
        }
        img = ImageView(this).apply { visibility = View.GONE; scaleType = ImageView.ScaleType.FIT_CENTER }
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((8 * dp).toInt(), 0, (8 * dp).toInt(), (8 * dp).toInt()) }
        val grid = GridLayout(this).apply { columnCount = 3 }
        for ((g, lb) in labels) {
            val cb = CheckBox(this).apply { text = lb; isChecked = true; setOnCheckedChangeListener { _, c -> vis[g] = c; gl.requestRender() } }
            cbs[g] = cb; grid.addView(cb)
        }
        panel.addView(grid)
        fun spin(label: String, items: List<String>, get: () -> Int, set: (Int) -> Unit) {
            val sp = Spinner(this)
            sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items); sp.setSelection(get())
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: AdapterView<*>?, v: View?, pos: Int, id: Long) { if (pos != get()) { set(pos); changed() } }
                override fun onNothingSelected(a: AdapterView<*>?) {}
            }
            syncs += { sp.setSelection(get()) }
            panel.addView(TextView(this).apply { text = label }); panel.addView(sp)
        }
        fun slider(label: String, mn: Float, mx: Float, get: () -> Float, set: (Float) -> Unit) {
            val sb = SeekBar(this).apply {
                max = 100; progress = ((get() - mn) / (mx - mn) * 100).toInt()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { if (u) { set(mn + (mx - mn) * p / 100f); changed() } }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            syncs += { sb.progress = ((get() - mn) / (mx - mn) * 100).toInt() }
            panel.addView(TextView(this).apply { text = label }); panel.addView(sb)
        }
        spin("Cabelo", listOf("Careca", "Raspado", "Curto", "Volumoso"), { P.hairStyle }, { P.hairStyle = it })
        spin("Barba", listOf("Nenhuma", "Curta", "Cheia"), { P.beardStyle }, { P.beardStyle = it })
        slider("Largura da cabeça", .75f, 1.3f, { P.w }, { P.w = it })
        slider("Altura da cabeça", .85f, 1.35f, { P.h }, { P.h = it })
        slider("Profundidade", .8f, 1.25f, { P.d }, { P.d = it })
        slider("Mandíbula", .6f, 1.05f, { P.jaw }, { P.jaw = it })
        slider("Queixo", -.1f, .3f, { P.chin }, { P.chin = it })
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(HorizontalScrollView(this@MainActivity).apply { addView(bar) })
            addView(img, LinearLayout.LayoutParams(-1, (110 * dp).toInt()))
            addView(gl, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(ScrollView(this@MainActivity).apply { addView(panel) }, LinearLayout.LayoutParams(-1, (210 * dp).toInt()))
        }
        setContentView(root)
    }

    override fun onResume() { super.onResume(); gl.onResume() }
    override fun onPause() { super.onPause(); gl.onPause() }

    private fun loadPhoto(uri: Uri) {
        try {
            val src = ImageDecoder.createSource(contentResolver, uri)
            val b = ImageDecoder.decodeBitmap(src) { d, info, _ ->
                val sc = 512f / max(info.size.width, info.size.height)
                if (sc < 1f) d.setTargetSize((info.size.width * sc).toInt(), (info.size.height * sc).toInt())
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            setPhoto(b); t("Foto carregada. Toque em Criar cabeça 3D.")
        } catch (e: Exception) { t("Erro ao ler a foto: " + e.message) }
    }

    private fun setPhoto(b: Bitmap) { bmp = b; img.setImageBitmap(b); img.visibility = View.VISIBLE }

    private fun avg(s: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Int {
        var r = 0; var g = 0; var b = 0; var n = 0
        for (y in y0 until y1) for (x in x0 until x1) { val c = s.getPixel(x, y); r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++ }
        return Color.rgb(r / n, g / n, b / n)
    }

    private fun createHead() {
        val b = bmp ?: run { t("Importe uma foto primeiro."); return }
        val s = Bitmap.createScaledBitmap(b, 64, 64, true)
        P.skin = avg(s, 26, 28, 38, 38); P.hair = avg(s, 24, 3, 40, 9)
        P.brow = Color.rgb((Color.red(P.hair) * .7f).toInt(), (Color.green(P.hair) * .7f).toInt(), (Color.blue(P.hair) * .7f).toInt())
        P.photo = true; rd.setPhoto(b); rd.yaw = 0f; rd.pitch = 0f; changed()
        t("Cabeça criada com geometria estimada: cor da pele e do cabelo tirados da foto, rosto projetado só de frente. Sem pontos faciais.")
    }

    private fun saveTo(uri: Uri) {
        try {
            val o = JSONObject().put("app", "ZAFaceStudio").put("v", 1)
                .put("w", P.w.toDouble()).put("h", P.h.toDouble()).put("d", P.d.toDouble()).put("jaw", P.jaw.toDouble()).put("chin", P.chin.toDouble())
                .put("skin", P.skin).put("hair", P.hair).put("brow", P.brow).put("iris", P.iris)
                .put("hairStyle", P.hairStyle).put("beardStyle", P.beardStyle).put("photo", P.photo)
            val v = JSONObject(); for ((k, x) in vis) v.put(k, x); o.put("vis", v)
            bmp?.let { val bo = ByteArrayOutputStream(); it.compress(Bitmap.CompressFormat.JPEG, 85, bo); o.put("photoB64", Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)) }
            contentResolver.openOutputStream(uri)?.use { it.write(o.toString().toByteArray()) }
            t("Projeto salvo.")
        } catch (e: Exception) { t("Erro ao salvar: " + e.message) }
    }

    private fun openFrom(uri: Uri) {
        try {
            val txt = contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            val o = JSONObject(txt)
            if (o.optString("app") != "ZAFaceStudio") { t("Este arquivo não é um projeto do ZA Face Studio."); return }
            P.w = o.getDouble("w").toFloat(); P.h = o.getDouble("h").toFloat(); P.d = o.getDouble("d").toFloat()
            P.jaw = o.getDouble("jaw").toFloat(); P.chin = o.getDouble("chin").toFloat()
            P.skin = o.getInt("skin"); P.hair = o.getInt("hair"); P.brow = o.getInt("brow"); P.iris = o.getInt("iris")
            P.hairStyle = o.getInt("hairStyle"); P.beardStyle = o.getInt("beardStyle"); P.photo = o.getBoolean("photo")
            val v = o.getJSONObject("vis"); for (g in labels.keys) { val on = v.optBoolean(g, true); vis[g] = on; cbs[g]?.isChecked = on }
            if (o.has("photoB64")) {
                val raw = Base64.decode(o.getString("photoB64"), Base64.DEFAULT)
                val b = BitmapFactory.decodeByteArray(raw, 0, raw.size)
                if (b != null) { setPhoto(b); if (P.photo) rd.setPhoto(b) }
            }
            syncs.forEach { it() }; changed(); t("Projeto aberto.")
        } catch (e: Exception) { t("Erro ao abrir: " + e.message) }
    }

    private fun exportObj() {
        val dir = "Download/ZAFaceStudio/" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        var n = 0
        try {
            for ((g, ms) in rd.meshes.groupBy { it.group }) {
                if (!ms.any { rd.shown(it) }) continue
                val sb = StringBuilder(); var off = 1
                for (m in ms) {
                    sb.append("o ").append(m.name).append('\n')
                    for (i in 0 until m.n) sb.append(String.format(Locale.US, "v %.5f %.5f %.5f\n", m.pos[i * 3], m.pos[i * 3 + 1], m.pos[i * 3 + 2]))
                    for (i in 0 until m.n) sb.append(String.format(Locale.US, "vn %.4f %.4f %.4f\n", m.nor[i * 3], m.nor[i * 3 + 1], m.nor[i * 3 + 2]))
                    var i = 0
                    while (i < m.count) {
                        val a = (m.indices[i].toInt() and 0xFFFF) + off; val b = (m.indices[i + 1].toInt() and 0xFFFF) + off; val c = (m.indices[i + 2].toInt() and 0xFFFF) + off
                        sb.append("f $a//$a $b//$b $c//$c\n"); i += 3
                    }
                    off += m.n
                }
                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$g.obj"); put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream"); put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
                }
                val u = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: continue
                contentResolver.openOutputStream(u)?.use { it.write(sb.toString().toByteArray()) }; n++
            }
            t("$n componentes exportados (OBJ) em $dir")
        } catch (e: Exception) { t("Erro ao exportar: " + e.message) }
    }
}
