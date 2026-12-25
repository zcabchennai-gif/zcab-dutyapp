package com.zcab.app.location

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.zcab.app.MainActivity
import kotlin.math.roundToInt

class LocationTrackingService : Service() {
    private lateinit var fused: FusedLocationProviderClient
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var activeTripId: String? = null
    private var activeGroupKey: String? = null
    private var callback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        fused = LocationServices.getFusedLocationProviderClient(this)
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Z-CAB live GPS", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val tripId = intent.getStringExtra(EXTRA_TRIP_ID).orEmpty()
                val student = intent.getStringExtra(EXTRA_STUDENT_NAME).orEmpty()
                if (tripId.isBlank() || !hasLocationPermission()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundNotice(student)
                beginTracking(tripId)
            }
            ACTION_START_GROUP -> {
                val groupKey = intent.getStringExtra(EXTRA_GROUP_KEY).orEmpty()
                val groupTitle = intent.getStringExtra(EXTRA_GROUP_TITLE).orEmpty()
                if (groupKey.isBlank() || !hasLocationPermission()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundNotice(groupTitle)
                beginGroupTracking(groupKey)
            }
            ACTION_STOP -> {
                stopUpdates()
                stopForegroundCompat()
                stopSelf()
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun startForegroundNotice(student: String) {
        val launch = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Z-CAB live trip tracking")
            .setContentText(if (student.isBlank()) "Sharing trip location with the assigned parent" else "Sharing location for $student")
            .setContentIntent(launch)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun beginTracking(tripId: String) {
        if (activeTripId == tripId && callback != null) return
        stopUpdates()
        activeTripId = tripId
        val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 12_000L)
            .setMinUpdateIntervalMillis(8_000L)
            .setMinUpdateDistanceMeters(25f)
            .build()
        val locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
                db.collection("trips").document(tripId).get()
                    .addOnSuccessListener { trip ->
                        val step = (trip.getLong("step") ?: 0L).toInt()
                        if (!trip.exists() || trip.getString("driverUid") != uid || step !in 1..2) {
                            stopUpdates()
                            stopForegroundCompat()
                            stopSelf()
                            return@addOnSuccessListener
                        }
                        val speed = if (location.hasSpeed()) ((location.speed * 3.6) * 10.0).roundToInt() / 10.0 else 0.0
                        val payload = mapOf(
                            "driverLat" to location.latitude,
                            "driverLng" to location.longitude,
                            "driverSpeedKmh" to speed,
                            "isTrackingLive" to true,
                            "locationUpdatedAt" to FieldValue.serverTimestamp()
                        )
                        db.collection("trips").document(tripId).update(payload)
                    }
            }
        }
        callback = locationCallback
        try {
            fused.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            stopSelf()
        }
    }

    private fun beginGroupTracking(groupKey: String) {
        stopUpdates()
        activeGroupKey = groupKey
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: run { stopSelf(); return }
        val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 12_000L)
            .setMinUpdateIntervalMillis(8_000L).setMinUpdateDistanceMeters(25f).build()
        val locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                db.collection("dutyGroupControls").whereEqualTo("driverUid", uid).get()
                    .addOnSuccessListener { groups ->
                        val nowMillis = System.currentTimeMillis()
                        val activeGroups = groups.documents.filter { group ->
                            val sharingIsTimed = group.getBoolean("liveShareActive") == true
                            val endMillis = group.getTimestamp("liveShareEndsAt")?.toDate()?.time
                                ?: group.getTimestamp("liveShareStartedAt")?.toDate()?.time?.plus(60L * 60L * 1000L)
                            val expired = sharingIsTimed && endMillis != null && endMillis <= nowMillis
                            if (expired) {
                                group.reference.update(mapOf(
                                    "liveShareActive" to false,
                                    "groupTripActive" to false,
                                    "groupTripUpdatedAt" to Timestamp.now()
                                ))
                            }
                            group.id == groupKey &&
                                group.getBoolean("enabled") == true &&
                                group.getBoolean("groupTripActive") == true &&
                                !expired
                        }
                        if (activeGroups.isEmpty()) {
                            stopUpdates()
                            stopForegroundCompat()
                            stopSelf()
                            return@addOnSuccessListener
                        }
                        val speed = if (location.hasSpeed()) ((location.speed * 3.6) * 10.0).roundToInt() / 10.0 else 0.0
                        activeGroups.forEach { group ->
                            group.reference.update(mapOf(
                                "driverLat" to location.latitude,
                                "driverLng" to location.longitude,
                                "driverSpeedKmh" to speed,
                                "groupLocationUpdatedAt" to FieldValue.serverTimestamp()
                            ))
                        }
                        // Keep Parent individual-trip cards in sync with the same authorized
                        // group GPS feed. Firestore rules already allow the assigned driver
                        // to update only GPS fields on their own active trips (steps 1–2).
                        db.collection("trips").whereEqualTo("driverUid", uid).get()
                            .addOnSuccessListener { trips ->
                                trips.documents.filter { trip ->
                                    trip.exists() && (trip.getLong("step") ?: 0L).toInt() in 1..2
                                }.forEach { trip ->
                                    trip.reference.update(mapOf(
                                        "driverLat" to location.latitude,
                                        "driverLng" to location.longitude,
                                        "driverSpeedKmh" to speed,
                                        "isTrackingLive" to true,
                                        "locationUpdatedAt" to FieldValue.serverTimestamp()
                                    ))
                                }
                            }
                    }
            }
        }
        callback = locationCallback
        try {
            // Publish the last known position immediately instead of waiting for the
            // first periodic GPS callback.
            fused.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    val speed = if (location.hasSpeed()) ((location.speed * 3.6) * 10.0).roundToInt() / 10.0 else 0.0
                    db.collection("dutyGroupControls").whereEqualTo("driverUid", uid).get()
                        .addOnSuccessListener { groups ->
                            groups.documents.filter {
                                it.id == groupKey && it.getBoolean("enabled") == true &&
                                    it.getBoolean("groupTripActive") == true
                            }
                                .forEach { group ->
                                    group.reference.update(mapOf(
                                        "driverLat" to location.latitude,
                                        "driverLng" to location.longitude,
                                        "driverSpeedKmh" to speed,
                                        "groupLocationUpdatedAt" to FieldValue.serverTimestamp()
                                    ))
                                }
                        }
                    db.collection("trips").whereEqualTo("driverUid", uid).get()
                        .addOnSuccessListener { trips ->
                            trips.documents.filter { (it.getLong("step") ?: 0L).toInt() in 1..2 }
                                .forEach { trip ->
                                    trip.reference.update(mapOf(
                                        "driverLat" to location.latitude,
                                        "driverLng" to location.longitude,
                                        "driverSpeedKmh" to speed,
                                        "isTrackingLive" to true,
                                        "locationUpdatedAt" to FieldValue.serverTimestamp()
                                    ))
                                }
                        }
                }
            }
            fused.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (_: SecurityException) { stopSelf() }
    }
    private fun stopUpdates() {
        callback?.let { fused.removeLocationUpdates(it) }
        callback = null
        activeTripId = null
        activeGroupKey = null
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else { @Suppress("DEPRECATION") stopForeground(true) }
    }

    override fun onDestroy() {
        stopUpdates()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.zcab.app.location.START"
        const val ACTION_STOP = "com.zcab.app.location.STOP"
        const val ACTION_START_GROUP = "com.zcab.app.location.START_GROUP"
        const val EXTRA_TRIP_ID = "trip_id"
        const val EXTRA_STUDENT_NAME = "student_name"
        const val EXTRA_GROUP_KEY = "group_key"
        const val EXTRA_GROUP_TITLE = "group_title"
        private const val CHANNEL_ID = "zcab_live_gps"
        private const val NOTIFICATION_ID = 731
    }
}
