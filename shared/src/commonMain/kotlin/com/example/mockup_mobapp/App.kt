
package com.example.mockup_mobapp

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Alignment

import com.example.mockup_mobapp.ui.screens.FindItemScreen
import com.example.mockup_mobapp.ui.screens.HomeScreen
import com.example.mockup_mobapp.ui.screens.ReportItemScreen
import com.example.mockup_mobapp.ui.screens.ItemDetailsScreen
import com.example.mockup_mobapp.data.model.FoundItem
import com.example.mockup_mobapp.ui.screens.MyAccountScreen
import com.example.mockup_mobapp.ui.screens.MyActivityScreen
import com.example.mockup_mobapp.ui.screens.ReportProblemScreen
import com.example.mockup_mobapp.data.local.AppDatabase
import com.example.mockup_mobapp.data.repository.SqlDelightFoundItemRepository
import com.example.mockup_mobapp.domain.repository.FoundItemRepository
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.collectLatest
import io.github.jan.supabase.auth.auth
import com.example.mockup_mobapp.ui.screens.AuthScreen
import androidx.compose.material3.CircularProgressIndicator
import com.example.mockup_mobapp.data.remote.AuthService
import com.example.mockup_mobapp.data.remote.SupabaseFoundItemRepository
import com.example.mockup_mobapp.data.remote.SupabaseClaimDisputeRepository
import com.example.mockup_mobapp.data.remote.SupabaseProfileRepository
import com.example.mockup_mobapp.data.model.UserProfile
import com.example.mockup_mobapp.data.model.UserRole
import com.example.mockup_mobapp.domain.repository.ClaimDisputeRepository

//staff
import com.example.mockup_mobapp.ui.screens.StaffClaimScreen
import com.example.mockup_mobapp.ui.screens.ClaimDisputeScreen
import com.example.mockup_mobapp.ui.theme.LostFoundTheme

//supabase
import com.example.mockup_mobapp.data.remote.supabase
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.launch

import kotlinx.coroutines.withTimeout

@Composable
fun App(database: AppDatabase) {
        var isAuthenticated by remember {
        mutableStateOf(false)
    }

    var isCheckingAuth by remember {
        mutableStateOf(true)
    }

    var profile by remember { mutableStateOf<UserProfile?>(null) }
    var profileState by remember { mutableStateOf(ProfileLoadState.Idle) }
    var profileRetryKey by remember { mutableStateOf(0) }
    val profileRepository = remember { SupabaseProfileRepository() }
    val appScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        supabase.auth.sessionStatus.collectLatest { status ->
            when (status) {
                is SessionStatus.Authenticated -> {
                    isAuthenticated = true
                    isCheckingAuth = false
                    profile = null
                    profileState = ProfileLoadState.Loading
                }

                is SessionStatus.NotAuthenticated -> {
                    isAuthenticated = false
                    isCheckingAuth = false
                    profile = null
                    profileState = ProfileLoadState.Idle
                }

                is SessionStatus.Initializing -> {
                    isCheckingAuth = true
                }

                is SessionStatus.RefreshFailure -> {
                    isAuthenticated = false
                    isCheckingAuth = false
                    profile = null
                    profileState = ProfileLoadState.Idle
                }
            }
        }
    }

    LaunchedEffect(isAuthenticated, profileRetryKey, profileRepository) {
        if (isAuthenticated) {
            profileState = ProfileLoadState.Loading
            try {
                profile = profileRepository.getCurrentProfile()
                profileState = if (profile == null) {
                    ProfileLoadState.Missing
                } else {
                    ProfileLoadState.Loaded
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                profile = null
                profileState = ProfileLoadState.Error
            }
        }
    }
    LaunchedEffect(Unit) {
        try {
            withTimeout(15_000) {
                supabase.from("items").select()
            }
            println("Supabase connectivity check succeeded.")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    val itemRepository = remember(database) {
        val localRepository = SqlDelightFoundItemRepository(database)

        SupabaseFoundItemRepository(localRepository)
    }
    val claimDisputeRepository = remember { SupabaseClaimDisputeRepository() }

    var currentScreen by remember {
        mutableStateOf(Screen.HOME)
    }

    var selectedItem by remember {
        mutableStateOf<FoundItem?>(null)
    }
    var itemsRefreshSignal by remember { mutableStateOf(0) }

    LostFoundTheme {
    when {
        isCheckingAuth -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        !isAuthenticated -> {
            AuthScreen()
        }

        profileState != ProfileLoadState.Loaded || profile == null -> {
            ProfileStatusScreen(
                state = profileState,
                onRetry = { profileRetryKey++ },
                onLogout = {
                    appScope.launch {
                        try {
                            AuthService().logout()
                        } catch (_: Exception) {
                            profileState = ProfileLoadState.Error
                        }
                    }
                }
            )
        }

        else -> {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
            ) {
            val isDesktop = maxWidth >= 600.dp

            if (isDesktop) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AppNavigation(
                        currentScreen = currentScreen,
                        onNavigate = { currentScreen = if (isScreenAuthorized(it, requireNotNull(profile).role)) it else Screen.HOME },
                        isDesktop = true,
                        role = requireNotNull(profile).role
                    )

                    ScreenContent(
                        currentScreen = currentScreen,
                        onNavigate = { currentScreen = it },
                        modifier = Modifier.weight(1f),
                        selectedItem = selectedItem,
                        itemsRefreshSignal = itemsRefreshSignal,
                        onReportSubmitted = { itemsRefreshSignal++ },
                        profile = requireNotNull(profile),
                        onItemSelected = { item ->
                            selectedItem = item
                        },
                        itemRepository = itemRepository,
                        claimDisputeRepository = claimDisputeRepository
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    ScreenContent(
                        currentScreen = currentScreen,
                        onNavigate = { currentScreen = it },
                        modifier = Modifier.weight(1f),
                        selectedItem = selectedItem,
                        itemsRefreshSignal = itemsRefreshSignal,
                        onReportSubmitted = { itemsRefreshSignal++ },
                        profile = requireNotNull(profile),
                        onItemSelected = { item ->
                            selectedItem = item
                        },
                        itemRepository = itemRepository,
                        claimDisputeRepository = claimDisputeRepository
                    )

                    AppNavigation(
                        currentScreen = currentScreen,
                        onNavigate = { currentScreen = if (isScreenAuthorized(it, requireNotNull(profile).role)) it else Screen.HOME },
                        isDesktop = false,
                        role = requireNotNull(profile).role
                    )
                }
            }
            } // BoxWithConstraints
        } // else
    } // when
} // LostFoundTheme
} // App

@Composable
fun ScreenContent(
    currentScreen: Screen,
    onNavigate: (Screen) -> Unit,
    modifier: Modifier = Modifier,
    selectedItem: FoundItem?,
    itemsRefreshSignal: Int,
    onReportSubmitted: () -> Unit,
    profile: UserProfile,
    onItemSelected: (FoundItem) -> Unit,
    itemRepository: FoundItemRepository,
    claimDisputeRepository: ClaimDisputeRepository,
) {
    val coroutineScope = rememberCoroutineScope()
    val authorizedScreen = if (isScreenAuthorized(currentScreen, profile.role)) currentScreen else Screen.HOME
    LaunchedEffect(authorizedScreen) {
        if (currentScreen != authorizedScreen) onNavigate(authorizedScreen)
    }
    
    Box(modifier = modifier.fillMaxSize()) {
        when (authorizedScreen) {
            Screen.HOME -> HomeScreen(
                showReportAction = isScreenAuthorized(Screen.REPORT_ITEM, profile.role),
                onItemSelected = { item ->
                    onItemSelected(item)
                    onNavigate(Screen.ITEM_DETAILS)
                },
                onFindItem = {
                    onNavigate(Screen.FIND_ITEM)
                },
                onReportItem = {
                    onNavigate(Screen.REPORT_ITEM)
                },
                repository = itemRepository,
                refreshSignal = itemsRefreshSignal
            )

            Screen.FIND_ITEM -> FindItemScreen(
                repository = itemRepository,
                onBack = { onNavigate(Screen.HOME) },
                onItemSelected = { item ->
                    onItemSelected(item)
                    onNavigate(Screen.ITEM_DETAILS)
                }
            )

            Screen.REPORT_ITEM ->
                ReportItemScreen(
                    repository = itemRepository,
                    onGoHome = {
                        onReportSubmitted()
                        onNavigate(Screen.HOME)
                    }
                )

            Screen.ITEM_DETAILS -> {
                selectedItem?.let { item ->
                    ItemDetailsScreen(
                        item = item,
                        repository = itemRepository,
                        onReportProblem = {
                            onNavigate(Screen.REPORT_PROBLEM)
                        },
                        canReportClaimConcern = profile.role == UserRole.STUDENT,
                        onReportClaimConcern = { onNavigate(Screen.CLAIM_DISPUTE) }
                    )
                }
            }

            Screen.CLAIM_DISPUTE -> {
                selectedItem?.let { item ->
                    ClaimDisputeScreen(
                        itemId = item.id,
                        currentUserId = profile.id,
                        userRole = profile.role,
                        repository = claimDisputeRepository,
                        onBack = { onNavigate(Screen.ITEM_DETAILS) },
                        onSubmitted = { onNavigate(Screen.ITEM_DETAILS) }
                    )
                }
            }

            Screen.REPORT_PROBLEM -> {
                selectedItem?.let { item ->
                    ReportProblemScreen(
                        item = item,
                        onBack = {
                            onNavigate(Screen.ITEM_DETAILS)
                        }
                    )
                }
            }

            Screen.MY_ACTIVITY ->
                MyActivityScreen(
                    repository = itemRepository,
                    claimDisputeRepository = claimDisputeRepository,
                    currentUserId = profile.id,
                    userRole = profile.role
                )

           Screen.MY_ACCOUNT ->
            MyAccountScreen(
                profile = profile,
                onLogout = {
                    coroutineScope.launch {
                        AuthService().logout()
                    }
                }
            )

            Screen.STAFF_CLAIMS ->
                StaffClaimScreen(
                    repository = itemRepository,
                    disputeRepository = claimDisputeRepository,
                    userRole = profile.role
                )
            
                
        }
    }
}

private enum class ProfileLoadState {
    Idle,
    Loading,
    Loaded,
    Missing,
    Error
}

@Composable
private fun ProfileStatusScreen(
    state: ProfileLoadState,
    onRetry: () -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (state) {
            ProfileLoadState.Idle, ProfileLoadState.Loading -> {
                CircularProgressIndicator()
                Text("Loading your profile…")
            }
            ProfileLoadState.Missing -> {
                Text("Your account profile was not found.")
                Text("Please contact support to restore your profile.")
                androidx.compose.material3.Button(onClick = onLogout) {
                    Text("Log out")
                }
            }
            ProfileLoadState.Error -> {
                Text("Unable to load your profile. Check your connection and try again.")
                androidx.compose.material3.Button(onClick = onRetry) {
                    Text("Retry")
                }
                androidx.compose.material3.TextButton(onClick = onLogout) {
                    Text("Log out")
                }
            }
            ProfileLoadState.Loaded -> Unit
        }
    }
}
