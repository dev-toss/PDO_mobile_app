package com.pdo.pdo_crm_mobile

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaRecorder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.CookieManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import androidx.core.content.FileProvider
import android.webkit.MimeTypeMap
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    companion object {
        private const val FILE_PICKER_CHANNEL = "pdo.crm/file_picker"
        private const val FILE_PICKER_REQUEST_CODE = 17492
        private const val MAX_PHOTO_BYTES = 200 * 1024
    }

    private var pendingFilePickerResult: MethodChannel.Result? = null
    private var pendingVoiceResult: MethodChannel.Result? = null
    private var pendingCompressImages = false

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            FILE_PICKER_CHANNEL
        ).setMethodCallHandler { call, result ->
            if (call.method == "officerLogin" || call.method == "officerSession" || call.method == "officerLogout" || call.method == "officerForgotPassword") {
                val endpoint = call.argument<String>("endpoint")
                if (endpoint.isNullOrBlank()) {
                    result.error("invalid_endpoint", "Officer authentication URL is missing.", null)
                } else if (call.method == "officerSession" &&
                    CookieManager.getInstance().getCookie(endpoint).isNullOrBlank()
                ) {
                    result.success("{\"authenticated\":false}")
                } else {
                    officerRequest(call.method, endpoint, call.arguments as? Map<*, *>, result)
                }
                return@setMethodCallHandler
            }
            if (call.method != "pickFiles" && call.method != "capturePhoto" && call.method != "recordVoiceNote") {
                result.notImplemented()
                return@setMethodCallHandler
            }
            if (pendingFilePickerResult != null) {
                result.error(
                    "picker_in_progress",
                    "A file selection is already in progress.",
                    null
                )
                return@setMethodCallHandler
            }

            if (call.method == "capturePhoto") {
                pendingFilePickerResult = result
                startActivityForResult(Intent(this, EvidencePhotoActivity::class.java)
                    .putExtra("label", call.argument<String>("label")), FILE_PICKER_REQUEST_CODE)
                return@setMethodCallHandler
            }
            if (call.method == "recordVoiceNote") {
                recordVoiceNote(result)
                return@setMethodCallHandler
            }
            val acceptTypes = call.argument<List<String>>("acceptTypes")
                .orEmpty()
                .flatMap { it.split(",") }
                .mapNotNull(::toMimeType)
                .distinct()
            pendingCompressImages = acceptTypes.any { it.startsWith("image/") }
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(
                    Intent.EXTRA_ALLOW_MULTIPLE,
                    call.argument<Boolean>("allowMultiple") ?: false
                )
                when (acceptTypes.size) {
                    0 -> type = "*/*"
                    1 -> type = acceptTypes.single()
                    else -> {
                        type = "*/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, acceptTypes.toTypedArray())
                    }
                }
            }

            pendingFilePickerResult = result
            try {
                startActivityForResult(intent, FILE_PICKER_REQUEST_CODE)
            } catch (error: ActivityNotFoundException) {
                pendingFilePickerResult = null
                result.error(
                    "file_picker_unavailable",
                    "No Android document picker is available.",
                    error.message
                )
            }
        }
    }

    private fun officerRequest(
        method: String,
        endpoint: String,
        arguments: Map<*, *>?,
        result: MethodChannel.Result
    ) {
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        val existingCookie = cookies.getCookie(endpoint)
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = if (method == "officerSession") "GET" else "POST"
                    connectTimeout = 15000
                    readTimeout = 15000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/json")
                    if (!existingCookie.isNullOrBlank()) {
                        setRequestProperty("Cookie", existingCookie)
                    }
                }
                if (method != "officerSession") {
                    connection!!.doOutput = true
                    connection!!.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    val body = JSONObject().apply {
                        if (method == "officerLogout") put("action", "logout")
                        if (method == "officerForgotPassword") put("action", "forgot")
                        put("username", arguments?.get("username")?.toString() ?: "")
                        put("password", arguments?.get("password")?.toString() ?: "")
                        put("role", arguments?.get("role")?.toString() ?: "")
                    }.toString().toByteArray(Charsets.UTF_8)
                    connection!!.outputStream.use { it.write(body) }
                }
                val status = connection!!.responseCode
                val stream = if (status in 200..299) connection!!.inputStream else connection!!.errorStream
                val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: "{\"success\":false,\"message\":\"Empty authentication response.\"}"
                val setCookie = connection!!.getHeaderField("Set-Cookie")
                runOnUiThread {
                    if (method != "officerSession" && status in 200..299 && !setCookie.isNullOrBlank()) {
                        cookies.setCookie(endpoint, setCookie) {
                            cookies.flush()
                            result.success(responseBody)
                        }
                    } else {
                        result.success(responseBody)
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    result.error("officer_auth_network", "Could not reach officer sign-in service.", error.message)
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun recordVoiceNote(result: MethodChannel.Result) {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingVoiceResult = result
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 901)
            return
        }
        val file = File(cacheDir, "voice-" + System.currentTimeMillis() + ".m4a")
        val recorder = MediaRecorder(this)
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(64000)
            recorder.setAudioSamplingRate(44100)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
        } catch (error: Exception) {
            recorder.release()
            result.error("recording_failed", "Unable to start voice recording.", error.message)
            return
        }
        var stopped = false
        val handler = Handler(Looper.getMainLooper())
        fun stopRecording() {
            if (stopped) return
            stopped = true
            runCatching { recorder.stop() }
            recorder.release()
            handler.removeCallbacksAndMessages(null)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Record voice note / ಧ್ವನಿ ಟಿಪ್ಪಣಿ")
            .setMessage("Recording… 00:00 / 01:00")
            .setNegativeButton("Cancel / ರದ್ದು") { _, _ ->
                stopRecording()
                file.delete()
                result.success(emptyList<String>())
            }
            .setPositiveButton("Stop / ನಿಲ್ಲಿಸಿ") { _, _ ->
                stopRecording()
                result.success(listOf(FileProvider.getUriForFile(this, packageName + ".evidence", file).toString()))
            }.create()
        dialog.setOnDismissListener {
            if (!stopped) {
                stopRecording()
                file.delete()
                result.success(emptyList<String>())
            }
        }
        dialog.show()
        val startedAt = SystemClock.elapsedRealtime()
        val timer = object : Runnable {
            override fun run() {
                if (!stopped && dialog.isShowing) {
                    val elapsed = ((SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()
                    dialog.setMessage(
                        "Recording… %02d:%02d / 01:00".format(elapsed / 60, elapsed % 60)
                    )
                    handler.postDelayed(this, 1000L)
                }
            }
        }
        handler.post(timer)
        handler.postDelayed({
            if (!stopped && dialog.isShowing) {
                stopRecording()
                dialog.dismiss()
                result.success(listOf(FileProvider.getUriForFile(this, packageName + ".evidence", file).toString()))
            }
        }, 60_000L)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 901) return
        val result = pendingVoiceResult
        pendingVoiceResult = null
        if (result == null) return
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            recordVoiceNote(result)
        } else {
            result.error(
                "microphone_permission_denied",
                "Microphone permission is required to record a voice note.",
                null
            )
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == FILE_PICKER_REQUEST_CODE) {
            val result = pendingFilePickerResult
            pendingFilePickerResult = null
            if (result != null) {
                val selectedUris = if (resultCode == Activity.RESULT_OK && data != null) {
                    val clipData = data.clipData
                    if (clipData != null) {
                        (0 until clipData.itemCount).map { index ->
                            clipData.getItemAt(index).uri.toString()
                        }
                    } else {
                        listOfNotNull(data.data?.toString())
                    }
                } else {
                    emptyList()
                }
                val shouldCompress = pendingCompressImages
                pendingCompressImages = false
                val uris = if (shouldCompress) {
                    selectedUris.mapNotNull { compressImageUri(it) }
                } else {
                    selectedUris
                }
                result.success(uris)
            }
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    private fun toMimeType(value: String): String? {
        val type = value.trim().lowercase()
        if (type.contains("/")) return type.takeUnless { it == "*/*" }
        val extension = type.removePrefix(".")
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    }

    private fun compressImageUri(value: String): String? {
        return runCatching {
            val bitmap = contentResolver.openInputStream(Uri.parse(value)).use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return null
            val output = File(cacheDir, "compressed-photo-${System.currentTimeMillis()}-${value.hashCode()}.jpg")
            compressBitmapToFile(bitmap, output)
            FileProvider.getUriForFile(this, "$packageName.evidence", output).toString()
        }.getOrNull()
    }

    private fun compressBitmapToFile(source: Bitmap, output: File) {
        var working = source
        var quality = 85
        while (true) {
            val bytes = ByteArrayOutputStream()
            working.compress(Bitmap.CompressFormat.JPEG, quality, bytes)
            if (bytes.size() <= MAX_PHOTO_BYTES || quality <= 25) {
                FileOutputStream(output).use { it.write(bytes.toByteArray()) }
                if (working !== source) working.recycle()
                return
            }
            if (quality > 35) {
                quality -= 10
            } else {
                val nextWidth = maxOf(320, (working.width * 0.8f).toInt())
                val nextHeight = maxOf(320, (working.height * 0.8f).toInt())
                if (nextWidth == working.width && nextHeight == working.height) {
                    quality = 25
                } else {
                    val next = Bitmap.createScaledBitmap(working, nextWidth, nextHeight, true)
                    if (working !== source) working.recycle()
                    working = next
                    quality = 80
                }
            }
        }
    }
}
