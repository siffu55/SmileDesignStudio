package com.smiledesign.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            SmileDesignApp()
        }
    }
}

private val DarkBackground = Color(0xFF101C25)
private val PanelColor = Color(0xFF1B2D38)
private val AccentColor = Color(0xFF40C9AE)
private val TextColor = Color(0xFFF1F5F5)

@Composable
fun SmileDesignApp() {
    var selectedTab by remember { mutableStateOf("Home") }

    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = DarkBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                Text(
                    text = "SMILE DESIGN",
                    color = AccentColor,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "DIGITAL SMILE STUDIO",
                    color = TextColor,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(30.dp))

                Text(
                    text = "Welcome to your Smile Studio",
                    color = TextColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(20.dp))

                val options = listOf(
                    "New Patient",
                    "Face Analysis",
                    "Smile Design",
                    "Shade Studio",
                    "Before / After",
                    "Patient Cases"
                )

                options.forEach { option ->
                    Button(
                        onClick = { selectedTab = option },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PanelColor
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = option,
                            color = if (selectedTab == option)
                                AccentColor else TextColor,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Text(
                    text = "Professional Dental Smile Design",
                    color = AccentColor,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}
