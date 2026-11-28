package com.example.sportproapp.presentation.partidos

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.TipoEvento
import com.example.sportproapp.presentation.auth.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorreccionEventosScreen(
    navController: NavController,
    partidoId: Long,
    viewModel: CorreccionEventosViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val operationMessage by viewModel.operationMessage.collectAsState()

    var eventoParaEditar by remember { mutableStateOf<EventoPartidoUI?>(null) }
    var eventoParaEliminar by remember { mutableStateOf<EventoPartidoUI?>(null) }

    LaunchedEffect(partidoId) {
        viewModel.cargarDatos(partidoId)
    }
    LaunchedEffect(operationMessage) {
        operationMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.consumirMensaje()
        }
    }

    Scaffold(
        containerColor = DarkBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Corrección de eventos",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        if (uiState is CorreccionEventosUiState.Success) {
                            val state = uiState as CorreccionEventosUiState.Success
                            val partido = state.partido
                            Text(
                                text = buildString {
                                    append("${partido.equipoLocalNombre} vs ${partido.equipoVisitanteNombre}")
                                    partido.equipoLocalCategoria.takeIf { it.isNotBlank() }?.let {
                                        append(" • $it")
                                    }
                                },
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                navigationIcon = {
                    Box(
                        modifier = Modifier
                            .padding(start = 12.dp, end = 8.dp)
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DarkCardBackground)
                            .border(1.dp, CardBorderColor, RoundedCornerShape(10.dp))
                            .clickable { navController.popBackStack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = PrimaryLime,
                            modifier = Modifier.size(20.dp)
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
                .padding(horizontal = 20.dp)
        ) {
            when (val state = uiState) {
                is CorreccionEventosUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PrimaryLime)
                    }
                }

                is CorreccionEventosUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = state.message, color = MaterialTheme.colorScheme.error)
                    }
                }

                is CorreccionEventosUiState.Success -> {
                    val eventos = state.eventos
                    val auditoria = state.auditoria

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // --- 1. BANNER INFORMATIVO ---
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1C24)),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color(0xFF00B0FF).copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = PrimaryLime,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Text(
                                        text = "Modifica o elimina registros del partido en tiempo real. Todos los cambios quedan grabados en la bitácora.",
                                        color = TextLight,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }

                        // --- 2. TÍTULO DE EVENTOS REGISTRADOS ---
                        item {
                            Text(
                                text = "EVENTOS REGISTRADOS (${eventos.size})",
                                color = TextMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // --- 3. LISTA DE EVENTOS ---
                        if (eventos.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("No se han registrado eventos aún.", color = TextMuted, fontSize = 13.sp)
                                }
                            }
                        } else {
                            items(eventos) { evt ->
                                ItemEventoCorreccion(
                                    evento = evt,
                                    onEdit = { eventoParaEditar = evt },
                                    onDelete = { eventoParaEliminar = evt }
                                )
                            }
                        }

                        // --- 4. HISTORIAL DE AUDITORÍA ---
                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "HISTORIAL DE AUDITORÍA",
                                color = PrimaryLime,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Card(
                                colors = CardDefaults.cardColors(containerColor = DarkCardBackground),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CardBorderColor),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (auditoria.isEmpty()) {
                                        Text("Sin registros de cambios aún.", color = TextMuted, fontSize = 12.sp)
                                    } else {
                                        auditoria.forEach { item ->
                                            Text(
                                                text = "• ${item.hora} - ${item.descripcion}",
                                                color = TextLight,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(30.dp)) }
                    }
                }
            }
        }

        // --- DIÁLOGO DE EDICIÓN DE EVENTO ---
        eventoParaEditar?.let { evt ->
            var minText by remember { mutableStateOf(evt.minuto.toString()) }
            var detalleText by remember { mutableStateOf(evt.detalle ?: "") }

            AlertDialog(
                onDismissRequest = { eventoParaEditar = null },
                containerColor = DarkCardBackground,
                title = {
                    Text("Editar Evento (${evt.tipoEvento.name})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = minText,
                            onValueChange = { minText = it },
                            label = { Text("Minuto", color = TextMuted) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = PrimaryLime,
                                unfocusedBorderColor = CardBorderColor
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = detalleText,
                            onValueChange = { detalleText = it },
                            label = { Text("Detalle / Observación", color = TextMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = PrimaryLime,
                                unfocusedBorderColor = CardBorderColor
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val minVal = minText.toIntOrNull()
                            if (minVal == null || minVal < 0) {
                                Toast.makeText(context, "Ingresa un minuto válido.", Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel.editarEvento(evt, minVal, detalleText)
                                eventoParaEditar = null
                            }
                        },
                        enabled = !isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryLime, contentColor = DarkBackground)
                    ) {
                        Text("Guardar", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { eventoParaEditar = null }) {
                        Text("Cancelar", color = TextMuted)
                    }
                }
            )
        }

        // --- DIÁLOGO DE CONFIRMACIÓN DE ELIMINACIÓN ---
        eventoParaEliminar?.let { evt ->
            AlertDialog(
                onDismissRequest = { eventoParaEliminar = null },
                containerColor = DarkCardBackground,
                title = {
                    Text("¿Eliminar Evento?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                },
                text = {
                    Text(
                        text = "¿Estás seguro de eliminar el evento de Min ${evt.minuto}' (${evt.tipoEvento.name})? Se revertirán los marcadores si correspondía a un gol.",
                        color = TextLight,
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.eliminarEvento(evt)
                            eventoParaEliminar = null
                        },
                        enabled = !isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3B30), contentColor = Color.White)
                    ) {
                        Text("Eliminar", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { eventoParaEliminar = null }) {
                        Text("Cancelar", color = TextMuted)
                    }
                }
            )
        }
    }
}

@Composable
fun ItemEventoCorreccion(
    evento: EventoPartidoUI,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val tituloEvento = when (evento.tipoEvento) {
        TipoEvento.GOL -> evento.jugadorNombre ?: "Gol de ${evento.equipoNombre}"
        TipoEvento.CAMBIO -> "${evento.jugadorNombre ?: "Entra"} > ${evento.jugadorSaleNombre ?: "Sale"}"
        else -> evento.jugadorNombre ?: "${evento.tipoEvento.name} (${evento.equipoNombre})"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = DarkCardBackground),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CardBorderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Badge Minuto en verde neón (ej. 24')
                    Text(
                        text = "${evento.minuto}'",
                        color = PrimaryLime,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // Ícono del tipo de evento
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(InputBackgroundColor),
                        contentAlignment = Alignment.Center
                    ) {
                        when (evento.tipoEvento) {
                            TipoEvento.GOL -> Icon(Icons.Default.AddCircle, contentDescription = null, tint = PrimaryLime, modifier = Modifier.size(18.dp))
                            TipoEvento.CAMBIO -> Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = PrimaryLime, modifier = Modifier.size(18.dp))
                            TipoEvento.TARJETA_ROJA -> Box(modifier = Modifier.size(width = 12.dp, height = 16.dp).background(Color(0xFFFF3B30), RoundedCornerShape(2.dp)))
                            TipoEvento.TARJETA_AMARILLA -> Box(modifier = Modifier.size(width = 12.dp, height = 16.dp).background(Color(0xFFFFCC00), RoundedCornerShape(2.dp)))
                            else -> Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
                        }
                    }

                    // Título / Nombre
                    Text(
                        text = tituloEvento,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Botones de Acción (Editar y Eliminar)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar", tint = TextMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = Color(0xFFFF5555), modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (!evento.detalle.isNullOrBlank()) {
                Text(
                    text = evento.detalle,
                    color = TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 40.dp)
                )
            }
        }
    }
}
