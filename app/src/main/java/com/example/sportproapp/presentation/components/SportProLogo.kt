package com.example.sportproapp.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sportproapp.presentation.auth.DarkBackground
import com.example.sportproapp.presentation.auth.PrimaryLime

@Composable
fun SportProLogo(
    iconSize: Dp = 68.dp,
    iconContentSize: Dp = 38.dp,
    titleSize: TextUnit = 32.sp,
    showWordmark: Boolean = true,
    iconCornerSize: Dp = 20.dp
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .background(PrimaryLime, shape = RoundedCornerShape(iconCornerSize)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.SportsSoccer,
                contentDescription = "Logo de SportPro",
                tint = DarkBackground,
                modifier = Modifier.size(iconContentSize)
            )
        }

        if (showWordmark) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Sport",
                    color = Color.White,
                    fontSize = titleSize,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pro",
                    color = PrimaryLime,
                    fontSize = titleSize,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
