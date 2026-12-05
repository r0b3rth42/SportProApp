package com.example.sportproapp.presentation.community

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.sportproapp.data.model.SolicitudEntrenadorDetalle
import com.example.sportproapp.data.remote.supabase.UsuarioRepository
import com.example.sportproapp.presentation.auth.CardBorderColor
import com.example.sportproapp.presentation.auth.DarkBackground
import com.example.sportproapp.presentation.auth.DarkCardBackground
import com.example.sportproapp.presentation.auth.PrimaryLime
import com.example.sportproapp.presentation.auth.TextMuted
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SolicitudEntrenadorScreen(
    navController: NavController,
    solicitudId: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var solicitud by remember { mutableStateOf<SolicitudEntrenadorDetalle?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(solicitudId) {
        UsuarioRepository.getSolicitudEntrenadorDetalle(solicitudId).fold(
            onSuccess = { solicitud = it },
            onFailure = { error = it.message ?: "No se pudo cargar la solicitud." }
        )
        isLoading = false
    }

    Scaffold(
        containerColor = DarkBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Solicitud de entrenador",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp),
            contentAlignment = if (isLoading) Alignment.Center else Alignment.TopCenter
        ) {
            when {
                isLoading -> CircularProgressIndicator(color = PrimaryLime)
                error != null -> Text(error.orEmpty(), color = Color.Red)
                solicitud != null -> {
                    val detalle = solicitud!!
                    val pendiente = detalle.solicitud.estado == "PENDIENTE"
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CardBorderColor, RoundedCornerShape(20.dp)),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = DarkCardBackground)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = if (pendiente) "Pendiente de aprobación" else "Solicitud ${detalle.solicitud.estado.lowercase()}",
                                    color = if (pendiente) PrimaryLime else TextMuted,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                SolicitudDato(Icons.Outlined.Person, "Entrenador", detalle.entrenadorNombre)
                                SolicitudDato(Icons.Outlined.Groups, "Equipo solicitado", detalle.equipoNombre)
                                SolicitudDato(Icons.Outlined.Badge, "Número de licencia", detalle.solicitud.licenciaNumero)
                            }
                        }

                        if (pendiente) {
                            Button(
                                onClick = {
                                    resolverSolicitud(
                                        solicitudId = solicitudId,
                                        aprobar = true,
                                        onStart = { isSaving = true },
                                        onFinish = { isSaving = false },
                                        onSuccess = {
                                            Toast.makeText(context, "Solicitud aprobada", Toast.LENGTH_SHORT).show()
                                            navController.popBackStack()
                                        },
                                        onFailure = { mensaje ->
                                            Toast.makeText(context, mensaje, Toast.LENGTH_LONG).show()
                                        },
                                        scope = scope
                                    )
                                },
                                enabled = !isSaving,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryLime,
                                    contentColor = DarkBackground
                                )
                            ) {
                                Text(
                                    text = if (isSaving) "Procesando..." else "Aceptar solicitud",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    resolverSolicitud(
                                        solicitudId = solicitudId,
                                        aprobar = false,
                                        onStart = { isSaving = true },
                                        onFinish = { isSaving = false },
                                        onSuccess = {
                                            Toast.makeText(context, "Solicitud rechazada", Toast.LENGTH_SHORT).show()
                                            navController.popBackStack()
                                        },
                                        onFailure = { mensaje ->
                                            Toast.makeText(context, mensaje, Toast.LENGTH_LONG).show()
                                        },
                                        scope = scope
                                    )
                                },
                                enabled = !isSaving,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Rechazar solicitud")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SolicitudDato(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = TextMuted, fontSize = 12.sp)
        androidx.compose.foundation.layout.Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryLime)
            Text(value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun resolverSolicitud(
    solicitudId: String,
    aprobar: Boolean,
    onStart: () -> Unit,
    onFinish: () -> Unit,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope
) {
    val administradorId = FirebaseAuth.getInstance().currentUser?.uid
    if (administradorId == null) {
        onFailure("Sesión inválida. Vuelve a iniciar sesión.")
        return
    }

    onStart()
    scope.launch {
        UsuarioRepository.resolverSolicitudEntrenador(
            solicitudId = solicitudId,
            administradorId = administradorId,
            aprobar = aprobar
        ).fold(
            onSuccess = { onSuccess() },
            onFailure = { onFailure(it.message ?: "No se pudo resolver la solicitud.") }
        )
        onFinish()
    }
}
