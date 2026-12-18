package com.pocketvr

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class VrRenderer : GLSurfaceView.Renderer {
    @Volatile private var headMatrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    @Volatile private var showPanel = true
    private var program = 0
    private var positionHandle = 0
    private var colorHandle = 0
    private var mvpHandle = 0
    private var width = 0
    private var height = 0
    private lateinit var buffer: FloatBuffer

    private val quad = floatArrayOf(
        -1.05f, -0.62f, 0f,
         1.05f, -0.62f, 0f,
         1.05f,  0.62f, 0f,
        -1.05f,  0.62f, 0f
    )

    fun setHeadRotation(matrix: FloatArray) { headMatrix = matrix }
    fun togglePanel() { showPanel = !showPanel }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.012f, 0.022f, 0.065f, 1f)
        val vertex = "attribute vec3 aPosition; uniform mat4 uMvp; void main(){ gl_Position=uMvp*vec4(aPosition,1.0); }"
        val fragment = "precision mediump float; uniform vec4 uColor; void main(){ gl_FragColor=uColor; }"
        val vs = compile(GLES20.GL_VERTEX_SHADER, vertex)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragment)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
        mvpHandle = GLES20.glGetUniformLocation(program, "uMvp")
        buffer = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buffer.put(quad).position(0)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w
        height = h
        GLES20.glViewport(0, 0, w, h)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (width <= 0 || height <= 0) return
        GLES20.glUseProgram(program)
        val eyeWidth = width / 2
        for (eye in 0..1) {
            GLES20.glViewport(eye * eyeWidth, 0, eyeWidth, height)
            val projection = FloatArray(16)
            val view = FloatArray(16)
            val inverseHead = FloatArray(16)
            val mvp = FloatArray(16)
            val aspect = eyeWidth.toFloat() / height.toFloat()
            Matrix.frustumM(projection, 0, -aspect, aspect, -1f, 1f, 1f, 30f)
            Matrix.invertM(inverseHead, 0, headMatrix, 0)
            Matrix.setIdentityM(view, 0)
            Matrix.multiplyMM(view, 0, view, 0, inverseHead, 0)
            Matrix.translateM(view, 0, 0f, 0f, -3.8f)
            Matrix.multiplyMM(mvp, 0, projection, 0, view, 0)
            drawQuad(mvp, 0.025f, 0.12f, 0.24f, 1f)
            if (showPanel) {
                Matrix.translateM(view, 0, 0f, 0f, 0f)
                Matrix.multiplyMM(mvp, 0, projection, 0, view, 0)
                drawQuad(mvp, if (eye == 0) 0.05f else 0.04f, 0.34f, 0.58f, 0.96f)
            }
        }
        GLES20.glViewport(0, 0, width, height)
    }

    private fun drawQuad(mvp: FloatArray, r: Float, g: Float, b: Float, a: Float) {
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0)
        GLES20.glUniform4f(colorHandle, r, g, b, a)
        GLES20.glEnableVertexAttribArray(positionHandle)
        buffer.position(0)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, buffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN, 0, 4)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }
}
