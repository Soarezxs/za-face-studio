package com.za.facestudio

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

private const val VS = """
uniform mat4 uMVP; uniform mat4 uRot; attribute vec3 aPos; attribute vec3 aNor; attribute vec3 aCol;
varying vec3 vN; varying vec3 vC; varying vec3 vP;
void main(){ vN=(uRot*vec4(aNor,0.)).xyz; vC=aCol; vP=aPos; gl_Position=uMVP*vec4(aPos,1.); }"""
private const val FS = """
precision mediump float; uniform sampler2D uTex; uniform float uPhoto;
varying vec3 vN; varying vec3 vC; varying vec3 vP;
void main(){
  vec3 c=vC;
  if(uPhoto>.5 && vP.z>0.){
    vec2 uv=vec2(.5+vP.x*.29, .5-vP.y*.295);
    float f=smoothstep(0.,.4,vP.z)*(1.-smoothstep(.55,.85,abs(vP.x)));
    c=mix(c,texture2D(uTex,uv).rgb,f);
  }
  float l=max(dot(normalize(vN),normalize(vec3(.4,.6,.8))),0.);
  gl_FragColor=vec4(c*(.35+.75*l),1.);
}"""

class ZaRenderer(private val q: Params, private val vis: Map<String, Boolean>) : GLSurfaceView.Renderer {
    @Volatile var meshes: List<Mesh> = emptyList()
    @Volatile var yaw = 0f; @Volatile var pitch = 0f; @Volatile var dist = 5.2f
    private var pending: Bitmap? = null
    private var tex = 0; private var hasTex = false; private var prog = 0
    private val proj = FloatArray(16); private val view = FloatArray(16); private val rot = FloatArray(16)
    private val tmp = FloatArray(16); private val mvp = FloatArray(16)

    fun rebuild() { meshes = buildAll(q) }
    @Synchronized fun setPhoto(b: Bitmap?) { pending = b }
    @Synchronized private fun takePhoto(): Bitmap? { val b = pending; pending = null; return b }
    fun shown(m: Mesh) = vis[m.group] != false && !(m.group == "Hair" && q.hairStyle == 0) && !(m.group == "Beard" && q.beardStyle == 0)

    private fun shader(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("Shader: " + GLES20.glGetShaderInfoLog(s))
        return s
    }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) {
        prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, shader(GLES20.GL_VERTEX_SHADER, VS))
        GLES20.glAttachShader(prog, shader(GLES20.GL_FRAGMENT_SHADER, FS))
        GLES20.glLinkProgram(prog)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glClearColor(.055f, .09f, .19f, 1f)
        val t = IntArray(1); GLES20.glGenTextures(1, t, 0); tex = t[0]; hasTex = false
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        Matrix.perspectiveM(proj, 0, 40f, w.toFloat() / maxOf(h, 1), .1f, 30f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val b = takePhoto()
        if (b != null) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            hasTex = true
        }
        GLES20.glUseProgram(prog)
        Matrix.setLookAtM(view, 0, 0f, 0f, dist, 0f, -.2f, 0f, 0f, 1f, 0f)
        Matrix.setIdentityM(rot, 0); Matrix.rotateM(rot, 0, pitch, 1f, 0f, 0f); Matrix.rotateM(rot, 0, yaw, 0f, 1f, 0f)
        Matrix.multiplyMM(tmp, 0, view, 0, rot, 0); Matrix.multiplyMM(mvp, 0, proj, 0, tmp, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uRot"), 1, false, rot, 0)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, "uTex"), 0)
        val aP = GLES20.glGetAttribLocation(prog, "aPos"); val aN = GLES20.glGetAttribLocation(prog, "aNor"); val aC = GLES20.glGetAttribLocation(prog, "aCol")
        val uPh = GLES20.glGetUniformLocation(prog, "uPhoto")
        for (m in meshes) {
            if (!shown(m)) continue
            m.vb.position(0); GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 36, m.vb); GLES20.glEnableVertexAttribArray(aP)
            m.vb.position(3); GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 36, m.vb); GLES20.glEnableVertexAttribArray(aN)
            m.vb.position(6); GLES20.glVertexAttribPointer(aC, 3, GLES20.GL_FLOAT, false, 36, m.vb); GLES20.glEnableVertexAttribArray(aC)
            GLES20.glUniform1f(uPh, if (q.photo && hasTex && m.group == "Face") 1f else 0f)
            m.ib.position(0); GLES20.glDrawElements(GLES20.GL_TRIANGLES, m.count, GLES20.GL_UNSIGNED_SHORT, m.ib)
        }
    }
}
