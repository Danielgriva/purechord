package com.purechord.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.purechord.app.MainActivity
import com.purechord.app.R
import com.purechord.app.model.CallPhase
import com.purechord.app.model.StudioCallState
import com.purechord.app.webrtc.PureChordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import kotlin.math.abs

/**
 * Ultra-compact vertical floating call overlay displayed while using other apps.
 * - Both cameras OFF: tiny 48dp x ~146dp vertical capsule with only Mute, Open Cam, Hang Up.
 * - Either camera ON: compact 96dp x ~188dp vertical live video card with Mute, Cam, Hang Up below.
 */
class FloatingCallOverlay(
    private val context: Context,
    private val engine: PureChordEngine,
) {
    private enum class VideoTarget { NONE, REMOTE, LOCAL }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var stateJob: Job? = null

    private var videoContainer: FrameLayout? = null
    private var videoRenderer: SurfaceViewRenderer? = null
    private var controlsContainer: LinearLayout? = null
    private var statusDotView: View? = null
    private var dragHandle: FrameLayout? = null
    private var muteButton: ImageButton? = null
    private var camButton: ImageButton? = null
    private var hangUpButton: ImageButton? = null

    private var showingVideoLayout: Boolean? = null
    private var currentVideoTarget: VideoTarget = VideoTarget.NONE
    private var lastUsingFrontCam: Boolean = true
    private var lastMicMuted: Boolean? = null
    private var lastVideoEnabled: Boolean? = null
    private var lastPhase: CallPhase? = null

    val isShowing: Boolean
        get() = rootView != null

    fun show() {
        mainHandler.post {
            if (rootView != null) return@post
            if (!Settings.canDrawOverlays(context)) return@post
            if (engine.state.value.phase == CallPhase.LOBBY) return@post

            val dm = context.resources.displayMetrics
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (dm.widthPixels - dp(60)).coerceAtLeast(dp(8))
                y = (dm.heightPixels * 0.28f).toInt()
            }
            layoutParams = params

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                elevation = dp(10).toFloat()
            }

            // Compact top handle with live dot (tap to reopen full screen, drag to move)
            val dot = View(context).apply {
                layoutParams = FrameLayout.LayoutParams(dp(7), dp(7), Gravity.CENTER)
                background = circleDrawable(COLOR_LIVE_GREEN)
            }
            statusDotView = dot

            val handle = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(18),
                )
                addView(dot)
            }
            dragHandle = handle
            attachDragAndTap(handle, onTap = { openMainApp(requestCamera = false) })

            // Rounded vertical video viewport (shown only when either camera is ON)
            val videoBox = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(88), dp(140)).apply {
                    bottomMargin = dp(5)
                }
                background = roundedRectDrawable(Color.BLACK, dp(12).toFloat(), null)
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dp(12).toFloat())
                    }
                }
                visibility = View.GONE
            }
            videoContainer = videoBox
            attachDragAndTap(videoBox, onTap = { openMainApp(requestCamera = false) })

            // Controls container: vertical stack when audio-only, compact horizontal row under video
            val controls = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            controlsContainer = controls

            val muteBtn = createActionButton(
                iconRes = R.drawable.ic_pip_mic,
                contentDesc = "Mute",
                bgColor = COLOR_BTN_BG,
                iconTint = COLOR_IVORY,
            ) {
                engine.toggleMicMute()
            }
            val camBtn = createActionButton(
                iconRes = R.drawable.ic_pip_cam_off,
                contentDesc = "Open Cam",
                bgColor = COLOR_BTN_BG,
                iconTint = COLOR_IVORY,
            ) {
                handleCameraTap()
            }
            val hangBtn = createActionButton(
                iconRes = R.drawable.ic_pip_hangup,
                contentDesc = "Hang Up",
                bgColor = COLOR_CRIMSON,
                iconTint = Color.WHITE,
            ) {
                hide()
                engine.leaveRoom()
            }

            muteButton = muteBtn
            camButton = camBtn
            hangUpButton = hangBtn

            controls.addView(muteBtn)
            controls.addView(camBtn)
            controls.addView(hangBtn)

            container.addView(handle)
            container.addView(videoBox)
            container.addView(controls)
            attachDragAndTap(container, onTap = { openMainApp(requestCamera = false) })

            try {
                windowManager.addView(container, params)
                rootView = container
                showingVideoLayout = null
                lastMicMuted = null
                lastVideoEnabled = null
                lastPhase = null
                startObservingState()
            } catch (_: Throwable) {
                rootView = null
            }
        }
    }

    fun hide() {
        mainHandler.post {
            stateJob?.cancel()
            stateJob = null
            detachAndReleaseVideoRenderer()

            val view = rootView
            if (view != null) {
                try {
                    windowManager.removeView(view)
                } catch (_: Throwable) {
                }
            }
            rootView = null
            layoutParams = null
            videoContainer = null
            controlsContainer = null
            statusDotView = null
            dragHandle = null
            muteButton = null
            camButton = null
            hangUpButton = null
            showingVideoLayout = null
            currentVideoTarget = VideoTarget.NONE
        }
    }

    private fun startObservingState() {
        stateJob?.cancel()
        stateJob = scope.launch {
            engine.state.collectLatest { state ->
                if (state.phase == CallPhase.LOBBY) {
                    hide()
                    return@collectLatest
                }
                applyState(state)
            }
        }
    }

    private fun applyState(state: StudioCallState) {
        val root = rootView ?: return
        val anyVideoOn = state.remoteVideoActive || state.videoEnabled

        // 1. Switch between ultra-tiny vertical voice capsule (48dp) and compact vertical video card (96dp)
        if (showingVideoLayout != anyVideoOn) {
            showingVideoLayout = anyVideoOn
            if (anyVideoOn) {
                root.setPadding(dp(4), dp(4), dp(4), dp(5))
                root.background = roundedRectDrawable(COLOR_BG_VIDEO, dp(16).toFloat(), COLOR_BORDER)
                dragHandle?.visibility = View.GONE
                videoContainer?.visibility = View.VISIBLE
                controlsContainer?.orientation = LinearLayout.HORIZONTAL
                styleButtonsForMode(compactHorizontal = true)
            } else {
                root.setPadding(dp(7), dp(4), dp(7), dp(7))
                root.background = roundedRectDrawable(COLOR_BG_AUDIO, dp(24).toFloat(), COLOR_BORDER)
                dragHandle?.visibility = View.VISIBLE
                videoContainer?.visibility = View.GONE
                controlsContainer?.orientation = LinearLayout.VERTICAL
                styleButtonsForMode(compactHorizontal = false)
            }
            snapInsideScreenBounds()
        }

        // 2. Attach/detach live video renderer cleanly without flicker
        val desiredTarget = when {
            state.remoteVideoActive -> VideoTarget.REMOTE
            state.videoEnabled -> VideoTarget.LOCAL
            else -> VideoTarget.NONE
        }

        if (desiredTarget != currentVideoTarget ||
            (desiredTarget == VideoTarget.LOCAL && lastUsingFrontCam != state.usingFrontCamera)
        ) {
            updateVideoTarget(desiredTarget, state.usingFrontCamera)
        }

        // 3. Update button icons & status dot only when state flags change
        if (lastMicMuted != state.micMuted) {
            lastMicMuted = state.micMuted
            muteButton?.setImageResource(
                if (state.micMuted) R.drawable.ic_pip_mic_off else R.drawable.ic_pip_mic,
            )
            muteButton?.background = circleDrawable(if (state.micMuted) COLOR_AMBER_BG else COLOR_BTN_BG)
            muteButton?.imageTintList = ColorStateList.valueOf(
                if (state.micMuted) COLOR_AMBER else COLOR_IVORY,
            )
        }

        if (lastVideoEnabled != state.videoEnabled) {
            lastVideoEnabled = state.videoEnabled
            camButton?.setImageResource(
                if (state.videoEnabled) R.drawable.ic_pip_cam else R.drawable.ic_pip_cam_off,
            )
            camButton?.background = circleDrawable(if (state.videoEnabled) COLOR_AMBER_BG else COLOR_BTN_BG)
            camButton?.imageTintList = ColorStateList.valueOf(
                if (state.videoEnabled) COLOR_AMBER else COLOR_IVORY,
            )
        }

        if (lastPhase != state.phase || lastMicMuted == true) {
            lastPhase = state.phase
            val dotColor = when {
                state.micMuted -> COLOR_AMBER
                state.phase == CallPhase.CONNECTED -> COLOR_LIVE_GREEN
                else -> COLOR_AMBER
            }
            statusDotView?.background = circleDrawable(dotColor)
        }
    }

    private fun styleButtonsForMode(compactHorizontal: Boolean) {
        val btnSize = if (compactHorizontal) dp(26) else dp(34)
        val iconPad = if (compactHorizontal) dp(5) else dp(7)
        val buttons = listOfNotNull(muteButton, camButton, hangUpButton)

        buttons.forEachIndexed { idx, btn ->
            val lp = LinearLayout.LayoutParams(btnSize, btnSize)
            if (compactHorizontal) {
                if (idx > 0) lp.marginStart = dp(4)
            } else {
                lp.topMargin = if (idx == 0) dp(2) else dp(6)
            }
            btn.layoutParams = lp
            btn.setPadding(iconPad, iconPad, iconPad, iconPad)
        }
    }

    private fun updateVideoTarget(target: VideoTarget, usingFrontCam: Boolean) {
        val box = videoContainer ?: return
        lastUsingFrontCam = usingFrontCam

        if (target == VideoTarget.NONE) {
            detachAndReleaseVideoRenderer()
            currentVideoTarget = VideoTarget.NONE
            return
        }

        val renderer = videoRenderer ?: SurfaceViewRenderer(context).apply {
            init(engine.eglBase.eglBaseContext, null)
            setEnableHardwareScaler(true)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setZOrderMediaOverlay(true)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            box.removeAllViews()
            box.addView(this)
            videoRenderer = this
        }

        when (currentVideoTarget) {
            VideoTarget.REMOTE -> engine.detachRemoteVideoSink(renderer)
            VideoTarget.LOCAL -> engine.detachLocalVideoSink(renderer)
            VideoTarget.NONE -> {}
        }

        when (target) {
            VideoTarget.REMOTE -> {
                renderer.setMirror(false)
                engine.attachRemoteVideoSink(renderer)
            }

            VideoTarget.LOCAL -> {
                renderer.setMirror(usingFrontCam)
                engine.attachLocalVideoSink(renderer)
            }

            VideoTarget.NONE -> {}
        }

        currentVideoTarget = target
    }

    private fun detachAndReleaseVideoRenderer() {
        val renderer = videoRenderer ?: return
        when (currentVideoTarget) {
            VideoTarget.REMOTE -> engine.detachRemoteVideoSink(renderer)
            VideoTarget.LOCAL -> engine.detachLocalVideoSink(renderer)
            VideoTarget.NONE -> {}
        }
        try {
            renderer.release()
        } catch (_: Throwable) {
        }
        videoContainer?.removeAllViews()
        videoRenderer = null
        currentVideoTarget = VideoTarget.NONE
    }

    private fun handleCameraTap() {
        val currentlyOn = engine.state.value.videoEnabled
        val hasCamPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (currentlyOn || hasCamPerm) {
            engine.toggleVideo(cameraPermissionGranted = true)
        } else {
            openMainApp(requestCamera = true)
        }
    }

    private fun openMainApp(requestCamera: Boolean) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            if (requestCamera) {
                putExtra(MainActivity.EXTRA_REQUEST_CAMERA_FROM_OVERLAY, true)
            }
        }
        context.startActivity(intent)
    }

    private fun createActionButton(
        iconRes: Int,
        contentDesc: String,
        bgColor: Int,
        iconTint: Int,
        onClick: () -> Unit,
    ): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            contentDescription = contentDesc
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = circleDrawable(bgColor)
            imageTintList = ColorStateList.valueOf(iconTint)
            setOnClickListener { onClick() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTap(target: View, onTap: () -> Unit) {
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragged = false
        val slopPx = dp(6)

        target.setOnTouchListener { _, event ->
            val params = layoutParams ?: return@setOnTouchListener false
            val root = rootView ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragged = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!dragged && (abs(dx) > slopPx || abs(dy) > slopPx)) {
                        dragged = true
                    }
                    if (dragged) {
                        val dm = context.resources.displayMetrics
                        val maxX = (dm.widthPixels - root.width).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - root.height - dp(24)).coerceAtLeast(0)
                        params.x = (initialX + dx).coerceIn(0, maxX)
                        params.y = (initialY + dy).coerceIn(dp(28), maxY)
                        try {
                            windowManager.updateViewLayout(root, params)
                        } catch (_: Throwable) {
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (dragged) {
                        snapToNearestEdge()
                    } else {
                        onTap()
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun snapToNearestEdge() {
        val params = layoutParams ?: return
        val root = rootView ?: return
        val dm = context.resources.displayMetrics
        val centerX = params.x + root.width / 2
        val margin = dp(6)
        params.x = if (centerX < dm.widthPixels / 2) {
            margin
        } else {
            (dm.widthPixels - root.width - margin).coerceAtLeast(margin)
        }
        try {
            windowManager.updateViewLayout(root, params)
        } catch (_: Throwable) {
        }
    }

    private fun snapInsideScreenBounds() {
        val root = rootView ?: return
        root.post {
            val params = layoutParams ?: return@post
            val currentRoot = rootView ?: return@post
            val dm = context.resources.displayMetrics
            val margin = dp(6)
            val maxX = (dm.widthPixels - currentRoot.width - margin).coerceAtLeast(margin)
            val maxY = (dm.heightPixels - currentRoot.height - dp(24)).coerceAtLeast(dp(28))
            params.x = if (params.x + currentRoot.width / 2 >= dm.widthPixels / 2) {
                maxX
            } else {
                margin
            }
            params.y = params.y.coerceIn(dp(28), maxY)
            try {
                windowManager.updateViewLayout(currentRoot, params)
            } catch (_: Throwable) {
            }
        }
    }

    private fun circleDrawable(fillColor: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
        }
    }

    private fun roundedRectDrawable(fillColor: Int, radiusPx: Float, strokeColor: Int?): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            if (strokeColor != null) {
                setStroke(dp(1), strokeColor)
            }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()
    }

    companion object {
        private val COLOR_BG_AUDIO = Color.parseColor("#EB181512")
        private val COLOR_BG_VIDEO = Color.parseColor("#F2181512")
        private val COLOR_BORDER = Color.parseColor("#423A32")
        private val COLOR_BTN_BG = Color.parseColor("#2A2520")
        private val COLOR_AMBER_BG = Color.parseColor("#3D2B16")
        private val COLOR_AMBER = Color.parseColor("#E2A04F")
        private val COLOR_IVORY = Color.parseColor("#F6F1EA")
        private val COLOR_LIVE_GREEN = Color.parseColor("#4DB87A")
        private val COLOR_CRIMSON = Color.parseColor("#E05252")
    }
}
