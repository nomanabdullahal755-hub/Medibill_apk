package com.example.medibill

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.medibill.ui.MediBillViewModel
import com.example.medibill.ui.screens.NewBillScreen
import com.example.medibill.ui.screens.ProductsScreen
import com.example.medibill.ui.screens.ReceiptScreen
import com.example.medibill.ui.screens.SavedBillsScreen
import com.example.medibill.ui.screens.SettingsScreen
import com.example.medibill.ui.theme.MediBillTheme

private object Routes {
    const val NEW_BILL = "new_bill"
    const val PRODUCTS = "products"
    const val SAVED_BILLS = "saved_bills"
    const val SETTINGS = "settings"
    const val RECEIPT = "receipt/{billId}"
    fun receipt(billId: Long) = "receipt/$billId"
}

class MainActivity : AppCompatActivity() {

    private val viewModel: MediBillViewModel by viewModels {
        MediBillViewModel.Factory((application as MediBillApplication).repository)
    }

    private var unlockedSession by mutableStateOf(false)
    private var initialLockEvaluated by mutableStateOf(false)
    private var promptActive = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                if (viewModel.settings.value.appLockEnabled) {
                    unlockedSession = false
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOffReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenOffReceiver, filter)
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isSettingsLoaded by viewModel.isSettingsLoaded.collectAsStateWithLifecycle()

            LaunchedEffect(isSettingsLoaded, settings.appLockEnabled) {
                if (!isSettingsLoaded) return@LaunchedEffect
                if (!initialLockEvaluated) {
                    initialLockEvaluated = true
                    if (settings.appLockEnabled && !unlockedSession) {
                        promptUnlock()
                    } else if (!settings.appLockEnabled) {
                        unlockedSession = true
                    }
                } else if (!settings.appLockEnabled) {
                    unlockedSession = true
                }
            }

            val showLockScreen = isSettingsLoaded && settings.appLockEnabled && !unlockedSession

            MediBillTheme {
                if (!isSettingsLoaded) {
                    Box(modifier = Modifier.fillMaxSize())
                } else if (showLockScreen) {
                    AppLockScreen(onUnlockClick = { promptUnlock() })
                } else {
                    MediBillAppScaffold(viewModel = viewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (initialLockEvaluated && viewModel.settings.value.appLockEnabled && !unlockedSession && !promptActive) {
            promptUnlock()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    private fun promptUnlock() {
        if (promptActive) return

        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val biometricManager = BiometricManager.from(this)

        val canAuth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            ) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            keyguardManager?.isDeviceSecure == true ||
                biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }

        if (!canAuth) {
            unlockedSession = true
            return
        }

        promptActive = true
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    promptActive = false
                    unlockedSession = true
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    promptActive = false
                    unlockedSession = false
                }

                override fun onAuthenticationFailed() {
                    // Wait for user retry or cancellation
                }
            }
        )

        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.app_name))
            .setSubtitle(getString(R.string.unlock_subtitle))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }

        prompt.authenticate(builder.build())
    }
}

@Composable
private fun AppLockScreen(onUnlockClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.app_locked_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onUnlockClick,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.unlock_button))
            }
        }
    }
}

@Composable
private fun MediBillAppScaffold(viewModel: MediBillViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val newBillState by viewModel.newBillState.collectAsStateWithLifecycle()
    val activeProducts by viewModel.activeProducts.collectAsStateWithLifecycle()
    val allProducts by viewModel.allProducts.collectAsStateWithLifecycle()
    val allBills by viewModel.allBills.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        val m = message
        if (m != null) {
            snackbarHostState.showSnackbar(m)
            viewModel.consumeMessage()
        }
    }

    val availableUnits = remember(settings) { viewModel.availableUnits(settings) }
    val showBottomBar = currentRoute in setOf(
        Routes.NEW_BILL,
        Routes.PRODUCTS,
        Routes.SAVED_BILLS,
        Routes.SETTINGS
    )

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.NEW_BILL,
                        onClick = { navigateTopLevel(Routes.NEW_BILL) },
                        icon = { Icon(Icons.Default.PointOfSale, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_new_bill)) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.PRODUCTS,
                        onClick = { navigateTopLevel(Routes.PRODUCTS) },
                        icon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_products)) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SAVED_BILLS,
                        onClick = { navigateTopLevel(Routes.SAVED_BILLS) },
                        icon = { Icon(Icons.Default.ReceiptLong, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_bills)) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = { navigateTopLevel(Routes.SETTINGS) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_settings)) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.NEW_BILL,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.NEW_BILL) {
                NewBillScreen(
                    uiState = newBillState,
                    activeProducts = activeProducts,
                    settings = settings,
                    availableUnits = availableUnits,
                    onAddProduct = viewModel::addProductToDraft,
                    onQuickAdd = viewModel::quickAddToDraft,
                    onUpdateLineQty = viewModel::updateDraftLineQuantity,
                    onUpdateLineUnit = viewModel::updateDraftLineUnit,
                    onUpdateLinePrice = viewModel::updateDraftLinePrice,
                    onRemoveLine = viewModel::removeDraftLine,
                    onUpdateCustomerName = { name ->
                        viewModel.updateDraftHeader { it.copy(customerName = name) }
                    },
                    onUpdateCustomerPhone = { phone ->
                        viewModel.updateDraftHeader { it.copy(customerPhone = phone) }
                    },
                    onUpdateNote = { note ->
                        viewModel.updateDraftHeader { it.copy(note = note) }
                    },
                    onSetDiscountType = viewModel::setDiscountType,
                    onUpdateDiscountInput = { disc ->
                        viewModel.updateDraftHeader { it.copy(discountInput = disc) }
                    },
                    onSetPaymentMethod = viewModel::setPaymentMethod,
                    onUpdatePaidInput = { paid ->
                        viewModel.updateDraftHeader { it.copy(paidInput = paid) }
                    },
                    onClearDraft = viewModel::clearDraft,
                    onSaveBill = {
                        viewModel.saveBill { billId ->
                            navController.navigate(Routes.receipt(billId))
                        }
                    },
                    onOpenSettingsForBackup = { navigateTopLevel(Routes.SETTINGS) }
                )
            }

            composable(Routes.PRODUCTS) {
                ProductsScreen(
                    products = allProducts,
                    availableUnits = availableUnits,
                    onSaveProduct = viewModel::saveProduct,
                    onSetActive = viewModel::setProductActive,
                    onExportCsv = viewModel::exportCsv,
                    onImportCsv = viewModel::importCsv
                )
            }

            composable(Routes.SAVED_BILLS) {
                SavedBillsScreen(
                    bills = allBills,
                    onOpenBill = { billId ->
                        navController.navigate(Routes.receipt(billId))
                    }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    settings = settings,
                    availableUnits = availableUnits,
                    onUpdateSettings = viewModel::updateSettings,
                    onAddCustomUnit = viewModel::addCustomUnit,
                    onRemoveCustomUnit = viewModel::removeCustomUnit,
                    onExportBackup = viewModel::exportBackupJson,
                    onRestoreBackup = viewModel::restoreBackupJson
                )
            }

            composable(
                route = Routes.RECEIPT,
                arguments = listOf(navArgument("billId") { type = NavType.LongType })
            ) { entry ->
                val billId = entry.arguments?.getLong("billId") ?: 0L
                val billWithItems by viewModel.observeBill(billId)
                    .collectAsStateWithLifecycle(initialValue = null)
                ReceiptScreen(
                    billWithItems = billWithItems,
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onVoidBill = viewModel::voidBill,
                    onSelectPrinter = { name, mac ->
                        viewModel.updateSettings {
                            it.copy(savedPrinterName = name, savedPrinterMac = mac)
                        }
                    }
                )
            }
        }
    }
}
