package com.pocketvr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

class HandTracker(
    private val context: Context,
    private val onGesture: (Boolean) -> Unit
) {
    private val executor = Executors.newSingleThreadExecutor()
    private var landmarker: HandLandmarker? = null
    @Volatile private var lastPinchAt = 0L
    @Volatile private var previousPinch = false

    fun bind(provider: ProcessCameraProvider, owner: LifecycleOwner) {
        val base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setNumHands(2)
            .build()
        landmarker = HandLandmarker.createFromOptions(context, options)

        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(executor) { image ->
            try {
                analyze(image)
            } catch (_: Exception) {
                // Ignore a malformed frame and continue with the next camera frame.
            } finally {
                image.close()
            }
        }
        provider.unbindAll()
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, analysis)
    }

    private fun analyze(proxy: ImageProxy) {
        val bitmap = proxy.toBitmap()
        try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            val hand = landmarker?.detect(mpImage)?.landmarks()?.firstOrNull()
            val thumb = hand?.getOrNull(4)
            val index = hand?.getOrNull(8)
            val pinch = if (thumb != null && index != null) {
                ((thumb.x() - index.x()) * (thumb.x() - index.x()) + (thumb.y() - index.y()) * (thumb.y() - index.y())) < 0.003025f
            } else false

            val now = System.currentTimeMillis()
            if (pinch && !previousPinch && now - lastPinchAt > 900L) {
                lastPinchAt = now
                onGesture(true)
            } else if (!pinch && previousPinch) {
                onGesture(false)
            }
            previousPinch = pinch
        } finally {
            bitmap.recycle()
        }
    }

    private fun ImageProxy.toBitmap(): Bitmap {
        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]
        val yBuffer = yPlane.buffer.duplicate()
        val uBuffer = uPlane.buffer.duplicate()
        val vBuffer = vPlane.buffer.duplicate()
        val nv21 = ByteArray(width * height * 3 / 2)
        var output = 0

        for (row in 0 until height) {
            val rowStart = row * yPlane.rowStride
            for (col in 0 until width) nv21[output++] = yBuffer.get(rowStart + col)
        }
        for (row in 0 until height / 2) {
            val uRow = row * uPlane.rowStride
            val vRow = row * vPlane.rowStride
            for (col in 0 until width / 2) {
                nv21[output++] = vBuffer.get(vRow + col * vPlane.pixelStride)
                nv21[output++] = uBuffer.get(uRow + col * uPlane.pixelStride)
            }
        }

        val jpeg = ByteArrayOutputStream()
        YuvImage(nv21, ImageFormat.NV21, width, height, null)
            .compressToJpeg(Rect(0, 0, width, height), 72, jpeg)
        val raw = BitmapFactory.decodeByteArray(jpeg.toByteArray(), 0, jpeg.size())
            ?: error("Could not decode camera frame")
        val rotation = imageInfo.rotationDegrees
        if (rotation == 0) return raw
        val matrix = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        raw.recycle()
        return rotated
    }

    fun close() {
        landmarker?.close()
        executor.shutdown()
    }
}
