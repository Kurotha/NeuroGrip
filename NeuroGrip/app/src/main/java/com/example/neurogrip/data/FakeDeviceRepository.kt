package com.example.neurogrip.data
import com.example.neurogrip.model.ConnectionStatus
import com.example.neurogrip.model.Device
import com.example.neurogrip.model.SensorReading
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import com.example.neurogrip.data.DevicesRepository

class FakeDeviceRepository(
    private val intervalMillis: Long = 3_000L,
    private val nowMillis: () -> Long = {
        System.currentTimeMillis()
    }
) : DevicesRepository {
  init {
      require(intervalMillis > 0)
  }
    override fun observeDevices() : Flow<List<Device>> = flow{
        var previous = emptyList<Device>()
        var phase = 0
        while (currentCoroutineContext().isActive){
            previous = simulatedSnapshot(phase,previous, nowMillis())
            emit(previous)
            delay(intervalMillis)
            phase = (phase+1) %6
        }
    }

    override fun registerProvisionedDevice(
        id: String,
        name: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        onError(
            "El repositorio simulado no permite registrar dispositivos reales."
        )
    }
    private fun simulatedSnapshot(
        phase: Int,
        previous: List<Device>,
        now: Long
    ): List<Device> {

        return listOf(
            Device(
                id = "NG001",
                name = "NeuroGrip Demo",
                connection = ConnectionStatus.CONNECTED,
                currentReading = SensorReading(
                    timestamp = now,
                    fsr = (0..20).random(),

                    accelX = (-5000..5000).random(),
                    accelY = (-5000..5000).random(),
                    accelZ = (15000..17000).random(),

                    gyroX = (-1000..1000).random(),
                    gyroY = (-1000..1000).random(),
                    gyroZ = (-1000..1000).random()
                )
            )
        )
    }
}