package com.example.neurogrip.data

import com.example.neurogrip.model.ConnectionStatus
import com.example.neurogrip.model.Device
import com.example.neurogrip.model.SensorReading
import com.google.firebase.database.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class FirebaseDeviceRepository : DevicesRepository {

    private val database = FirebaseDatabase.getInstance()
        .getReference("devices")

    override fun registerProvisionedDevice(
        id: String,
        name: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val updates = mapOf<String, Any>(
            "id" to id,
            "name" to name,
            "connection" to ConnectionStatus.DISCONNECTED.name
        )

        database.child(id)
            .updateChildren(updates)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { exception ->
                onError(exception.localizedMessage ?: "No se pudo vincular el dispositivo en la base de datos.")
            }
    }



    override fun observeDevices(): Flow<List<Device>> = callbackFlow {

        val listener = object : ValueEventListener {

            override fun onDataChange(snapshot: DataSnapshot) {

                val devices = snapshot.children.mapNotNull { child ->

                    val id = child.child("id")
                        .getValue(String::class.java)
                        ?: child.key
                        ?: return@mapNotNull null

                    val name = child.child("name")
                        .getValue(String::class.java)
                        ?: "Dispositivo sin nombre"

                    val connection = when (
                        child.child("connection")
                            .getValue(String::class.java)
                    ) {
                        "CONNECTED" -> ConnectionStatus.CONNECTED
                        else -> ConnectionStatus.DISCONNECTED
                    }

                    val readingSnapshot = child.child("currentReading")

                    val reading = if (readingSnapshot.exists()) {

                        SensorReading(
                            timestamp = readingSnapshot.child("timestamp")
                                .getValue(Long::class.java) ?: 0L,

                            fsr = readingSnapshot.child("fsr")
                                .getValue(Int::class.java) ?: 0,

                            accelX = readingSnapshot.child("accelX")
                                .getValue(Int::class.java) ?: 0,

                            accelY = readingSnapshot.child("accelY")
                                .getValue(Int::class.java) ?: 0,

                            accelZ = readingSnapshot.child("accelZ")
                                .getValue(Int::class.java) ?: 0,

                            gyroX = readingSnapshot.child("gyroX")
                                .getValue(Int::class.java) ?: 0,

                            gyroY = readingSnapshot.child("gyroY")
                                .getValue(Int::class.java) ?: 0,

                            gyroZ = readingSnapshot.child("gyroZ")
                                .getValue(Int::class.java) ?: 0
                        )

                    } else {
                        null
                    }

                    Device(
                        id = id,
                        name = name,
                        connection = connection,
                        currentReading = reading
                    )
                }

                trySend(devices)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }

        database.addValueEventListener(listener)

        awaitClose {
            database.removeEventListener(listener)
        }
    }
}