package com.example.sportproapp.presentation.campeonatos

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.sportproapp.data.model.CATEGORIAS_CAMPEONATO
import com.example.sportproapp.data.model.CUPOS_CAMPEONATO
import com.example.sportproapp.data.model.Sede
import com.example.sportproapp.presentation.auth.*
import com.example.sportproapp.presentation.mensualidades.BannerAviso
import com.example.sportproapp.presentation.mensualidades.MensualidadHeader
import java.util.Calendar
import java.util.Locale

// 10.03 Publicar campeonato (opción del botón + de Partidos, solo administrador)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicarCampeonatoScreen(
    navController: NavController,
    viewModel: PublicarCampeonatoViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val sedes by viewModel.sedes.collectAsState()

    var nombre by remember { mutableStateOf("") }
    var categoria by remember { mutableStateOf(CATEGORIAS_CAMPEONATO[1]) }
    var cupos by remember { mutableIntStateOf(8) }
    var monto by remember { mutableStateOf("") }
    var premio by remember { mutableStateOf("") }
    var bases by remember { mutableStateOf("") }
    var sede by remember { mutableStateOf<Sede?>(null) }
    var sedeExpandida by remember { mutableStateOf(false) }

    // Cierre de inscripción: fecha (año, mes, día) y hora. Por defecto cierra a las 23:59.
    var fechaCierre by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var horaCierre by remember { mutableStateOf(23 to 59) }

    val cierreMs = fechaCierre?.let { (anio, mes, dia) ->
        Calendar.getInstance().apply {
            set(anio, mes, dia, horaCierre.first, horaCierre.second, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val hoy = remember { Calendar.getInstance() }
    val datePickerDialog = remember(fechaCierre) {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth -> fechaCierre = Triple(year, month, dayOfMonth) },
            fechaCierre?.first ?: hoy.get(Calendar.YEAR),
            fechaCierre?.second ?: hoy.get(Calendar.MONTH),
            fechaCierre?.third ?: hoy.get(Calendar.DAY_OF_MONTH)
        ).apply { datePicker.minDate = hoy.timeInMillis }
    }
    val timePickerDialog = remember(horaCierre) {
        TimePickerDialog(
            context,
            { _, hourOfDay, minute -> horaCierre = hourOfDay to minute },
            horaCierre.first,
            horaCierre.second,
            true
        )
    }

    LaunchedEffect(sedes) {
        if (sede == null) sede = sedes.firstOrNull()
    }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is PublicarCampeonatoUiState.Success -> {
                Toast.makeText(context, "Campeonato publicado", Toast.LENGTH_SHORT).show()
                viewModel.resetState()
                navController.navigate("campeonato/${state.campeonatoId}") {
                    popUpTo("campeonato-publicar") { inclusive = true }
                }
            }
            is PublicarCampeonatoUiState.Error -> {
                Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
                viewModel.resetState()
            }
            else -> Unit
        }
    }

    val publicando = uiState is PublicarCampeonatoUiState.Loading

    Scaffold(containerColor = DarkBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            MensualidadHeader(
                titulo = "Publicar campeonato",
                subtitulo = "Se inscriben clubes, no equipos",
                onBack = { navController.popBackStack() }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Spacer(modifier = Modifier.height(2.dp))

                CampoTexto(
                    etiqueta = "Nombre",
                    valor = nombre,
                    onChange = { nombre = it },
                    placeholder = "Ej: Copa Tigres Sub-15"
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EtiquetaSeccion("Categoría")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CATEGORIAS_CAMPEONATO.forEach { opcion ->
                            ChipCampeonato(texto = opcion, seleccionado = categoria == opcion) { categoria = opcion }
                        }
                    }
                    Text(
                        text = "Pueden jugar categorías menores (un Sub-13 puede jugar Sub-15), no mayores.",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EtiquetaSeccion("Número de clubes")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CUPOS_CAMPEONATO.forEach { opcion ->
                            ChipCampeonato(texto = opcion.toString(), seleccionado = cupos == opcion) { cupos = opcion }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EtiquetaSeccion("Cierre de inscripción")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CampoSelector(
                            valor = fechaCierre?.let { (anio, mes, dia) ->
                                String.format(Locale.US, "%02d / %02d / %04d", dia, mes + 1, anio)
                            } ?: "",
                            placeholder = "Fecha",
                            icono = Icons.Default.CalendarToday,
                            modifier = Modifier.weight(1.4f),
                            onClick = { datePickerDialog.show() }
                        )
                        CampoSelector(
                            valor = String.format(Locale.US, "%02d:%02d", horaCierre.first, horaCierre.second),
                            placeholder = "Hora",
                            icono = Icons.Outlined.Schedule,
                            modifier = Modifier.weight(1f),
                            onClick = { timePickerDialog.show() }
                        )
                    }
                    Text(
                        text = "Al cierre se habilita el sorteo. Los clubes deben tener su equipo confirmado.",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CampoTexto(
                        etiqueta = "Inscripción por club",
                        valor = monto,
                        onChange = { monto = it },
                        placeholder = "0.00",
                        prefijo = "S/",
                        numerico = true,
                        modifier = Modifier.weight(1f)
                    )
                    CampoTexto(
                        etiqueta = "Premio",
                        valor = premio,
                        onChange = { premio = it },
                        placeholder = "0.00",
                        prefijo = "S/",
                        numerico = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EtiquetaSeccion("Sede")
                    ExposedDropdownMenuBox(
                        expanded = sedeExpandida,
                        onExpandedChange = { sedeExpandida = it }
                    ) {
                        OutlinedTextField(
                            value = sede?.nombre ?: "",
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            placeholder = { Text("Selecciona la sede", color = TextMuted, fontSize = 14.sp) },
                            leadingIcon = { Icon(Icons.Outlined.Place, contentDescription = null, tint = TextMuted) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sedeExpandida) },
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            colors = coloresCampo()
                        )
                        ExposedDropdownMenu(
                            expanded = sedeExpandida,
                            onDismissRequest = { sedeExpandida = false },
                            modifier = Modifier.background(DarkCardBackground)
                        ) {
                            if (sedes.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Tu club no tiene sedes registradas", color = TextMuted) },
                                    onClick = { sedeExpandida = false }
                                )
                            }
                            sedes.forEach { opcion ->
                                DropdownMenuItem(
                                    text = { Text(opcion.nombre, color = Color.White) },
                                    onClick = {
                                        sede = opcion
                                        sedeExpandida = false
                                    }
                                )
                            }
                        }
                    }
                }

                CampoTexto(
                    etiqueta = "Bases (opcional)",
                    valor = bases,
                    onChange = { bases = it },
                    placeholder = "Reglas o indicaciones para los clubes",
                    unaLinea = false
                )

                BannerAviso(
                    icon = Icons.Outlined.Campaign,
                    texto = "Se avisará a los administradores de los demás clubes para que se inscriban.",
                    color = PrimaryLime
                )

                BotonCampeonato(
                    texto = "Publicar campeonato",
                    icono = Icons.Default.Check,
                    cargando = publicando,
                    onClick = {
                        viewModel.publicar(
                            nombre = nombre,
                            categoria = categoria,
                            cupos = cupos,
                            cierreMs = cierreMs,
                            montoTexto = monto,
                            premioTexto = premio,
                            sede = sede,
                            bases = bases
                        )
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun coloresCampo() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = InputBackgroundColor,
    unfocusedContainerColor = InputBackgroundColor,
    focusedBorderColor = PrimaryLime,
    unfocusedBorderColor = CardBorderColor,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    cursorColor = PrimaryLime
)

@Composable
private fun CampoTexto(
    etiqueta: String,
    valor: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    prefijo: String? = null,
    numerico: Boolean = false,
    unaLinea: Boolean = true
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EtiquetaSeccion(etiqueta)
        OutlinedTextField(
            value = valor,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder, color = TextMuted, fontSize = 14.sp) },
            leadingIcon = if (prefijo != null) {
                { Text(prefijo, color = TextMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = if (numerico) KeyboardType.Decimal else KeyboardType.Text),
            shape = RoundedCornerShape(12.dp),
            singleLine = unaLinea,
            minLines = if (unaLinea) 1 else 2,
            colors = coloresCampo()
        )
    }
}

@Composable
private fun CampoSelector(
    valor: String,
    placeholder: String,
    icono: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(56.dp)
            .background(InputBackgroundColor, RoundedCornerShape(12.dp))
            .border(1.dp, CardBorderColor, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icono, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valor.ifEmpty { placeholder },
                color = if (valor.isNotEmpty()) Color.White else TextMuted,
                fontSize = 14.sp
            )
        }
    }
}
