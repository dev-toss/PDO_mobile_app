package com.pdo.pdo_crm_mobile

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.webkit.MimeTypeMap
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    companion object {
        private const val FILE_PICKER_CHANNEL = "pdo.crm/file_picker"
        private const val FILE_PICKER_REQUEST_CODE = 17492
    }

    private var pendingFilePickerResult: MethodChannel.Result? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            FILE_PICKER_CHANNEL
        ).setMethodCallHandler { call, result ->
            if (call.method != "pickFiles" && call.method != "capturePhoto") {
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
            val acceptTypes = call.argument<List<String>>("acceptTypes")
                .orEmpty()
                .flatMap { it.split(",") }
                .mapNotNull(::toMimeType)
                .distinct()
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

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == FILE_PICKER_REQUEST_CODE) {
            val result = pendingFilePickerResult
            pendingFilePickerResult = null
            if (result != null) {
                val uris = if (resultCode == Activity.RESULT_OK && data != null) {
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
}
