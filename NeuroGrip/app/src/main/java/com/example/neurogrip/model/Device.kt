package com.example.neurogrip.model

enum class ConnectionStatus{
    CONNECTED, DISCONNECTED
}

data class SensorReading(
    val timestamp: Long,

    val fsr: Int,

    val accelX: Int,
    val accelY: Int,
    val accelZ: Int,

    val gyroX: Int,
    val gyroY: Int,
    val gyroZ: Int
)
data class Device(
    val id : String,
    val name : String,
    val connection : ConnectionStatus,
    val currentReading: SensorReading ? = null
){
    val isConnected: Boolean
        get() = connection == ConnectionStatus.CONNECTED
    val hasReading : Boolean
        get() = currentReading != null
}