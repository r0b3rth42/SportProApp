package com.example.sportproapp.presentation.auth

import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.sportproapp.data.model.Equipo
import com.example.sportproapp.data.remote.supabase.EquipoRepository
import com.example.sportproapp.data.remote.supabase.UsuarioRepository
import com.example.sportproapp.data.session.UserSessionManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachProfileCompletionScreen(
    navController: NavController
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentUser = FirebaseAuth.getInstance().currentUser

    var licencia by remember { mutableStateOf("") }
    var licenciaError by remember { mutableStateOf(false) }
    var equipos by remember { mutableStateOf<List<Equipo>>(emptyList()) }
    var selectedEquipo by remember { mutableStateOf<Equipo?>(null) }
    var equipoError by remember { mutableStateOf(false) }
    var isDropdownExpanded by remember { mutableStateOf(false) }
    var isLoadingEquipos by remember { mutableStateOf(true) }
    var equiposError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(currentUser?.uid) {
        val uid = currentUser?.uid
        if (uid == null) {
            equiposError = "Sesión inválida. Vuelve a iniciar sesión."
            isLoadingEquipos = false
            return@LaunchedEffect
        }

        UsuarioRepository.getUser(uid).fold(
            onSuccess = { usuario ->
                val academiaId = usuario.academiaId
                if (academiaId.isNullOrBlank()) {
                    equiposError = "Tu cuenta no tiene una academia asociada."
                    isLoadingEquipos = false
                } else {
                    EquipoRepository.getEquiposByAcademy(academiaId).fold(
                        onSuccess = { lista ->
                            equipos = lista.filter { it.status.equals("ACTIVE", ignoreCase = true) }
                            isLoadingEquipos = false
                        },
                        onFailure = { error ->
                            equiposError = error.message ?: "No se pudieron cargar los equipos."
                            isLoadingEquipos = false
                        }
                    )
                }
            },
            onFailure = { error ->
                equiposError = error.message ?: "No se pudo cargar tu cuenta."
                isLoadingEquipos = false
            }
        )
    }

    Scaffold(containerColor = DarkBackground) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 28.dp, bottom = 24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(Color(0xFF162D24), RoundedCornerShape(20.dp))
                            .border(1.dp, PrimaryLime, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FitnessCenter,
                            contentDescription = "Entrenador",
                            tint = PrimaryLime,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Completa tu registro",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Ingresa tu licencia y solicita un equipo de tu academia.",
                        color = TextMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CardBorderColor, RoundedCornerShape(24.dp)),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCardBackground)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Licencia de entrenador",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = licencia,
                            onValueChange = {
                                if (it.length <= 50) {
                                    licencia = it
                                    if (licenciaError) licenciaError = false
                                }
                            },
                            placeholder = { Text("Ej. LIC-123456", color = TextMuted) },
                            singleLine = true,
                            isError = licenciaError,
                            leadingIcon = {
                                Icon(Icons.Outlined.Badge, contentDescription = null, tint = TextMuted)
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = InputBackgroundColor,
                                unfocusedContainerColor = InputBackgroundColor,
                                focusedBorderColor = PrimaryLime,
                                unfocusedBorderColor = CardBorderColor,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                        if (licenciaError) {
                            Text(
                                text = "Ingresa tu licencia de entrenador.",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp
                            )
                        }

                        Text(
                            text = "Equipo al que deseas unirte",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        ExposedDropdownMenuBox(
                            expanded = isDropdownExpanded,
                            onExpandedChange = {
                                if (!isLoadingEquipos && equiposError == null) {
                                    isDropdownExpanded = !isDropdownExpanded
                                }
                            }
                        ) {
                            OutlinedTextField(
                                value = selectedEquipo?.let { "${it.nombre} · ${it.categoria}" } ?: "",
                                onValueChange = {},
                                readOnly = true,
                                placeholder = {
                                    Text(
                                        text = if (isLoadingEquipos) "Cargando equipos..." else "Selecciona un equipo",
                                        color = TextMuted,
                                        fontSize = 14.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Groups, contentDescription = null, tint = TextMuted)
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = isDropdownExpanded)
                                },
                                isError = equipoError,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(
                                        ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                        enabled = !isLoadingEquipos && equiposError == null
                                    ),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = InputBackgroundColor,
                                    unfocusedContainerColor = InputBackgroundColor,
                                    focusedBorderColor = PrimaryLime,
                                    unfocusedBorderColor = CardBorderColor,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )
                            ExposedDropdownMenu(
                                expanded = isDropdownExpanded,
                                onDismissRequest = { isDropdownExpanded = false },
                                modifier = Modifier.background(DarkCardBackground)
                            ) {
                                equipos.forEach { equipo ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("${equipo.nombre} · ${equipo.categoria}", color = Color.White)
                                        },
                                        onClick = {
                                            selectedEquipo = equipo
                                            equipoError = false
                                            isDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        if (equipoError) {
                            Text(
                                text = "Selecciona el equipo al que deseas unirte.",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp
                            )
                        } else if (equiposError != null) {
                            Text(
                                text = equiposError.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp
                            )
                        } else if (!isLoadingEquipos && equipos.isEmpty()) {
                            Text(
                                text = "No hay equipos activos en tu academia para solicitar ingreso.",
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        licenciaError = licencia.isBlank()
                        equipoError = selectedEquipo == null
                        if (licenciaError || equipoError) return@Button

                        val user = currentUser
                        if (user == null) {
                            Toast.makeText(context, "Sesión inválida. Vuelve a iniciar sesión.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }

                        isLoading = true
                        coroutineScope.launch {
                            UsuarioRepository.solicitarEquipoEntrenador(
                                entrenadorId = user.uid,
                                equipoId = selectedEquipo!!.id,
                                licenciaNumero = licencia.trim()
                            ).fold(
                                onSuccess = {
                                    val userName = UsuarioRepository.getUser(user.uid)
                                        .getOrNull()
                                        ?.name
                                        ?.takeIf { it.isNotBlank() }
                                        ?: "Entrenador"
                                    UserSessionManager.getCurrentUser()?.let { session ->
                                        UserSessionManager.setSession(session.copy(coachApproved = false))
                                    }
                                    isLoading = false
                                    Toast.makeText(
                                        context,
                                        "Solicitud enviada. El administrador debe aprobar tu ingreso al equipo.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    navController.navigate(
                                        "home/${Uri.encode(userName)}/DT"
                                    ) {
                                        popUpTo("register-coach-profile") { inclusive = true }
                                    }
                                },
                                onFailure = { error ->
                                    isLoading = false
                                    Toast.makeText(
                                        context,
                                        error.message ?: "No se pudo enviar la solicitud de equipo.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            )
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryLime,
                        contentColor = DarkBackground
                    )
                ) {
                    Text(
                        text = if (isLoading) "Enviando solicitud..." else "Solicitar ingreso al equipo",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
