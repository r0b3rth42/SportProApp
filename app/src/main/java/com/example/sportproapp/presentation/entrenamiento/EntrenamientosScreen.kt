package com.example.sportproapp.presentation.entrenamiento

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val BackgroundColor = Color(0xFF09120F)
val CardBackgroundColor = Color(0xFF0F1E19)
val PrimaryGreen = Color(0xFFCCFF00)
val TextGray = Color(0xFF8A9E97)
val CardBorderColor = Color(0xFF1B2E28)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrenamientosScreen(
    navController: NavController,
    onAddClick: () -> Unit,
    equipoId: String? = null,
    equipoNombre: String? = null,
    viewModel: EntrenamientosViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var fechaSeleccionada by remember { mutableStateOf(fechaHoy()) }

    // Si viene un equipoId, se filtran los entrenamientos por ese equipo
    LaunchedEffect(equipoId) {
        if (!equipoId.isNullOrBlank()) {
            viewModel.fetchEntrenamientosPorEquipo(equipoId)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundColor)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            // Header: Botón Volver (si es pantalla de un equipo) + Título y Subtítulo
            item {
                Spacer(modifier = Modifier.height(16.dp))

                if (!equipoNombre.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver",
                                tint = Color.White
                            )
                        }
                        Text(
                            text = equipoNombre,
                            color = PrimaryGreen,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = "Entrenamientos",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (!equipoNombre.isNullOrBlank()) "Sesiones de $equipoNombre" else "Planificación semanal",
                    color = TextGray,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
            }

            // Calendario Semanal
            item {
                SelectorDiasSemana(
                    fechaSeleccionada = fechaSeleccionada,
                    onFechaSeleccionada = { fechaSeleccionada = it }
                )
                Spacer(modifier = Modifier.height(24.dp))
            }

            // Subtítulo
            item {
                Text(
                    text = "Sesiones registradas",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Renderizado condicional según UiState desde Supabase
            when (val state = uiState) {
                is EntrenamientosUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = PrimaryGreen)
                        }
                    }
                }
                is EntrenamientosUiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CardBackgroundColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        if (!equipoId.isNullOrBlank()) {
                                            viewModel.fetchEntrenamientosPorEquipo(equipoId)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                                ) {
                                    Text("Reintentar", color = Color.Black)
                                }
                            }
                        }
                    }
                }
                is EntrenamientosUiState.Success -> {
                    val entrenamientosDelDia = state.entrenamientos.filter {
                        it.fecha.take(10) == fechaSeleccionada
                    }
                    if (entrenamientosDelDia.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No hay entrenamientos programados para este día.",
                                    color = TextGray,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        items(entrenamientosDelDia) { entrenamiento ->
                            TarjetaEntrenamiento(entrenamiento, nombreEquipoOverride = equipoNombre)
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(90.dp)) }
        }

        // Botón Floating Action (+) para Crear Entrenamiento
        FloatingActionButton(
            onClick = onAddClick,
            containerColor = PrimaryGreen,
            contentColor = Color.Black,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 20.dp)
                .size(60.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Agregar Entrenamiento",
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
fun SelectorDiasSemana(
    fechaSeleccionada: String,
    onFechaSeleccionada: (String) -> Unit
) {
    val diasSemana = remember {
        val calendario = Calendar.getInstance()
        val diasDesdeLunes = (calendario.get(Calendar.DAY_OF_WEEK) + 5) % 7
        calendario.add(Calendar.DAY_OF_YEAR, -diasDesdeLunes)
        val formatoFecha = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val formatoDia = SimpleDateFormat("d", Locale.getDefault())
        val letrasDias = listOf("L", "M", "X", "J", "V", "S", "D")
        (0..6).map { indice ->
            val fecha = calendario.time
            val dia = letrasDias[indice] to formatoDia.format(fecha)
            val fechaIso = formatoFecha.format(fecha)
            calendario.add(Calendar.DAY_OF_YEAR, 1)
            Triple(dia.first, dia.second, fechaIso)
        }
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(diasSemana) { (letra, numero, fecha) ->
            val esSeleccionado = fecha == fechaSeleccionada
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .size(width = 46.dp, height = 64.dp)
                    .background(
                        color = if (esSeleccionado) PrimaryGreen else CardBackgroundColor,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = if (esSeleccionado) Color.Transparent else CardBorderColor,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onFechaSeleccionada(fecha) }
            ) {
                Text(
                    text = letra,
                    color = if (esSeleccionado) Color.Black else TextGray,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = numero,
                    color = if (esSeleccionado) Color.Black else Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

fun fechaHoy(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

@Composable
fun TarjetaEntrenamiento(
    entrenamiento: Entrenamiento,
    nombreEquipoOverride: String? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBackgroundColor),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Horario y Estado
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = PrimaryGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${entrenamiento.horaIni} - ${entrenamiento.horaFin}",
                        color = PrimaryGreen,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Cálculo de etiqueta y color por estado
                val (textoEstado, colorEstado) = when (entrenamiento.estado) {
                    1 -> "En Curso" to PrimaryGreen
                    2 -> "Planificado" to TextGray
                    3 -> "Completado" to Color(0xFF00FF66)
                    else -> "Programado" to PrimaryGreen
                }

                Box(
                    modifier = Modifier
                        .border(1.dp, colorEstado, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = textoEstado,
                        color = colorEstado,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = CardBorderColor, thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            // Nombre del Equipo
            Text(
                text = nombreEquipoOverride ?: entrenamiento.equipoId,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Ubicación y Fecha
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = TextGray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = entrenamiento.sedeId,
                        color = TextGray,
                        fontSize = 13.sp
                    )
                }

                Text(
                    text = entrenamiento.fecha,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}