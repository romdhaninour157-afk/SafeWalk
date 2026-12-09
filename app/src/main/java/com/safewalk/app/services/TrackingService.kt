package com.safewalk.app.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.safewalk.app.models.Journey
import com.safewalk.app.notifications.NotificationHelper
import com.safewalk.app.repositories.JourneyRepository
import com.safewalk.app.utils.DetectionSensitivity
import com.safewalk.app.utils.DistanceTracker
import com.safewalk.app.utils.MovementDetector
import com.safewalk.app.utils.MovementPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service (type "location") that tracks the active journey and watches the accelerometer.
 * It is started only while the app is visible and location permission is granted,
 * so the app does not need the background-location permission.
 * It stops when the journey ends, on logout, or if permission is lost.
 * Raw accelerometer values are analysed in memory and never stored or sent.
 */
class TrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository by lazy { JourneyRepository() }
    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var sensorManager: SensorManager

    private var locationCallback: LocationCallback? = null
    private var journeyId: String? = null
    private var tracker = DistanceTracker()

    private val detector = MovementDetector()
    private var accelerometerListener: SensorEventListener? = null

    private var startLocationSaved = false
    private var startSaveAttempts = 0
    private var startSaveInFlight = false

    private var saveInFlight = false
    private var lastSavedDistance = 0.0
    private var lastSaveTimeMs = 0L

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // startForegroundService() requires startForeground() to be called quickly
        if (!enterForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }

        val startIntent = intent
        val id = startIntent?.getStringExtra(EXTRA_JOURNEY_ID)
        if (startIntent == null || id == null || !hasFineLocationPermission()) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Already tracking this journey: only refresh the detection settings (sensitivity may have changed)
        if (id == journeyId && locationCallback != null) {
            configureDetection()
            return START_NOT_STICKY
        }

        stopLocationUpdates()
        journeyId = id
        tracker = DistanceTracker(startIntent.getDoubleExtra(EXTRA_INITIAL_DISTANCE, 0.0))
        startLocationSaved = startIntent.getBooleanExtra(EXTRA_HAS_START_LOCATION, false)
        startSaveAttempts = 0
        lastSavedDistance = tracker.totalMeters
        lastSaveTimeMs = SystemClock.elapsedRealtime()
        TrackingStore.begin(id, tracker.totalMeters)

        if (!startLocationUpdates()) {
            stopSelf()
            return START_NOT_STICKY
        }
        configureDetection()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopLocationUpdates()
        stopAccelerometer()
        MovementAlertCenter.setDetectionStatus(DetectionStatus.OFF)
        serviceScope.cancel()
        TrackingStore.reset()
        super.onDestroy()
    }

    private fun enterForeground(): Boolean = try {
        val notification = NotificationHelper.buildTrackingNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.TRACKING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NotificationHelper.TRACKING_NOTIFICATION_ID, notification)
        }
        true
    } catch (e: Exception) {
        false
    }

    // ---------- Accelerometer / movement detection ----------

    private fun configureDetection() {
        val sensitivity = DetectionSensitivity.fromLevel(MovementPrefs.getLevel(this))
        if (sensitivity == null) {
            stopAccelerometer()
            MovementAlertCenter.setDetectionStatus(DetectionStatus.OFF)
            return
        }
        detector.sensitivity = sensitivity
        if (accelerometerListener != null) {
            MovementAlertCenter.setDetectionStatus(DetectionStatus.ACTIVE)
            return
        }

        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor == null) {
            MovementAlertCenter.setDetectionStatus(DetectionStatus.NO_SENSOR)
            return
        }

        detector.reset()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val candidate = detector.onSample(
                    timeMs = event.timestamp / 1_000_000L,
                    x = event.values[0],
                    y = event.values[1],
                    z = event.values[2]
                )
                if (candidate != null) {
                    MovementAlertCenter.start(applicationContext)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val registered = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        if (registered) {
            accelerometerListener = listener
            MovementAlertCenter.setDetectionStatus(DetectionStatus.ACTIVE)
        } else {
            MovementAlertCenter.setDetectionStatus(DetectionStatus.NO_SENSOR)
        }
    }

    private fun stopAccelerometer() {
        accelerometerListener?.let { sensorManager.unregisterListener(it) }
        accelerometerListener = null
    }

    // ---------- GPS ----------

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates(): Boolean {
        if (!hasFineLocationPermission()) return false
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
            .setMinUpdateIntervalMillis(MIN_UPDATE_INTERVAL_MS)
            .setMinUpdateDistanceMeters(2f)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { handleLocation(it) }
            }

            override fun onLocationAvailability(availability: LocationAvailability) {
                TrackingStore.setGpsAvailable(availability.isLocationAvailable)
            }
        }
        return try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            locationCallback = callback
            true
        } catch (e: SecurityException) {
            false
        }
    }

    private fun stopLocationUpdates() {
        locationCallback?.let { fusedClient.removeLocationUpdates(it) }
        locationCallback = null
    }

    private fun handleLocation(location: Location) {
        val id = journeyId ?: return
        val accuracy = if (location.hasAccuracy()) location.accuracy else 0f
        val accepted = tracker.accept(
            lat = location.latitude,
            lng = location.longitude,
            accuracyM = accuracy.toDouble(),
            timeMs = location.elapsedRealtimeNanos / 1_000_000L
        )
        TrackingStore.update(tracker.totalMeters, location.latitude, location.longitude, accuracy, accepted)

        if (accepted && !startLocationSaved) {
            saveStartLocation(id, location.latitude, location.longitude)
        }
        saveDistanceIfNeeded(id)
    }

    // The start point is written once. Max 3 attempts, so a failing network never causes a retry storm.
    private fun saveStartLocation(id: String, lat: Double, lng: Double) {
        if (startSaveInFlight || startSaveAttempts >= MAX_START_SAVE_ATTEMPTS) return
        startSaveInFlight = true
        startSaveAttempts++
        serviceScope.launch {
            try {
                repository.saveStartLocation(id, lat, lng)
                startLocationSaved = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Will be retried on a later fix (max attempts reached = we give up silently)
            } finally {
                startSaveInFlight = false
            }
        }
    }

    // Saves the distance at most every 30 s and only when it grew by 10 m or more
    private fun saveDistanceIfNeeded(id: String) {
        val now = SystemClock.elapsedRealtime()
        val distance = tracker.totalMeters
        if (saveInFlight) return
        if (now - lastSaveTimeMs < SAVE_INTERVAL_MS) return
        if (distance - lastSavedDistance < MIN_SAVE_DELTA_M) return

        saveInFlight = true
        lastSaveTimeMs = now
        serviceScope.launch {
            try {
                repository.updateDistance(id, distance)
                lastSavedDistance = distance
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not critical: the next save (or End journey) writes the latest value
            } finally {
                saveInFlight = false
            }
        }
    }

    private fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        private const val EXTRA_JOURNEY_ID = "extra_journey_id"
        private const val EXTRA_INITIAL_DISTANCE = "extra_initial_distance"
        private const val EXTRA_HAS_START_LOCATION = "extra_has_start_location"

        private const val UPDATE_INTERVAL_MS = 5_000L
        private const val MIN_UPDATE_INTERVAL_MS = 2_000L
        private const val SAVE_INTERVAL_MS = 30_000L
        private const val MIN_SAVE_DELTA_M = 10.0
        private const val MAX_START_SAVE_ATTEMPTS = 3

        fun start(context: Context, journey: Journey) {
            val intent = Intent(context, TrackingService::class.java)
                .putExtra(EXTRA_JOURNEY_ID, journey.id)
                .putExtra(EXTRA_INITIAL_DISTANCE, journey.distanceMeters)
                .putExtra(EXTRA_HAS_START_LOCATION, journey.hasStartLocation)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                // Android refused to start it right now (for example app not visible): safe to ignore
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TrackingService::class.java))
        }
    }
}