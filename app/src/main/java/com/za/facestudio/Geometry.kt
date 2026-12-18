package com.za.facestudio

import android.graphics.Color
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

const val PIf = 3.1415927f

class Params {
    var w = 1f; var h = 1.1f; var d = 1f; var jaw = .85f; var chin = .1f
    var skin = 0xFFE0AC8A.toInt(); var hair = 0xFF2B1B12.toInt(); var brow = 0xFF241710.toInt(); var iris = 0xFF4A3426.toInt()
    var hairStyle = 2; var beardStyle = 1; var photo = false
}

class Mesh(val name: String, val group: String, val pos: FloatArray, val nor: FloatArray, col: FloatArray, val indices: ShortArray) {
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

private fun sphere(ws: Int, hs: Int, ps: Float, pl: Float, ts: Float, tl: Float): Pair<FloatArray, ShortArray> {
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
    return Pair(p, idx)
}

private fun deform(p: FloatArray, q: Params, grow: Float, feat: Boolean) {
    val sx = .85f * q.w; val sy = q.h; val sz = .95f * q.d
    for (i in 0 until p.size / 3) {
        var x = p[i * 3]; val y = p[i * 3 + 1]; var z = p[i * 3 + 2]
        val t = (-y).coerceIn(0f, 1f)
        x *= 1 - (1 - q.jaw) * t * t * (3 - 2 * t)
        if (z > 0) {
            z *= 1 + q.chin * ((-y - .5f) * 2).coerceIn(0f, 1f)
            if (feat) {
                z += .16f * exp(-((x / .11f).pow(2) + ((y + .02f) / .22f).pow(2)))
                z -= .05f * exp(-(((abs(x) - .36f) / .14f).pow(2) + ((y - .2f) / .09f).pow(2)))
                z += .03f * exp(-(((y - .32f) / .07f).pow(2)))
                z -= .03f * exp(-((x / .2f).pow(2) + ((y + .4f) / .04f).pow(2)))
            }
        }
        p[i * 3] = x * sx * grow; p[i * 3 + 1] = y * sy * grow; p[i * 3 + 2] = z * sz * grow
    }
}

private fun xf(sx: Float, sy: Float, sz: Float, rx: Float, rz: Float, tx: Float, ty: Float, tz: Float): (FloatArray) -> Unit = { p ->
    val cx = cos(rx); val snx = sin(rx); val cz = cos(rz); val snz = sin(rz)
    for (i in 0 until p.size / 3) {
        var x = p[i * 3] * sx; var y = p[i * 3 + 1] * sy; var z = p[i * 3 + 2] * sz
        val y2 = y * cx - z * snx; val z2 = y * snx + z * cx; y = y2; z = z2
        val x2 = x * cz - y * snz; val y3 = x * snz + y * cz
        p[i * 3] = x2 + tx; p[i * 3 + 1] = y3 + ty; p[i * 3 + 2] = z + tz
    }
}

private fun normals(p: FloatArray, idx: ShortArray): FloatArray {
    val n = FloatArray(p.size); var i = 0
    while (i < idx.size) {
        val a = idx[i].toInt() * 3; val b = idx[i + 1].toInt() * 3; val c = idx[i + 2].toInt() * 3
        val ux = p[b] - p[a]; val uy = p[b + 1] - p[a + 1]; val uz = p[b + 2] - p[a + 2]
        val vx = p[c] - p[a]; val vy = p[c + 1] - p[a + 1]; val vz = p[c + 2] - p[a + 2]
        val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
        for (k in intArrayOf(a, b, c)) { n[k] += nx; n[k + 1] += ny; n[k + 2] += nz }
        i += 3
    }
    for (v in 0 until p.size / 3) {
        val l = sqrt(n[v * 3] * n[v * 3] + n[v * 3 + 1] * n[v * 3 + 1] + n[v * 3 + 2] * n[v * 3 + 2])
        if (l < 1e-9f) { n[v * 3 + 1] = 1f } else { n[v * 3] /= l; n[v * 3 + 1] /= l; n[v * 3 + 2] /= l }
    }
    return n
}

private fun mk(name: String, group: String, g: Pair<FloatArray, ShortArray>, tr: (FloatArray) -> Unit, col: (Float) -> Int): Mesh {
    val p = g.first; tr(p)
    val n = normals(p, g.second); val c = FloatArray(p.size)
    for (v in 0 until p.size / 3) {
        val k = col(n[v * 3 + 2])
        c[v * 3] = Color.red(k) / 255f; c[v * 3 + 1] = Color.green(k) / 255f; c[v * 3 + 2] = Color.blue(k) / 255f
    }
    return Mesh(name, group, p, n, c, g.second)
}

fun buildAll(q: Params): List<Mesh> {
    val out = ArrayList<Mesh>()
    val sx = .85f * q.w; val sy = q.h; val sz = .95f * q.d
    fun surf(ux: Float, uy: Float, off: Float) = floatArrayOf(ux * sx, uy * sy, (sqrt(max(0f, 1 - ux * ux - uy * uy)) + off) * sz)
    val none: (FloatArray) -> Unit = {}
    val skin = { _: Float -> q.skin }
    val hairC = { _: Float -> q.hair }

    val face = sphere(48, 36, 0f, 2 * PIf, 0f, PIf); deform(face.first, q, 1f, true)
    out += mk("Face_Mesh", "Face", face, none, skin)

    val hs = when (q.hairStyle) { 1 -> floatArrayOf(1.3f, 1.015f); 3 -> floatArrayOf(1.55f, 1.14f); else -> floatArrayOf(1.25f, 1.05f) }
    val hair = sphere(40, 20, 0f, 2 * PIf, 0f, hs[0]); deform(hair.first, q, hs[1], false)
    out += mk("Hair_Mesh", "Hair", hair, xf(1f, 1f, 1f, -.3f, 0f, 0f, 0f, 0f), hairC)

    val bs = if (q.beardStyle == 2) floatArrayOf(3.4f, 1.8f, 1.34f, 1.05f) else floatArrayOf(2.0f, 2.05f, 1.09f, 1.03f)
    val beard = sphere(36, 14, PIf / 2 - bs[0] / 2, bs[0], bs[1], bs[2]); deform(beard.first, q, bs[3], true)
    out += mk("Beard_Mesh", "Beard", beard, none, hairC)

    val must = sphere(24, 6, PIf / 2 - .5f, 1f, 1.84f, .2f); deform(must.first, q, 1.06f, true)
    out += mk("Mustache_Mesh", "Mustache", must, none, hairC)

    for (s in intArrayOf(-1, 1)) {
        val e = surf(s * .36f, .2f, -.1f)
        out += mk(if (s < 0) "Eye_L" else "Eye_R", "Eyes", sphere(20, 14, 0f, 2 * PIf, 0f, PIf), xf(.1f, .1f, .1f, 0f, 0f, e[0], e[1], e[2])) { nz ->
            if (nz > .93f) 0xFF050505.toInt() else if (nz > .8f) q.iris else 0xFFF2EFEC.toInt()
        }
        val b = surf(s * .36f, .36f, .035f)
        out += mk(if (s < 0) "Brow_L" else "Brow_R", "Eyebrows", sphere(10, 6, 0f, 2 * PIf, 0f, PIf), xf(.16f * q.w, .025f, .03f, 0f, -s * .12f, b[0], b[1], b[2])) { q.brow }
        out += mk(if (s < 0) "Ear_L" else "Ear_R", "Ears", sphere(10, 8, 0f, 2 * PIf, 0f, PIf), xf(.06f, .17f, .1f, 0f, 0f, s * sx * .98f, 0f, -.05f * sz), skin)
    }
    out += mk("Neck_Mesh", "Neck", sphere(16, 10, 0f, 2 * PIf, 0f, PIf), xf(.38f * q.w, .55f, .38f * q.d, 0f, 0f, 0f, -sy * .92f - .3f, 0f), skin)
    return out
}
