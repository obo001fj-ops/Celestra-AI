package com.example.data.api

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.util.DeviceEcosystemEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * Network client for CELESTRA AI Universal Device Ecosystem (Version 3.0).
 *
 * Talks exclusively over verified HTTPS endpoints to:
 * - Authorized companion agents (`/command`, `/status`)
 * - Home Assistant Smart Home instances (`/api/`)
 * - Optional CELESTRA Ecosystem FastAPI Hub (`/register`, `/ai-command/{device_id}`, `/health`)
 */
class DeviceEcosystemClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    data class RemoteCallResult(
        val reachable: Boolean,
        val statusText: String,
        val responseBody: String = ""
    )

    data class SmartHomeCheckResult(
        val connected: Boolean,
        val service: String = "",
        val detail: String = ""
    )

    data class DiscoveredNetworkService(
        val serviceName: String,
        val serviceType: String,
        val hostAddress: String,
        val port: Int,
        val suggestedHttpsUrl: String
    )

    /**
     * Real Android NsdManager mDNS scan across common local companion & smart-home service types.
     * Uses only standard INTERNET permission; never fabricates devices if none are present.
     */
    suspend fun discoverAvailableServices(
        context: Context,
        timeoutMs: Long = 2200L
    ): List<DiscoveredNetworkService> = withContext(Dispatchers.IO) {
        val nsdManager = try {
            context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        } catch (_: Exception) {
            null
        } ?: return@withContext emptyList()

        val found = CopyOnWriteArrayList<DiscoveredNetworkService>()
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        val serviceTypes = listOf(
            "_celestra._tcp.",
            "_home-assistant._tcp.",
            "_http._tcp.",
            "_googlecast._tcp.",
            "_workstation._tcp."
        )

        for (svcType in serviceTypes) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String?) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                    val info = serviceInfo ?: return
                    try {
                        @Suppress("DEPRECATION")
                        nsdManager.resolveService(info, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(si: NsdServiceInfo?, errorCode: Int) {}
                            override fun onServiceResolved(resolved: NsdServiceInfo?) {
                                val r = resolved ?: return
                                val host = r.host?.hostAddress?.trim().orEmpty()
                                val port = r.port
                                val name = r.serviceName?.trim().orEmpty().ifBlank { "Unnamed Service" }
                                val type = r.serviceType?.trim().orEmpty().ifBlank { svcType }
                                if (host.isNotBlank() && found.none { it.hostAddress == host && it.port == port }) {
                                    val url = if (port in listOf(443, 8443)) {
                                        "https://$host:$port"
                                    } else {
                                        "https://$host"
                                    }
                                    found.add(
                                        DiscoveredNetworkService(
                                            serviceName = name,
                                            serviceType = type,
                                            hostAddress = host,
                                            port = port,
                                            suggestedHttpsUrl = url
                                        )
                                    )
                                }
                            }
                        })
                    } catch (_: Exception) {
                        val name = info.serviceName?.trim().orEmpty().ifBlank { "LAN Service" }
                        if (found.none { it.serviceName == name && it.serviceType == svcType }) {
                            found.add(
                                DiscoveredNetworkService(
                                    serviceName = name,
                                    serviceType = svcType,
                                    hostAddress = "",
                                    port = 0,
                                    suggestedHttpsUrl = ""
                                )
                            )
                        }
                    }
                }
                override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}
                override fun onDiscoveryStopped(serviceType: String?) {}
                override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            }
            try {
                nsdManager.discoverServices(svcType, NsdManager.PROTOCOL_DNS_SD, listener)
                listeners.add(listener)
            } catch (_: Exception) {
                // Device/emulator may restrict NSD on some builds; continue gracefully
            }
        }

        delay(timeoutMs)

        listeners.forEach { listener ->
            try {
                nsdManager.stopServiceDiscovery(listener)
            } catch (_: Exception) {
            }
        }

        found.toList()
    }

    suspend fun sendDeviceRequest(
        endpoint: String,
        token: String,
        route: String,
        payload: Map<String, String> = emptyMap()
    ): RemoteCallResult = withContext(Dispatchers.IO) {
        val validUrl = DeviceEcosystemEngine.validateHttpsEndpoint(endpoint)
        if (validUrl.isFailure) {
            return@withContext RemoteCallResult(
                reachable = false,
                statusText = "invalid_https_endpoint"
            )
        }
        if (token.isBlank()) {
            return@withContext RemoteCallResult(
                reachable = false,
                statusText = "awaiting companion agent (session token not provided)"
            )
        }

        val cleanRoute = if (route.startsWith("/")) route else "/$route"
        val targetUrl = validUrl.getOrThrow() + cleanRoute
        val jsonBody = JSONObject().apply {
            payload.forEach { (k, v) -> put(k, v) }
        }.toString()

        try {
            val request = Request.Builder()
                .url(targetUrl)
                .post(jsonBody.toRequestBody(jsonMediaType))
                .header("Authorization", "Bearer $token")
                .header("User-Agent", "CelestraEcosystem/3.0")
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(1200)
                if (response.isSuccessful) {
                    RemoteCallResult(
                        reachable = true,
                        statusText = "Companion responded (HTTP ${response.code})",
                        responseBody = body
                    )
                } else {
                    RemoteCallResult(
                        reachable = false,
                        statusText = "Companion returned HTTP ${response.code}",
                        responseBody = body
                    )
                }
            }
        } catch (_: Exception) {
            RemoteCallResult(
                reachable = false,
                statusText = "unavailable"
            )
        }
    }

    suspend fun checkSmartHomeConnection(
        baseUrl: String,
        accessToken: String
    ): SmartHomeCheckResult = withContext(Dispatchers.IO) {
        val validUrl = DeviceEcosystemEngine.validateSmartHomeUrl(baseUrl)
        if (validUrl.isFailure) {
            return@withContext SmartHomeCheckResult(
                connected = false,
                detail = "HTTPS required"
            )
        }
        if (accessToken.isBlank()) {
            return@withContext SmartHomeCheckResult(
                connected = false,
                detail = "Access token required"
            )
        }

        val apiUrl = validUrl.getOrThrow() + "/api/"
        try {
            val request = Request.Builder()
                .url(apiUrl)
                .get()
                .header("Authorization", "Bearer $accessToken")
                .header("User-Agent", "CelestraEcosystem/3.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    SmartHomeCheckResult(
                        connected = true,
                        service = "Home Assistant",
                        detail = "Connected to Home Assistant API (HTTP ${response.code})"
                    )
                } else {
                    SmartHomeCheckResult(
                        connected = false,
                        detail = "Home Assistant returned HTTP ${response.code}"
                    )
                }
            }
        } catch (e: Exception) {
            SmartHomeCheckResult(
                connected = false,
                detail = e.localizedMessage ?: "Smart Home endpoint unreachable"
            )
        }
    }

    suspend fun sendHubCommand(
        hubUrl: String,
        adminKey: String,
        deviceId: String,
        command: String
    ): RemoteCallResult = withContext(Dispatchers.IO) {
        val validHub = DeviceEcosystemEngine.validateHttpsEndpoint(hubUrl)
        if (validHub.isFailure || adminKey.isBlank()) {
            return@withContext RemoteCallResult(
                reachable = false,
                statusText = "Hub HTTPS URL or Admin Key missing"
            )
        }
        val payload = JSONObject().put("command", command).toString()
        try {
            val request = Request.Builder()
                .url(validHub.getOrThrow() + "/ai-command/$deviceId")
                .post(payload.toRequestBody(jsonMediaType))
                .header("X-Admin-Key", adminKey)
                .header("User-Agent", "CelestraEcosystem/3.0")
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(1200)
                if (response.isSuccessful) {
                    RemoteCallResult(
                        reachable = true,
                        statusText = "Hub dispatched '$command' (HTTP ${response.code})",
                        responseBody = body
                    )
                } else {
                    RemoteCallResult(
                        reachable = false,
                        statusText = "Hub returned HTTP ${response.code}",
                        responseBody = body
                    )
                }
            }
        } catch (_: Exception) {
            RemoteCallResult(
                reachable = false,
                statusText = "unavailable"
            )
        }
    }

    suspend fun checkHubHealth(hubUrl: String): RemoteCallResult = withContext(Dispatchers.IO) {
        val validHub = DeviceEcosystemEngine.validateHttpsEndpoint(hubUrl)
        if (validHub.isFailure) {
            return@withContext RemoteCallResult(
                reachable = false,
                statusText = "A valid HTTPS hub URL is required"
            )
        }
        try {
            val request = Request.Builder()
                .url(validHub.getOrThrow() + "/health")
                .get()
                .header("User-Agent", "CelestraEcosystem/3.0")
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(500)
                if (response.isSuccessful) {
                    RemoteCallResult(
                        reachable = true,
                        statusText = "Ecosystem Hub healthy (HTTP ${response.code})",
                        responseBody = body
                    )
                } else {
                    RemoteCallResult(
                        reachable = false,
                        statusText = "Ecosystem Hub returned HTTP ${response.code}",
                        responseBody = body
                    )
                }
            }
        } catch (_: Exception) {
            RemoteCallResult(
                reachable = false,
                statusText = "Hub unreachable"
            )
        }
    }
}
