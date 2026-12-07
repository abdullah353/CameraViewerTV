package com.home.cameraviewer.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.home.cameraviewer.R
import com.home.cameraviewer.data.Camera
import com.home.cameraviewer.data.CameraConfig
import com.home.cameraviewer.data.NvrRepository
import com.home.cameraviewer.player.FullscreenPlayerActivity
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer

class MainActivity : AppCompatActivity() {

    private var libVLC: LibVLC? = null
    private val mediaPlayers = mutableListOf<MediaPlayer>()
    private val cameraViews = mutableListOf<FrameLayout>()
    private var cameras = listOf<Camera>()
    private var selectedIndex = 0
    private var rootLayout: FrameLayout? = null
    private var gridLayout: LinearLayout? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize LibVLC with optimized options for fast RTSP startup
        val options = arrayListOf(
            "--rtsp-tcp",              // TCP for reliability
            "--network-caching=150",   // Lower = faster start (was 300)
            "--live-caching=150",
            "--file-caching=0",        // No file cache for live
            "--clock-jitter=0",
            "--clock-synchro=0",
            "--no-audio",              // Mute in grid view
            "--drop-late-frames",
            "--skip-frames",
            "--avcodec-fast",          // Faster decoding
            "--avcodec-threads=2",     // Multi-threaded decode
            "--no-spu",                // No subtitles
            "--no-osd"                 // No on-screen display
        )
        libVLC = LibVLC(this, options)

        // Show loading screen
        rootLayout = FrameLayout(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val loadingLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val progressBar = ProgressBar(this).apply {
            isIndeterminate = true
        }
        loadingLayout.addView(progressBar)

        val loadingText = TextView(this).apply {
            text = "Discovering cameras..."
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 18f
            setPadding(0, 24, 0, 0)
        }
        loadingLayout.addView(loadingText)

        rootLayout?.addView(loadingLayout)
        setContentView(rootLayout)

        // Discover cameras from NVR
        NvrRepository.discoverCameras(object : NvrRepository.CameraCallback {
            override fun onCamerasLoaded(discoveredCameras: List<Camera>) {
                mainHandler.post {
                    cameras = discoveredCameras
                    rootLayout?.removeAllViews()
                    buildCameraGrid()
                }
            }

            override fun onError(error: String) {
                mainHandler.post {
                    loadingText.text = "Using cached config..."
                }
            }
        })
    }

    private fun buildCameraGrid() {
        val columns = CameraConfig.gridColumns

        gridLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF000000.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Calculate rows needed
        val rows = (cameras.size + columns - 1) / columns

        var cameraIndex = 0
        for (row in 0 until rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }

            for (col in 0 until columns) {
                if (cameraIndex < cameras.size) {
                    val camera = cameras[cameraIndex]
                    val cameraView = createCameraView(camera, cameraIndex)
                    cameraViews.add(cameraView)

                    rowLayout.addView(cameraView, LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1f
                    ))
                    cameraIndex++
                } else {
                    // Empty space for incomplete row
                    val emptyView = View(this).apply {
                        setBackgroundColor(0xFF111111.toInt())
                    }
                    rowLayout.addView(emptyView, LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1f
                    ))
                }
            }

            gridLayout?.addView(rowLayout)
        }

        rootLayout?.addView(gridLayout)
        if (cameraViews.isNotEmpty()) {
            updateSelection()
        }
    }

    private fun createCameraView(camera: Camera, index: Int): FrameLayout {
        return FrameLayout(this).apply {
            setBackgroundColor(0xFF111111.toInt())

            // Surface view for VLC
            val surfaceView = SurfaceView(this@MainActivity).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            addView(surfaceView)

            // Camera name label
            val label = TextView(this@MainActivity).apply {
                text = camera.name
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 14f
                setPadding(16, 8, 16, 8)
                setBackgroundColor(0x88000000.toInt())
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
                }
            }
            addView(label)

            tag = index

            // Create VLC media player
            val mediaPlayer = MediaPlayer(libVLC)
            mediaPlayers.add(mediaPlayer)

            // Attach surface when ready
            surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    mediaPlayer.vlcVout.setVideoSurface(holder.surface, holder)
                    mediaPlayer.vlcVout.attachViews()

                    // Start playing with optimized settings
                    val media = Media(libVLC, Uri.parse(camera.rtspUrl))
                    media.setHWDecoderEnabled(true, false)  // Try HW first, fallback to SW
                    media.addOption(":rtsp-tcp")
                    media.addOption(":network-caching=150")
                    media.addOption(":live-caching=150")
                    media.addOption(":no-audio")
                    mediaPlayer.media = media
                    mediaPlayer.volume = 0
                    media.release()
                    mediaPlayer.play()
                }

                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                    mediaPlayer.vlcVout.setWindowSize(width, height)
                }

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    mediaPlayer.vlcVout.detachViews()
                }
            })

            // Handle errors
            mediaPlayer.setEventListener { event ->
                if (event.type == MediaPlayer.Event.EncounteredError) {
                    mainHandler.post {
                        label.text = "${camera.name} - Offline"
                        label.setBackgroundColor(0xFFCC0000.toInt())
                    }
                }
            }
        }
    }

    private fun updateSelection() {
        cameraViews.forEachIndexed { index, view ->
            if (index == selectedIndex) {
                view.foreground = resources.getDrawable(R.drawable.selected_border, null)
            } else {
                view.foreground = null
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (cameraViews.isEmpty()) return super.onKeyDown(keyCode, event)

        val columns = CameraConfig.gridColumns
        val total = cameraViews.size

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (selectedIndex >= columns) {
                    selectedIndex -= columns
                    updateSelection()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (selectedIndex + columns < total) {
                    selectedIndex += columns
                    updateSelection()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (selectedIndex > 0) {
                    selectedIndex--
                    updateSelection()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (selectedIndex < total - 1) {
                    selectedIndex++
                    updateSelection()
                }
                return true
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                openFullscreen(selectedIndex)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun openFullscreen(index: Int) {
        if (index >= cameras.size) return

        val camera = cameras[index]
        // Use main stream for fullscreen (better quality)
        val mainStreamUrl = CameraConfig.buildMainStreamUrl(camera.id)

        val intent = Intent(this, FullscreenPlayerActivity::class.java).apply {
            putExtra("camera_name", camera.name)
            putExtra("rtsp_url", mainStreamUrl)
        }
        startActivity(intent)
    }

    override fun onResume() {
        super.onResume()
        mediaPlayers.forEach { it.play() }
    }

    override fun onPause() {
        super.onPause()
        mediaPlayers.forEach { it.pause() }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayers.forEach {
            it.stop()
            it.release()
        }
        mediaPlayers.clear()
        cameraViews.clear()
        libVLC?.release()
        libVLC = null
    }
}
