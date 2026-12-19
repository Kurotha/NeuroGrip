package com.example.neurogrip

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import com.example.neurogrip.data.AuthRepository
import com.example.neurogrip.data.FirebaseDeviceRepository
import com.example.neurogrip.ui.auth.LoginScreen
import com.example.neurogrip.ui.auth.RegisterScreen
import com.example.neurogrip.ui.devices.AddDeviceScreen
import com.example.neurogrip.ui.viewModel.DevicesScreen
import com.example.neurogrip.ui.viewModel.DevicesViewModel
import com.example.neurogrip.ui.theme.Ejemplo02Theme
import com.example.neurogrip.data.bluetooth.BleConnectionState
import com.example.neurogrip.data.bluetooth.EspProvisioningRepository
import com.example.neurogrip.data.bluetooth.ProvisioningDevice


class MainActivity : ComponentActivity() {

    private fun parseHostAndPort(input: String, defaultPort: Int): Pair<String?, Int?> {
        if (input.isEmpty()) return null to null
        val parts = input.split(":")
        return when (parts.size) {
            1 -> parts[0].trim() to defaultPort
            2 -> {
                val ip = parts[0].trim()
                val port = parts[1].trim().toIntOrNull()
                if (ip.isEmpty() || port == null || port !in 1..65535) null to null else ip to port
            }
            else -> null to null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        val authRepository = AuthRepository()

        setContent {
            Ejemplo02Theme {
                val devicesRepository = remember { FirebaseDeviceRepository() }

                var isAuthenticated by remember {
                    mutableStateOf(authRepository.isAuthenticated())
                }
                var selectedDevice by remember {
                    mutableStateOf<ProvisioningDevice?>(null)
                }

                var showRegister by remember {
                    mutableStateOf(false)
                }

                var showAddDevice by remember {
                    mutableStateOf(false)
                }

                var errorMessage by remember {
                    mutableStateOf<String?>(null)
                }

                if (isAuthenticated) {
                    val context = LocalContext.current

                    val provisioningRepository = remember(context) {
                        EspProvisioningRepository(context)
                    }

                    // Usuario autenticado

                    if (showAddDevice) {
                        var bleDevices by remember {
                            mutableStateOf<List<ProvisioningDevice>>(emptyList())
                        }

                        var isScanning by remember {
                            mutableStateOf(false)
                        }

                        var bleStatus by remember {
                            mutableStateOf<String?>(null)
                        }

                        val connectionState by provisioningRepository.connectionState.collectAsStateWithLifecycle()

                        DisposableEffect(provisioningRepository) {
                            provisioningRepository.registerEvents()
                            onDispose {
                                provisioningRepository.unregisterEvents()
                            }
                        }

                        LaunchedEffect(connectionState) {
                            if (connectionState == BleConnectionState.CONNECTED) {
                                bleStatus = "Conectado. Iniciando sesión SECURITY_2..."
                                provisioningRepository.initSession(
                                    userName = "wifiprov",
                                    proofOfPossession = "abcd1234",
                                    onSuccess = {
                                        bleStatus = "Sesión lista. Ingresa los datos Wi-Fi."
                                    },
                                    onError = { err ->
                                        bleStatus = err
                                    }
                                )
                            }
                        }

                        val lastMessage by provisioningRepository.lastMessage.collectAsStateWithLifecycle()
                        LaunchedEffect(lastMessage) {
                            lastMessage?.let { bleStatus = it }
                        }

                        AddDeviceScreen(
                            devices = bleDevices,
                            isScanning = isScanning,
                            isProvisioning = connectionState == BleConnectionState.CONNECTING ||
                                    connectionState == BleConnectionState.PROVISIONING,
                            isSessionReady =
                                connectionState == BleConnectionState.SESSION_READY,
                            statusMessage = bleStatus,
                            onScan = {
                                bleDevices = emptyList()
                                bleStatus = "Buscando dispositivos NeuroGrip..."
                                isScanning = true

                                provisioningRepository.scanDevices(
                                    prefix = "PROV_",
                                    onDevicesFound = { devices ->
                                        bleDevices = devices
                                    },
                                    onScanFinished = { message ->
                                        isScanning = false
                                        bleStatus = message
                                    }
                                )
                            },
                            onDeviceSelected = { device ->

                                selectedDevice = device

                                provisioningRepository.stopScan()
                                isScanning = false

                                bleStatus = "Conectando a ${device.name}..."

                                provisioningRepository.connectDevice(
                                    device.address
                                )
                            },
                            onConfigureWifi = { _, backendHost, ssid, password ->
                                val (backendIp, backendPort) = parseHostAndPort(backendHost, defaultPort = 5192)

                                if (backendIp == null || backendPort == null) {
                                    bleStatus = "IP o puerto del backend inválidos (ej. 192.168.1.50:5192)."
                                    return@AddDeviceScreen
                                }
                                if (connectionState != BleConnectionState.SESSION_READY) {
                                    bleStatus = "Sesión no lista. Estado: $connectionState. ${lastMessage ?: ""}"
                                    return@AddDeviceScreen
                                }
                                bleStatus = "Enviando configuración del backend ($backendIp:$backendPort)..."

                                provisioningRepository.sendBackendConfig(
                                    ip = backendIp,
                                    port = backendPort,
                                    onSuccess = {
                                        bleStatus = "Backend configurado. Enviando credenciales Wi-Fi..."
                                        provisioningRepository.provisionWifi(
                                            ssid = ssid,
                                            password = password,
                                            onSuccess = {
                                                val deviceId = "NG001"
                                                val deviceName = selectedDevice?.name ?: "NeuroGrip"

                                                bleStatus = "Dispositivo aprovisionado en \"$ssid\". Vinculando..."
                                                devicesRepository.registerProvisionedDevice(
                                                    id = deviceId,
                                                    name = deviceName,
                                                    onSuccess = {
                                                        bleStatus = "Dispositivo aprovisionado y vinculado correctamente."
                                                    },
                                                    onError = { dbErr ->
                                                        bleStatus = "Aprovisionado, pero falló al guardar en DB: $dbErr"
                                                    }
                                                )
                                            },
                                            onError = { err -> bleStatus = err }
                                        )
                                    },
                                    onError = { err -> bleStatus = err }
                                )
                            },

                            onBack = {
                                provisioningRepository.stopScan()
                                provisioningRepository.disconnectDevice()
                                isScanning = false
                                showAddDevice = false
                            }
                        )

                    } else {

                        val devicesViewModel: DevicesViewModel = viewModel(
                            factory = object : ViewModelProvider.Factory {

                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(
                                    modelClass: Class<T>
                                ): T {
                                    return DevicesViewModel(
                                        FirebaseDeviceRepository()
                                    ) as T
                                }
                            }
                        )

                        val state by devicesViewModel.uiState
                            .collectAsStateWithLifecycle()

                        Column(
                            modifier = Modifier.fillMaxSize()
                        ) {

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 32.dp
                                    ),
                                horizontalArrangement = Arrangement.End
                            ) {

                                TextButton(
                                    onClick = {
                                        showAddDevice = true
                                    }
                                ) {
                                    Text("Agregar dispositivo")
                                }

                                TextButton(
                                    onClick = {
                                        authRepository.logout()

                                        isAuthenticated = false
                                        showRegister = false
                                        showAddDevice = false
                                        errorMessage = null
                                    }
                                ) {
                                    Text("Cerrar sesión")
                                }
                            }

                            Box(
                                modifier = Modifier.weight(1f)
                            ) {
                                DevicesScreen(state = state)
                            }
                        }
                    }

                } else {

                    // Usuario no autenticado

                    Box(
                        modifier = Modifier.fillMaxSize()
                    ) {

                        if (showRegister) {

                            RegisterScreen(
                                onRegister = { email, password ->

                                    errorMessage = null

                                    authRepository.register(
                                        email,
                                        password
                                    ) { success, error ->

                                        if (success) {
                                            isAuthenticated = true
                                            showRegister = false
                                        } else {
                                            errorMessage = error
                                        }
                                    }
                                },

                                onNavigateToLogin = {
                                    errorMessage = null
                                    showRegister = false
                                }
                            )

                        } else {

                            LoginScreen(
                                onLogin = { email, password ->

                                    errorMessage = null

                                    authRepository.login(
                                        email,
                                        password
                                    ) { success, error ->

                                        if (success) {
                                            isAuthenticated = true
                                        } else {
                                            errorMessage = error
                                        }
                                    }
                                },

                                onNavigateToRegister = {
                                    errorMessage = null
                                    showRegister = true
                                }
                            )
                        }

                        // Mostrar errores de autenticación

                        errorMessage?.let { message ->

                            Text(
                                text = message,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}