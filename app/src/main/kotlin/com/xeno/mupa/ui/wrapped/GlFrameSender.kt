package com.xeno.mupa.ui.wrapped

import android.graphics.Canvas
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * Mengirim gambar kanvas ke [output] (masukan encoder) dengan waktu yang ditentukan per frame.
 * Kanvas digambar chip grafis ke sebuah tekstur, lalu tekstur itu ditempel ke encoder lewat OpenGL.
 * Dibuat, dipakai, dan ditutup di thread yang sama.
 */
internal class GlFrameSender(private val width: Int, private val height: Int, output: Surface) : AutoCloseable {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var texture: SurfaceTexture? = null
    private var surface: Surface? = null
    private val arrived = Semaphore(0)
    private val listener = HandlerThread("wrappedVideo").apply { start() }
    private val transform = FloatArray(16)
    private var transformAt = 0

    init {
        try {
            open(output)
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    private fun open(output: Surface) {
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "EGL tidak tersedia" }
        val wanted = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val found = IntArray(1)
        check(EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, found, 0) && found[0] > 0) { "Tidak ada konfigurasi EGL" }
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        window = EGL14.eglCreateWindowSurface(display, configs[0], output, intArrayOf(EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, window, window, context)) { "EGL gagal: ${EGL14.eglGetError()}" }

        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
        GLES20.glLinkProgram(program)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        check(linked[0] != 0) { "Program GL gagal" }
        GLES20.glUseProgram(program)
        transformAt = GLES20.glGetUniformLocation(program, "transform")
        val corners = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
        corners.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0)
        val corner = GLES20.glGetAttribLocation(program, "corner")
        GLES20.glEnableVertexAttribArray(corner)
        GLES20.glVertexAttribPointer(corner, 2, GLES20.GL_FLOAT, false, 0, corners)
        GLES20.glViewport(0, 0, width, height)

        val name = IntArray(1)
        GLES20.glGenTextures(1, name, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, name[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        val target = SurfaceTexture(name[0]).apply {
            setDefaultBufferSize(width, height)
            setOnFrameAvailableListener({ arrived.release() }, Handler(listener.looper))
        }
        texture = target
        surface = Surface(target)
    }

    /** Menunggu gambarnya benar-benar tiba sebelum lanjut, jadi tidak ada frame yang hilang. */
    fun send(timeNs: Long, draw: (Canvas) -> Unit) {
        val target = surface!!
        val canvas = target.lockHardwareCanvas()
        try {
            draw(canvas)
        } finally {
            target.unlockCanvasAndPost(canvas)
        }
        check(arrived.tryAcquire(5, TimeUnit.SECONDS)) { "Chip grafis tidak mengirim frame" }
        texture!!.updateTexImage()
        texture!!.getTransformMatrix(transform)
        GLES20.glUniformMatrix4fv(transformAt, 1, false, transform, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        EGLExt.eglPresentationTimeANDROID(display, window, timeNs)
        check(EGL14.eglSwapBuffers(display, window)) { "Encoder menolak frame: ${EGL14.eglGetError()}" }
    }

    override fun close() {
        surface?.release()
        texture?.release()
        listener.quitSafely()
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
    }

    private companion object {
        const val EGL_RECORDABLE_ANDROID = 0x3142
        const val VERTEX = """
            attribute vec4 corner;
            uniform mat4 transform;
            varying vec2 at;
            void main() {
                gl_Position = corner;
                at = (transform * vec4(corner.xy * 0.5 + 0.5, 0.0, 1.0)).xy;
            }
        """
        const val FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying highp vec2 at;
            uniform samplerExternalOES image;
            void main() { gl_FragColor = vec4(texture2D(image, at).rgb, 1.0); }
        """

        fun shader(type: Int, source: String): Int {
            val id = GLES20.glCreateShader(type)
            GLES20.glShaderSource(id, source.trim())
            GLES20.glCompileShader(id)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "Shader gagal: ${GLES20.glGetShaderInfoLog(id)}" }
            return id
        }
    }
}
