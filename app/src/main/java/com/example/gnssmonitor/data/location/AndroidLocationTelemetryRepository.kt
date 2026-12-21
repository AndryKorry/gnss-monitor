package com.example.gnssmonitor.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.gnssmonitor.data.telephony.AndroidCellularRepository
import com.example.gnssmonitor.domain.model.*
import com.example.gnssmonitor.domain.repository.LocationTelemetryRepository
import com.example.gnssmonitor.domain.usecase.SpoofingDetector
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AndroidLocationTelemetryRepository(
    private val context: Context
) : LocationTelemetryRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val cellularRepository = AndroidCellularRepository(context)
    private val spoofingDetector = SpoofingDetector()

    private val _telemetryState = MutableStateFlow(
        LocationTelemetryState(
            hasFinePermission = hasFineLocationPermission(),
            isGpsEnabled = isGpsProviderEnabled(),
            cellular = cellularRepository.cellularState.value
        )
    )
    override val telemetryState: StateFlow<LocationTelemetryState> = _telemetryState.asStateFlow()

    private var gpsLocationListener: LocationListener? = null
    private var gnssStatusCallback: GnssStatus.Callback? = null
    private var fusedLocationCallback: LocationCallback? = null
    private var isRunning = false

    init {
        repoScope.launch {
            cellularRepository.cellularState.collect { cellState ->
                _telemetryState.update { current ->
                    val updated = current.copy(cellular = cellState)
                    updated.copy(
                        spoofingResult = spoofingDetector.evaluate(
                            telemetry = updated,
                            updateGps = false,
                            updateGnss = false,
                            updateCell = true
                        )
                    )
                }
            }
        }
    }

    override fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun isGpsProviderEnabled(): Boolean {
        return runCatching {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
    }

    override fun refreshStatus() {
        cellularRepository.refresh()
        _telemetryState.update { current ->
            val updated = current.copy(
                hasFinePermission = hasFineLocationPermission(),
                isGpsEnabled = isGpsProviderEnabled(),
                cellular = cellularRepository.cellularState.value
            )
            updated.copy(
                spoofingResult = spoofingDetector.evaluate(
                    telemetry = updated,
                    updateGps = false,
                    updateGnss = false,
                    updateCell = false
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    override fun startUpdates(intervalMs: Long, minDistanceMeters: Float) {
        val granted = hasFineLocationPermission()
        val gpsOn = isGpsProviderEnabled()

        _telemetryState.update { current ->
            val updated = current.copy(
                hasFinePermission = granted,
                isGpsEnabled = gpsOn,
                cellular = cellularRepository.cellularState.value,
                errorMessage = if (!granted) "ACCESS_FINE_LOCATION permission not granted" else null
            )
            updated.copy(
                spoofingResult = spoofingDetector.evaluate(
                    telemetry = updated,
                    updateGps = false,
                    updateGnss = false,
                    updateCell = false
                )
            )
        }

        if (!granted) {
            cellularRepository.refresh()
            return
        }
        cellularRepository.startUpdates()
        if (isRunning) {
            if (gpsLocationListener == null && isGpsProviderEnabled()) {
                startGpsProvider(intervalMs, minDistanceMeters)
            }
            return
        }
        isRunning = true

        startGpsProvider(intervalMs, minDistanceMeters)
        startGnssStatusCallback()
        startFusedLocationProvider(intervalMs)
    }

    @SuppressLint("MissingPermission")
    private fun startGpsProvider(intervalMs: Long, minDistanceMeters: Float) {
        if (!isGpsProviderEnabled()) {
            _telemetryState.update { current ->
                val updated = current.copy(errorMessage = "GPS_PROVIDER is disabled in settings")
                updated.copy(
                    spoofingResult = spoofingDetector.evaluate(
                        telemetry = updated,
                        updateGps = false,
                        updateGnss = false,
                        updateCell = false
                    )
                )
            }
            return
        }

        val listener = LocationListener { location ->
            _telemetryState.update { current ->
                val updated = current.copy(
                    isGpsEnabled = true,
                    gpsFix = location.toFixSnapshot(fallbackProvider = LocationManager.GPS_PROVIDER),
                    errorMessage = null
                )
                updated.copy(
                    spoofingResult = spoofingDetector.evaluate(
                        telemetry = updated,
                        updateGps = true,
                        updateGnss = false,
                        updateCell = false
                    )
                )
            }
        }

        gpsLocationListener = listener
        locationManager.requestLocationUpdates(
            LocationManager.GPS_PROVIDER,
            intervalMs,
            minDistanceMeters,
            listener,
            Looper.getMainLooper()
        )
    }

    @SuppressLint("MissingPermission")
    private fun startGnssStatusCallback() {
        val callback = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                val visible = status.satelliteCount
                var used = 0
                var cn0Sum = 0f
                var cn0Max = 0f
                var cn0Samples = 0
                val constellations = mutableMapOf<Int, Int>()
                val satelliteList = ArrayList<SatelliteInfo>(visible)

                for (i in 0 until visible) {
                    val isUsed = status.usedInFix(i)
                    if (isUsed) {
                        used++
                    }

                    val cn0 = status.getCn0DbHz(i)
                    if (cn0 > 0f) {
                        cn0Sum += cn0
                        if (cn0 > cn0Max) cn0Max = cn0
                        cn0Samples++
                    }

                    val constellation = status.getConstellationType(i)
                    constellations[constellation] = (constellations[constellation] ?: 0) + 1

                    val freqMhz = if (status.hasCarrierFrequencyHz(i)) {
                        status.getCarrierFrequencyHz(i) / 1_000_000f
                    } else {
                        null
                    }

                    satelliteList.add(
                        SatelliteInfo(
                            constellationType = constellation,
                            svid = status.getSvid(i),
                            cn0DbHz = cn0,
                            elevationDeg = status.getElevationDegrees(i),
                            azimuthDeg = status.getAzimuthDegrees(i),
                            usedInFix = isUsed,
                            hasEphemeris = status.hasEphemerisData(i),
                            hasAlmanac = status.hasAlmanacData(i),
                            carrierFrequencyMhz = freqMhz
                        )
                    )
                }

                val sortedSatellites = satelliteList.sortedWith(
                    compareByDescending<SatelliteInfo> { it.usedInFix }
                        .thenByDescending { it.cn0DbHz }
                )

                val avgCn0 = if (cn0Samples > 0) cn0Sum / cn0Samples else 0f

                _telemetryState.update { current ->
                    val updated = current.copy(
                        gnss = GnssSnapshot(
                            visibleSatellites = visible,
                            usedInFixSatellites = used,
                            avgCn0DbHz = avgCn0,
                            maxCn0DbHz = cn0Max,
                            constellationCounts = constellations,
                            satellites = sortedSatellites
                        )
                    )
                    updated.copy(
                        spoofingResult = spoofingDetector.evaluate(
                            telemetry = updated,
                            updateGps = false,
                            updateGnss = true,
                            updateCell = false
                        )
                    )
                }
            }
        }

        gnssStatusCallback = callback
        locationManager.registerGnssStatusCallback(
            context.mainExecutor,
            callback
        )
    }

    @SuppressLint("MissingPermission")
    private fun startFusedLocationProvider(intervalMs: Long) {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(intervalMs / 2)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val last = result.lastLocation ?: return
                _telemetryState.update { current ->
                    val updated = current.copy(
                        fusedFix = last.toFixSnapshot(fallbackProvider = "fused"),
                        errorMessage = null
                    )
                    updated.copy(
                        spoofingResult = spoofingDetector.evaluate(
                            telemetry = updated,
                            updateGps = false,
                            updateGnss = false,
                            updateCell = false
                        )
                    )
                }
            }
        }

        fusedLocationCallback = callback
        fusedClient.requestLocationUpdates(
            request,
            callback,
            Looper.getMainLooper()
        )
    }

    override fun stopUpdates() {
        isRunning = false
        cellularRepository.stopUpdates()
        spoofingDetector.reset()

        gpsLocationListener?.let { locationManager.removeUpdates(it) }
        gpsLocationListener = null

        gnssStatusCallback?.let { locationManager.unregisterGnssStatusCallback(it) }
        gnssStatusCallback = null

        fusedLocationCallback?.let { fusedClient.removeLocationUpdates(it) }
        fusedLocationCallback = null
    }

    private fun Location.toFixSnapshot(fallbackProvider: String): FixSnapshot {
        return FixSnapshot(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = accuracy,
            speedMps = speed,
            bearingDeg = bearing,
            altitudeMeters = altitude,
            timestampMs = time,
            provider = provider ?: fallbackProvider,
            isMock = isMock
        )
    }
}