package com.limelight.vr

import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import org.junit.Assert.assertTrue

internal fun withVrTestGl(width: Int = 16, height: Int = 16, block: (EGLConfig) -> Unit) {
    val egl = EGLContext.getEGL() as EGL10
    val display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
    assertTrue(egl.eglInitialize(display, IntArray(2)))
    var gl = EGL10.EGL_NO_CONTEXT
    var surface = EGL10.EGL_NO_SURFACE
    try {
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        assertTrue(egl.eglChooseConfig(display, intArrayOf(
            EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT, 0x3040, 4,
            EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
            EGL10.EGL_ALPHA_SIZE, 8, EGL10.EGL_NONE), configs, 1, count))
        assertTrue("A GLES2 pbuffer config is required", count[0] > 0)
        val config = requireNotNull(configs[0])
        gl = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT,
            intArrayOf(0x3098, 2, EGL10.EGL_NONE))
        assertTrue("Cannot create GLES2 context", gl != EGL10.EGL_NO_CONTEXT)
        surface = egl.eglCreatePbufferSurface(display, config, intArrayOf(
            EGL10.EGL_WIDTH, width, EGL10.EGL_HEIGHT, height, EGL10.EGL_NONE))
        assertTrue("Cannot create test surface", surface != EGL10.EGL_NO_SURFACE)
        assertTrue(egl.eglMakeCurrent(display, surface, surface, gl))
        block(config)
    } finally {
        egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
        if (surface != EGL10.EGL_NO_SURFACE) egl.eglDestroySurface(display, surface)
        if (gl != EGL10.EGL_NO_CONTEXT) egl.eglDestroyContext(display, gl)
        egl.eglTerminate(display)
    }
}
