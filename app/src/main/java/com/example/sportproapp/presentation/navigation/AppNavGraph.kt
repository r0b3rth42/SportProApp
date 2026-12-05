package com.example.sportproapp.presentation.navigation

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.sportproapp.data.model.toUserRole
import com.example.sportproapp.data.model.AppPermission
import com.example.sportproapp.data.model.hasPermission
import com.example.sportproapp.data.session.UserSessionManager
import com.example.sportproapp.presentation.components.LocalUserRole
import com.example.sportproapp.presentation.components.LocalUserSession
import com.example.sportproapp.presentation.components.SplashScreen
import com.example.sportproapp.presentation.auth.AdminProfileCompletionScreen
import com.example.sportproapp.presentation.auth.CoachProfileCompletionScreen
import com.example.sportproapp.presentation.auth.LinkParentCodeScreen
import com.example.sportproapp.presentation.auth.LoginScreen
import com.example.sportproapp.presentation.auth.ParentProfileCompletionScreen
import com.example.sportproapp.presentation.auth.PlayerProfileCompletionScreen
import com.example.sportproapp.presentation.auth.RegisterScreen
import com.example.sportproapp.presentation.auth.RoleSelectionScreen
import com.example.sportproapp.presentation.campeonatos.CampeonatoDetalleScreen
import com.example.sportproapp.presentation.campeonatos.FormarEquipoCampeonatoScreen
import com.example.sportproapp.presentation.campeonatos.PublicarCampeonatoScreen
import com.example.sportproapp.presentation.campeonatos.SorteoCampeonatoScreen
import com.example.sportproapp.presentation.community.AprobacionDtScreen
import com.example.sportproapp.presentation.community.SolicitudEntrenadorScreen
import com.example.sportproapp.presentation.cuenta.MiCuentaScreen
import com.example.sportproapp.presentation.community.DetallePostScreen
import com.example.sportproapp.presentation.community.MuroComunidadScreen
import com.example.sportproapp.presentation.desafio.EnviarDesafioScreen
import com.example.sportproapp.presentation.entrenamiento.AsistenciaScreen
import com.example.sportproapp.presentation.entrenamiento.CrearEntrenamientoScreen
import com.example.sportproapp.presentation.entrenamiento.DetalleEntrenamientoScreen
import com.example.sportproapp.presentation.entrenamiento.EntrenamientosPorEquipoScreen
import com.example.sportproapp.presentation.entrenamiento.EntrenamientosScreen
import com.example.sportproapp.presentation.entrenamiento.EquiposEntrenamientoScreen
import com.example.sportproapp.presentation.home.AdminHomeScreen
import com.example.sportproapp.presentation.home.CoachHomeScreen
import com.example.sportproapp.presentation.home.ParentHomeScreen
import com.example.sportproapp.presentation.home.PlayerHomeScreen
import com.example.sportproapp.presentation.jugador.PlayerProfileScreen
import com.example.sportproapp.presentation.jugador.TeamDetailScreen
import com.example.sportproapp.presentation.partidos.CrearPartidoScreen
import com.example.sportproapp.presentation.mensualidades.ComprobantePagoScreen
import com.example.sportproapp.presentation.mensualidades.MensualidadesAdminScreen
import com.example.sportproapp.presentation.mensualidades.MensualidadesScreen
import com.example.sportproapp.presentation.mensualidades.NuevaMensualidadScreen
import com.example.sportproapp.presentation.mensualidades.PagarMensualidadScreen
import com.example.sportproapp.presentation.notificaciones.NotificacionesScreen
import com.example.sportproapp.presentation.partidos.AsistenciaJugadorScreen
import com.example.sportproapp.presentation.partidos.AsistenciaPartidoScreen
import com.example.sportproapp.presentation.partidos.ConsolaEnVivoScreen
import com.example.sportproapp.presentation.partidos.ConvocatoriaPartidoScreen
import com.example.sportproapp.presentation.partidos.CorreccionEventosScreen
import com.example.sportproapp.presentation.partidos.LineaDeTiempoScreen
import com.example.sportproapp.presentation.partidos.MatchesScreen
import com.example.sportproapp.presentation.partidos.ResumenPartidoIaScreen
import com.example.sportproapp.presentation.teams.CreateTeamScreen
import com.example.sportproapp.presentation.teams.TeamsListScreen

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun AppNavGraph(
    startDestination: String = "splash",
    initialRole: String? = "JUG"
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val bottomBarRoutes = listOf("home", "teams", "entrenamiento", "matches", "resumen-ia", "community")

    val activeSession by UserSessionManager.userSession.collectAsState()
    val activeRole = activeSession?.role?.toUserRole()

    LaunchedEffect(currentRoute, activeSession?.role, activeSession?.coachApproved) {
        val isCoachPending = activeSession?.role == "DT" && activeSession?.coachApproved != true
        val routeRequiresApproval = currentRoute != null &&
            !currentRoute.startsWith("home") &&
            currentRoute !in setOf("login", "register-coach-profile")
        if (isCoachPending && routeRequiresApproval) {
            val userName = java.net.URLEncoder.encode(activeSession?.name.orEmpty(), "UTF-8")
            navController.navigate("home/$userName/DT") {
                popUpTo(navController.graph.startDestinationId) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    CompositionLocalProvider(
        LocalUserSession provides activeSession,
        LocalUserRole provides activeRole
    ) {
        Scaffold(
        bottomBar = {
            val showBottomBar = bottomBarRoutes.any { route ->
                currentRoute?.startsWith(route) == true
            } || listOf("consola-envivo", "marcador-tiempo-real", "correccion-eventos")
                .any { route -> currentRoute?.startsWith(route) == true }

            if (showBottomBar) {
                AppBottomNavigationBar(
                    navController = navController,
                    currentRoute = currentRoute
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("splash") { SplashScreen(navController) }
            // --- Pantalla Principal adaptada dinámicamente por ROL ---
            composable("home/{userName}/{userRole}") { backStackEntry ->
                val userName = backStackEntry.arguments?.getString("userName") ?: "Usuario"
                val role = backStackEntry.arguments?.getString("userRole") ?: initialRole

                when (role) {
                    "ADM" -> AdminHomeScreen(navController, userName = userName)
                    "JUG" -> PlayerHomeScreen(navController, userName = userName, userRole = role)
                    "DT" -> CoachHomeScreen(navController, userName)
                    "PAD" -> ParentHomeScreen(navController, userName = userName) // Reemplazar con TutorHomeScreen
                    else -> PlayerHomeScreen(navController, userName = userName, userRole = role)
                }
            }

            composable("register") { RegisterScreen(navController) }
            composable("login") { LoginScreen(navController) }
            composable("teams") {
                TeamsListScreen(
                    navController = navController,
                    onTeamClick = { team ->
                        // Aquí manejamos la navegación centralizada recibiendo el objeto team
                        val encodedName = java.net.URLEncoder.encode(team.name, "UTF-8")
                        val encodedCategory = java.net.URLEncoder.encode(team.category, "UTF-8")
                        navController.navigate("team-detail/${team.id}/$encodedName/$encodedCategory")
                    }
                )
            }
            composable("teams-create") { CreateTeamScreen(navController) }
            composable(
                route = "team-detail/{teamId}/{teamName}/{category}"
            ) { backStackEntry ->
                val teamId = backStackEntry.arguments?.getString("teamId") ?: ""
                val rawName = backStackEntry.arguments?.getString("teamName") ?: "Equipo"
                val rawCategory = backStackEntry.arguments?.getString("category") ?: "Sin categoría"

                val teamName = java.net.URLDecoder.decode(rawName, "UTF-8")
                val category = java.net.URLDecoder.decode(rawCategory, "UTF-8")

                TeamDetailScreen(
                    navController = navController,
                    teamId = teamId,
                    teamName = teamName,
                    category = category
                )
            }

            composable("player-profile/{playerId}") { backStackEntry ->
                val playerId = backStackEntry.arguments?.getString("playerId") ?: "1"
                PlayerProfileScreen(navController, playerId = playerId)
            }

            /*
            composable("entrenamiento") {
                EntrenamientosScreen(
                    navController = navController,
                    onAddClick = { navController.navigate("entrenamiento-create") }
                )
            }

            composable("entrenamiento-create") {
                CrearEntrenamientoScreen(
                    navController = navController,
                    onCrearClick = { navController.popBackStack() }
                )
            }
             */

            composable("entrenamiento") {
                EquiposEntrenamientoScreen(
                    navController = navController
                )
            }

            composable(
                route = "entrenamientos_equipo/{equipoId}/{equipoNombre}",
                arguments = listOf(
                    navArgument("equipoId") { type = NavType.StringType },
                    navArgument("equipoNombre") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val equipoId = backStackEntry.arguments?.getString("equipoId") ?: ""
                val equipoNombre = backStackEntry.arguments?.getString("equipoNombre") ?: "Equipo"

                EntrenamientosPorEquipoScreen(
                    navController = navController,
                    equipoId = equipoId,
                    equipoNombre = equipoNombre
                )
            }

            // 3. PANTALLA CREACIÓN: Formulario de nuevo entrenamiento recibiendo el equipo
            composable(
                route = "entrenamiento-create/{equipoId}",
                arguments = listOf(
                    navArgument("equipoId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val equipoId = backStackEntry.arguments?.getString("equipoId") ?: ""

                // Tu pantalla de creación de entrenamiento (CrearEntrenamientoScreen)
                CrearEntrenamientoScreen(
                    navController = navController,
                    equipoId = equipoId
                )
            }

            composable(
                route = "detalle_entrenamiento/{entrenamientoId}/{equipoId}",
                arguments = listOf(
                    navArgument("entrenamientoId") { type = NavType.StringType },
                    navArgument("equipoId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val entrenamientoId = backStackEntry.arguments?.getString("entrenamientoId") ?: ""
                val equipoId = backStackEntry.arguments?.getString("equipoId") ?: ""

                DetalleEntrenamientoScreen(
                    navController = navController,
                    entrenamientoId = entrenamientoId,
                    equipoId = equipoId
                )
            }

            composable(
                route = "asistencia_entrenamiento/{entrenamientoId}/{equipoId}",
                arguments = listOf(
                    navArgument("entrenamientoId") { type = NavType.StringType },
                    navArgument("equipoId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val entrenamientoId = backStackEntry.arguments?.getString("entrenamientoId") ?: ""
                val equipoId = backStackEntry.arguments?.getString("equipoId") ?: ""

                AsistenciaScreen(
                    navController = navController,
                    entrenamientoId = entrenamientoId,
                    equipoId = equipoId
                )
            }

            composable("selected_role") { RoleSelectionScreen(navController) }
            composable("register-player-profile") { PlayerProfileCompletionScreen(navController) }
            composable("register-coach-profile") { CoachProfileCompletionScreen(navController) }
            composable("register-parent-profile") { ParentProfileCompletionScreen(navController) }
            composable("link_parent_code") { LinkParentCodeScreen(navController = navController) }
            composable("register-admin-profile") { AdminProfileCompletionScreen(navController = navController) }

            // --- PARTIDOS Y DESAFÍOS ---
            composable("matches") { MatchesScreen(navController = navController) }
            composable(
                route = "resumen-ia/{partidoId}",
                arguments = listOf(navArgument("partidoId") { type = NavType.LongType })
            ) { backStackEntry ->
                val partidoId = backStackEntry.arguments?.getLong("partidoId") ?: 0L
                ResumenPartidoIaScreen(navController = navController, partidoId = partidoId)
            }
            composable("crear-partido") {
                if (activeSession.hasPermission(AppPermission.CREAR_PARTIDO)) {
                    CrearPartidoScreen(navController = navController)
                } else {
                    MatchesScreen(navController = navController)
                }
            }
            composable("matches-create-challenge") {
                if (activeSession.hasPermission(AppPermission.ENVIAR_DESAFIO)) {
                    EnviarDesafioScreen(navController = navController)
                } else {
                    MatchesScreen(navController = navController)
                }
            }
            composable(
                route = "convocatoria-partido/{partidoId}/{equipoId}",
                arguments = listOf(
                    navArgument("partidoId") { type = NavType.LongType },
                    navArgument("equipoId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val partidoId = backStackEntry.arguments?.getLong("partidoId") ?: 0L
                val equipoId = backStackEntry.arguments?.getString("equipoId") ?: ""

                ConvocatoriaPartidoScreen(
                    navController = navController,
                    partidoId = partidoId,
                    equipoId = equipoId
                )
            }

            composable(
                route = "asistencia-partido/{partidoId}/{equipoId}",
                arguments = listOf(
                    navArgument("partidoId") { type = NavType.LongType },
                    navArgument("equipoId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val partidoId = backStackEntry.arguments?.getLong("partidoId") ?: 0L
                val equipoId = backStackEntry.arguments?.getString("equipoId") ?: ""

                AsistenciaPartidoScreen(
                    navController = navController,
                    partidoId = partidoId,
                    equipoId = equipoId
                )
            }

            composable(
                route = "asistencia-jugador/{partidoId}/{equipoId}",
                arguments = listOf(
                    navArgument("partidoId") { type = NavType.LongType },
                    navArgument("equipoId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val partidoId = backStackEntry.arguments?.getLong("partidoId") ?: 0L
                val equipoId = backStackEntry.arguments?.getString("equipoId") ?: ""

                AsistenciaJugadorScreen(
                    navController = navController,
                    partidoId = partidoId,
                    equipoId = equipoId
                )
            }

            composable(
                route = "consola-envivo/{partidoId}",
                arguments = listOf(
                    navArgument("partidoId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val partidoId = backStackEntry.arguments?.getLong("partidoId") ?: 0L

                ConsolaEnVivoScreen(
                    navController = navController,
                    partidoId = partidoId
                )
            }

            composable(
                route = "marcador-tiempo-real/{partidoId}",
                arguments = listOf(
                    navArgument("partidoId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val partidoId = backStackEntry.arguments?.getLong("partidoId") ?: 0L

                LineaDeTiempoScreen(
                    navController = navController,
                    partidoId = partidoId
                )
            }

            composable(
                route = "correccion-eventos/{partidoId}",
                arguments = listOf(
                    navArgument("partidoId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val partidoId = backStackEntry.arguments?.getLong("partidoId") ?: 0L

                CorreccionEventosScreen(
                    navController = navController,
                    partidoId = partidoId
                )
            }

            // --- CAMPEONATOS ---
            composable("campeonato-publicar") { PublicarCampeonatoScreen(navController = navController) }

            composable(
                route = "campeonato/{campeonatoId}",
                arguments = listOf(
                    navArgument("campeonatoId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val campeonatoId = backStackEntry.arguments?.getLong("campeonatoId") ?: 0L
                CampeonatoDetalleScreen(
                    navController = navController,
                    campeonatoId = campeonatoId
                )
            }

            composable(
                route = "campeonato-sorteo/{campeonatoId}",
                arguments = listOf(
                    navArgument("campeonatoId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val campeonatoId = backStackEntry.arguments?.getLong("campeonatoId") ?: 0L
                SorteoCampeonatoScreen(
                    navController = navController,
                    campeonatoId = campeonatoId
                )
            }

            composable(
                route = "campeonato-equipo/{campeonatoId}",
                arguments = listOf(
                    navArgument("campeonatoId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val campeonatoId = backStackEntry.arguments?.getLong("campeonatoId") ?: 0L
                FormarEquipoCampeonatoScreen(
                    navController = navController,
                    campeonatoId = campeonatoId
                )
            }

            // --- MENSUALIDADES (pago simulado) ---
            composable("payments") { MensualidadesScreen(navController = navController) }
            composable("admin_payments") { MensualidadesAdminScreen(navController = navController) }
            composable("mensualidad-create") { NuevaMensualidadScreen(navController = navController) }

            composable(
                route = "pagar-mensualidad/{mensualidadId}",
                arguments = listOf(
                    navArgument("mensualidadId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val mensualidadId = backStackEntry.arguments?.getString("mensualidadId") ?: ""
                PagarMensualidadScreen(
                    navController = navController,
                    mensualidadId = mensualidadId
                )
            }

            composable(
                route = "comprobante-pago/{mensualidadId}",
                arguments = listOf(
                    navArgument("mensualidadId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val mensualidadId = backStackEntry.arguments?.getString("mensualidadId") ?: ""
                ComprobantePagoScreen(
                    navController = navController,
                    mensualidadId = mensualidadId
                )
            }

            // --- NOTIFICACIONES ---
            composable("notificaciones") { NotificacionesScreen(navController = navController) }
            composable(
                route = "solicitud-entrenador/{solicitudId}",
                arguments = listOf(navArgument("solicitudId") { type = NavType.StringType })
            ) { backStackEntry ->
                SolicitudEntrenadorScreen(
                    navController = navController,
                    solicitudId = backStackEntry.arguments?.getString("solicitudId").orEmpty()
                )
            }

            // --- MI CUENTA Y CERRAR SESIÓN ---
            composable("mi-cuenta") { MiCuentaScreen(navController = navController) }

            // --- COMUNIDAD Y MURO DE PUBLICACIONES ---
            composable("community") {
                MuroComunidadScreen(navController = navController)
            }

            composable(
                route = "aprobacion-dt/{publicacionId}",
                arguments = listOf(
                    navArgument("publicacionId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val publicacionId = backStackEntry.arguments?.getString("publicacionId") ?: ""
                AprobacionDtScreen(
                    navController = navController,
                    publicacionId = publicacionId
                )
            }

            composable(
                route = "detalle-post/{publicacionId}",
                arguments = listOf(
                    navArgument("publicacionId") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val publicacionId = backStackEntry.arguments?.getString("publicacionId") ?: ""
                DetallePostScreen(
                    navController = navController,
                    publicacionId = publicacionId
                )
            }
        }
    }
}
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = title, color = androidx.compose.ui.graphics.Color.White)
    }
}