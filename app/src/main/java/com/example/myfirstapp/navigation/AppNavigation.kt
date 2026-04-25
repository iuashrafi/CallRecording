package com.example.myfirstapp.navigation

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.myfirstapp.ui.dashboard.SyncDashboardScreen
import com.example.myfirstapp.ui.diagnostics.DiagnosticsScreen
import com.example.myfirstapp.ui.permission.PermissionScreen
import com.example.myfirstapp.ui.recordings.RecordingsListScreen

private object Routes {
    const val PERMISSION = "permission"
    const val DASHBOARD = "dashboard"
    const val RECORDINGS = "recordings"
    const val DIAGNOSTICS = "diagnostics"
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val navController = rememberNavController()

    val startDestination = remember {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_MEDIA_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) Routes.DASHBOARD else Routes.PERMISSION
    }

    NavHost(navController = navController, startDestination = startDestination) {
        composable(Routes.PERMISSION) {
            PermissionScreen(
                onPermissionGranted = {
                    navController.navigate(Routes.DASHBOARD) {
                        popUpTo(Routes.PERMISSION) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.DASHBOARD) {
            SyncDashboardScreen(
                onNavigateToRecordings = { navController.navigate(Routes.RECORDINGS) },
                onNavigateToDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
            )
        }
        composable(Routes.RECORDINGS) {
            RecordingsListScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.DIAGNOSTICS) {
            DiagnosticsScreen(onBack = { navController.popBackStack() })
        }
    }
}
