package com.example.neurogrip.data.bluetooth

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.espressif.provisioning.DeviceConnectionEvent
import com.espressif.provisioning.ESPConstants
import com.espressif.provisioning.ESPDevice
import com.espressif.provisioning.ESPProvisionManager
import com.espressif.provisioning.listeners.BleScanListener
import com.espressif.provisioning.listeners.ProvisionListener
import com.espressif.provisioning.listeners.ResponseListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

enum class BleConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    SESSION_READY,
    PROVISIONING,
    PROVISIONED,
    ERROR
}

data class ProvisioningDevice(
    val name: String,
    val address: String,
    val bluetoothDevice: BluetoothDevice,
    val serviceUuid: String?
)

class EspProvisioningRepository(
    context: Context
) {
    private val appContext = context.applicationContext

    private val _connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _lastMessage = MutableStateFlow<String?>(null)
    val lastMessage: StateFlow<String?> = _lastMessage.asStateFlow()

    private val provisionManager: ESPProvisionManager by lazy {
        ESPProvisionManager.getInstance(appContext)
    }

    private var espDevice: ESPDevice? = null
    private val discoveredDevices = LinkedHashMap<String, ProvisioningDevice>()

    fun prepareDevice(
        securityType: ESPConstants.SecurityType = ESPConstants.SecurityType.SECURITY_1
    ) {
        espDevice = provisionManager.createESPDevice(
            ESPConstants.TransportType.TRANSPORT_BLE,
            securityType
        )
    }

    fun sendBackendConfig(
        ip: String,
        port: Int = 5192,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val device = espDevice
        if (device == null) {
            onError("Dispositivo ESP32 no inicializado.")
            return
        }

        val state = _connectionState.value
        if (state != BleConnectionState.SESSION_READY && state != BleConnectionState.PROVISIONED) {
            onError("La sesión BLE no está lista para enviar la configuración del backend.")
            return
        }

        val trimmedIp = ip.trim()
        if (trimmedIp.isEmpty() || port !in 1..65535) {
            onError("IP o puerto del backend inválidos.")
            return
        }

        val payload = org.json.JSONObject()
            .put("ip", trimmedIp)
            .put("port", port)
            .toString()
            .toByteArray(Charsets.UTF_8)

        device.sendDataToCustomEndPoint(
            "backend-config",
            payload,
            object : ResponseListener {
                override fun onSuccess(returnData: ByteArray?) {
                    val reply = returnData?.toString(Charsets.UTF_8)?.trim().orEmpty()
                    if (reply == "SUCCESS") {
                        _lastMessage.value = "Backend configurado en ESP32 ($trimmedIp:$port)."
                        onSuccess(reply)
                    } else {
                        val msg = "El ESP32 respondió inesperado a backend-config: '$reply'"
                        _lastMessage.value = msg
                        onError(msg)
                    }
                }

                override fun onFailure(e: Exception) {
                    val msg = e.localizedMessage ?: "Error al enviar backend-config por BLE."
                    _lastMessage.value = msg
                    onError(msg)
                }
            }
        )
    }


    fun registerEvents() {
        val bus = EventBus.getDefault()
        if (!bus.isRegistered(this)) {
            bus.register(this)
        }
    }

    fun unregisterEvents() {
        val bus = EventBus.getDefault()
        if (bus.isRegistered(this)) {
            bus.unregister(this)
        }
    }

    private fun hasBleScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN_ORDERED)
    fun onDeviceConnectionEvent(event: DeviceConnectionEvent) {
        when (event.eventType) {
            ESPConstants.EVENT_DEVICE_CONNECTED -> {
                _connectionState.value = BleConnectionState.CONNECTED
            }

            ESPConstants.EVENT_DEVICE_CONNECTION_FAILED -> {
                _lastMessage.value = "Error al conectar por BLE con el ESP32."
                _connectionState.value = BleConnectionState.ERROR
            }

            ESPConstants.EVENT_DEVICE_DISCONNECTED -> {
                if (_connectionState.value != BleConnectionState.PROVISIONED) {
                    _connectionState.value = BleConnectionState.DISCONNECTED
                }
            }
        }
    }

    fun scanDevices(
        prefix: String = "PROV_",
        onDevicesFound: (List<ProvisioningDevice>) -> Unit = {},
        onScanFinished: (String) -> Unit = {}
    ) {
        discoveredDevices.clear()
        if (!hasBleScanPermission()) {
            onScanFinished("Faltan permisos de Bluetooth para escanear dispositivos.")
            return
        }

        try {
            provisionManager.searchBleEspDevices(
                prefix,
                object : BleScanListener {
                    override fun scanStartFailed() {
                        onScanFinished("No se pudo iniciar la búsqueda BLE.")
                    }

                    override fun onPeripheralFound(
                        device: BluetoothDevice,
                        scanResult: ScanResult
                    ) {
                        val name = scanResult.scanRecord?.deviceName
                            ?: device.name
                            ?: return

                        val serviceUuid = scanResult.scanRecord
                            ?.serviceUuids
                            ?.firstOrNull()
                            ?.uuid
                            ?.toString()

                        discoveredDevices[device.address] = ProvisioningDevice(
                            name = name,
                            address = device.address,
                            bluetoothDevice = device,
                            serviceUuid = serviceUuid
                        )

                        onDevicesFound(discoveredDevices.values.toList())
                    }

                    override fun scanCompleted() {
                        onScanFinished("Búsqueda finalizada.")
                    }

                    override fun onFailure(exception: Exception) {
                        onScanFinished(
                            exception.localizedMessage ?: "Error durante la búsqueda BLE."
                        )
                    }
                }
            )
        } catch (e: SecurityException) {
            onScanFinished("Permiso de escaneo BLE denegado: ${e.localizedMessage ?: ""}")
        }
    }

    fun stopScan() {
        provisionManager.stopBleScan()
    }

    fun getDevice(address: String): ProvisioningDevice? = discoveredDevices[address]

    fun connectDevice(
        address: String,
        securityType: ESPConstants.SecurityType = ESPConstants.SecurityType.SECURITY_1
    ): Boolean {
        val device = getDevice(address) ?: return false

        prepareDevice(securityType)
        _connectionState.value = BleConnectionState.CONNECTING

        espDevice?.connectBLEDevice(
            device.bluetoothDevice,
            device.serviceUuid
        )
        return true
    }

    fun initSession(
        userName: String = "wifiprov",
        proofOfPossession: String = "abcd1234",
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val device = espDevice
        if (device == null) {
            onError("Dispositivo ESP32 no inicializado.")
            return
        }

        device.userName = userName
        device.proofOfPossession = proofOfPossession

        device.initSession(object : ResponseListener {
            override fun onSuccess(returnData: ByteArray?) {
                _connectionState.value = BleConnectionState.SESSION_READY
                onSuccess()
            }

            override fun onFailure(e: Exception) {
                val msg = e.localizedMessage ?: "Falló el establecimiento de sesión SECURITY_2."
                _lastMessage.value = msg
                _connectionState.value = BleConnectionState.ERROR
                onError(msg)
            }
        })
    }

    fun provisionWifi(
        ssid: String,
        password: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val device = espDevice
        if (device == null) {
            onError("No hay dispositivo conectado para aprovisionar.")
            return
        }

        if (_connectionState.value != BleConnectionState.SESSION_READY) {
            onError("La sesión segura todavía no está preparada.")
            return
        }
        _connectionState.value = BleConnectionState.PROVISIONING

        device.provision(ssid, password, object : ProvisionListener {
            override fun createSessionFailed(e: Exception) {
                val msg = e.localizedMessage ?: "Error al crear sesión de aprovisionamiento."
                _lastMessage.value = msg
                _connectionState.value = BleConnectionState.ERROR
                onError(msg)
            }

            override fun wifiConfigSent() {
                _lastMessage.value = "Credenciales Wi-Fi enviadas..."
            }

            override fun wifiConfigFailed(e: Exception) {
                val msg = e.localizedMessage ?: "Error al enviar configuración Wi-Fi."
                _lastMessage.value = msg
                _connectionState.value = BleConnectionState.ERROR
                onError(msg)
            }

            override fun wifiConfigApplied() {
                _lastMessage.value = "Aplicando configuración Wi-Fi en el ESP32..."
            }

            override fun wifiConfigApplyFailed(
                exception: Exception?
            ) {
                val msg = exception?.localizedMessage
                    ?: "El ESP32 no pudo aplicar la configuración Wi-Fi."

                _lastMessage.value = msg
                _connectionState.value = BleConnectionState.ERROR

                onError(msg)
            }

            override fun provisioningFailedFromDevice(failureReason: ESPConstants.ProvisionFailureReason) {
                val msg = when (failureReason) {
                    ESPConstants.ProvisionFailureReason.AUTH_FAILED -> "Contraseña Wi-Fi incorrecta."
                    ESPConstants.ProvisionFailureReason.NETWORK_NOT_FOUND -> "Red Wi-Fi no encontrada."
                    else -> "Error en el dispositivo durante el aprovisionamiento."
                }
                _lastMessage.value = msg
                _connectionState.value = BleConnectionState.ERROR
                onError(msg)
            }

            override fun deviceProvisioningSuccess() {
                _lastMessage.value = "ESP32 conectado a Wi-Fi correctamente."
                _connectionState.value = BleConnectionState.PROVISIONED
                onSuccess()
            }

            override fun onProvisioningFailed(e: Exception) {
                val msg = e.localizedMessage ?: "Falló el aprovisionamiento."
                _lastMessage.value = msg
                _connectionState.value = BleConnectionState.ERROR
                onError(msg)
            }
        })
    }

    fun disconnectDevice() {
        espDevice?.disconnectDevice()
        _connectionState.value = BleConnectionState.DISCONNECTED
    }
}
