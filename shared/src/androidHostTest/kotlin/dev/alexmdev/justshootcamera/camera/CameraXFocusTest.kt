package dev.alexmdev.justshootcamera.camera

import androidx.camera.core.CameraControl
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.FocusMeteringAction.FLAG_AE
import androidx.camera.core.FocusMeteringAction.FLAG_AF
import androidx.camera.core.FocusMeteringResult
import androidx.camera.core.MeteringPoint
import com.google.common.util.concurrent.ListenableFuture
import dev.alexmdev.justshootcamera.presentation.camera.FocusResult
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CameraXFocusTest {
    private val point = mockk<MeteringPoint>()
    private val control = mockk<CameraControl>()
    private val actions = mutableListOf<FocusMeteringAction>()

    @Test
    fun tapMetersAllThreeAtTheSamePointAndOnlyLocksFocus() = runTest {
        cameraReportsFocus(true)
        val result = control.requestFocus(point, lock = false, capabilities = capabilities())

        val action = actions.single()
        assertSame(point, action.meteringPointsAf.single())
        assertSame(point, action.meteringPointsAe.single())
        assertSame(point, action.meteringPointsAwb.single())
        assertEquals(FLAG_AF, action.lockingMode)
        assertTrue(!action.isAutoCancelEnabled || action.autoCancelDurationInMillis >= 5_000)
        assertEquals(FocusResult.Focused, result)
    }

    @Test
    fun longPressLocksFocusAndExposureTogetherWithoutLockingWhiteBalanceOrExpiring() = runTest {
        cameraReportsFocus(true)
        val result = control.requestFocus(point, lock = true, capabilities = capabilities())

        val action = actions.single()
        assertSame(point, action.meteringPointsAf.single())
        assertSame(point, action.meteringPointsAe.single())
        assertEquals(FLAG_AF or FLAG_AE, action.lockingMode)
        assertFalse(action.isAutoCancelEnabled)
        assertEquals(FocusResult.Locked, result)
    }

    @Test
    fun aFailedScanCannotConfirmEitherFocusOrACombinedLock() = runTest {
        cameraReportsFocus(false)
        for (lock in listOf(false, true)) {
            val result = control.requestFocus(point, lock, capabilities())
            assertEquals(FocusResult.Failed, result)
        }
    }

    @Test
    fun aRejectedCameraCommandIsAFailedAttempt() = runTest {
        val future = cameraReply()
        every { future.get() } throws ExecutionException(IllegalArgumentException("Rejected metering point"))

        val result = control.requestFocus(point, lock = true, capabilities = capabilities())
        assertEquals(FocusResult.Failed, result)
    }

    @Test
    fun aFixedLensStillMetersExposureEvenIfCameraXReportsFocusSuccess() = runTest {
        // Some cameras report success when there is no movable lens.
        cameraReportsFocus(true)
        val fixedLens = capabilities(autofocus = false)
        val result = control.requestFocus(point, lock = false, capabilities = fixedLens)

        assertEquals(FocusResult.NoAutofocus, result)
        val action = actions.single()
        assertTrue(action.meteringPointsAf.isEmpty())
        assertSame(point, action.meteringPointsAe.single())
        assertEquals(0, action.lockingMode)
    }

    @Test
    fun cameraWithAutofocusButNoSelectableFocusPointCanStillMeterExposure() = runTest {
        cameraReportsFocus(false)
        val exposureOnly = capabilities(focusPoint = false, whiteBalancePoint = false)
        val result = control.requestFocus(point, lock = false, capabilities = exposureOnly)

        assertEquals(FocusResult.PointUnsupported, result)
        val action = actions.single()
        assertTrue(action.meteringPointsAf.isEmpty())
        assertSame(point, action.meteringPointsAe.single())
        assertTrue(action.meteringPointsAwb.isEmpty())
    }

    @Test
    fun missingExposureOrWhiteBalanceRegionsDoNotBlockSupportedAutofocus() = runTest {
        cameraReportsFocus(true)
        val focusOnly = capabilities(exposurePoint = false, whiteBalancePoint = false)
        val result = control.requestFocus(point, lock = false, capabilities = focusOnly)

        assertEquals(FocusResult.Focused, result)
        val action = actions.single()
        assertSame(point, action.meteringPointsAf.single())
        assertTrue(action.meteringPointsAe.isEmpty())
        assertTrue(action.meteringPointsAwb.isEmpty())
    }

    @Test
    fun noMeteringRegionsMeansNoEmptyCameraCommand() = runTest {
        val noRegions = capabilities(focusPoint = false, exposurePoint = false, whiteBalancePoint = false)
        val result = control.requestFocus(point, lock = false, capabilities = noRegions)

        assertEquals(FocusResult.PointUnsupported, result)
        verify(exactly = 0) { control.startFocusAndMetering(any()) }
    }

    @Test
    fun unsupportedCombinedLockNeverStartsAPartialLock() = runTest {
        val unsupported = listOf(
            capabilities(autofocus = false),
            capabilities(focusPoint = false),
            capabilities(exposurePoint = false),
            capabilities(exposureLock = false),
        )
        for (camera in unsupported) {
            val result = control.requestFocus(point, lock = true, capabilities = camera)
            assertEquals(FocusResult.LockUnsupported, result)
        }
        verify(exactly = 0) { control.startFocusAndMetering(any()) }
    }

    private fun capabilities(
        autofocus: Boolean = true,
        focusPoint: Boolean = autofocus,
        exposurePoint: Boolean = true,
        whiteBalancePoint: Boolean = true,
        exposureLock: Boolean = true,
    ) = CameraXFocusCapabilities(
        autofocus = autofocus,
        focusPoint = focusPoint,
        exposurePoint = exposurePoint,
        whiteBalancePoint = whiteBalancePoint,
        exposureLock = exposureLock,
    )

    private fun cameraReportsFocus(success: Boolean) {
        val result = mockk<FocusMeteringResult>()
        every { result.isFocusSuccessful } returns success
        val future = cameraReply()
        every { future.get() } returns result
    }

    private fun cameraReply(): ListenableFuture<FocusMeteringResult> {
        val future = mockk<ListenableFuture<FocusMeteringResult>>()
        every { future.isDone } returns true
        every { future.isCancelled } returns false
        every { future.addListener(any(), any()) } answers {
            secondArg<Executor>().execute(firstArg<Runnable>())
        }
        every { control.startFocusAndMetering(capture(actions)) } returns future
        return future
    }
}
