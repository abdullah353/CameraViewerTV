package com.home.cameraviewer.player

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.home.cameraviewer.R
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer

class FullscreenPlayerActivity : AppCompatActivity() {

    private var libVLC: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private lateinit var surfaceView: SurfaceView
    private lateinit var cameraNameLabel: TextView
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Hide system UI for true fullscreen
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { controller ->
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val cameraName = intent.getStringExtra("camera_name") ?: "Camera"
        val rtspUrl = intent.getStringExtra("rtsp_url") ?: ""

        // Initialize LibVLC with optimized options for fullscreen
        val options = arrayListOf(
            "--rtsp-tcp",
            "--network-caching=300",   // Slightly higher for stability
            "--live-caching=300",
            "--file-caching=0",
            "--clock-jitter=0",
            "--clock-synchro=0",
            "--drop-late-frames",
            "--skip-frames",
            "--avcodec-fast",
            "--avcodec-threads=4"      // More threads for fullscreen
        )
        libVLC = LibVLC(this, options)

        // Create layout
        val rootLayout = FrameLayout(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Surface view for VLC
        surfaceView = SurfaceView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        rootLayout.addView(surfaceView)

        // Camera name label (top left)
        cameraNameLabel = TextView(this).apply {
            text = cameraName
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 18f
            setPadding(24, 16, 24, 16)
            setBackgroundColor(0x88000000.toInt())
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                topMargin = 32
                leftMargin = 32
            }
        }
        rootLayout.addView(cameraNameLabel)

        // Hint label (bottom center) - shows briefly then fades
        val hintLabel = TextView(this).apply {
            text = getString(R.string.press_back)
            setTextColor(0xAAFFFFFF.toInt())
            textSize = 14f
            setPadding(24, 12, 24, 12)
            setBackgroundColor(0x66000000.toInt())
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = 48
            }
        }
        rootLayout.addView(hintLabel)

        // Fade out hint after 3 seconds
        hintLabel.postDelayed({
            hintLabel.animate().alpha(0f).setDuration(500).start()
        }, 3000)

        setContentView(rootLayout)

        // Initialize player
        initializePlayer(rtspUrl)
    }

    private fun initializePlayer(rtspUrl: String) {
        mediaPlayer = MediaPlayer(libVLC).also { player ->
            surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    player.vlcVout.setVideoSurface(holder.surface, holder)
                    player.vlcVout.attachViews()

                    // Start playing with optimized settings
                    val media = Media(libVLC, Uri.parse(rtspUrl))
                    media.setHWDecoderEnabled(true, false)
                    media.addOption(":rtsp-tcp")
                    media.addOption(":network-caching=300")
                    media.addOption(":live-caching=300")
                    player.media = media
                    media.release()
                    player.play()
                }

                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                    player.vlcVout.setWindowSize(width, height)
                }

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    player.vlcVout.detachViews()
                }
            })

            player.setEventListener { event ->
                if (event.type == MediaPlayer.Event.EncounteredError) {
                    mainHandler.post {
                        cameraNameLabel.text = "${cameraNameLabel.text} - Connection Error"
                        cameraNameLabel.setBackgroundColor(0xFFCC0000.toInt())
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE -> {
                finish()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onResume() {
        super.onResume()
        mediaPlayer?.play()
    }

    override fun onPause() {
        super.onPause()
        mediaPlayer?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        libVLC?.release()
        libVLC = null
    }
}
