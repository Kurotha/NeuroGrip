package com.example.neurogrip.data

import com.example.neurogrip.model.Device
import kotlinx.coroutines.flow.Flow

interface DevicesRepository {
    fun observeDevices(): Flow<List<Device>>

    fun registerProvisionedDevice(
        id: String,
        name: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    )
}
