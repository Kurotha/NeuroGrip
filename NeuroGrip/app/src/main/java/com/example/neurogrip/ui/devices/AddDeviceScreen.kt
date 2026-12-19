package com.example.neurogrip.ui.devices

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.neurogrip.data.bluetooth.ProvisioningDevice

@Composable
fun AddDeviceScreen(
    devices: List<ProvisioningDevice>,
    isScanning: Boolean,
    isProvisioning: Boolean = false,
    statusMessage: String?,
    onScan: () -> Unit,
    onDeviceSelected: (ProvisioningDevice) -> Unit,
    onConfigureWifi: (
        deviceAddress: String,
        backendHost: String,
        ssid: String,
        password: String
    ) -> Unit,
    onBack: () -> Unit,
    isSessionReady: Boolean = false,
) {
    var selectedDevice by remember { mutableStateOf<ProvisioningDevice?>(null) }
    var backendHost by remember { mutableStateOf("") }
    var ssid by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val context = LocalContext.current

    val bluetoothPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.all { it }) {
            onScan()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(
            text = "Agregar dispositivo",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val allGranted = bluetoothPermissions.all { permission ->
                    ContextCompat.checkSelfPermission(context, permission) ==
                            PackageManager.PERMISSION_GRANTED
                }
                if (allGranted) {
                    onScan()
                } else {
                    permissionLauncher.launch(bluetoothPermissions)
                }
            },
            enabled = !isScanning && !isProvisioning
        ) {
            Text(if (isScanning) "Buscando..." else "Buscar dispositivos")
        }

        statusMessage?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = it, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Dispositivos disponibles",
            style = MaterialTheme.typography.titleMedium
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(devices, key = { it.address }) { device ->
                val isSelected = selectedDevice?.address == device.address
                TextButton(
                    onClick = {
                        selectedDevice = device
                        onDeviceSelected(device)
                    },
                    enabled = !isProvisioning
                ) {
                    Text(
                        text = if (isSelected) {
                            "✓ ${device.name} (${device.address})"
                        } else {
                            "${device.name} (${device.address})"
                        }
                    )
                }
            }
        }

        selectedDevice?.let { device ->
            HorizontalDivider()

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Configurar backend y Wi-Fi",
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = backendHost,
                onValueChange = { backendHost = it },
                label = { Text("IP del PC / Backend (ej. 192.168.1.50:5192)") },
                placeholder = { Text("192.168.1.50:5192") },
                enabled = !isProvisioning,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = ssid,
                onValueChange = { ssid = it },
                label = { Text("Nombre de red Wi-Fi") },
                enabled = !isProvisioning,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Contraseña Wi-Fi") },
                enabled = !isProvisioning,
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    onConfigureWifi(
                        device.address,
                        backendHost.trim(),
                        ssid.trim(),
                        password
                    )
                },
                enabled = backendHost.isNotBlank() &&
                        ssid.isNotBlank() &&
                        !isProvisioning
            ) {
                Text(if (isProvisioning) "Conectando..." else "Conectar a Wi-Fi")
            }

        }
    }
}