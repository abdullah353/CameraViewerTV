package com.home.cameraviewer.data

import android.util.Base64
import android.util.Log
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Repository for discovering cameras from Hikvision NVR via ISAPI
 */
object NvrRepository {

    private const val TAG = "NvrRepository"

    interface CameraCallback {
        fun onCamerasLoaded(cameras: List<Camera>)
        fun onError(error: String)
    }

    /**
     * Discover cameras from NVR asynchronously
     */
    fun discoverCameras(callback: CameraCallback) {
        thread {
            try {
                val cameras = fetchCamerasFromNvr()
                if (cameras.isNotEmpty()) {
                    // Adjust grid columns based on camera count
                    CameraConfig.gridColumns = when {
                        cameras.size <= 4 -> 2
                        cameras.size <= 9 -> 3
                        else -> 4
                    }
                    callback.onCamerasLoaded(cameras)
                } else {
                    Log.w(TAG, "No cameras found, using fallback")
                    callback.onCamerasLoaded(CameraConfig.fallbackCameras)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to discover cameras: ${e.message}")
                callback.onError(e.message ?: "Unknown error")
                callback.onCamerasLoaded(CameraConfig.fallbackCameras)
            }
        }
    }

    /**
     * Fetch camera list from NVR's ISAPI
     */
    private fun fetchCamerasFromNvr(): List<Camera> {
        val cameras = mutableListOf<Camera>()

        // Try to get channel status from NVR
        val url = URL("http://${CameraConfig.NVR_IP}/ISAPI/ContentMgmt/InputProxy/channels/status")
        val connection = url.openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 5000
            connection.readTimeout = 5000

            // Basic auth
            val auth = "${CameraConfig.USER}:${CameraConfig.PASS}"
            val encodedAuth = Base64.encodeToString(auth.toByteArray(), Base64.NO_WRAP)
            connection.setRequestProperty("Authorization", "Basic $encodedAuth")

            if (connection.responseCode == 200) {
                val response = connection.inputStream.bufferedReader().readText()
                cameras.addAll(parseChannelStatus(response))
            } else if (connection.responseCode == 401) {
                // Try digest auth fallback - for now just use fallback cameras
                Log.w(TAG, "Auth required, using fallback. Response: ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }

        // If ISAPI didn't work, try probing channels directly
        if (cameras.isEmpty()) {
            cameras.addAll(probeChannels())
        }

        return cameras
    }

    /**
     * Parse ISAPI channel status XML response
     */
    private fun parseChannelStatus(xml: String): List<Camera> {
        val cameras = mutableListOf<Camera>()

        try {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(xml))

            var channelId = 0
            var channelName = ""
            var online = false

            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "id" -> channelId = parser.nextText().toIntOrNull() ?: 0
                            "name" -> channelName = parser.nextText()
                            "online" -> online = parser.nextText() == "true"
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "InputProxyChannelStatus" && online && channelId > 0) {
                            cameras.add(Camera(
                                id = channelId,
                                name = channelName.ifEmpty { "Camera $channelId" },
                                rtspUrl = CameraConfig.buildRtspUrl(channelId)
                            ))
                        }
                    }
                }
                parser.next()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse channel status: ${e.message}")
        }

        return cameras
    }

    /**
     * Probe channels by trying to connect to each one
     * Falls back to this if ISAPI doesn't work
     */
    private fun probeChannels(maxChannels: Int = 8): List<Camera> {
        val cameras = mutableListOf<Camera>()

        for (i in 1..maxChannels) {
            if (isChannelAvailable(i)) {
                cameras.add(Camera(
                    id = i,
                    name = "Camera $i",
                    rtspUrl = CameraConfig.buildRtspUrl(i)
                ))
            }
        }

        return cameras
    }

    /**
     * Check if a channel is available by probing RTSP
     */
    private fun isChannelAvailable(channel: Int): Boolean {
        return try {
            val url = URL("http://${CameraConfig.NVR_IP}/ISAPI/Streaming/channels/${channel}01/status")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 2000
            connection.readTimeout = 2000

            val auth = "${CameraConfig.USER}:${CameraConfig.PASS}"
            val encodedAuth = Base64.encodeToString(auth.toByteArray(), Base64.NO_WRAP)
            connection.setRequestProperty("Authorization", "Basic $encodedAuth")

            val available = connection.responseCode == 200
            connection.disconnect()
            available
        } catch (e: Exception) {
            false
        }
    }
}
