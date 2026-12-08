package com.dicar.vehicle.data.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.dicar.vehicle.data.VehicleRepository
import com.dicar.vehicle.data.model.DataSourceType
import com.dicar.vehicle.data.model.VehicleState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.KeyStore
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.random.Random

data class RemoteUi(val origin: String = "", val paired: Boolean = false, val enabled: Boolean = false,
                    val link: String? = null, val identity: String? = null, val expires: String? = null,
                    val message: String = "", val shareGps: Boolean = false, val shareHardware: Boolean = false)

class RemoteConnector(context: Context, private val repository: VehicleRepository) {
    private val optionalData = RemoteOptionalData(context.applicationContext)
    private val prefs = context.getSharedPreferences("remote_private", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS).build()
    private val _ui = MutableStateFlow(RemoteUi())
    val ui = _ui.asStateFlow()
    @Volatile private var pairing: Pairing? = null
    @Volatile private var pairingGeneration = 0
    @Volatile private var beginning = false
    @Volatile private var confirming = false
    @Volatile private var rotating = false
    private var poll: Job? = null
    private var connection: Job? = null
    private var socket: WebSocket? = null
    private var active = false
    private data class Pairing(val origin: String, val id: String, val secret: String, val expiry: Instant, val link: String)
    private data class Association(val origin: String, val vehicle: String, val secret: String)

    init { refresh() }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("dicar_remote", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("dicar_remote", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun save(a: Association) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val plain = JSONObject().put("origin", a.origin).put("vehicle", a.vehicle).put("secret", a.secret).toString()
        val bytes = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("association", Base64.encodeToString(bytes, Base64.NO_WRAP)).commit())
    }

    private fun association(): Association? = runCatching {
        val bytes = Base64.decode(prefs.getString("association", null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        val json = JSONObject(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8))
        Association(json.getString("origin"), json.getString("vehicle"), json.getString("secret"))
    }.getOrNull()

    private fun refresh(message: String = "") {
        val a = association()
        _ui.value = RemoteUi(origin = a?.origin ?: "", paired = a != null,
            enabled = a != null && prefs.getBoolean("enabled", false), message = message,
            shareGps = prefs.getBoolean("share_gps", false), shareHardware = prefs.getBoolean("share_hardware", false))
    }

    private fun origin(input: String): String {
        val u = URI(input.trim())
        require(u.scheme == "https" && !u.host.isNullOrBlank() && u.userInfo == null &&
            (u.rawPath.isNullOrEmpty() || u.rawPath == "/") && u.rawQuery == null && u.rawFragment == null)
        return "https://" + u.host.lowercase() + if (u.port == -1) "" else ":${u.port}"
    }

    private fun request(url: String, method: String = "GET", secret: String? = null, json: String? = null): JSONObject {
        val b = Request.Builder().url(url)
        if (secret != null) b.header("Authorization", "Bearer $secret")
        if (method == "POST") b.post((json ?: "").toRequestBody(if (json == null) null else "application/json".toMediaType()))
        client.newCall(b.build()).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            return JSONObject(response.body?.string() ?: "{}")
        }
    }

    @Synchronized fun begin(input: String) {
        if (pairing != null || beginning || confirming || association() != null) return
        beginning = true
        val generation = ++pairingGeneration
        _ui.value = _ui.value.copy(message = "Connecting…")
        scope.launch {
            try {
                val host = origin(input)
                val discovery = request("$host/.well-known/dicar")
                val versions = discovery.getJSONArray("api_versions")
                require((0 until versions.length()).any { versions.getString(it) == "v1" })
                require(origin(discovery.getString("public_url")) == host)
                val j = request("$host/v1/pairings", "POST")
                val p = Pairing(host, j.getString("pairing_id"), j.getString("car_secret"),
                    Instant.parse(j.getString("expires_at")), j.getString("qr_uri"))
                if (generation != pairingGeneration) {
                    runCatching { request("$host/v1/pairings/${p.id}/cancel", "POST", p.secret) }
                    return@launch
                }
                pairing = p
                _ui.value = _ui.value.copy(origin = host, link = p.link, expires = p.expiry.toString(), identity = null, message = "")
                poll = scope.launch pollLoop@ {
                    try {
                        while (Instant.now().isBefore(p.expiry) && pairing === p) {
                            val status = request("$host/v1/pairings/${p.id}", secret = p.secret)
                            synchronized(this@RemoteConnector) {
                                if (pairing !== p) return@pollLoop
                                if (status.optString("state") == "claimed") {
                                    _ui.value = _ui.value.copy(identity = status.optString("claiming_identity"))
                                }
                            }
                            delay(2000)
                        }
                        if (pairing === p) { pairing = null; refresh("Pairing expired. Start again.") }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        synchronized(this@RemoteConnector) {
                            if (pairing === p) { pairing = null; refresh("Pairing status failed. Start again.") }
                        }
                    }
                }
            } catch (_: Exception) {
                if (generation == pairingGeneration) refresh("Discovery or pairing failed. Check the HTTPS origin and server.")
            } finally { beginning = false }
        }
    }

    @Synchronized fun approve() {
        val p = pairing ?: return
        if (_ui.value.identity.isNullOrBlank() || !Instant.now().isBefore(p.expiry)) return
        pairing = null
        confirming = true
        poll?.cancel()
        _ui.value = _ui.value.copy(link = null, identity = null, message = "Confirming…")
        scope.launch {
            try {
                val j = request("${p.origin}/v1/pairings/${p.id}/confirm", "POST", p.secret, "{}")
                save(Association(p.origin, j.getString("vehicle_id"), j.getString("device_credential")))
                prefs.edit().putBoolean("enabled", false).commit()
                refresh("Paired. Enable sharing to connect.")
            } catch (_: Exception) {
                refresh("Confirmation may have succeeded but the credential was lost. Pair again and remove any orphan vehicle from the owner client.")
            } finally { confirming = false }
        }
    }

    @Synchronized fun cancelPairing() {
        pairingGeneration++
        val p = pairing ?: return
        pairing = null
        poll?.cancel()
        refresh()
        scope.launch { runCatching { request("${p.origin}/v1/pairings/${p.id}/cancel", "POST", p.secret) } }
    }

    @Synchronized fun setEnabled(enabled: Boolean) {
        if (rotating || (enabled && association() == null)) return
        prefs.edit().putBoolean("enabled", enabled).commit()
        refresh()
        restart()
    }

    @Synchronized fun setOptionalSharing(gps: Boolean, enabled: Boolean) {
        prefs.edit().putBoolean(if (gps) "share_gps" else "share_hardware", enabled).commit()
        refresh()
        restart()
    }

    @Synchronized fun rotate() {
        if (rotating) return
        val a = association() ?: return
        setEnabled(false)
        rotating = true
        _ui.value = _ui.value.copy(message = "Rotating credential…")
        scope.launch {
            try {
                val j = request("${a.origin}/v1/device/rotate", "POST", a.secret)
                save(a.copy(secret = j.getString("device_credential")))
                refresh("Credential rotated. Enable sharing to reconnect.")
            } catch (_: Exception) {
                prefs.edit().remove("association").putBoolean("enabled", false).commit()
                refresh("Rotation may have succeeded but the new credential was lost. Pair again and remove any orphan vehicle in the owner client.")
            } finally { rotating = false }
        }
    }

    @Synchronized fun forget() {
        if (rotating) return
        setEnabled(false)
        prefs.edit().remove("association").putBoolean("share_gps", false).putBoolean("share_hardware", false).commit()
        refresh("Local association removed. Revoke the vehicle in the owner client.")
    }

    @Synchronized fun start() { active = true; restart() }
    @Synchronized fun stop() { active = false; connection?.cancel(); connection = null; socket?.cancel(); socket = null }

    @Synchronized private fun restart() {
        connection?.cancel()
        socket?.cancel()
        connection = null
        socket = null
        val a = association() ?: return
        if (!active || !prefs.getBoolean("enabled", false)) return
        connection = scope.launch {
            var backoff = 1000L
            while (isActive) {
                val supported = runCatching {
                    val discovery = request("${a.origin}/.well-known/dicar")
                    val caps = discovery.optJSONArray("capabilities") ?: JSONArray()
                    (0 until caps.length()).map { caps.optString(it) }.toSet()
                }.getOrDefault(emptySet())
                val closed = CompletableDeferred<Unit>()
                val writerScope = CoroutineScope(currentCoroutineContext())
                val req = Request.Builder().url(a.origin.replaceFirst("https://", "wss://") + "/v1/ws/car")
                    .header("Authorization", "Bearer ${a.secret}").build()
                val ws = client.newWebSocket(req, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        writerScope.launch {
                            try {
                                send(webSocket, "vehicle.capabilities", JSONObject().put("actions", JSONArray()).put("remote_enabled", false))
                                var lastState: VehicleState? = null
                                var lastSentAt = 0L
                                var heartbeatAt = 0L
                                var lastLocationPermission = optionalData.hasLocationPermission()
                                while (isActive && !closed.isCompleted) {
                                    val now = android.os.SystemClock.elapsedRealtime()
                                    val state = repository.observedState.value
                                    val fresh = state.source != null && state.timestamp > 0 &&
                                        System.currentTimeMillis() - state.timestamp in 0..30_000
                                    val locationPermission = optionalData.hasLocationPermission()
                                    val permissionChanged = locationPermission != lastLocationPermission
                                    val due = permissionChanged || lastState == null || now - lastSentAt >= 10_000 ||
                                        (now - lastSentAt >= 1_000 && importantChange(lastState, state))
                                    if ((fresh || permissionChanged || lastState == null) && due) {
                                        val payload = if (state.timestamp > 0) snapshot(state) else JSONObject().put("observed_at", Instant.now().toString())
                                        if ("gps_position" in supported && prefs.getBoolean("share_gps", false) && locationPermission)
                                            payload.put("gps_position", optionalData.gps() ?: JSONObject.NULL)
                                        if ("hardware_info" in supported && prefs.getBoolean("share_hardware", false))
                                            payload.put("hardware_info", runCatching { optionalData.hardware() }.getOrNull() ?: JSONObject.NULL)
                                        synchronized(this@RemoteConnector) {
                                            if (socket === webSocket && prefs.getBoolean("enabled", false)) send(webSocket, "vehicle.state", payload)
                                        }
                                        lastLocationPermission = locationPermission
                                        lastState = state
                                        lastSentAt = now
                                    }
                                    if (heartbeatAt == 0L || now - heartbeatAt >= 10_000) {
                                        send(webSocket, "heartbeat", JSONObject())
                                        heartbeatAt = now
                                    }
                                    delay(250)
                                }
                            } catch (_: Exception) { webSocket.cancel() }
                        }
                    }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { closed.complete(Unit) }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.complete(Unit) }
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, null) }
                })
                socket = ws
                try { closed.await() } finally { closed.complete(Unit); ws.cancel() }
                delay(backoff + Random.nextLong(0, backoff / 4 + 1))
                backoff = (backoff * 2).coerceAtMost(60_000)
            }
        }
    }

    private fun send(ws: WebSocket, type: String, payload: JSONObject) {
        check(ws.send(JSONObject().put("version", 1).put("type", type).put("message_id", UUID.randomUUID().toString())
            .put("timestamp", Instant.now().toString()).put("payload", payload).toString()))
    }

}

internal fun snapshot(s: VehicleState): JSONObject {
        val source = when (s.source) {
            DataSourceType.BYD_AUTO -> "byd_auto"
            DataSourceType.DI_PLUS -> "di_plus"
            DataSourceType.MOCK -> "mock"
            null -> return JSONObject().put("observed_at", Instant.ofEpochMilli(s.timestamp).toString())
        }
        val j = JSONObject().put("observed_at", Instant.ofEpochMilli(s.timestamp).toString())
            .put("source", source).put("quality", JSONObject())
        fun number(name: String, value: Number?) {
            if (value != null && value.toDouble().isFinite()) j.put(name, value)
        }
        number("engine_rpm", s.engineRpm)
        number("motor_rpm_front", s.motorRpmFront)
        number("motor_rpm_rear", s.motorRpmRear)
        number("power_kw", s.power)
        number("motor_power_kw", s.motorPower)
        number("engine_power_kw", s.enginePower)
        number("soc_percent", s.soc)
        number("battery_temp_max_c", s.batteryTempMax)
        number("battery_temp_min_c", s.batteryTempMin)
        number("battery_temp_avg_c", s.batteryTempAvg)
        number("battery_voltage_v", s.batteryVoltage)
        number("cell_voltage_max_v", s.cellVoltageMax)
        number("cell_voltage_min_v", s.cellVoltageMin)
        number("electric_range_km", s.remainRangeElec)
        number("battery_current_a", s.batteryCurrent)
        number("fuel_range_km", s.remainRangeFuel)
        number("fuel_percent", s.fuelPercent)
        number("voltage_12v", s.voltage12V)
        number("inside_temp_c", s.insideTemp)
        number("outside_temp_c", s.outsideTemp)
        number("passenger_target_c", s.acTempPassenger)
        number("fan_level", s.acFanLevel)
        number("odometer_km", s.totalMileage)
        number("driver_target_c", s.acTempDriver)
        s.chargeGunConnected?.let { j.put("charge_connector_connected", it) }
        s.acOn?.let { j.put("climate_on", it) }
        s.acAuto?.let { j.put("climate_auto", it) }
        // Per-field freshness is unavailable; never expose speed or gear as fresh safety data.
        return j
    }
