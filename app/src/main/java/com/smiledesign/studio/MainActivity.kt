package com.smiledesign.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.graphics.ImageDecoder
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.graphics.PointF
import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.widget.Toast
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.min

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SmileDesignScreen { uri -> loadBitmap(uri) } }
    }

    private suspend fun loadBitmap(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val maxSide = 2000
                val width = info.size.width
                val height = info.size.height
                val scale = minOf(1f, maxSide.toFloat() / maxOf(width, height))
                if (scale < 1f) {
                    decoder.setTargetSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: throw IllegalArgumentException("امکان خواندن مشخصات عکس وجود ندارد")
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalArgumentException("فرمت عکس پشتیبانی نمی‌شود")
            var sample = 1
            while (bounds.outWidth / sample > 2000 || bounds.outHeight / sample > 2000) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw IllegalArgumentException("خواندن عکس ناموفق بود")
        }
    }
}

private val Navy = Color(0xFF101C25)
private val Panel = Color(0xFF1B2D38)
private val Mint = Color(0xFF40C9AE)
private val Ivory = Color(0xFFFFFDF5)

private data class DesignSnapshot(
    val toothWidth: Float, val toothHeight: Float, val verticalPosition: Float,
    val midline: Float, val brightness: Float, val vitaShade: String,
    val showGuides: Boolean, val selectedTooth: Int,
    val widthFactors: List<Float>, val heightFactors: List<Float>,
    val rotations: List<Float>, val xOffsets: List<Float>, val yOffsets: List<Float>,
    val shapes: List<Int>,
    val upperLipOffset: Float, val lowerLipOffset: Float
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmileDesignScreen(loadImage: suspend (Uri) -> Bitmap?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var imageLoading by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var toothWidth by remember { mutableFloatStateOf(0.72f) }
    var toothHeight by remember { mutableFloatStateOf(0.58f) }
    var verticalPosition by remember { mutableFloatStateOf(0.72f) }
    var midline by remember { mutableFloatStateOf(0.50f) }
    var brightness by remember { mutableFloatStateOf(0.92f) }
    var vitaShade by remember { mutableStateOf("A2") }
    var shadeMenu by remember { mutableStateOf(false) }
    var showGuides by remember { mutableStateOf(true) }
    val toothWidthFactors = remember { mutableStateListOf(1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f) }
    val toothHeightFactors = remember { mutableStateListOf(1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f) }
    val toothRotations = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    val toothXOffsets = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    val toothYOffsets = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    val toothShapes = remember { mutableStateListOf(0, 0, 0, 0, 0, 0, 0, 0) }
    var selectedTooth by remember { mutableIntStateOf(2) }
    var patientName by remember { mutableStateOf("") }
    var caseNotes by remember { mutableStateOf("") }
    var interpupillaryMmText by remember { mutableStateOf("") }
    var mouthPoints by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var upperLipOuterPoints by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var lowerLipOuterPoints by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var upperLipInnerPoints by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var lowerLipInnerPoints by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var upperLipOffset by remember { mutableFloatStateOf(0f) }
    var lowerLipOffset by remember { mutableFloatStateOf(0f) }
    var eyeLinePoints by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var facialMidlinePoint by remember { mutableStateOf<PointF?>(null) }
    var analysisStatus by remember { mutableStateOf("تحلیل چهره هنوز انجام نشده است") }
    var analyzing by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var showOriginal by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf("دندان") }
    var showAdvancedPanel by remember { mutableStateOf(false) }
    var savedCases by remember { mutableStateOf(CaseVault.list(context)) }
    var caseStatus by remember { mutableStateOf<String?>(null) }
    val undoStack = remember { mutableStateListOf<DesignSnapshot>() }
    val redoStack = remember { mutableStateListOf<DesignSnapshot>() }
    fun takeSnapshot() = DesignSnapshot(
        toothWidth, toothHeight, verticalPosition, midline, brightness, vitaShade,
        showGuides, selectedTooth, toothWidthFactors.toList(), toothHeightFactors.toList(),
        toothRotations.toList(), toothXOffsets.toList(), toothYOffsets.toList(), toothShapes.toList(),
        upperLipOffset, lowerLipOffset
    )
    fun restoreSnapshot(s: DesignSnapshot) {
        toothWidth = s.toothWidth; toothHeight = s.toothHeight
        verticalPosition = s.verticalPosition; midline = s.midline
        brightness = s.brightness; vitaShade = s.vitaShade
        showGuides = s.showGuides; selectedTooth = s.selectedTooth
        s.widthFactors.forEachIndexed { i, v -> toothWidthFactors[i] = v }
        s.heightFactors.forEachIndexed { i, v -> toothHeightFactors[i] = v }
        s.rotations.forEachIndexed { i, v -> toothRotations[i] = v }
        s.xOffsets.forEachIndexed { i, v -> toothXOffsets[i] = v }
        s.yOffsets.forEachIndexed { i, v -> toothYOffsets[i] = v }
        s.shapes.forEachIndexed { i, v -> toothShapes[i] = v }
        upperLipOffset = s.upperLipOffset; lowerLipOffset = s.lowerLipOffset
    }
    fun saveCheckpoint() {
        undoStack.add(takeSnapshot())
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
    }
    fun undoDesign() {
        if (undoStack.isNotEmpty()) {
            redoStack.add(takeSnapshot())
            restoreSnapshot(undoStack.removeAt(undoStack.lastIndex))
        }
    }
    fun redoDesign() {
        if (redoStack.isNotEmpty()) {
            undoStack.add(takeSnapshot())
            restoreSnapshot(redoStack.removeAt(redoStack.lastIndex))
        }
    }
    val adjustedUpperInner = upperLipInnerPoints.map { PointF(it.x, it.y + (bitmap?.height ?: 0) * upperLipOffset) }
    val adjustedLowerInner = lowerLipInnerPoints.map { PointF(it.x, it.y + (bitmap?.height ?: 0) * lowerLipOffset) }
    val adjustedUpperOuter = upperLipOuterPoints.map { PointF(it.x, it.y + (bitmap?.height ?: 0) * upperLipOffset) }
    val adjustedLowerOuter = lowerLipOuterPoints.map { PointF(it.x, it.y + (bitmap?.height ?: 0) * lowerLipOffset) }
    val scope = rememberCoroutineScope()
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            imageLoading = true
            scope.launch {
                try {
                    bitmap = loadImage(uri); imageError = null
                    mouthPoints = emptyList(); upperLipOuterPoints = emptyList(); lowerLipOuterPoints = emptyList(); upperLipInnerPoints = emptyList(); lowerLipInnerPoints = emptyList(); eyeLinePoints = emptyList(); facialMidlinePoint = null
                    analysisStatus = "عکس جدید بارگذاری شد؛ تحلیل چهره را دوباره اجرا کنید."
                }
                catch (e: Exception) { imageError = "خواندن عکس دوربین ناموفق بود: " + (e.localizedMessage ?: "خطای فایل") }
                finally { imageLoading = false }
            }
        }
    }
    fun captureFullResolution() {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "SmilePatient_" + System.currentTimeMillis() + ".jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SmileDesignStudio")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri != null) { pendingCameraUri = uri; cameraLauncher.launch(uri) }
        else imageError = "آماده‌سازی فایل دوربین ناموفق بود."
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            imageLoading = true
            imageError = null
            scope.launch {
                try {
                    bitmap = loadImage(uri)
                    mouthPoints = emptyList(); eyeLinePoints = emptyList(); facialMidlinePoint = null
                    analysisStatus = "عکس جدید بارگذاری شد؛ تحلیل چهره را دوباره اجرا کنید."
                    imageError = null
                } catch (e: Exception) {
                    bitmap = null
                    imageError = "بارگذاری عکس ناموفق بود. یک عکس JPG یا PNG دیگر انتخاب کنید. جزئیات: ${e.localizedMessage ?: "خطای خواندن فایل"}"
                } catch (e: OutOfMemoryError) {
                    bitmap = null
                    imageError = "حجم عکس بسیار زیاد است. لطفاً عکس کوچک‌تر انتخاب کنید."
                } finally {
                    imageLoading = false
                }
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Navy, surface = Panel)) {
        Scaffold(containerColor = Navy) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
                Text("SMILE DESIGN STUDIO", color = Mint, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("طراحی و شبیه‌سازی دستی لبخند", color = Color.LightGray, fontSize = 14.sp)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(value = patientName, onValueChange = { patientName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("نام یا کد بیمار") }, singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Mint, unfocusedBorderColor = Color.Gray, focusedLabelColor = Mint, unfocusedLabelColor = Color.LightGray))
                OutlinedTextField(value = caseNotes, onValueChange = { caseNotes = it }, modifier = Modifier.fillMaxWidth(), label = { Text("یادداشت پرونده / خواسته بیمار") }, minLines = 2, maxLines = 4, colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Mint, unfocusedBorderColor = Color.Gray, focusedLabelColor = Mint, unfocusedLabelColor = Color.LightGray))
                Spacer(Modifier.height(10.dp))
                Button(onClick = { launcher.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Mint), shape = RoundedCornerShape(12.dp)) {
                    Text(if (bitmap == null) "انتخاب عکس بیمار" else "تغییر عکس بیمار", color = Navy, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { captureFullResolution() }, modifier = Modifier.fillMaxWidth(), enabled = !imageLoading) { Text("عکس‌برداری با دوربین", color = Mint) }
                Button(onClick = {
                    val source = bitmap
                    if (source != null && !analyzing) {
                        analyzing = true
                        analysisStatus = "در حال تحلیل چهره روی دستگاه..."
                        val options = FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL).build()
                        val detector = FaceDetection.getClient(options)
                        detector.process(InputImage.fromBitmap(source, 0)).addOnSuccessListener { faces ->
                            val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                            if (face == null) {
                                mouthPoints = emptyList()
                                eyeLinePoints = emptyList()
                                facialMidlinePoint = null
                                analysisStatus = "چهره پیدا نشد؛ عکس روبه‌رو و روشن انتخاب کنید."
                            } else {
                                upperLipOuterPoints = smoothLipContour(face.getContour(FaceContour.UPPER_LIP_TOP)?.points.orEmpty())
                                lowerLipOuterPoints = smoothLipContour(face.getContour(FaceContour.LOWER_LIP_BOTTOM)?.points.orEmpty())
                                upperLipInnerPoints = smoothLipContour(face.getContour(FaceContour.UPPER_LIP_BOTTOM)?.points.orEmpty())
                                lowerLipInnerPoints = smoothLipContour(face.getContour(FaceContour.LOWER_LIP_TOP)?.points.orEmpty())
                                val inner = upperLipInnerPoints + lowerLipInnerPoints
                                mouthPoints = if (inner.size >= 6) inner else upperLipOuterPoints + lowerLipOuterPoints
                                fun contourCenter(type: Int): PointF? {
                                    val points = face.getContour(type)?.points.orEmpty()
                                    if (points.isEmpty()) return null
                                    return PointF(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat())
                                }
                                val leftEye = contourCenter(FaceContour.LEFT_EYE)
                                val rightEye = contourCenter(FaceContour.RIGHT_EYE)
                                eyeLinePoints = if (leftEye != null && rightEye != null) listOf(leftEye, rightEye) else emptyList()
                                facialMidlinePoint = contourCenter(FaceContour.NOSE_BRIDGE) ?: contourCenter(FaceContour.NOSE_BOTTOM)
                                analysisStatus = when {
                                    mouthPoints.size >= 6 && eyeLinePoints.size == 2 && facialMidlinePoint != null -> "لب، خط بین چشم‌ها و مرجع خط وسط صورت شناسایی شدند؛ خطوط فقط راهنمای تصویری هستند."
                                    mouthPoints.size >= 6 -> "لب شناسایی شد؛ نقاط چشم برای خط مرجع کافی نبودند."
                                    else -> "چهره شناسایی شد؛ برای استخراج لب عکس لبخند واضح‌تری انتخاب کنید."
                                }
                            }
                            analyzing = false
                            detector.close()
                        }.addOnFailureListener { error ->
                            analysisStatus = "تحلیل ناموفق: " + (error.localizedMessage ?: "خطای پردازش")
                            analyzing = false
                            detector.close()
                        }
                    }
                }, modifier = Modifier.fillMaxWidth(), enabled = bitmap != null && !analyzing, colors = ButtonDefaults.buttonColors(containerColor = Mint)) {
                    Text(if (analyzing) "در حال تحلیل..." else "تحلیل چهره و خط لب", color = Navy, fontWeight = FontWeight.Bold)
                }
                Text(analysisStatus, color = if (mouthPoints.isNotEmpty()) Mint else Color(0xFFFFD18A), fontSize = 12.sp)
                Text("کالیبراسیون مقیاس (اختیاری)", color = Mint, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                OutlinedTextField(
                    value = interpupillaryMmText,
                    onValueChange = { value -> if (value.matches(Regex("^\\d{0,2}(\\.\\d{0,2})?$"))) interpupillaryMmText = value },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("فاصله واقعی اندازه‌گیری‌شده بین دو مردمک (mm)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Mint, unfocusedBorderColor = Color.Gray, focusedLabelColor = Mint, unfocusedLabelColor = Color.LightGray)
                )
                val ipd = interpupillaryMmText.toFloatOrNull()
                val eyePixels = if (eyeLinePoints.size == 2) {
                    val dx = eyeLinePoints[1].x - eyeLinePoints[0].x
                    val dy = eyeLinePoints[1].y - eyeLinePoints[0].y
                    kotlin.math.sqrt(dx * dx + dy * dy)
                } else 0f
                if (ipd != null && ipd in 35f..85f && eyePixels > 1f && bitmap != null && mouthPoints.size >= 6) {
                    val mouthWidthPx = mouthPoints.maxOf { it.x } - mouthPoints.minOf { it.x }
                    val calibratedLayout = SmileGeometry.layout(bitmap!!.width, bitmap!!.height, adjustedUpperInner.toSmilePoints(), adjustedLowerInner.toSmilePoints(), mouthPoints.toSmilePoints(), toothWidth, toothHeight, verticalPosition, midline, toothWidthFactors, toothHeightFactors, toothRotations, toothXOffsets, toothYOffsets)
                    val centralWidthPx = calibratedLayout.getOrNull(3)?.width ?: (mouthWidthPx * .94f / 8f * 1.14f)
                    val centralHeightPx = calibratedLayout.getOrNull(3)?.height ?: (bitmap!!.height * .08f)
                    val estimatedWidthMm = centralWidthPx * ipd / eyePixels
                    val estimatedHeightMm = centralHeightPx * ipd / eyePixels
                    Text("تخمین ابعادی سانترال: عرض ${"%.1f".format(Locale.US, estimatedWidthMm)} mm · ارتفاع ${"%.1f".format(Locale.US, estimatedHeightMm)} mm", color = Mint, fontSize = 12.sp)
                    Text("این مقیاس تقریبی است؛ فقط با فاصله واقعی و اندازه‌گیری‌شده و عکس بدون پرسپکتیو معتبرتر می‌شود.", color = Color(0xFFFFD18A), fontSize = 11.sp)
                } else {
                    Text("برای محاسبه تخمینی، ابتدا تحلیل صورت را اجرا کنید و فاصله واقعی بین مردمک‌ها را وارد کنید.", color = Color.LightGray, fontSize = 11.sp)
                }

                if (imageLoading) { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Mint) }
                imageError?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp, lineHeight = 18.sp) }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(460.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF263640)).border(1.dp, Mint.copy(alpha = .45f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    val current = bitmap
                    if (current == null) {
                        Text("ابتدا عکس روبه‌رو و واضح بیمار را انتخاب کنید", color = Color.White, modifier = Modifier.padding(24.dp))
                    } else {
                        SmilePreview(current, toothWidth, toothHeight, verticalPosition, midline, brightness, showGuides, mouthPoints, adjustedUpperOuter, adjustedLowerOuter, adjustedUpperInner, adjustedLowerInner, eyeLinePoints, facialMidlinePoint, vitaShade, toothWidthFactors, toothHeightFactors, toothRotations, toothXOffsets, toothYOffsets, toothShapes, zoom, panX, panY, selectedTooth, !showOriginal, editMode, onDragStart = { saveCheckpoint() }, onLipDrag = { guide, dx, dy ->
                    if (guide == 1) {
                        upperLipInnerPoints = upperLipInnerPoints.map { PointF(it.x + dx, it.y + dy) }
                        upperLipOuterPoints = upperLipOuterPoints.map { PointF(it.x + dx, it.y + dy) }
                    } else {
                        lowerLipInnerPoints = lowerLipInnerPoints.map { PointF(it.x + dx, it.y + dy) }
                        lowerLipOuterPoints = lowerLipOuterPoints.map { PointF(it.x + dx, it.y + dy) }
                    }
                }, onTransform = { factor, dx, dy ->
                    val oldZoom = zoom
                    zoom = (zoom * factor).coerceIn(1f, 5f)
                    panX += dx
                    panY += dy
                    if (zoom == 1f) { panX = 0f; panY = 0f }
                }, onToothDrag = { dx, dy ->
                    val oneToothPx = ((mouthPoints.maxOfOrNull { it.x } ?: current.width * .6f) - (mouthPoints.minOfOrNull { it.x } ?: current.width * .4f)).coerceAtLeast(1f) / 8f
                    val activeLayout = SmileGeometry.layout(current.width, current.height, adjustedUpperInner.toSmilePoints(), adjustedLowerInner.toSmilePoints(), mouthPoints.toSmilePoints(), toothWidth, toothHeight, verticalPosition, midline, toothWidthFactors, toothHeightFactors, toothRotations, toothXOffsets, toothYOffsets)
                    val oneToothHeightPx = activeLayout.getOrNull(selectedTooth)?.height?.coerceAtLeast(1f) ?: (current.height * .08f)
                    toothXOffsets[selectedTooth] = (toothXOffsets[selectedTooth] + dx / oneToothPx).coerceIn(-.5f, .5f)
                    toothYOffsets[selectedTooth] = (toothYOffsets[selectedTooth] + dy / oneToothHeightPx).coerceIn(-.5f, .5f)
                })
                    }
                    Row(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xDD10232C)).padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("دندان", "لب بالا", "لب پایین").forEach { mode ->
                            FilterChip(
                                selected = editMode == mode,
                                onClick = { editMode = mode },
                                label = { Text(mode, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Navy, labelColor = Color.White)
                            )
                        }
                        Text("روی عکس بکشید", color = Color.White, fontSize = 10.sp)
                    }
                }
                                Button(
                    onClick = {
                        val source = bitmap
                        if (source != null) {
                            try {
                                val output = renderDesign(source, toothWidth, toothHeight, verticalPosition, midline, brightness, vitaShade, mouthPoints, adjustedUpperInner, adjustedLowerInner, toothWidthFactors, toothHeightFactors, toothRotations, toothXOffsets, toothYOffsets, toothShapes, zoom, panX, panY)
                                val values = ContentValues().apply {
                                    put(MediaStore.Images.Media.DISPLAY_NAME, "SmileDesign_${System.currentTimeMillis()}.png")
                                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SmileDesignStudio")
                                }
                                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                val saved = if (uri != null) {
                                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                                        output.compress(Bitmap.CompressFormat.PNG, 100, stream)
                                    } ?: false
                                } else false
                                if (!saved && uri != null) context.contentResolver.delete(uri, null, null)
                                Toast.makeText(context, if (saved) "تصویر طراحی در گالری ذخیره شد" else "ذخیره تصویر ناموفق بود", Toast.LENGTH_LONG).show()
                            } catch (error: Exception) {
                                Toast.makeText(context, "خطا در ذخیره: ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = bitmap != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Mint)
                ) { Text("ذخیره تصویر طراحی در گالری", color = Navy, fontWeight = FontWeight.Bold) }

                Button(onClick = {
                    val source = bitmap
                    if (source != null) runCatching {
                        val design = renderDesign(source, toothWidth, toothHeight, verticalPosition, midline, brightness, vitaShade, mouthPoints, upperLipInnerPoints, lowerLipInnerPoints, toothWidthFactors, toothHeightFactors, toothRotations, toothXOffsets, toothYOffsets, toothShapes, zoom, panX, panY)
                        val settings = org.json.JSONObject().apply {
                            put("toothWidth", toothWidth); put("toothHeight", toothHeight)
                            put("verticalPosition", verticalPosition); put("midline", midline)
                            put("brightness", brightness); put("vitaShade", vitaShade); put("notes", caseNotes)
                        put("interpupillaryMm", interpupillaryMmText)
                            put("widthFactors", org.json.JSONArray(toothWidthFactors.toList()))
                            put("heightFactors", org.json.JSONArray(toothHeightFactors.toList()))
                            put("rotations", org.json.JSONArray(toothRotations.toList()))
                            put("xOffsets", org.json.JSONArray(toothXOffsets.toList()))
                            put("yOffsets", org.json.JSONArray(toothYOffsets.toList()))
                            put("toothShapes", org.json.JSONArray(toothShapes.toList()))
                            put("upperLipOffset", upperLipOffset); put("lowerLipOffset", lowerLipOffset)
                        }
                        val saved = CaseVault.save(context, patientName, source, design, settings)
                        savedCases = CaseVault.list(context)
                        caseStatus = "پرونده آفلاین ذخیره شد: ${saved.id}"
                    }.onFailure { caseStatus = "ذخیره پرونده ناموفق بود: ${it.localizedMessage}" }
                }, modifier = Modifier.fillMaxWidth(), enabled = bitmap != null, colors = ButtonDefaults.buttonColors(containerColor = Mint)) {
                    Text("ذخیره پرونده بیمار در حافظه خصوصی برنامه", color = Navy, fontWeight = FontWeight.Bold)
                }
                Button(onClick = {
                    val source = bitmap
                    if (source != null) runCatching {
                        val design = renderDesign(source, toothWidth, toothHeight, verticalPosition, midline, brightness, vitaShade, mouthPoints, adjustedUpperInner, adjustedLowerInner, toothWidthFactors, toothHeightFactors, toothRotations, toothXOffsets, toothYOffsets, toothShapes, zoom, panX, panY)
                        val pdf = PdfDocument()
                        val page = pdf.startPage(PdfDocument.PageInfo.Builder(1240, 1754, 1).create())
                        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                        paint.color = android.graphics.Color.rgb(20, 45, 55); paint.textSize = 42f; paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                        page.canvas.drawText("SMILE DESIGN REPORT", 60f, 85f, paint)
                        paint.textSize = 28f; paint.typeface = android.graphics.Typeface.DEFAULT
                        page.canvas.drawText("Patient: ${patientName.ifBlank { "Not specified" }}", 60f, 140f, paint)
                        page.canvas.drawText("Date: " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()), 60f, 185f, paint)
                        val scale = minOf(1120f / design.width, 1260f / design.height)
                        val dst = android.graphics.RectF(60f, 230f, 60f + design.width * scale, 230f + design.height * scale)
                        page.canvas.drawBitmap(design, null, dst, paint)
                        paint.textSize = 20f
                        page.canvas.drawText("VITA shade: ${vitaShade} | Face/lip contour analysis: ${if (mouthPoints.size >= 6) "detected" else "not available"}", 60f, 1540f, paint)
                        val noteLines = caseNotes.take(150).chunked(75)
                        noteLines.forEachIndexed { index, line -> page.canvas.drawText("Note: $line", 60f, 1600f + index * 28f, paint) }
                        page.canvas.drawText("Visual simulation only. Verify clinically; not a treatment prescription.", 60f, 1690f, paint)
                        pdf.finishPage(page)
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, "SmileReport_${System.currentTimeMillis()}.pdf")
                            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                            put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/SmileDesignStudio")
                        }
                        val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
                        val written = if (uri != null) context.contentResolver.openOutputStream(uri)?.use { pdf.writeTo(it); true } ?: false else false
                        pdf.close()
                        if (!written && uri != null) context.contentResolver.delete(uri, null, null)
                        caseStatus = if (written) "گزارش PDF در Documents/SmileDesignStudio ذخیره شد." else "ذخیره PDF ناموفق بود."
                    }.onFailure { caseStatus = "ساخت PDF ناموفق بود: ${it.localizedMessage}" }
                }, modifier = Modifier.fillMaxWidth(), enabled = bitmap != null) { Text("تهیه گزارش PDF", color = Mint) }
                caseStatus?.let { Text(it, color = Mint, fontSize = 12.sp) }
                if (savedCases.isNotEmpty()) {
                    Text("پرونده‌های ذخیره‌شده", color = Mint, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    savedCases.take(8).forEach { saved ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = {
                                val restored = CaseVault.loadPhoto(saved)
                                if (restored != null) {
                                    bitmap = restored
                                    patientName = saved.patientName
                                    val restoredSettings = CaseVault.loadSettings(saved)
                                    toothWidth = restoredSettings.optDouble("toothWidth", .72).toFloat()
                                    toothHeight = restoredSettings.optDouble("toothHeight", .58).toFloat()
                                    verticalPosition = restoredSettings.optDouble("verticalPosition", .72).toFloat()
                                    midline = restoredSettings.optDouble("midline", .50).toFloat()
                                    brightness = restoredSettings.optDouble("brightness", .92).toFloat()
                                    vitaShade = restoredSettings.optString("vitaShade", "A2")
                                    caseNotes = restoredSettings.optString("notes", "")
                                    interpupillaryMmText = restoredSettings.optString("interpupillaryMm", "")
                                    fun restoreArray(key: String, target: MutableList<Float>) {
                                        val array = restoredSettings.optJSONArray(key) ?: return
                                        for (i in 0 until minOf(array.length(), target.size)) target[i] = array.optDouble(i, target[i].toDouble()).toFloat()
                                    }
                                    restoreArray("widthFactors", toothWidthFactors)
                                    restoreArray("heightFactors", toothHeightFactors)
                                    restoreArray("rotations", toothRotations)
                                    restoreArray("xOffsets", toothXOffsets)
                                    restoreArray("yOffsets", toothYOffsets)
                                    restoredSettings.optJSONArray("toothShapes")?.let { shapes ->
                                        for (i in 0 until minOf(shapes.length(), toothShapes.size)) toothShapes[i] = shapes.optInt(i, 0).coerceIn(0, 3)
                                    }
                                    upperLipOffset = restoredSettings.optDouble("upperLipOffset", 0.0).toFloat().coerceIn(-.08f, .08f)
                                    lowerLipOffset = restoredSettings.optDouble("lowerLipOffset", 0.0).toFloat().coerceIn(-.08f, .08f)
                                    mouthPoints = emptyList()
                                    eyeLinePoints = emptyList()
                                    facialMidlinePoint = null
                                    caseStatus = "پرونده ${saved.id} و تنظیمات طراحی بازیابی شد؛ برای استخراج دوباره خطوط صورت و لب تحلیل را اجرا کنید."
                                } else caseStatus = "بازیابی عکس این پرونده ناموفق بود."
                            }, modifier = Modifier.weight(1f)) {
                                Text("${saved.patientName.ifBlank { "بدون نام" }} · " + SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(saved.createdAt)), color = Mint, maxLines = 1)
                            }
                            OutlinedButton(onClick = {
                                if (CaseVault.delete(saved)) savedCases = CaseVault.list(context)
                            }) { Text("حذف", color = Color(0xFFFF8A80)) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { zoom = (zoom / 1.2f).coerceAtLeast(1f); if (zoom == 1f) { panX = 0f; panY = 0f } }, modifier = Modifier.weight(1f)) { Text("−", color = Mint) }
                    OutlinedButton(onClick = { zoom = (zoom * 1.2f).coerceAtMost(4f) }, modifier = Modifier.weight(1f)) { Text("+", color = Mint) }
                    OutlinedButton(onClick = { zoom = 1f; panX = 0f; panY = 0f }, modifier = Modifier.weight(1f)) { Text("بازنشانی بزرگ‌نمایی", color = Mint) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { undoDesign() }, enabled = undoStack.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("بازگشت", color = Mint) }
                    OutlinedButton(onClick = { redoDesign() }, enabled = redoStack.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("تکرار", color = Mint) }
                    OutlinedButton(onClick = { saveCheckpoint() }, modifier = Modifier.weight(1f)) { Text("ثبت نقطه", color = Mint) }
                }
                OutlinedButton(onClick = { showOriginal = !showOriginal }, modifier = Modifier.fillMaxWidth(), enabled = bitmap != null) {
                    Text(if (showOriginal) "نمایش طرح لبخند" else "مقایسه با عکس اصلی", color = Mint)
                }
                Text(if (showOriginal) "نمایش عکس اصلی بدون لایه طراحی" else "پیش‌نمایش طراحی فعال است", color = Color.LightGray, fontSize = 11.sp)
                OutlinedButton(onClick = { showAdvancedPanel = !showAdvancedPanel }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showAdvancedPanel) "بستن تنظیمات تکمیلی" else "تنظیمات تکمیلی", color = Mint)
                }
                if (showAdvancedPanel) {
                    Text("تنظیمات طراحی", color = Mint, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("قوس دندانی برای انتخاب مستقیم هر دندان", color = Mint, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("دندان مورد نظر را انتخاب کنید؛ تغییرات فقط روی همان دندان اعمال می‌شود.", color = Color.LightGray, fontSize = 12.sp)
                    Text("برای جابه‌جایی مستقیم، انگشت را روی خود دندان انتخاب‌شده نگه دارید و بکشید. برای تغییر اندازه و چرخش از لغزنده‌ها استفاده کنید.", color = Mint, fontSize = 11.sp)
                    ToothArchSelector(selected = selectedTooth, onSelect = { selectedTooth = it })
                    SliderRow("عرض دندان ${listOf("14", "13", "12", "11", "21", "22", "23", "24")[selectedTooth]}", toothWidthFactors[selectedTooth], { toothWidthFactors[selectedTooth] = it }, .65f..1.35f, onStart = { saveCheckpoint() })
                    SliderRow("طول دندان ${listOf("14", "13", "12", "11", "21", "22", "23", "24")[selectedTooth]}", toothHeightFactors[selectedTooth], { toothHeightFactors[selectedTooth] = it }, .65f..1.35f, onStart = { saveCheckpoint() })
                    SliderRow("چرخش دندان (درجه)", (toothRotations[selectedTooth] + 15f) / 30f, { toothRotations[selectedTooth] = it * 30f - 15f }, 0f..1f, onStart = { saveCheckpoint() })
                    SliderRow("جابجایی افقی دندان", toothXOffsets[selectedTooth] + .5f, { toothXOffsets[selectedTooth] = it - .5f }, 0f..1f, onStart = { saveCheckpoint() })
                    SliderRow("جابجایی عمودی دندان", toothYOffsets[selectedTooth] + .5f, { toothYOffsets[selectedTooth] = it - .5f }, 0f..1f, onStart = { saveCheckpoint() })
                    Text("فرم آناتومیک دندان انتخاب‌شده", color = Color.White, fontSize = 13.sp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("طبیعی", "مربعی", "بیضی", "مخروطی").forEachIndexed { index, label ->
                            FilterChip(selected = toothShapes[selectedTooth] == index, onClick = { saveCheckpoint(); toothShapes[selectedTooth] = index }, label = { Text(label) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Navy, labelColor = Color.White))
                        }
                    }
                    OutlinedButton(onClick = { saveCheckpoint(); toothWidthFactors.indices.forEach { toothWidthFactors[it] = 1f; toothHeightFactors[it] = 1f; toothRotations[it] = 0f; toothXOffsets[it] = 0f; toothYOffsets[it] = 0f; toothShapes[it] = 0 } }, modifier = Modifier.fillMaxWidth()) { Text("بازنشانی فرم دندان‌ها", color = Mint) }
                    SliderRow("عرض قوس لبخند", toothWidth, { toothWidth = it }, .35f..1f, onStart = { saveCheckpoint() })
                    SliderRow("ارتفاع دندان‌ها", toothHeight, { toothHeight = it }, .25f..0.9f, onStart = { saveCheckpoint() })
                    SliderRow("تنظیم عمودی نسبت به خط لب", verticalPosition, { verticalPosition = it }, .50f..0.92f, onStart = { saveCheckpoint() })
                    SliderRow("اصلاح خط وسط دندان‌ها", midline, { midline = it }, .35f..0.65f, onStart = { saveCheckpoint() })
                    Text("اصلاح دستی خطوط لب", color = Mint, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("اگر تشخیص خودکار دقیق نیست، هر مرز لب را جداگانه با این کنترل‌ها تنظیم کنید.", color = Color.LightGray, fontSize = 11.sp)
                    SliderRow("جابجایی مرز داخلی لب بالا", (upperLipOffset + .08f) / .16f, { upperLipOffset = it * .16f - .08f }, 0f..1f, onStart = { saveCheckpoint() })
                    SliderRow("جابجایی مرز داخلی لب پایین", (lowerLipOffset + .08f) / .16f, { lowerLipOffset = it * .16f - .08f }, 0f..1f, onStart = { saveCheckpoint() })
                    OutlinedButton(onClick = { saveCheckpoint(); upperLipOffset = 0f; lowerLipOffset = 0f }, modifier = Modifier.fillMaxWidth()) { Text("بازنشانی اصلاح خطوط لب", color = Mint) }
                    Text("انتخاب رنگ دندان (VITA)", color = Color.White, fontSize = 13.sp)
                    Box {
                        OutlinedButton(onClick = { shadeMenu = true }) { Text("رنگ انتخابی: $vitaShade", color = Mint) }
                        DropdownMenu(expanded = shadeMenu, onDismissRequest = { shadeMenu = false }) {
                            listOf("A1", "A2", "A3", "A3.5", "A4", "B1", "B2", "B3", "B4", "C1", "C2", "C3", "C4", "D2", "D3", "D4").forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = { vitaShade = option; shadeMenu = false })
                            }
                        }
                    }
                    SliderRow("روشنایی رنگ دندان", brightness, { brightness = it }, .65f..1f, onStart = { saveCheckpoint() })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = showGuides, onCheckedChange = { showGuides = it }, colors = CheckboxDefaults.colors(checkedColor = Mint))
                        Text("نمایش خط وسط و خطوط راهنما", color = Color.White)
                    }
                    OutlinedButton(onClick = { saveCheckpoint(); toothWidth = .72f; toothHeight = .58f; verticalPosition = .72f; midline = .50f; brightness = .92f; showGuides = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("بازنشانی تنظیمات", color = Mint)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("توجه: این نسخه ابزار شبیه‌سازی دستی و آموزشی به‌همراه استخراج خطوط لب با تشخیص چهره است؛ تشخیص مستقل تک‌تک دندان‌ها و طراحی هوشمند هنوز فعال نیست. نتیجه را پیش از هر تصمیم درمانی با معاینه و رکوردهای استاندارد تطبیق دهید.", color = Color(0xFFFFD18A), fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        }
    }
}

private fun List<PointF>.toSmilePoints(): List<SmilePoint> = map { SmilePoint(it.x, it.y) }

private fun smoothLipContour(points: List<PointF>): List<PointF> {
    if (points.size < 5) return points
    return points.mapIndexed { index, point ->
        if (index < 2 || index >= points.size - 2) point
        else {
            val window = points.subList(index - 2, index + 3)
            PointF(window.map { it.x }.average().toFloat(), window.map { it.y }.average().toFloat())
        }
    }
}

private fun renderDesign(source: Bitmap, width: Float, height: Float, vertical: Float, midline: Float, brightness: Float, shadeName: String, mouthPoints: List<PointF>, upperInner: List<PointF>, lowerInner: List<PointF>, widthFactors: List<Float>, heightFactors: List<Float>, rotations: List<Float>, xOffsets: List<Float>, yOffsets: List<Float>, shapes: List<Int>, zoom: Float, panX: Float, panY: Float): Bitmap {
    val result = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = android.graphics.Canvas(result)
    canvas.save()
    canvas.translate(panX, panY)
    canvas.scale(zoom, zoom, result.width / 2f, result.height / 2f)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.FILL }
    val detected = upperInner.size >= 4 && lowerInner.size >= 4
    val placements = SmileGeometry.layout(
        result.width, result.height, upperInner.toSmilePoints(), lowerInner.toSmilePoints(), mouthPoints.toSmilePoints(),
        width, height, vertical, midline, widthFactors, heightFactors,
        rotations, xOffsets, yOffsets
    )
    val baseColor = when (shadeName) {
        "A1" -> android.graphics.Color.rgb(255,248,232)
        "A2" -> android.graphics.Color.rgb(244,235,213)
        "A3" -> android.graphics.Color.rgb(233,220,192)
        "A3.5" -> android.graphics.Color.rgb(224,208,176)
        "A4" -> android.graphics.Color.rgb(212,193,157)
        "B1" -> android.graphics.Color.rgb(255,251,239)
        "B2" -> android.graphics.Color.rgb(243,234,208)
        "B3" -> android.graphics.Color.rgb(230,216,185)
        "B4" -> android.graphics.Color.rgb(216,195,160)
        "C1" -> android.graphics.Color.rgb(226,215,194)
        "C2" -> android.graphics.Color.rgb(214,200,177)
        "C3" -> android.graphics.Color.rgb(196,180,155)
        "C4" -> android.graphics.Color.rgb(177,159,132)
        "D2" -> android.graphics.Color.rgb(224,211,185)
        "D3" -> android.graphics.Color.rgb(207,191,164)
        "D4" -> android.graphics.Color.rgb(190,171,143)
        else -> android.graphics.Color.rgb(244,235,213)
    }
    val factor = brightness.coerceIn(.65f, 1f)
    val color = android.graphics.Color.rgb((android.graphics.Color.red(baseColor)*factor).toInt(), (android.graphics.Color.green(baseColor)*factor).toInt(), (android.graphics.Color.blue(baseColor)*factor).toInt())
    paint.color = color
    paint.alpha = 245
    for (i in 0 until 8) {
        val placement = placements[i]
        val x = placement.x
        val y = placement.y
        val w = placement.width
        val h = placement.height
        val shape = shapes.getOrElse(i) { 0 }
        val type = if (shape != 0) shape else when (i) {
            3, 4 -> 1
            2, 5 -> 2
            1, 6 -> 3
            else -> 4
        }
        val p = android.graphics.Path().apply {
            when (type) {
                1 -> {
                    moveTo(x+w*.19f,y+h*.035f)
                    cubicTo(x+w*.34f,y-h*.005f,x+w*.66f,y-h*.005f,x+w*.81f,y+h*.035f)
                    cubicTo(x+w*.94f,y+h*.16f,x+w*.97f,y+h*.48f,x+w*.94f,y+h*.76f)
                    cubicTo(x+w*.92f,y+h*.91f,x+w*.84f,y+h*.975f,x+w*.72f,y+h*.965f)
                    cubicTo(x+w*.62f,y+h*.955f,x+w*.56f,y+h*.945f,x+w*.50f,y+h*.955f)
                    cubicTo(x+w*.44f,y+h*.945f,x+w*.38f,y+h*.955f,x+w*.28f,y+h*.965f)
                    cubicTo(x+w*.16f,y+h*.975f,x+w*.08f,y+h*.91f,x+w*.06f,y+h*.76f)
                    cubicTo(x+w*.03f,y+h*.48f,x+w*.06f,y+h*.16f,x+w*.19f,y+h*.035f)
                }
                2 -> {
                    moveTo(x+w*.22f,y+h*.045f)
                    cubicTo(x+w*.37f,y-h*.015f,x+w*.66f,y+h*.005f,x+w*.80f,y+h*.07f)
                    cubicTo(x+w*.94f,y+h*.22f,x+w*.95f,y+h*.53f,x+w*.87f,y+h*.79f)
                    cubicTo(x+w*.82f,y+h*.94f,x+w*.70f,y+h*.99f,x+w*.56f,y+h*.965f)
                    cubicTo(x+w*.43f,y+h*.99f,x+w*.28f,y+h*.98f,x+w*.17f,y+h*.88f)
                    cubicTo(x+w*.07f,y+h*.72f,x+w*.08f,y+h*.29f,x+w*.22f,y+h*.045f)
                }
                3 -> {
                    moveTo(x+w*.24f,y+h*.04f)
                    cubicTo(x+w*.39f,y-h*.015f,x+w*.67f,y+h*.005f,x+w*.80f,y+h*.09f)
                    cubicTo(x+w*.94f,y+h*.29f,x+w*.91f,y+h*.59f,x+w*.78f,y+h*.82f)
                    cubicTo(x+w*.69f,y+h*.94f,x+w*.57f,y+h*.975f,x+w*.50f,y+h*.91f)
                    cubicTo(x+w*.43f,y+h*.975f,x+w*.31f,y+h*.94f,x+w*.22f,y+h*.82f)
                    cubicTo(x+w*.09f,y+h*.59f,x+w*.06f,y+h*.29f,x+w*.24f,y+h*.04f)
                }
                else -> {
                    moveTo(x+w*.20f,y+h*.055f)
                    cubicTo(x+w*.36f,y-h*.015f,x+w*.66f,y-h*.015f,x+w*.82f,y+h*.055f)
                    cubicTo(x+w*.96f,y+h*.22f,x+w*.95f,y+h*.57f,x+w*.82f,y+h*.82f)
                    cubicTo(x+w*.73f,y+h*.96f,x+w*.61f,y+h*.985f,x+w*.50f,y+h*.94f)
                    cubicTo(x+w*.39f,y+h*.985f,x+w*.27f,y+h*.96f,x+w*.18f,y+h*.82f)
                    cubicTo(x+w*.05f,y+h*.57f,x+w*.04f,y+h*.22f,x+w*.20f,y+h*.055f)
                }
            }
            close()
        }
        canvas.save()
        canvas.rotate(placement.rotation, x + w / 2f, y + h / 2f)
        canvas.drawPath(p, paint)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = (result.width / 1200f).coerceAtLeast(1f)
        paint.color = android.graphics.Color.argb(190,157,149,134)
        canvas.drawPath(p, paint)
        canvas.restore()
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = color
    }
    canvas.restore()
    return result
}

@Composable
private fun ToothArchSelector(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("14", "13", "12", "11", "21", "22", "23", "24")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { index, label ->
            val isSelected = selected == index
            val archDrop = (3.5f - kotlin.math.abs(index - 3.5f)) * 4.5f
            Column(
                Modifier.weight(1f).offset(y = archDrop.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) Mint.copy(alpha = .20f) else Panel)
                    .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) Mint else Color.White.copy(alpha = .10f), RoundedCornerShape(12.dp))
                    .clickable { onSelect(index) }
                    .padding(vertical = 7.dp, horizontal = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Canvas(Modifier.size(width = 30.dp, height = 34.dp)) {
                    val w = size.width; val h = size.height
                    val path = Path().apply {
                        moveTo(w * .18f, h * .12f)
                        quadraticTo(w * .5f, h * .00f, w * .82f, h * .12f)
                        quadraticTo(w * 1.02f, h * .32f, w * .82f, h * .72f)
                        quadraticTo(w * .72f, h * .98f, w * .58f, h * .80f)
                        quadraticTo(w * .5f, h * .70f, w * .42f, h * .80f)
                        quadraticTo(w * .28f, h * .98f, w * .18f, h * .72f)
                        quadraticTo(w * -.02f, h * .32f, w * .18f, h * .12f)
                        close()
                    }
                    drawPath(path, if (isSelected) Color(0xFFFFFDF5) else Color(0xFFE6E9E8))
                    drawPath(path, if (isSelected) Mint else Color(0xFF91A2A8), style = Stroke(width = 1.5f))
                    drawLine(Color(0xFFD4D9D5), androidx.compose.ui.geometry.Offset(w * .5f, h * .18f), androidx.compose.ui.geometry.Offset(w * .5f, h * .67f), strokeWidth = 1f)
                }
                Text(label, color = if (isSelected) Mint else Color.White, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, onValue: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, onStart: () -> Unit = {}) {
    var interactionStarted by remember(label) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 13.sp)
            Text("${(value * 100).toInt()}%", color = Mint, fontSize = 12.sp)
        }
        Slider(value = value, onValueChange = { next ->
            if (!interactionStarted) { onStart(); interactionStarted = true }
            onValue(next)
        }, onValueChangeFinished = { interactionStarted = false }, valueRange = range, colors = SliderDefaults.colors(thumbColor = Mint, activeTrackColor = Mint))
    }
}

@Composable
private fun SmilePreview(bitmap: Bitmap, width: Float, height: Float, vertical: Float, midline: Float, brightness: Float, guides: Boolean, mouthPoints: List<PointF>, upperLipOuter: List<PointF>, lowerLipOuter: List<PointF>, upperLipInner: List<PointF>, lowerLipInner: List<PointF>, eyeLinePoints: List<PointF>, facialMidlinePoint: PointF?, vitaShade: String, widthFactors: List<Float>, heightFactors: List<Float>, rotations: List<Float>, xOffsets: List<Float>, yOffsets: List<Float>, shapes: List<Int>, zoom: Float, panX: Float, panY: Float, selectedTooth: Int, showDesign: Boolean, editMode: String, onDragStart: () -> Unit, onToothDrag: (Float, Float) -> Unit, onLipDrag: (Int, Float, Float) -> Unit, onTransform: (Float, Float, Float) -> Unit) {
    val latestMouthPoints by rememberUpdatedState(mouthPoints)
    val latestUpperLipOuter by rememberUpdatedState(upperLipOuter)
    val latestLowerLipOuter by rememberUpdatedState(lowerLipOuter)
    val latestUpperLipInner by rememberUpdatedState(upperLipInner)
    val latestLowerLipInner by rememberUpdatedState(lowerLipInner)
    val latestWidthFactors by rememberUpdatedState(widthFactors.toList())
    val latestHeightFactors by rememberUpdatedState(heightFactors.toList())
    val latestRotations by rememberUpdatedState(rotations.toList())
    val latestXOffsets by rememberUpdatedState(xOffsets.toList())
    val latestYOffsets by rememberUpdatedState(yOffsets.toList())
    val latestZoom by rememberUpdatedState(zoom)
    val latestPanX by rememberUpdatedState(panX)
    val latestPanY by rememberUpdatedState(panY)
    val latestOnTransform by rememberUpdatedState(onTransform)
    val latestOnLipDrag by rememberUpdatedState(onLipDrag)
    val latestOnToothDrag by rememberUpdatedState(onToothDrag)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    Canvas(Modifier.fillMaxWidth().fillMaxHeight().pointerInput(selectedTooth, bitmap, width, height, vertical, midline, editMode) {
        awaitPointerEventScope {
          while (true) {
            val firstDown = awaitFirstDown(requireUnconsumed = false)
            var activeLip = 0
            var activeTooth = false
            var movingImage = false
            var previousCentroid = firstDown.position
            var previousSpan = 0f
            val imageScale = min(size.width / bitmap.width, size.height / bitmap.height) * latestZoom
            val imageW = bitmap.width * imageScale
            val imageH = bitmap.height * imageScale
            val imageLeft = (size.width - imageW) / 2f + latestPanX
            val imageTop = (size.height - imageH) / 2f + latestPanY
            fun distanceTo(points: List<PointF>, touch: androidx.compose.ui.geometry.Offset): Float =
                points.minOfOrNull { point ->
                    val px = imageLeft + point.x * imageScale
                    val py = imageTop + point.y * imageScale
                    kotlin.math.hypot(touch.x - px, touch.y - py)
                } ?: Float.MAX_VALUE
            val upperDistance = min(distanceTo(latestUpperLipInner, firstDown.position), distanceTo(latestUpperLipOuter, firstDown.position))
            val lowerDistance = min(distanceTo(latestLowerLipInner, firstDown.position), distanceTo(latestLowerLipOuter, firstDown.position))
            // A lip contour is draggable only when the finger actually lands near it.
            // Selecting a lip mode must never turn the entire photo into a lip-drag handle.
            val hitRadius = 64f
            activeLip = when (editMode) {
                "لب بالا" -> if (upperDistance < hitRadius) 1 else 0
                "لب پایین" -> if (lowerDistance < hitRadius) 2 else 0
                else -> when {
                    min(upperDistance, lowerDistance) < hitRadius && upperDistance <= lowerDistance -> 1
                    min(upperDistance, lowerDistance) < hitRadius -> 2
                    else -> 0
                }
            }
            if (activeLip != 0) latestOnDragStart()
            if (activeLip == 0 && editMode == "دندان") {
                val placements = SmileGeometry.layout(
                    bitmap.width, bitmap.height, latestUpperLipInner.toSmilePoints(), latestLowerLipInner.toSmilePoints(), latestMouthPoints.toSmilePoints(),
                    width, height, vertical, midline, latestWidthFactors, latestHeightFactors,
                    latestRotations, latestXOffsets, latestYOffsets
                )
                val selected = placements[selectedTooth]
                val toothX = imageLeft + selected.x * imageScale
                val toothY = imageTop + selected.y * imageScale
                val toothW = selected.width * imageScale
                val toothH = selected.height * imageScale
                activeTooth = firstDown.position.x in (toothX - toothW * .25f)..(toothX + toothW * 1.25f) &&
                    firstDown.position.y in (toothY - toothH * .25f)..(toothY + toothH * 1.25f)
                if (activeTooth) latestOnDragStart()
            }
            if (activeLip == 0 && !activeTooth) movingImage = true
            do {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    val centroid = androidx.compose.ui.geometry.Offset(
                        pressed.map { it.position.x }.average().toFloat(),
                        pressed.map { it.position.y }.average().toFloat()
                    )
                    val span = pressed.map { change ->
                        kotlin.math.hypot(change.position.x - centroid.x, change.position.y - centroid.y)
                    }.average().toFloat()
                    // Establish the two-finger baseline first; do not jump on the first pinch frame.
                    if (previousSpan > 0f && span > 0f) {
                        val zoomFactor = span / previousSpan
                        val panDelta = centroid - previousCentroid
                        latestOnTransform(zoomFactor, panDelta.x, panDelta.y)
                    }
                    previousCentroid = centroid
                    previousSpan = span
                    pressed.forEach { it.consume() }
                } else if (pressed.size == 1) {
                    val change = pressed.first()
                    val delta = change.position - change.previousPosition
                    if (previousSpan > 0f) {
                        // After a pinch, the remaining finger pans the image instead of deforming a lip.
                        latestOnTransform(1f, delta.x, delta.y)
                        activeLip = 0
                        activeTooth = false
                        movingImage = true
                    }
                    if (activeLip != 0) {
                        val scaleNow = min(size.width / bitmap.width, size.height / bitmap.height) * latestZoom
                        if (scaleNow > 0f) latestOnLipDrag(activeLip, delta.x / scaleNow, delta.y / scaleNow)
                        change.consume()
                    } else if (activeTooth) {
                        latestOnToothDrag(delta.x, delta.y)
                        change.consume()
                    } else if (movingImage) {
                        latestOnTransform(1f, delta.x, delta.y)
                        change.consume()
                    }
                    previousCentroid = change.position
                    previousSpan = 0f
                } else {
                    previousSpan = 0f
                }
            } while (event.changes.any { it.pressed })
          }
        }
    }){ 
        val image = bitmap.asImageBitmap()
        val scale = min(size.width / bitmap.width, size.height / bitmap.height) * zoom
        val drawnW = bitmap.width * scale
        val drawnH = bitmap.height * scale
        val left = (size.width - drawnW) / 2f + panX
        val top = (size.height - drawnH) / 2f + panY
        drawImage(image, dstOffset = androidx.compose.ui.unit.IntOffset(left.toInt(), top.toInt()), dstSize = androidx.compose.ui.unit.IntSize(drawnW.toInt(), drawnH.toInt()))
        if (!showDesign) return@Canvas
        val detected = upperLipInner.size >= 4 && lowerLipInner.size >= 4
        val placements = SmileGeometry.layout(
            bitmap.width, bitmap.height, upperLipInner.toSmilePoints(), lowerLipInner.toSmilePoints(), mouthPoints.toSmilePoints(),
            width, height, vertical, midline, widthFactors, heightFactors,
            rotations, xOffsets, yOffsets
        )
        val guideLeft = (upperLipInner + lowerLipInner + mouthPoints).minOfOrNull { it.x } ?: bitmap.width * .35f
        val guideRight = (upperLipInner + lowerLipInner + mouthPoints).maxOfOrNull { it.x } ?: bitmap.width * .65f
        val centerX = left + ((guideLeft + guideRight) / 2f) * scale
        val guideY = top + (upperLipInner.minOfOrNull { it.y } ?: mouthPoints.minOfOrNull { it.y } ?: bitmap.height * .7f) * scale
        // Upper anterior teeth overlay: central incisors, lateral incisors and canines/premolars.
        for (i in 0 until 8) {
            val placement = placements[i]
            val x = left + placement.x * scale
            val y = top + placement.y * scale
            val w = placement.width * scale
            val h = placement.height * scale
            val shape = shapes.getOrElse(i) { 0 }
            val path = buildComposeToothPath(x, y, w, h, i, shape)
            val baseShade = when (vitaShade) {
                "A1" -> Color(0xFFFFF8E8)
                "A2" -> Color(0xFFF4EBD5)
                "A3" -> Color(0xFFE9DCC0)
                "A3.5" -> Color(0xFFE0D0B0)
                "A4" -> Color(0xFFD4C19D)
                "B1" -> Color(0xFFFFFBEF)
                "B2" -> Color(0xFFF3EAD0)
                "B3" -> Color(0xFFE6D8B9)
                "B4" -> Color(0xFFD8C3A0)
                "C1" -> Color(0xFFE2D7C2)
                "C2" -> Color(0xFFD6C8B1)
                "C3" -> Color(0xFFC4B49B)
                "C4" -> Color(0xFFB19F84)
                "D2" -> Color(0xFFE0D3B9)
                "D3" -> Color(0xFFCFBFA4)
                "D4" -> Color(0xFFBEAB8F)
                else -> Color(0xFFF4EBD5)
            }
            val toothColor = Color((baseShade.red * brightness).coerceIn(0f, 1f), (baseShade.green * brightness).coerceIn(0f, 1f), (baseShade.blue * brightness).coerceIn(0f, 1f), .96f)
            rotate(placement.rotation, androidx.compose.ui.geometry.Offset(x + w / 2f, y + h / 2f)) {
                drawPath(path, brush = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = .95f), toothColor, toothColor.copy(alpha = .96f))))
                drawPath(path, if (i == selectedTooth) Mint else Color(0xFF9D9586).copy(alpha = .65f), style = Stroke(width = if (i == selectedTooth) 3f else 1.2f))
                drawLine(Color.White.copy(alpha = .42f), androidx.compose.ui.geometry.Offset(x + w * .27f, y + h * .22f), androidx.compose.ui.geometry.Offset(x + w * .35f, y + h * .68f), strokeWidth = w * .035f)
            }
        }
        fun drawContour(points: List<PointF>, color: Color, stroke: Float) {
            if (points.size < 3) return
            val contourPath = Path()
            points.forEachIndexed { index, point ->
                val px = left + point.x * scale
                val py = top + point.y * scale
                if (index == 0) contourPath.moveTo(px, py) else contourPath.lineTo(px, py)
            }
            drawPath(contourPath, color, style = Stroke(width = stroke))
        }
        if (detected) {
            drawContour(upperLipOuter, Color(0xFFFF8A9B), 2.4f)
            drawContour(lowerLipOuter, Color(0xFFFF8A9B), 2.4f)
            drawContour(upperLipInner, Mint, 2.0f)
            drawContour(lowerLipInner, Mint, 2.0f)
        }
        if (guides) {
            drawLine(Mint.copy(alpha = .9f), androidx.compose.ui.geometry.Offset(centerX, top), androidx.compose.ui.geometry.Offset(centerX, top + drawnH), strokeWidth = 1.5f)
            drawLine(Color.Yellow.copy(alpha = .8f), androidx.compose.ui.geometry.Offset(left, guideY), androidx.compose.ui.geometry.Offset(left + drawnW, guideY), strokeWidth = 1.2f)
            if (eyeLinePoints.size == 2) {
                val a = eyeLinePoints[0]; val b = eyeLinePoints[1]
                drawLine(Color.Cyan.copy(alpha = .9f), androidx.compose.ui.geometry.Offset(left + a.x * scale, top + a.y * scale), androidx.compose.ui.geometry.Offset(left + b.x * scale, top + b.y * scale), strokeWidth = 2f)
            }
            facialMidlinePoint?.let { point ->
                val x = left + point.x * scale
                drawLine(Color.Magenta.copy(alpha = .8f), androidx.compose.ui.geometry.Offset(x, top), androidx.compose.ui.geometry.Offset(x, top + drawnH), strokeWidth = 1.5f)
            }
        }
    }
}


/** Anatomical-style silhouettes for the eight visible upper anterior teeth.
 * This remains a 2-D design overlay; it does not claim automatic tooth segmentation.
 */
private fun buildComposeToothPath(x: Float, y: Float, w: Float, h: Float, index: Int, shape: Int): Path {
    val type = if (shape != 0) shape else when (index) {
        3, 4 -> 1
        2, 5 -> 2
        1, 6 -> 3
        else -> 4
    }
    return Path().apply {
        when (type) {
            // Maxillary central incisor: broad crown, gently rounded line angles and a near-flat incisal edge.
            1 -> {
                moveTo(x+w*.19f,y+h*.035f)
                cubicTo(x+w*.34f,y-h*.005f,x+w*.66f,y-h*.005f,x+w*.81f,y+h*.035f)
                cubicTo(x+w*.94f,y+h*.16f,x+w*.97f,y+h*.48f,x+w*.94f,y+h*.76f)
                cubicTo(x+w*.92f,y+h*.91f,x+w*.84f,y+h*.975f,x+w*.72f,y+h*.965f)
                cubicTo(x+w*.62f,y+h*.955f,x+w*.56f,y+h*.945f,x+w*.50f,y+h*.955f)
                cubicTo(x+w*.44f,y+h*.945f,x+w*.38f,y+h*.955f,x+w*.28f,y+h*.965f)
                cubicTo(x+w*.16f,y+h*.975f,x+w*.08f,y+h*.91f,x+w*.06f,y+h*.76f)
                cubicTo(x+w*.03f,y+h*.48f,x+w*.06f,y+h*.16f,x+w*.19f,y+h*.035f)
            }
            // Lateral incisor: narrower and more rounded, with a subtly sloping distal corner.
            2 -> {
                moveTo(x+w*.22f,y+h*.045f)
                cubicTo(x+w*.37f,y-h*.015f,x+w*.66f,y+h*.005f,x+w*.80f,y+h*.07f)
                cubicTo(x+w*.94f,y+h*.22f,x+w*.95f,y+h*.53f,x+w*.87f,y+h*.79f)
                cubicTo(x+w*.82f,y+h*.94f,x+w*.70f,y+h*.99f,x+w*.56f,y+h*.965f)
                cubicTo(x+w*.43f,y+h*.99f,x+w*.28f,y+h*.98f,x+w*.17f,y+h*.88f)
                cubicTo(x+w*.07f,y+h*.72f,x+w*.08f,y+h*.29f,x+w*.22f,y+h*.045f)
            }
            // Canine: convex labial outline and a distinct cusp tip.
            3 -> {
                moveTo(x+w*.24f,y+h*.04f)
                cubicTo(x+w*.39f,y-h*.015f,x+w*.67f,y+h*.005f,x+w*.80f,y+h*.09f)
                cubicTo(x+w*.94f,y+h*.29f,x+w*.91f,y+h*.59f,x+w*.78f,y+h*.82f)
                cubicTo(x+w*.69f,y+h*.94f,x+w*.57f,y+h*.975f,x+w*.50f,y+h*.91f)
                cubicTo(x+w*.43f,y+h*.975f,x+w*.31f,y+h*.94f,x+w*.22f,y+h*.82f)
                cubicTo(x+w*.09f,y+h*.59f,x+w*.06f,y+h*.29f,x+w*.24f,y+h*.04f)
            }
            // First premolar: fuller buccal crown with a gently rounded occlusal contour.
            else -> {
                moveTo(x+w*.20f,y+h*.055f)
                cubicTo(x+w*.36f,y-h*.015f,x+w*.66f,y-h*.015f,x+w*.82f,y+h*.055f)
                cubicTo(x+w*.96f,y+h*.22f,x+w*.95f,y+h*.57f,x+w*.82f,y+h*.82f)
                cubicTo(x+w*.73f,y+h*.96f,x+w*.61f,y+h*.985f,x+w*.50f,y+h*.94f)
                cubicTo(x+w*.39f,y+h*.985f,x+w*.27f,y+h*.96f,x+w*.18f,y+h*.82f)
                cubicTo(x+w*.05f,y+h*.57f,x+w*.04f,y+h*.22f,x+w*.20f,y+h*.055f)
            }
        }
        close()
    }
}
