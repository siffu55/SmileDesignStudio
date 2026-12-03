package com.smiledesign.studio

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SmileDesignApp() }
    }
}

private val DarkBackground = Color(0xFF101C25)
private val PanelColor = Color(0xFF1B2D38)
private val AccentColor = Color(0xFF40C9AE)
private val MainText = Color(0xFFF1F5F5)
private val MutedText = Color(0xFFB5C4CA)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmileDesignApp() {
    val context = LocalContext.current
    var patientName by remember { mutableStateOf("") }
    var selectedImage by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var imageError by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri).use { stream ->
                    selectedImage = stream?.let { BitmapFactory.decodeStream(it) }
                }
                imageError = if (selectedImage == null) "خواندن تصویر ناموفق بود؛ عکس دیگری انتخاب کنید." else null
            } catch (_: Exception) {
                selectedImage = null
                imageError = "امکان باز کردن این تصویر وجود ندارد."
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AccentColor,
            background = DarkBackground,
            surface = PanelColor,
            onPrimary = DarkBackground,
            onBackground = MainText,
            onSurface = MainText
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = DarkBackground) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "SMILE DESIGN STUDIO",
                    color = AccentColor,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "DIGITAL DENTAL WORKSPACE",
                    color = MutedText,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = PanelColor),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("پرونده بیمار", color = AccentColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = patientName,
                            onValueChange = { patientName = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("نام بیمار (اختیاری)") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { imagePicker.launch("image/*") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentColor)
                        ) {
                            Text("انتخاب عکس بیمار از گالری", color = DarkBackground, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = PanelColor),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("تصویر بیمار", color = AccentColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        if (selectedImage != null) {
                            Image(
                                bitmap = selectedImage!!.asImageBitmap(),
                                contentDescription = "تصویر انتخاب‌شده بیمار",
                                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(210.dp).background(DarkBackground, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("هنوز عکسی انتخاب نشده است", color = MutedText)
                            }
                        }
                        imageError?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = PanelColor),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("مراحل طراحی لبخند", color = AccentColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("۱. ثبت عکس بیمار و انتخاب تصویر\n۲. بررسی و ترسیم خطوط راهنمای چهره\n۳. طراحی و شبیه‌سازی فرم دندان‌ها\n۴. مقایسه قبل و بعد و ذخیره پرونده", color = MainText, lineHeight = 25.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "توجه: در این نسخه انتخاب و نمایش عکس فعال است. تحلیل خودکار چهره و شبیه‌سازی واقعی دندان هنوز پیاده‌سازی نشده و این برنامه ابزار تشخیصی یا جایگزین قضاوت بالینی نیست.",
                            color = MutedText,
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text("Smile Design Studio • Version 1.0", color = AccentColor, fontSize = 11.sp)
            }
        }
    }
}
