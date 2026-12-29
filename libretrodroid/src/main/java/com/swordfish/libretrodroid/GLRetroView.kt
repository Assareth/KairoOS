/*
 *     Copyright (C) 2022  Filippo Scognamiglio
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.swordfish.libretrodroid

import android.app.ActivityManager
import android.content.Context
import android.graphics.PointF
import android.graphics.RectF
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Looper
import android.os.PerformanceHintManager
import android.os.Process
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.OnLifecycleEvent
import androidx.lifecycle.coroutineScope
import com.swordfish.libretrodroid.KtUtils.awaitUninterruptibly
import com.swordfish.libretrodroid.gamepad.GamepadsManager
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.properties.Delegates

class GLRetroView(
    context: Context,
    private val data: GLRetroViewData,
) : GLSurfaceView(context), LifecycleObserver {
    var audioEnabled: Boolean by Delegates.observable(true) { _, _, value ->
        LibretroDroid.setAudioEnabled(value)
    }

    /** How many times the sound ran dry since the game started: it climbs fast when the phone cannot keep up. */
    fun getAudioDropoutCount(): Int = LibretroDroid.getAudioDropoutCount()

    /** Enables or disables lightweight native core performance tracking. */
    fun setPerfMetricsEnabled(enabled: Boolean) {
        LibretroDroid.setPerfMetricsEnabled(enabled)
    }

    /** Reads the latest native core performance snapshot without allocating. */
    fun readPerfMetrics(
        outValues: FloatArray,
        outHistory: FloatArray? = null,
    ): Boolean = LibretroDroid.getPerfMetrics(outValues, outHistory)

    var frameSpeed: Int by Delegates.observable(1) { _, _, value ->
        LibretroDroid.setFrameSpeed(value)
    }

    var fastForwardAudioMode: Int by Delegates.observable(FAST_FORWARD_AUDIO_KEEP_PITCH) { _, _, value ->
        LibretroDroid.setFastForwardAudioMode(value)
    }

    var shader: ShaderConfig by Delegates.observable(data.shader) { _, _, value ->
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setShaderConfig(buildShader(value))
        } else {
            queueEvent {
                LibretroDroid.setShaderConfig(buildShader(value))
            }
        }
    }

    var viewport: RectF by Delegates.observable(RectF(0f, 0f, 1f, 1f)) { _, _, value ->
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setViewport(value.left, value.top, value.width(), value.height())
        } else {
            queueEvent {
                LibretroDroid.setViewport(value.left, value.top, value.width(), value.height())
            }
        }
    }

    var viewportAlignment: ViewportAlignment by Delegates.observable(ViewportAlignment.CENTER) { _, _, value ->
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setViewportAlignment(value.value)
        } else {
            queueEvent {
                LibretroDroid.setViewportAlignment(value.value)
            }
        }
    }

    /** While true the game stands still (no frames run), for example while a question is on screen. */
    @Volatile
    var emulationHeld: Boolean = false
        set(value) {
            val previous = field
            field = value
            if (value && !previous) {
                closePerfHintSession()
            }
        }

    /**
     * A sound filter for cores that play their system's raw output: one of the AUDIO_FILTER_ values.
     * Always sent, even when unchanged here: the native side outlives this view and may still hold the last game's.
     */
    var audioFilter: Int = AUDIO_FILTER_OFF
        set(value) {
            field = value
            if (Thread.currentThread().name.startsWith("GLThread")) {
                LibretroDroid.setAudioFilter(value)
            } else {
                queueEvent {
                    LibretroDroid.setAudioFilter(value)
                }
            }
        }

    /**
     * The shape the picture is drawn with: below 0 the game's own, 0 stretched over the whole viewport,
     * above 0 that width / height ratio (4:3 is 1.333). Always sent, even when unchanged here: the native
     * side outlives this view and may still hold the last game's.
     */
    var aspectRatioOverride: Float by Delegates.observable(-1f) { _, _, value ->
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setAspectRatioOverride(value)
        } else {
            queueEvent {
                LibretroDroid.setAspectRatioOverride(value)
            }
        }
    }

    /**
     * Whether the blurred picture of the immersive mode is drawn behind the game (only has an effect
     * when the view was created with [GLRetroViewData.immersiveMode]). Lets a skin that covers the
     * background with its own body switch the blur off and on again without restarting the game.
     */
    var immersiveBackgroundVisible: Boolean by Delegates.observable(true) { _, old, value ->
        if (old == value) return@observable
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setImmersiveBackgroundVisible(value)
        } else {
            queueEvent {
                LibretroDroid.setImmersiveBackgroundVisible(value)
            }
        }
    }

    var screenRegions: FloatArray by Delegates.observable(FloatArray(0)) { _, old, value ->
        if (old.contentEquals(value)) return@observable
        val copy = value.copyOf()
        if (Thread.currentThread().name.startsWith("GLThread")) {
            LibretroDroid.setScreenRegions(copy)
        } else {
            queueEvent {
                LibretroDroid.setScreenRegions(copy)
            }
        }
    }

    private val openGLESVersion: Int

    @Volatile
    private var isGameLoaded = false
    private val virtualFilesTransferred = AtomicBoolean(false)

    @Volatile
    private var isEmulationReady = false
    private var isAborted = false
    private val isDestroyed = AtomicBoolean(false)

    @Volatile
    private var glThread: Thread? = null

    private val surfaceCreatedState = MutableStateFlow(false)
    private val retroGLEventsSubject =
        MutableSharedFlow<GLRetroEvents>(
            replay = 0,
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    private val perfHintLock = Any()

    @Volatile
    private var perfHintSession: Any? = null

    @Volatile
    private var perfHintAttempted = false

    @Volatile
    private var perfHintThreadId = -1

    @Volatile
    private var perfHintTargetNs = DEFAULT_TARGET_FRAME_DURATION_NS
    private var perfHintTargetCheckCounter = 0
    private val retroGLIssuesErrors = MutableSharedFlow<Int>(1)

    private val rumbleEventsSubject = MutableSharedFlow<RumbleEvent>()

    private var lifecycle: Lifecycle? = null

    init {
        openGLESVersion = getGLESVersion(context)
        preserveEGLContextOnPause = true
        setEGLContextClientVersion(openGLESVersion)
        setRenderer(Renderer())
        keepScreenOn = true
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_CREATE)
    fun onCreate(lifecycleOwner: LifecycleOwner) =
        catchExceptions {
            lifecycle = lifecycleOwner.lifecycle
            val achConfig = data.achievementsConfig
            if (achConfig != null) {
                LibretroDroid.configureAchievements(
                    achConfig.enabled,
                    achConfig.username,
                    achConfig.token,
                    achConfig.consoleId,
                    achConfig.hardcoreEnabled,
                    achConfig.encoreEnabled,
                    achConfig.unofficialEnabled,
                    achConfig.serverHost,
                    achConfig.appVersion,
                    achConfig.osRelease,
                    achConfig.coreHardcoreAllowed,
                    achConfig.coreUnsupportedReason,
                )
            } else {
                LibretroDroid.configureAchievements(
                    false,
                    "",
                    "",
                    0,
                    false,
                    false,
                    false,
                    "",
                    "",
                    "",
                    true,
                    "",
                )
            }
            LibretroDroid.create(
                openGLESVersion,
                data.coreFilePath,
                data.systemDirectory,
                data.savesDirectory,
                data.variables,
                buildShader(data.shader),
                getDefaultRefreshRate(),
                data.preferLowLatencyAudio,
                data.gameVirtualFiles.isNotEmpty(),
                data.enableMicrophone,
                data.skipDuplicateFrames,
                data.immersiveMode,
                getDeviceLanguage(),
            )
            LibretroDroid.setRumbleEnabled(data.rumbleEventsEnabled)
            LibretroDroid.setFastForwardAudioMode(fastForwardAudioMode)
            LibretroDroid.setViewportAlignment(data.viewportAlignment.value)
            if (screenRegions.isNotEmpty()) {
                LibretroDroid.setScreenRegions(screenRegions.copyOf())
            }
        }

    @OnLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    fun onDestroy() =
        catchExceptions {
            destroySynchronously()
            lifecycle = null
        }

    fun destroySynchronously() {
        if (!isDestroyed.compareAndSet(false, true)) {
            return
        }
        isEmulationReady = false
        surfaceCreatedState.value = false
        closePerfHintSession()
        closeUndetachedVirtualFiles()
        try {
            runCatching { LibretroDroid.requestAbort() }
            if (Thread.currentThread().name.startsWith("GLThread")) {
                LibretroDroid.destroy()
                return
            }
            val isMainThread = Looper.myLooper() == Looper.getMainLooper()
            if (isGameLoaded) {
                val latch = CountDownLatch(1)
                queueEvent {
                    try {
                        LibretroDroid.destroy()
                    } finally {
                        latch.countDown()
                    }
                }
                val timeoutMs = if (isMainThread) DESTROY_MAIN_WAIT_MS else DESTROY_BG_WAIT_MS
                if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                    return
                }
                if (isMainThread || glThread?.isAlive == true) {
                    Log.w(
                        TAG_LOG,
                        "destroySynchronously timed out after ${timeoutMs}ms; deferring destroy to GLThread to avoid off-context teardown/ANR",
                    )
                    return
                }
            }
            if (isMainThread && glThread?.isAlive == true) {
                Log.w(TAG_LOG, "Skipping off-context destroy on Main thread while GLThread is alive")
                return
            }
            LibretroDroid.destroy()
        } catch (e: Exception) {
            Log.e(TAG_LOG, "Error while destroying GLRetroView", e)
        }
    }

    private fun getDeviceLanguage() = Locale.getDefault().language

    private fun getDefaultRefreshRate(): Float {
        return (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.refreshRate
    }

    fun sendKeyEvent(
        action: Int,
        keyCode: Int,
        port: Int = 0,
    ) {
        queueEvent { LibretroDroid.onKeyEvent(port, action, keyCode) }
    }

    fun sendMotionEvent(
        source: Int,
        xAxis: Float,
        yAxis: Float,
        port: Int = 0,
    ) {
        queueEvent { LibretroDroid.onMotionEvent(port, source, xAxis, yAxis) }
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        val position =
            when (event?.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    normalizeTouchCoordinates(event.x, event.y)
                }

                MotionEvent.ACTION_UP -> {
                    TOUCH_EVENT_OUTSIDE
                }

                else -> null
            }

        if (position != null) {
            if (Thread.currentThread().name.startsWith("GLThread")) {
                LibretroDroid.onTouchEvent(position.x, position.y)
            } else {
                queueEvent {
                    if (!isDestroyed.get()) {
                        LibretroDroid.onTouchEvent(position.x, position.y)
                    }
                }
            }
        }

        return true
    }

    private fun clamp(
        x: Float,
        min: Float,
        max: Float,
    ) = minOf(maxOf(x, min), max)

    private fun normalizeTouchCoordinates(
        x: Float,
        y: Float,
    ): PointF {
        val x = clamp(2f * x / width - 1f, -1f, +1f)
        val y = clamp(2f * y / height - 1f, -1f, +1f)
        return PointF(x, y)
    }

    fun serializeState(useEmulationThread: Boolean = true): ByteArray {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.serializeState()
        }
    }

    fun serializeStateBounded(timeoutMs: Long = DEFAULT_SERIALIZE_TIMEOUT_MS): ByteArray? {
        return runOnEmulationThreadBounded(true, timeoutMs, null) {
            LibretroDroid.serializeState()
        }
    }

    fun setCheat(
        index: Int,
        enable: Boolean,
        code: String,
        useEmulationThread: Boolean = true,
    ) {
        runOnEmulationThread(useEmulationThread) {
            LibretroDroid.setCheat(index, enable, code)
        }
    }

    fun resetCheat(useEmulationThread: Boolean = true) {
        runOnEmulationThread(useEmulationThread) {
            LibretroDroid.resetCheat()
        }
    }

    fun setHardcoreMode(
        enabled: Boolean,
        useEmulationThread: Boolean = true,
    ): Boolean {
        return runOnEmulationThreadBounded(useEmulationThread, 8000L, false) {
            LibretroDroid.setHardcoreMode(enabled)
        }
    }

    /** Returns 0 if pause is allowed, or remaining frames (>0) required before pausing is allowed. */
    fun canPauseAchievements(): Int {
        return LibretroDroid.canPauseAchievements()
    }

    fun idleAchievements() {
        LibretroDroid.idleAchievements()
    }

    fun unserializeState(
        data: ByteArray,
        useEmulationThread: Boolean = true,
    ): Boolean {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.unserializeState(data)
        }
    }

    fun serializeSRAM(useEmulationThread: Boolean = true): ByteArray {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.serializeSRAM()
        }
    }

    fun serializeSRAMBounded(timeoutMs: Long = DEFAULT_SERIALIZE_TIMEOUT_MS): ByteArray? {
        return runOnEmulationThreadBounded(true, timeoutMs, null) {
            LibretroDroid.serializeSRAM()
        }
    }

    /** The cartridge clock, to save next to the battery save; empty when the game has none. */
    fun serializeRTC(useEmulationThread: Boolean = true): ByteArray {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.serializeRTC()
        }
    }

    fun serializeRTCBounded(timeoutMs: Long = DEFAULT_SERIALIZE_TIMEOUT_MS): ByteArray? {
        return runOnEmulationThreadBounded(true, timeoutMs, null) {
            LibretroDroid.serializeRTC()
        }
    }

    fun unserializeSRAM(
        data: ByteArray,
        useEmulationThread: Boolean = true,
    ): Boolean {
        return runOnEmulationThread(useEmulationThread) {
            LibretroDroid.unserializeSRAM(data)
        }
    }

    fun reset(useEmulationThread: Boolean = true) =
        runOnEmulationThread(useEmulationThread) {
            LibretroDroid.reset()
        }

    fun getGLRetroEvents(): Flow<GLRetroEvents> {
        return merge(
            surfaceCreatedState.filter { it }.map { GLRetroEvents.SurfaceCreated },
            retroGLEventsSubject,
        )
    }

    fun getGLRetroErrors(): Flow<Int> {
        return retroGLIssuesErrors
    }

    fun getRumbleEvents(): Flow<RumbleEvent> {
        return rumbleEventsSubject
    }

    fun getAchievementEvents(): Flow<AchievementEvent> {
        return AchievementsBridge.events()
    }

    fun getAchievementsSnapshot(): AchievementsSnapshot {
        return LibretroDroid.getAchievementsSnapshot()
    }

    fun getControllers(): Array<Array<Controller>> {
        return LibretroDroid.getControllers()
    }

    fun setControllerType(
        port: Int,
        type: Int,
    ) {
        LibretroDroid.setControllerType(port, type)
    }

    fun getVariables(): Array<Variable> {
        return LibretroDroid.getVariables()
    }

    fun updateVariables(vararg variables: Variable) {
        val copy = variables.copyOf()
        if (Thread.currentThread().name.startsWith("GLThread")) {
            copy.forEach { LibretroDroid.updateVariable(it) }
        } else {
            queueEvent {
                if (!isDestroyed.get()) {
                    copy.forEach { LibretroDroid.updateVariable(it) }
                }
            }
        }
    }

    fun getAvailableDisks(useEmulationThread: Boolean = true): Int {
        return runOnEmulationThreadBounded(useEmulationThread, 1000L, 0) {
            LibretroDroid.availableDisks()
        }
    }

    fun getCurrentDisk(useEmulationThread: Boolean = true): Int {
        return runOnEmulationThreadBounded(useEmulationThread, 1000L, 0) {
            LibretroDroid.currentDisk()
        }
    }

    fun changeDisk(
        index: Int,
        useEmulationThread: Boolean = true,
    ) {
        runOnEmulationThread(useEmulationThread) { LibretroDroid.changeDisk(index) }
    }

    private fun getGLESVersion(context: Context): Int {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return if (activityManager.deviceConfigurationInfo.reqGlEsVersion >= 0x30000) {
            3
        } else {
            2
        }
    }

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent?,
    ): Boolean {
        val mappedKey = GamepadsManager.getGamepadKeyEvent(keyCode)
        val port = (event?.device?.controllerNumber ?: 0) - 1

        if (event != null && port >= 0 && keyCode in GamepadsManager.GAMEPAD_KEYS) {
            sendKeyEvent(KeyEvent.ACTION_DOWN, mappedKey, port)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent?,
    ): Boolean {
        val mappedKey = GamepadsManager.getGamepadKeyEvent(keyCode)
        val port = (event?.device?.controllerNumber ?: 0) - 1

        if (event != null && port >= 0 && keyCode in GamepadsManager.GAMEPAD_KEYS) {
            sendKeyEvent(KeyEvent.ACTION_UP, mappedKey, port)
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        val port = (event?.device?.controllerNumber ?: 0) - 1
        if (port >= 0) {
            when (event?.source) {
                InputDevice.SOURCE_JOYSTICK -> {
                    sendMotionEvent(
                        MOTION_SOURCE_DPAD,
                        event.getAxisValue(MotionEvent.AXIS_HAT_X),
                        event.getAxisValue(MotionEvent.AXIS_HAT_Y),
                        port,
                    )
                    sendMotionEvent(
                        MOTION_SOURCE_ANALOG_LEFT,
                        event.getAxisValue(MotionEvent.AXIS_X),
                        event.getAxisValue(MotionEvent.AXIS_Y),
                        port,
                    )
                    sendMotionEvent(
                        MOTION_SOURCE_ANALOG_RIGHT,
                        event.getAxisValue(MotionEvent.AXIS_Z),
                        event.getAxisValue(MotionEvent.AXIS_RZ),
                        port,
                    )
                }
            }
        }
        return super.onGenericMotionEvent(event)
    }

    // These functions are called only after the GLSurfaceView has been created.
    private inner class RenderLifecycleObserver : LifecycleObserver {
        @OnLifecycleEvent(Lifecycle.Event.ON_RESUME)
        private fun resume() =
            catchExceptions {
                LibretroDroid.resume()
                onResume()
                isEmulationReady = true
            }

        @OnLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        private fun pause() =
            catchExceptions {
                isEmulationReady = false
                closePerfHintSession()
                onPause()
                LibretroDroid.pause()
            }
    }

    private fun applyGLThreadPriority() {
        glThread = Thread.currentThread()
        runCatching {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        }.onFailure {
            Thread.currentThread().priority = (Thread.NORM_PRIORITY + 1).coerceAtMost(Thread.MAX_PRIORITY)
        }
    }

    private fun ensurePerfHintSession() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val tid = Process.myTid()
        val targetNs = computeAdpfTargetFromCore()
        synchronized(perfHintLock) {
            if (perfHintSession != null && perfHintThreadId == tid) {
                if (++perfHintTargetCheckCounter >= TARGET_REFRESH_CHECK_INTERVAL) {
                    perfHintTargetCheckCounter = 0
                    if (targetNs != perfHintTargetNs) {
                        val session = perfHintSession as? PerformanceHintManager.Session
                        runCatching { session?.updateTargetWorkDuration(targetNs) }
                        perfHintTargetNs = targetNs
                    }
                }
                return
            }
            if (perfHintAttempted && perfHintThreadId == tid) return
            // Close any previous session (e.g. if GLThread was recreated with a new tid).
            (perfHintSession as? PerformanceHintManager.Session)?.let { stale ->
                runCatching { stale.close() }
            }
            perfHintSession = null
            perfHintAttempted = true
            perfHintThreadId = tid
            perfHintTargetNs = targetNs
            perfHintTargetCheckCounter = 0
            runCatching {
                val mgr = context.getSystemService(PerformanceHintManager::class.java)
                if (mgr == null) {
                    Log.i(TAG_LOG, "ADPF PerformanceHintManager unavailable on this device")
                    return
                }
                val created = mgr.createHintSession(intArrayOf(tid), targetNs)
                perfHintSession = created
                Log.i(
                    TAG_LOG,
                    "ADPF createHintSession tid=$tid targetNs=$targetNs active=${created != null}",
                )
            }.onFailure {
                Log.w(TAG_LOG, "Unable to create ADPF PerformanceHintManager session", it)
            }
        }
    }

    private fun computeAdpfTargetFromCore(): Long {
        val raw = runCatching { LibretroDroid.getTargetFrameDurationNanos() }.getOrDefault(0L)
        return if (raw > 0L) raw.coerceIn(MIN_TARGET_FRAME_DURATION_NS, MAX_TARGET_FRAME_DURATION_NS) else DEFAULT_TARGET_FRAME_DURATION_NS
    }

    private fun reportPerfHintDuration(workNanos: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val clamped = workNanos.coerceIn(MIN_REPORT_WORK_NS, MAX_REPORT_WORK_NS)
        synchronized(perfHintLock) {
            val session = perfHintSession as? PerformanceHintManager.Session ?: return
            runCatching {
                session.reportActualWorkDuration(clamped)
            }
        }
    }

    private fun closePerfHintSession() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            synchronized(perfHintLock) {
                val session = perfHintSession as? PerformanceHintManager.Session
                perfHintSession = null
                perfHintAttempted = false
                perfHintThreadId = -1
                perfHintTargetCheckCounter = 0
                runCatching { session?.close() }
            }
        }
    }

    inner class Renderer : GLSurfaceView.Renderer {
        override fun onDrawFrame(gl: GL10) =
            catchExceptions {
                if (isEmulationReady && !emulationHeld) {
                    ensurePerfHintSession()
                    // Native step() returns pure core+render active duration (excluding fpsSync->wait() sleep).
                    val activeWorkNs = LibretroDroid.step(this@GLRetroView)
                    if (activeWorkNs > 0L) {
                        reportPerfHintDuration(activeWorkNs)
                    }
                    retroGLEventsSubject.tryEmit(GLRetroEvents.FrameRendered)
                }
            }

        override fun onSurfaceChanged(
            gl: GL10,
            width: Int,
            height: Int,
        ) = catchExceptions {
            applyGLThreadPriority()
            LibretroDroid.onSurfaceChanged(width, height)
        }

        override fun onSurfaceCreated(
            gl: GL10,
            config: EGLConfig,
        ) = catchExceptions {
            if (isDestroyed.get()) return@catchExceptions
            applyGLThreadPriority()
            if (isGameLoaded) {
                // EGL context was lost and recreated while the game remained loaded: rebuild GL state
                // and trigger core hw_context_reset() instead of leaving a permanently black screen.
                LibretroDroid.onSurfaceCreated()
            } else {
                initializeCore()
            }
            val wasAlreadyCreated = surfaceCreatedState.value
            surfaceCreatedState.value = true
            // First creation is emitted via surfaceCreatedState in getGLRetroEvents() merge.
            if (wasAlreadyCreated) {
                retroGLEventsSubject.tryEmit(GLRetroEvents.SurfaceCreated)
            }
        }
    }

    // These functions are called from the GL thread.
    private fun initializeCore() =
        catchExceptions {
            if (isGameLoaded || isDestroyed.get()) return@catchExceptions
            when {
                data.gameFilePath != null -> loadGameFromPath(data.gameFilePath!!)
                data.gameFileBytes != null -> loadGameFromBytes(data.gameFileBytes!!)
                data.gameVirtualFiles.isNotEmpty() -> loadGameFromVirtualFiles(data.gameVirtualFiles)
            }
            data.saveRAMState?.let {
                val restored = LibretroDroid.unserializeSRAM(it)
                if (!restored) {
                    Log.w(TAG_LOG, "Failed to restore initial SRAM (${it.size} bytes)")
                }
                data.saveRAMState = null
            }
            data.rtcState?.let {
                LibretroDroid.unserializeRTC(it)
                data.rtcState = null
            }
            LibretroDroid.onSurfaceCreated()
            isGameLoaded = true

            KtUtils.runOnUIThread {
                lifecycle?.addObserver(RenderLifecycleObserver())
            }
        }

    private fun loadGameFromVirtualFiles(virtualFiles: List<VirtualFile>) {
        if (!virtualFilesTransferred.compareAndSet(false, true)) {
            Log.w(TAG_LOG, "Virtual files already transferred or closed; skipping loadGameFromVirtualFiles")
            return
        }
        val detachedVirtualFiles = ArrayList<DetachedVirtualFile>(virtualFiles.size)
        try {
            for (vf in virtualFiles) {
                detachedVirtualFiles.add(DetachedVirtualFile(vf.virtualPath, vf.fileDescriptor.detachFd()))
            }
        } catch (e: Throwable) {
            detachedVirtualFiles.forEach { detached ->
                runCatching { android.os.ParcelFileDescriptor.adoptFd(detached.fileDescriptor).close() }
            }
            virtualFiles.forEach { vf -> runCatching { vf.fileDescriptor.close() } }
            throw e
        }
        LibretroDroid.loadGameFromVirtualFiles(detachedVirtualFiles)
    }

    private fun closeUndetachedVirtualFiles() {
        if (!virtualFilesTransferred.compareAndSet(false, true)) return
        data.gameVirtualFiles.forEach { vf ->
            runCatching { vf.fileDescriptor.close() }
        }
    }

    private fun loadGameFromBytes(gameFileBytes: ByteArray) {
        LibretroDroid.loadGameFromBytes(gameFileBytes)
    }

    private fun loadGameFromPath(gameFilePath: String) {
        LibretroDroid.loadGameFromPath(gameFilePath)
    }

    private fun catchExceptions(block: () -> Unit) {
        try {
            if (isAborted) return
            block()
        } catch (e: RetroException) {
            GlobalScope.launch {
                retroGLIssuesErrors.emit(e.errorCode)
            }
            isAborted = true
        } catch (e: Exception) {
            Log.e(TAG_LOG, "Error in GLRetroView", e)
            GlobalScope.launch {
                retroGLIssuesErrors.emit(LibretroDroid.ERROR_GENERIC)
            }
        }
    }

    private fun <T> runOnEmulationThread(
        useEmulationThread: Boolean,
        block: () -> T,
    ): T {
        if (!useEmulationThread || Thread.currentThread().name.startsWith("GLThread")) {
            return block()
        }

        val latch = CountDownLatch(1)
        var result: T? = null
        queueEvent {
            result = block()
            latch.countDown()
        }

        latch.awaitUninterruptibly()
        return result!!
    }

    private fun <T> runOnEmulationThreadBounded(
        useEmulationThread: Boolean,
        timeoutMs: Long,
        fallback: T,
        block: () -> T,
    ): T {
        if (!useEmulationThread || Thread.currentThread().name.startsWith("GLThread")) {
            return block()
        }
        if (!isGameLoaded || isDestroyed.get()) {
            return fallback
        }

        val latch = CountDownLatch(1)
        val expired = AtomicBoolean(false)
        var result: T? = null
        queueEvent {
            if (!expired.get() && !isDestroyed.get()) {
                result = block()
            }
            latch.countDown()
        }

        return if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            result ?: fallback
        } else {
            expired.set(true)
            fallback
        }
    }

    private fun buildShader(config: ShaderConfig): GLRetroShader {
        return when (config) {
            is ShaderConfig.Default -> GLRetroShader(LibretroDroid.SHADER_DEFAULT)
            is ShaderConfig.CRT -> GLRetroShader(LibretroDroid.SHADER_CRT)
            is ShaderConfig.LCD -> GLRetroShader(LibretroDroid.SHADER_LCD)
            is ShaderConfig.Sharp -> GLRetroShader(LibretroDroid.SHADER_SHARP)
            is ShaderConfig.CUT ->
                GLRetroShader(
                    LibretroDroid.SHADER_UPSCALE_CUT,
                    buildParams(
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_USE_DYNAMIC_BLEND to
                            toParam(config.useDynamicBlend),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_BLEND_MIN_CONTRAST_EDGE to
                            toParam(config.blendMinContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_BLEND_MAX_CONTRAST_EDGE to
                            toParam(config.blendMaxContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_BLEND_MIN_SHARPNESS to
                            toParam(config.blendMinSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_BLEND_MAX_SHARPNESS to
                            toParam(config.blendMaxSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_STATIC_BLEND_SHARPNESS to
                            toParam(config.staticSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_EDGE_USE_FAST_LUMA to
                            toParam(config.edgeUseFastLuma),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_EDGE_MIN_VALUE to
                            toParam(config.edgeMinValue),
                        LibretroDroid.SHADER_UPSCALE_CUT_PARAM_EDGE_MIN_CONTRAST to
                            toParam(config.edgeMinContrast),
                    ),
                )

            is ShaderConfig.CUT2 ->
                GLRetroShader(
                    LibretroDroid.SHADER_UPSCALE_CUT2,
                    buildParams(
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_USE_DYNAMIC_BLEND to
                            toParam(config.useDynamicBlend),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_BLEND_MIN_CONTRAST_EDGE to
                            toParam(config.blendMinContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_BLEND_MAX_CONTRAST_EDGE to
                            toParam(config.blendMaxContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_BLEND_MIN_SHARPNESS to
                            toParam(config.blendMinSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_BLEND_MAX_SHARPNESS to
                            toParam(config.blendMaxSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_STATIC_BLEND_SHARPNESS to
                            toParam(config.staticSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_EDGE_USE_FAST_LUMA to
                            toParam(config.edgeUseFastLuma),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_SOFT_EDGES_SHARPENING to
                            toParam(config.softEdgesSharpening),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_SOFT_EDGES_SHARPENING_AMOUNT to
                            toParam(config.softEdgesSharpeningAmount),
                        LibretroDroid.SHADER_UPSCALE_CUT2_PARAM_HARD_EDGES_SEARCH_MAX_ERROR to
                            toParam(config.hardEdgesSearchMaxError),
                    ),
                )

            is ShaderConfig.CUT3 ->
                GLRetroShader(
                    LibretroDroid.SHADER_UPSCALE_CUT3,
                    buildParams(
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_USE_DYNAMIC_BLEND to
                            toParam(config.useDynamicBlend),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_BLEND_MIN_CONTRAST_EDGE to
                            toParam(config.blendMinContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_BLEND_MAX_CONTRAST_EDGE to
                            toParam(config.blendMaxContrastEdge),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_BLEND_MIN_SHARPNESS to
                            toParam(config.blendMinSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_BLEND_MAX_SHARPNESS to
                            toParam(config.blendMaxSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_STATIC_BLEND_SHARPNESS to
                            toParam(config.staticSharpness),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_EDGE_USE_FAST_LUMA to
                            toParam(config.edgeUseFastLuma),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_SOFT_EDGES_SHARPENING to
                            toParam(config.softEdgesSharpening),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_SOFT_EDGES_SHARPENING_AMOUNT to
                            toParam(config.softEdgesSharpeningAmount),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_HARD_EDGES_SEARCH_MAX_ERROR to
                            toParam(config.hardEdgesSearchMaxError),
                        LibretroDroid.SHADER_UPSCALE_CUT3_PARAM_HARD_EDGES_SEARCH_MAX_DISTANCE to
                            toParam(config.hardEdgesSearchMaxDistance),
                    ),
                )
        }
    }

    private fun toParam(param: Float): String {
        return param.toString()
    }

    private fun toParam(param: Boolean): String {
        return if (param) {
            "1"
        } else {
            "0"
        }
    }

    private fun toParam(param: Int): String {
        return param.toString()
    }

    private fun buildParams(vararg pairs: Pair<String, String?>): Map<String, String> {
        return pairs
            .filter { (key, value) -> value != null }
            .associate { (key, value) -> key to value!! }
    }

    /** This function gets called from the jni side.*/
    private fun sendRumbleEvent(
        port: Int,
        strengthWeak: Float,
        strengthStrong: Float,
    ) {
        lifecycle?.coroutineScope?.launch {
            rumbleEventsSubject.emit(RumbleEvent(port, strengthWeak, strengthStrong))
        }
    }

    private fun refreshAspectRatio() {
        runOnEmulationThread(true) {
            LibretroDroid.refreshAspectRatio()
        }
    }

    sealed class GLRetroEvents {
        object FrameRendered : GLRetroEvents()

        object SurfaceCreated : GLRetroEvents()
    }

    companion object {
        private val TAG_LOG = GLRetroView::class.java.simpleName

        const val MOTION_SOURCE_DPAD = LibretroDroid.MOTION_SOURCE_DPAD
        const val MOTION_SOURCE_ANALOG_LEFT = LibretroDroid.MOTION_SOURCE_ANALOG_LEFT
        const val MOTION_SOURCE_ANALOG_RIGHT = LibretroDroid.MOTION_SOURCE_ANALOG_RIGHT
        const val MOTION_SOURCE_POINTER = LibretroDroid.MOTION_SOURCE_POINTER

        const val ERROR_LOAD_LIBRARY = LibretroDroid.ERROR_LOAD_LIBRARY
        const val ERROR_LOAD_GAME = LibretroDroid.ERROR_LOAD_GAME
        const val ERROR_GL_NOT_COMPATIBLE = LibretroDroid.ERROR_GL_NOT_COMPATIBLE
        const val ERROR_SERIALIZATION = LibretroDroid.ERROR_SERIALIZATION
        const val ERROR_CHEAT = LibretroDroid.ERROR_CHEAT

        const val AUDIO_FILTER_OFF = LibretroDroid.AUDIO_FILTER_OFF
        const val AUDIO_FILTER_SMOOTH = LibretroDroid.AUDIO_FILTER_SMOOTH
        const val AUDIO_FILTER_GAME_BOY = LibretroDroid.AUDIO_FILTER_GAME_BOY
        const val AUDIO_FILTER_GAME_BOY_COLOR = LibretroDroid.AUDIO_FILTER_GAME_BOY_COLOR
        const val ERROR_GENERIC = LibretroDroid.ERROR_GENERIC

        const val FAST_FORWARD_AUDIO_KEEP_PITCH = LibretroDroid.FAST_FORWARD_AUDIO_KEEP_PITCH
        const val FAST_FORWARD_AUDIO_CLASSIC = LibretroDroid.FAST_FORWARD_AUDIO_CLASSIC
        const val FAST_FORWARD_AUDIO_MUTE = LibretroDroid.FAST_FORWARD_AUDIO_MUTE

        private val TOUCH_EVENT_OUTSIDE = PointF(-10f, 10f)

        private const val DEFAULT_TARGET_FRAME_DURATION_NS = 16_666_667L
        private const val DESTROY_MAIN_WAIT_MS = 750L
        private const val DESTROY_BG_WAIT_MS = 3000L
        private const val DEFAULT_SERIALIZE_TIMEOUT_MS = 1500L
        private const val MIN_TARGET_FRAME_DURATION_NS = 1_000_000L
        private const val MAX_TARGET_FRAME_DURATION_NS = 100_000_000L
        private const val TARGET_REFRESH_CHECK_INTERVAL = 30
        private const val MIN_REPORT_WORK_NS = 100_000L
        private const val MAX_REPORT_WORK_NS = 100_000_000L

        internal fun computeAdpfTargetDurationNanos(
            contentFps: Double,
            frameSpeed: Int,
        ): Long {
            val fps = if (contentFps > 0.0 && contentFps.isFinite()) contentFps else 60.0
            val speed = frameSpeed.coerceAtLeast(1).toDouble()
            return Math.round(1_000_000_000.0 / (fps * speed))
                .coerceIn(MIN_TARGET_FRAME_DURATION_NS, MAX_TARGET_FRAME_DURATION_NS)
        }
    }
}
