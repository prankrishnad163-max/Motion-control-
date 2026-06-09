package com.example.gesture

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import kotlin.math.abs

class GestureAnalyzer(
    private val sensitivity: () -> Float, // Current sensitivity value (0 - 100)
    private val onSwipeLeft: () -> Unit,
    private val onSwipeRight: () -> Unit,
    private val onMotionUpdated: (Float) -> Unit
) : ImageAnalysis.Analyzer {

    private var lastLuminanceLeft: Float = -1f
    private var lastLuminanceRight: Float = -1f
    private var frameCounter = 0

    private var leftActiveTime = 0L
    private var rightActiveTime = 0L
    private var lastTriggerTime = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        // Skip some frames to preserve CPU and battery
        frameCounter++
        if (frameCounter % 3 != 0) {
            image.close()
            return
        }

        val imageBuffer = image.planes[0].buffer ?: run {
            image.close()
            return
        }
        
        val data = imageBuffer.toByteArray()
        val width = image.width
        val height = image.height

        if (data.isEmpty()) {
            image.close()
            return
        }

        // Downsample pixels (analyze 1 sample every 16 pixels)
        val step = 16
        var sumLeft = 0L
        var countLeft = 0
        var sumRight = 0L
        var countRight = 0

        for (y in 0 until height step step) {
            for (x in 0 until width step step) {
                val index = y * width + x
                if (index < data.size) {
                    val pixelValue = data[index].toInt() and 0xFF
                    if (x < width / 2) {
                        sumLeft += pixelValue
                        countLeft++
                    } else {
                        sumRight += pixelValue
                        countRight++
                    }
                }
            }
        }

        val avgLeft = if (countLeft > 0) sumLeft.toFloat() / countLeft else 128f
        val avgRight = if (countRight > 0) sumRight.toFloat() / countRight else 128f

        // Compute local frame activity
        val diffLeft = if (lastLuminanceLeft >= 0) abs(avgLeft - lastLuminanceLeft) else 0f
        val diffRight = if (lastLuminanceRight >= 0) abs(avgRight - lastLuminanceRight) else 0f
        
        // Dynamic motion metric for visual graphs
        val motionAmplitude = (diffLeft + diffRight) / 2f
        onMotionUpdated(motionAmplitude)

        lastLuminanceLeft = avgLeft
        lastLuminanceRight = avgRight

        // Convert UI sensitivity slider (0-100) to actual variance threshold:
        // Lower slider (0) -> High threshold (50.0f) means user must wave extremely aggressively.
        // Higher slider (100) -> Low threshold (4.0f) means light flinches trigger swipes.
        val sliderVal = sensitivity()
        val threshold = 50f - (sliderVal / 100f * 46f)

        val now = System.currentTimeMillis()
        if (now - lastTriggerTime < 1000) {
            // Debounce triggers - allow max 1 swipe per second
            image.close()
            return
        }

        if (diffLeft > threshold) {
            leftActiveTime = now
            if (now - rightActiveTime < 1000) {
                onSwipeLeft()
                lastTriggerTime = now
                rightActiveTime = 0
                leftActiveTime = 0
            }
        }

        if (diffRight > threshold) {
            rightActiveTime = now
            if (now - leftActiveTime < 1000) {
                onSwipeRight()
                lastTriggerTime = now
                leftActiveTime = 0
                rightActiveTime = 0
            }
        }

        image.close()
    }

    private fun ByteBuffer.toByteArray(): ByteArray {
        rewind()
        val data = ByteArray(remaining())
        get(data)
        return data
    }
}
