package dev.alexmdev.justshootcamera.camera

import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class DisplayRotationTest {

    @Test
    fun tracksInitialRotationAndA180DegreeTurnOnTheScreenDisplay() = runTest {
        val display = mockk<Display>()
        every { display.displayId } returns 1
        every { display.rotation } returns Surface.ROTATION_90
        val displayManager = mockk<DisplayManager>()
        val listener = slot<DisplayManager.DisplayListener>()
        every { displayManager.registerDisplayListener(capture(listener), null) } returns Unit
        every { displayManager.unregisterDisplayListener(any()) } returns Unit
        val rotations = mutableListOf<Int>()

        val tracking = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            displayManager.trackDisplayRotation({ display }) { rotations += it }
        }
        assertEquals(listOf(Surface.ROTATION_90), rotations)

        every { display.rotation } returns Surface.ROTATION_270
        listener.captured.onDisplayChanged(2)
        assertEquals(listOf(Surface.ROTATION_90), rotations)

        listener.captured.onDisplayChanged(1)
        assertEquals(listOf(Surface.ROTATION_90, Surface.ROTATION_270), rotations)

        tracking.cancelAndJoin()
        verify(exactly = 1) { displayManager.unregisterDisplayListener(listener.captured) }
    }
}
