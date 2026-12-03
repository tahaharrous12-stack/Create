package com.create.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.create.core.chat.ChatRepository
import com.create.core.model.ChatMode
import com.create.feature.chat.ChatScreen
import com.create.feature.settings.EnginesPlaceholderScreen
import com.create.feature.settings.HealthScreen
import com.create.feature.settings.ModelsScreen
import com.create.feature.settings.PersonalizationScreen
import com.create.feature.settings.ProvidersScreen
import com.create.feature.settings.SettingsHomeScreen
import com.create.feature.settings.UsageScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.create.core.common.result.getOrNull

@HiltViewModel
class CreateChatViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
) : ViewModel() {

    private val created = MutableStateFlow<String?>(null)

    fun createAndReturn(onCreated: (String) -> Unit) {
        if (created.value != null) return
        viewModelScope.launch {
            val chat = chatRepository.create(ChatMode.CHAT, title = "Nuevo chat").getOrNull()
            if (chat != null) {
                created.value = chat.id
                onCreated(chat.id)
            }
        }
    }
}

@Composable
fun CreateNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Routes.CREATE_CHAT, modifier = modifier) {
        composable(Routes.CREATE_CHAT) {
            val viewModel: CreateChatViewModel = hiltViewModel()
            LaunchedEffect(Unit) {
                viewModel.createAndReturn { chatId ->
                    navController.navigate(Routes.chat(chatId)) {
                        popUpTo(Routes.CREATE_CHAT) { inclusive = true }
                    }
                }
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = stringResource(R.string.placeholder_creating), style = MaterialTheme.typography.bodyLarge)
            }
        }

        composable("chat/{chatId}") { entry ->
            ChatScreen(
                onNavigate = { route -> navController.navigate(route) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onNewChat = { chatId -> navController.navigate(Routes.chat(chatId)) },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsHomeScreen(
                onNavigate = { route -> navController.navigate(route) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.SETTINGS_PROVIDERS) {
            ProvidersScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS_MODELS) {
            com.create.feature.settings.ModelsScreen(
                onBack = { navController.popBackStack() },
                onCompare = { navController.navigate("compare") },
            )
        }
        composable("compare") {
            com.create.feature.chat.CompareScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS_PERSONALIZATION) {
            PersonalizationScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS_ENGINES) {
            com.create.feature.settings.ToolchainsScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS_USAGE) {
            UsageScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS_HEALTH) {
            HealthScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.PROJECTS) {
            com.create.feature.projects.ProjectsScreen(
                onOpenProject = { projectId -> navController.navigate("project/$projectId") },
                onBack = { navController.popBackStack() },
            )
        }
        composable("project/{projectId}") {
            com.create.feature.projects.WorkspaceScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.APPS) {
            com.create.feature.apps.AppsScreen(
                onContinueWithAi = { app ->
                    navController.navigate("chat/continuar-${app.projectId}") {
                        popUpTo(Routes.CREATE_CHAT) { inclusive = false }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.CODE) {
            com.create.feature.code.CodeHomeScreen(
                onOpenChat = { chatId -> navController.navigate(Routes.chat(chatId)) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.AUTO_CODE) {
            com.create.feature.code.AutoCodeScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.AUTO_IMAGE) {
            com.create.feature.autoimage.AutoImageScreen(
                projectId = null,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.AUTO_VIDEO) {
            com.create.feature.autovideo.AutoVideoScreen(
                projectId = null,
                onBack = { navController.popBackStack() },
            )
        }
    }
}

@Composable
private fun PlaceholderScreen(title: String, subtitle: String) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text = "$title — $subtitle", style = MaterialTheme.typography.bodyLarge)
    }
}
