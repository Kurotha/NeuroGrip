package com.example.neurogrip.viewModel

import androidx.lifecycle.ViewModel
import com.espressif.provisioning.ESPConstants
import com.example.neurogrip.data.bluetooth.BleConnectionState
import com.example.neurogrip.data.bluetooth.EspProvisioningRepository
import com.example.neurogrip.data.bluetooth.ProvisioningDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ProvisioningViewModel(
    private val repository: EspProvisioningRepository
) : ViewModel() {

    private val _devices = MutableStateFlow<List<ProvisioningDevice>>(emptyList())
    val devices: StateFlow<List<ProvisioningDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val connectionState: StateFlow<BleConnectionState> = repository.connectionState

    private var pendingUserName: String = "wifiprov"
    private var pendingPop: String = "abcd1234"
    private var sessionInitializedForConnection = false

    fun registerEvents() {
        repository.registerEvents()
    }

    fun unregisterEvents() {
        repository.unregisterEvents()
    }

    fun startBleScan(prefix: String = "PROV_") {
        _devices.value = emptyList()
        _isScanning.value = true
        _statusMessage.value = "Buscando dispositivos NeuroGrip..."

        repository.scanDevices(
            prefix = prefix,
            onDevicesFound = { found ->
                _devices.value = found
            },
            onScanFinished = { msg ->
                _isScanning.value = false
                _statusMessage.value = msg
            }
        )
    }

    fun stopBleScan() {
        repository.stopScan()
        _isScanning.value = false
    }

    fun connectDevice(
        address: String,
        userName: String = "wifiprov",
        pop: String = "abcd1234"
    ) {
        stopBleScan()
        pendingUserName = userName
        pendingPop = pop
        sessionInitializedForConnection = false

        val started = repository.connectDevice(
            address = address,
            securityType = ESPConstants.SecurityType.SECURITY_2
        )

        _statusMessage.value = if (started) {
            "Conectando por BLE..."
        } else {
            "No se pudo iniciar la conexión con el dispositivo."
        }
    }


    fun onBleConnected() {
        if (sessionInitializedForConnection) return
        sessionInitializedForConnection = true

        _statusMessage.value = "Conectado. Iniciando sesión SECURITY_2..."
        repository.initSession(
            userName = pendingUserName,
            proofOfPossession = pendingPop,
            onSuccess = {
                _statusMessage.value = "Sesión lista. Ingresa los datos Wi-Fi."
            },
            onError = { err ->
                sessionInitializedForConnection = false
                _statusMessage.value = err
            }
        )
    }

    fun onBleDisconnectedOrError() {
        sessionInitializedForConnection = false
    }

    fun configureWifi(ssid: String, password: String) {
        if (ssid.isBlank()) {
            _statusMessage.value = "El nombre de red Wi-Fi no puede estar vacío."
            return
        }

        repository.provisionWifi(
            ssid = ssid,
            password = password,
            onSuccess = {
                _statusMessage.value = "Dispositivo aprovisionado en \"$ssid\"."
            },
            onError = { err ->
                _statusMessage.value = err
            }
        )
    }

    fun resetState() {
        stopBleScan()
        sessionInitializedForConnection = false
        _devices.value = emptyList()
        _statusMessage.value = null
        repository.disconnectDevice()
    }

    override fun onCleared() {
        unregisterEvents()
        repository.disconnectDevice()
        super.onCleared()
    }
}
