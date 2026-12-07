package com.home.cameraviewer.data

/**
 * Camera configuration
 *
 * Copy credentials.example.kt to credentials.kt and fill in your values
 */
data class Camera(
    val id: Int,
    val name: String,
    val rtspUrl: String
)

object CameraConfig {

    // Load from Credentials.kt (not committed to git)
    const val USER = Credentials.USER
    const val PASS = Credentials.PASS
    const val NVR_IP = Credentials.NVR_IP

    // Use sub-streams (x02) for grid view = less bandwidth
    // Use main streams (x01) for fullscreen = better quality
    const val USE_SUBSTREAM_FOR_GRID = true

    // Grid layout: 2 = 2x2, 3 = 3x2
    var gridColumns = 2

    /**
     * Fallback camera list (used if NVR discovery fails)
     */
    val fallbackCameras = listOf(
        Camera(1, "Camera 1", buildRtspUrl(1)),
        Camera(2, "Camera 2", buildRtspUrl(2)),
        Camera(3, "Camera 3", buildRtspUrl(3)),
    )

    fun buildRtspUrl(channel: Int, substream: Boolean = USE_SUBSTREAM_FOR_GRID): String {
        val streamType = if (substream) "02" else "01"
        return "rtsp://$USER:$PASS@$NVR_IP:554/Streaming/Channels/${channel}${streamType}"
    }

    fun buildMainStreamUrl(channel: Int): String = buildRtspUrl(channel, substream = false)
    fun buildSubStreamUrl(channel: Int): String = buildRtspUrl(channel, substream = true)
}
