package com.pdo.pdo_crm_mobile

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.location.Location
import android.location.Geocoder
import android.net.Uri
import android.location.LocationListener
import android.location.LocationManager
import android.media.ExifInterface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.net.URL
import java.net.HttpURLConnection
import kotlin.math.*

class EvidencePhotoActivity : Activity(), LocationListener {
    private val gps by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var raw: File
    private lateinit var stamped: File
    private val label by lazy { intent.getStringExtra("label") ?: "Complaint photo" }
    private var stage = "permission"
    private var accepted = false
    private var point: Location? = null
    private val timeout = Runnable { fail("No recent location yet. Check Location settings or move near a window, then retry. / ಸ್ಥಳ ಸಿಗಲಿಲ್ಲ. ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.") }
    private val providers get() = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused")
        .filter { it in gps.allProviders && gps.isProviderEnabled(it) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val dir = File(cacheDir, "evidence").apply { mkdirs() }
        dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }?.forEach { it.delete() }
        val id = state?.getString("id") ?: UUID.randomUUID().toString()
        raw = File(dir, "$id.jpg")
        stamped = File(dir, "${label.replace(' ', '-')}-${id}.jpg")
        stage = state?.getString("stage") ?: "permission"
        point = state?.getParcelable("point")
        setContentView(TextView(this).apply {
            gravity = android.view.Gravity.CENTER
            text = "Finding location for your photo… / ಫೋಟೋಗಾಗಿ ಸ್ಥಳ ಹುಡುಕಲಾಗುತ್ತಿದೆ…"
        })
        when (stage) {
            "permission" -> begin()
            "location" -> locate()
            "preview" -> preview()
            "stamping" -> point?.let(::prepareStamp) ?: locate()
            "error" -> fail("Please retake the photo. / ಮತ್ತೊಮ್ಮೆ ಫೋಟೋ ತೆಗೆಯಿರಿ.")
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("id", raw.nameWithoutExtension)
        out.putString("stage", stage)
        out.putParcelable("point", point)
    }

    private fun begin() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            stage = "requesting"
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        } else locate()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 1) return
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate()
        else fail("Precise location is required to stamp this photo. / ನಿಖರ ಸ್ಥಳದ ಅನುಮತಿ ಅಗತ್ಯ.")
    }

    private fun uri(file: File) = FileProvider.getUriForFile(this, "$packageName.evidence", file)

    private fun camera() {
        try {
            raw.delete()
            val output = uri(raw)
            stage = "camera"
            startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, output)
                clipData = ClipData.newRawUri("photo", output)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, 2)
        } catch (e: Exception) { fail("Unable to open camera. / ಕ್ಯಾಮೆರಾ ತೆರೆಯಲಾಗಲಿಲ್ಲ.") }
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        if (code != 2) return
        if (result == RESULT_OK && raw.length() > 0) locate() else finish()
    }

    private fun locate() {
        stage = "location"
        try {
            val enabled = providers
            if (enabled.isEmpty()) {
                fail("Turn on device location, then retry. / ಸ್ಥಳವನ್ನು ಆನ್ ಮಾಡಿ.")
                return
            }
            val recent = enabled.mapNotNull { gps.getLastKnownLocation(it) }
                .filter(::usable).minByOrNull { it.accuracy }
            if (recent != null) {
                onLocationChanged(recent)
                return
            }
            enabled.forEach { gps.requestLocationUpdates(it, 1000L, 0f, this) }
            handler.postDelayed(timeout, 30000)
        } catch (e: Exception) { fail("Location unavailable. / ಸ್ಥಳ ಲಭ್ಯವಿಲ್ಲ.") }
    }

    private fun usable(location: Location): Boolean =
        location.hasAccuracy() && location.accuracy > 0 &&
            SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos in 0L..60000000000L &&
            (raw.length() == 0L || kotlin.math.abs(location.time - raw.lastModified()) <= 60000L)

    override fun onLocationChanged(location: Location) {
        if (stage != "location" || !usable(location)) return
        stopLocation()
        if (raw.length() == 0L) {
            camera()
            return
        }
        prepareStamp(location)
    }

    private data class MapTile(val bitmap: Bitmap, val pinX: Float, val pinY: Float)

    private fun satelliteTile(location: Location): MapTile? {
        val count = 65536 // Web Mercator zoom 16
        val x = ((location.longitude + 180) / 360 * count).coerceIn(0.0, count - 0.000001)
        val rad = Math.toRadians(location.latitude.coerceIn(-85.0511, 85.0511))
        val y = ((1 - asinh(tan(rad)) / PI) / 2 * count).coerceIn(0.0, count - 0.000001)
        val url = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/16/${y.toInt()}/${x.toInt()}"
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.inputStream.use { input ->
                BitmapFactory.decodeStream(input)?.let {
                    MapTile(it, (x % 1).toFloat(), (y % 1).toFloat())
                }
            }
        } finally { connection.disconnect() }
    }

    private fun prepareStamp(location: Location) {
        stage = "stamping"
        point = location
        Thread {
            val tile = runCatching { satelliteTile(location) }.getOrNull()
            val address = runCatching {
                Geocoder(applicationContext, Locale.getDefault())
                    .getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
            }.getOrNull()
            runOnUiThread {
                if (isDestroyed || isFinishing || stage != "stamping") return@runOnUiThread
                try {
                    stamp(location, tile, address)
                    stage = "preview"
                    preview()
                } catch (e: Exception) { fail("Could not stamp photo. / ಫೋಟೋ ಮುದ್ರಿಸಲಾಗಲಿಲ್ಲ.") }
            }
        }.start()
    }

    override fun onProviderDisabled(provider: String) {
        if (stage == "location" && providers.isEmpty()) fail("Location disabled. / ಸ್ಥಳವನ್ನು ಆನ್ ಮಾಡಿ.")
    }
    override fun onProviderEnabled(provider: String) {}
    @Deprecated("Legacy location callback")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    private fun stamp(location: Location, tile: MapTile?, address: android.location.Address?) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(raw.path, options)
        require(options.outWidth > 0 && options.outHeight > 0)
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 2400) options.inSampleSize *= 2
        options.inJustDecodeBounds = false
        val source = requireNotNull(BitmapFactory.decodeFile(raw.path, options))
        val orientation = ExifInterface(raw.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        val matrix = Matrix().apply {
            setRotate(when (orientation) { 3, 4 -> 180f; 5, 6 -> 90f; 7, 8 -> 270f; else -> 0f })
            if (orientation in listOf(2, 4, 5, 7)) postScale(-1f, 1f)
        }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (source !== rotated) source.recycle()
        val w = rotated.width.toFloat()
        val photoHeight = rotated.height
        val size = minOf(w / 30, photoHeight / 14f)
        val gap = size * .30f
        val side = size * 5.6f
        val footerHeight = ceil(side + 2 * gap).toInt()
        val image = Bitmap.createBitmap(rotated.width, photoHeight + footerHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(Color.rgb(48, 16, 52))
        canvas.drawBitmap(rotated, null, Rect(0, 0, image.width, photoHeight), null)
        rotated.recycle()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size }
        val time = SimpleDateFormat("dd MMM yyyy, HH:mm:ss 'IST'", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }.format(Date(raw.lastModified()))
        val h = image.height.toFloat()
        val top = photoHeight + gap
        val map = RectF(gap, top, gap + side, h - gap)
        paint.color = Color.argb(216, 24, 21, 24)
        canvas.drawRoundRect(map, gap, gap, paint)
        val left = map.right + gap
        canvas.drawRoundRect(left, top, w-gap, h-gap, gap, gap, paint)
        if (tile != null) {
            paint.color = Color.WHITE
            paint.isFilterBitmap = true
            canvas.drawBitmap(tile.bitmap, null, map, paint)
            val cx = map.left + side * tile.pinX
            val cy = top + side * tile.pinY
            canvas.drawCircle(cx, cy, size * .24f, paint)
            paint.color = Color.RED
            canvas.drawCircle(cx, cy, size * .16f, paint)
        }
        paint.color = Color.BLACK
        canvas.drawRect(map.left, map.bottom-size*.85f, map.right, map.bottom, paint)
        paint.color = Color.WHITE
        paint.textSize = size * .55f
        canvas.drawText(if (tile == null) "Open map" else "Imagery: Esri", map.left+gap, map.bottom-gap/2, paint)
        val place = listOfNotNull(address?.locality, address?.adminArea).distinct().joinToString(", ")
        val lines = listOf(place.ifBlank { "Capture location" },
            address?.getAddressLine(0) ?: "Accuracy: ±${location.accuracy.roundToInt()} m",
            String.format(Locale.US, "Lat %.6f  Long %.6f  ±%.0f m", location.latitude, location.longitude, location.accuracy),
            time, "Gramaphone Chitradurga · $label")
        lines.forEachIndexed { index, line ->
            paint.color = if (index == 4) Color.rgb(255, 199, 66) else Color.WHITE
            paint.textSize = size * (if (index == 0) .93f else .75f)
            val room = w - left - 3 * gap
            val chars = paint.breakText(line, true, room - paint.measureText("…"), null)
            val text = if (paint.measureText(line) > room) line.take(chars) + "…" else line
            canvas.drawText(text, left + gap, top + size * (1 + index * 1.04f), paint)
        }
        compressToLimit(image, stamped)
        image.recycle()
    }

    private fun compressToLimit(source: Bitmap, output: File) {
        var working = source
        var quality = 85
        while (true) {
            val bytes = ByteArrayOutputStream()
            check(working.compress(Bitmap.CompressFormat.JPEG, quality, bytes))
            if (bytes.size() <= 200 * 1024 || quality <= 25) {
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

    private fun preview() {
        val view = ImageView(this).apply {
            adjustViewBounds = true
            setImageURI(uri(stamped))
            contentDescription = "Stamped photo. Tap map to open capture location in Google Maps"
            setOnClickListener {
                val loc = point ?: return@setOnClickListener
                val link = Uri.parse("https://www.google.com/maps/search/").buildUpon()
                    .appendQueryParameter("api", "1")
                    .appendQueryParameter("query", "${loc.latitude},${loc.longitude}").build()
                val intent = Intent(Intent.ACTION_VIEW, link)
                try {
                    startActivity(intent.setPackage("com.google.android.apps.maps"))
                } catch (_: android.content.ActivityNotFoundException) {
                    try { startActivity(intent.setPackage(null)) }
                    catch (_: android.content.ActivityNotFoundException) {
                        android.widget.Toast.makeText(context, "No map or browser installed", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        AlertDialog.Builder(this).setTitle(label).setView(view)
            .setPositiveButton("Use photo / ಬಳಸಿ") { _, _ ->
                accepted = true
                setResult(RESULT_OK, Intent().setData(uri(stamped)))
                finish()
            }.setNeutralButton("Retake / ಮತ್ತೆ ತೆಗೆಯಿರಿ") { _, _ -> camera() }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }.show()
    }

    private fun stopLocation() {
        handler.removeCallbacks(timeout)
        try { gps.removeUpdates(this) } catch (_: SecurityException) { /* Permission revoked. */ }
    }

    private fun fail(message: String) {
        if (stage == "location") stopLocation()
        stage = "error"
        AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton("Retry / ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ") { _, _ ->
                if (raw.length() > 0 && System.currentTimeMillis() - raw.lastModified() > 60000L) raw.delete()
                begin()
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }.show()
    }

    override fun onDestroy() {
        if (stage == "location") stopLocation()
        if (isFinishing) {
            raw.delete()
            if (!accepted) stamped.delete()
        }
        super.onDestroy()
    }
}
