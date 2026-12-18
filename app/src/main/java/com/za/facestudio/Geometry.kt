package com.za.facestudio

import android.graphics.Color
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.reflect.KMutableProperty0

const val PIf = 3.1415927f

class Params {
    var w = 1f; var h = 1f; var d = 1f; var jaw = .93f; var chin = 1f
    var eyeSize = 1f; var eyeOpen = .55f; var eyeSpace = 1f
    var eyeY = 0f
    var noseProj = 1f; var noseWidth = 1f; var noseLength = 1f; var mouthW = 1f; var lips = 1f
    var mouthY = 0f
    var forehead = 1f; var cheeks = 1f; var ears = 1f; var hairVol = 1f; var beardSize = 1f

    // Aliases compatíveis com os nomes usados pela interface da versão anterior.
    var cheek: Float
        get() = cheeks
        set(value) { cheeks = value }
    var eyeGap: Float
        get() = eyeSpace
        set(value) { eyeSpace = value }
    var noseW: Float
        get() = noseWidth
        set(value) { noseWidth = value }
    var noseL: Float
        get() = noseLength
        set(value) { noseLength = value }
    var noseP: Float
        get() = noseProj
        set(value) { noseProj = value }
    var lipFull: Float
        get() = lips
        set(value) { lips = value }
    var earSize: Float
        get() = ears
        set(value) { ears = value }
    var skin = 0xFF86573F.toInt(); var hair = 0xFF15110E.toInt(); var brow = 0xFF1B130F.toInt(); var iris = 0xFF3B2416.toInt()
    var hairStyle = 2; var beardStyle = 1; var photo = false
    fun props(): List<Pair<String, KMutableProperty0<Float>>> = listOf(
        "w" to this::w, "h" to this::h, "d" to this::d, "jaw" to this::jaw, "chin" to this::chin,
        "eyeSize" to this::eyeSize, "eyeOpen" to this::eyeOpen, "eyeSpace" to this::eyeSpace, "eyeY" to this::eyeY,
        "noseProj" to this::noseProj, "noseWidth" to this::noseWidth, "noseLength" to this::noseLength, "mouthW" to this::mouthW, "lips" to this::lips, "mouthY" to this::mouthY,
        "forehead" to this::forehead, "cheeks" to this::cheeks, "ears" to this::ears, "hairVol" to this::hairVol, "beardSize" to this::beardSize)
}

class Mesh(val name: String, val group: String, val pos: FloatArray, val nor: FloatArray, col: FloatArray, val indices: ShortArray, val shine: Float) {
    val n = pos.size / 3
    val count = indices.size
    val vb = ByteBuffer.allocateDirect(n * 36).order(ByteOrder.nativeOrder()).asFloatBuffer()
    val ib = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
    init {
        for (i in 0 until n) {
            for (k in 0..2) vb.put(pos[i * 3 + k])
            for (k in 0..2) vb.put(nor[i * 3 + k])
            for (k in 0..2) vb.put(col[i * 3 + k])
        }
        vb.position(0); ib.put(indices); ib.position(0)
    }
}

class Geo(val p: FloatArray, var idx: ShortArray) {
    val u: FloatArray = p.copyOf()
    var ws = 0; var hs = 0; var seam = false; var poleTop = false; var poleBot = false
}

private fun ss(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
private fun gs(x: Float, y: Float, cx: Float, cy: Float, sx: Float, sy: Float): Float { val a = (x - cx) / sx; val b = (y - cy) / sy; return exp(-(a * a + b * b)) }
private fun curl(x: Float, y: Float, z: Float): Float = (sin(28f * x + 7f * y) + sin(31f * y + 5f * z) + sin(27f * z + 9f * x)) / 3f
private fun rgb(base: Int, f: Float, dr: Float = 0f): Int = Color.rgb(
    (Color.red(base) * f + dr).toInt().coerceIn(0, 255), (Color.green(base) * f).toInt().coerceIn(0, 255), (Color.blue(base) * f).toInt().coerceIn(0, 255))
private fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
    (Color.red(a) * (1 - t) + Color.red(b) * t).toInt(), (Color.green(a) * (1 - t) + Color.green(b) * t).toInt(), (Color.blue(a) * (1 - t) + Color.blue(b) * t).toInt())

private fun sphere(ws: Int, hs: Int, ps: Float, pl: Float, ts: Float, tl: Float): Geo {
    val p = FloatArray((ws + 1) * (hs + 1) * 3); var k = 0
    for (iy in 0..hs) {
        val th = ts + iy.toFloat() / hs * tl
        for (ix in 0..ws) {
            val ph = ps + ix.toFloat() / ws * pl
            p[k++] = -cos(ph) * sin(th); p[k++] = cos(th); p[k++] = sin(ph) * sin(th)
        }
    }
    val idx = ShortArray(ws * hs * 6); var j = 0
    for (iy in 0 until hs) for (ix in 0 until ws) {
        val a = iy * (ws + 1) + ix; val b = a + 1; val c = a + ws + 1; val d = c + 1
        idx[j++] = a.toShort(); idx[j++] = c.toShort(); idx[j++] = b.toShort()
        idx[j++] = b.toShort(); idx[j++] = c.toShort(); idx[j++] = d.toShort()
    }
    val g = Geo(p, idx); g.ws = ws; g.hs = hs
    g.seam = pl >= 2 * PIf - 1e-3f; g.poleTop = ts <= 1e-3f; g.poleBot = ts + tl >= PIf - 1e-3f
    return g
}

private fun tube(rings: List<FloatArray>, seg: Int): Geo {
    val p = FloatArray(rings.size * (seg + 1) * 3); var k = 0
    for (r in rings) for (s in 0..seg) { val a = s.toFloat() / seg * 2 * PIf; p[k++] = cos(a) * r[1]; p[k++] = r[0]; p[k++] = sin(a) * r[2] }
    val idx = ShortArray((rings.size - 1) * seg * 6); var j = 0
    for (i in 0 until rings.size - 1) for (s in 0 until seg) {
        val a = i * (seg + 1) + s; val b = a + 1; val c = a + seg + 1; val d = c + 1
        idx[j++] = a.toShort(); idx[j++] = b.toShort(); idx[j++] = c.toShort()
        idx[j++] = b.toShort(); idx[j++] = d.toShort(); idx[j++] = c.toShort()
    }
    val g = Geo(p, idx); g.ws = seg; g.hs = rings.size - 1; g.seam = true
    return g
}

private fun filterTris(g: Geo, keep: (Float, Float, Float) -> Boolean) {
    val out = ArrayList<Short>(); var i = 0
    while (i < g.idx.size) {
        var ok = true
        for (k in 0..2) { val v = g.idx[i + k].toInt() * 3; if (!keep(g.u[v], g.u[v + 1], g.u[v + 2])) ok = false }
        if (ok) { out.add(g.idx[i]); out.add(g.idx[i + 1]); out.add(g.idx[i + 2]) }
        i += 3
    }
    g.idx = out.toShortArray()
}

// Relevo anatômico do rosto (coordenadas da esfera unitária; y: -1 queixo ... +1 topo; z>0 frente)
private fun relief(x: Float, y: Float, q: Params): Float {
    val ax = abs(x); val n = q.noseProj; val nw = q.noseWidth; val es = q.eyeSize
    val noseY = y / q.noseLength.coerceIn(.65f, 1.5f)
    val mouthY = y - q.mouthY
    var z = 0f
    z += .05f * q.forehead * gs(x, y, 0f, .42f, .5f, .22f)                                  // testa
    z += .05f * q.forehead * gs(ax, y, .27f, .15f, .24f, .055f)                             // arco das sobrancelhas
    z -= .045f * gs(ax, y, .37f * q.eyeSpace, q.eyeY, .15f * es, .085f * es)                    // órbitas
    z += .09f * n * exp(-(x / (.08f * nw)).pow(2)) * exp(-((noseY + .1f) / .2f).pow(2))         // dorso do nariz
    z += .13f * n * gs(x, noseY, 0f, -.3f, .1f * nw, .08f)                                      // ponta do nariz
    z += .07f * n * gs(ax, noseY, .2f * nw, -.33f, .07f * nw, .065f)                            // asas do nariz
    z -= .04f * n * gs(ax, noseY, .1f * nw, -.385f, .04f, .03f)                                 // narinas
    z += .07f * q.cheeks * gs(ax, y, .45f, -.22f, .22f, .17f)                              // bochechas
    z += .04f * q.cheeks * gs(ax, y, .55f, -.06f, .14f, .09f)                               // maçãs do rosto
    z += .06f * gs(x, mouthY, 0f, -.58f, .32f, .2f)                                              // região da boca
    z -= .02f * gs(ax, mouthY, .3f * q.mouthW, -.6f, .05f, .05f)                                 // cantos da boca
    z += .07f * q.chin * gs(x, y, 0f, -.84f, .2f, .14f)                                     // queixo
    z -= .02f * gs(ax, y, .3f, -.42f, .05f, .15f)                                           // sulco nasolabial
    z -= .03f * gs(ax, y, .75f, .3f, .15f, .2f)                                             // têmporas
    return z
}

private fun shape(ux: Float, uy: Float, uz: Float, q: Params, feat: Boolean, o: FloatArray) {
    var x = ux; var z = uz
    val t = (-uy - .1f).coerceIn(0f, 1f); val sm = t * t * (3 - 2 * t)
    x *= 1 - (1 - q.jaw) * sm - .06f * sm
    // Transição mais gradual entre bochechas, mandíbula e queixo.
    val cheekBand = exp(-((uy + .18f) / .24f).pow(2))
    val jawBand = exp(-((uy + .62f) / .28f).pow(2))
    x *= 1f + .025f * q.cheeks * cheekBand - .018f * jawBand
    if (uy > 0) x *= 1 + .03f * uy
    if (z < 0) z *= 1.1f
    if (z > 0) {
        z -= .08f * x * x
        if (feat) {
            z += relief(x, uy, q)
            // Suaviza a transição do focinho para o queixo sem achatar o rosto.
            z += .018f * gs(x, uy, 0f, -.72f, .25f, .16f) * q.chin
        }
    }
    o[0] = x * .85f * q.w; o[1] = uy * 1.08f * q.h; o[2] = z * .95f * q.d
}

private fun deform(g: Geo, q: Params, grow: (Float, Float, Float) -> Float, feat: Boolean) {
    val o = FloatArray(3)
    for (i in 0 until g.p.size / 3) {
        val x = g.u[i * 3]; val y = g.u[i * 3 + 1]; val z = g.u[i * 3 + 2]
        shape(x, y, z, q, feat, o); val gr = grow(x, y, z)
        g.p[i * 3] = o[0] * gr; g.p[i * 3 + 1] = o[1] * gr; g.p[i * 3 + 2] = o[2] * gr
    }
}

private fun onFace(ux: Float, uy: Float, q: Params): FloatArray {
    val o = FloatArray(3); shape(ux, uy, sqrt(max(0f, 1 - ux * ux - uy * uy)), q, true, o); return o
}

private fun xf(sx: Float, sy: Float, sz: Float, rx: Float, ry: Float, rz: Float, tx: Float, ty: Float, tz: Float,
               pre: ((FloatArray) -> Unit)? = null): (FloatArray) -> Unit = { p ->
    val a = cos(rx); val b = sin(rx); val c = cos(ry); val d = sin(ry); val e = cos(rz); val f = sin(rz)
    val v = FloatArray(3)
    for (i in 0 until p.size / 3) {
        v[0] = p[i * 3] * sx; v[1] = p[i * 3 + 1] * sy; v[2] = p[i * 3 + 2] * sz
        pre?.invoke(v)
        val y = v[1] * a - v[2] * b; val z = v[1] * b + v[2] * a; val x = v[0]
        val x2 = x * c + z * d; val z2 = -x * d + z * c
        val x3 = x2 * e - y * f; val y3 = x2 * f + y * e
        p[i * 3] = x3 + tx; p[i * 3 + 1] = y3 + ty; p[i * 3 + 2] = z2 + tz
    }
}

private fun normals(g: Geo): FloatArray {
    val p = g.p; val idx = g.idx; val n = FloatArray(p.size); var i = 0
    while (i < idx.size) {
        val a = idx[i].toInt() * 3; val b = idx[i + 1].toInt() * 3; val c = idx[i + 2].toInt() * 3
        val ux = p[b] - p[a]; val uy = p[b + 1] - p[a + 1]; val uz = p[b + 2] - p[a + 2]
        val vx = p[c] - p[a]; val vy = p[c + 1] - p[a + 1]; val vz = p[c + 2] - p[a + 2]
        val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
        for (k in intArrayOf(a, b, c)) { n[k] += nx; n[k + 1] += ny; n[k + 2] += nz }
        i += 3
    }
    val w1 = g.ws + 1
    if (g.seam) for (iy in 0..g.hs) {
        val a = iy * w1 * 3; val b = (iy * w1 + g.ws) * 3
        for (c in 0..2) { val s = n[a + c] + n[b + c]; n[a + c] = s; n[b + c] = s }
    }
    fun pole(iy: Int) {
        var sx = 0f; var sy = 0f; var sz = 0f
        for (ix in 0..g.ws) { val v = (iy * w1 + ix) * 3; sx += n[v]; sy += n[v + 1]; sz += n[v + 2] }
        for (ix in 0..g.ws) { val v = (iy * w1 + ix) * 3; n[v] = sx; n[v + 1] = sy; n[v + 2] = sz }
    }
    if (g.poleTop) pole(0)
    if (g.poleBot) pole(g.hs)
    for (v in 0 until p.size / 3) {
        val l = sqrt(n[v * 3] * n[v * 3] + n[v * 3 + 1] * n[v * 3 + 1] + n[v * 3 + 2] * n[v * 3 + 2])
        if (l < 1e-9f) { n[v * 3 + 1] = 1f } else { n[v * 3] /= l; n[v * 3 + 1] /= l; n[v * 3 + 2] /= l }
    }
    return n
}

private fun mk(name: String, group: String, g: Geo, tr: (FloatArray) -> Unit, shine: Float, col: (Float, Float, Float) -> Int): Mesh {
    tr(g.p)
    val n = normals(g); val c = FloatArray(g.p.size)
    for (v in 0 until g.p.size / 3) {
        val k = col(g.u[v * 3], g.u[v * 3 + 1], g.u[v * 3 + 2])
        c[v * 3] = Color.red(k) / 255f; c[v * 3 + 1] = Color.green(k) / 255f; c[v * 3 + 2] = Color.blue(k) / 255f
    }
    return Mesh(name, group, g.p, n, c, g.idx, shine)
}

fun buildAll(q: Params): List<Mesh> {
    val out = ArrayList<Mesh>()
    val none: (FloatArray) -> Unit = {}
    val sx = .85f * q.w
    val one = { _: Float, _: Float, _: Float -> 1f }

    // ---- Rosto: esfera de alta resolução esculpida com relevo anatômico + sombreamento de oclusão
    val face = sphere(96, 72, 0f, 2 * PIf, 0f, PIf); deform(face, q, one, true)
    out += mk("Face_Mesh", "Face", face, none, .3f) { x, y, z ->
        val ax = abs(x); var ao = 1f
        ao -= .30f * gs(ax, y, .37f * q.eyeSpace, 0f, .15f, .09f)
        ao -= .22f * gs(ax, y, .20f, -.34f, .07f, .07f)
        ao -= .35f * gs(x, y, 0f, -.43f, .12f, .04f)
        ao -= .25f * gs(x, y, 0f, -.72f, .22f, .05f)
        ao -= .15f * gs(ax, y, .78f, .05f, .1f, .4f)
        ao += .05f * gs(x, y, 0f, -.15f, .06f, .2f) + .04f * gs(x, y, 0f, .45f, .35f, .15f)
        if (z < 0) ao *= .93f
        ao += .02f * sin(x * 57f + y * 31f) * sin(z * 47f + y * 23f)
        rgb(q.skin, ao, 14f * gs(ax, y, .45f, -.2f, .2f, .14f))
    }

    // ---- Cabelo curto cacheado (linha do cabelo recortada, degradê nas laterais)
    val th = .045f * q.hairVol * (if (q.hairStyle == 1) .5f else if (q.hairStyle == 3) 1.4f else 1f)
    val sf = if (q.hairStyle == 1) .35f else if (q.hairStyle == 3) 1.6f else 1f
    val hair = sphere(96, 56, 0f, 2 * PIf, 0f, 2.0f)
    deform(hair, q, { x, y, z -> 1f + th + .016f * sf * curl(x, y, z) }, true)
    filterTris(hair) { x, y, z ->
        val ax = abs(x)
        if (z > .1f) y > .52f - .55f * max(0f, ax - .45f) else if (z > -.25f && ax > .5f) y > .05f else y > -.5f
    }
    out += mk("Hair_Mesh", "Hair", hair, none, .12f) { x, y, z ->
        val c = curl(x, y, z) * .5f + .5f
        val base = rgb(q.hair, .55f + .7f * c)
        if (y < .5f && abs(x) > .45f) mix(rgb(q.skin, .55f), base, ss(.05f, .45f, y)) else base
    }

    // ---- Barba (cavanhaque ou cheia) e bigode, com borda que afunda na pele
    val bsz = q.beardSize; val isFull = q.beardStyle == 2
    fun bcov(x: Float, y: Float): Float {
        return if (isFull) {
            val hole = 1f - ss(.8f, 1.2f, sqrt((x / .36f).pow(2) + ((y + .6f) / .12f).pow(2)))
            ss(-.25f, -.5f, y) * (1f - hole) * (1f - ss(.75f, .95f, abs(x)))
        } else 1f - ss(.7f, 1f, sqrt((x / .3f).pow(2) + ((y + .82f) / .2f).pow(2)))
    }
    val beard = if (isFull) sphere(64, 28, PIf / 2 - 1.5f, 3.0f, 1.85f, 1.25f) else sphere(40, 24, PIf / 2 - .6f, 1.2f, 2.05f, 1.0f)
    deform(beard, q, { x, y, _ -> .985f + (.03f + .025f * bsz) * bcov(x, y) }, true)
    out += mk("Beard_Mesh", "Beard", beard, none, .1f) { x, y, z -> rgb(q.hair, .7f + .4f * (curl(x * 1.7f, y * 1.7f, z * 1.7f) * .5f + .5f)) }

    fun mcov(x: Float, y: Float): Float {
        val dy = (y + .49f + .06f * abs(x) / .3f) / .05f
        return 1f - ss(.7f, 1f, sqrt((x / .32f).pow(2) + dy * dy))
    }
    val must = sphere(40, 14, PIf / 2 - .5f, 1f, 1.9f, .4f)
    deform(must, q, { x, y, _ -> .985f + (.025f + .02f * bsz) * mcov(x, y) }, true)
    out += mk("Mustache_Mesh", "Mustache", must, none, .1f) { x, y, z -> rgb(q.hair, .75f + .35f * (curl(x * 2f, y * 2f, z * 2f) * .5f + .5f)) }

    // ---- Olhos com pálpebras, sobrancelhas, orelhas
    val es = q.eyeSize
    val up = 1.45f - .5f * q.eyeOpen; val lo = 1.7f + .5f * q.eyeOpen
    for (s in intArrayOf(-1, 1)) {
        val side = if (s < 0) "L" else "R"
        val c = onFace(s * .37f * q.eyeSpace, q.eyeY, q)
        val r = .1f * es; val cz = c[2] - .035f
        out += mk("Eye_$side", "Eyes", sphere(28, 18, 0f, 2 * PIf, 0f, PIf), xf(r, r, r, 0f, 0f, 0f, c[0], c[1], cz), 1f) { _, _, z ->
            if (z > .975f) 0xFF050505.toInt() else if (z > .88f) rgb(q.iris, if (z > .9f) 1f else .55f)
            else rgb(0xFFEDE6DD.toInt(), .7f + .3f * z.coerceIn(0f, 1f))
        }
        val rl = r * 1.12f
        out += mk("Lid_Up_$side", "Eyes", sphere(24, 8, PIf / 2 - .95f, 1.9f, 0f, up), xf(rl, rl, rl, 0f, 0f, 0f, c[0], c[1], cz + .004f), .3f) { _, y, _ ->
            if (y < cos(up) + .06f) rgb(q.skin, .3f) else rgb(q.skin, .8f)
        }
        out += mk("Lid_Low_$side", "Eyes", sphere(24, 6, PIf / 2 - .95f, 1.9f, lo, PIf - lo), xf(rl, rl, rl, 0f, 0f, 0f, c[0], c[1], cz + .004f), .3f) { _, y, _ ->
            if (y > cos(lo) - .05f) rgb(q.skin, .45f) else rgb(q.skin, .8f)
        }
        val bp = onFace(s * .39f * q.eyeSpace, .15f + q.eyeY, q)
        out += mk("Brow_$side", "Eyebrows", sphere(16, 8, 0f, 2 * PIf, 0f, PIf),
            xf(.21f, .03f, .035f, 0f, 0f, s * .1f, bp[0], bp[1], bp[2] + .015f) { v -> v[1] += .03f - .07f * (v[0] / .21f).pow(2) }, .05f) { x, y, z ->
            rgb(q.brow, .8f + .4f * (curl(x * 3f, y * 3f, z * 3f) * .5f + .5f))
        }
        val ey = -.14f * 1.08f * q.h; val ex = s * (sx * .985f + .01f); val ez = -.03f * .95f * q.d
        out += mk("Ear_$side", "Ears", sphere(18, 12, 0f, 2 * PIf, 0f, PIf), xf(.045f, .16f * q.ears, .085f * q.ears, 0f, s * .4f, 0f, ex, ey, ez), .25f) { _, _, _ -> rgb(q.skin, .9f) }
        out += mk("EarIn_$side", "Ears", sphere(14, 10, 0f, 2 * PIf, 0f, PIf), xf(.025f, .1f * q.ears, .05f * q.ears, 0f, s * .4f, 0f, ex + s * .02f, ey, ez + .01f), .25f) { _, _, _ -> rgb(q.skin, .55f) }
    }

    // ---- Nariz: ponte, ponta, asas e narinas como volumes 3D próprios
    // A geometria fica ligeiramente sobre a superfície facial para evitar interseções.
    val noseBridgePos = onFace(0f, -.16f * q.noseLength, q)
    out += mk("Nose_Bridge", "Nose",
        sphere(32, 24, 0f, 2 * PIf, 0f, PIf),
        xf(.060f * q.noseWidth, .205f * q.noseProj, .070f * q.noseProj,
            0f, 0f, 0f, 0f, -.155f * q.noseLength * 1.08f * q.h,
            noseBridgePos[2] - .035f), .22f) { _, y, _ ->
        rgb(q.skin, if (y > .35f) 1.04f else .88f)
    }

    val noseTipPos = onFace(0f, -.30f * q.noseLength, q)
    out += mk("Nose_Tip", "Nose",
        sphere(28, 20, 0f, 2 * PIf, 0f, PIf),
        xf(.085f * q.noseWidth, .070f * q.noseProj, .075f * q.noseProj,
            0f, 0f, 0f, 0f, -.30f * q.noseLength * 1.08f * q.h,
            noseTipPos[2] - .025f), .28f) { _, y, _ ->
        rgb(q.skin, if (y > 0f) 1.08f else .82f)
    }

    for (s in intArrayOf(-1, 1)) {
        val alaPos = onFace(s * .075f * q.noseWidth, -.335f * q.noseLength, q)
        out += mk("Nose_Ala_${if (s < 0) "L" else "R"}", "Nose",
            sphere(20, 14, 0f, 2 * PIf, 0f, PIf),
            xf(.050f * q.noseWidth, .045f * q.noseProj, .050f * q.noseProj,
                0f, 0f, 0f, s * .075f * q.noseWidth,
                -.335f * q.noseLength * 1.08f * q.h, alaPos[2] - .018f), .18f) { _, y, _ ->
            rgb(q.skin, if (y > 0f) 1.02f else .72f)
        }

        val nostrilPos = onFace(s * .052f * q.noseWidth, -.382f * q.noseLength, q)
        out += mk("Nostril_${if (s < 0) "L" else "R"}", "Nose",
            sphere(16, 10, 0f, 2 * PIf, 0f, PIf),
            xf(.022f * q.noseWidth, .012f, .010f,
                .18f, 0f, s * .12f, s * .052f * q.noseWidth,
                -.382f * q.noseLength * 1.08f * q.h, nostrilPos[2] + .002f), .05f) { _, _, _ ->
            rgb(0xFF241713.toInt(), .75f)
        }
    }

    // ---- Lábios superior e inferior (volume próprio)
    val lc = mix(q.skin, 0xFF6A3030.toInt(), .5f)
    val mw = .27f * q.mouthW
    val lu = onFace(0f, -.575f + q.mouthY, q); val ll = onFace(0f, -.635f + q.mouthY, q)
    val lipPre: (FloatArray) -> Unit = { v -> v[2] -= .55f * v[0] * v[0]; v[1] += .03f * (v[0] / mw).pow(2) }
    val mouthPos = onFace(0f, -.605f + q.mouthY, q)
    out += mk("Mouth_Opening", "Lips",
        sphere(28, 10, 0f, 2 * PIf, 0f, PIf),
        xf(mw * .78f, .018f, .012f, 0f, 0f, 0f,
            0f, (-.605f + q.mouthY) * 1.08f * q.h, mouthPos[2] + .006f), .04f) { _, _, _ ->
        rgb(0xFF281414.toInt(), .8f)
    }
    out += mk("Lip_Upper", "Lips", sphere(32, 12, 0f, 2 * PIf, 0f, PIf), xf(mw, .03f * q.lips, .05f * q.lips, 0f, 0f, 0f, 0f, lu[1], lu[2] - .01f, lipPre), .5f) { _, y, _ ->
        if (y < -.55f) rgb(lc, .4f) else rgb(lc, .85f)
    }
    out += mk("Lip_Lower", "Lips", sphere(32, 12, 0f, 2 * PIf, 0f, PIf), xf(mw * .9f, .04f * q.lips, .055f * q.lips, 0f, 0f, 0f, 0f, ll[1], ll[2] - .005f, lipPre), .5f) { _, y, _ ->
        if (y > .6f) rgb(lc, .45f) else rgb(lc, .95f)
    }

    // ---- Pescoço e ombros
    val dy = 1.08f * (q.h - 1f)
    val rings = listOf(floatArrayOf(-.6f - dy, .36f * q.w, .33f * q.d), floatArrayOf(-1.0f - dy, .37f * q.w, .34f * q.d),
        floatArrayOf(-1.4f - dy, .41f * q.w, .36f * q.d), floatArrayOf(-1.8f - dy, .56f * q.w, .40f * q.d), floatArrayOf(-2.05f - dy, .85f * q.w, .50f * q.d))
    out += mk("Neck_Mesh", "Neck", tube(rings, 28), none, .3f) { _, y, _ -> rgb(q.skin, .5f + .5f * ss(-1.1f - dy, -1.5f - dy, y)) }
    return out
}
