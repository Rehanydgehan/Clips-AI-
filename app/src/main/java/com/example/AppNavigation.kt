package com.example

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.home.HomeScreen
import com.example.ui.project.ProjectScreen
import com.example.ui.editor.ClipEditorScreen
import com.example.ui.export.ExportScreen

@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    NavHost(
        navController = navController,
        startDestination = "home",
        modifier = modifier
    ) {
        composable("home") {
            HomeScreen(
                onNavigateToProject = { projectId ->
                    navController.navigate("project/$projectId")
                }
            )
        }
        
        composable("project/{projectId}") { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
            ProjectScreen(
                projectId = projectId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToClipEditor = { clipId ->
                    navController.navigate("editor/$projectId/$clipId")
                }
            )
        }
        
        composable("editor/{projectId}/{clipId}") { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
            val clipId = backStackEntry.arguments?.getString("clipId") ?: return@composable
            ClipEditorScreen(
                projectId = projectId,
                clipId = clipId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToExport = { pId, cId ->
                    navController.navigate("export/$pId/$cId")
                }
            )
        }
        
        composable("export/{projectId}/{clipId}") { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
            val clipId = backStackEntry.arguments?.getString("clipId") ?: return@composable
            ExportScreen(
                projectId = projectId,
                clipId = clipId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateHome = {
                    navController.navigate("home") {
                        popUpTo("home") { inclusive = true }
                    }
                }
            )
        }
    }
}
