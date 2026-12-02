package com.keeperduel.app

import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PermissionState
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.PluginMethod
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy

// Bluetooth / Wi-Fi Direct match link (no internet, no hotspot needed).
// JS side: Capacitor.Plugins.NearbyPlugin.start({name}) / send({data}) / stop()
// Events come back on the "nearby" channel: {event: found|connected|disconnected|message, id, data}
@CapacitorPlugin(
    name = "NearbyPlugin",
    permissions = [
        Permission(
            alias = "nearby",
            strings = [
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.BLUETOOTH_ADVERTISE",
                "android.permission.BLUETOOTH_CONNECT",
                "android.permission.BLUETOOTH_SCAN",
                "android.permission.NEARBY_WIFI_DEVICES"
            ]
        )
    ]
)
class NearbyPlugin : Plugin() {

    private val client by lazy { Nearby.getConnectionsClient(context) }
    private val serviceId = "com.keeperduel.app.match"
    private val connected = mutableSetOf<String>()
    private var myName = "Player"

    @PluginMethod
    fun start(call: PluginCall) {
        if (getPermissionState("nearby") != PermissionState.GRANTED) {
            requestPermissionForAlias("nearby", call, "permsCallback")
            return
        }
        startInternal(call)
    }

    @PermissionCallback
    private fun permsCallback(call: PluginCall) {
        if (getPermissionState("nearby") == PermissionState.GRANTED) {
            startInternal(call)
        } else {
            call.reject("permission denied")
        }
    }

    private fun startInternal(call: PluginCall) {
        myName = call.getString("name", "Player") ?: "Player"
        val advOpts = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        client.startAdvertising(myName, serviceId, lifecycle, advOpts)
            .addOnSuccessListener {
                val discOpts = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
                client.startDiscovery(serviceId, discovery, discOpts)
                    .addOnSuccessListener { call.resolve() }
                    .addOnFailureListener { call.reject("discovery failed: ${it.message}") }
            }
            .addOnFailureListener { call.reject("advertising failed: ${it.message}") }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            client.requestConnection(myName, endpointId, lifecycle)
                .addOnFailureListener { emit("error", endpointId, it.message ?: "request failed") }
            emit("found", endpointId)
        }

        override fun onEndpointLost(endpointId: String) {
            emit("lost", endpointId)
        }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // Auto-accept: every phone in the match is trusted (same game, same serviceId).
            client.acceptConnection(endpointId, payloads)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                connected.add(endpointId)
                emit("connected", endpointId)
            } else {
                emit("error", endpointId, "connection failed: ${result.status.statusCode}")
            }
        }

        override fun onDisconnected(endpointId: String) {
            connected.remove(endpointId)
            emit("disconnected", endpointId)
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val text = String(bytes, Charsets.UTF_8)
            val ev = JSObject()
            ev.put("event", "message")
            ev.put("id", endpointId)
            ev.put("data", text)
            notifyListeners("nearby", ev)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {}
    }

    @PluginMethod
    fun send(call: PluginCall) {
        val data = call.getString("data")
        if (data == null) {
            call.reject("no data")
            return
        }
        if (connected.isNotEmpty()) {
            client.sendPayload(connected.toList(), Payload.fromBytes(data.toByteArray(Charsets.UTF_8)))
        }
        call.resolve()
    }

    @PluginMethod
    fun stop(call: PluginCall) {
        client.stopAllEndpoints()
        client.stopAdvertising()
        client.stopDiscovery()
        connected.clear()
        call.resolve()
    }

    private fun emit(event: String, id: String, data: String? = null) {
        val ev = JSObject()
        ev.put("event", event)
        ev.put("id", id)
        if (data != null) ev.put("data", data)
        notifyListeners("nearby", ev)
    }
}
