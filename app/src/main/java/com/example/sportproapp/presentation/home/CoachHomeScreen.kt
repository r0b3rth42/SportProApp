package com.example.sportproapp.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.sportproapp.data.remote.FirebaseAuthManager
import com.example.sportproapp.data.remote.supabase.UsuarioRepository
import com.example.sportproapp.data.session.UserSessionManager
import com.example.sportproapp.presentation.auth.CardBorderColor
import com.example.sportproapp.presentation.auth.DarkBackground
import com.example.sportproapp.presentation.auth.DarkCardBackground
import com.example.sportproapp.presentation.auth.PrimaryLime
import com.example.sportproapp.presentation.auth.TextMuted
import kotlinx.coroutines.launch

@Composable
fun CoachHomeScreen(
    navController: NavController,
    userName: String
) {
    var showLogoutConfirmation by remember { mutableStateOf(false) }
    val userSession by UserSessionManager.userSession.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    var approvalError by remember { mutableStateOf(false) }
    var isApproved by remember(userSession?.coachApproved) {
        mutableStateOf(userSession?.coachApproved == true)
    }

    LaunchedEffect(userSession?.uid) {
        val uid = userSession?.uid ?: return@LaunchedEffect
        UsuarioRepository.getSolicitudEntrenadorEstado(uid).fold(
            onSuccess = { estado ->
                isApproved = estado == "APROBADA"
                approvalError = false
                userSession?.let { session ->
                    UserSessionManager.setSession(session.copy(coachApproved = isApproved))
                }
            },
            onFailure = { approvalError = true }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Hola, $userName",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Panel del entrenador",
                    color = TextMuted,
                    fontSize = 14.sp
                )
            }

            item {
                Text(
                    text = "Gestión deportiva",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                )
            }

            if (!isApproved) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = DarkCardBackground)
                    ) {
                        Text(
                            text = if (approvalError) {
                                "No se pudo verificar la aprobación. Las funciones siguen deshabilitadas; vuelve a iniciar sesión para intentarlo de nuevo."
                            } else {
                                "Tu solicitud está pendiente de aprobación del administrador. Las funciones estarán deshabilitadas hasta que sea aprobada."
                            },
                            color = TextMuted,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(18.dp)
                        )
                        OutlinedButton(
                            onClick = {
                                coroutineScope.launch {
                                    userSession?.uid?.let { uid ->
                                        UsuarioRepository.getSolicitudEntrenadorEstado(uid).fold(
                                            onSuccess = { estado ->
                                                isApproved = estado == "APROBADA"
                                                approvalError = false
                                                userSession?.let { session ->
                                                    UserSessionManager.setSession(
                                                        session.copy(coachApproved = isApproved)
                                                    )
                                                }
                                            },
                                            onFailure = { approvalError = true }
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp)
                        ) {
                            Text("Actualizar estado")
                        }
                    }
                }
            }

            item {
                CoachActionCard(
                    icon = Icons.Outlined.Group,
                    title = "Mis equipos",
                    description = "Consulta y administra tus equipos",
                    enabled = isApproved,
                    onClick = { navController.navigate("teams") }
                )
            }

            item {
                CoachActionCard(
                    icon = Icons.Outlined.CalendarToday,
                    title = "Entrenamientos",
                    description = "Planifica sesiones y toma asistencia",
                    enabled = isApproved,
                    onClick = { navController.navigate("entrenamiento") }
                )
            }

            item {
                CoachActionCard(
                    icon = Icons.Outlined.EmojiEvents,
                    title = "Partidos",
                    description = "Revisa partidos y desafíos",
                    enabled = isApproved,
                    onClick = { navController.navigate("matches") }
                )
            }

            item {
                OutlinedButton(
                    onClick = { showLogoutConfirmation = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF3B30).copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFFF3B30).copy(alpha = 0.08f),
                        contentColor = Color(0xFFFF3B30)
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cerrar sesión", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showLogoutConfirmation) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmation = false },
            containerColor = DarkCardBackground,
            title = {
                Text("¿Cerrar sesión?", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Tendrás que volver a iniciar sesión para acceder a SportPro.",
                    color = TextMuted,
                    textAlign = TextAlign.Start
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        FirebaseAuthManager.logout()
                        UserSessionManager.clearSession()
                        showLogoutConfirmation = false
                        navController.navigate("login") {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF3B30),
                        contentColor = Color.White
                    )
                ) {
                    Text("Cerrar sesión")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showLogoutConfirmation = false }) {
                    Text("Cancelar", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun CoachActionCard(
    icon: ImageVector,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CardBorderColor, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) DarkCardBackground else DarkCardBackground.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) PrimaryLime else TextMuted
            )
            Column {
                Text(
                    text = title,
                    color = if (enabled) Color.White else TextMuted,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    color = TextMuted,
                    fontSize = 13.sp
                )
            }
        }
    }
}
