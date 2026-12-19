package com.example.neurogrip.data.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

class BleDeviceScanner(
    context: Context
) {

    private val appContext = context.applicationContext

    private val bluetoothManager =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE)
                as BluetoothManager

    private val bluetoothAdapter = bluetoothManager.adapter

    private val handler = Handler(Looper.getMainLooper())

    private var scanning = false

    private var scanCallback: ScanCallback? = null

    private val discoveredDevices = mutableMapOf<String, String>()

    private fun hasPermissions(): Boolean {

        val permissions = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }

        return permissions.all {
            ContextCompat.checkSelfPermission(
                appContext,
                it
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(
        onDeviceFound: (List<String>) -> Unit,
        onScanFinished: () -> Unit
    ) {

        if (scanning || !hasPermissions()) {
            onScanFinished()
            return
        }

        val scanner = bluetoothAdapter?.bluetoothLeScanner

        if (scanner == null) {
            onScanFinished()
            return
        }

        discoveredDevices.clear()

        val callback = object : ScanCallback() {

            override fun onScanResult(
                callbackType: Int,
                result: ScanResult
            ) {

                val device = result.device

                val name = result.scanRecord?.deviceName
                    ?: device.name
                    ?: return

                val address = device.address

                discoveredDevices[address] = name

                onDeviceFound(
                    discoveredDevices.map {
                        "${it.value} (${it.key})"
                    }
                )
            }

            override fun onScanFailed(errorCode: Int) {
                stopScan()
                onScanFinished()
            }
        }

        scanCallback = callback
        scanning = true

        scanner.startScan(callback)

        handler.postDelayed({
            stopScan()
            onScanFinished()
        }, 10_000L)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {

        if (!scanning) return

        scanCallback?.let {
            bluetoothAdapter?.bluetoothLeScanner
                ?.stopScan(it)
        }

        scanning = false
        scanCallback = null
    }
}