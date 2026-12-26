package com.nanzhufeng.ai.ui

import android.view.MotionEvent
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.motionEventSpy

/**
 * Screen capture owns scrolling. Some OEMs send touch-like events without starting
 * a platform scroll capture. Only a hardware pointer stream may offer overscroll
 * to the create action. Nothing here consumes input or changes the list's bounds.
 */
internal class TranscriptCaptureInput {
    private var directDevice: Int? = null

    fun interrupt() {
        directDevice = null
    }

    fun observe(action: Int, deviceId: Int, physicalPointer: Boolean, capturing: Boolean) {
        when {
            capturing || action == MotionEvent.ACTION_CANCEL ||
                action == MotionEvent.ACTION_POINTER_DOWN -> interrupt()
            action == MotionEvent.ACTION_DOWN -> directDevice = deviceId.takeIf { it > 0 && physicalPointer }
            action == MotionEvent.ACTION_MOVE && (deviceId != directDevice || !physicalPointer) -> interrupt()
        }
    }

    fun allowsEndPull(capturing: Boolean): Boolean = !capturing && directDevice != null
}

@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.observeTranscriptCaptureInput(
    input: TranscriptCaptureInput,
    capturing: Boolean,
): Modifier = motionEventSpy { event ->
    val direct = event.deviceId > 0 && event.pointerCount == 1 &&
        event.getToolType(0) != MotionEvent.TOOL_TYPE_UNKNOWN &&
        (event.actionMasked != MotionEvent.ACTION_DOWN || event.device?.isVirtual == false)
    input.observe(event.actionMasked, event.deviceId, direct, capturing)
}
