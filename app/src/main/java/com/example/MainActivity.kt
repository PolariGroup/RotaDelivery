package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.SUPER_ADMIN_EMAIL
import com.example.core.configureAppCheck
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.AddressGeocoder
import com.example.data.repository.AiAutomationService
import com.example.data.repository.DeliveryPlatformApiClient
import com.example.data.repository.RotaIaRepository
import com.example.data.repository.ThermalPrinterManager
import com.example.data.repository.signOutUser
import com.example.ui.screens.AuthLoginScreen
import com.example.ui.screens.CourierDashboardScreen
import com.example.ui.screens.MerchantDashboardScreen
import com.example.ui.screens.RoleOnboardingScreen
import com.example.ui.screens.SuperAdminScreen
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.RotaIATheme
import com.example.ui.viewmodel.CourierViewModel
import com.example.ui.viewmodel.MerchantViewModel
import com.example.ui.viewmodel.SuperAdminViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModel, or Firebase call
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            RotaIATheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RotaIaRootApp()
                }
            }
        }
    }
}

private sealed interface ProfileLoadState {
    data object Loading : ProfileLoadState
    data class Loaded(val profile: UserProfile?) : ProfileLoadState
    data class Error(val message: String) : ProfileLoadState
}

@Composable
private fun RotaIaRootApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthLoginScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedShell(
                uid = user.uid,
                email = user.email.orEmpty(),
                displayName = user.displayName.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    uid: String,
    email: String,
    displayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val repository = remember(uid) {
        val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
        RotaIaRepository(FirebaseFirestore.getInstance(databaseId))
    }

    val isSuperOwner = remember(email) {
        email.equals(SUPER_ADMIN_EMAIL, ignoreCase = true)
    }
    var showSuperOwnerPanel by remember(uid) { mutableStateOf(isSuperOwner) }

    val profileState by remember(uid) {
        repository.observeUserProfile(uid)
            .map<UserProfile?, ProfileLoadState> { ProfileLoadState.Loaded(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(ProfileLoadState.Error((fsErr ?: error).localizedMessage ?: "Erro ao carregar perfil."))
            }
    }.collectAsStateWithLifecycle(initialValue = ProfileLoadState.Loading)

    val handleSignOut: () -> Unit = {
        signOutUser(credentialManager, scope)
    }

    when (val state = profileState) {
        ProfileLoadState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CoralPrimary)
            }
        }
        is ProfileLoadState.Error -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(state.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is ProfileLoadState.Loaded -> {
            val profile = state.profile
            if (profile == null) {
                RoleOnboardingScreen(
                    repository = repository,
                    userEmail = email,
                    suggestedName = displayName,
                    onCompleted = { /* Snapshot listener automatically routes to role dashboard */ },
                    onSignOut = handleSignOut
                )
            } else if (profile.userRole == UserRole.SUPER_ADMIN || (isSuperOwner && showSuperOwnerPanel)) {
                val adminVm: SuperAdminViewModel = viewModel(
                    key = "admin_$uid",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                            SuperAdminViewModel(repository = RotaIaRepository(db))
                        }
                    }
                )
                val switchLabel = when (profile.userRole) {
                    UserRole.MERCHANT -> "Minha loja"
                    UserRole.COURIER -> "Minhas rotas"
                    UserRole.SUPER_ADMIN -> null
                }
                SuperAdminScreen(
                    viewModel = adminVm,
                    ownerEmail = email,
                    switchToRoleLabel = switchLabel,
                    onSwitchToRole = if (switchLabel != null) {
                        { showSuperOwnerPanel = false }
                    } else null,
                    onSignOut = handleSignOut
                )
            } else {
                when (profile.userRole) {
                    UserRole.MERCHANT -> {
                        val storeId = profile.storeId.ifBlank { uid }
                        val merchantVm: MerchantViewModel = viewModel(
                            key = "merchant_$uid",
                            factory = viewModelFactory {
                                initializer {
                                    val app = checkNotNull(this[APPLICATION_KEY])
                                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                                    MerchantViewModel(
                                        repository = RotaIaRepository(db),
                                        aiService = AiAutomationService(),
                                        printerManager = ThermalPrinterManager(app),
                                        apiClient = DeliveryPlatformApiClient(),
                                        geocoder = AddressGeocoder(app),
                                        storeId = storeId
                                    )
                                }
                            }
                        )
                        MerchantDashboardScreen(
                            viewModel = merchantVm,
                            onOpenSuperAdmin = if (isSuperOwner) ({ showSuperOwnerPanel = true }) else null,
                            onSignOut = handleSignOut
                        )
                    }
                    UserRole.COURIER -> {
                        val storeId = profile.storeId
                        val courierVm: CourierViewModel = viewModel(
                            key = "courier_$uid",
                            factory = viewModelFactory {
                                initializer {
                                    val app = checkNotNull(this[APPLICATION_KEY])
                                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                                    CourierViewModel(
                                        repository = RotaIaRepository(db),
                                        aiService = AiAutomationService(),
                                        storeId = storeId,
                                        courierUid = uid
                                    )
                                }
                            }
                        )
                        CourierDashboardScreen(
                            viewModel = courierVm,
                            storeCode = profile.storeCode,
                            onOpenSuperAdmin = if (isSuperOwner) ({ showSuperOwnerPanel = true }) else null,
                            onSignOut = handleSignOut
                        )
                    }
                    UserRole.SUPER_ADMIN -> Unit
                }
            }
        }
    }
}
