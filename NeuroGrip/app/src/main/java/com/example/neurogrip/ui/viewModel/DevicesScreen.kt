package com.example.neurogrip.ui.viewModel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.neurogrip.model.ConnectionStatus
import com.example.neurogrip.model.Device
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DevicesScreen(state: DevicesUiState) {
    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "NeuroApp",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text("Simulación local · Actualización cada 3 s")
                    Text(
                        "${state.devices.size} dispositivos · " +
                                "${state.connectedCount} conectados · " +
                                "${state.activeDevices} activos"
                    )
                }
            }
            when {
                state.isLoading -> item {
                    CircularProgressIndicator()
                }
                state.errorMessage != null -> item {
                    Text(
                        state.errorMessage,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                state.devices.isEmpty() -> item {
                    Text("Todavía no hay dispositivos registrados.")
                }
                else -> items(
                    items = state.devices, key = { it.id }
                ) { device ->
                    DeviceCard(device)
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(device: Device) {
    val connected =
        device.isConnected
    val reading = device.currentReading
    val readingStatus = when {
        !connected -> "Sin evaluación actual"
        reading == null -> "Esperando lecturas"
        else -> "Lectura disponible"
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                device.name,
                style = MaterialTheme.typography.titleMedium
            )
            Text(device.id)
            Text(
                if (connected) "Conectado" else "Desconectado",
                color = if (connected)
                    MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
            if (reading == null) {
                Text("Sin lecturas disponibles")
            } else {
                if (!connected) {
                    Text("Última lectura guardada; no es actual")
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Fuerza (FSR)",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        reading.fsr.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Text(
                        "MPU6050",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            ->
                            Text(
                                "Aceleración",
                                style = MaterialTheme.typography.labelLarge
                            )

                            Text("X: ${reading.accelX}")
                            Text("Y: ${reading.accelY}")
                            Text("Z: ${reading.accelZ}")
                        }

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "Velocidad angular",
                                style = MaterialTheme.typography.labelLarge
                            )

                            Text("X: ${reading.gyroX}")
                            Text("Y: ${reading.gyroY}")
                            Text("Z: ${reading.gyroZ}")
                        }
                    }
                }

                if (reading != null) {
                    Text("Lectura: ${formatTime(reading.timestamp)}")
                }
            }
            Text(
                readingStatus,
                color = if (!connected)
                    MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            )
        }
        }
    }


private fun formatTime(epochMillis: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        .format(Date(epochMillis))
