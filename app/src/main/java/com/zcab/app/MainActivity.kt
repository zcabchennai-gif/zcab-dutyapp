package com.zcab.app

import android.Manifest
import android.content.Intent
import android.provider.ContactsContract
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.AlertDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ActivityCompat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.ContextCompat
import com.zcab.app.location.LocationTrackingService
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class MainActivity : ComponentActivity() {
    private val gold = Color.rgb(5, 150, 105) // Z-CAB emerald accent (#059669)
    private val ink: Int get() = if (composeNightMode) Color.rgb(235, 245, 239) else Color.rgb(6, 40, 30)
    private val background: Int get() = if (composeNightMode) Color.rgb(11, 21, 17) else Color.rgb(240, 253, 244)
    private val panel: Int get() = if (composeNightMode) Color.rgb(23, 37, 30) else Color.WHITE
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private lateinit var body: LinearLayout
    private var desktopMode = false
    private var currentWorkspace: String? = null
    private var currentDutyGroupKey: String? = null
    private var currentDutyGroupTitle: String = ""
    private var currentRole = "pending"
    private var currentName = ""
    private var currentDriverId = ""
    private var composeUsers by mutableStateOf<List<ZCabUserItem>>(emptyList())
    private var composeTrips by mutableStateOf<List<ZCabTripItem>>(emptyList())
    private var composeParentDuties by mutableStateOf<List<ZCabParentDutyItem>>(emptyList())
    private var composeParentTripUpdates by mutableStateOf<List<ZCabParentTripUpdate>>(emptyList())
    private var composeDutyOn by mutableStateOf(false)
    private var composeNightMode by mutableStateOf(false)
    private var composeAssignedDutyGroups by mutableStateOf<List<ZCabDutyGroupItem>>(emptyList())
    private var assignedDutyGroupsListener: ListenerRegistration? = null
    private var tripListener: ListenerRegistration? = null
    private var usersListener: ListenerRegistration? = null
    private var approvalsListener: ListenerRegistration? = null
    private var groupStudentsListener: ListenerRegistration? = null
    private val dutyGroupStudentCountListeners = mutableMapOf<String, ListenerRegistration>()
    private val dutyGroupStudentCounts = mutableMapOf<String, Int>()
    private val studentRosterListeners = mutableListOf<ListenerRegistration>()
    private val adminWorkspaceListeners = mutableListOf<ListenerRegistration>()
    private var pendingGpsTripId: String? = null
    private var pendingGpsStudentName: String = ""
    private var pendingGpsGroupKey: String? = null
    private var pendingGpsGroupTitle: String = ""
    private var pendingPhoneCall: String? = null
    private var pendingContactImportGroup: String? = null
    private var parentNoticeListener: ListenerRegistration? = null
    private var parentGroupDutiesListener: ListenerRegistration? = null
    private var parentDashboardListener: ListenerRegistration? = null
    private var parentDashboardUpdatesListener: ListenerRegistration? = null
    private var selectedParentStudentId: String? = null
    private var dutyHistoryListener: ListenerRegistration? = null
    private val seenGroupNotices = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        composeNightMode = getSharedPreferences("zcab_ui_preferences", MODE_PRIVATE).getBoolean("night_mode", true)
        desktopMode = getSharedPreferences("zcab_ui_preferences", MODE_PRIVATE).getBoolean("desktop_mode", false)
        applyDesktopMode()
        enableEdgeToEdge(
            statusBarStyle = if (composeNightMode) SystemBarStyle.dark(android.graphics.Color.rgb(11, 21, 17))
                else SystemBarStyle.light(android.graphics.Color.rgb(245, 255, 249), android.graphics.Color.TRANSPARENT),
            navigationBarStyle = if (composeNightMode) SystemBarStyle.dark(android.graphics.Color.rgb(11, 21, 17))
                else SystemBarStyle.light(background, android.graphics.Color.TRANSPARENT)
        )
        applySystemBarTheme()
        val user = auth.currentUser
        if (user == null) renderAuth() else loadProfile(user.uid)
    }

    private fun listenParentDashboardDuties() {
        parentDashboardListener?.remove()
        parentDashboardUpdatesListener?.remove()
        composeParentDuties = emptyList()
        composeParentTripUpdates = emptyList()
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || currentRole !in listOf("parent", "student")) return
        parentDashboardListener = db.collectionGroup("students")
            .whereEqualTo("parentUid", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("ZCAB_PARENT", "Parent duty query failed", error)
                    loadParentDutiesFromApprovedBookings(uid)
                    return@addSnapshotListener
                }
                val students = snapshot?.documents.orEmpty().filter { it.getBoolean("active") != false }
                if (students.isEmpty()) {
                    loadParentDutiesFromApprovedBookings(uid)
                    return@addSnapshotListener
                }
                composeParentDuties = students.map { student ->
                    val groupKey = student.reference.parent.parent?.id.orEmpty()
                    ZCabParentDutyItem(
                        studentId = student.reference.path,
                        studentName = student.getString("studentName").orEmpty().ifBlank { "Student" },
                        groupKey = groupKey,
                        groupTitle = groupKey,
                        shiftName = student.getString("shiftName").orEmpty(),
                        driverName = "",
                        driverPhone = "",
                        pickupStatus = student.getString("pickupStatus").orEmpty(),
                        dropStatus = student.getString("dropStatus").orEmpty(),
                        pickupTime = student.getString("pickupTime").orEmpty(),
                        dropTime = student.getString("dropTime").orEmpty(),
                        pickupAddress = student.getString("pickupAddress").orEmpty(),
                        dropAddress = student.getString("dropAddress").orEmpty(),
                        pickupUpdatedAtMillis = student.getTimestamp("pickupUpdatedAt")?.toDate()?.time ?: 0L,
                        dropUpdatedAtMillis = student.getTimestamp("dropUpdatedAt")?.toDate()?.time ?: 0L
                    )
                }
                students.forEach { student ->
                    val groupRef = student.reference.parent.parent ?: return@forEach
                    groupRef.get().addOnSuccessListener { group ->
                        composeParentDuties = composeParentDuties.map { duty ->
                            if (duty.studentId == student.reference.path) duty.copy(
                                groupTitle = group.getString("dutyTitle")?.takeIf { it.isNotBlank() } ?: duty.groupKey,
                                driverName = group.getString("driverName").orEmpty(),
                                driverPhone = group.getString("driverPhone").orEmpty(),
                                tripStartedAtMillis = group.getTimestamp("groupTripStartedAt")?.toDate()?.time ?: 0L,
                                delayMinutes = group.getLong("driverDelayMinutes") ?: 0L,
                                delayReason = group.getString("driverDelayReason").orEmpty(),
                                vehicleNumber = group.getString("vehicleNumber").orEmpty()
                            ) else duty
                        }
                    }.addOnFailureListener { failure ->
                        android.util.Log.e("ZCAB_PARENT", "Parent group details could not load", failure)
                    }
                }
            }
        parentDashboardUpdatesListener = db.collection("dutyHistory")
            .whereEqualTo("parentUid", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("ZCAB_PARENT", "Parent trip updates query failed", error)
                    composeParentTripUpdates = emptyList()
                    return@addSnapshotListener
                }
                composeParentTripUpdates = snapshot?.documents.orEmpty()
                    .sortedByDescending { it.getTimestamp("eventAt")?.toDate()?.time ?: 0L }
                    .take(30)
                    .map { update ->
                        ZCabParentTripUpdate(
                            groupKey = update.getString("groupKey").orEmpty(),
                            message = update.getString("status")?.takeIf { it.isNotBlank() }
                                ?: update.getString("eventType")?.replace('_', ' ') ?: "Trip update",
                            actor = update.getString("actorRole")?.replaceFirstChar { it.uppercase(Locale.getDefault()) }
                                ?: "Z-CAB",
                            time = update.getTimestamp("eventAt")?.toDate()?.let { formatIst(it) }.orEmpty()
                        )
                    }
            }
    }

    private fun loadParentDutiesFromApprovedBookings(uid: String) {
        db.collection("bookings").whereEqualTo("parentUid", uid).get()
            .addOnSuccessListener { bookings ->
                val approved = bookings.documents.filter {
                    it.getString("status") == "Approved" && it.getString("groupKey").orEmpty().isNotBlank()
                }
                if (approved.isEmpty()) {
                    composeParentDuties = emptyList()
                    return@addOnSuccessListener
                }
                val results = java.util.Collections.synchronizedList(mutableListOf<ZCabParentDutyItem>())
                val loads = approved.map { booking ->
                    val groupKey = booking.getString("groupKey").orEmpty()
                    val studentId = booking.getString("groupStudentId").orEmpty().ifBlank { booking.id }
                    val groupRef = db.collection("dutyGroupControls").document(groupKey)
                    com.google.android.gms.tasks.Tasks.whenAllSuccess<com.google.firebase.firestore.DocumentSnapshot>(
                        groupRef.collection("students").document(studentId).get(), groupRef.get()
                    ).continueWith { task ->
                        val student = task.result?.getOrNull(0) as? com.google.firebase.firestore.DocumentSnapshot
                        val group = task.result?.getOrNull(1) as? com.google.firebase.firestore.DocumentSnapshot
                        if (student?.exists() == true && group?.exists() == true) {
                            results.add(
                                ZCabParentDutyItem(
                                    studentId = student.reference.path,
                                    studentName = student.getString("studentName")
                                        ?: booking.getString("passengerName").orEmpty().ifBlank { "Student" },
                                    groupKey = groupKey,
                                    groupTitle = group.getString("dutyTitle").orEmpty().ifBlank { groupKey },
                                    shiftName = student.getString("shiftName").orEmpty(),
                                    driverName = group.getString("driverName").orEmpty(),
                                    driverPhone = group.getString("driverPhone").orEmpty(),
                                    pickupStatus = student.getString("pickupStatus").orEmpty(),
                                    dropStatus = student.getString("dropStatus").orEmpty(),
                                    pickupTime = student.getString("pickupTime").orEmpty(),
                                    dropTime = student.getString("dropTime").orEmpty(),
                                    pickupAddress = student.getString("pickupAddress").orEmpty(),
                                    dropAddress = student.getString("dropAddress").orEmpty(),
                                    pickupUpdatedAtMillis = student.getTimestamp("pickupUpdatedAt")?.toDate()?.time ?: 0L,
                                    dropUpdatedAtMillis = student.getTimestamp("dropUpdatedAt")?.toDate()?.time ?: 0L,
                                    tripStartedAtMillis = group.getTimestamp("groupTripStartedAt")?.toDate()?.time ?: 0L,
                                    delayMinutes = group.getLong("driverDelayMinutes") ?: 0L,
                                    delayReason = group.getString("driverDelayReason").orEmpty(),
                                    vehicleNumber = group.getString("vehicleNumber").orEmpty()
                                )
                            )
                        }
                        null
                    }
                }
                com.google.android.gms.tasks.Tasks.whenAllComplete(loads)
                    .addOnSuccessListener { composeParentDuties = results.toList() }
                    .addOnFailureListener { error ->
                        android.util.Log.e("ZCAB_PARENT", "Approved booking fallback failed", error)
                        composeParentDuties = emptyList()
                    }
            }
            .addOnFailureListener { error ->
                android.util.Log.e("ZCAB_PARENT", "Approved bookings could not load", error)
                composeParentDuties = emptyList()
            }
    }

    companion object {
        private const val GPS_PERMISSION_REQUEST = 731
        private const val APP_PERMISSION_REQUEST = 732
        private const val PHONE_CALL_PERMISSION_REQUEST = 733
        private const val CONTACT_PICK_REQUEST = 734
        private const val CUSTOMER_BACKUP_REQUEST = 735
        private const val CUSTOMER_RESTORE_REQUEST = 736
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == GPS_PERMISSION_REQUEST) {
            val granted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            val id = pendingGpsTripId
            val groupKey = pendingGpsGroupKey
            if (granted && !groupKey.isNullOrBlank()) startGroupGpsService(groupKey, pendingGpsGroupTitle)
            else if (granted && !id.isNullOrBlank()) startGpsService(id, pendingGpsStudentName)
            else toast("Location permission denied. Live GPS is not shared.")
            pendingGpsTripId = null
            pendingGpsStudentName = ""
            pendingGpsGroupKey = null
            pendingGpsGroupTitle = ""
        } else if (requestCode == PHONE_CALL_PERMISSION_REQUEST) {
            val phone = pendingPhoneCall
            pendingPhoneCall = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && !phone.isNullOrBlank()) placePhoneCall(phone)
            else toast("Phone permission denied. No call was placed.")
        } else if (requestCode == APP_PERMISSION_REQUEST) {
            if (currentWorkspace == "App Permissions") renderAppPermissions()
        }
    }



    private fun startCustomerBackup() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "Z-CAB-Customer-Backup.json")
        }
        try { startActivityForResult(intent, CUSTOMER_BACKUP_REQUEST) }
        catch (_: Exception) { toast("File saving is not available on this phone.") }
    }

    private fun startCustomerRestore() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
        }
        try { startActivityForResult(intent, CUSTOMER_RESTORE_REQUEST) }
        catch (_: Exception) { toast("File opening is not available on this phone.") }
    }

    private fun writeCustomerBackup(uri: android.net.Uri) {
        if (currentRole != "admin") { toast("Admin access required."); return }
        val keys = listOf(
            "anjuman_school_morning", "anjuman_school_afternoon",
            "siet_college_morning", "siet_college_afternoon",
            "ahi_academy_morning", "ahi_academy_afternoon",
            "al_hira_model_school_morning", "al_hira_model_school_afternoon"
        )
        val rows = org.json.JSONArray()
        var index = 0
        fun loadNext() {
            if (index >= keys.size) {
                try {
                    val root = org.json.JSONObject().put("format", "zcab-customer-list-v1").put("customers", rows)
                    contentResolver.openOutputStream(uri)?.use { it.write(root.toString(2).toByteArray(Charsets.UTF_8)) }
                    toast("Customer backup saved. Keep this file safe.")
                } catch (e: Exception) { toast("Backup could not be saved: " + e.localizedMessage) }
                return
            }
            val key = keys[index++]
            db.collection("dutyGroupControls").document(key).collection("students").get()
                .addOnSuccessListener { snapshot ->
                    snapshot.documents.forEach { doc ->
                        rows.put(org.json.JSONObject()
                            .put("groupKey", key)
                            .put("studentName", doc.getString("studentName").orEmpty())
                            .put("parentName", doc.getString("parentName").orEmpty())
                            .put("parentPhone", doc.getString("parentPhone").orEmpty())
                            .put("pickupAddress", doc.getString("pickupAddress").orEmpty())
                            .put("dropAddress", doc.getString("dropAddress").orEmpty())
                            .put("pickupTime", doc.getString("pickupTime").orEmpty())
                            .put("dropTime", doc.getString("dropTime").orEmpty()))
                    }
                    loadNext()
                }.addOnFailureListener { e -> toast("Backup stopped; no records were changed: " + e.localizedMessage) }
        }
        loadNext()
    }

    private fun readCustomerBackup(uri: android.net.Uri) {
        if (currentRole != "admin") { toast("Admin access required."); return }
        try {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("The selected file could not be opened.")
            val root = org.json.JSONObject(raw)
            if (root.optString("format") != "zcab-customer-list-v1") {
                toast("This is not a Z-CAB customer backup file.")
                return
            }
            val rows = root.optJSONArray("customers") ?: org.json.JSONArray()
            val allowed = setOf(
                "anjuman_school_morning", "anjuman_school_afternoon", "siet_college_morning", "siet_college_afternoon",
                "ahi_academy_morning", "ahi_academy_afternoon", "al_hira_model_school_morning", "al_hira_model_school_afternoon"
            )
            var index = 0
            var restored = 0
            fun restoreNext() {
                if (index >= rows.length()) {
                    toast("Restore finished. Added " + restored + " missing customer records. Existing records were kept.")
                    return
                }
                val item = rows.optJSONObject(index++) ?: run { restoreNext(); return }
                val key = item.optString("groupKey")
                val phone = item.optString("parentPhone")
                val phoneKey = normalizedCustomerPhone(phone)
                if (key !in allowed || phoneKey.length < 10) { restoreNext(); return }
                val students = db.collection("dutyGroupControls").document(key).collection("students")
                students.get().addOnSuccessListener { snapshot ->
                    val exists = snapshot.documents.any { normalizedCustomerPhone(it.getString("parentPhone").orEmpty()) == phoneKey }
                    if (exists || snapshot.size() >= 10) { restoreNext(); return@addOnSuccessListener }
                    val row = hashMapOf<String, Any>(
                        "studentName" to item.optString("studentName", "Customer"),
                        "parentName" to item.optString("parentName"),
                        "parentPhone" to phone,
                        "pickupAddress" to item.optString("pickupAddress"),
                        "dropAddress" to item.optString("dropAddress"),
                        "pickupTime" to item.optString("pickupTime"),
                        "dropTime" to item.optString("dropTime"),
                        "source" to "customer_backup_restore", "active" to true,
                        "createdBy" to (auth.currentUser?.uid ?: ""),
                        "createdAt" to Timestamp.now(), "updatedAt" to Timestamp.now()
                    )
                    students.add(row).addOnSuccessListener { restored++; restoreNext() }
                        .addOnFailureListener { e -> toast("Restore paused: " + e.localizedMessage) }
                }.addOnFailureListener { e -> toast("Restore paused: " + e.localizedMessage) }
            }
            AlertDialog.Builder(this).setTitle("Restore Z-CAB customer list")
                .setMessage("This will add only customers whose phone numbers are not already saved in the selected group. Existing records will not be replaced or deleted.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("RESTORE") { _, _ -> restoreNext() }.show()
        } catch (e: Exception) {
            toast("Backup file could not be read: " + e.localizedMessage)
        }
    }

    // Android's system picker grants access only to the contact the owner selects.
    // No full phonebook permission or background contact scan is used.
    private fun openCustomerContactPicker() {
        try {
            startActivityForResult(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), CONTACT_PICK_REQUEST)
        } catch (_: Exception) { toast("Android contact picker is not available on this phone.") }
    }

    @Deprecated("Uses the system contact picker so only the selected contact is read.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == CUSTOMER_BACKUP_REQUEST) {
            writeCustomerBackup(uri)
            return
        }
        if (requestCode == CUSTOMER_RESTORE_REQUEST) {
            readCustomerBackup(uri)
            return
        }
        if (requestCode != CONTACT_PICK_REQUEST) return
        var contactName = ""
        var contactPhone = ""
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                contactName = cursor.getString(0).orEmpty().trim()
                contactPhone = cursor.getString(1).orEmpty().trim()
            }
        }
        if (contactName.isBlank() || contactPhone.isBlank()) { toast("That contact has no saved name or phone number."); return }
        chooseContactImportGroup(contactName, contactPhone)
    }

    private fun chooseContactImportGroup(contactName: String, contactPhone: String) {
        val groups = listOf(
            "anjuman_school_morning" to "Anjuman School • Morning",
            "anjuman_school_afternoon" to "Anjuman School • Afternoon",
            "siet_college_morning" to "SIET College • Morning",
            "siet_college_afternoon" to "SIET College • Afternoon",
            "ahi_academy_morning" to "AHI Academy for Women • Morning",
            "ahi_academy_afternoon" to "AHI Academy for Women • Afternoon",
            "al_hira_model_school_morning" to "Al Hira Model School • Morning",
            "al_hira_model_school_afternoon" to "Al Hira Model School • Afternoon"
        )
        AlertDialog.Builder(this).setTitle("Link " + contactName + " to a duty group")
            .setItems(groups.map { it.second }.toTypedArray()) { _, index ->
                importSelectedContactIntoGroup(groups[index].first, groups[index].second, contactName, contactPhone)
            }.setNegativeButton("CANCEL", null).show()
    }

    private fun normalizedCustomerPhone(value: String): String = value.filter { it.isDigit() }.takeLast(10)

    private fun importSelectedContactIntoGroup(groupKey: String, groupTitle: String, contactName: String, contactPhone: String) {
        if (currentRole != "admin") { toast("Admin access required."); return }
        val phoneKey = normalizedCustomerPhone(contactPhone)
        if (phoneKey.length < 10) { toast("Please choose a contact with a valid phone number."); return }
        val groupKeys = listOf(
            "anjuman_school_morning", "anjuman_school_afternoon", "siet_college_morning", "siet_college_afternoon",
            "ahi_academy_morning", "ahi_academy_afternoon", "al_hira_model_school_morning", "al_hira_model_school_afternoon"
        )
        val matches = mutableListOf<String>()
        var index = 0
        fun checkNext() {
            if (index >= groupKeys.size) {
                if (matches.isNotEmpty()) {
                    AlertDialog.Builder(this).setTitle("Customer already saved")
                        .setMessage(contactName + " with this phone number is already saved in: " + matches.joinToString() + ". No duplicate was added.")
                        .setPositiveButton("OK", null).show()
                    return
                }
                val target = db.collection("dutyGroupControls").document(groupKey)
                target.collection("students").get().addOnSuccessListener { roster ->
                    if (roster.size() >= 10) { toast("This group already has 10 students."); return@addOnSuccessListener }
                    db.collection("users").document(auth.currentUser?.uid ?: "").get().addOnSuccessListener { profile ->
                        val driverId = profile.getString("driverId").orEmpty()
                        val row = hashMapOf<String, Any>(
                            "studentName" to contactName, "parentName" to contactName, "parentPhone" to contactPhone,
                            "pickupAddress" to "", "dropAddress" to "", "pickupTime" to "", "dropTime" to "",
                            "source" to "google_contacts_selected", "active" to true,
                            "createdBy" to (auth.currentUser?.uid ?: ""), "createdAt" to Timestamp.now(), "updatedAt" to Timestamp.now()
                        )
                        target.collection("students").add(row).addOnSuccessListener {
                            val groupUpdate = hashMapOf<String, Any>(
                                "dutyKey" to groupKey, "dutyTitle" to groupTitle.uppercase(Locale.getDefault()) + " GROUP",
                                "shiftName" to if (groupKey.endsWith("_morning")) "Morning" else "Afternoon",
                                "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()
                            )
                            if (driverId.isNotBlank() && (profile.getBoolean("driverEnabled") == true || profile.getString("role") == "admin")) {
                                groupUpdate["driverUid"] = auth.currentUser?.uid ?: ""
                                groupUpdate["driverName"] = profile.getString("displayName") ?: currentName
                                groupUpdate["enabled"] = true
                            }
                            target.set(groupUpdate, com.google.firebase.firestore.SetOptions.merge())
                                .addOnSuccessListener { toast(contactName + " added to " + groupTitle + ". Only the selected contact details were saved.") }
                                .addOnFailureListener { e -> toast("Customer saved, but driver link needs checking: " + e.localizedMessage) }
                        }.addOnFailureListener { e -> toast("Could not save customer: " + e.localizedMessage) }
                    }.addOnFailureListener { e -> toast("Could not check the default driver: " + e.localizedMessage) }
                }.addOnFailureListener { e -> toast("Could not check existing customers: " + e.localizedMessage) }
                return
            }
            val key = groupKeys[index++]
            db.collection("dutyGroupControls").document(key).collection("students").get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot.documents.any { normalizedCustomerPhone(it.getString("parentPhone").orEmpty()) == phoneKey }) matches.add(key.replace('_', ' '))
                    checkNext()
                }.addOnFailureListener { e -> toast("Could not check customer duplicates: " + e.localizedMessage) }
        }
        checkNext()
    }

    private fun requestGpsForTrip(tripId: String, studentName: String) {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) { startGpsService(tripId, studentName); return }
        pendingGpsTripId = tripId
        pendingGpsStudentName = studentName
        val requested = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) requested.add(Manifest.permission.POST_NOTIFICATIONS)
        requestPermissions(requested.toTypedArray(), GPS_PERMISSION_REQUEST)
    }

    private fun startGpsService(tripId: String, studentName: String) {
        val intent = Intent(this, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_START
            putExtra(LocationTrackingService.EXTRA_TRIP_ID, tripId)
            putExtra(LocationTrackingService.EXTRA_STUDENT_NAME, studentName)
        }
        try { ContextCompat.startForegroundService(this, intent) }
        catch (e: Exception) { toast("Unable to start GPS: ${e.localizedMessage}") }
    }

    private fun requestGroupGpsForDuty(groupKey: String, groupTitle: String) {
        val uid = auth.currentUser?.uid ?: return
        db.collection("users").document(uid).get().addOnSuccessListener { profile ->
            if (currentRole != "admin" && profile.getString("dutyStatus") != "on") { toast("Switch DUTY ON before sharing the group vehicle location."); return@addOnSuccessListener }
            val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (fine || coarse) { startGroupGpsService(groupKey, groupTitle); return@addOnSuccessListener }
            pendingGpsGroupKey = groupKey
            pendingGpsGroupTitle = groupTitle
            val requested = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) requested.add(Manifest.permission.POST_NOTIFICATIONS)
            requestPermissions(requested.toTypedArray(), GPS_PERMISSION_REQUEST)
        }.addOnFailureListener { e -> toast("Could not check driver duty status: " + e.localizedMessage) }
    }
    private fun startGroupGpsService(groupKey: String, groupTitle: String) {
        val ref = db.collection("dutyGroupControls").document(groupKey)
        val now = Timestamp.now()
        db.runTransaction { transaction ->
            val group = transaction.get(ref)
            val uid = auth.currentUser?.uid.orEmpty()
            val tripDriverUid = group.getString("driverUid").orEmpty().ifBlank { uid }
            val knownGroupKeys = listOf(
                "anjuman_school_morning", "anjuman_school_afternoon",
                "siet_college_morning", "siet_college_afternoon",
                "ahi_academy_morning", "ahi_academy_afternoon",
                "al_hira_model_school_morning", "al_hira_model_school_afternoon"
            )
            val assignedGroups = knownGroupKeys.filter { it != groupKey }.map { key ->
                transaction.get(db.collection("dutyGroupControls").document(key))
            }
            val conflict = assignedGroups.any { other ->
                val endsAt = other.getTimestamp("liveShareEndsAt")?.toDate()?.time
                other.id != groupKey && other.getString("driverUid") == tripDriverUid &&
                    other.getBoolean("enabled") == true &&
                    other.getBoolean("groupTripActive") == true &&
                    (endsAt == null || endsAt > now.toDate().time)
            }
            if (!group.exists() || group.getBoolean("enabled") != true ||
                (currentRole != "admin" && group.getString("driverUid") != uid)) {
                throw IllegalStateException("This duty is not assigned to your account.")
            }
            if (group.getBoolean("groupTripActive") == true || conflict) {
                false
            } else {
                val tripFields = mutableMapOf<String, Any>(
                    "groupTripActive" to true,
                    "groupTripStartedAt" to now,
                    "groupTripUpdatedAt" to now,
                    "liveShareActive" to true,
                    "liveShareStartedAt" to now,
                    "liveShareEndsAt" to Timestamp(Date(now.toDate().time + 60L * 60L * 1000L))
                )
                if (currentRole == "admin") {
                    tripFields["updatedBy"] = uid
                    tripFields["updatedAt"] = now
                }
                transaction.update(ref, tripFields)
                true
            }
        }.addOnSuccessListener { started ->
            if (!started) {
                toast("A trip is already LIVE for this driver. Stop it before starting another.")
                return@addOnSuccessListener
            }
                val intent = Intent(this, LocationTrackingService::class.java).apply {
                    action = LocationTrackingService.ACTION_START_GROUP
                    putExtra(LocationTrackingService.EXTRA_GROUP_KEY, groupKey)
                    putExtra(LocationTrackingService.EXTRA_GROUP_TITLE, groupTitle)
                }
                try { ContextCompat.startForegroundService(this, intent); toast("Live vehicle sharing started for " + groupTitle) }
                catch (e: Exception) { toast("Unable to start group GPS: " + e.localizedMessage) }

                db.collection("dutyGroupControls").document(groupKey).collection("students").get()
                    .addOnSuccessListener { roster ->
                        if (!roster.isEmpty) {
                            val batch = db.batch()
                            val now = Timestamp.now()
                            roster.documents.forEach { student ->
                                batch.update(student.reference, mapOf(
                                    "pickupStatus" to "Trip started",
                                    "pickupUpdatedAt" to now,
                                    "updatedAt" to now
                                ))
                            }
                            batch.commit()
                                .addOnSuccessListener {
                                    android.util.Log.i("ZCAB_NOTICE", "Trip started sent to ${roster.size()} students for $groupKey")
                                    roster.documents.forEach { student ->
                                        logDutyHistory(groupKey, "TRIP_STARTED", student.reference, "Trip started")
                                    }
                                }
                                .addOnFailureListener { error ->
                                    android.util.Log.e("ZCAB_NOTICE", "Failed to send Trip started for $groupKey", error)
                                    toast("Trip started update failed: " + (error.localizedMessage ?: "Unknown error"))
                                }
                        }
                    }
                    .addOnFailureListener { error ->
                        android.util.Log.e("ZCAB_NOTICE", "Could not load students for Trip started in $groupKey", error)
                        toast("Student trip update failed: " + (error.localizedMessage ?: "Unknown error"))
                    }
        }.addOnFailureListener { e -> toast("Could not start group sharing: " + e.localizedMessage) }
    }

    private fun stopGroupGpsSharing(groupKey: String) {
        if (auth.currentUser == null) return
        val now = Timestamp.now()
        val groupRef = db.collection("dutyGroupControls").document(groupKey)
        db.runTransaction { transaction ->
            val group = transaction.get(groupRef)
            val stopFields = mutableMapOf<String, Any>(
                "groupTripActive" to false, "liveShareActive" to false,
                "groupTripUpdatedAt" to now
            )
            if (currentRole == "admin") {
                stopFields["updatedBy"] = auth.currentUser?.uid.orEmpty()
                stopFields["updatedAt"] = now
            }
            transaction.update(groupRef, stopFields)
            null
        }
            .addOnSuccessListener {
                db.collection("dutyGroupControls").whereEqualTo("driverUid", auth.currentUser?.uid).get().addOnSuccessListener { groups ->
                    val anotherActive = groups.documents.any {
                        val end = it.getTimestamp("liveShareEndsAt")?.toDate()?.time
                        it.getBoolean("enabled") == true && it.getBoolean("groupTripActive") == true &&
                            (end == null || end > System.currentTimeMillis())
                    }
                    if (!anotherActive) {
                        val intent = Intent(this, LocationTrackingService::class.java).apply { action = LocationTrackingService.ACTION_STOP }
                        try { startService(intent) } catch (_: Exception) { }
                    }
                    toast("Group vehicle sharing stopped for this duty")
                }
            }.addOnFailureListener { e -> toast("Could not stop group sharing: " + e.localizedMessage) }
    }
    private fun showLiveVehicleMap(title: String, reference: com.google.firebase.firestore.DocumentReference) {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(12)) }
        val status = label("Waiting for live vehicle GPS…", 12f, Color.rgb(171, 205, 185))
        panel.addView(status)
        val map = WebView(this).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true; setBackgroundColor(Color.WHITE) }
        panel.addView(map, LinearLayout.LayoutParams(-1, dp(310)))
        val html = "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><link rel=\"stylesheet\" href=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.css\"><script src=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.js\"></script><style>html,body,#map{height:100%;margin:0;font-family:sans-serif}</style></head><body><div id=\"map\"></div><script>var map=L.map(\"map\").setView([13.06,80.25],12);L.tileLayer(\"https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png\",{maxZoom:19,attribution:\"© OpenStreetMap\"}).addTo(map);var marker=null;function updateVehicle(lat,lng){var p=[lat,lng];if(!marker){marker=L.marker(p).addTo(map).bindPopup(\"Z-CAB vehicle\");}else{marker.setLatLng(p);}map.setView(p,16);}function hideVehicle(){if(marker){map.removeLayer(marker);marker=null;}}</script></body></html>"
        map.loadDataWithBaseURL("https://unpkg.com", html, "text/html", "UTF-8", null)
        val dialog = AlertDialog.Builder(this).setTitle("LIVE VEHICLE • " + title).setView(panel).setPositiveButton("CLOSE", null).create()
        val listener = reference.addSnapshotListener { doc, error ->
            if (error != null || doc == null || !doc.exists()) { status.text = "Live location unavailable."; return@addSnapshotListener }
            val lat = doc.getDouble("driverLat")
            val lng = doc.getDouble("driverLng")
            val stamp = doc.getTimestamp("groupLocationUpdatedAt") ?: doc.getTimestamp("locationUpdatedAt")
            if (lat != null && lng != null) {
                val sharing = doc.getBoolean("groupTripActive") == true || doc.getBoolean("isTrackingLive") == true
                val fresh = stamp?.toDate()?.let { System.currentTimeMillis() - it.time <= 60_000L } == true
                if (sharing && fresh) {
                    val end = doc.getTimestamp("liveShareEndsAt")?.toDate()?.time ?: 0L
                    val secondsLeft = ((end - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                    val countdown = if (end > 0L) " • %02d:%02d remaining".format(
                        Locale.ROOT, secondsLeft / 60L, secondsLeft % 60L
                    ) else ""
                    status.text = "LIVE$countdown • " + (stamp?.toDate()?.let { formatIst(it) } ?: "GPS updating")
                    map.evaluateJavascript("updateVehicle(" + lat + "," + lng + ")", null)
                } else {
                    status.text = if (doc.getBoolean("groupTripActive") == true || doc.getBoolean("isTrackingLive") == true)
                        "Driver live GPS is ON, but the location is not fresh yet."
                    else "Driver live GPS is OFF. Ask the Driver to tap START TRIP."
                    map.evaluateJavascript("hideVehicle()", null)
                }
            } else {
                status.text = if (doc.getBoolean("groupTripActive") == true || doc.getBoolean("isTrackingLive") == true)
                    "Driver live GPS is ON, but no location has arrived yet."
                else "Driver live GPS is OFF. Ask the Driver to tap START TRIP."
                map.evaluateJavascript("hideVehicle()", null)
            }
        }
        dialog.setOnDismissListener { listener.remove(); map.destroy() }
        dialog.show()
    }

    private fun openDriverLiveMapPicker() {
        val uid = auth.currentUser?.uid ?: return
        db.collection("dutyGroupControls").whereEqualTo("driverUid", uid).get().addOnSuccessListener { snap ->
            val docs = snap.documents.filter { it.getBoolean("enabled") == true }
            if (docs.isEmpty()) { toast("No enabled duty groups assigned by Admin."); return@addOnSuccessListener }
            AlertDialog.Builder(this).setTitle("Select live duty vehicle")
                .setItems(docs.map { it.getString("dutyTitle") ?: it.id }.toTypedArray()) { _, index ->
                    val doc = docs[index]
                    showLiveVehicleMap(doc.getString("dutyTitle") ?: doc.id, doc.reference)
                    if (doc.getBoolean("groupTripActive") != true) requestGroupGpsForDuty(doc.id, doc.getString("dutyTitle") ?: doc.id)
                }.show()
        }.addOnFailureListener { e -> toast("Could not load live duties: " + e.localizedMessage) }
    }
    private fun stopGpsService(tripId: String) {
        val intent = Intent(this, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_STOP
            putExtra(LocationTrackingService.EXTRA_TRIP_ID, tripId)
        }
        try { startService(intent) } catch (_: Exception) { }
    }
    override fun onResume() {
        super.onResume()
        if (currentWorkspace == "App Permissions") renderAppPermissions()
    }

    override fun onDestroy() {
        tripListener?.remove()
        usersListener?.remove()
        approvalsListener?.remove()
        groupStudentsListener?.remove()
        studentRosterListeners.forEach { it.remove() }
        studentRosterListeners.clear()
        assignedDutyGroupsListener?.remove()
        dutyGroupStudentCountListeners.values.forEach { it.remove() }
        dutyGroupStudentCountListeners.clear()
        adminWorkspaceListeners.forEach { it.remove() }
        adminWorkspaceListeners.clear()
        parentNoticeListener?.remove()
        parentGroupDutiesListener?.remove()
        parentDashboardListener?.remove()
        parentDashboardUpdatesListener?.remove()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (currentWorkspace != null) renderHome() else super.onBackPressed()
    }

    private fun redSwitch(): Switch = Switch(this).apply {
        val zCabGreen = Color.rgb(0, 200, 83)
        val zCabRed = Color.rgb(220, 38, 38)
        thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
        trackTintList = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(zCabGreen, zCabRed)
        )
    }

    private fun renderAuth(message: String = "") {
        currentWorkspace = null
        renderShell("Secure sign in", "Z-CAB account access • Admin, Parent, College Student and Driver", false)
        body.addView(label("EMAIL ADDRESS", 12f, gold, true))
        val email = input("Enter email address")
        body.addView(email); body.addView(space(10))
        body.addView(label("PASSWORD", 12f, gold, true))
        val password = input("Enter password").apply { inputType = 129 }
        body.addView(password); body.addView(space(14))
        if (message.isNotBlank()) body.addView(label(message, 13f, gold))
        val login = button("SIGN IN")
        login.setOnClickListener {
            val e = email.text.toString().trim()
            val p = password.text.toString()
            if (e.isBlank() || p.isBlank()) toast("Enter email and password")
            else {
                login.isEnabled = false
                try {
                    auth.signInWithEmailAndPassword(e, p).addOnCompleteListener { task ->
                        login.isEnabled = true
                        try {
                            if (task.isSuccessful) {
                                val signedInUid = auth.currentUser?.uid
                                if (signedInUid.isNullOrBlank()) {
                                    renderAuth("Sign-in finished but the account session was not available. Please try again.")
                                } else {
                                    loadProfile(signedInUid)
                                }
                            } else {
                                toast(task.exception?.localizedMessage ?: "Sign in failed. Please check your details and connection.")
                            }
                        } catch (error: Exception) {
                            login.isEnabled = true
                            renderAuth("Sign-in could not finish. Please try again. " + (error.localizedMessage ?: ""))
                        }
                    }
                } catch (error: Exception) {
                    login.isEnabled = true
                    toast("Unable to start sign-in: " + (error.localizedMessage ?: "Please try again."))
                }
            }
        }
        body.addView(login, LinearLayout.LayoutParams(-1, dp(52)))
        body.addView(space(10))
        val register = button("CREATE ACCOUNT")
        register.setOnClickListener { renderRegistration() }
        body.addView(register, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(space(18))
        body.addView(label("New accounts remain PENDING until an administrator assigns a role.", 12f, Color.rgb(69, 107, 87)))
    }

    private fun renderRegistration() {
        renderShell("Create account", "Register with your email. Admin approval is required.", true)
        val name = input("Full name")
        val email = input("Email address")
        val password = input("Password (minimum 6 characters)").apply { inputType = 129 }
        val confirm = input("Confirm password").apply { inputType = 129 }
        var requestedRole = "parent"
        val accountType = button("ACCOUNT TYPE: PARENT")
        accountType.setOnClickListener {
            val roles = arrayOf("Parent", "College Student", "Driver")
            AlertDialog.Builder(this).setTitle("Choose account type")
                .setItems(roles) { _, which ->
                    requestedRole = when (which) { 1 -> "student"; 2 -> "driver"; else -> "parent" }
                    accountType.text = "ACCOUNT TYPE: ${requestedRole.uppercase(Locale.getDefault())}"
                }.show()
        }
        listOf(name, email, accountType, password, confirm).forEach { body.addView(it); body.addView(space(10)) }
        val create = button("REGISTER")
        create.setOnClickListener {
            val n = name.text.toString().trim()
            val e = email.text.toString().trim()
            val p = password.text.toString()
            if (n.isBlank() || e.isBlank() || p.length < 6 || p != confirm.text.toString()) {
                toast("Check name, email and matching password (6+ characters)")
            } else {
                create.isEnabled = false
                auth.createUserWithEmailAndPassword(e, p).addOnCompleteListener { task ->
                    if (!task.isSuccessful) {
                        create.isEnabled = true
                        toast(task.exception?.localizedMessage ?: "Registration failed")
                    } else {
                        val user = auth.currentUser
                        if (user == null) {
                            create.isEnabled = true
                            toast("Account created. Please sign in.")
                        } else {
                            val profile = hashMapOf<String, Any>(
                                "uid" to user.uid, "displayName" to n, "email" to e,
                                "role" to "pending", "requestedRole" to requestedRole,
                                "createdAt" to Timestamp.now()
                            )
                            db.collection("users").document(user.uid).set(profile)
                                .addOnSuccessListener { currentName = n; currentRole = "pending"; renderPending() }
                                .addOnFailureListener { error ->
                                    create.isEnabled = true
                                    toast("Profile setup failed: ${error.localizedMessage}")
                                }
                        }
                    }
                }
            }
        }
        body.addView(create, LinearLayout.LayoutParams(-1, dp(52)))
    }

    private fun loadProfile(uid: String) {
        try {
            db.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    try {
                        if (!doc.exists()) {
                            // Keep the authenticated session intact. A missing profile must not delete or alter account data.
                            renderAuth("Account profile is missing. Contact the Z-CAB administrator.")
                            return@addOnSuccessListener
                        }
                        if (doc.getBoolean("accountDisabled") == true || doc.getBoolean("accountEnabled") == false) {
                            currentName = doc.getString("displayName") ?: auth.currentUser?.email.orEmpty()
                            renderAccountDisabled()
                            return@addOnSuccessListener
                        }
                        currentRole = doc.getString("role") ?: "pending"
                        currentName = doc.getString("displayName") ?: auth.currentUser?.email.orEmpty()
                        currentDriverId = doc.getString("driverId")?.trim()?.takeIf { it.isNotBlank() }
                            ?: if (currentName.equals("Mohamed Ziaulhaq", ignoreCase = true)) "SPSXTN5N"
                            else uid.take(8).uppercase(Locale.getDefault())
                        if (currentRole !in listOf("admin", "parent", "student", "driver")) {
                            renderPending()
                        } else {
                            try {
                                renderHome()
                            } catch (error: Exception) {
                                toast("Your account loaded, but the Home screen could not open: " + (error.localizedMessage ?: "Please try again."))
                                renderAuth("Your account is signed in. Please reopen Z-CAB.")
                            }
                        }
                    } catch (error: Exception) {
                        toast("Unable to open your account: " + (error.localizedMessage ?: "Please try again."))
                        renderAuth("Your account could not be opened. Please try again.")
                    }
                }
                .addOnFailureListener { error ->
                    toast("Unable to load account profile: ${error.localizedMessage ?: "Please check your internet connection."}")
                    renderAuth("Profile loading failed. Your account was not changed. Please try again.")
                }
        } catch (error: Exception) {
            toast("Unable to start profile loading: " + (error.localizedMessage ?: "Please try again."))
            renderAuth("Profile loading could not start. Please try again.")
        }
    }

    private fun renderAccountDisabled() {
        currentWorkspace = "Account Disabled"
        renderShell("ACCOUNT DISABLED", "This Z-CAB account is currently disabled by Admin.", false)
        body.addView(label("Access to bookings, trips and live vehicle tracking is paused.", 14f, Color.rgb(69, 107, 87)))
        body.addView(space(16))
        body.addView(button("CALL ADMIN • 9940071351").apply { setOnClickListener { dialPhone("9940071351") } }, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(space(10))
        body.addView(button("SIGN OUT").apply { setOnClickListener { signOut() } }, LinearLayout.LayoutParams(-1, dp(48)))
    }
    private fun renderPending() {
        renderShell("Approval pending", "Your account has been created.", false)
        body.addView(label("Hello, $currentName", 18f, Color.rgb(6, 59, 37), true))
        body.addView(space(10))
        body.addView(label("An administrator must verify your account and assign a role before you can access a workspace.", 14f, Color.rgb(69, 107, 87)))
        body.addView(space(18))
        body.addView(button("SIGN OUT").apply { setOnClickListener { signOut() } }, LinearLayout.LayoutParams(-1, dp(50)))
    }

    private fun signOut() {
        tripListener?.remove()
        usersListener?.remove()
        tripListener = null
        usersListener = null
        auth.signOut()
        currentRole = "pending"
        currentName = ""
        renderAuth()
    }

    private fun addWorkspaceSwitcher(container: LinearLayout, activeWorkspace: String) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(if (composeNightMode) Color.rgb(24, 37, 31) else Color.rgb(240, 243, 248))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(225, 232, 239))
            }
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        panel.addView(label("Z-CAB WORKSPACE", 17f, if (composeNightMode) Color.rgb(72, 201, 154) else Color.rgb(5, 126, 91), true).apply {
            gravity = Gravity.CENTER
        })
        panel.addView(space(6))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val options = listOf(
            Triple("ADMIN_DRIVER", "ADMIN +\nDRIVER", "ADMIN + DRIVER"),
            Triple("DRIVER", "DRIVER", "DRIVER"),
            Triple("ADMIN_WORKPLACE", "ADMIN\nWORKPLACE", "ADMIN WORKPLACE"),
            Triple("PARENT_APPROVALS", "PARENT\nAPPROVALS", "PARENT APPROVALS")
        )
        options.forEach { (key, caption, description) ->
            val selected = activeWorkspace == key
            val tab = TextView(this).apply {
                text = caption
                gravity = Gravity.CENTER
                textSize = 8.5f
                maxLines = 2
                setLineSpacing(0f, 0.95f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(if (selected) Color.WHITE else if (composeNightMode) Color.rgb(228, 236, 231) else Color.rgb(52, 64, 84))
                background = GradientDrawable().apply {
                    setColor(if (selected) Color.rgb(5, 126, 91) else if (composeNightMode) Color.rgb(38, 53, 46) else Color.WHITE)
                    cornerRadius = dp(22).toFloat()
                }
                contentDescription = description
                isAllCaps = false
                setPadding(dp(2), dp(5), dp(2), dp(5))
                setOnClickListener {
                    when (key) {
                        "DRIVER" -> renderDriver()
                        "ADMIN_DRIVER" -> renderHome()
                        "ADMIN_WORKPLACE" -> renderDutyManagement()
                        "PARENT_APPROVALS" -> renderUserApprovals()
                    }
                }
            }
            row.addView(tab, LinearLayout.LayoutParams(0, dp(68), 1f).apply {
                marginStart = dp(2); marginEnd = dp(2)
            })
        }
        panel.addView(row, LinearLayout.LayoutParams(-1, -2))
        container.addView(panel, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(14), dp(4), dp(14), dp(8))
        })
    }

    private fun readableLocation(raw: String): String =
        raw.replace(Regex("""https?://\S+""", RegexOption.IGNORE_CASE), "Map location saved").trim()

    private fun addHamburgerMenu(container: LinearLayout) {
        val menuButton = dutyOutlineButton("☰ MENU") { }
        menuButton.setOnClickListener {
            val menuItems = mutableListOf<Pair<String, () -> Unit>>()
            if (currentRole == "admin") {
                menuItems.add("Admin + Driver" to { renderHome() })
                menuItems.add("Driver (Home)" to { renderDriver() })
                menuItems.add("Admin Workplace" to { renderDutyManagement() })
                menuItems.add("Parent Approvals" to { renderUserApprovals() })
            } else if (currentRole == "driver") {
                menuItems.add("Driver Home" to { renderDriver() })
                menuItems.add("Duty Schedules & Assigned Duties" to { showDriverDutySchedules() })
                menuItems.add("Live Vehicle Map" to { openDriverLiveMapPicker() })
            } else {
                menuItems.add("Parent Home" to { renderParent() })
                menuItems.add("My Child's Trips" to { renderParent() })
                menuItems.add("Live Vehicle Map" to { renderParentLiveGroupPicker() })
            }
            menuItems.add("Permissions" to { renderAppPermissions() })
            menuItems.add("About Z-CAB" to { renderAbout() })
            menuItems.add("Sign Out" to { signOut() })
            val menuPanel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(6), dp(6), dp(6), dp(6))
                background = GradientDrawable().apply {
                    setColor(if (composeNightMode) Color.rgb(23, 37, 30) else Color.WHITE)
                    setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(209, 232, 218))
                    cornerRadius = dp(14).toFloat()
                }
            }
            val popup = android.widget.PopupWindow(
                menuPanel, menuButton.width.coerceAtLeast(dp(220)), ViewGroup.LayoutParams.WRAP_CONTENT, true
            ).apply {
                isOutsideTouchable = true
                elevation = dp(10).toFloat()
                setBackgroundDrawable(GradientDrawable().apply {
                    setColor(if (composeNightMode) Color.rgb(23, 37, 30) else Color.WHITE)
                    cornerRadius = dp(14).toFloat()
                })
            }
            menuItems.forEach { (title, action) ->
                val item = TextView(this).apply {
                    text = title
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (composeNightMode) Color.rgb(235, 245, 239) else Color.rgb(6, 40, 30))
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(11), dp(14), dp(11))
                    minHeight = dp(44)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { popup.dismiss(); action() }
                }
                menuPanel.addView(item, LinearLayout.LayoutParams(-1, -2))
            }
            popup.showAsDropDown(menuButton, 0, dp(2))
        }
        container.addView(menuButton, LinearLayout.LayoutParams(-1, dp(44)))
    }

    private fun applyBellIcon(target: Button) {
        target.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_bell, 0, 0, 0)
        target.compoundDrawablePadding = dp(8)
        target.setPadding(dp(14), target.paddingTop, dp(14), target.paddingBottom)
    }

    private fun addThemeSwitchRow(container: LinearLayout, refresh: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(2), dp(16), dp(2))
        }
        row.addView(
            label("LIGHT MODE", 12f,
                if (composeNightMode) Color.rgb(235, 245, 239) else Color.rgb(6, 95, 70), true),
            LinearLayout.LayoutParams(-2, dp(42))
        )
        row.addView(space(8))
        row.addView(Switch(this).apply {
            isChecked = !composeNightMode
            contentDescription = if (composeNightMode) "Dark mode active; switch to Light Mode" else "Light mode active; switch to Dark Mode"
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            trackTintList = android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Color.rgb(6, 112, 74), Color.rgb(125, 137, 131))
            )
            setOnCheckedChangeListener { _, lightModeOn ->
                composeNightMode = !lightModeOn
                getSharedPreferences("zcab_ui_preferences", MODE_PRIVATE)
                    .edit().putBoolean("night_mode", !lightModeOn).apply()
                applySystemBarTheme()
                refresh()
            }
        })
        container.addView(row, LinearLayout.LayoutParams(-1, dp(44)))
    }

    private fun renderShell(title: String, subtitle: String, showBack: Boolean) {
        adminWorkspaceListeners.forEach { it.remove() }
        adminWorkspaceListeners.clear()

        val barColor = if (composeNightMode) Color.rgb(11, 21, 17) else Color.rgb(245, 255, 249)
        window.statusBarColor = barColor
        window.navigationBarColor = barColor
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = !composeNightMode
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = !composeNightMode
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(this@MainActivity.background)
        }
        // Edge-to-edge is enabled for the activity. Keep app content below the
        // status bar and above the navigation bar on phones with gesture or
        // three-button navigation, including devices with display cutouts.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(systemBars.bottom, ime.bottom)
            view.setPadding(
                dp(22) + systemBars.left,
                dp(20) + systemBars.top,
                dp(22) + systemBars.right,
                dp(12) + bottomInset
            )
            windowInsets
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(panel)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(167, 243, 208))
            }
            elevation = dp(2).toFloat()
        }
        // Keep the Z-CAB wordmark together on one line; place navigation below it
        // so portrait-width phones never squeeze or split the brand text.
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandLogo = android.widget.ImageView(this).apply {
            setImageResource(if (composeNightMode) R.drawable.zcab_logo_night else R.drawable.zcab_logo)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            contentDescription = "Z-CAB crown and Z logo"
        }
        brand.addView(brandLogo, LinearLayout.LayoutParams(dp(64), dp(64)))
        brand.addView(space(10))
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandText.addView(label("Z-CAB", 30f, gold, true))
        brandText.addView(label("DUTY MANAGEMENT", 11f, ink, true))
        brand.addView(brandText, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(brand, LinearLayout.LayoutParams(-1, -2))
        // Shared four-workspace navigation across Admin, Driver, groups and approvals.
        // Workspace switcher intentionally removed; authorized admin pages are inside MENU.
        if (auth.currentUser != null) {
            heading.addView(space(8))
            addHamburgerMenu(heading)
            addThemeSwitchRow(heading) {
                when (currentWorkspace) {
                    "Admin Workplace" -> renderDutyManagement()
                    "User Approvals" -> renderUserApprovals()
                    "All groups & students", "All Groups & Students" -> renderAllGroupsAndStudents()
                    "Duty Group" -> currentDutyGroupKey?.let { renderDutyGroup(it, currentDutyGroupTitle) } ?: renderHome()
                    "Parent" -> renderParent()
                    "Parent workspace" -> renderParent()
                    "Parent Check" -> renderParentCheck()
                    "Booking" -> showBooking()
                    "About" -> renderAbout()
                    "Driver" -> renderDriver()
                    else -> renderHome()
                }
            }
        }
        root.addView(heading); root.addView(space(20))
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(36)) }
        val scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(this@MainActivity.background); addView(body) }
        val pullToRefresh = androidx.swiperefreshlayout.widget.SwipeRefreshLayout(this).apply {
            setColorSchemeColors(gold)
            setProgressBackgroundColorSchemeColor(Color.WHITE)
            setOnRefreshListener {
                when (currentWorkspace) {
                    "Duty Management" -> renderDutyManagement()
                    "All groups & students", "All Groups & Students" -> renderAllGroupsAndStudents()
                    "Dashboard" -> renderHome()
                    "Driver" -> renderDriver()
                    "Parent" -> renderParent()
                    "User Approvals" -> renderUserApprovals()
                    "Booking Approvals" -> renderBookingApprovals()
                    "Duty History" -> renderDutyHistory()
                    "Assigned Driver Groups" -> showDriverDutySchedules()
                    "Duty Group" -> currentDutyGroupKey?.let { renderDutyGroup(it, currentDutyGroupTitle) } ?: renderHome()
                    else -> renderHome()
                }
            }
            addView(scroll, ViewGroup.LayoutParams(-1, -1))
        }
        root.addView(pullToRefresh, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(label(if (auth.currentUser != null) "SECURE ACCOUNT • Role: $currentRole" else "Z-CAB DUTY MANAGEMENT", 10f, Color.rgb(91, 125, 105)))
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        // Re-apply the selected theme after attaching each shell, including Sign in and approvals.
        applySystemBarTheme()
        body.addView(label(title, 25f, ink, true))
        body.addView(label(subtitle, 14f, Color.rgb(55, 78, 68)))
        body.addView(space(18))
    }

    private fun applySystemBarTheme() {
        val barColor = if (composeNightMode) Color.rgb(11, 21, 17) else Color.rgb(245, 255, 249)
        window.statusBarColor = barColor
        window.navigationBarColor = barColor
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !composeNightMode
        controller.isAppearanceLightNavigationBars = !composeNightMode
    }

    private fun applyDesktopMode() {
        // Both Mobile and Desktop presentation modes stay in portrait.
        // Desktop mode must never rotate the user's phone to landscape.
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    private fun listenAssignedDutyGroups() {
        assignedDutyGroupsListener?.remove()
        dutyGroupStudentCountListeners.values.forEach { it.remove() }
        dutyGroupStudentCountListeners.clear()
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || currentRole !in listOf("driver", "admin")) {
            composeAssignedDutyGroups = emptyList()
            return
        }
        val labels = mapOf(
            "anjuman_school_morning" to "Anjuman School • Morning pickup • 7:30 AM",
            "anjuman_school_afternoon" to "Anjuman School • Second Morning Pick-Up • 8:20 AM",
            "siet_college_morning" to "SIET College • First Shift • 7:00 AM–1:00 PM",
            "siet_college_afternoon" to "SIET College • Second Shift • 11:45 AM–5:30 PM",
            "ahi_academy_morning" to "AHI Academy for Women • Morning",
            "ahi_academy_afternoon" to "AHI Academy for Women • Afternoon",
            "al_hira_model_school_morning" to "Al Hira Model School • Morning",
            "al_hira_model_school_afternoon" to "Al Hira Model School • Afternoon"
        )
        val allowedDutyKeys = labels.keys
        var firstAssignmentSnapshot = true
        var previousAssignedKeys = emptySet<String>()
        val groupsQuery = if (currentRole == "admin") db.collection("dutyGroupControls")
            else db.collection("dutyGroupControls").whereEqualTo("driverUid", uid)
        assignedDutyGroupsListener = groupsQuery.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    toast("Assigned duty groups could not load: ${error.localizedMessage}")
                    composeAssignedDutyGroups = emptyList()
                    return@addSnapshotListener
                }
                val assignedGroups = snapshot?.documents.orEmpty()
                    .mapNotNull { doc ->
                        val dutyKey = doc.getString("dutyKey")?.takeIf { it.isNotBlank() } ?: doc.id
                        // Never show unrelated or legacy duties in the Driver workspace.
                        if (dutyKey !in allowedDutyKeys || (currentRole != "admin" && doc.getString("driverUid") != uid)) return@mapNotNull null
                        ZCabDutyGroupItem(
                            key = dutyKey,
                            title = labels[dutyKey] ?: doc.getString("dutyTitle")?.takeIf { it.isNotBlank() } ?: dutyKey,
                            subtitle = labels[dutyKey] ?: return@mapNotNull null,
                            enabled = doc.getBoolean("enabled") == true,
                            driverUid = doc.getString("driverUid").orEmpty(),
                            driverName = doc.getString("driverName").orEmpty(),
                            tripActive = doc.getBoolean("groupTripActive") == true,
                            liveShareEndsAtMillis = doc.getTimestamp("liveShareEndsAt")?.toDate()?.time ?: 0L
                        )
                    }.distinctBy { it.key }.sortedBy { it.title }
                val currentKeys = assignedGroups.map { it.key }.toSet()
                if (!firstAssignmentSnapshot) {
                    assignedGroups.firstOrNull { it.key !in previousAssignedKeys }?.let { newlyAssigned ->
                        showDriverDutyAssignedNotification(newlyAssigned.title)
                    }
                }
                previousAssignedKeys = currentKeys
                firstAssignmentSnapshot = false
                val countsBeforeRefresh = composeAssignedDutyGroups.associate { it.key to it.studentCount }
                composeAssignedDutyGroups = assignedGroups.map { group ->
                    group.copy(
                        studentCount = dutyGroupStudentCounts[group.key]
                            ?: countsBeforeRefresh[group.key]
                            ?: group.studentCount
                    )
                }
                dutyGroupStudentCountListeners.keys
                    .filter { it !in currentKeys }
                    .toList()
                    .forEach { key -> dutyGroupStudentCountListeners.remove(key)?.remove() }
                assignedGroups.forEach { group ->
                    if (dutyGroupStudentCountListeners[group.key] == null) {
                        dutyGroupStudentCountListeners[group.key] =
                            db.collection("dutyGroupControls").document(group.key).collection("students")
                                .addSnapshotListener { students, studentError ->
                                    if (studentError != null) {
                                        toast("Student count unavailable for ${group.title}: ${studentError.localizedMessage}")
                                    } else if (students != null) {
                                        dutyGroupStudentCounts[group.key] = students.size()
                                        composeAssignedDutyGroups = composeAssignedDutyGroups.map { current ->
                                            if (current.key == group.key) current.copy(studentCount = students.size()) else current
                                        }
                                    }
                                }
                    }
                }
            }
    }

    private fun showDriverDutyAssignedNotification(groupTitle: String) {
        val channelId = "zcab_driver_group_assigned_v2"
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Driver group assignments", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Loud alerts when Admin assigns a school duty group."
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 700, 250, 700, 250, 1000)
                    setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, null)
                }
            )
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), APP_PERMISSION_REQUEST)
            toast("Allow notifications to hear new driver duty assignment alerts.")
            return
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Z-CAB • NEW SCHOOL DUTY")
            .setContentText(groupTitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$groupTitle has been assigned to you. Open My Assigned Duties to view every student, pickup and drop detail."))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(("driver_group_" + groupTitle).hashCode(), notification)
            toast("NEW DUTY ASSIGNED • $groupTitle")
        } catch (_: SecurityException) {
            toast("Enable notifications to receive duty assignment alerts.")
        }
    }

    private fun renderHome() {
        dutyHistoryListener?.remove()
        dutyHistoryListener = null
        currentWorkspace = "Dashboard"
        listenAssignedDutyGroups()
        listenParentDashboardDuties()
        tripListener?.remove()
        approvalsListener?.remove()
        usersListener?.remove()

        composeDutyOn = false
        auth.currentUser?.uid?.let { uid ->
            usersListener = db.collection("users").document(uid).addSnapshotListener { doc, error ->
                if (error == null && doc != null) composeDutyOn = doc.getString("dutyStatus") == "on"
            }
        }

        if (currentRole == "admin") {
            tripListener = db.collection("trips")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        toast("Unable to load trips: ${error.localizedMessage}")
                        return@addSnapshotListener
                    }
                    composeTrips = snapshot?.documents.orEmpty().map { doc ->
                        ZCabTripItem(
                            id = doc.id,
                            child = doc.getString("child") ?: "Passenger",
                            route = doc.getString("route") ?: "",
                            pickup = doc.getString("pickup") ?: "Not set",
                            driver = doc.getString("driverName") ?: "",
                            status = doc.getString("status") ?: "Assigned",
                            update = doc.getString("update") ?: ""
                        )
                    }
                }
            approvalsListener = db.collection("users").addSnapshotListener { snapshot, error ->
                if (error != null) {
                    toast("Unable to load users: ${error.localizedMessage}")
                    return@addSnapshotListener
                }
                composeUsers = snapshot?.documents.orEmpty()
                    .sortedWith(compareBy<com.google.firebase.firestore.DocumentSnapshot> {
                        if ((it.getString("role") ?: "pending") == "pending") 0 else 1
                    }.thenBy { it.getString("displayName") ?: it.getString("email") ?: it.id })
                    .map { doc ->
                        ZCabUserItem(
                            uid = doc.id,
                            name = doc.getString("displayName") ?: "New account",
                            email = doc.getString("email") ?: "",
                            role = doc.getString("role") ?: "pending",
                            requestedRole = doc.getString("requestedRole") ?: "",
                            driverId = doc.getString("driverId").orEmpty(),
                            driverEnabled = doc.getBoolean("driverEnabled") == true,
                            accountEnabled = doc.getBoolean("accountEnabled") != false,
                            accountDisabled = doc.getBoolean("accountDisabled") == true
                        )
                    }
            }
        } else {
            composeUsers = emptyList()
            composeTrips = emptyList()
        }

        setContent {
            MaterialTheme {
                ZCabDutyDashboardScreen(
                    userName = currentName,
                    currentUserUid = auth.currentUser?.uid.orEmpty(),
                    driverId = currentDriverId.ifBlank { "—" },
                    userRole = currentRole,
                    isAdmin = currentRole == "admin",
                    isDutyOn = composeDutyOn,
                    planLabel = "FLEET STATUS • CONNECTED",
                    users = composeUsers,
                    trips = composeTrips,
                    assignedDutyGroups = composeAssignedDutyGroups,
                    parentDuties = composeParentDuties,
                    parentTripUpdates = composeParentTripUpdates,
                    onToggleDuty = { next ->
                        val uid = auth.currentUser?.uid
                        if (uid != null) {
                            db.collection("users").document(uid).update(
                                mapOf("dutyStatus" to if (next) "on" else "off", "dutyUpdatedAt" to Timestamp.now())
                            ).addOnSuccessListener {
                                composeDutyOn = next
                                if (!next) stopAllDriverGps()
                                toast(if (next) "Duty switched ON" else "Duty OFF • GPS stop requested")
                            }.addOnFailureListener { e ->
                                toast("Duty update failed: ${e.localizedMessage}")
                            }
                        }
                    },
                    onOpenMap = {
                        when (currentRole) {
                            "parent", "student" -> renderParentLiveGroupPicker()
                            "driver" -> openDriverLiveMapPicker()
                            else -> openDriverMap()
                        }
                    },
                    onOpenDriverMap = { openDriverLiveMapPicker() },
                    onOpenMyTrips = { if (currentRole in listOf("parent", "student")) renderParent() else showDriverTrips() },
                    onOpenParentWorkspace = { if (currentRole == "admin") renderParentCheck() else renderParent() },
                    onOpenParentMap = {
                        if (currentRole == "admin") renderParentCheck() else renderParentLiveGroupPicker()
                    },
                    onCallDriver = { phone -> dialPhone(phone) },
                    onWhatsAppDriver = { phone, studentName ->
                        openWhatsAppMessage(phone, "Hello, I am the parent of $studentName. Could you please share a trip update?")
                    },
                    onOpenParentDutyMap = { key, title ->
                        showLiveVehicleMap(title, db.collection("dutyGroupControls").document(key))
                    },
                    onOpenDutySchedules = { showDriverDutySchedules() },
                    onOpenAssignedDutyGroups = { showDriverDutySchedules() },
                    onOpenBooking = { showBooking() },
                    onOpenBookingApprovals = { renderBookingApprovals() },
                    onOpenUserApprovals = { renderUserApprovals() },
                    onManageDutyGroups = { renderDutyManagement() },
                    onOpenAllGroupsStudents = { renderAllGroupsAndStudents() },
                    onAllTrips = {
                        currentWorkspace = "Admin"
                        renderShell("All cloud trips", "Admin trip monitoring and management.", true)
                        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                        body.addView(list)
                        listenTrips(list, "admin")
                    },
                    onOpenDutyHistory = { renderDutyHistory() },
                    onCallAdmin = { dialPhone("9940071351") },
                    onWhatsAppAdmin = { openAdminWhatsApp() },
                    onOpenAbout = { renderAbout() },
                    onStartGroupTrip = { key, title -> requestGroupGpsForDuty(key, title) },
                    onStopGroupTrip = { key ->
                        stopGroupGpsSharing(key)
                        logDutyHistory(key, "LIVE_LOCATION_STOPPED", status = "Trip and live location stopped.")
                    },
                    onOpenGroupStudents = { key, title -> renderDutyGroup(key, title) },
                    onAssignGroupDriver = { key, title -> renderDutyGroup(key, title) },
                    onReachedSchool = { key ->
                        sendParentArrivalAlert(key, "CHILD_REACHED_SCHOOL", if (key.endsWith("_morning")) "Morning" else "Afternoon")
                    },
                    onReachedHome = { key ->
                        sendParentArrivalAlert(key, "CHILD_REACHED_HOME", if (key.endsWith("_morning")) "Morning" else "Afternoon")
                    },
                    onWhatsAppGroupUpdate = { key, status -> sendGroupWhatsAppUpdate(key, status) },
                    onSignOut = { signOut() },
                    onOpenPermissions = { renderAppPermissions() },
                    isNightMode = composeNightMode,
                    onToggleNightMode = { enabled ->
                        composeNightMode = enabled
                        getSharedPreferences("zcab_ui_preferences", MODE_PRIVATE)
                            .edit().putBoolean("night_mode", enabled).apply()
                        applySystemBarTheme()
                    }
                )
            }
        }
    }

    private fun renderQuickStudentAssignment(container: LinearLayout) {
        if (currentRole != "admin") {
            container.addView(label("Admin access required.", 12f, Color.rgb(180, 35, 45), true))
            return
        }
        container.removeAllViews()
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(dp(10), dp(8), dp(10), dp(8))
        container.background = GradientDrawable().apply {
            setColor(panel)
            setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(209, 232, 218))
            cornerRadius = dp(16).toFloat()
        }

        val groupOptions = listOf(
            Triple("ahi_academy_morning", "AHI Academy for Women", "Morning"),
            Triple("ahi_academy_afternoon", "AHI Academy for Women", "Afternoon"),
            Triple("anjuman_school_morning", "Anjuman School", "Morning"),
            Triple("anjuman_school_afternoon", "Anjuman School", "Afternoon"),
            Triple("siet_college_morning", "SIET College", "Morning"),
            Triple("siet_college_afternoon", "SIET College", "Afternoon"),
            Triple("al_hira_model_school_morning", "Al Hira Model School", "Morning"),
            Triple("al_hira_model_school_afternoon", "Al Hira Model School", "Afternoon")
        )
        var selected = groupOptions[0]
        val groupButton = dutyOutlineButton("SELECT TARGET GROUP • " + selected.second + " • " + selected.third) { }
        val driverButton = dutyOutlineButton("SELECT APPROVED DRIVER") { }
        val search = input("Search student name")
        val roster = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val countLabel = label("0 STUDENTS SELECTED • MAXIMUM 10 PER GROUP", 11f, if (composeNightMode) Color.rgb(190, 220, 202) else Color.rgb(69, 107, 87), true)
        val candidates = mutableListOf<com.google.firebase.firestore.DocumentSnapshot>()
        var groupHasTestEntries = false
        var reloadCandidates: (() -> Unit)? = null
        val removeTestButton = dutyOutlineButton("REMOVE TEST ENTRIES") { }
        removeTestButton.visibility = View.GONE
        removeTestButton.setOnClickListener {
            val groupRef = db.collection("dutyGroupControls").document(selected.first)
            groupRef.collection("students").get().addOnSuccessListener { currentStudents ->
                val groupTests = currentStudents.documents.filter {
                    (it.getString("studentName") ?: "").trim().let { name -> name.equals("test", ignoreCase = true) || name.startsWith("test ", ignoreCase = true) }
                }
                val sourceTests = candidates.filter {
                    (it.getString("studentName") ?: it.getString("passengerName") ?: "").trim().let { name -> name.equals("test", ignoreCase = true) || name.startsWith("test ", ignoreCase = true) }
                }
                val refs = (groupTests.map { it.reference } + sourceTests.map { it.reference }).distinctBy { it.path }
                if (refs.isEmpty()) {
                    toast("No test entries found for this duty.")
                } else {
                    val names = groupTests.map { it.getString("studentName") ?: "Test entry" } +
                        sourceTests.map { it.getString("studentName") ?: it.getString("passengerName") ?: "Test entry" }
                    AlertDialog.Builder(this)
                        .setTitle("Remove test entries?")
                        .setMessage("Only these test entries will be deleted:\\n" + names.joinToString("\\n"))
                        .setPositiveButton("DELETE TEST ENTRIES") { _, _ ->
                            val batch = db.batch()
                            refs.forEach { batch.delete(it) }
                            batch.commit().addOnSuccessListener {
                                toast(refs.size.toString() + " test entries removed.")
                                reloadCandidates?.invoke()
                            }.addOnFailureListener { e -> toast("Test entries were not removed: " + e.localizedMessage) }
                        }
                        .setNegativeButton("CANCEL", null)
                        .show()
                }
            }.addOnFailureListener { e -> toast("Could not check test entries: " + e.localizedMessage) }
        }
        val selectedIds = linkedSetOf<String>()
        val checkRows = mutableListOf<Pair<com.google.firebase.firestore.DocumentSnapshot, android.widget.CheckBox>>()
        var chosenDriver: AccountOption? = null
        var defaultOwnerDriver: AccountOption? = null
        db.collection("users").whereIn("role", listOf("driver", "admin")).get()
            .addOnSuccessListener { snap ->
                val approved = snap.documents.filter { doc ->
                    doc.getBoolean("accountDisabled") != true &&
                        doc.getBoolean("accountEnabled") != false &&
                        (doc.getString("role") == "driver" ||
                            (doc.getString("role") == "admin" &&
                                (doc.getBoolean("driverEnabled") == true ||
                                    (doc.id == auth.currentUser?.uid && !doc.getString("driverId").isNullOrBlank()))))
                }.map { doc ->
                    AccountOption(
                        doc.id,
                        doc.getString("displayName") ?: "",
                        doc.getString("email") ?: "",
                        doc.getString("driverId")?.takeIf { it.isNotBlank() } ?: "driver"
                    )
                }
                defaultOwnerDriver = approved.firstOrNull {
                    it.role.equals("SPSXTN5N", true) ||
                        it.name.equals("Mohamed Ziaulhaq", true) ||
                        it.uid == auth.currentUser?.uid && currentDriverId.equals("SPSXTN5N", true)
                }
                if (defaultOwnerDriver != null) {
                    chosenDriver = defaultOwnerDriver
                    driverButton.text = "DRIVER • " + defaultOwnerDriver!!.display() + " • DEFAULT"
                }
            }.addOnFailureListener { e ->
                toast("Default owner-driver could not load: " + e.localizedMessage)
            }

        fun refreshCount() {
            countLabel.text = selectedIds.size.toString() + " STUDENTS SELECTED • MAXIMUM 10 PER GROUP"
        }
        fun refreshTestDeleteVisibility() {
            removeTestButton.visibility = if (groupHasTestEntries || candidates.any {
                (it.getString("studentName") ?: it.getString("passengerName") ?: "").trim().let { name -> name.equals("test", ignoreCase = true) || name.startsWith("test ", ignoreCase = true) }
            }) View.VISIBLE else View.GONE
        }
        fun showCandidates() {
            val query = search.text.toString().trim().lowercase(Locale.ROOT)
            checkRows.forEach { (doc, check) ->
                check.visibility = if (query.isBlank() || (doc.getString("studentName") ?: doc.getString("passengerName") ?: "").lowercase(Locale.ROOT).contains(query)) View.VISIBLE else View.GONE
            }
        }
        fun loadCandidates() {
            roster.removeAllViews()
            candidates.clear()
            groupHasTestEntries = false
            removeTestButton.visibility = View.GONE
            selectedIds.clear()
            checkRows.clear()
            refreshCount()
            roster.addView(label("Loading available students…", 11f, Color.rgb(69, 107, 87)))
            val institutionScheduleKey = selected.first.removeSuffix("_morning").removeSuffix("_afternoon")
            val scheduleKeys = listOf(institutionScheduleKey, selected.first).distinct()
            val groupRef = db.collection("dutyGroupControls").document(selected.first)
            db.collection("dutySchedules").whereIn("scheduleKey", scheduleKeys).get()
                .addOnSuccessListener { schedules ->
                    groupRef.collection("students").get().addOnSuccessListener { current ->
                        groupHasTestEntries = current.documents.any {
                            (it.getString("studentName") ?: "").trim().let { name -> name.equals("test", ignoreCase = true) || name.startsWith("test ", ignoreCase = true) }
                        }
                        val alreadyAdded = current.documents.mapNotNull { it.getString("sourceScheduleId") }.toSet()
                        val available = schedules.documents.distinctBy { it.id }.filter { it.id !in alreadyAdded }
                        candidates.clear()
                        candidates.addAll(available)
                        refreshTestDeleteVisibility()
                        roster.removeAllViews()
                        if (available.isEmpty()) {
                            db.collection("bookings").whereEqualTo("status", "Pending").get()
                                .addOnSuccessListener { bookingSnapshot ->
                                    val alreadyAssignedBookingIds = current.documents.mapNotNull { it.getString("bookingId") }.toSet()
                                    val pending = bookingSnapshot.documents.filter { booking ->
                                        !booking.getString("passengerName").isNullOrBlank() &&
                                            !booking.getString("parentUid").isNullOrBlank() &&
                                            booking.id !in alreadyAssignedBookingIds &&
                                            booking.getString("groupKey").isNullOrBlank()
                                    }
                                    candidates.clear()
                                    candidates.addAll(pending)
                                    refreshTestDeleteVisibility()
                                    roster.removeAllViews()
                                    if (pending.isEmpty()) {
                                        roster.addView(label("NO AVAILABLE STUDENTS", 12f, Color.rgb(180, 83, 9), true))
                                        roster.addView(label("No unassigned monthly schedules or pending parent booking requests are available for " + selected.second + " • " + selected.third + ". Approve a booking or add a student manually.", 11f, Color.rgb(69, 107, 87)))
                                    } else {
                                        roster.addView(label(pending.size.toString() + " PENDING BOOKING STUDENTS", 10f, Color.rgb(69, 107, 87), true))
                                        pending.forEach { doc ->
                                            val check = android.widget.CheckBox(this).apply {
                                                text = (doc.getString("passengerName") ?: "Student") + " • " + (displayIndiaTime(doc.getString("pickupTime").orEmpty()).let { if (it == "Not set") "Pickup time not set" else it })
                                                textSize = 14f
                                                minHeight = dp(48)
                                                setPadding(dp(10), dp(7), dp(10), dp(7))
                                                buttonTintList = android.content.res.ColorStateList.valueOf(if (composeNightMode) Color.rgb(16, 185, 129) else Color.rgb(5, 150, 105))
                                                setTextColor(if (composeNightMode) Color.rgb(235, 245, 239) else Color.rgb(25, 55, 42))
                                                setOnCheckedChangeListener { _, checked ->
                                                    if (checked && selectedIds.size >= 10) {
                                                        isChecked = false
                                                        toast("A duty group can contain a maximum of 10 students.")
                                                    } else {
                                                        if (checked) selectedIds.add(doc.id) else selectedIds.remove(doc.id)
                                                        refreshCount()
                                                    }
                                                }
                                            }
                                            checkRows.add(doc to check)
                                            roster.addView(check)
                                        }
                                        showCandidates()
                                    }
                                }
                                .addOnFailureListener { e ->
                                    roster.removeAllViews()
                                    roster.addView(label("Could not load pending booking students: " + e.localizedMessage, 11f, Color.rgb(180, 35, 45)))
                                }
                        } else {
                            available.forEach { doc ->
                                val name = doc.getString("studentName") ?: "Student"
                                val check = android.widget.CheckBox(this).apply {
                                    text = name + "  •  " + (displayIndiaTime(doc.getString("pickupTime").orEmpty()).let { if (it == "Not set") "Pickup time not set" else it })
                                    textSize = 14f
                                    minHeight = dp(48)
                                    setPadding(dp(10), dp(7), dp(10), dp(7))
                                    buttonTintList = android.content.res.ColorStateList.valueOf(if (composeNightMode) Color.rgb(16, 185, 129) else Color.rgb(5, 150, 105))
                                    setTextColor(if (composeNightMode) Color.rgb(235, 245, 239) else Color.rgb(25, 55, 42))
                                    setOnCheckedChangeListener { _, checked ->
                                        if (checked) {
                                            if (selectedIds.size >= 10) {
                                                setOnCheckedChangeListener(null)
                                                isChecked = false
                                                setOnCheckedChangeListener { _, nowChecked ->
                                                    if (nowChecked) selectedIds.add(doc.id) else selectedIds.remove(doc.id)
                                                    refreshCount()
                                                }
                                                toast("A duty group can contain a maximum of 10 students.")
                                            } else selectedIds.add(doc.id)
                                        } else selectedIds.remove(doc.id)
                                        refreshCount()
                                    }
                                }
                                checkRows.add(doc to check)
                                roster.addView(check)
                            }
                            showCandidates()
                        }
                    }.addOnFailureListener { e ->
                        roster.removeAllViews()
                        roster.addView(label("Could not read this group's current roster: " + e.localizedMessage, 11f, Color.rgb(180, 35, 45)))
                    }
                }.addOnFailureListener { e ->
                    roster.removeAllViews()
                    roster.addView(label("Student schedules could not load: " + e.localizedMessage, 11f, Color.rgb(180, 35, 45)))
                }
        }

        reloadCandidates = { loadCandidates() }
        groupButton.setOnClickListener {
            AlertDialog.Builder(this).setTitle("Step 1 • Target group")
                .setItems(groupOptions.map { it.second + " • " + it.third }.toTypedArray()) { _, index ->
                    selected = groupOptions[index]
                    groupButton.text = "TARGET GROUP • " + selected.second + " • " + selected.third
                    chosenDriver = defaultOwnerDriver
                    driverButton.text = defaultOwnerDriver?.let { "DRIVER • " + it.display() + " • DEFAULT" }
                        ?: "SELECT APPROVED DRIVER"
                    loadCandidates()
                }.show()
        }
        driverButton.setOnClickListener {
            db.collection("users").whereIn("role", listOf("driver", "admin")).get()
                .addOnSuccessListener { snap ->
                    val options = snap.documents.filter { doc ->
                        doc.getBoolean("accountDisabled") != true && doc.getBoolean("accountEnabled") != false &&
                            (doc.getString("role") == "driver" || (doc.getString("role") == "admin" && (doc.getBoolean("driverEnabled") == true || (doc.id == auth.currentUser?.uid && !doc.getString("driverId").isNullOrBlank()))))
                    }.map { doc ->
                        AccountOption(doc.id, doc.getString("displayName") ?: "", doc.getString("email") ?: "",
                            doc.getString("driverId")?.takeIf { it.isNotBlank() } ?: "driver")
                    }
                    if (options.isEmpty()) toast("No approved drivers found.")
                    else AlertDialog.Builder(this).setTitle("Choose approved driver")
                        .setItems(options.map { it.display() + " • " + it.email }.toTypedArray()) { _, index ->
                            chosenDriver = options[index]
                            driverButton.text = "DRIVER • " + options[index].display()
                        }.show()
                }.addOnFailureListener { e -> toast("Driver list could not load: " + e.localizedMessage) }
        }

        container.addView(label("STEP 1 • TARGET GROUP & DRIVER", 11f, Color.rgb(22, 132, 76), true))
        container.addView(groupButton, LinearLayout.LayoutParams(-1, dp(42)))
        container.addView(space(5))
        container.addView(driverButton, LinearLayout.LayoutParams(-1, dp(42)))
        container.addView(space(8))
        container.addView(label("STEP 2 • PICK STUDENTS", 11f, Color.rgb(22, 132, 76), true))
        container.addView(search, LinearLayout.LayoutParams(-1, dp(42)))
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { showCandidates() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        container.addView(countLabel)
        container.addView(removeTestButton, LinearLayout.LayoutParams(-1, dp(40)))
        val rosterScroll = object : android.widget.ScrollView(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val limitedHeight = View.MeasureSpec.makeMeasureSpec(dp(150), View.MeasureSpec.AT_MOST)
                super.onMeasure(widthMeasureSpec, limitedHeight)
            }
        }.apply {
            isFillViewport = false
            addView(roster)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        container.addView(rosterScroll)
        container.addView(dutyOutlineButton("PICK FROM EXISTING APPROVED PARENTS / STUDENTS") {
            showExistingApprovedParentStudentPicker(selected.first, selected.second, selected.third, chosenDriver)
        }, LinearLayout.LayoutParams(-1, dp(46)))
        container.addView(dutyOutlineButton("IMPORT FROM GOOGLE CONTACTS") {
            AlertDialog.Builder(this).setTitle("Import one selected contact")
                .setMessage("Android opens its contact picker. Z-CAB reads and saves only the contact you choose (name and phone number), checks matching phone numbers, and lets you link it to a Morning or Afternoon group. Your full phonebook is not uploaded or scanned.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("CHOOSE CONTACT") { _, _ -> openCustomerContactPicker() }.show()
        }, LinearLayout.LayoutParams(-1, dp(46)))
        container.addView(space(5))
        container.addView(label("STEP 3 • ASSIGN SELECTED STUDENTS", 11f, Color.rgb(22, 132, 76), true))
        val assignButton = button("ASSIGN SELECTED TO GROUP")
        assignButton.setOnClickListener {
            val driver = chosenDriver
            if (driver == null) { toast("Select an approved driver first."); return@setOnClickListener }
            if (selectedIds.isEmpty()) { toast("Select at least one student."); return@setOnClickListener }
            val groupRef = db.collection("dutyGroupControls").document(selected.first)
            assignButton.isEnabled = false
            groupRef.collection("students").get().addOnSuccessListener { existing ->
                if (existing.size() + selectedIds.size > 10) {
                    assignButton.isEnabled = true
                    toast("This group has room for only " + (10 - existing.size()).coerceAtLeast(0) + " more students.")
                    return@addOnSuccessListener
                }
                val batch = db.batch()
                val chosen = candidates.filter { it.id in selectedIds }
                chosen.forEach { doc ->
                    val row = hashMapOf<String, Any>(
                        "studentName" to (doc.getString("studentName") ?: doc.getString("passengerName") ?: "Student"),
                        "parentName" to (doc.getString("parentName") ?: ""),
                        "parentPhone" to (doc.getString("parentPhone") ?: doc.getString("contactNumber") ?: ""),
                        "pickupAddress" to (doc.getString("locationUrl") ?: doc.getString("pickupAddress") ?: ""),
                        "pickupMapUrl" to (doc.getString("locationUrl") ?: doc.getString("pickupAddress") ?: ""),
                        "dropAddress" to (doc.getString("dropAddress") ?: ""),
                        "dropMapUrl" to (doc.getString("dropMapUrl") ?: ""),
                        "pickupTime" to (doc.getString("pickupTime") ?: ""),
                        "dropTime" to (doc.getString("dropTime") ?: ""),
                        "source" to (if (doc.contains("passengerName")) "booking" else "monthly_schedule"),
                        "sourceScheduleId" to doc.id,
                        "bookingId" to (if (doc.contains("passengerName")) doc.id else ""),
                        "parentUid" to (doc.getString("parentUid") ?: ""),
                        "shiftName" to selected.third,
                        "scheduleDays" to "EVERY_DAY",
                        "active" to true,
                        "createdBy" to (auth.currentUser?.uid ?: ""),
                        "createdAt" to Timestamp.now(),
                        "updatedAt" to Timestamp.now()
                    )
                    batch.set(groupRef.collection("students").document(doc.id), row)
                    if (doc.contains("passengerName")) {
                        batch.update(db.collection("bookings").document(doc.id), mapOf(
                            "status" to "Approved",
                            "reviewedBy" to (auth.currentUser?.uid ?: ""),
                            "reviewedAt" to Timestamp.now(),
                            "groupKey" to selected.first,
                            "groupTitle" to selected.second + " • " + selected.third,
                            "groupStudentId" to doc.id,
                            "assignedToGroupAt" to Timestamp.now(),
                            "updatedAt" to Timestamp.now()
                        ))
                    }
                }
                val assignment = mapOf(
                    "dutyKey" to selected.first,
                    "dutyTitle" to selected.second.uppercase(Locale.getDefault()) + " GROUP",
                    "driverUid" to driver.uid,
                    "driverName" to driver.display(),
                    "enabled" to true,
                    "shiftName" to selected.third,
                    "scheduleDays" to "EVERY_DAY",
                    "updatedBy" to (auth.currentUser?.uid ?: ""),
                    "updatedAt" to Timestamp.now()
                )
                batch.set(groupRef, assignment, com.google.firebase.firestore.SetOptions.merge())
                batch.commit().addOnSuccessListener {
                    logDutyHistory(selected.first, "STUDENTS_ASSIGNED", status = chosen.size.toString() + " students assigned to " + driver.display())
                    toast(chosen.size.toString() + " students assigned to " + selected.second + " • " + selected.third)
                    selectedIds.clear()
                    loadCandidates()
                    assignButton.isEnabled = true
                }.addOnFailureListener { e ->
                    assignButton.isEnabled = true
                    toast("Assignment failed: " + e.localizedMessage)
                }
            }.addOnFailureListener { e ->
                assignButton.isEnabled = true
                toast("Could not check group capacity: " + e.localizedMessage)
            }
        }
        container.addView(assignButton, LinearLayout.LayoutParams(-1, dp(46)))
        container.addView(space(5))
        container.addView(dutyOutlineButton("+ ADD / MANAGE GROUPS & STUDENTS") { renderAllGroupsAndStudents() },
            LinearLayout.LayoutParams(-1, dp(40)))
        loadCandidates()
    }

    private fun showExistingApprovedParentStudentPicker(
        targetGroupKey: String,
        targetGroupTitle: String,
        shiftName: String,
        selectedDriver: AccountOption?
    ) {
        if (currentRole != "admin") {
            toast("Admin access required.")
            return
        }
        val sourceGroupKeys = listOf(
            "anjuman_school_morning", "anjuman_school_afternoon",
            "siet_college_morning", "siet_college_afternoon",
            "ahi_academy_morning", "ahi_academy_afternoon",
            "al_hira_model_school_morning", "al_hira_model_school_afternoon"
        ).filter { it != targetGroupKey }
        val choices = mutableListOf<Pair<String, () -> Unit>>()
        val seenSourcePaths = mutableSetOf<String>()
        var pendingLoads = sourceGroupKeys.size + 1

        fun finishOneLoad() {
            pendingLoads--
            if (pendingLoads != 0) return
            if (choices.isEmpty()) {
                toast("No approved parent or existing student records were found.")
                return
            }
            AlertDialog.Builder(this)
                .setTitle("Pick an existing parent or student")
                .setItems(choices.map { it.first }.toTypedArray()) { _, index ->
                    choices.getOrNull(index)?.second?.invoke()
                }
                .setNegativeButton("CANCEL", null)
                .show()
        }

        sourceGroupKeys.forEach { sourceGroupKey ->
            db.collection("dutyGroupControls").document(sourceGroupKey).collection("students").get()
                .addOnSuccessListener { snapshot ->
                    snapshot.documents.forEach { student ->
                        val sourcePath = student.reference.path
                        if (seenSourcePaths.add(sourcePath)) {
                            val studentName = student.getString("studentName").orEmpty().ifBlank { "Student" }
                            val parentName = student.getString("parentName").orEmpty()
                            val labelText = "STUDENT • $studentName" +
                                (if (parentName.isBlank()) "" else " • Parent: $parentName") +
                                " • Saved in " + sourceGroupKey.replace('_', ' ')
                            choices.add(labelText to {
                                addExistingRosterStudentToGroup(
                                    student, sourceGroupKey, targetGroupKey, targetGroupTitle, shiftName, selectedDriver
                                )
                            })
                        }
                    }
                    finishOneLoad()
                }
                .addOnFailureListener { error ->
                    toast("Could not read one existing student list: " + error.localizedMessage)
                    finishOneLoad()
                }
        }

        db.collection("users").whereIn("role", listOf("parent", "student")).get()
            .addOnSuccessListener { snapshot ->
                snapshot.documents.filter { doc ->
                    doc.getBoolean("accountDisabled") != true && doc.getBoolean("accountEnabled") != false
                }.forEach { account ->
                    val accountName = account.getString("displayName").orEmpty().ifBlank { "Approved account" }
                    val role = account.getString("role").orEmpty()
                    val kind = if (role == "parent") "PARENT ACCOUNT" else "STUDENT ACCOUNT"
                    choices.add("$kind • $accountName" to {
                        addApprovedAccountToDutyGroup(
                            account, targetGroupKey, targetGroupTitle, shiftName, selectedDriver
                        )
                    })
                }
                finishOneLoad()
            }
            .addOnFailureListener { error ->
                toast("Could not load approved parent/student accounts: " + error.localizedMessage)
                finishOneLoad()
            }
    }

    private fun addExistingRosterStudentToGroup(
        source: com.google.firebase.firestore.DocumentSnapshot,
        sourceGroupKey: String,
        targetGroupKey: String,
        targetGroupTitle: String,
        shiftName: String,
        selectedDriver: AccountOption?
    ) {
        val targetStudents = db.collection("dutyGroupControls").document(targetGroupKey).collection("students")
        targetStudents.get().addOnSuccessListener { existing ->
            if (existing.size() >= 10) {
                toast("This group already has 10 students.")
                return@addOnSuccessListener
            }
            val sourcePath = source.reference.path
            val studentName = source.getString("studentName").orEmpty()
            val parentUid = source.getString("parentUid").orEmpty()
            val duplicate = existing.documents.any { row ->
                row.getString("sourceExistingPath") == sourcePath ||
                    (studentName.isNotBlank() && row.getString("studentName").equals(studentName, true) &&
                        parentUid.isNotBlank() && row.getString("parentUid") == parentUid)
            }
            if (duplicate) {
                toast("This student is already in the selected group.")
                return@addOnSuccessListener
            }
            val row = (source.data ?: emptyMap<String, Any>()).toMutableMap()
            row["source"] = "existing_roster"
            row["sourceExistingPath"] = sourcePath
            row["sourceExistingGroupKey"] = sourceGroupKey
            row["shiftName"] = shiftName
            row["active"] = true
            row["createdBy"] = auth.currentUser?.uid ?: ""
            row["createdAt"] = Timestamp.now()
            row["updatedAt"] = Timestamp.now()
            targetStudents.add(row).addOnSuccessListener { newStudent ->
                ensureDefaultDriverForGroup(targetGroupKey, targetGroupTitle, shiftName, selectedDriver)
                logDutyHistory(targetGroupKey, "STUDENT_ADDED", newStudent, "Existing student copied from " + sourceGroupKey)
                toast(studentName.ifBlank { "Student" } + " added. Original saved record was kept.")
            }.addOnFailureListener { error ->
                toast("Could not add existing student: " + error.localizedMessage)
            }
        }.addOnFailureListener { error ->
            toast("Could not check group capacity: " + error.localizedMessage)
        }
    }

    private fun addApprovedAccountToDutyGroup(
        account: com.google.firebase.firestore.DocumentSnapshot,
        targetGroupKey: String,
        targetGroupTitle: String,
        shiftName: String,
        selectedDriver: AccountOption?
    ) {
        val accountName = account.getString("displayName").orEmpty().ifBlank { "Approved parent" }
        val role = account.getString("role").orEmpty()
        val savedStudentName = account.getString("studentName").orEmpty()
        val nameInput = EditText(this).apply {
            hint = "Student full name"
            setText(savedStudentName)
            setSingleLine(true)
        }
        val needsStudentName = role == "parent" && savedStudentName.isBlank()
        if (needsStudentName) {
            AlertDialog.Builder(this)
                .setTitle("Student name • " + accountName)
                .setMessage("Enter the student name linked to this approved parent. The existing parent account will not be changed.")
                .setView(nameInput)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("CONTINUE") { _, _ ->
                    val entered = nameInput.text.toString().trim()
                    if (entered.isBlank()) toast("Enter the student name.")
                    else saveApprovedAccountStudentRow(account, entered, targetGroupKey, targetGroupTitle, shiftName, selectedDriver)
                }
                .show()
        } else {
            val studentName = savedStudentName.ifBlank { accountName }
            saveApprovedAccountStudentRow(account, studentName, targetGroupKey, targetGroupTitle, shiftName, selectedDriver)
        }
    }

    private fun saveApprovedAccountStudentRow(
        account: com.google.firebase.firestore.DocumentSnapshot,
        studentName: String,
        targetGroupKey: String,
        targetGroupTitle: String,
        shiftName: String,
        selectedDriver: AccountOption?
    ) {
        val targetStudents = db.collection("dutyGroupControls").document(targetGroupKey).collection("students")
        targetStudents.get().addOnSuccessListener { existing ->
            if (existing.size() >= 10) {
                toast("This group already has 10 students.")
                return@addOnSuccessListener
            }
            val accountRole = account.getString("role").orEmpty()
            val parentUid = if (accountRole == "parent") account.id
                else account.getString("parentUid").orEmpty().ifBlank { account.id }
            val parentName = if (accountRole == "parent") account.getString("displayName").orEmpty()
                else account.getString("parentName").orEmpty().ifBlank { account.getString("displayName").orEmpty() }
            val phone = account.getString("phoneNumber").orEmpty()
                .ifBlank { account.getString("phone").orEmpty() }
                .ifBlank { account.getString("contactNumber").orEmpty() }
            val duplicate = existing.documents.any { row ->
                row.getString("parentUid") == parentUid &&
                    row.getString("studentName").equals(studentName, true)
            }
            if (duplicate) {
                toast("This student is already in the selected group.")
                return@addOnSuccessListener
            }
            val row = hashMapOf<String, Any>(
                "studentName" to studentName,
                "parentName" to parentName,
                "parentPhone" to phone,
                "parentUid" to parentUid,
                "pickupAddress" to account.getString("pickupAddress").orEmpty(),
                "pickupMapUrl" to account.getString("pickupMapUrl").orEmpty(),
                "dropAddress" to account.getString("dropAddress").orEmpty(),
                "dropMapUrl" to account.getString("dropMapUrl").orEmpty(),
                "pickupTime" to account.getString("pickupTime").orEmpty(),
                "dropTime" to account.getString("dropTime").orEmpty(),
                "shiftName" to shiftName,
                "source" to "approved_account",
                "sourceAccountUid" to account.id,
                "active" to true,
                "createdBy" to (auth.currentUser?.uid ?: ""),
                "createdAt" to Timestamp.now(),
                "updatedAt" to Timestamp.now()
            )
            targetStudents.add(row).addOnSuccessListener { newStudent ->
                ensureDefaultDriverForGroup(targetGroupKey, targetGroupTitle, shiftName, selectedDriver)
                logDutyHistory(targetGroupKey, "STUDENT_ADDED", newStudent, "Existing approved account linked")
                toast(studentName + " added using the existing approved account. No account was duplicated.")
            }.addOnFailureListener { error ->
                toast("Could not add approved account: " + error.localizedMessage)
            }
        }.addOnFailureListener { error ->
            toast("Could not check group capacity: " + error.localizedMessage)
        }
    }

    private fun ensureDefaultDriverForGroup(
        groupKey: String,
        groupTitle: String,
        shiftName: String,
        selectedDriver: AccountOption?
    ) {
        if (selectedDriver == null) {
            toast("Student added. Choose an approved driver in Step 1 to assign this group.")
            return
        }
        db.collection("dutyGroupControls").document(groupKey).set(
            mapOf(
                "dutyKey" to groupKey,
                "dutyTitle" to groupTitle.uppercase(Locale.getDefault()) + " GROUP",
                "driverUid" to selectedDriver.uid,
                "driverName" to selectedDriver.display(),
                "enabled" to true,
                "shiftName" to shiftName,
                "scheduleDays" to "EVERY_DAY",
                "updatedBy" to (auth.currentUser?.uid ?: ""),
                "updatedAt" to Timestamp.now()
            ),
            com.google.firebase.firestore.SetOptions.merge()
        ).addOnFailureListener { error ->
            toast("Student added, but driver assignment needs retry: " + error.localizedMessage)
        }
    }

    private fun renderAllGroupsAndStudents() {
        if (currentRole != "admin") {
            toast("Admin access required.")
            return
        }
        currentWorkspace = "All groups & students"
        renderShell("ALL GROUPS & STUDENTS", "Manage institutions • student roster and daily operations.", true)

        val accountCard = card()
                val driverIdLabel = label("Driver ID: Loading…", 12f, Color.rgb(69, 107, 87))
        accountCard.addView(driverIdLabel)
        auth.currentUser?.uid?.let { uid ->
            db.collection("users").document(uid).get().addOnSuccessListener { profile ->
                driverIdLabel.text = "Driver ID: " + profile.getString("driverId").orEmpty().ifBlank { "Not assigned" }
            }.addOnFailureListener {
                driverIdLabel.text = "Driver ID: unavailable"
            }
        }
        body.addView(accountCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        val add = button("+ ADD / MANAGE INSTITUTION & DUTIES")
        add.setOnClickListener { renderDutyManagement() }
        body.addView(add, LinearLayout.LayoutParams(-1, dp(48)))

        body.addView(space(8))
        body.addView(dutyOutlineButton("IMPORT FROM GOOGLE CONTACTS") {
            AlertDialog.Builder(this).setTitle("Import one selected contact")
                .setMessage("Android will open its contact picker. Z-CAB reads and saves only the contact you choose (name and phone number), then checks existing customer numbers before adding it. Your full phonebook is not uploaded or scanned.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("CHOOSE CONTACT") { _, _ -> openCustomerContactPicker() }.show()
        }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(8))
        val backupActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        backupActions.addView(dutyOutlineButton("BACKUP CUSTOMER LIST") { startCustomerBackup() },
            LinearLayout.LayoutParams(0, dp(46), 1f))
        backupActions.addView(space(6))
        backupActions.addView(dutyOutlineButton("RESTORE CUSTOMER LIST") { startCustomerRestore() },
            LinearLayout.LayoutParams(0, dp(46), 1f))
        body.addView(backupActions)
        body.addView(label("Backup saves the Z-CAB customer roster to a file or Google Drive. Restore adds missing customers only; it never deletes existing records.", 10f, Color.rgb(69, 107, 87)))
        body.addView(space(8))

        // Reuse the existing Admin-wide school roster renderer: all eight school shifts,
        // live student records, attendance, parent contact, pickup/drop details and edit actions.
        renderAssignedDutyGroups(body, onlyCurrentDriver = false)
        body.addView(space(8))
    }

    private fun showAddStudentDialog(groupKey: String, groupTitle: String) {
        val groupRef = db.collection("dutyGroupControls").document(groupKey)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        val name = input("Student full name")
        val guardian = input("Parent / guardian name")
        val phone = input("Parent phone number")
        val pickup = input("Pickup address")
        val drop = input("Drop / school address")
        val pickupTime = input("Pickup time (optional)")
        val dropTime = input("Drop time (optional)")
        listOf(name, guardian, phone, pickup, drop, pickupTime, dropTime).forEach {
            form.addView(it)
            form.addView(space(7))
        }
        val scroll = ScrollView(this).apply { addView(form) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("ADD NEW STUDENT • " + groupTitle)
            .setView(scroll)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("SAVE STUDENT", null)
            .create()
        dialog.setOnShowListener {
            val save = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            save.setOnClickListener {
                val studentName = name.text.toString().trim()
                val parentName = guardian.text.toString().trim()
                val parentPhone = phone.text.toString().trim()
                val pickupAddress = pickup.text.toString().trim()
                val dropAddress = drop.text.toString().trim()
                if (studentName.isBlank() || parentName.isBlank() || parentPhone.isBlank() ||
                    pickupAddress.isBlank() || dropAddress.isBlank()) {
                    toast("Enter student, parent, phone, pickup and drop details.")
                    return@setOnClickListener
                }
                save.isEnabled = false
                val students = groupRef.collection("students")
                students.get().addOnSuccessListener { existing ->
                    if (existing.size() >= 10) {
                        save.isEnabled = true
                        toast("This group already has 10 students.")
                        return@addOnSuccessListener
                    }
                    val row = hashMapOf<String, Any>(
                        "studentName" to studentName,
                        "parentName" to parentName,
                        "parentPhone" to parentPhone,
                        "pickupAddress" to pickupAddress,
                        "dropAddress" to dropAddress,
                        "pickupTime" to pickupTime.text.toString().trim(),
                        "dropTime" to dropTime.text.toString().trim(),
                        "source" to "manual",
                        "active" to true,
                        "createdBy" to (auth.currentUser?.uid ?: ""),
                        "createdAt" to Timestamp.now(),
                        "updatedAt" to Timestamp.now()
                    )
                    db.collection("bookings").whereEqualTo("contactNumber", parentPhone).get()
                        .addOnSuccessListener { matches ->
                            val parentUid = matches.documents
                                .sortedByDescending { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
                                .firstOrNull()?.getString("parentUid")
                            if (!parentUid.isNullOrBlank()) row["parentUid"] = parentUid
                            students.add(row).addOnSuccessListener { newStudent ->
                                logDutyHistory(groupKey, "STUDENT_ADDED", newStudent, "Student added")
                                dialog.dismiss()
                                toast(if (parentUid.isNullOrBlank())
                                    "Student added. No matching parent account found; verify the phone number."
                                else "Student added and linked to parent.")
                            }.addOnFailureListener { e ->
                                save.isEnabled = true
                                toast("Save failed: " + e.localizedMessage)
                            }
                        }.addOnFailureListener { e ->
                            save.isEnabled = true
                            toast("Parent account lookup failed: " + e.localizedMessage)
                        }
                }.addOnFailureListener { e ->
                    save.isEnabled = true
                    toast("Could not check group size: " + e.localizedMessage)
                }
            }
        }
        dialog.show()
    }

    private fun renderDutyGroup(groupKey: String, groupTitle: String) {
        groupStudentsListener?.remove()
        groupStudentsListener = null
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Duty Group"
        currentDutyGroupKey = groupKey
        currentDutyGroupTitle = groupTitle
        val institutionFromKey = groupKey.removePrefix("custom_")
            .removeSuffix("_morning").removeSuffix("_afternoon")
            .split('_').filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase(Locale.getDefault()) } }
        fun cleanGroupName(raw: String): String {
            val cleaned = raw
                .replace(Regex("""\s*[•|/-]?\s*\d{1,2}:\d{2}\s*(AM|PM|am|pm)?\s*$"""), "")
                .replace(Regex("""\s*[•|/-]?\s*\d{1,2}\s*(AM|PM|am|pm)\s*$"""), "")
                .trim(' ', '•', '|', '-', '/')
            return cleaned.takeIf { it.isNotBlank() && !it.equals("GROUP duty --", true) &&
                !it.equals("GROUP DUTY --", true) && !it.contains(" --") } ?: institutionFromKey
        }
        val fallbackGroupTitle = cleanGroupName(groupTitle.substringBefore(" •"))
        renderShell(fallbackGroupTitle, "Driver assigned group • maximum 10 students • pickup and drop schedule", true)
        body.addView(dutyOutlineButton("← HOME • BACK TO Z-CAB DASHBOARD") {
            groupStudentsListener?.remove()
            groupStudentsListener = null
            renderHome()
        }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(8))
        body.addView(label("GROUP STUDENTS", 16f, gold, true))
        val groupRef = db.collection("dutyGroupControls").document(groupKey)
        body.addView(label("EDIT GROUP NAME", 13f, gold, true))
        val groupName = input("Enter or edit group name").apply { setText(fallbackGroupTitle) }
        groupRef.get().addOnSuccessListener { saved ->
            val institution = saved.getString("institutionName").orEmpty().trim()
            val savedTitle = saved.getString("dutyTitle").orEmpty().trim()
            val resolvedTitle = when {
                institution.isNotBlank() -> institution.uppercase(Locale.getDefault()) + " GROUP"
                savedTitle.isNotBlank() -> cleanGroupName(savedTitle)
                else -> fallbackGroupTitle
            }
            groupName.setText(resolvedTitle)
            if (savedTitle.isNotBlank() && savedTitle != resolvedTitle &&
                Regex("""\\d{1,2}:\\d{2}\\s*(AM|PM|am|pm)?\\s*$""").containsMatchIn(savedTitle)) {
                groupRef.set(mapOf("dutyTitle" to resolvedTitle, "updatedAt" to Timestamp.now()),
                    com.google.firebase.firestore.SetOptions.merge())
            }
        }
        body.addView(groupName)
        body.addView(space(5))
        body.addView(dutyOutlineButton("SAVE GROUP NAME") {
            val editedName = groupName.text.toString().trim()
            if (editedName.isBlank()) toast("Enter a group name.")
            else groupRef.set(mapOf("dutyKey" to groupKey, "dutyTitle" to editedName, "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()), com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener { toast("Group name updated"); renderDutyGroup(groupKey, editedName) }
                .addOnFailureListener { e -> toast("Group name update failed: " + e.localizedMessage) }
        }, LinearLayout.LayoutParams(-1, dp(42)))
        val assigned = label("Assigned driver: Loading…", 12f, Color.rgb(30, 60, 45), true)
        body.addView(assigned)
        val driverOptions = mutableListOf<AccountOption>()
        var chosenDriver: AccountOption? = null
        val assign = dutyOutlineButton("ASSIGN DRIVER") {
            if (driverOptions.isEmpty()) toast("No approved drivers found.") else AlertDialog.Builder(this).setTitle("Assign group driver").setItems(driverOptions.map { it.display() + " • " + it.email }.toTypedArray()) { _, index ->
                val d = driverOptions[index]
                groupRef.get().addOnSuccessListener { saved ->
                    val savedTitle = saved.getString("dutyTitle")?.takeIf { it.isNotBlank() } ?: groupTitle
                    val shiftTime = when (groupKey) {
                        "anjuman_school_morning" -> "07:30"
                        "anjuman_school_afternoon" -> "08:20"
                        "siet_college_morning" -> "07:00"
                        "siet_college_afternoon" -> "11:45"
                        else -> saved.getString("scheduleTime").orEmpty()
                    }
                    val shiftName = if (groupKey == "anjuman_school_afternoon") "Morning" else if (groupKey.endsWith("_morning")) "Morning" else "Afternoon"
                    val assignment = hashMapOf<String, Any>(
                        "dutyKey" to groupKey, "dutyTitle" to savedTitle,
                        "driverUid" to d.uid, "driverName" to d.display(),
                        "enabled" to true, "shiftName" to shiftName,
                        "scheduleDays" to "EVERY_DAY",
                        "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()
                    )
                    if (shiftTime.isNotBlank()) assignment["scheduleTime"] = shiftTime
                    groupRef.set(assignment, com.google.firebase.firestore.SetOptions.merge()).addOnSuccessListener {
                        chosenDriver = d
                        assigned.text = "Assigned driver: " + d.display()
                        groupRef.collection("students").get().addOnSuccessListener { rosterSnapshot ->
                            val batch = db.batch()
                            rosterSnapshot.documents.forEach { student ->
                                val updates = hashMapOf<String, Any>(
                                    "shiftName" to shiftName, "scheduleDays" to "EVERY_DAY",
                                    "reminderEnabled" to true, "updatedAt" to Timestamp.now()
                                )
                                if (shiftTime.isNotBlank() && student.getString("reminderTime").isNullOrBlank()) updates["reminderTime"] = shiftTime
                                if (shiftTime.isNotBlank() && student.getString("pickupTime").isNullOrBlank()) updates["pickupTime"] = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(SimpleDateFormat("HH:mm", Locale.US).parse(shiftTime)!!)
                                batch.update(student.reference, updates)
                            }
                            val finish: () -> Unit = {
                                db.collection("driverDutyProgress").document(d.uid).collection("groups")
                                    .document(groupKey).set(mapOf(
                                        "completed" to false,
                                        "assignedAt" to Timestamp.now(),
                                        "updatedAt" to Timestamp.now()
                                    ), com.google.firebase.firestore.SetOptions.merge())
                                    .addOnSuccessListener {
                                        logDutyHistory(groupKey, "DRIVER_ASSIGNED", status = "Assigned to " + d.display())
                                        toast("Driver assigned • $shiftName • " + (if (shiftTime.isBlank()) "existing schedule" else "Every day at $shiftTime"))
                                    }
                                    .addOnFailureListener { e ->
                                        logDutyHistory(groupKey, "DRIVER_ASSIGNED", status = "Assigned to " + d.display())
                                        toast("Driver assigned; duty reset needs sync: " + e.localizedMessage)
                                    }
                            }
                            if (rosterSnapshot.isEmpty()) finish()
                            else batch.commit().addOnSuccessListener { finish() }.addOnFailureListener { e ->
                                toast("Driver assigned, but student schedule update failed: " + e.localizedMessage)
                            }
                        }.addOnFailureListener { e -> toast("Driver assigned, but roster update failed: " + e.localizedMessage) }
                    }.addOnFailureListener { e -> toast("Driver assignment failed: " + e.localizedMessage) }
                }.addOnFailureListener { e -> toast("Could not load group name: " + e.localizedMessage) }
            }.show()
        }
        body.addView(assign, LinearLayout.LayoutParams(-1, dp(48)))
        db.collection("users").whereIn("role", listOf("driver", "admin")).get().addOnSuccessListener { snap ->
            driverOptions.clear()
            snap.documents.filter { d ->
                d.exists() && d.getBoolean("accountDisabled") != true && d.getBoolean("accountEnabled") != false &&
                    (d.getString("role") == "driver" || (d.getString("role") == "admin" && (d.getBoolean("driverEnabled") == true || (d.id == auth.currentUser?.uid && !d.getString("driverId").isNullOrBlank()))))
            }.map { d -> AccountOption(d.id, d.getString("displayName") ?: "", d.getString("email") ?: "", d.getString("driverId")?.takeIf { it.isNotBlank() } ?: "driver") }.also { driverOptions.addAll(it) }
            groupRef.get().addOnSuccessListener { doc ->
                val uid = doc.getString("driverUid")
                chosenDriver = driverOptions.firstOrNull { it.uid == uid }
                assigned.text = "Assigned driver: " + (doc.getString("driverName") ?: "Not set")
            }
        }.addOnFailureListener { e -> toast("Driver list failed: " + e.localizedMessage) }
        body.addView(space(12))
        body.addView(label("ADD ONE STUDENT • MAXIMUM 10", 15f, gold, true))
        val name = input("Student full name")
        val guardian = input("Parent / guardian name")
        val phone = input("Parent phone number")
        val pickup = input("Pickup address")
        val pickupUrl = input("Pickup Google Maps URL (optional)")
        val drop = input("Drop / school address")
        val dropUrl = input("Drop Google Maps URL (optional)")
        val pickupTime = input("Pickup time (leave blank if not set)")
        val dropTime = input("Drop time (leave blank if not set)")
        listOf(name, guardian, phone, pickup, pickupUrl, drop, dropUrl, pickupTime, dropTime).forEach { body.addView(it); body.addView(space(6)) }
        val students = groupRef.collection("students")
        val save = button("ADD STUDENT TO GROUP")
        save.setOnClickListener {
            val n = name.text.toString().trim(); val g = guardian.text.toString().trim(); val p = phone.text.toString().trim(); val pu = pickup.text.toString().trim(); val dr = drop.text.toString().trim()
            if (n.isBlank() || g.isBlank() || p.isBlank() || pu.isBlank() || dr.isBlank()) { toast("Enter student, parent, phone, pickup and drop details."); return@setOnClickListener }
            students.get().addOnSuccessListener { existing ->
                if (existing.size() >= 10) { toast("This group already has 10 students."); return@addOnSuccessListener }
                val row = hashMapOf<String, Any>("studentName" to n, "parentName" to g, "parentPhone" to p, "pickupAddress" to pu, "pickupMapUrl" to pickupUrl.text.toString().trim(), "dropAddress" to dr, "dropMapUrl" to dropUrl.text.toString().trim(), "pickupTime" to pickupTime.text.toString().trim(), "dropTime" to dropTime.text.toString().trim(), "source" to "manual", "active" to true, "createdBy" to (auth.currentUser?.uid ?: ""), "createdAt" to Timestamp.now(), "updatedAt" to Timestamp.now())
                save.isEnabled = false
                db.collection("bookings").whereEqualTo("contactNumber", p).get().addOnSuccessListener { matches ->
                    val parentUid = matches.documents.sortedByDescending { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
                        .firstOrNull()?.getString("parentUid")
                    if (!parentUid.isNullOrBlank()) row["parentUid"] = parentUid
                    students.add(row).addOnSuccessListener { newStudent ->
                        logDutyHistory(groupKey, "STUDENT_ADDED", newStudent, "Student added")
                        toast(if (parentUid.isNullOrBlank()) "Student added. No matching parent account found; verify the phone number." else "Student added and linked to parent.")
                        renderDutyGroup(groupKey, groupTitle)
                    }.addOnFailureListener { e -> save.isEnabled = true; toast("Save failed: " + e.localizedMessage) }
                }.addOnFailureListener { e -> save.isEnabled = true; toast("Parent account lookup failed: " + e.localizedMessage) }
            }.addOnFailureListener { e -> toast("Could not check group size: " + e.localizedMessage) }
        }
        body.addView(save, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(14))
        val import = button("IMPORT EXISTING MONTHLY SCHEDULES")
        import.setOnClickListener {
            val importKeys = if (groupKey == "anjuman_school_morning" || groupKey == "anjuman_school_afternoon") listOf("anjuman_school") else listOf(groupKey)
            db.collection("dutySchedules").whereIn("scheduleKey", importKeys).get().addOnSuccessListener { schedules ->
                students.get().addOnSuccessListener { current ->
                    val known = current.documents.mapNotNull { it.getString("sourceScheduleId") }.toSet()
                    val batch = db.batch(); var added = 0
                    schedules.documents.forEach { d -> if (d.id !in known && current.size() + added < 10) {
                        val row = hashMapOf<String, Any>("studentName" to (d.getString("studentName") ?: "Student"), "parentName" to "", "parentPhone" to "", "pickupAddress" to (d.getString("locationUrl") ?: ""), "pickupMapUrl" to (d.getString("locationUrl") ?: ""), "dropAddress" to "", "dropMapUrl" to "", "pickupTime" to (d.getString("pickupTime") ?: ""), "dropTime" to (d.getString("dropTime") ?: ""), "source" to "monthly_schedule", "sourceScheduleId" to d.id, "active" to true, "createdBy" to (auth.currentUser?.uid ?: ""), "createdAt" to Timestamp.now(), "updatedAt" to Timestamp.now())
                        batch.set(students.document(d.id), row); added++
                    } }
                    if (added == 0) toast("No new schedules to import, or group is full.") else batch.commit().addOnSuccessListener { toast(added.toString() + " students imported. Complete missing parent/drop details.") }.addOnFailureListener { e -> toast("Import failed: " + e.localizedMessage) }
                }
            }.addOnFailureListener { e -> toast("Schedule import failed: " + e.localizedMessage) }
        }
        body.addView(import, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(12))
        val studentHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        studentHeader.addView(label("GROUP STUDENTS", 15f, gold, true), LinearLayout.LayoutParams(0, -2, 1f))
        studentHeader.addView(dutyOutlineButton("REFRESH") { renderDutyGroup(groupKey, groupTitle) }, LinearLayout.LayoutParams(dp(92), dp(38)))
        body.addView(studentHeader)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        groupStudentsListener = students.addSnapshotListener { snap, error ->
            if (error != null) { toast("Student list failed: " + error.localizedMessage); return@addSnapshotListener }
            list.removeAllViews()
            val docs = snap?.documents.orEmpty()
            list.addView(label(docs.size.toString() + "/10 STUDENTS", 12f, Color.rgb(69, 107, 87), true))
            docs.forEach { d ->
                val item = card()
                val studentName = d.getString("studentName").orEmpty().trim().ifBlank { "Student" }
                val parentName = d.getString("parentName").orEmpty().trim()
                val parentPhone = d.getString("parentPhone").orEmpty().trim()
                item.addView(label(studentName, 14f, gold, true))
                val parentDisplayName = parentName.takeIf { it.isNotBlank() && !it.equals(studentName, ignoreCase = true) }
                if (parentDisplayName != null || parentPhone.isNotBlank()) {
                    val parentLine = if (parentDisplayName != null && parentPhone.isNotBlank())
                        "Parent: $parentDisplayName • " + "\u2066" + parentPhone + "\u2069"
                    else if (parentDisplayName != null) "Parent: $parentDisplayName"
                    else "Parent: " + "\u2066" + parentPhone + "\u2069"
                    item.addView(label(parentLine, 11f, Color.rgb(69, 107, 87)))
                }
                d.getString("parentPhone")?.takeIf { it.isNotBlank() }?.let { phoneNumber ->
                    item.addView(dutyOutlineButton("CALL PARENT") { dialPhone(phoneNumber) }, LinearLayout.LayoutParams(-1, dp(38)))
                }
                item.addView(label("Pickup: " + d.getString("pickupTime").orEmpty() + " • " + d.getString("pickupAddress").orEmpty(), 11f, Color.rgb(6, 59, 37)))
                item.addView(label("Drop: " + d.getString("dropTime").orEmpty() + " • " + d.getString("dropAddress").orEmpty(), 11f, Color.rgb(6, 59, 37)))
                val attendanceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val attendanceNow = d.getString("attendanceStatus") ?: "Present"
                val presentSwitch = redSwitch().apply {
                    text = "PRESENT"
                    textSize = 9f
                    isChecked = attendanceNow.equals("Present", true)
                    setTextColor(if (isChecked) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                }
                presentSwitch.setOnCheckedChangeListener { _, isPresent ->
                    presentSwitch.isEnabled = false
                    val status = if (isPresent) "Present" else "Absent"
                    d.reference.update(mapOf(
                        "attendanceStatus" to status,
                        "attendanceUpdatedAt" to Timestamp.now(),
                        "attendanceUpdatedBy" to (auth.currentUser?.uid ?: ""),
                        "updatedAt" to Timestamp.now()
                    )).addOnSuccessListener {
                        presentSwitch.isEnabled = true
                        presentSwitch.setTextColor(if (isPresent) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                        toast((d.getString("studentName") ?: "Student") + " marked " + status)
                    }.addOnFailureListener { e ->
                        presentSwitch.setOnCheckedChangeListener(null)
                        presentSwitch.isChecked = !isPresent
                        presentSwitch.isEnabled = true
                        presentSwitch.setTextColor(if (!isPresent) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                        toast("Attendance update failed: " + e.localizedMessage)
                    }
                }
                attendanceRow.addView(presentSwitch, LinearLayout.LayoutParams(0, dp(32), 1f))
                attendanceRow.addView(dutyOutlineButton("LEAVE") {
                    d.reference.update(mapOf(
                        "attendanceStatus" to "Leave",
                        "attendanceUpdatedAt" to Timestamp.now(),
                        "attendanceUpdatedBy" to (auth.currentUser?.uid ?: ""),
                        "updatedAt" to Timestamp.now()
                    )).addOnSuccessListener { toast((d.getString("studentName") ?: "Student") + " marked Leave") }
                        .addOnFailureListener { e -> toast("Attendance update failed: " + e.localizedMessage) }
                }.apply { textSize = 9f }, LinearLayout.LayoutParams(0, dp(30), 1f))
                item.addView(attendanceRow)
                val contactRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                if (parentPhone.isNotBlank()) {
                    contactRow.addView(dutyOutlineButton("CALL PARENT") { dialPhone(parentPhone) }, LinearLayout.LayoutParams(0, dp(44), 1f))
                    contactRow.addView(space(5))
                    contactRow.addView(dutyOutlineButton("WHATSAPP MSG") {
                        openParentWhatsApp(parentPhone, d.getString("studentName") ?: "Student",
                            d.getString("pickupStatus") ?: "Waiting for pickup",
                            d.getString("dropStatus") ?: "Waiting for drop-off")
                    }, LinearLayout.LayoutParams(0, dp(44), 1f))
                }
                item.addView(contactRow)
                val mapRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                mapRow.addView(dutyOutlineButton("PICKUP MAP") { openScheduleLocation(d.getString("pickupMapUrl").orEmpty(), "pickup") }, LinearLayout.LayoutParams(0, dp(44), 1f))
                mapRow.addView(space(5))
                mapRow.addView(dutyOutlineButton("DROP MAP") { openScheduleLocation(d.getString("dropMapUrl").orEmpty(), "drop") }, LinearLayout.LayoutParams(0, dp(44), 1f))
                item.addView(mapRow)
                item.addView(dutyOutlineButton("DELETE FROM THIS DUTY GROUP") {
                    AlertDialog.Builder(this)
                        .setTitle("Remove student from duty group?")
                        .setMessage("This removes only this student's record from $groupTitle. It will not delete the parent account or records in other groups.")
                        .setNegativeButton("CANCEL", null)
                        .setPositiveButton("REMOVE") { _, _ ->
                            d.reference.delete()
                                .addOnSuccessListener { logDutyHistory(groupKey, "STUDENT_REMOVED", d.reference, "Removed from this duty group"); toast("Student removed from this duty group.") }
                                .addOnFailureListener { e -> toast("Student removal failed: " + e.localizedMessage) }
                        }.show()
                }, LinearLayout.LayoutParams(-1, dp(38)))
                item.addView(dutyOutlineButton("EDIT STUDENT DETAILS") {
                    val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)) }
                    fun editField(hint: String, field: String): EditText {
                        val edit = input(hint).apply { setText(d.getString(field).orEmpty()) }
                        form.addView(edit); form.addView(space(5)); return edit
                    }
                    val editName = editField("Student full name", "studentName")
                    val editParent = editField("Parent / guardian name", "parentName")
                    val editPhone = editField("Parent phone number", "parentPhone")
                    val editPickup = editField("Pickup address", "pickupAddress")
                    val editPickupUrl = editField("Pickup Google Maps URL", "pickupMapUrl")
                    val editDrop = editField("Drop / school address", "dropAddress")
                    val editDropUrl = editField("Drop Google Maps URL", "dropMapUrl")
                    val editPickupTime = editField("Pickup time", "pickupTime")
                    val editDropTime = editField("Drop time", "dropTime")
                    val scroll = ScrollView(this).apply { addView(form) }
                    val dialog = AlertDialog.Builder(this).setTitle("EDIT STUDENT DETAILS")
                        .setView(scroll)
                        .setNegativeButton("CANCEL", null)
                        .setPositiveButton("SAVE CHANGES", null)
                        .create()
                    dialog.setOnShowListener {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                            val studentName = editName.text.toString().trim()
                            val parentName = editParent.text.toString().trim()
                            val parentPhone = editPhone.text.toString().trim()
                            val pickupAddress = editPickup.text.toString().trim()
                            val dropAddress = editDrop.text.toString().trim()
                            if (studentName.isBlank() || parentName.isBlank() || parentPhone.isBlank() || pickupAddress.isBlank() || dropAddress.isBlank()) {
                                toast("Enter student, parent, phone, pickup and drop details.")
                                return@setOnClickListener
                            }
                            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                            saveButton.isEnabled = false
                            db.collection("bookings").whereEqualTo("contactNumber", parentPhone).get().addOnSuccessListener { matches ->
                                val parentUid = matches.documents.sortedByDescending { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
                                    .firstOrNull()?.getString("parentUid")
                                val changes = hashMapOf<String, Any>(
                                    "studentName" to studentName,
                                    "parentName" to parentName,
                                    "parentPhone" to parentPhone,
                                    "pickupAddress" to pickupAddress,
                                    "pickupMapUrl" to editPickupUrl.text.toString().trim(),
                                    "dropAddress" to dropAddress,
                                    "dropMapUrl" to editDropUrl.text.toString().trim(),
                                    "pickupTime" to editPickupTime.text.toString().trim(),
                                    "dropTime" to editDropTime.text.toString().trim(),
                                    "updatedAt" to Timestamp.now()
                                )
                                if (!parentUid.isNullOrBlank()) changes["parentUid"] = parentUid
                                d.reference.update(changes).addOnSuccessListener {
                                    dialog.dismiss()
                                    toast(if (parentUid.isNullOrBlank()) "Student details saved. No matching parent account found." else "Student details saved and parent linked.")
                                }.addOnFailureListener { e ->
                                    saveButton.isEnabled = true
                                    toast("Student save failed: " + e.localizedMessage)
                                }
                            }.addOnFailureListener { e ->
                                saveButton.isEnabled = true
                                toast("Parent account lookup failed: " + e.localizedMessage)
                            }
                        }
                    }
                    dialog.show()
                }, LinearLayout.LayoutParams(-1, dp(40)))
                list.addView(item); list.addView(space(8))
            }
        }
    }

    private fun saveDutyGroupControl(
        ref: com.google.firebase.firestore.DocumentReference,
        groupKey: String,
        groupTitle: String,
        enabled: Boolean,
        driver: AccountOption?,
        control: Switch,
        assigned: TextView
    ) {
        val uid = auth.currentUser?.uid ?: return
        ref.get().addOnSuccessListener { saved ->
            if (enabled && (driver?.uid ?: saved.getString("driverUid").orEmpty()).isBlank()) {
                control.setOnCheckedChangeListener(null)
                control.isChecked = false
                control.text = "DUTY GROUP OFF"
                control.setOnCheckedChangeListener { _, next -> saveDutyGroupControl(ref, groupKey, groupTitle, next, driver, control, assigned) }
                toast("Please pick an approved driver first.")
                return@addOnSuccessListener
            }
            if (enabled && saved.getString("scheduleTime").isNullOrBlank()) {
                control.setOnCheckedChangeListener(null)
                control.isChecked = false
                control.text = "DUTY GROUP OFF"
                control.setOnCheckedChangeListener { _, next -> saveDutyGroupControl(ref, groupKey, groupTitle, next, driver, control, assigned) }
                toast("Please set the duty time first.")
                return@addOnSuccessListener
            }
            val savedTitle = saved.getString("dutyTitle")?.takeIf { it.isNotBlank() } ?: groupTitle
            val payload = hashMapOf<String, Any>(
                "dutyKey" to groupKey,
                "dutyTitle" to savedTitle,
                "enabled" to enabled,
                "updatedBy" to uid,
                "updatedAt" to Timestamp.now()
            )
            if (driver != null) {
                payload["driverUid"] = driver.uid
                payload["driverName"] = driver.display()
            }
            ref.set(payload, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener {
                logDutyHistory(groupKey, if (enabled) "DUTY_ENABLED" else "DUTY_DISABLED", status = if (enabled) "Duty ON" else "Duty OFF")
                control.text = if (enabled) "DUTY GROUP ON" else "DUTY GROUP OFF"
                control.setTextColor(if (enabled) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                if (driver != null) assigned.text = "Assigned driver: ${driver.display()}"
                toast("$groupTitle: ${if (enabled) "ON" else "OFF"}")
            }
            .addOnFailureListener { error ->
                control.setOnCheckedChangeListener(null)
                control.isChecked = !enabled
                control.text = if (!enabled) "DUTY GROUP ON" else "DUTY GROUP OFF"
                control.setTextColor(if (!enabled) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                control.setOnCheckedChangeListener { _, next ->
                    saveDutyGroupControl(ref, groupKey, groupTitle, next, driver, control, assigned)
                }
                toast("Duty group update failed: ${error.localizedMessage}")
            }
        }.addOnFailureListener { error ->
            control.setOnCheckedChangeListener(null)
            control.isChecked = !enabled
            toast("Could not load saved group settings: ${error.localizedMessage}")
        }
    }


    private fun assignInstitutionDutyShifts(title: String, dutyKeys: List<String>, driver: AccountOption) {
        val actorUid = auth.currentUser?.uid ?: run { toast("Please sign in again."); return }
        if (currentRole != "admin") { toast("Admin access required."); return }
        val now = Timestamp.now()
        val batch = db.batch()
        dutyKeys.forEach { key ->
            val shift = if (key == "anjuman_school_afternoon") "Morning" else if (key.endsWith("_morning")) "Morning" else "Afternoon"
            val scheduleTime = when (key) {
                "anjuman_school_morning" -> "07:30"
                "anjuman_school_afternoon" -> "08:20"
                "siet_college_morning" -> "07:00"
                "siet_college_afternoon" -> "11:45"
                else -> ""
            }
            val groupRef = db.collection("dutyGroupControls").document(key)
            val assignment = hashMapOf<String, Any>(
                "dutyKey" to key, "dutyTitle" to (when { key.startsWith("anjuman_school") -> "Anjuman School Group"; key.startsWith("siet_college") -> "SIET College Group"; key.startsWith("ahi_academy") -> "AHI Academy for Women Group"; key.startsWith("al_hira_model_school") -> "Al Hira Model School Group"; else -> title }),
                "driverUid" to driver.uid, "driverName" to driver.display(), "enabled" to scheduleTime.isNotBlank(),
                "shiftName" to shift, "scheduleDays" to "EVERY_DAY", "groupTripActive" to false,
                "groupTripUpdatedAt" to now, "updatedBy" to actorUid, "updatedAt" to now
            )
            if (scheduleTime.isNotBlank()) assignment["scheduleTime"] = scheduleTime
            batch.set(groupRef, assignment, com.google.firebase.firestore.SetOptions.merge())
            batch.set(db.collection("driverDutyProgress").document(driver.uid).collection("groups").document(key),
                mapOf("completed" to false, "assignedAt" to now, "updatedAt" to now), com.google.firebase.firestore.SetOptions.merge())
        }
        batch.commit().addOnSuccessListener {
            dutyKeys.forEach { key -> logDutyHistory(key, "DRIVER_ASSIGNED", status = "Assigned to " + driver.display()) }
            val shifts = if (dutyKeys.size == 2) "Morning + Afternoon" else if (dutyKeys.first().endsWith("_morning")) "Morning" else "Afternoon"
            toast(title + " " + shifts + " duties assigned to " + driver.display())
            renderDutyManagement()
        }.addOnFailureListener { e ->
            toast("Assignment failed: " + (e.localizedMessage ?: "Please try again."))
        }
    }


    // Clean school catalog. The existing eight shift records remain behind Manage Shifts & Students.
    private fun sendParentArrivalAlert(groupKey: String, eventType: String, shiftName: String) {
        val studentsRef = db.collection("dutyGroupControls").document(groupKey).collection("students")
        studentsRef.get().addOnSuccessListener { roster ->
            if (roster.isEmpty) { toast("Add students to this duty before sending an arrival alert."); return@addOnSuccessListener }
            val students = roster.documents
            val names = students.map { it.getString("studentName").orEmpty().ifBlank { "Student" } }.toTypedArray()
            val reached = if (eventType == "CHILD_REACHED_HOME") "home" else "school"
            val arrivedValue = if (eventType == "CHILD_REACHED_HOME") "Reached Home" else "Arrived"
            AlertDialog.Builder(this)
                .setTitle("Reached $reached • ${students.size} students")
                .setMessage("Send '$reached' alert to all ${students.size} students in this group and stop live GPS?")
                .setPositiveButton("ALL — REACHED ${reached.uppercase()}") { _, _ ->
                    val now = Timestamp.now()
                    val batch = db.batch()
                    students.forEach { student ->
                        batch.update(student.reference, mapOf(
                            "dropStatus" to arrivedValue,
                            "dropUpdatedAt" to now,
                            "updatedAt" to now,
                            "lastArrivalEvent" to eventType,
                            "lastArrivalAt" to now,
                            "lastArrivalBy" to (auth.currentUser?.uid ?: "")
                        ))
                    }
                    batch.commit()
                        .addOnSuccessListener {
                            android.util.Log.i("ZCAB_NOTICE", "$arrivedValue sent to ${students.size} students for $groupKey")
                            students.forEach { student ->
                                val studentName = student.getString("studentName").orEmpty().ifBlank { "Student" }
                                val status = "$shiftName: $studentName reached $reached."
                                logDutyHistory(groupKey, eventType, student.reference, status)
                            }
                            stopGroupGpsSharing(groupKey)
                            toast("$arrivedValue sent to all ${students.size} students. Live GPS stopped.")
                        }
                        .addOnFailureListener { error ->
                            android.util.Log.e("ZCAB_NOTICE", "Group arrival update failed for $groupKey", error)
                            toast("Parent arrival update failed: " + (error.localizedMessage ?: "Unknown error"))
                        }
                }
                .setNeutralButton("SINGLE STUDENT") { _, _ ->
                    AlertDialog.Builder(this).setTitle("Choose student • reached " + reached)
                        .setItems(names) { _, index ->
                            val selected = students[index]
                            val studentName = selected.getString("studentName").orEmpty().ifBlank { "Student" }
                            val status = if (eventType == "CHILD_REACHED_HOME") "$shiftName: $studentName reached home." else "$shiftName: $studentName reached school."
                            // Update the student record as well as the history feed. The Parent
                            // workspace listens to these status timestamps to show an arrival alert.
                            val now = Timestamp.now()
                            selected.reference.update(mapOf(
                                "dropStatus" to arrivedValue,
                                "dropUpdatedAt" to now,
                                "updatedAt" to now,
                                "lastArrivalEvent" to eventType,
                                "lastArrivalAt" to now,
                                "lastArrivalBy" to (auth.currentUser?.uid ?: "")
                            )).addOnSuccessListener {
                                logDutyHistory(groupKey, eventType, selected.reference, status)
                                toast("Arrival update saved for $studentName.")
                            }.addOnFailureListener { error ->
                                toast("Parent arrival update failed: " + error.localizedMessage)
                            }
                        }.setNegativeButton("CANCEL", null).show()
                }
                .setNegativeButton("CANCEL", null)
                .show()
        }.addOnFailureListener { error -> toast("Student list unavailable: " + error.localizedMessage) }
    }
    private fun renderDutyManagement() {
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Admin Workplace"
        renderShell("ADMIN WORKPLACE", "Manage school duties and group updates.", true)
        body.addView(button("← Back to Driver").apply { setOnClickListener { renderDriver() } }, LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(label("DUTY ASSIGNMENT", 17f, ink, true))
        body.addView(dutyOutlineButton("ASSIGN STUDENTS TO MORNING / AFTERNOON DUTIES") {
            renderHome()
        }, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(space(12))
        val schools = listOf(
            Triple("Anjuman School", listOf("anjuman_school_morning", "anjuman_school_afternoon"), "Anjuman School"),
            Triple("SIET College", listOf("siet_college_morning", "siet_college_afternoon"), "SIET College"),
            Triple("AHI Academy for Women", listOf("ahi_academy_morning", "ahi_academy_afternoon"), "AHI Academy for Women"),
            Triple("Al Hira Model School", listOf("al_hira_model_school_morning", "al_hira_model_school_afternoon"), "Al Hira Model School")
        )
        body.addView(label("SCHOOL / COLLEGE GROUPS", 17f, ink, true))
        val cards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(cards)
        schools.forEach { (schoolName, keys, _) ->
            val schoolCard = card().apply {
                setPadding(dp(16), dp(16), dp(16), dp(16))
                isClickable = false
                isFocusable = false
            }
            schoolCard.addView(label(schoolName, 19f, ink, true))
            schoolCard.addView(space(8))
            val groupDocs = mutableMapOf<String, com.google.firebase.firestore.DocumentSnapshot>()
            val shiftPanels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            schoolCard.addView(shiftPanels)
            keys.forEach { key ->
                val shiftName = if (key.endsWith("_morning")) "MORNING" else "AFTERNOON"
                val groupRef = db.collection("dutyGroupControls").document(key)
                val panel = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = GradientDrawable().apply {
                        setColor(panel)
                        cornerRadius = dp(14).toFloat()
                        setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(110, 231, 183))
                    }
                }
                panel.addView(label("$shiftName DUTY", 14f, ink, true))
                val messageInput = input("$shiftName group message")
                messageInput.maxLines = 2
                panel.addView(messageInput)
                panel.addView(dutyOutlineButton("SEND $shiftName MESSAGE") { }.apply {
                    setOnClickListener {
                        val message = messageInput.text.toString().trim()
                        if (message.isBlank()) toast("Type a group message first.")
                        else {
                            isEnabled = false
                            logDutyHistory(key, "IMPORTANT_MESSAGE", status = message)
                            messageInput.setText("")
                            toast("$shiftName message sent.")
                            postDelayed({ if (isAttachedToWindow) isEnabled = true }, 1200L)
                        }
                    }
                }, LinearLayout.LayoutParams(-1, dp(44)))
                val navigation = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val schoolNav = dutyOutlineButton("SCHOOL NAVIGATION") {
                    val doc = groupDocs[key]
                    openScheduleLocation(doc?.getString("dropMapUrl").orEmpty().ifBlank { doc?.getString("dropAddress").orEmpty() }, "school")
                }
                val homeNav = dutyOutlineButton("HOME NAVIGATION") {
                    val doc = groupDocs[key]
                    openScheduleLocation(doc?.getString("pickupMapUrl").orEmpty().ifBlank { doc?.getString("pickupAddress").orEmpty() }, "home")
                }
                navigation.addView(schoolNav, LinearLayout.LayoutParams(0, dp(46), 1f))
                navigation.addView(space(5))
                navigation.addView(homeNav, LinearLayout.LayoutParams(0, dp(46), 1f))
                panel.addView(space(6))
                panel.addView(navigation)
                val trackingStatus = label("Live location is OFF", 11f, if (composeNightMode) Color.rgb(110, 231, 183) else Color.rgb(5, 126, 91), true)
                panel.addView(space(5))
                panel.addView(trackingStatus)
                val trackingActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val startLive = dutyOutlineButton("START TRIP • 1-HOUR LIVE") {
                    requestGroupGpsForDuty(key, "$schoolName • $shiftName")
                }
                val stopLive = dutyOutlineButton("STOP TRIP") {
                    stopGroupGpsSharing(key)
                    logDutyHistory(key, "LIVE_LOCATION_STOPPED", status = "$shiftName trip and live location stopped.")
                }
                trackingActions.addView(startLive, LinearLayout.LayoutParams(0, dp(44), 1f))
                trackingActions.addView(space(5))
                trackingActions.addView(stopLive, LinearLayout.LayoutParams(0, dp(44), 1f))
                panel.addView(trackingActions)
                val alertActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val homeAlert = dutyOutlineButton("REACHED HOME") { sendParentArrivalAlert(key, "CHILD_REACHED_HOME", shiftName) }.apply { applyBellIcon(this) }
                val schoolAlert = dutyOutlineButton("REACHED SCHOOL") { sendParentArrivalAlert(key, "CHILD_REACHED_SCHOOL", shiftName) }.apply { applyBellIcon(this) }
                alertActions.addView(homeAlert, LinearLayout.LayoutParams(0, dp(48), 1f))
                alertActions.addView(space(5))
                alertActions.addView(schoolAlert, LinearLayout.LayoutParams(0, dp(48), 1f))
                panel.addView(space(5))
                panel.addView(alertActions)
                shiftPanels.addView(panel)
                shiftPanels.addView(space(8))
                val countdown = object : Runnable {
                    override fun run() {
                        val doc = groupDocs[key]
                        val active = doc?.getBoolean("liveShareActive") == true
                        val endMillis = doc?.getTimestamp("liveShareEndsAt")?.toDate()?.time ?: 0L
                        if (active && endMillis > System.currentTimeMillis()) {
                            val seconds = ((endMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                            trackingStatus.text = String.format(Locale.ROOT, "● LIVE • %02d:%02d remaining", seconds / 60L, seconds % 60L)
                            if (trackingStatus.isAttachedToWindow) trackingStatus.postDelayed(this, 1000L)
                        } else {
                            trackingStatus.text = "Live location is OFF"
                            if (active && endMillis > 0L) {
                                groupRef.update(mapOf("liveShareActive" to false, "groupTripActive" to false,
                                    "groupTripUpdatedAt" to Timestamp.now(), "updatedAt" to Timestamp.now()))
                                    .addOnSuccessListener {
                                        stopGroupGpsSharing(key)
                                        logDutyHistory(key, "LIVE_LOCATION_ENDED", status = "$shiftName live location ended after 1 hour.")
                                    }
                            }
                        }
                    }
                }
                adminWorkspaceListeners.add(groupRef.addSnapshotListener { doc, err ->
                    if (err == null && doc != null && doc.exists()) {
                        groupDocs[key] = doc
                        trackingStatus.removeCallbacks(countdown)
                        trackingStatus.post(countdown)
                    }
                })
            }
            cards.addView(schoolCard)
            cards.addView(space(12))
        }
        body.addView(space(12))
    }

    private fun openSchoolGroup(schoolName: String, keys: List<String>, title: String) {
        currentWorkspace = "Admin Workplace"
        renderShell(schoolName, "Two-Way Services", true)
        val heading = card()
        val driverLine = label("Driver not assigned", 15f, ink, true)
        val shiftLine = label("Shift times: loading…", 12f, Color.rgb(69, 107, 87))
        heading.addView(driverLine); heading.addView(shiftLine)
        body.addView(heading)
        body.addView(space(8))
        val groupDocs = mutableMapOf<String, com.google.firebase.firestore.DocumentSnapshot>()
        val refreshHeader = {
            val names = groupDocs.values.mapNotNull { it.getString("driverName")?.takeIf { n -> n.isNotBlank() } }.distinct()
            driverLine.text = if (names.isEmpty()) "Driver not assigned" else "Driver: " + names.joinToString(" / ")
            val times = groupDocs.entries.map { (key, doc) ->
                val shift = if (key.endsWith("_morning")) "Morning" else "Afternoon"
                val raw = doc.getString("scheduleTime").orEmpty()
                val display = if (raw.isBlank()) "SET TIME" else runCatching {
                    SimpleDateFormat("hh:mm a", Locale.getDefault()).format(SimpleDateFormat("HH:mm", Locale.US).parse(raw)!!)
                }.getOrDefault(raw)
                "$shift: $display"
            }
            shiftLine.text = "Shift times: " + times.joinToString(" • ")
        }
        keys.forEach { key ->
            adminWorkspaceListeners.add(db.collection("dutyGroupControls").document(key).addSnapshotListener { doc, err ->
                if (err == null && doc != null && doc.exists()) { groupDocs[key] = doc; refreshHeader() }
            })
        }
        body.addView(dutyOutlineButton("ASSIGN / CHANGE DRIVER") {
            if (currentRole != "admin") { toast("Only Admin can change the driver."); return@dutyOutlineButton }
            db.collection("users").whereIn("role", listOf("driver", "admin")).get().addOnSuccessListener { snap ->
                val options = snap.documents.filter { d ->
                    d.getBoolean("accountDisabled") != true && d.getBoolean("accountEnabled") != false &&
                        (d.getString("role") == "driver" || (d.getString("role") == "admin" && d.getBoolean("driverEnabled") == true))
                }.map { d -> AccountOption(d.id, d.getString("displayName").orEmpty(), d.getString("email").orEmpty(), d.getString("driverId") ?: "driver") }
                if (options.isEmpty()) toast("No approved drivers found.")
                else AlertDialog.Builder(this).setTitle("Choose a driver")
                    .setItems(options.map { it.display() }.toTypedArray()) { _, index ->
                        val selected = options[index]
                        val batch = db.batch()
                        keys.forEach { key ->
                            val ref = db.collection("dutyGroupControls").document(key)
                            batch.set(ref, mapOf("driverUid" to selected.uid, "driverName" to selected.display(),
                                "groupTripActive" to false, "groupTripUpdatedAt" to Timestamp.now(),
                                "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()),
                                com.google.firebase.firestore.SetOptions.merge())
                        }
                        batch.commit().addOnSuccessListener { toast("Driver assigned to $schoolName.") }
                            .addOnFailureListener { e -> toast("Driver change failed: " + e.localizedMessage) }
                    }.show()
            }.addOnFailureListener { e -> toast("Driver list failed: " + e.localizedMessage) }
        }, LinearLayout.LayoutParams(-1, dp(54)))
        body.addView(space(8))
        body.addView(label("Admin, Driver & Parent group updates", 13f, Color.rgb(5, 120, 87), true))
        body.addView(space(8))
        body.addView(label("SCHOOL GROUP UPDATES", 15f, ink, true))
        val canPost = currentRole == "admin" || currentRole == "driver"
        val canMessage = canPost || currentRole == "parent"
        val feed = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(feed)
        val messageComposer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val messageInput = input("Type an important group message…")
        messageInput.maxLines = 3
        val sendMessage = dutyOutlineButton("SEND") { }
        sendMessage.setOnClickListener {
            val message = messageInput.text.toString().trim()
            val uid = auth.currentUser?.uid.orEmpty()
            val targetKey = keys.firstOrNull { groupDocs[it]?.getString("driverUid") == uid } ?: keys.firstOrNull()
            if (message.isBlank()) toast("Type a message first.")
            else if (targetKey == null) toast("This school group is not ready.")
            else {
                sendMessage.isEnabled = false
                if (currentRole == "parent") {
                    val candidates = keys.map { key ->
                        db.collection("dutyGroupControls").document(key).collection("students")
                            .whereEqualTo("parentUid", uid).get()
                    }
                    com.google.android.gms.tasks.Tasks.whenAllSuccess<com.google.firebase.firestore.QuerySnapshot>(candidates)
                        .addOnSuccessListener { results ->
                            val linked = results.flatMap { it.documents }.firstOrNull()
                            if (linked == null) {
                                sendMessage.isEnabled = true
                                toast("No student linked to this Parent account in this group.")
                            } else {
                                val linkedKey = linked.reference.parent.parent?.id ?: targetKey
                                logDutyHistory(linkedKey, "PARENT_MESSAGE", linked.reference, message)
                                messageInput.setText("")
                                toast("Message sent to the group.")
                                sendMessage.isEnabled = true
                            }
                        }.addOnFailureListener { error ->
                            sendMessage.isEnabled = true
                            toast("Message could not be sent: " + error.localizedMessage)
                        }
                } else {
                    logDutyHistory(targetKey, "IMPORTANT_MESSAGE", status = message)
                    messageInput.setText("")
                    sendMessage.postDelayed({ if (sendMessage.isAttachedToWindow) sendMessage.isEnabled = true }, 1200L)
                }
            }
        }
        if (canMessage) {
            messageComposer.addView(messageInput, LinearLayout.LayoutParams(0, dp(54), 1f))
            messageComposer.addView(sendMessage, LinearLayout.LayoutParams(dp(76), dp(48)))
            body.addView(messageComposer)
        }
        if (canPost) {
            body.addView(label("SEND A STICKER", 12f, Color.rgb(5, 120, 87), true))
            fun stickerCard(caption: String, emoji: String, event: String) {
                val sticker = card().apply {
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = GradientDrawable().apply { setColor(Color.rgb(236, 253, 245)); cornerRadius = dp(16).toFloat(); setStroke(dp(1), Color.rgb(110, 231, 183)) }
                }
                sticker.addView(label(emoji, 38f, Color.rgb(5, 120, 87), true))
                sticker.addView(label(caption, 14f, ink, true))
                sticker.setOnClickListener {
                    val targetKey = keys.firstOrNull { groupDocs[it]?.getString("driverUid") == auth.currentUser?.uid }
                        ?: keys.firstOrNull()
                    if (targetKey == null) toast("This school group is not ready.")
                    else {
                        sticker.isEnabled = false
                        logDutyHistory(targetKey, event, status = caption)
                        sticker.postDelayed({ if (sticker.isAttachedToWindow) sticker.isEnabled = true }, 1200L)
                        toast("Sticker sent to the school group.")
                    }
                }
                body.addView(sticker); body.addView(space(6))
            }
            stickerCard("Student reached college. Thank you!", "🚌 🏫", "CHILD_REACHED_SCHOOL")
            stickerCard("Student reached home. Thank you!", "🚌 🏠", "CHILD_REACHED_HOME")
            body.addView(dutyOutlineButton("SEND LIVE LOCATION (1 HOUR)") {
                val key = keys.firstOrNull { groupDocs[it]?.getString("driverUid") == auth.currentUser?.uid }
                    ?: keys.firstOrNull()
                if (key == null) toast("This school group is not ready.")
                else requestGroupGpsForDuty(key, schoolName)
            }, LinearLayout.LayoutParams(-1, dp(54)))
        } else {
            body.addView(label("Parents can read updates and view the live map. They cannot send updates.", 12f, Color.rgb(69, 107, 87)))
        }
        body.addView(space(10))
        body.addView(label("STUDENTS IN THIS GROUP", 15f, ink, true))
        val studentColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(studentColumn)
        if (currentRole == "admin") body.addView(dutyOutlineButton("+ ADD STUDENT TO GROUP") {
            val first = keys.firstOrNull() ?: return@dutyOutlineButton
            showAddStudentDialog(first, schoolName)
        }, LinearLayout.LayoutParams(-1, dp(48)))
        val studentSnapshots = mutableMapOf<String, List<com.google.firebase.firestore.DocumentSnapshot>>()
        fun refreshSchoolStudents() {
            studentColumn.removeAllViews()
            keys.forEach { key ->
                val shift = if (key.endsWith("_morning")) "Morning" else "Afternoon"
                studentSnapshots[key].orEmpty().forEach { student ->
                    val row = card()
                    val studentName = student.getString("studentName").orEmpty().trim()
                    val parentName = student.getString("parentName").orEmpty().trim()
                    val parentPhone = student.getString("parentPhone").orEmpty().trim()
                    row.addView(label(studentName.ifBlank { "Student" }, 14f, ink, true))
                    row.addView(label("$shift • Pickup: " + student.getString("pickupTime").orEmpty().ifBlank { "Not set" } +
                        " • Drop: " + student.getString("dropTime").orEmpty().ifBlank { "Not set" }, 11f, Color.rgb(69, 107, 87)))
                    val parentDisplayName = parentName.takeIf { it.isNotBlank() && !it.equals(studentName, ignoreCase = true) }
                    if (parentDisplayName != null || parentPhone.isNotBlank()) {
                        val parentLine = if (parentDisplayName != null && parentPhone.isNotBlank())
                            "Parent: $parentDisplayName • " + "\u2066" + parentPhone + "\u2069"
                        else if (parentDisplayName != null) "Parent: $parentDisplayName"
                        else "Parent: " + "\u2066" + parentPhone + "\u2069"
                        row.addView(label(parentLine, 11f, Color.rgb(69, 107, 87)))
                    }
                    if (canPost) {
                        val quickUpdates = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                        val schoolUpdate = dutyOutlineButton("REACHED SCHOOL") { }.apply { applyBellIcon(this) }
                        schoolUpdate.setOnClickListener {
                            schoolUpdate.isEnabled = false
                            logDutyHistory(key, "CHILD_REACHED_SCHOOL", student.reference, "Student reached school. Thank you!")
                            schoolUpdate.postDelayed({ if (schoolUpdate.isAttachedToWindow) schoolUpdate.isEnabled = true }, 1200L)
                        }
                        val homeUpdate = dutyOutlineButton("REACHED HOME") { }.apply { applyBellIcon(this) }
                        homeUpdate.setOnClickListener {
                            homeUpdate.isEnabled = false
                            logDutyHistory(key, "CHILD_REACHED_HOME", student.reference, "Student reached home. Thank you!")
                            homeUpdate.postDelayed({ if (homeUpdate.isAttachedToWindow) homeUpdate.isEnabled = true }, 1200L)
                        }
                        schoolUpdate.textSize = 9f; homeUpdate.textSize = 9f
                        quickUpdates.addView(schoolUpdate, LinearLayout.LayoutParams(0, dp(42), 1f))
                        quickUpdates.addView(space(4))
                        quickUpdates.addView(homeUpdate, LinearLayout.LayoutParams(0, dp(42), 1f))
                        row.addView(quickUpdates)
                    }
                    studentColumn.addView(row); studentColumn.addView(space(5))
                }
            }
            if (studentSnapshots.values.all { it.isEmpty() }) studentColumn.addView(empty("No students in this group yet."))
        }
        keys.forEach { key ->
            adminWorkspaceListeners.add(db.collection("dutyGroupControls").document(key).collection("students")
                .addSnapshotListener { roster, err ->
                    if (err != null) return@addSnapshotListener
                    studentSnapshots[key] = roster?.documents.orEmpty()
                    refreshSchoolStudents()
                })
        }
        body.addView(space(10))
        body.addView(label("GROUP CHAT", 15f, ink, true))
        val liveCard = card()
        val liveStatus = label("🚐 Live vehicle updates will appear here.", 13f, ink, true)
        val liveTime = label("", 11f, Color.rgb(69, 107, 87))
        liveCard.addView(liveStatus); liveCard.addView(liveTime)
        val stopSharingButton = if (canPost) dutyOutlineButton("STOP SHARING") {
            val activeKey = keys.firstOrNull { groupDocs[it]?.getBoolean("liveShareActive") == true }
            if (activeKey == null) toast("Live location is already off.")
            else {
                liveCard.isEnabled = false
                db.collection("dutyGroupControls").document(activeKey).update(mapOf(
                    "liveShareActive" to false, "groupTripActive" to false,
                    "groupTripUpdatedAt" to Timestamp.now(), "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()
                )).addOnSuccessListener {
                    stopGroupGpsSharing(activeKey)
                    logDutyHistory(activeKey, "LIVE_LOCATION_STOPPED", status = "Live location sharing stopped.")
                }.addOnFailureListener { e -> toast("Could not stop sharing: " + e.localizedMessage) }
                liveCard.postDelayed({ if (liveCard.isAttachedToWindow) liveCard.isEnabled = true }, 1200L)
            }
        }.also { liveCard.addView(it); it.visibility = View.GONE } else null
        liveCard.setOnClickListener {
            val active = groupDocs.values.firstOrNull { it.getBoolean("groupTripActive") == true } ?: groupDocs.values.firstOrNull()
            if (active == null) toast("Live vehicle is not ready yet.") else showLiveVehicleMap(schoolName, active.reference)
        }
        body.addView(liveCard)
        body.addView(dutyOutlineButton("OPEN LIVE VEHICLE MAP") {
            val active = groupDocs.values.firstOrNull { it.getBoolean("groupTripActive") == true } ?: groupDocs.values.firstOrNull()
            if (active == null) toast("Live vehicle is not ready yet.") else showLiveVehicleMap(schoolName, active.reference)
        }, LinearLayout.LayoutParams(-1, dp(48)))
        val uid = auth.currentUser?.uid.orEmpty()
        keys.forEach { key ->
            var historyQuery: com.google.firebase.firestore.Query = db.collection("dutyHistory").whereEqualTo("groupKey", key)
            if (currentRole == "driver") historyQuery = historyQuery.whereEqualTo("driverUid", uid)
            if (currentRole == "parent") historyQuery = historyQuery.whereEqualTo("parentUid", uid)
            adminWorkspaceListeners.add(historyQuery.limit(50).addSnapshotListener { snapshot, err ->
                if (err != null) {
                    feed.removeAllViews()
                    feed.addView(empty("Updates are not available right now. Please try again."))
                    return@addSnapshotListener
                }
                val existing = (0 until feed.childCount).mapNotNull { feed.getChildAt(it).tag as? com.google.firebase.firestore.DocumentSnapshot }.toMutableList()
                snapshot?.documents.orEmpty().forEach { item ->
                    val index = existing.indexOfFirst { it.id == item.id }
                    if (index >= 0) existing[index] = item else existing.add(item)
                }
                feed.removeAllViews()
                val uniqueMessages = existing.sortedBy { it.getTimestamp("eventAt")?.toDate()?.time ?: 0L }
                    .distinctBy { item ->
                        val message = item.getString("status").orEmpty().ifBlank { item.getString("eventType").orEmpty() }.trim()
                        val minute = (item.getTimestamp("eventAt")?.toDate()?.time ?: 0L) / 60000L
                        message.lowercase(Locale.ROOT) + "|" + minute
                    }
                var lastDateLabel = ""
                uniqueMessages.forEach { item ->
                    val eventDate = item.getTimestamp("eventAt")?.toDate()
                    val dateLabel = eventDate?.let {
                        val today = java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                        val day = java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(it)
                        when (day) {
                            today -> "Today"
                            java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(System.currentTimeMillis() - 86400000L)) -> "Yesterday"
                            else -> java.text.SimpleDateFormat("dd MMM yyyy", Locale.US).format(it)
                        }
                    } ?: "Earlier"
                    if (dateLabel != lastDateLabel) {
                        feed.addView(label(dateLabel, 11f, Color.rgb(5, 120, 87), true).apply { gravity = Gravity.CENTER })
                        lastDateLabel = dateLabel
                    }
                    val bubble = card().apply { setPadding(dp(12), dp(10), dp(12), dp(10)) }
                    val statusText = item.getString("status").orEmpty().ifBlank { item.getString("eventType") ?: "Group update" }
                    val eventType = item.getString("eventType").orEmpty()
                    if (eventType == "CHILD_REACHED_SCHOOL" || eventType == "CHILD_REACHED_HOME") {
                        bubble.addView(label(if (eventType == "CHILD_REACHED_SCHOOL") "🚌 🏫" else "🚌 🏠", 34f, Color.rgb(5, 120, 87), true))
                    }
                    bubble.addView(label(if (statusText.contains("LIVE", true)) "🚐 $statusText" else statusText, 14f, ink, true))
                    bubble.addView(label(eventDate?.let { formatIst(it) } ?: "Time not available", 10f, Color.rgb(69, 107, 87)))
                    bubble.tag = item
                    feed.addView(bubble); feed.addView(space(6))
                }
            })
        }
        keys.forEach { key ->
            adminWorkspaceListeners.add(db.collection("dutyGroupControls").document(key).addSnapshotListener { doc, err ->
                if (err == null && doc != null && doc.exists()) {
                    val active = doc.getBoolean("liveShareActive") == true
                    val ends = doc.getTimestamp("liveShareEndsAt")?.toDate()
                    if (active && ends != null && ends.time > System.currentTimeMillis()) {
                        liveStatus.text = "🟢 LIVE LOCATION ON"
                        val minutesLeft = ((ends.time - System.currentTimeMillis() + 59999L) / 60000L).coerceAtLeast(0L)
                        liveTime.text = "Live location ON • $minutesLeft min left • ends at " + SimpleDateFormat("hh:mm a", Locale.getDefault()).format(ends)
                        liveCard.visibility = View.VISIBLE
                        stopSharingButton?.visibility = View.VISIBLE
                    } else {
                        liveStatus.text = "🚐 No live location is being shared."
                        liveTime.text = ""
                        stopSharingButton?.visibility = View.GONE
                        liveCard.visibility = View.VISIBLE
                        if (active && ends != null && ends.time <= System.currentTimeMillis() && canPost) {
                            doc.reference.update(mapOf("liveShareActive" to false, "groupTripActive" to false, "groupTripUpdatedAt" to Timestamp.now()))
                                .addOnSuccessListener {
                                    stopGroupGpsSharing(key)
                                    logDutyHistory(key, "LIVE_LOCATION_ENDED", status = "Live location sharing ended.")
                                }
                        }
                    }
                }
            })
        }
    }

    private fun renderDutyManagementDetails(customGroupDocs: List<com.google.firebase.firestore.DocumentSnapshot>) {
        if (currentRole != "admin") { toast("Admin access required."); return }
        db.collection("dutyGroupControls").whereEqualTo("customInstitution", true).get()
            .addOnSuccessListener { snapshot -> renderDutyManagementLegacy(snapshot.documents) }
            .addOnFailureListener { e ->
                toast("New school/college list could not load: " + e.localizedMessage)
                renderDutyManagementDetails(emptyList())
            }
    }

    private fun renderDutyManagementLegacy(customGroupDocs: List<com.google.firebase.firestore.DocumentSnapshot>) {
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Duty Management"
        renderShell("MANAGE SHIFTS & STUDENTS", "Edit school shifts and student records here. Your main Admin Workplace stays a simple four-school list.", true)

        body.addView(dutyOutlineButton("← BACK TO FOUR SCHOOL CARDS") {
            renderDutyManagement()
        }, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(dutyOutlineButton("IMPORT FROM GOOGLE CONTACTS") {
            AlertDialog.Builder(this).setTitle("Import one selected contact")
                .setMessage("Android will open its contact picker. Z-CAB reads and saves only the contact you choose (name and phone number), then checks existing customer numbers before adding it. Your full phonebook is not uploaded or scanned.")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("CHOOSE CONTACT") { _, _ -> openCustomerContactPicker() }.show()
        }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(8))

        val groups = mutableListOf(
            Triple("anjuman_school_morning", "ANJUMAN SCHOOL", "Morning shift"),
            Triple("anjuman_school_afternoon", "ANJUMAN SCHOOL", "Afternoon shift"),
            Triple("siet_college_morning", "SIET COLLEGE", "Morning shift"),
            Triple("siet_college_afternoon", "SIET COLLEGE", "Afternoon shift"),
            Triple("ahi_academy_morning", "AHI ACADEMY FOR WOMEN", "Morning shift"),
            Triple("ahi_academy_afternoon", "AHI ACADEMY FOR WOMEN", "Afternoon shift"),
            Triple("al_hira_model_school_morning", "AL HIRA MODEL SCHOOL", "Morning shift"),
            Triple("al_hira_model_school_afternoon", "AL HIRA MODEL SCHOOL", "Afternoon shift")
        )
        // Extra unused CUSTOM groups are hidden from the everyday school list. Saved records remain untouched.
        // Assignments are intentionally individual; bulk-assigning every duty is disabled.
        // Show one institution card, with separate morning/afternoon controls inside it.
        // Keep each morning/afternoon duty as its own selectable card, matching the supplied Admin reference.
        val institutionCards = linkedMapOf<String, LinearLayout>()
        groups.forEach { (key, title, subtitle) ->
            val groupRef = db.collection("dutyGroupControls").document(key)
            val groupCard = institutionCards.getOrPut(key) {
                card().apply {
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    elevation = dp(1).toFloat()
                }
            }
            val shiftLabel = label("SHIFT • " + subtitle, 12f, if (composeNightMode) Color.rgb(190, 235, 211) else Color.rgb(20, 145, 62), true)
            val driverStatus = label("Assigned driver: Not set", 12f, if (composeNightMode) Color.rgb(225, 235, 229) else Color.rgb(30, 60, 45), true)
            val panelHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setPadding(dp(4), dp(5), dp(4), dp(5))
            }
            val headerDetails = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
            headerDetails.addView(label(title, 16f, if (composeNightMode) Color.WHITE else ink, true))
            headerDetails.addView(shiftLabel)
            headerDetails.addView(driverStatus)
            panelHeader.addView(headerDetails, LinearLayout.LayoutParams(0, -2, 1f))
            val expandArrow = label("▼", 18f, if (composeNightMode) Color.rgb(190, 235, 211) else Color.rgb(6, 120, 75), true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(8), dp(8))
            }
            panelHeader.addView(expandArrow, LinearLayout.LayoutParams(dp(44), dp(44)))
            groupCard.addView(panelHeader)
            val panelBody = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            groupCard.addView(panelBody)
            panelHeader.setOnClickListener {
                val expanded = panelBody.visibility != View.VISIBLE
                panelBody.visibility = if (expanded) View.VISIBLE else View.GONE
                expandArrow.text = if (expanded) "▲" else "▼"
            }
            // Dedicated editable TIME column for this duty shift. Unknown schedules stay visibly unset.
            val timeColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(7), dp(10), dp(7))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(239, 250, 244))
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), Color.rgb(167, 243, 208))
                }
            }
            timeColumn.addView(label("TIME", 9f, Color.rgb(69, 107, 87), true))
            val timeValue = dutyOutlineButton("SET TIME") { }
            timeValue.setOnClickListener {
                val stored = timeValue.tag as? String ?: ""
                val fallback = when (key) {
                    "anjuman_school_morning" -> "07:30"
                    "anjuman_school_afternoon" -> "08:20"
                    "siet_college_morning" -> "07:00"
                    "siet_college_afternoon" -> "11:45"
                    else -> ""
                }
                val parsed = runCatching {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).parse(stored.ifBlank { fallback })
                }.getOrNull()
                val initial = java.util.Calendar.getInstance().apply { if (parsed != null) time = parsed }
                TimePickerDialog(this, { _, hour, minute ->
                    val value = String.format(Locale.US, "%02d:%02d", hour, minute)
                    val display = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(
                        SimpleDateFormat("HH:mm", Locale.US).parse(value)!!
                    )
                    timeValue.tag = value
                    timeValue.text = display
                    groupRef.set(mapOf(
                        "scheduleTime" to value,
                        "updatedBy" to (auth.currentUser?.uid ?: ""),
                        "updatedAt" to Timestamp.now()
                    ), com.google.firebase.firestore.SetOptions.merge())
                        .addOnSuccessListener { toast("$title time saved: $display") }
                        .addOnFailureListener { e ->
                            toast("Time save failed: " + e.localizedMessage)
                            timeValue.text = "SET TIME"
                        }
                }, initial.get(java.util.Calendar.HOUR_OF_DAY), initial.get(java.util.Calendar.MINUTE), false).show()
            }
            timeColumn.addView(timeValue, LinearLayout.LayoutParams(-1, dp(40)))
            panelBody.addView(timeColumn, LinearLayout.LayoutParams(-1, dp(64)))
            val defaultGroupTime = when (key) {
                "anjuman_school_morning" -> "07:30"
                "anjuman_school_afternoon" -> "08:20"
                "siet_college_morning" -> "07:00"
                "siet_college_afternoon" -> "11:45"
                else -> ""
            }
            val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
            val enabled = redSwitch().apply { text = "DUTY GROUP OFF"; textSize = 13f; minHeight = dp(48); setTextColor(Color.rgb(190, 35, 45)) }
            controls.addView(enabled, LinearLayout.LayoutParams(-1, dp(50)))
            val chooseDriver = dutyOutlineButton("SELECT APPROVED DRIVER") { }
            chooseDriver.setOnClickListener {
                chooseDriver.isEnabled = false
                chooseDriver.text = "LOADING APPROVED DRIVERS…"
                toast("Loading approved drivers…")
                db.collection("users").whereIn("role", listOf("driver", "admin")).get().addOnSuccessListener { snap ->
                    chooseDriver.isEnabled = true
                    chooseDriver.text = "SELECT APPROVED DRIVER"
                    // Drivers plus explicitly enabled Owner/Admin driver profile; never downgrade the Admin role.
                    val options = snap.documents
                        .filter { doc ->
                            doc.exists()
                                && doc.getBoolean("accountDisabled") != true
                                && doc.getBoolean("accountEnabled") != false
                                && (doc.getString("role") == "driver"
                                    || (doc.getString("role") == "admin" && doc.getBoolean("driverEnabled") == true))
                        }
                        .map { doc ->
                            AccountOption(doc.id, doc.getString("displayName") ?: "",
                                doc.getString("email") ?: "",
                                doc.getString("driverId")?.takeIf { it.isNotBlank() } ?: "driver")
                        }.toMutableList()
                    if (options.isEmpty()) toast("No approved drivers found.")
                    else AlertDialog.Builder(this).setTitle("Assign driver to $title")
                        .setItems(options.map { it.display() + " • " + it.email }.toTypedArray()) { _, index ->
                            val selected = options[index]
                            val shiftTime = when (key) {
                                "anjuman_school_morning" -> "07:30"
                                "anjuman_school_afternoon" -> "08:20"
                                "siet_college_morning" -> "07:00"
                                "siet_college_afternoon" -> "11:45"
                                else -> ""
                            }
                            val shiftName = if (key == "anjuman_school_afternoon") "Morning" else if (key.endsWith("_morning")) "Morning" else "Afternoon"
                            val assignment = hashMapOf<String, Any>(
                                "dutyKey" to key, "dutyTitle" to title, "driverUid" to selected.uid,
                                "driverName" to selected.display(), "enabled" to true,
                                "shiftName" to shiftName, "scheduleDays" to "EVERY_DAY",
                                // A new assignment must never inherit an earlier driver's active GPS session.
                                "groupTripActive" to false, "groupTripUpdatedAt" to Timestamp.now(),
                                "driverLat" to com.google.firebase.firestore.FieldValue.delete(),
                                "driverLng" to com.google.firebase.firestore.FieldValue.delete(),
                                "driverSpeedKmh" to com.google.firebase.firestore.FieldValue.delete(),
                                "groupLocationUpdatedAt" to com.google.firebase.firestore.FieldValue.delete(),
                                "groupTripStartedAt" to com.google.firebase.firestore.FieldValue.delete(),
                                "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()
                            )
                            if (shiftTime.isNotBlank()) assignment["scheduleTime"] = shiftTime
                            groupRef.set(assignment, com.google.firebase.firestore.SetOptions.merge())
                                .addOnSuccessListener {
                                    driverStatus.text = "Assigned driver: " + selected.display()
                                    if (shiftTime.isNotBlank()) {
                                        groupRef.collection("students").get().addOnSuccessListener { students ->
                                            val batch = db.batch()
                                            students.documents.forEach { student ->
                                                val studentUpdates = hashMapOf<String, Any>(
                                                    "shiftName" to shiftName,
                                                    "scheduleDays" to "EVERY_DAY",
                                                    "reminderEnabled" to true,
                                                    "updatedAt" to Timestamp.now()
                                                )
                                                if (student.getString("reminderTime").isNullOrBlank()) {
                                                    studentUpdates["reminderTime"] = shiftTime
                                                }
                                                if (student.getString("pickupTime").isNullOrBlank()) {
                                                    studentUpdates["pickupTime"] = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(SimpleDateFormat("HH:mm", Locale.US).parse(shiftTime)!!)
                                                }
                                                batch.update(student.reference, studentUpdates)
                                            }
                                            if (students.isEmpty()) {
                                                toast("Driver assigned to $subtitle. Add students to this group.")
                                            } else {
                                                batch.commit().addOnSuccessListener {
                                                    toast("Driver assigned. ${students.size()} students set for every day at $shiftTime.")
                                                }.addOnFailureListener { e -> toast("Driver assigned, but student schedule update failed: " + e.localizedMessage) }
                                            }
                                        }.addOnFailureListener { e -> toast("Driver assigned, but students could not be updated: " + e.localizedMessage) }
                                    } else {
                                        toast("Driver assigned to $subtitle")
                                    }
                                }
                                .addOnFailureListener { e -> toast("Driver assignment failed: " + e.localizedMessage) }
                        }.show()
                }.addOnFailureListener { e ->
                    chooseDriver.isEnabled = true
                    chooseDriver.text = "SELECT APPROVED DRIVER"
                    toast("Driver list failed: " + e.localizedMessage)
                }
            }
            val driverActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            chooseDriver.text = "SELECT APPROVED DRIVER"
            driverActions.addView(chooseDriver, LinearLayout.LayoutParams(0, dp(46), 1f))
            val unassignDriver = dutyOutlineButton("UNASSIGN") {
                AlertDialog.Builder(this)
                    .setTitle("Unassign driver?")
                    .setMessage("Remove the driver from $subtitle? Student records and duty settings will be kept.")
                    .setNegativeButton("CANCEL", null)
                    .setPositiveButton("UNASSIGN") { _, _ ->
                        groupRef.set(mapOf(
                            "driverUid" to com.google.firebase.firestore.FieldValue.delete(),
                            "driverName" to com.google.firebase.firestore.FieldValue.delete(),
                            // Stop the group's live-sharing state before removing its assigned driver.
                            "groupTripActive" to false,
                            "groupTripUpdatedAt" to Timestamp.now(),
                            "driverLat" to com.google.firebase.firestore.FieldValue.delete(),
                            "driverLng" to com.google.firebase.firestore.FieldValue.delete(),
                            "driverSpeedKmh" to com.google.firebase.firestore.FieldValue.delete(),
                            "groupLocationUpdatedAt" to com.google.firebase.firestore.FieldValue.delete(),
                            "groupTripStartedAt" to com.google.firebase.firestore.FieldValue.delete(),
                            "updatedBy" to (auth.currentUser?.uid ?: ""),
                            "updatedAt" to Timestamp.now()
                        ), com.google.firebase.firestore.SetOptions.merge())
                            .addOnSuccessListener {
                                driverStatus.text = "Assigned driver: Not set"
                                logDutyHistory(key, "DRIVER_UNASSIGNED", status = "Driver unassigned")
                                toast("Driver unassigned from $subtitle")
                            }
                            .addOnFailureListener { e -> toast("Could not unassign driver: " + e.localizedMessage) }
                    }.show()
            }
            driverActions.addView(unassignDriver, LinearLayout.LayoutParams(dp(112), dp(46)))
            controls.addView(driverActions)
            panelBody.addView(controls)
            groupCard.addView(space(5))
            adminWorkspaceListeners.add(groupRef.addSnapshotListener { doc, error ->
                if (error != null) {
                    driverStatus.text = "Sync unavailable • " + (error.localizedMessage ?: "retry")
                    return@addSnapshotListener
                }
                if (doc == null || !doc.exists()) return@addSnapshotListener
                val storedTime = when (key) {
                    "ahi_academy_afternoon" -> doc.getString("scheduleTime").orEmpty()
                    else -> defaultGroupTime.ifBlank { doc.getString("scheduleTime").orEmpty() }
                }
                val resetUnknownAhiTime = key == "ahi_academy_afternoon" && storedTime.trim().startsWith("09:10")
                if (resetUnknownAhiTime) {
                    groupRef.update(mapOf(
                        "scheduleTime" to com.google.firebase.firestore.FieldValue.delete(),
                        "enabled" to false,
                        "groupTripActive" to false,
                        "updatedAt" to Timestamp.now()
                    ))
                }
                val savedTime = if (resetUnknownAhiTime) "" else storedTime
                val savedTimeDisplay = displayIndiaTime(savedTime).takeUnless { it == "Not set" }.orEmpty()
                shiftLabel.text = "SHIFT • $subtitle" + if (savedTimeDisplay.isBlank()) "" else " • $savedTimeDisplay"
                timeValue.tag = savedTime
                timeValue.text = if (savedTime.isBlank()) "SET TIME" else runCatching {
                    SimpleDateFormat("hh:mm a", Locale.getDefault()).format(
                        SimpleDateFormat("HH:mm", Locale.getDefault()).parse(savedTime)!!
                    )
                }.getOrDefault(savedTime)
                enabled.setOnCheckedChangeListener(null)
                enabled.isChecked = doc.getBoolean("enabled") == true && savedTime.isNotBlank()
                if (doc.getBoolean("enabled") == true && savedTime.isBlank()) groupRef.update("enabled", false)
                enabled.text = if (enabled.isChecked) "DUTY GROUP ON" else "DUTY GROUP OFF"
                enabled.setTextColor(if (enabled.isChecked) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                driverStatus.text = "Assigned driver: " + (doc.getString("driverName") ?: "Not set")
                enabled.setOnCheckedChangeListener { _, next ->
                    if (next && doc.getString("driverUid").isNullOrBlank()) {
                        toast("Please pick an approved driver first.")
                        groupRef.update("enabled", false)
                        return@setOnCheckedChangeListener
                    }
                    if (next && savedTime.isBlank()) {
                        toast("Please set the duty time first.")
                        groupRef.update("enabled", false)
                        return@setOnCheckedChangeListener
                    }
                    enabled.text = if (next) "DUTY GROUP ON" else "DUTY GROUP OFF"
                    enabled.setTextColor(if (next) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                    saveDutyGroupControl(groupRef, key, title, next, null, enabled, driverStatus)
                }
            })

            val manage = dutyOutlineButton("MANAGE " + subtitle.substringBefore(" •").uppercase() + " STUDENTS") { renderDutyGroup(key, title) }
            manage.text = "MANAGE STUDENTS • " + subtitle.substringBefore(" •").uppercase()
            panelBody.addView(manage, LinearLayout.LayoutParams(-1, dp(48)))
            val studentCountLabel = label("STUDENTS: LOADING / 10", 10f, if (composeNightMode) Color.rgb(190, 205, 196) else Color.rgb(69, 107, 87), true)
            panelBody.addView(studentCountLabel)
            adminWorkspaceListeners.add(groupRef.collection("students").addSnapshotListener { roster, rosterError ->
                if (rosterError != null) {
                    studentCountLabel.text = "STUDENTS: COUNT UNAVAILABLE"
                } else {
                    val activeCount = roster?.documents.orEmpty().size
                    studentCountLabel.text = "STUDENTS: $activeCount / 10"
                }
            })

        }


        // Screenshot-inspired dashboard overview, backed by the existing six Firestore duty groups.
        val dashboard = card().apply { setPadding(dp(12), dp(12), dp(12), dp(12)) }
        dashboard.addView(label("ADMIN WORKSPACE", 22f, ink, true))
        dashboard.addView(label("ALL Z-CAB DUTY GROUPS", 12f, if (composeNightMode) Color.rgb(190, 235, 211) else Color.rgb(37, 78, 130), true))
        dashboard.addView(space(8))
        val dateActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val dateStatus = label("● SYNCED • TODAY", 11f, Color.rgb(4, 120, 87), true)
        dateActions.addView(dateStatus, LinearLayout.LayoutParams(0, dp(40), 1f))
        dateActions.addView(dutyOutlineButton("TODAY") {
            dateStatus.text = "● TODAY • " + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        }, LinearLayout.LayoutParams(dp(76), dp(40)))
        dateActions.addView(space(5))
        dateActions.addView(dutyOutlineButton("TOMORROW") {
            dateStatus.text = "● TOMORROW • " + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(System.currentTimeMillis() + 86_400_000L))
        }, LinearLayout.LayoutParams(dp(94), dp(40)))
        dashboard.addView(dateActions)
        dashboard.addView(space(8))

        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun statTile(caption: String, value: String, tint: Int): LinearLayout = card().apply {
            setPadding(dp(8), dp(9), dp(8), dp(9))
            addView(label(caption, 9f, if (composeNightMode) Color.rgb(190, 205, 196) else Color.rgb(100, 116, 139), true))
            addView(label(value, 22f, tint, true))
        }
        val totalStat = statTile("TOTAL GROUPS", groups.size.toString(), Color.rgb(37, 99, 180))
        val assignedStat = statTile("ASSIGNED", "…", Color.rgb(4, 120, 87))
        val unassignedStat = statTile("UNASSIGNED", "…", Color.rgb(185, 28, 28))
        val capacityStat = statTile("OVER CAPACITY", "—", Color.rgb(180, 83, 9))
        listOf(totalStat, assignedStat, unassignedStat, capacityStat).forEachIndexed { i, tile ->
            if (i > 0) stats.addView(space(4))
            stats.addView(tile, LinearLayout.LayoutParams(0, -2, 1f))
        }
        dashboard.addView(stats)
        val liveStudentCounts = mutableMapOf<String, Int>()
        groups.forEach { (key, _, _) ->
            adminWorkspaceListeners.add(db.collection("dutyGroupControls").document(key)
                .collection("students").addSnapshotListener { students, studentError ->
                    if (studentError != null || students == null) return@addSnapshotListener
                    liveStudentCounts[key] = students.documents.size
                    val overCapacity = liveStudentCounts.values.count { it > 10 }
                    capacityStat.removeAllViews()
                    capacityStat.addView(label("OVER CAPACITY", 9f, if (composeNightMode) Color.rgb(190, 205, 196) else Color.rgb(100, 116, 139), true))
                    capacityStat.addView(label(overCapacity.toString(), 22f, Color.rgb(180, 83, 9), true))
                })
        }
        adminWorkspaceListeners.add(db.collection("dutyGroupControls").addSnapshotListener { snapshot, error ->
            if (error != null) {
                dateStatus.text = "● SYNC ERROR • " + (error.localizedMessage ?: "retry")
                return@addSnapshotListener
            }
            dateStatus.text = "● LIVE SYNC • " + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
            val docs = snapshot?.documents.orEmpty().filter { doc -> groups.any { it.first == doc.id } }
            val assignedCount = docs.count { !it.getString("driverUid").isNullOrBlank() }
            assignedStat.removeAllViews()
            assignedStat.addView(label("ASSIGNED", 9f, if (composeNightMode) Color.rgb(190, 205, 196) else Color.rgb(100, 116, 139), true))
            assignedStat.addView(label(assignedCount.toString(), 22f, Color.rgb(4, 120, 87), true))
            unassignedStat.removeAllViews()
            unassignedStat.addView(label("UNASSIGNED", 9f, if (composeNightMode) Color.rgb(190, 205, 196) else Color.rgb(100, 116, 139), true))
            unassignedStat.addView(label((groups.size - assignedCount).coerceAtLeast(0).toString(), 22f, Color.rgb(185, 28, 28), true))
        })

        val shortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        shortcuts.addView(dutyOutlineButton("+ ADD DRIVER") { renderUserApprovals() },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        shortcuts.addView(space(5))
        shortcuts.addView(dutyOutlineButton("+ ADD STUDENT") { renderAllGroupsAndStudents() },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        dashboard.addView(space(7))
        dashboard.addView(shortcuts)
        val exportActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        exportActions.addView(dutyOutlineButton("CSV EXPORT") {
            db.collection("dutyGroupControls").get().addOnSuccessListener { snapshot ->
                val csv = buildString {
                    append("Duty Key,Group,Driver,Enabled\\n")
                    groups.forEach { (key, title, subtitle) ->
                        val doc = snapshot?.documents?.firstOrNull { it.id == key }
                        val values = listOf(key, title + " - " + subtitle, doc?.getString("driverName").orEmpty(), (doc?.getBoolean("enabled") == true).toString())
                        append(values.joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" })
                        append("\\n")
                    }
                }
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_SUBJECT, "Z-CAB duty groups")
                    putExtra(Intent.EXTRA_TEXT, csv)
                }
                startActivity(Intent.createChooser(share, "Export Z-CAB duty groups"))
            }.addOnFailureListener { e -> toast("CSV export failed: " + e.localizedMessage) }
        }, LinearLayout.LayoutParams(0, dp(40), 1f))
        exportActions.addView(space(6))
        exportActions.addView(dutyOutlineButton("PRINT") {
            db.collection("dutyGroupControls").get().addOnSuccessListener { snapshot ->
                val rows = groups.joinToString("") { (key, title, subtitle) ->
                    val doc = snapshot?.documents?.firstOrNull { it.id == key }
                    "<tr><td>$title</td><td>$subtitle</td><td>${doc?.getString("driverName") ?: "Unassigned"}</td><td>${if (doc?.getBoolean("enabled") == true) "ON" else "OFF"}</td></tr>"
                }
                val printView = WebView(this)
                printView.loadDataWithBaseURL(null, "<html><body><h2>Z-CAB Admin Workspace</h2><p>All eight school duty groups</p><table border='1' cellspacing='0' cellpadding='8'><tr><th>Group</th><th>Shift</th><th>Driver</th><th>Status</th></tr>$rows</table></body></html>", "text/html", "UTF-8", null)
                printView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        val manager = getSystemService(android.content.Context.PRINT_SERVICE) as android.print.PrintManager
                        manager.print("Z-CAB Admin Workspace", view.createPrintDocumentAdapter("Z-CAB Admin Workspace"), android.print.PrintAttributes.Builder().build())
                    }
                }
            }.addOnFailureListener { e -> toast("Print data could not load: " + e.localizedMessage) }
        }, LinearLayout.LayoutParams(0, dp(40), 1f))
        dashboard.addView(space(6))
        dashboard.addView(exportActions)

        // Replace the old One-Click Duty Assignment panel with a simple student-management card.
        val addStudentPanel = card().apply { setPadding(dp(14), dp(14), dp(14), dp(14)) }
        addStudentPanel.addView(label("ADD NEW STUDENT", 16f, Color.rgb(4, 120, 87), true))
        addStudentPanel.addView(label("Add a student to an existing school group. Existing student records and duty assignments are kept.", 12f, Color.rgb(69, 107, 87)))
        addStudentPanel.addView(space(8))
        addStudentPanel.addView(dutyOutlineButton("+ ADD / MANAGE STUDENTS") {
            renderAllGroupsAndStudents()
        }, LinearLayout.LayoutParams(-1, dp(48)))
        addStudentPanel.addView(space(6))
        addStudentPanel.addView(dutyOutlineButton("OPEN FOUR SCHOOL CARDS") {
            renderDutyManagement()
        }, LinearLayout.LayoutParams(-1, dp(44)))

        // One shared horizontal school selector for Admin Workplace; show only the selected school's two shifts.
        var selectedAdminInstitution = "siet_college"
        val adminSchoolPicker = card().apply { setPadding(dp(10), dp(10), dp(10), dp(10)) }
        adminSchoolPicker.addView(label("SELECT SCHOOL  •  SWIPE →", 11f,
            if (composeNightMode) Color.rgb(190, 235, 211) else Color.rgb(69, 107, 87), true))
        val adminSchoolScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isSmoothScrollingEnabled = true
        }
        val adminSchoolRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        adminSchoolScroll.addView(adminSchoolRow)
        val adminSchoolButtons = linkedMapOf<String, TextView>()
        val adminSchools = listOf(
            "siet_college" to "SIET College",
            "anjuman_school" to "Anjuman School",
            "ahi_academy" to "AHI Academy for Women",
            "al_hira_model_school" to "Al Hira Model School"
        )
        fun refreshAdminSchoolPicker() {
            institutionCards.forEach { (dutyKey, view) ->
                val schoolKey = when {
                    dutyKey.startsWith("siet_college") -> "siet_college"
                    dutyKey.startsWith("anjuman_school") -> "anjuman_school"
                    dutyKey.startsWith("ahi_academy") -> "ahi_academy"
                    dutyKey.startsWith("al_hira_model_school") -> "al_hira_model_school"
                    else -> ""
                }
                view.visibility = if (schoolKey == selectedAdminInstitution) View.VISIBLE else View.GONE
            }
            adminSchoolButtons.forEach { (key, tab) ->
                val selected = key == selectedAdminInstitution
                tab.setTextColor(if (selected) Color.WHITE else if (composeNightMode) Color.rgb(228, 236, 231) else Color.rgb(6, 78, 59))
                tab.background = GradientDrawable().apply {
                    setColor(if (selected) Color.rgb(4, 120, 87) else if (composeNightMode) Color.rgb(38, 53, 46) else Color.rgb(245, 250, 247))
                    setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(209, 232, 218))
                    cornerRadius = dp(22).toFloat()
                }
            }
        }
        adminSchools.forEach { (key, schoolName) ->
            val tab = TextView(this).apply {
                text = schoolName
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1
                minWidth = dp(180)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedAdminInstitution = key
                    refreshAdminSchoolPicker()
                }
            }
            adminSchoolButtons[key] = tab
            adminSchoolRow.addView(tab, LinearLayout.LayoutParams(dp(190), dp(48)).apply { marginEnd = dp(8) })
        }
        adminSchoolPicker.addView(adminSchoolScroll, LinearLayout.LayoutParams(-1, dp(54)))
        body.addView(adminSchoolPicker)
        refreshAdminSchoolPicker()

        body.addView(dashboard)
        body.addView(space(8))
        body.addView(addStudentPanel)
        body.addView(space(8))
        val groupCards = institutionCards.values.toList()
        // Render the six real shift cards immediately under the section heading.
        // This makes the duty cards the primary content, before optional quick views.
        groupCards.forEach { groupCard ->
            body.addView(space(10))
            body.addView(groupCard, LinearLayout.LayoutParams(-1, -2))
        }
        // Demo-reference quick views and searchable live group list.
        val quickViews = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val quickRowOne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val morningQuick = dutyOutlineButton("● MANAGE STUDENTS • MORNING PICK-UP") {
            renderDutyGroup("anjuman_school_morning", "Anjuman School • Morning pick-up")
        }
        val dropQuick = dutyOutlineButton("● MANAGE STUDENTS • DROP-OFF") {
            renderDutyGroup("anjuman_school_afternoon", "Anjuman School • Afternoon drop-off")
        }
        quickRowOne.addView(morningQuick, LinearLayout.LayoutParams(0, dp(48), 1f))
        quickRowOne.addView(space(6))
        quickRowOne.addView(dropQuick, LinearLayout.LayoutParams(0, dp(48), 1f))
        quickViews.addView(quickRowOne)
        val overviewButton = dutyOutlineButton("DUTY ASSIGNMENT OVERVIEW • VIEW ALERTS") {
            db.collection("dutyGroupControls").get().addOnSuccessListener { snapshot ->
                val relevant = snapshot.documents.filter { doc -> groups.any { it.first == doc.id } }
                val unassigned = groups.filter { group -> relevant.firstOrNull { it.id == group.first }?.getString("driverUid").isNullOrBlank() }
                val disabled = relevant.filter { it.getBoolean("enabled") != true }
                val overviewContent = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(24), dp(8), dp(24), dp(8))
                    addView(label("Groups: ${groups.size}", 15f, Color.WHITE, false))
                    addView(space(8))
                    addView(label("Unassigned: ${unassigned.size}", 15f, Color.WHITE, false))
                    addView(space(8))
                    addView(label("Duty switched off: ${disabled.size}", 15f, Color.WHITE, false))
                    if (unassigned.isNotEmpty()) {
                        addView(space(12))
                        addView(label("Unassigned shifts", 14f, Color.WHITE, true))
                        unassigned.forEach { item ->
                            addView(label(item.third, 13f, Color.WHITE, false))
                        }
                    } else {
                        addView(space(12))
                        addView(label("All duty shifts have an assigned driver.", 14f, Color.WHITE, false))
                    }
                }
                AlertDialog.Builder(this)
                    .setTitle("Duty assignment overview • UPDATED")
                    .setView(overviewContent)
                    .setPositiveButton("OK", null)
                    .show()

            }.addOnFailureListener { e -> toast("Overview failed: " + e.localizedMessage) }
        }
        quickViews.addView(space(6))
        quickViews.addView(overviewButton, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(quickViews)
        body.addView(space(8))

        val listTools = card().apply { setPadding(dp(10), dp(10), dp(10), dp(10)) }
        val searchBox = EditText(this).apply {
            hint = "Search group, school, shift or driver…"
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackground(GradientDrawable().apply { setColor(Color.WHITE); setStroke(dp(1), Color.rgb(203, 213, 225)); cornerRadius = dp(12).toFloat() })
        }
        listTools.addView(label("SEARCH SCHOOL, GROUP, OR DRIVER", 11f, Color.rgb(6, 78, 59), true))
        listTools.addView(searchBox, LinearLayout.LayoutParams(-1, dp(46)))
        val filterBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        var activeFilter = "ALL"
        val filterButtons = mutableListOf<Button>()
        fun refreshGroupVisibility() {
            val query = searchBox.text?.toString()?.trim()?.lowercase(Locale.getDefault()).orEmpty()
            institutionCards.forEach { (key, groupCard) ->
                val group = groups.firstOrNull { it.first == key }
                val matchesText = query.isBlank() || listOfNotNull(key, group?.second, group?.third).any { it.lowercase(Locale.getDefault()).contains(query) }
                val assigned = groupCard.tag as? Boolean
                val matchesFilter = activeFilter == "ALL" || (activeFilter == "ASSIGNED" && assigned == true) || (activeFilter == "UNASSIGNED" && assigned == false)
                groupCard.visibility = if (matchesText && matchesFilter) View.VISIBLE else View.GONE
            }
        }
        listOf("ALL", "ASSIGNED", "UNASSIGNED").forEach { filter ->
            val button = dutyOutlineButton(filter) {
                activeFilter = filter
                filterButtons.forEach { it.alpha = if (it.text.toString() == filter) 1f else 0.55f }
                refreshGroupVisibility()
            }
            button.alpha = if (filter == "ALL") 1f else 0.55f
            filterButtons.add(button)
            filterBar.addView(button, LinearLayout.LayoutParams(0, dp(40), 1f))
            filterBar.addView(space(4))
        }
        listTools.addView(space(6))
        listTools.addView(filterBar)
        body.addView(listTools)
        adminWorkspaceListeners.add(db.collection("dutyGroupControls").addSnapshotListener { snapshot, error ->
            if (error != null) return@addSnapshotListener
            groups.forEach { (key, _, _) ->
                val doc = snapshot?.documents?.firstOrNull { it.id == key }
                institutionCards[key]?.tag = !doc?.getString("driverUid").isNullOrBlank()
            }
            refreshGroupVisibility()
        })
        searchBox.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refreshGroupVisibility() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        // Group cards were rendered immediately below the group section heading above.
        body.addView(space(12))
        body.addView(dutyOutlineButton("+ ADD / MANAGE STUDENTS") { renderAllGroupsAndStudents() },
            LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(space(8))
        body.addView(dutyOutlineButton("REFRESH WORKSPACE") { renderDutyManagement() },
            LinearLayout.LayoutParams(-1, dp(44)))
    }

    private fun showDriverDutySchedules() {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            toast("Please sign in again.")
            return
        }
        // Driver workspace shows only duty groups explicitly assigned by Admin.
        // Do not mix in separately-created dutySchedules or unrelated duties.
        currentWorkspace = "Assigned Driver Groups"
        renderShell(
            "MY DUTY SCHEDULES & ASSIGNED DUTIES",
            "Your assigned school groups, pickup times and drop schedules.",
            true
        )
        body.addView(dutyOutlineButton("⌂  HOME") { renderHome() },
            LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(8) })
        body.addView(label("DRIVER WORKSPACE • YOUR ASSIGNED GROUPS ONLY", 15f, Color.rgb(22, 132, 76), true))
        body.addView(label("This page shows your assigned school groups and their pickup / drop schedules.", 11f, if (composeNightMode) Color.rgb(190, 220, 202) else Color.rgb(69, 107, 87)))
        body.addView(space(6))
        renderAssignedDutyGroups(body, onlyCurrentDriver = true)
        body.addView(space(8))
        body.addView(dutyOutlineButton("↻ REFRESH DUTIES") { showDriverDutySchedules() },
            LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(space(8))
        body.addView(dutyOutlineButton("← BACK TO DRIVER WORKSPACE") { renderHome() },
            LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun renderAssignedDutyGroups(container: LinearLayout, onlyCurrentDriver: Boolean = currentRole != "admin", showHeading: Boolean = true) {
        studentRosterListeners.forEach { it.remove() }
        studentRosterListeners.clear()
        val uid = auth.currentUser?.uid ?: return
        if (showHeading) {
            container.addView(label(
                if (onlyCurrentDriver) "MY ASSIGNED DUTY GROUPS" else "ALL Z-CAB DUTY GROUPS",
                15f, Color.rgb(22, 132, 76), true
            ))
            container.addView(label(
                if (onlyCurrentDriver) "Your assigned school groups."
                else "Admin fleet view • all schedules and student journeys.",
                11f, Color.rgb(69, 107, 87)
            ))
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(list)

        val canonicalKeys = setOf(
            "anjuman_school_morning", "anjuman_school_afternoon",
            "siet_college_morning", "siet_college_afternoon",
            "ahi_academy_morning", "ahi_academy_afternoon",
            "al_hira_model_school_morning", "al_hira_model_school_afternoon"
        )
        val progressCollection = db.collection("driverDutyProgress").document(uid).collection("groups")
        // Admin management reads the fleet; Driver workspace always queries and verifies this UID.
        val groupQuery = if (currentRole == "admin" && !onlyCurrentDriver) {
            db.collection("dutyGroupControls")
        } else {
            db.collection("dutyGroupControls").whereEqualTo("driverUid", uid)
        }
        adminWorkspaceListeners.add(groupQuery.addSnapshotListener { groups, groupError ->
                if (groupError != null) {
                    list.removeAllViews()
                    list.addView(empty("Unable to sync duty groups: " + groupError.localizedMessage))
                    return@addSnapshotListener
                }
                studentRosterListeners.forEach { it.remove() }
                studentRosterListeners.clear()
                val groupSnapshot = groups ?: return@addSnapshotListener
                val assigned = groupSnapshot.documents
                    .mapNotNull { doc ->
                        val key = doc.getString("dutyKey")?.takeIf { it.isNotBlank() } ?: doc.id
                        val belongsToAccount = if (onlyCurrentDriver) {
                            doc.getString("driverUid") == uid
                        } else {
                            currentRole == "admin"
                        }
                        if (key !in canonicalKeys || !belongsToAccount) null else key to doc
                    }
                    .distinctBy { it.first }
                if (assigned.isEmpty()) {
                    list.removeAllViews()
                    list.addView(empty(if (onlyCurrentDriver) "No duties are assigned to this account yet. Ask Admin to assign a school group to your account." else "No duty groups have been created yet."))
                    return@addSnapshotListener
                }

                progressCollection.get().addOnSuccessListener { progressSnapshot ->
                    val progress = progressSnapshot.documents.associateBy { it.id }
                    val ordered = assigned.sortedWith(
                        compareBy<Pair<String, com.google.firebase.firestore.DocumentSnapshot>>(
                            { progress[it.first]?.getBoolean("completed") == true },
                            { progress[it.first]?.getLong("sortOrder") ?: Long.MAX_VALUE },
                            { it.second.getString("dutyTitle") ?: it.first }
                        )
                    )
                    list.removeAllViews()
                    val assignedGroupCount = assigned.count { it.second.getBoolean("enabled") == true && !it.second.getString("driverUid").isNullOrBlank() }
                    list.addView(label("$assignedGroupCount assigned of 8 groups", 13f, Color.rgb(4, 120, 87), true))
                    list.addView(space(6))

                    // Shared one-line school switch. This renderer is used by Driver, Admin + Driver,
                    // Admin Workplace and assigned-duty views. Only the selected school's groups are shown.
                    val institutionOptions = listOf(
                        "siet_college" to "SIET College",
                        "anjuman_school" to "Anjuman School",
                        "ahi_academy" to "AHI Academy for Women",
                        "al_hira_model_school" to "Al Hira Model School"
                    )
                    var selectedInstitution = "anjuman_school"
                    val groupCards = linkedMapOf<String, View>()
                    var showCompletedDuties = !onlyCurrentDriver
                    val pickerCard = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(12), dp(8), dp(12), dp(8))
                        background = GradientDrawable().apply {
                            setColor(panel)
                            setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(209, 232, 218))
                            cornerRadius = dp(20).toFloat()
                        }
                    }
                    val pickerHeader = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    pickerHeader.addView(label("SELECT SCHOOL  •  SWIPE →", 11f, if (composeNightMode) Color.rgb(190, 235, 211) else Color.rgb(69, 107, 87), true))
                    pickerCard.addView(pickerHeader)
                    val institutionScroll = android.widget.HorizontalScrollView(this).apply {
                        isHorizontalScrollBarEnabled = false
                        isFillViewport = false
                        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                        isSmoothScrollingEnabled = true
                        layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                    }
                    val institutionRows = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    institutionScroll.addView(institutionRows)
                    val institutionButtons = linkedMapOf<String, TextView>()
                    fun refreshInstitutionPicker() {
                        groupCards.forEach { (groupKey, view) ->
                            val institutionKey = when {
                                groupKey.startsWith("siet_college") -> "siet_college"
                                groupKey.startsWith("anjuman_school") -> "anjuman_school"
                                groupKey.startsWith("ahi_academy") -> "ahi_academy"
                                groupKey.startsWith("al_hira_model_school") || groupKey.startsWith("al_hira") -> "al_hira_model_school"
                                else -> ""
                            }
                            val dutyKey = view.tag as? String
                            val isCompleted = dutyKey?.let { progress[it]?.getBoolean("completed") == true } == true
                            val matchesCompletion = !onlyCurrentDriver || showCompletedDuties || !isCompleted
                            view.visibility = if (institutionKey == selectedInstitution && matchesCompletion) View.VISIBLE else View.GONE
                        }
                        institutionButtons.forEach { (key, button) ->
                            val selected = key == selectedInstitution
                            button.setTextColor(if (selected) Color.WHITE else if (composeNightMode) Color.rgb(228, 236, 231) else Color.rgb(6, 78, 59))
                            button.background = GradientDrawable().apply {
                                setColor(if (selected) Color.rgb(4, 120, 87) else if (composeNightMode) Color.rgb(38, 53, 46) else Color.rgb(245, 250, 247))
                                setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(209, 232, 218))
                                cornerRadius = dp(22).toFloat()
                            }
                        }
                    }
                    institutionOptions.forEach { (key, title) ->
                        val option = TextView(this).apply {
                            text = title
                            textSize = 12f
                            typeface = Typeface.DEFAULT_BOLD
                            gravity = Gravity.CENTER
                            maxLines = 1
                            minWidth = dp(180)
                            minimumHeight = dp(48)
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                            isClickable = true
                            isFocusable = true
                            setOnClickListener {
                                selectedInstitution = key
                                refreshInstitutionPicker()
                            }
                        }
                        institutionButtons[key] = option
                        institutionRows.addView(option, LinearLayout.LayoutParams(dp(190), dp(48)).apply {
                            marginEnd = dp(8)
                        })
                    }
                    pickerCard.addView(institutionScroll)
                    list.addView(pickerCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
                    val completedCount = ordered.count { progress[it.first]?.getBoolean("completed") == true }
                    if (onlyCurrentDriver && completedCount > 0) {
                        lateinit var completedToggle: Button
                        completedToggle = dutyOutlineButton("VIEW COMPLETED DUTIES • $completedCount") {
                            showCompletedDuties = !showCompletedDuties
                            completedToggle.text = if (showCompletedDuties) "HIDE COMPLETED DUTIES" else "VIEW COMPLETED DUTIES • $completedCount"
                            refreshInstitutionPicker()
                        }
                        list.addView(completedToggle, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(8) })
                    }

                    ordered.forEachIndexed { index, (key, group) ->
                        val groupCard = card().apply { setBackgroundColor(Color.argb(224, 255, 255, 255)); setPadding(dp(10), dp(10), dp(10), dp(10)) }
                        groupCards[key] = groupCard
                        groupCard.visibility = View.GONE
                        groupCard.tag = key
                        groupCard.alpha = if (progress[key]?.getBoolean("completed") == true) 0.68f else 1f
                        groupCard.setOnLongClickListener {
                            if (progress[key]?.getBoolean("completed") == true) {
                                toast("Completed duties cannot be reordered.")
                                true
                            } else {
                                val clip = android.content.ClipData.newPlainText("zcab-duty-key", key)
                                it.startDragAndDrop(clip, View.DragShadowBuilder(it), it, 0)
                                true
                            }
                        }
                        var completed = progress[key]?.getBoolean("completed") == true
                        val groupEnabled = group.getBoolean("enabled") == true
                        val finishDutySlot = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(-1, -2)
                        }
                        val groupHeadingRow = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        groupHeadingRow.addView(label(group.getString("dutyTitle") ?: key, 15f, gold, true),
                            LinearLayout.LayoutParams(0, -2, 1f))
                        groupHeadingRow.addView(finishDutySlot, LinearLayout.LayoutParams(0, -2, 1f))
                        groupCard.addView(groupHeadingRow)
                        groupCard.addView(label("HOLD & DRAG  •  DUTY ${index + 1}", 10f, Color.rgb(69, 107, 87), true))
                        val groupStatusLabel = label(
                            when {
                                completed -> "DUTY COMPLETED"
                                groupEnabled -> "DUTY ON"
                                else -> "DUTY OFF • Contact Admin to enable"
                            },
                            11f,
                            if (completed) Color.rgb(69, 107, 87) else if (groupEnabled) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45),
                            true
                        )
                        groupCard.addView(groupStatusLabel)
                        val completionHint = label("Completed duties are faded and moved below active duties.", 11f, Color.rgb(69, 107, 87))
                        completionHint.visibility = if (completed) View.VISIBLE else View.GONE
                        groupCard.addView(completionHint)
                        if (!completed && !groupEnabled) {
                            groupCard.addView(label("This group is switched off by Admin. Contact Admin to enable it.", 11f, Color.rgb(69, 107, 87)))
                        }

                        val roster = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                        groupCard.addView(roster)
                        if (!groupEnabled && !completed) roster.addView(label("This duty is OFF. Student actions are hidden until Admin turns it ON.", 10f, Color.rgb(190, 35, 45), true))
                        val cardParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
                        list.addView(groupCard, cardParams)
                        refreshInstitutionPicker()

                        // Keep real student records visible on Admin Home even when a shift is OFF or completed.
                        // Only interactive actions are disabled for inactive duties.
                        studentRosterListeners.add(group.reference.collection("students").addSnapshotListener { students, studentError ->
                            if (studentError != null) {
                                roster.removeAllViews()
                                roster.addView(empty("Unable to sync students: " + studentError.localizedMessage))
                                return@addSnapshotListener
                            }
                            if (students == null) return@addSnapshotListener
                            roster.removeAllViews()
                                val activeStudents = students.documents.filter { it.getBoolean("active") != false }
                                    .distinctBy { student ->
                                        listOf(
                                            student.getString("studentName").orEmpty().trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " "),
                                            student.getString("parentPhone").orEmpty().filter(Char::isDigit)
                                        ).joinToString("|")
                                    }.sortedWith(compareBy<com.google.firebase.firestore.DocumentSnapshot>(
                                        { it.getLong("sortOrder") ?: Long.MAX_VALUE },
                                        { it.getString("pickupTime") ?: "" },
                                        { it.getString("studentName") ?: "" }
                                    ))
                                // A saved completion flag is valid only while every currently active student
                                // is actually dropped off. New/changed rosters must reopen the duty.
                                val allDropped = activeStudents.isNotEmpty() && activeStudents.all { student ->
                                    val status = student.getString("dropStatus")
                                    status.equals("Arrived", true) || status.equals("Dropped off", true)
                                }
                                if (completed && !allDropped) {
                                    completed = false
                                    groupCard.alpha = 1f
                                    groupStatusLabel.text = if (groupEnabled) "DUTY ON" else "DUTY OFF • Contact Admin to enable"
                                    groupStatusLabel.setTextColor(if (groupEnabled) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                                    completionHint.visibility = View.GONE
                                    progressCollection.document(key).set(mapOf(
                                        "completed" to false,
                                        "completedAt" to com.google.firebase.firestore.FieldValue.delete(),
                                        "sortOrder" to (progress[key]?.getLong("sortOrder")?.toInt() ?: index),
                                        "updatedAt" to Timestamp.now()
                                    ), com.google.firebase.firestore.SetOptions.merge())
                                        .addOnFailureListener { e -> toast("Stale duty completion reset failed: " + e.localizedMessage) }
                                }
                                roster.addView(label("${activeStudents.size}/10 STUDENTS", 10f, Color.rgb(69, 107, 87), true))
                                if (activeStudents.isEmpty()) {
                                    roster.addView(label("No students added to this group yet. Admin can add students or import existing schedules.", 11f, Color.rgb(69, 107, 87)))
                                }
                                activeStudents.forEach { student ->
                                    val row = card().apply {
                                        setPadding(dp(11), dp(10), dp(11), dp(10))
                                        elevation = dp(2).toFloat()
                                        tag = student.id
                                        setOnLongClickListener {
                                            if (!groupEnabled || completed) {
                                                toast("Only active duties can be reordered.")
                                                true
                                            } else {
                                                val clip = android.content.ClipData.newPlainText("zcab-student-id", student.id)
                                                it.startDragAndDrop(clip, View.DragShadowBuilder(it), it, 0)
                                                true
                                            }
                                        }
                                    }
                                    val studentName = student.getString("studentName").orEmpty().trim().ifBlank { "Student" }
                                    val pickupStatus = student.getString("pickupStatus") ?: "Waiting for pickup"
                                    val dropStatus = student.getString("dropStatus") ?: "Waiting for drop-off"
                                    val journeyStage = when {
                                        (dropStatus.equals("Arrived", true) || dropStatus.equals("Dropped off", true)) -> 4
                                        pickupStatus.equals("En Route", true) -> 3
                                        pickupStatus.equals("Child onboard", true) -> 2
                                        pickupStatus.equals("Pickup arrived", true) -> 1
                                        else -> 0
                                    }
                                    val stageNames = listOf("Waiting", "Pickup Arrived", "Child Onboard", "En Route", "Arrived")
                                    val cardHeader = LinearLayout(this).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        gravity = Gravity.CENTER_VERTICAL
                                    }
                                    val savedPickupTime = group.getString("scheduleTime").orEmpty()
                                        .ifBlank { student.getString("pickupTime").orEmpty() }
                                    val pickupTimeDisplay = displayIndiaTime(savedPickupTime)
                                        .takeUnless { it == "Not set" }.orEmpty()
                                        .ifBlank { "TIME NOT SET" }
                                    val stopChip = TextView(this).apply {
                                        text = "STOP #${activeStudents.indexOfFirst { it.id == student.id } + 1} • $pickupTimeDisplay"
                                        textSize = 11f
                                        typeface = Typeface.DEFAULT_BOLD
                                        setTextColor(Color.rgb(6, 78, 59))
                                        setPadding(dp(12), dp(8), dp(12), dp(8))
                                        background = GradientDrawable().apply {
                                            setColor(Color.rgb(209, 250, 229))
                                            cornerRadius = dp(10).toFloat()
                                        }
                                    }
                                    cardHeader.addView(stopChip, LinearLayout.LayoutParams(0, -2, 1f))
                                    val timeChip = TextView(this).apply {
                                        text = pickupTimeDisplay
                                        textSize = 12f
                                        typeface = Typeface.DEFAULT_BOLD
                                        setTextColor(Color.rgb(120, 53, 15))
                                        setPadding(dp(12), dp(8), dp(12), dp(8))
                                        background = GradientDrawable().apply {
                                            setColor(Color.rgb(254, 243, 199))
                                            cornerRadius = dp(22).toFloat()
                                        }
                                    }
                                    cardHeader.addView(timeChip)
                                    row.addView(cardHeader)
                                    row.addView(space(6))
                                    val studentTitleRow = LinearLayout(this).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        gravity = Gravity.CENTER_VERTICAL
                                    }
                                    studentTitleRow.addView(label(studentName, 20f, ink, true),
                                        LinearLayout.LayoutParams(0, -2, 1f))
                                    studentTitleRow.addView(dutyOutlineButton("✎ EDIT") {
                                        val editLayout = LinearLayout(this).apply {
                                            orientation = LinearLayout.VERTICAL
                                            setPadding(dp(8), dp(4), dp(8), dp(4))
                                        }
                                        val editName = input("Student name").apply { setText(studentName) }
                                        val editParent = input("Parent / guardian name").apply { setText(student.getString("parentName").orEmpty()) }
                                        val editPhone = input("Parent phone").apply { setText(student.getString("parentPhone").orEmpty()) }
                                        val editPickup = input("Pickup address").apply { setText(student.getString("pickupAddress").orEmpty()) }
                                        val editDrop = input("Drop address").apply { setText(student.getString("dropAddress").orEmpty()) }
                                        listOf(editName, editParent, editPhone, editPickup, editDrop).forEach { editLayout.addView(it); editLayout.addView(space(5)) }
                                        AlertDialog.Builder(this).setTitle("Edit $studentName").setView(editLayout)
                                            .setNegativeButton("Cancel", null)
                                            .setPositiveButton("Save") { _, _ ->
                                                val newName = editName.text.toString().trim()
                                                if (newName.isBlank()) toast("Student name is required.")
                                                else student.reference.update(mapOf(
                                                    "studentName" to newName,
                                                    "parentName" to editParent.text.toString().trim(),
                                                    "parentPhone" to editPhone.text.toString().trim(),
                                                    "pickupAddress" to editPickup.text.toString().trim(),
                                                    "dropAddress" to editDrop.text.toString().trim(),
                                                    "updatedAt" to Timestamp.now()
                                                )).addOnSuccessListener { toast("Student details updated.") }
                                                    .addOnFailureListener { e -> toast("Student update failed: " + e.localizedMessage) }
                                            }.show()
                                    }.apply { textSize = 9f }, LinearLayout.LayoutParams(dp(72), dp(34)))
                                    row.addView(studentTitleRow)
                                    val parentName = student.getString("parentName").orEmpty().trim()
                                    val parentPhone = student.getString("parentPhone").orEmpty().trim()
                                    val parentDisplayName = parentName.takeIf { it.isNotBlank() && !it.equals(studentName, ignoreCase = true) }
                                    row.addView(label(
                                        if (parentDisplayName == null && parentPhone.isBlank()) "⚠ Missing parent details"
                                        else if (parentDisplayName != null && parentPhone.isNotBlank())
                                            "Parent: $parentDisplayName • " + "\u2066" + parentPhone + "\u2069"
                                        else if (parentDisplayName != null) "Parent: $parentDisplayName"
                                        else "Parent: " + "\u2066" + parentPhone + "\u2069",
                                        12f,
                                        if (parentPhone.isBlank()) Color.rgb(180, 83, 9) else ink,
                                        true
                                    ))
                                    row.addView(space(2))
                                    row.addView(label(
                                        "Pickup: " + displayIndiaTime(student.getString("pickupTime").orEmpty()).ifBlank { "Time not set" } +
                                            " • " + readableLocation(student.getString("pickupAddress").orEmpty()).ifBlank { "Location not set" },
                                        13f, ink, true
                                    ))
                                    row.addView(label(
                                        "Drop: " + displayIndiaTime(student.getString("dropTime").orEmpty()).ifBlank { "Time not set" } +
                                            " • " + readableLocation(student.getString("dropAddress").orEmpty()).ifBlank { "Location not set" },
                                        13f, Color.rgb(51, 65, 85), true
                                    ))
                                    // Show data-quality warnings only. Never move, edit, or delete a student automatically.
                                    val pickupAddressRaw = student.getString("pickupAddress").orEmpty().trim()
                                    val dropAddressRaw = student.getString("dropAddress").orEmpty().trim()
                                    val dropTimeRaw = student.getString("dropTime").orEmpty().trim().uppercase(Locale.ROOT)
                                    val groupMismatch = key.startsWith("siet_college") &&
                                        dropAddressRaw.contains("ahi academy", ignoreCase = true)
                                    val suspiciousDropTime = dropTimeRaw.contains("01:00 AM") ||
                                        (key == "siet_college_morning" && dropTimeRaw.contains("03:15 PM"))
                                    val warnings = mutableListOf<String>()
                                    if (groupMismatch) warnings.add("Check school: this SIET student has an AHI Academy drop location.")
                                    if (pickupAddressRaw.isBlank()) warnings.add("Pickup location is missing.")
                                    if (dropAddressRaw.isBlank()) warnings.add("Drop location is missing.")
                                    if (suspiciousDropTime) warnings.add("Check drop time: this saved time may have the wrong AM/PM.")
                                    if (warnings.isNotEmpty()) {
                                        val warningPanel = LinearLayout(this).apply {
                                            orientation = LinearLayout.VERTICAL
                                            setPadding(dp(10), dp(7), dp(10), dp(7))
                                            background = GradientDrawable().apply {
                                                setColor(Color.rgb(255, 247, 237))
                                                cornerRadius = dp(10).toFloat()
                                                setStroke(dp(1), Color.rgb(253, 186, 116))
                                            }
                                        }
                                        warningPanel.addView(label("⚠ PLEASE CHECK • NO RECORDS CHANGED", 10f, Color.rgb(154, 52, 18), true))
                                        warnings.forEach { warning ->
                                            warningPanel.addView(label("• " + warning, 11f, Color.rgb(124, 45, 18)))
                                        }
                                        row.addView(space(5))
                                        row.addView(warningPanel)
                                    }
                                    val progressPanel = card().apply {
                                        setBackgroundColor(Color.rgb(236, 253, 245))
                                        setPadding(dp(10), dp(8), dp(10), dp(8))
                                    }
                                    val progressHeader = LinearLayout(this).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        gravity = Gravity.CENTER_VERTICAL
                                    }
                                    progressHeader.addView(label("Stage: " + stageNames[journeyStage], 13f, Color.rgb(4, 63, 49), true),
                                        LinearLayout.LayoutParams(0, -2, 1f))
                                    progressHeader.addView(label((journeyStage + 1).toString() + " / 5", 13f, Color.rgb(4, 63, 49), true))
                                    progressPanel.addView(progressHeader)
                                    progressPanel.addView(space(7))
                                    val stageBar = android.widget.LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                                    repeat(5) { stageIndex ->
                                        val segment = View(this@MainActivity).apply {
                                            background = GradientDrawable().apply {
                                                setColor(if (stageIndex <= journeyStage) Color.rgb(4, 120, 87) else Color.rgb(167, 243, 208))
                                                cornerRadius = dp(20).toFloat()
                                            }
                                        }
                                        stageBar.addView(segment, LinearLayout.LayoutParams(0, dp(9), 1f).apply {
                                            if (stageIndex > 0) leftMargin = dp(4)
                                        })
                                    }
                                    progressPanel.addView(stageBar, LinearLayout.LayoutParams(-1, dp(9)))
                                    row.addView(progressPanel)
                                    row.addView(space(8))
                                    val pickupUrl = student.getString("pickupMapUrl").orEmpty()
                                    val dropUrl = student.getString("dropMapUrl").orEmpty()
                                    val phoneNumber = student.getString("parentPhone").orEmpty()
                                    // Support both current and legacy student location field names.
                                    // Existing edit forms save pickup/drop fields, while newer cards may use home/school fields.
                                    val homeUrl = student.getString("homeMapUrl").orEmpty()
                                        .ifBlank { student.getString("pickupMapUrl").orEmpty() }
                                    val schoolUrl = student.getString("schoolMapUrl").orEmpty()
                                        .ifBlank { student.getString("dropMapUrl").orEmpty() }
                                    val homeAddress = student.getString("homeAddress").orEmpty()
                                        .ifBlank { student.getString("pickupAddress").orEmpty() }
                                    val schoolAddress = student.getString("schoolAddress").orEmpty()
                                        .ifBlank { student.getString("dropAddress").orEmpty() }
                                    val actions = LinearLayout(this).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        gravity = Gravity.CENTER_VERTICAL
                                    }
                                    val callButton = dutyOutlineButton("☎\nCALL") {
                                        if (phoneNumber.isNotBlank()) dialPhone(phoneNumber) else toast("Parent phone number is not available.")
                                    }
                                    callButton.isEnabled = phoneNumber.filter { it.isDigit() }.length >= 7
                                    callButton.textSize = 10f
                                    callButton.typeface = Typeface.DEFAULT_BOLD
                                    callButton.setTextColor(Color.WHITE)
                                    callButton.background = GradientDrawable().apply {
                                        setColor(if (callButton.isEnabled) Color.rgb(5, 150, 105) else Color.rgb(107, 114, 128))
                                        cornerRadius = dp(16).toFloat()
                                    }
                                    actions.addView(callButton, LinearLayout.LayoutParams(0, dp(54), 1f))
                                    actions.addView(space(4))
                                    val whatsAppButton = dutyOutlineButton("◉\nWhatsApp") {
                                        if (phoneNumber.isNotBlank()) openParentWhatsApp(phoneNumber, studentName, pickupStatus, dropStatus) else toast("Parent phone number is not available.")
                                    }
                                    whatsAppButton.isEnabled = phoneNumber.isNotBlank()
                                    whatsAppButton.textSize = 9f
                                    whatsAppButton.typeface = Typeface.DEFAULT_BOLD
                                    whatsAppButton.setTextColor(Color.WHITE)
                                    whatsAppButton.background = GradientDrawable().apply {
                                        setColor(Color.rgb(22, 163, 74))
                                        cornerRadius = dp(16).toFloat()
                                    }
                                    actions.addView(whatsAppButton, LinearLayout.LayoutParams(0, dp(54), 1f))
                                    actions.addView(space(4))
                                    val homeNavButton = dutyOutlineButton("⌂\nHOME NAV") {
                                        openScheduleLocation(homeUrl.ifBlank { homeAddress }, "home")
                                    }.apply {
                                        setTextColor(Color.WHITE)
                                        background = GradientDrawable().apply {
                                            setColor(Color.rgb(15, 23, 42))
                                            cornerRadius = dp(16).toFloat()
                                        }
                                    }
                                    actions.addView(homeNavButton, LinearLayout.LayoutParams(0, dp(54), 1f))
                                    actions.addView(space(4))
                                    val schoolNavButton = dutyOutlineButton("➤\nSCHOOL NAV") {
                                        openScheduleLocation(schoolUrl.ifBlank { schoolAddress }, "school")
                                    }.apply {
                                        setTextColor(Color.WHITE)
                                        background = GradientDrawable().apply {
                                            setColor(Color.rgb(15, 118, 110))
                                            cornerRadius = dp(16).toFloat()
                                        }
                                    }
                                    schoolNavButton.textSize = 9f
                                    schoolNavButton.typeface = Typeface.DEFAULT_BOLD
                                    actions.addView(schoolNavButton, LinearLayout.LayoutParams(0, dp(54), 1f))
                                    row.addView(actions)
                                    val reminderRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                                    val reminderTime = student.getString("reminderTime").orEmpty()
                                    val reminderLabel = label(if (reminderTime.isBlank()) "TIME: Not set" else "TIME: $reminderTime", 10f, Color.rgb(35, 48, 40), true)
                                    if (student.getBoolean("reminderEnabled") == true && reminderTime.isNotBlank()) {
                                        val normalizedReminderTime = runCatching { ZCabPhaseA.normalizePickupTime(reminderTime) }
                                            .getOrElse { error ->
                                                toast("Invalid reminder time for $studentName: ${error.localizedMessage}")
                                                ""
                                            }
                                        if (normalizedReminderTime.isNotBlank()) {
                                            StudentReminderScheduler.schedule(this, key, student.id, studentName, normalizedReminderTime)
                                        }
                                    }
                                    reminderRow.addView(reminderLabel, LinearLayout.LayoutParams(0, dp(36), 1f))
                                    val reminderButton = dutyOutlineButton("REMINDER") {
                                        val current = java.util.Calendar.getInstance()
                                        android.app.TimePickerDialog(this, { _, hour, minute ->
                                            val chosen = String.format(Locale.ENGLISH, "%02d:%02d", hour, minute)
                                            student.reference.update(mapOf(
                                                "reminderEnabled" to true,
                                                "reminderTime" to chosen,
                                                "reminderUpdatedAt" to Timestamp.now(),
                                                "updatedAt" to Timestamp.now()
                                            )).addOnSuccessListener {
                                                reminderLabel.text = "TIME: $chosen"
                                                StudentReminderScheduler.schedule(this@MainActivity, key, student.id, studentName, chosen)
                                                toast("Reminder scheduled for $studentName at $chosen")
                                            }.addOnFailureListener { e -> toast("Reminder save failed: " + e.localizedMessage) }
                                        }, current.get(java.util.Calendar.HOUR_OF_DAY), current.get(java.util.Calendar.MINUTE), false).show()
                                    }
                                    applyBellIcon(reminderButton)
                                    reminderRow.addView(reminderButton, LinearLayout.LayoutParams(dp(132), dp(36)))
                                    row.addView(reminderRow)
                                    row.addView(space(5))
                                    row.addView(label("ATTENDANCE • TODAY", 9f, Color.rgb(22, 132, 76), true))
                                    val attendance = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                                    val currentAttendance = student.getString("attendanceStatus") ?: "Present"
                                    val presentSwitch = redSwitch().apply {
                                        text = "PRESENT"
                                        textSize = 10f
                                        isChecked = currentAttendance.equals("Present", true)
                                        setTextColor(if (isChecked) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                                    }
                                    lateinit var attendanceChangeListener: android.widget.CompoundButton.OnCheckedChangeListener
                                    attendanceChangeListener = android.widget.CompoundButton.OnCheckedChangeListener { _, isPresent ->
                                        presentSwitch.isEnabled = false
                                        val status = if (isPresent) "Present" else "Absent"
                                        student.reference.update(mapOf(
                                            "attendanceStatus" to status,
                                            "attendanceUpdatedAt" to Timestamp.now(),
                                            "attendanceUpdatedBy" to uid,
                                            "updatedAt" to Timestamp.now()
                                        )).addOnSuccessListener {
                                            logDutyHistory(key, "ATTENDANCE_" + status.uppercase(Locale.ROOT), student.reference, status)
                                            presentSwitch.isEnabled = true
                                            presentSwitch.setTextColor(if (isPresent) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                                            toast("$studentName marked $status")
                                        }.addOnFailureListener { e ->
                                            presentSwitch.setOnCheckedChangeListener(null)
                                            presentSwitch.isChecked = !isPresent
                                            presentSwitch.setTextColor(if (!isPresent) Color.rgb(22, 132, 76) else Color.rgb(190, 35, 45))
                                            presentSwitch.isEnabled = true
                                            presentSwitch.setOnCheckedChangeListener(attendanceChangeListener)
                                            toast("Attendance update failed: " + e.localizedMessage)
                                        }
                                    }
                                    presentSwitch.setOnCheckedChangeListener(attendanceChangeListener)
                                    attendance.addView(presentSwitch, LinearLayout.LayoutParams(0, dp(28), 1f))
                                    attendance.addView(dutyOutlineButton("LEAVE") {
                                        student.reference.update(mapOf(
                                            "attendanceStatus" to "Leave",
                                            "attendanceUpdatedAt" to Timestamp.now(),
                                            "attendanceUpdatedBy" to uid,
                                            "updatedAt" to Timestamp.now()
                                        )).addOnSuccessListener {
                                            logDutyHistory(key, "ATTENDANCE_LEAVE", student.reference, "Leave")
                                            toast("$studentName marked Leave"); showDriverDutySchedules()
                                        }
                                            .addOnFailureListener { e -> toast("Attendance update failed: " + e.localizedMessage) }
                                    }.apply { textSize = 9f }, LinearLayout.LayoutParams(0, dp(28), 1f))
                                    row.addView(attendance)
                                    row.addView(space(4))
                                    val slidePanel = android.widget.FrameLayout(this).apply {
                                        background = GradientDrawable().apply {
                                            setColor(Color.rgb(4, 120, 87))
                                            cornerRadius = dp(24).toFloat()
                                        }
                                    }
                                    val slideSeek = android.widget.SeekBar(this).apply {
                                        this.max = 100
                                        this.progress = 0
                                        isEnabled = journeyStage < 4
                                        progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(167, 243, 208))
                                        progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(20, 145, 110))
                                        thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                                        setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                                            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progressValue: Int, fromUser: Boolean) {}
                                            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
                                            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {
                                                if ((seekBar?.progress ?: 0) >= 90 && journeyStage < 4) {
                                                    seekBar?.isEnabled = false
                                                    val nextStage = journeyStage + 1
                                                    val updates = when (nextStage) {
                                                        1 -> mapOf("pickupStatus" to "Pickup arrived", "pickupUpdatedAt" to Timestamp.now(), "updatedAt" to Timestamp.now())
                                                        2 -> mapOf("pickupStatus" to "Child onboard", "pickupUpdatedAt" to Timestamp.now(), "updatedAt" to Timestamp.now())
                                                        3 -> mapOf("pickupStatus" to "En Route", "pickupUpdatedAt" to Timestamp.now(), "updatedAt" to Timestamp.now())
                                                        else -> mapOf("dropStatus" to "Arrived", "dropUpdatedAt" to Timestamp.now(), "updatedAt" to Timestamp.now())
                                                    }
                                                    student.reference.update(updates).addOnSuccessListener {
                                                        val status = stageNames[nextStage]
                                                        logDutyHistory(key, "JOURNEY_STAGE", student.reference, status, if (nextStage == 4) "drop" else "pickup")
                                                        toast("$studentName • $status")
                                                        showDriverDutySchedules()
                                                    }.addOnFailureListener { e ->
                                                        toast("Journey update failed: " + e.localizedMessage)
                                                        seekBar?.isEnabled = true
                                                        seekBar?.progress = 0
                                                    }
                                                } else {
                                                    seekBar?.progress = 0
                                                }
                                            }
                                        })
                                    }
                                    slidePanel.addView(slideSeek, android.widget.FrameLayout.LayoutParams(-1, dp(68)))
                                    val slideLabel = TextView(this).apply {
                                        text = if (journeyStage >= 4) "Arrived ✓" else "Slide → Arrived"
                                        textSize = 17f
                                        typeface = Typeface.DEFAULT_BOLD
                                        gravity = Gravity.CENTER
                                        setTextColor(Color.WHITE)
                                        isClickable = false
                                    }
                                    slidePanel.addView(slideLabel, android.widget.FrameLayout.LayoutParams(-1, dp(68)))
                                    if (journeyStage >= 4) slideSeek.isEnabled = false
                                    row.addView(slidePanel, LinearLayout.LayoutParams(-1, dp(68)))
                                    if (!groupEnabled || completed) {
                                        row.alpha = 0.62f
                                        setViewTreeEnabled(row, false)
                                        row.addView(label(if (completed) "Duty completed • student actions are read-only" else "Duty OFF • student actions are disabled until enabled", 10f, Color.rgb(180, 83, 9), true))
                                    }
                                    roster.addView(row, LinearLayout.LayoutParams(-1, -2))
                                    roster.addView(space(3))
                                }
                                // Student stop order: hold a student card and drop it at the desired position.
                                roster.setOnDragListener { _, event ->
                                    when (event.action) {
                                        android.view.DragEvent.ACTION_DRAG_STARTED -> event.clipDescription?.label?.toString() == "zcab-student-id"
                                        android.view.DragEvent.ACTION_DRAG_LOCATION -> true
                                        android.view.DragEvent.ACTION_DROP -> {
                                            if (!groupEnabled || completed) return@setOnDragListener false
                                            val dragged = event.localState as? View ?: return@setOnDragListener false
                                            val studentRows = (0 until roster.childCount).map { roster.getChildAt(it) }.filter { it.tag is String }
                                            val from = studentRows.indexOf(dragged)
                                            val toRow = studentRows.firstOrNull { event.y < it.top + it.height / 2f }
                                            val target = if (toRow == null) studentRows.lastIndex else studentRows.indexOf(toRow)
                                            if (from >= 0 && target >= 0 && from != target) {
                                                val moving = studentRows[from]
                                                roster.removeView(moving)
                                                val refreshedRows = (0 until roster.childCount).map { roster.getChildAt(it) }.filter { it.tag is String }
                                                val insertAt = if (target >= refreshedRows.size) roster.childCount else roster.indexOfChild(refreshedRows[target])
                                                roster.addView(moving, insertAt)
                                                val batch = db.batch()
                                                val reordered = (0 until roster.childCount).map { roster.getChildAt(it) }.filter { it.tag is String }
                                                reordered.forEachIndexed { order, view ->
                                                    val studentId = view.tag as String
                                                    batch.update(group.reference.collection("students").document(studentId),
                                                        mapOf("sortOrder" to order, "updatedAt" to Timestamp.now()))
                                                }
                                                batch.commit().addOnFailureListener { e -> toast("Student stop order could not be saved: " + e.localizedMessage) }
                                            }
                                            true
                                        }
                                        android.view.DragEvent.ACTION_DRAG_ENDED -> true
                                        else -> true
                                    }
                                }

                                finishDutySlot.removeAllViews()
                                if (!completed) {
                                    finishDutySlot.addView(dutyOutlineButton(
                                        if (allDropped) "FINISH DUTY" else "FINISH DUTY • DROP ALL"
                                    ) {
                                        if (!allDropped) {
                                            toast("Complete each student's drop-off first.")
                                        } else {
                                            AlertDialog.Builder(this)
                                                .setTitle("Finish this duty?")
                                                .setMessage("All active students are marked dropped off. Confirm completion of this group duty.")
                                                .setNegativeButton("CANCEL", null)
                                                .setPositiveButton("FINISH DUTY") { _, _ ->
                                                    progressCollection.document(key).set(mapOf(
                                                        "completed" to true,
                                                        "completedAt" to Timestamp.now(),
                                                        "sortOrder" to index,
                                                        "updatedAt" to Timestamp.now()
                                                    ), com.google.firebase.firestore.SetOptions.merge())
                                                        .addOnSuccessListener {
                                                            logDutyHistory(key, "DUTY_COMPLETED", status = "All students dropped off; duty completed")
                                                            toast("Duty completed: " + (group.getString("dutyTitle") ?: key)); showDriverDutySchedules()
                                                        }
                                                        .addOnFailureListener { e -> toast("Could not complete duty: " + e.localizedMessage) }
                                                }.show()
                                        }
                                    }.apply { isEnabled = allDropped }, LinearLayout.LayoutParams(-1, dp(38)))
                                } else if (currentRole == "admin") {
                                    finishDutySlot.addView(dutyOutlineButton("REOPEN DUTY") {
                                        AlertDialog.Builder(this)
                                            .setTitle("Reopen completed duty?")
                                            .setMessage("This restores student controls while preserving the existing roster and parent links.")
                                            .setNegativeButton("CANCEL", null)
                                            .setPositiveButton("REOPEN") { _, _ ->
                                                db.collection("driverDutyProgress")
                                                    .document(group.getString("driverUid")?.takeIf { it.isNotBlank() } ?: uid)
                                                    .collection("groups").document(key).set(mapOf(
                                                    "completed" to false,
                                                    "completedAt" to com.google.firebase.firestore.FieldValue.delete(),
                                                    "sortOrder" to index,
                                                    "updatedAt" to Timestamp.now()
                                                ), com.google.firebase.firestore.SetOptions.merge())
                                                    .addOnSuccessListener {
                                                        logDutyHistory(key, "DUTY_REOPENED", status = "Admin reopened completed duty")
                                                        toast("Duty reopened.")
                                                        renderHome()
                                                    }
                                                    .addOnFailureListener { e -> toast("Could not reopen duty: " + e.localizedMessage) }
                                            }.show()
                                    }, LinearLayout.LayoutParams(-1, dp(38)))
                                }
                        })
                    }

                    list.setOnDragListener { _, event ->
                        when (event.action) {
                            android.view.DragEvent.ACTION_DRAG_STARTED -> true
                            android.view.DragEvent.ACTION_DRAG_LOCATION -> true
                            android.view.DragEvent.ACTION_DROP -> {
                                val dragged = event.localState as? View ?: return@setOnDragListener false
                                val from = list.indexOfChild(dragged)
                                if (from < 0) return@setOnDragListener false
                                var to = list.childCount - 1
                                for (i in 0 until list.childCount) {
                                    val child = list.getChildAt(i)
                                    if (event.y < child.top + child.height / 2f) { to = i; break }
                                }
                                if (to != from) {
                                    list.removeViewAt(from)
                                    list.addView(dragged, to, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
                                    val batch = db.batch()
                                    for (i in 0 until list.childCount) {
                                        val dutyKey = list.getChildAt(i).tag as? String ?: continue
                                        batch.set(progressCollection.document(dutyKey), mapOf(
                                            "completed" to (progress[dutyKey]?.getBoolean("completed") == true),
                                            "sortOrder" to i,
                                            "updatedAt" to Timestamp.now()
                                        ), com.google.firebase.firestore.SetOptions.merge())
                                    }
                                    batch.commit().addOnFailureListener { e -> toast("Duty order could not be saved: " + e.localizedMessage) }
                                }
                                true
                            }
                            android.view.DragEvent.ACTION_DRAG_ENDED -> true
                            else -> true
                        }
                    }
                }.addOnFailureListener { error ->
                    list.removeAllViews()
                    list.addView(empty("Unable to load duty order: " + error.localizedMessage))
                }
            })
    }

    private fun setViewTreeEnabled(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        if (view is android.view.ViewGroup) {
            for (index in 0 until view.childCount) setViewTreeEnabled(view.getChildAt(index), enabled)
        }
    }

    private fun dutyOutlineButton(textValue: String, onAction: () -> Unit): Button {
        return Button(this).apply {
            text = textValue
            textSize = 11f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(gold)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(panel)
                setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(5, 150, 105))
                cornerRadius = dp(14).toFloat()
            }
            setPadding(dp(10), dp(6), dp(10), dp(6))
            minHeight = dp(46)
            minimumHeight = dp(46)
            isHapticFeedbackEnabled = true
            stateListAnimator = null
            setOnClickListener {
                performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                onAction()
            }
        }
    }

    private fun openScheduleLocation(url: String, leg: String) {
        val destination = url.trim()
        if (destination.isBlank()) {
            toast("Admin has not added a location for this schedule.")
            return
        }
        try {
            // Saved values may be a Google Maps URL, geo URI, or a plain address.
            val uri = when {
                destination.startsWith("https://", true) || destination.startsWith("http://", true) ->
                    android.net.Uri.parse(destination)
                destination.startsWith("geo:", true) ->
                    android.net.Uri.parse(destination)
                else ->
                    android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=" +
                        java.net.URLEncoder.encode(destination, "UTF-8"))
            }
            val intent = Intent(Intent.ACTION_VIEW, uri)
            intent.setPackage("com.google.android.apps.maps")
            if (intent.resolveActivity(packageManager) == null) {
                intent.setPackage(null)
            }
            startActivity(intent)
        } catch (e: Exception) {
            toast("Unable to open $leg navigation: ${e.localizedMessage}")
        }
    }

    private fun stopDriverGpsByUid(driverUid: String) {
        db.collection("trips").whereEqualTo("driverUid", driverUid).get()
            .addOnSuccessListener { snapshot ->
                snapshot.documents.filter { it.getLong("step") in listOf(1L, 2L) }.forEach { trip ->
                    stopGpsService(trip.id)
                    trip.reference.update(mapOf(
                        "isTrackingLive" to false,
                        "locationUpdatedAt" to Timestamp.now()
                    ))
                }
            }
    }

    private fun addRole(title: String, subtitle: String) {
        val box = card()
        box.addView(label(title, 18f, gold, true)); box.addView(label(subtitle, 13f, Color.rgb(69, 107, 87)))
        box.setOnClickListener {
            when (title) {
                "Admin" -> renderAdmin()
                "Parent" -> renderParent()
                "Driver" -> renderDriver()
            }
        }
        body.addView(box); body.addView(space(10))
    }

    private data class AccountOption(val uid: String, val name: String, val email: String, val role: String) {
        fun display(): String = name.ifBlank { email.substringBefore("@").ifBlank { uid.take(8) } }
    }

    private fun renderAdmin() {
        currentWorkspace = "Admin"
        usersListener?.remove()
        approvalsListener?.remove()
        dutyHistoryListener?.remove()
        dutyHistoryListener = null
        renderShell("Admin workspace", "Approve accounts, review bookings and manage live vehicle journeys.", true)

        body.addView(label("ADMIN HELP & SUPPORT", 13f, gold, true))
        body.addView(button("CALL ADMIN • 9940071351").apply {
            setOnClickListener { dialPhone("9940071351") }
        }, LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(space(6))
        body.addView(button("MESSAGE Z-CAB ON WHATSAPP").apply {
            setOnClickListener { openAdminWhatsApp() }
        }, LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(space(10))
        body.addView(button("PARENT • STUDENT • DRIVER APPROVALS / ENABLE / DISABLE").apply {
            setOnClickListener { renderUserApprovals() }
        }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(12))
        body.addView(label("DRIVER APPROVAL", 13f, gold, true))
        body.addView(label("Review new Driver applications. Only approved Drivers can be assigned to trips and duty schedules.", 12f, Color.rgb(69, 107, 87)))
        val driverApplications = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(driverApplications)
        approvalsListener = db.collection("users")
            .whereEqualTo("role", "pending")
            .addSnapshotListener { snapshot, error ->
                driverApplications.removeAllViews()
                if (error != null) {
                    driverApplications.addView(empty("Unable to load Driver applications: ${error.localizedMessage}"))
                    return@addSnapshotListener
                }
                val applicants = snapshot?.documents.orEmpty()
                    .filter { it.getString("requestedRole") == "driver" }
                    .sortedBy { it.getString("displayName") ?: it.getString("email") ?: it.id }
                if (applicants.isEmpty()) {
                    driverApplications.addView(empty("No pending Driver applications. New Driver registrations will appear here."))
                } else {
                    applicants.forEach { applicant ->
                        val application = card()
                        application.addView(label(applicant.getString("displayName") ?: "New Driver", 16f, Color.rgb(6, 59, 37), true))
                        application.addView(label(applicant.getString("email") ?: "", 12f, Color.rgb(69, 107, 87)))
                        application.addView(space(5))
                        application.addView(label("APPLICATION: DRIVER • PENDING", 12f, gold, true))
                        application.addView(space(6))
                        application.addView(button("APPROVE DRIVER").apply {
                            setOnClickListener {
                                isEnabled = false
                                updateAccountRole(applicant.id, "driver")
                            }
                        }, LinearLayout.LayoutParams(-1, dp(44)))
                        driverApplications.addView(application)
                        driverApplications.addView(space(8))
                    }
                }
            }

        body.addView(space(12))
        body.addView(label("BOOKING APPROVALS", 13f, gold, true))
        body.addView(label("Review School, College and Office transport requests.", 12f, Color.rgb(69, 107, 87)))
        body.addView(button("OPEN BOOKING APPROVALS").apply {
            setOnClickListener { renderBookingApprovals() }
        }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(8))
        body.addView(button("DUTY HISTORY • STUDENT PICKUP / DROP • BACKUP").apply {
            setOnClickListener { renderDutyHistory() }
        }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(10))
        body.addView(button("STUDENT GROUPS • SCHOOL-WISE DIRECTORY").apply { setOnClickListener { renderStudentGroupsDirectory() } }, LinearLayout.LayoutParams(-1, dp(48)))

        body.addView(space(18))
        body.addView(label("NEW CLOUD TRIP", 13f, gold, true))
        val child = input("Child / passenger name")
        val route = input("Route or school / college")
        val pickup = input("Pickup time (e.g. 7:00 AM)")
        val driverChoice = button("SELECT APPROVED DRIVER")
        val parentChoice = button("SELECT APPROVED PARENT")
        var selectedDriver: AccountOption? = null
        var selectedParent: AccountOption? = null
        val availableDrivers = mutableListOf<AccountOption>()
        val availableParents = mutableListOf<AccountOption>()

        driverChoice.setOnClickListener {
            if (availableDrivers.isEmpty()) toast("No approved Driver accounts. Approve one above first.")
            else AlertDialog.Builder(this).setTitle("Select Driver")
                .setItems(availableDrivers.map { "${it.display()} • ${it.email}" }.toTypedArray()) { _, which ->
                    selectedDriver = availableDrivers[which]
                    driverChoice.text = "DRIVER: ${selectedDriver!!.display()}"
                }.show()
        }
        parentChoice.setOnClickListener {
            if (availableParents.isEmpty()) toast("No approved Parent accounts. Approve one above first.")
            else AlertDialog.Builder(this).setTitle("Select Parent")
                .setItems(availableParents.map { "${it.display()} • ${it.email}" }.toTypedArray()) { _, which ->
                    selectedParent = availableParents[which]
                    parentChoice.text = "PARENT: ${selectedParent!!.display()}"
                }.show()
        }

        val tripUsersListener = db.collection("users").addSnapshotListener { snapshot, error ->
            if (error != null) {
                toast("Account list error: ${error.localizedMessage}")
                return@addSnapshotListener
            }
            val all = snapshot?.documents.orEmpty().map { doc ->
                AccountOption(
                    uid = doc.getString("uid") ?: doc.id,
                    name = doc.getString("displayName") ?: "",
                    email = doc.getString("email") ?: "",
                    role = doc.getString("role") ?: "pending"
                )
            }
            availableDrivers.clear()
            availableDrivers.addAll(all.filter { it.role == "driver" })
            availableParents.clear()
            availableParents.addAll(all.filter { it.role == "parent" })
        }
        usersListener?.remove()
        usersListener = tripUsersListener

        listOf(child, driverChoice, parentChoice, route, pickup).forEach {
            body.addView(it)
            body.addView(space(8))
        }
        body.addView(label("Choose an approved driver by name. The app saves the choice automatically.", 11f, Color.rgb(69, 107, 87)))
        body.addView(space(8))
        val save = button("SAVE CLOUD TRIP")
        save.setOnClickListener {
            val c = child.text.toString().trim()
            val driver = selectedDriver
            val parent = selectedParent
            val rt = route.text.toString().trim()
            val pt = pickup.text.toString().trim().ifBlank { "Not set" }
            if (c.isBlank() || rt.isBlank() || driver == null || parent == null) {
                toast("Enter passenger and route, then select both accounts.")
            } else {
                save.isEnabled = false
                val trip = hashMapOf<String, Any>(
                    "child" to c, "driverName" to driver.display(),
                    "driverUid" to driver.uid, "parentUid" to parent.uid,
                    "route" to rt, "pickup" to pt, "step" to 0,
                    "status" to "Assigned", "update" to "Trip assigned • ${now()}",
                    "createdAt" to Timestamp.now(), "updatedAt" to Timestamp.now(),
                    "createdBy" to auth.currentUser!!.uid
                )
                db.collection("trips").add(trip)
                    .addOnSuccessListener { toast("Cloud trip assigned"); renderAdmin() }
                    .addOnFailureListener { error ->
                        save.isEnabled = true
                        toast("Save failed: ${error.localizedMessage}")
                    }
            }
        }
        body.addView(save, LinearLayout.LayoutParams(-1, dp(50)))
        body.addView(space(22))
        body.addView(label("CLOUD TRIP ASSIGNMENTS", 13f, gold, true))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        listenTrips(list, "admin")
    }

    private fun renderStudentGroupsDirectory() {
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Student Groups"
        renderShell("Student Groups", "Create and manage school-wise student groups", true)
        val green = Color.rgb(20, 145, 62)
        val search = input("Search student, school or group…")
        body.addView(search)
        body.addView(space(8))
        val create = button("+  Create Group")
        body.addView(create, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(10))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        data class Group(val key: String, val title: String, val school: String, val highlight: String = "")
        val groups = mutableListOf(
            Group("anjuman_school_morning", "Anjuman School Group", "Anjuman School"),
            Group("anjuman_school_afternoon", "Anjuman School Group", "Anjuman School"),
            Group("ahi_academy_morning", "AHI Academy Group", "AHI Academy"),
            Group("ahi_academy_afternoon", "AHI Academy Group", "AHI Academy"),
            Group("siet_college_morning", "SIET College Group", "SIET College"),
            Group("siet_college_afternoon", "SIET College Group", "SIET College"),
            Group("al_hira_school", "Al Hira School Group", "Al Hira School"),
            Group("decal_school", "Decal School Group", "Decal School")
        )
        var filter = ""
        val rows = mutableListOf<Pair<String, View>>()
        fun applyFilter() {
            list.removeAllViews()
            val matches = rows.filter { it.first.contains(filter, true) }
            if (matches.isEmpty()) list.addView(empty("No matching groups or students."))
            matches.forEach { list.addView(it.second); list.addView(space(7)) }
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { filter = s?.toString().orEmpty(); applyFilter() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        create.setOnClickListener {
            val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), 0) }
            val groupName = input("Group name")
            val schoolName = input("School / college name")
            val groupHighlight = input("Important highlight / notice (optional)")
            form.addView(groupName); form.addView(space(8)); form.addView(schoolName)
            form.addView(space(8)); form.addView(groupHighlight)
            AlertDialog.Builder(this).setTitle("Create student group").setView(form)
                .setPositiveButton("CREATE") { _, _ ->
                    val title = groupName.text.toString().trim()
                    val school = schoolName.text.toString().trim()
                    val highlight = groupHighlight.text.toString().trim()
                    if (title.isBlank() || school.isBlank()) { toast("Enter group and school names."); return@setPositiveButton }
                    if (highlight.length > 280) { toast("Keep the highlight under 280 characters."); return@setPositiveButton }
                    val key = (school + "_" + title).lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_') + "_" + System.currentTimeMillis().toString().takeLast(6)
                    val uid = auth.currentUser?.uid ?: ""
                    db.collection("dutyGroupControls").document(key).set(mapOf(
                        "dutyKey" to key, "dutyTitle" to title, "schoolName" to school,
                        "highlight" to highlight, "enabled" to true,
                        "createdBy" to uid, "createdAt" to Timestamp.now(),
                        "updatedBy" to uid, "updatedAt" to Timestamp.now()
                    )).addOnSuccessListener { toast("Group created"); renderStudentGroupsDirectory() }
                        .addOnFailureListener { error -> toast("Group creation failed: " + error.localizedMessage) }
                }.setNegativeButton("CANCEL", null).show()
        }
        db.collection("dutyGroupControls").get().addOnSuccessListener { saved ->
            saved.documents.forEach { doc ->
                val existingIndex = groups.indexOfFirst { it.key == doc.id }
                if (existingIndex >= 0) {
                    val current = groups[existingIndex]
                    groups[existingIndex] = current.copy(
                        title = doc.getString("dutyTitle") ?: current.title,
                        school = doc.getString("schoolName") ?: current.school,
                        highlight = doc.getString("highlight").orEmpty()
                    )
                } else {
                    val school = doc.getString("schoolName") ?: doc.id.replace("_", " ")
                    groups.add(Group(doc.id, doc.getString("dutyTitle") ?: (school + " Group"), school, doc.getString("highlight").orEmpty()))
                }
            }
            rows.clear()
            fun load(index: Int) {
                if (index >= groups.size) { applyFilter(); return }
                val group = groups[index]
                db.collection("dutyGroupControls").document(group.key).collection("students").get()
                    .addOnSuccessListener { snapshot ->
                        val students = snapshot.documents.filter { it.getBoolean("active") != false }
                        val section = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            background = android.graphics.drawable.GradientDrawable().apply {
                                setColor(Color.WHITE); setStroke(dp(1), Color.rgb(220, 235, 222)); cornerRadius = dp(14).toFloat()
                            }
                            clipToOutline = true
                        }
                        val heading = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                            setPadding(dp(12), dp(11), dp(12), dp(11)); setBackgroundColor(Color.rgb(224, 245, 226))
                        }
                        heading.addView(label(group.title + " (" + students.size + ")", 14f, Color.BLACK, true), LinearLayout.LayoutParams(0, -2, 1f))
                        heading.addView(label("⌄", 22f, green, true))
                        section.addView(heading)
                        if (group.highlight.isNotBlank()) {
                            section.addView(label("★ IMPORTANT: " + group.highlight, 12f, Color.rgb(126, 73, 0), true).apply {
                                setPadding(dp(12), dp(10), dp(12), dp(10))
                                setBackgroundColor(Color.rgb(255, 246, 214))
                            })
                        }
                        section.addView(dutyOutlineButton(if (group.highlight.isBlank()) "ADD GROUP HIGHLIGHT" else "EDIT GROUP HIGHLIGHT") {
                            val highlightInput = input("Important highlight / notice")
                            highlightInput.setText(group.highlight)
                            AlertDialog.Builder(this).setTitle("Group highlight").setView(highlightInput)
                                .setPositiveButton("SAVE") { _, _ ->
                                    val highlight = highlightInput.text.toString().trim()
                                    if (highlight.length > 280) {
                                        toast("Keep the highlight under 280 characters.")
                                        return@setPositiveButton
                                    }
                                    val uid = auth.currentUser?.uid ?: ""
                                    val groupRef = db.collection("dutyGroupControls").document(group.key)
                                    groupRef.get().addOnSuccessListener { existingGroup ->
                                        val values = hashMapOf<String, Any>(
                                            "highlight" to highlight,
                                            "updatedBy" to uid,
                                            "updatedAt" to Timestamp.now()
                                        )
                                        if (!existingGroup.exists()) {
                                            values["dutyKey"] = group.key
                                            values["dutyTitle"] = group.title
                                            values["schoolName"] = group.school
                                            values["enabled"] = true
                                        }
                                        groupRef.set(values, com.google.firebase.firestore.SetOptions.merge())
                                            .addOnSuccessListener {
                                                toast("Group highlight saved")
                                                renderStudentGroupsDirectory()
                                            }.addOnFailureListener { error ->
                                                toast("Highlight could not be saved: " + error.localizedMessage)
                                            }
                                    }.addOnFailureListener { error ->
                                        toast("Group could not be checked: " + error.localizedMessage)
                                    }
                                }.setNegativeButton("CANCEL", null).show()
                        }, LinearLayout.LayoutParams(-1, dp(40)))
                        section.addView(dutyOutlineButton("MANAGE GROUP • ADD STUDENTS") {
                            renderDutyGroup(group.key, group.title)
                        }, LinearLayout.LayoutParams(-1, dp(42)))
                        if (students.isEmpty()) {
                            section.addView(empty("No students added to this group yet."))
                        }
                        students.forEach { student ->
                            val name = student.getString("studentName") ?: "Student"
                            val row = LinearLayout(this).apply {
                                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                                setPadding(dp(10), dp(9), dp(10), dp(9)); setBackgroundColor(Color.WHITE)
                            }
                            val avatar = TextView(this).apply {
                                text = name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase().ifBlank { "S" }
                                gravity = Gravity.CENTER; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
                                background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Color.rgb(145, 205, 35)) }
                            }
                            row.addView(avatar, LinearLayout.LayoutParams(dp(48), dp(48)))
                            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(4), 0) }
                            details.addView(label(name, 13f, Color.BLACK, true))
                            details.addView(label(student.getString("schoolName") ?: group.school, 10f, Color.DKGRAY))
                            val grade = student.getString("className") ?: student.getString("grade") ?: student.getString("year").orEmpty()
                            if (grade.isNotBlank()) details.addView(label(grade, 10f, green, true))
                            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                            val phone = student.getString("parentPhone").orEmpty()
                            row.addView(dutyOutlineButton("☎") { if (phone.isNotBlank()) dialPhone(phone) else toast("Parent phone not available.") }, LinearLayout.LayoutParams(dp(42), dp(40)))
                            section.addView(row)
                        }
                        val searchable = group.school + " " + group.title + " " + group.highlight + " " +
                            students.joinToString(" ") { it.getString("studentName").orEmpty() }
                        rows.add(searchable to section)
                        load(index + 1)
                    }.addOnFailureListener { load(index + 1) }
            }
            load(0)
        }.addOnFailureListener { error -> list.addView(empty("Unable to load groups: " + error.localizedMessage)) }
        body.addView(space(12))
        body.addView(button("BACK TO ADMIN DASHBOARD").apply { setOnClickListener { renderAdmin() } }, LinearLayout.LayoutParams(-1, dp(46)))
    }

    private fun showEditTripDialog(
        tripId: String,
        currentChild: String,
        currentRoute: String,
        currentPickup: String
    ) {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val child = input("Child / passenger name").apply { setText(currentChild) }
        val route = input("Route or school / college").apply { setText(currentRoute) }
        val pickup = input("Pickup time").apply { setText(currentPickup) }
        listOf(child, route, pickup).forEach {
            form.addView(it)
            form.addView(space(10))
        }

        AlertDialog.Builder(this)
            .setTitle("Edit trip details")
            .setView(form)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("SAVE") { _, _ ->
                val childValue = child.text.toString().trim()
                val routeValue = route.text.toString().trim()
                val pickupValue = pickup.text.toString().trim()
                if (childValue.isBlank() || routeValue.isBlank() || pickupValue.isBlank()) {
                    toast("Child, route and pickup time are required")
                } else {
                    db.collection("trips").document(tripId).update(
                        mapOf(
                            "child" to childValue,
                            "route" to routeValue,
                            "pickup" to pickupValue,
                            "updatedAt" to Timestamp.now()
                        )
                    ).addOnSuccessListener { toast("Trip details updated") }
                        .addOnFailureListener { error ->
                            toast("Edit failed: ${error.localizedMessage}")
                        }
                }
            }
            .show()
    }

    // Parent-owned booking requests are stored in Firestore and reviewed by Admin.
    private fun showBooking() {
        if (currentRole !in listOf("parent", "student")) {
            toast("Only approved Parent or College Student accounts can request a booking.")
            return
        }
        currentWorkspace = "Booking"
        renderShell("Transport booking", "Request School, College or Office pickup and drop service.", true)

        val types = arrayOf("School", "College", "Office")
        var selectedType = "School"
        val typeChoice = button("BOOKING TYPE: SCHOOL")
        typeChoice.setOnClickListener {
            AlertDialog.Builder(this).setTitle("Select booking type")
                .setItems(types) { _, which ->
                    selectedType = types[which]
                    typeChoice.text = "BOOKING TYPE: ${selectedType.uppercase(Locale.getDefault())}"
                }.show()
        }
        val month = input("Month and year (e.g. December 2026)")
        val passenger = input("Student / passenger name")
        val institution = input("School / college / office name")
        val contact = input("Parent / contact phone number").apply { inputType = 3 }
        val pickupAddress = input("Pickup address / Google Maps link")
        val dropAddress = input("Drop address / Google Maps link")
        val pickupTime = input("Pickup time (e.g. 7:00 AM)")
        val dropTime = input("Drop time (e.g. 8:00 AM)")
        val notes = input("Additional details (optional)")
        listOf(typeChoice, month, passenger, institution, contact, pickupAddress, dropAddress, pickupTime, dropTime, notes).forEach {
            body.addView(it)
            body.addView(space(8))
        }
        val submit = button("SUBMIT BOOKING REQUEST")
        submit.setOnClickListener {
            val uid = auth.currentUser?.uid
            val p = passenger.text.toString().trim()
            val org = institution.text.toString().trim()
            val phone = contact.text.toString().trim()
            val monthValue = month.text.toString().trim()
            val from = pickupAddress.text.toString().trim()
            val to = dropAddress.text.toString().trim()
            val pickup = pickupTime.text.toString().trim()
            val drop = dropTime.text.toString().trim()
            if (uid == null || monthValue.isBlank() || p.isBlank() || org.isBlank() ||
                phone.isBlank() || from.isBlank() || to.isBlank() || pickup.isBlank() || drop.isBlank()) {
                toast("Complete all required booking details.")
                return@setOnClickListener
            }
            submit.isEnabled = false
            val now = Timestamp.now()
            val request = hashMapOf<String, Any>(
                "bookingType" to selectedType,
                "monthLabel" to monthValue,
                "passengerName" to p,
                "institutionName" to org,
                "contactNumber" to phone,
                "pickupAddress" to from,
                "dropAddress" to to,
                "pickupTime" to pickup,
                "dropTime" to drop,
                "notes" to notes.text.toString().trim(),
                "parentUid" to uid,
                "parentName" to currentName,
                "requesterRole" to currentRole,
                "status" to "Pending",
                "createdAt" to now,
                "updatedAt" to now
            )
            db.collection("bookings").add(request)
                .addOnSuccessListener {
                    toast("Booking request submitted for Admin approval.")
                    renderBooking()
                }
                .addOnFailureListener { error ->
                    submit.isEnabled = true
                    toast("Booking could not be submitted: ${error.localizedMessage}")
                }
        }
        body.addView(submit, LinearLayout.LayoutParams(-1, dp(50)))
        body.addView(space(20))
        body.addView(label("MY BOOKING REQUESTS", 13f, gold, true))
        val history = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(history)
        refreshBookingHistory(history)
    }

    private fun renderBooking() = showBooking()

    private fun refreshBookingHistory(container: LinearLayout) {
        val uid = auth.currentUser?.uid ?: return
        db.collection("bookings").whereEqualTo("parentUid", uid).get()
            .addOnSuccessListener { snapshot ->
                container.removeAllViews()
                val requests = snapshot.documents.sortedByDescending { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
                if (requests.isEmpty()) {
                    container.addView(empty("No booking requests submitted yet."))
                } else requests.forEach { doc ->
                    val item = card()
                    item.addView(label("${doc.getString("bookingType") ?: "Transport"} • ${doc.getString("monthLabel") ?: ""}", 14f, gold, true))
                    item.addView(label(doc.getString("passengerName") ?: "Passenger", 15f, Color.rgb(6, 59, 37), true))
                    item.addView(label(doc.getString("institutionName") ?: "", 12f, Color.rgb(69, 107, 87)))
                    item.addView(label("Pickup: ${doc.getString("pickupAddress") ?: ""} • ${doc.getString("pickupTime") ?: ""}", 11f, Color.rgb(69, 107, 87)))
                    item.addView(label("Drop: ${doc.getString("dropAddress") ?: ""} • ${doc.getString("dropTime") ?: ""}", 11f, Color.rgb(69, 107, 87)))
                    item.addView(label("STATUS: ${(doc.getString("status") ?: "Pending").uppercase(Locale.getDefault())}", 12f, gold, true))
                    container.addView(item)
                    container.addView(space(8))
                }
            }
            .addOnFailureListener { error ->
                container.removeAllViews()
                container.addView(empty("Unable to load booking requests: ${error.localizedMessage}"))
            }
    }

    private fun renderParentCheck() {
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Parent Check"
        approvalsListener?.remove()
        renderShell("PARENT CHECK", "A safe, read-only preview of one parent's transport screen.", true)

        val lockStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.rgb(255, 247, 219))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.rgb(245, 190, 75))
            }
        }
        lockStrip.addView(label("🔒  VIEW ONLY — Checking Parent Screen", 13f, Color.rgb(130, 75, 0), true))
        body.addView(lockStrip)
        body.addView(space(10))
        body.addView(button("ACCOUNT APPROVALS • PARENTS / STUDENTS / DRIVERS").apply {
            setOnClickListener { renderUserApprovals() }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(space(8))
        body.addView(dutyOutlineButton("SAMPLE PARENT PREVIEW") { openSampleParentPreview() },
            LinearLayout.LayoutParams(-1, dp(50)))
        body.addView(space(10))
        body.addView(label("CHOOSE ONE PARENT ACCOUNT", 13f, gold, true))
        val chooseParent = dutyOutlineButton("SELECT PARENT") { }
        body.addView(chooseParent, LinearLayout.LayoutParams(-1, dp(48)))
        val preview = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(preview)
        val back = dutyOutlineButton("SWITCH BACK TO ADMIN") {
            val savedGroup = getSharedPreferences("zcab_ui_preferences", MODE_PRIVATE)
                .getString("parent_check_return_group", null)
            if (!savedGroup.isNullOrBlank()) {
                val title = getSharedPreferences("zcab_ui_preferences", MODE_PRIVATE)
                    .getString("parent_check_return_title", "Selected duty group") ?: "Selected duty group"
                renderDutyGroup(savedGroup, title)
            } else renderDutyManagement()
        }
        body.addView(space(10))
        body.addView(back, LinearLayout.LayoutParams(-1, dp(48)))

        db.collection("users").whereEqualTo("role", "parent").get()
            .addOnSuccessListener { snapshot ->
                val parents = snapshot.documents.filter {
                    it.getBoolean("accountDisabled") != true && it.getBoolean("accountEnabled") != false
                }.sortedBy { it.getString("displayName") ?: it.getString("email") ?: it.id }
                if (parents.isEmpty()) {
                    chooseParent.text = "NO ACTIVE PARENT ACCOUNTS"
                    chooseParent.isEnabled = false
                    return@addOnSuccessListener
                }
                val names = parents.map { doc ->
                    val name = doc.getString("displayName") ?: "Parent"
                    val email = doc.getString("email").orEmpty()
                    val isTest = (name + " " + email).contains("test", true)
                    (if (isTest) "TEST ACCOUNT • " else "REAL PARENT • ") + name + " • " + email
                }
                chooseParent.text = "SELECT PARENT ACCOUNT"
                chooseParent.setOnClickListener {
                    AlertDialog.Builder(this)
                        .setTitle("Choose one parent")
                        .setItems(names.toTypedArray()) { _, index ->
                            val parent = parents[index]
                            val parentName = parent.getString("displayName") ?: "Parent"
                            val parentEmail = parent.getString("email").orEmpty()
                            chooseParent.text = "$parentName • $parentEmail"
                            preview.removeAllViews()
                            preview.addView(label("PARENT: $parentName", 14f, gold, true))
                            preview.addView(label(parentEmail, 11f, Color.rgb(65, 85, 75)))
                            preview.addView(space(8))
                            preview.addView(label("LOADING ONE CHILD…", 12f, Color.rgb(130, 75, 0), true))
                            db.collectionGroup("students").whereEqualTo("parentUid", parent.id).get()
                                .addOnSuccessListener { children ->
                                    preview.removeAllViews()
                                    val child = children.documents
                                        .filter { it.getBoolean("active") != false }
                                        .sortedBy { it.getString("studentName") ?: "" }
                                        .firstOrNull()
                                    if (child == null) {
                                        preview.addView(empty("No active child is linked to this parent account."))
                                    } else {
                                        val groupRef = child.reference.parent.parent
                                        if (groupRef == null) {
                                            preview.addView(empty("The child's duty group could not be found."))
                                        } else {
                                            groupRef.get().addOnSuccessListener { group ->
                                                if (!group.exists()) {
                                                    preview.addView(empty("The child's duty group is unavailable."))
                                                    return@addOnSuccessListener
                                                }
                                                val panel = card()
                                                panel.addView(label("PARENT VIEW • ONE CHILD ONLY", 12f, gold, true))
                                                panel.addView(label(child.getString("studentName") ?: "Child", 19f, ink, true))
                                                panel.addView(label(group.getString("dutyTitle") ?: group.id, 13f, Color.rgb(6, 100, 65), true))
                                                panel.addView(label("Assigned driver: " + (group.getString("driverName") ?: "Not assigned"), 12f, Color.rgb(30, 60, 45), true))
                                                val pickup = child.getString("pickupTime").orEmpty().ifBlank { group.getString("scheduleTime").orEmpty() }
                                                val drop = child.getString("dropTime").orEmpty()
                                                panel.addView(label("Pickup: " + displayIndiaTime(pickup), 13f, ink, true))
                                                panel.addView(label("Drop: " + displayIndiaTime(drop), 13f, ink, true))
                                                panel.addView(label("Pickup status: " + (child.getString("pickupStatus") ?: "Waiting"), 12f, ink))
                                                panel.addView(label("Drop status: " + (child.getString("dropStatus") ?: "Waiting"), 12f, ink))
                                                panel.addView(label("VIEW ONLY • No changes can be made here.", 11f, Color.rgb(130, 75, 0), true))
                                                preview.addView(panel)
                                            }.addOnFailureListener { error ->
                                                preview.removeAllViews()
                                                preview.addView(empty("Could not load the child's group: " + error.localizedMessage))
                                            }
                                        }
                                    }
                                }.addOnFailureListener { error ->
                                    preview.removeAllViews()
                                    preview.addView(empty("Could not load parent information: " + error.localizedMessage))
                                }
                        }.show()
                }
            }.addOnFailureListener { error ->
                chooseParent.text = "PARENT LIST UNAVAILABLE"
                toast("Could not load parent accounts: " + error.localizedMessage)
            }
    }

    private fun openSampleParentPreview() {
        currentWorkspace = "Duty Management"
        renderShell("SAMPLE PARENT PREVIEW", "Read-only example • no real family data.", true)
        body.addView(label("SAMPLE SCHOOL GROUP", 18f, ink, true))
        body.addView(label("Anjuman School", 16f, Color.rgb(5, 120, 87), true))
        body.addView(label("Driver: Sample Z-CAB Driver", 12f, ink))
        body.addView(label("Pickup: 7:30 AM • Drop: 8:20 AM", 12f, ink))
        body.addView(label("VIEW ONLY • Parents cannot send messages.", 12f, Color.rgb(5, 120, 87), true))
        body.addView(space(8))
        val child = card()
        child.addView(label("SAMPLE STUDENT", 11f, Color.rgb(5, 120, 87), true))
        child.addView(label("Aarav Sample", 16f, ink, true))
        child.addView(label("Morning • Pickup 7:30 AM • Drop 8:20 AM", 12f, ink))
        child.addView(label("Parent: Sample Parent • 0000000000", 11f, Color.rgb(69, 107, 87)))
        body.addView(child)
        body.addView(space(8))
        val live = card()
        live.addView(label("🚐 LIVE VAN LOCATION", 16f, ink, true))
        live.addView(label("Live for 1 hour • ends at 8:42 AM", 12f, Color.rgb(5, 120, 87)))
        live.addView(label("Sample map preview • No real vehicle is being tracked.", 11f, Color.rgb(69, 107, 87)))
        body.addView(live)
        body.addView(space(8))
        val sticker1 = card()
        sticker1.addView(label("🚌 🏫", 34f, Color.rgb(5, 120, 87), true))
        sticker1.addView(label("Child reached school. Thank you!", 14f, ink, true))
        body.addView(sticker1)
        val sticker2 = card()
        sticker2.addView(label("🚌 🏠", 34f, Color.rgb(5, 120, 87), true))
        sticker2.addView(label("Child reached home. Thank you!", 14f, ink, true))
        body.addView(sticker2)
        body.addView(space(10))
        body.addView(dutyOutlineButton("BACK TO PARENT CHECK") { renderParentCheck() },
            LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun displayIndiaTime(value: String): String {
        val raw = value.trim()
        if (raw.isBlank()) return "Not set"
        val normalized = raw.replace(Regex("(?i)(\\d)(am|pm)$"), "$1 $2")
        val patterns = listOf("hh:mm a", "h:mm a", "HH:mm", "H:mm")
        for (pattern in patterns) {
            val parsed = runCatching { SimpleDateFormat(pattern, Locale.US).parse(normalized) }.getOrNull()
            if (parsed != null) return SimpleDateFormat("h:mm a", Locale.US).format(parsed)
        }
        return raw
    }

    private fun renderUserApprovals() {
        if (currentRole != "admin") { toast("Only Admin can approve user accounts"); return }
        currentWorkspace = "User Approvals"
        approvalsListener?.remove()
        renderShell("APPROVAL CENTRE", "Approve Parent, College Student and Driver accounts, then enable or disable access.", true)
        body.addView(button("← Back to Driver").apply { setOnClickListener { renderDriver() } }, LinearLayout.LayoutParams(-1, dp(44)))
        val summary = card()
        summary.addView(label("ACCOUNT APPROVAL & ACCESS CONTROL", 14f, gold, true))
        summary.addView(label("Approve pending registrations. Use each approved account switch to enable or pause access.", 12f, Color.rgb(69, 107, 87)))
        if (currentDriverId.equals("SPSXTN5N", true) || currentName.equals("Mohamed Ziaulhaq", true)) {
            summary.addView(space(6))
            summary.addView(label("OWNER-DRIVER • Mohamed Ziaulhaq • SPSXTN5N • APPROVED / ACTIVE", 13f, Color.rgb(4, 120, 87), true))
            summary.addView(label("Extra hired drivers appear here only after their own accounts are approved.", 11f, Color.rgb(69, 107, 87)))
        }
        body.addView(summary); body.addView(space(10))
        body.addView(button("REFRESH APPROVALS").apply { setOnClickListener { renderUserApprovals() } }, LinearLayout.LayoutParams(-1, dp(44)))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        approvalsListener = db.collection("users").addSnapshotListener { snapshot, error ->
            list.removeAllViews()
            if (error != null) { list.addView(empty("Unable to load accounts: " + error.localizedMessage)); return@addSnapshotListener }
            val accounts = snapshot?.documents.orEmpty().filter { it.id != auth.currentUser?.uid }
            val pending = accounts.filter { (it.getString("role") ?: "pending") == "pending" }
            val approved = accounts.filter { it.getString("role") in listOf("parent", "student", "driver") }
            list.addView(label("PENDING APPROVALS • " + pending.size, 14f, gold, true))
            val pendingGroups = listOf(
                "PARENT" to pending.filter { (it.getString("requestedRole") ?: "parent") == "parent" },
                "COLLEGE STUDENT" to pending.filter { it.getString("requestedRole") == "student" },
                "DRIVER" to pending.filter { it.getString("requestedRole") == "driver" }
            )
            pendingGroups.forEach { (category, docs) ->
                if (docs.isNotEmpty()) {
                    list.addView(space(6)); list.addView(label(category + " • " + docs.size, 12f, gold, true))
                    docs.forEach { doc ->
                        val item = card()
                        item.addView(label(doc.getString("displayName") ?: "New account", 15f, if (composeNightMode) Color.WHITE else Color.rgb(6, 59, 37), true))
                        item.addView(label(doc.getString("email") ?: "", 11f, Color.rgb(69, 107, 87)))
                        item.addView(button("APPROVE " + category).apply {
                            setOnClickListener {
                                val role = when (category) { "PARENT" -> "parent"; "COLLEGE STUDENT" -> "student"; else -> "driver" }
                                updateAccountRole(doc.id, role)
                            }
                        }, LinearLayout.LayoutParams(-1, dp(42)))
                        list.addView(item); list.addView(space(7))
                    }
                }
            }
            if (pending.isEmpty()) list.addView(empty("No pending registrations."))
            list.addView(space(14))
            list.addView(label("APPROVED ACCOUNTS • ENABLE / DISABLE", 14f, gold, true))
            list.addView(label("OFF pauses access to the app data and workspaces. ON restores access.", 11f, Color.rgb(69, 107, 87)))
            val approvedGroups = listOf(
                "PARENT" to approved.filter { it.getString("role") == "parent" },
                "COLLEGE STUDENT" to approved.filter { it.getString("role") == "student" },
                "DRIVER" to approved.filter { it.getString("role") == "driver" }
            )
            approvedGroups.forEach { (category, docs) ->
                list.addView(space(8)); list.addView(label(category + " • " + docs.size, 12f, gold, true))
                if (docs.isEmpty()) list.addView(empty("No approved " + category + " accounts."))
                docs.forEach { doc ->
                    val item = card()
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    info.addView(label(doc.getString("displayName") ?: "Account", 14f, if (composeNightMode) Color.WHITE else Color.rgb(6, 59, 37), true))
                    info.addView(label(doc.getString("email") ?: "", 10f, Color.rgb(69, 107, 87)))
                    val enabled = doc.getBoolean("accountDisabled") != true && doc.getBoolean("accountEnabled") != false
                    info.addView(label(if (enabled) "ACCESS ENABLED" else "ACCESS DISABLED", 10f, if (enabled) Color.rgb(0, 210, 100) else Color.RED, true))
                    row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
                    val toggle = redSwitch().apply {
                        isChecked = enabled
                        text = if (enabled) "ON" else "OFF"
                        typeface = Typeface.DEFAULT_BOLD
                        trackTintList = android.content.res.ColorStateList(
                            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                            intArrayOf(Color.rgb(22, 128, 66), Color.rgb(220, 38, 38))
                        )
                        setTextColor(if (composeNightMode) {
                            if (enabled) Color.rgb(134, 239, 172) else Color.rgb(252, 165, 165)
                        } else {
                            if (enabled) Color.rgb(16, 110, 56) else Color.rgb(190, 25, 35)
                        })
                    }
                    toggle.setOnCheckedChangeListener { _, next ->
                        toggle.isEnabled = false
                        db.collection("users").document(doc.id).update(mapOf(
                            "accountEnabled" to next,
                            "accountDisabled" to !next,
                            "accountStatusUpdatedAt" to Timestamp.now(),
                            "accountStatusUpdatedBy" to (auth.currentUser?.uid ?: "")
                        )).addOnSuccessListener {
                            toggle.isEnabled = true
                            toggle.setTextColor(if (composeNightMode) {
                                if (next) Color.rgb(134, 239, 172) else Color.rgb(252, 165, 165)
                            } else {
                                if (next) Color.rgb(16, 110, 56) else Color.rgb(190, 25, 35)
                            })
                            toast(if (next) "Account enabled" else "Account disabled")
                        }.addOnFailureListener { e ->
                            toggle.setOnCheckedChangeListener(null)
                            toggle.isChecked = !next
                            toggle.text = if (next) "OFF" else "ON"
                            toggle.setTextColor(if (composeNightMode) {
                                if (!next) Color.rgb(134, 239, 172) else Color.rgb(252, 165, 165)
                            } else {
                                if (!next) Color.rgb(16, 110, 56) else Color.rgb(190, 25, 35)
                            })
                            toggle.isEnabled = true
                            toast("Account status update failed: " + e.localizedMessage)
                        }
                    }
                    row.addView(toggle); item.addView(row)
                    val displayName = doc.getString("displayName").orEmpty().trim()
                    val testAccountNames = setOf("test parent 2", "test parent", "test driver 2", "test driver")
                    if (displayName.lowercase(Locale.ROOT) in testAccountNames && doc.id != auth.currentUser?.uid) {
                        item.addView(space(6))
                        item.addView(dutyOutlineButton("DELETE TEST ACCOUNT DATA") { }.apply {
                            setOnClickListener {
                                AlertDialog.Builder(this@MainActivity)
                                    .setTitle("Delete this test account?")
                                    .setMessage("Only the exact test account named \\\"$displayName\\\" will be removed from Z-CAB account records. Real accounts are not eligible for this action.")
                                    .setPositiveButton("DELETE TEST ACCOUNT") { _, _ ->
                                        db.collection("users").document(doc.id).delete()
                                            .addOnSuccessListener { toast("Test account record deleted.") }
                                            .addOnFailureListener { e -> toast("Could not delete test account: " + e.localizedMessage) }
                                    }
                                    .setNegativeButton("CANCEL", null).show()
                            }
                        }, LinearLayout.LayoutParams(-1, dp(42)))
                    }
                    list.addView(item); list.addView(space(7))
                }
            }
        }
        body.addView(space(10))
    }

    private fun renderBookingApprovals() {
        if (currentRole != "admin") {
            toast("Only Admin can approve booking requests.")
            return
        }
        currentWorkspace = "Booking Approvals"
        approvalsListener?.remove()
        renderShell("BOOKING APPROVALS", "Review School, College and Office transport requests.", true)
        body.addView(label("BOOKING DETAILS • ADMIN REVIEW", 13f, gold, true))
        body.addView(label("Columns: Type, Month, Passenger, Institution, Contact, Pickup, Drop, Timings and Status.", 11f, Color.rgb(69, 107, 87)))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        approvalsListener = db.collection("bookings")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                list.removeAllViews()
                if (error != null) {
                    list.addView(empty("Unable to load booking requests: ${error.localizedMessage}"))
                    return@addSnapshotListener
                }
                val docs = snapshot?.documents.orEmpty()
                if (docs.isEmpty()) list.addView(empty("No booking requests yet."))
                docs.forEach { doc ->
                    val item = card()
                    fun detail(column: String, value: String) {
                        item.addView(label(column.uppercase(Locale.getDefault()), 10f, gold, true))
                        item.addView(label(value.ifBlank { "Not provided" }, 12f, Color.rgb(6, 59, 37)))
                        item.addView(space(4))
                    }
                    detail("Booking ID", doc.id.take(10))
                    detail("Booking type", doc.getString("bookingType") ?: "")
                    detail("Month / year", doc.getString("monthLabel") ?: "")
                    detail("Student / passenger", doc.getString("passengerName") ?: "")
                    detail("School / college / office", doc.getString("institutionName") ?: "")
                    detail("Parent / contact", doc.getString("contactNumber") ?: "")
                    detail("Pickup location", doc.getString("pickupAddress") ?: "")
                    detail("Drop location", doc.getString("dropAddress") ?: "")
                    detail("Pickup time", doc.getString("pickupTime") ?: "")
                    detail("Drop time", doc.getString("dropTime") ?: "")
                    detail("Parent account", doc.getString("parentName") ?: "")
                    detail("Additional details", doc.getString("notes") ?: "")
                    val status = doc.getString("status") ?: "Pending"
                    item.addView(label("STATUS: ${status.uppercase(Locale.getDefault())}", 12f, gold, true))
                    if (status == "Approved") {
                        val assignedGroupKey = doc.getString("groupKey").orEmpty()
                        val assignedGroupTitle = doc.getString("groupTitle").orEmpty()
                        if (assignedGroupKey.isNotBlank()) {
                            item.addView(label("ASSIGNED TO DUTY GROUP • $assignedGroupTitle", 11f, Color.rgb(22, 132, 76), true))
                            item.addView(button("OPEN ASSIGNED DUTY GROUP").apply {
                                setOnClickListener { renderDutyGroup(assignedGroupKey, assignedGroupTitle) }
                            }, LinearLayout.LayoutParams(-1, dp(44)))
                        } else {
                        val linkedTripId = doc.getString("tripId").orEmpty()
                        if (linkedTripId.isNotBlank()) {
                            item.addView(label("TRIP ASSIGNED • ${linkedTripId.take(10)}", 11f, Color.GREEN, true))
                        } else {
                            item.addView(space(6))
                            item.addView(button("ASSIGN DRIVER & CREATE TRIP").apply {
                                setOnClickListener {
                                    assignApprovedBookingToTrip(
                                        bookingId = doc.id,
                                        parentUid = doc.getString("parentUid").orEmpty(),
                                        passengerName = doc.getString("passengerName").orEmpty(),
                                        institutionName = doc.getString("institutionName").orEmpty(),
                                        bookingType = doc.getString("bookingType").orEmpty(),
                                        pickupAddress = doc.getString("pickupAddress").orEmpty(),
                                        dropAddress = doc.getString("dropAddress").orEmpty(),
                                        pickupTime = doc.getString("pickupTime").orEmpty(),
                                        dropTime = doc.getString("dropTime").orEmpty()
                                    )
                                }
                            }, LinearLayout.LayoutParams(-1, dp(46)))
                        }
                        }
                    }
                    if (status == "Pending") {
                        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                        actions.addView(button("APPROVE").apply {
                            setOnClickListener { approveBookingAndAssignToDutyGroup(doc.id) }
                        }, LinearLayout.LayoutParams(0, dp(44), 1f))
                        actions.addView(space(8))
                        actions.addView(button("REJECT").apply {
                            setOnClickListener { updateBookingStatus(doc.id, "Rejected") }
                        }, LinearLayout.LayoutParams(0, dp(44), 1f))
                        item.addView(space(8))
                        item.addView(actions)
                    }
                    list.addView(item)
                    list.addView(space(10))
                }
            }
    }

    private fun assignApprovedBookingToTrip(
        bookingId: String,
        parentUid: String,
        passengerName: String,
        institutionName: String,
        bookingType: String,
        pickupAddress: String,
        dropAddress: String,
        pickupTime: String,
        dropTime: String
    ) {
        if (currentRole != "admin" || bookingId.isBlank() || parentUid.isBlank()) {
            toast("This approved booking cannot be assigned.")
            return
        }
        val bookingRef = db.collection("bookings").document(bookingId)
        bookingRef.get().addOnSuccessListener { booking ->
            if (!booking.exists() || booking.getString("status") != "Approved") {
                toast("Only approved bookings can be assigned.")
                return@addOnSuccessListener
            }
            if (booking.getString("tripId").orEmpty().isNotBlank()) {
                toast("This booking is already linked to a trip.")
                renderBookingApprovals()
                return@addOnSuccessListener
            }
            db.collection("trips").whereEqualTo("bookingId", bookingId).limit(1).get()
                .addOnSuccessListener { existing ->
                    val existingTrip = existing.documents.firstOrNull()
                    if (existingTrip != null) {
                        bookingRef.update(mapOf(
                            "tripId" to existingTrip.id,
                            "assignedAt" to Timestamp.now(),
                            "updatedAt" to Timestamp.now()
                        )).addOnSuccessListener {
                            toast("Existing trip linked to this booking.")
                            renderBookingApprovals()
                        }.addOnFailureListener { error ->
                            toast("Trip exists, but booking link could not be repaired: ${error.localizedMessage}")
                        }
                        return@addOnSuccessListener
                    }
                    db.collection("users").document(parentUid).get().addOnSuccessListener { parent ->
                        val parentRole = parent.getString("role")
                        if (!parent.exists() || parentRole !in listOf("parent", "student")) {
                            toast("The booking owner is not an approved Parent or Student account.")
                            return@addOnSuccessListener
                        }
                        db.collection("users").whereEqualTo("role", "driver").get()
                            .addOnSuccessListener { driversSnapshot ->
                                val drivers = driversSnapshot.documents.filter { driver ->
                                    driver.exists() && driver.getString("role") == "driver"
                                        && driver.getBoolean("accountDisabled") != true
                                        && driver.getBoolean("accountEnabled") != false
                                }.map { driver ->
                                    AccountOption(
                                        uid = driver.getString("uid") ?: driver.id,
                                        name = driver.getString("displayName") ?: "",
                                        email = driver.getString("email") ?: "",
                                        role = "driver"
                                    )
                                }.filter { it.uid.isNotBlank() }
                                    .sortedBy { it.display().lowercase(Locale.ROOT) }
                                if (drivers.isEmpty()) {
                                    toast("No approved Driver accounts. Approve a driver before assigning this booking.")
                                    return@addOnSuccessListener
                                }
                                AlertDialog.Builder(this)
                                    .setTitle("Assign driver • ${passengerName.ifBlank { "Passenger" }}")
                                    .setItems(drivers.map { "${it.display()} • ${it.email}" }.toTypedArray()) { _, which ->
                                        val driver = drivers[which]
                                        val nowTime = Timestamp.now()
                                        val trip = hashMapOf<String, Any>(
                                            "bookingId" to bookingId,
                                            "child" to passengerName.ifBlank { "Passenger" },
                                            "driverName" to driver.display(),
                                            "driverUid" to driver.uid,
                                            "parentUid" to parentUid,
                                            "route" to institutionName.ifBlank { bookingType.ifBlank { "Transport" } },
                                            "pickup" to pickupAddress.ifBlank { "Not set" },
                                            "drop" to dropAddress.ifBlank { "Not set" },
                                            "pickupTime" to pickupTime,
                                            "dropTime" to dropTime,
                                            "bookingType" to bookingType,
                                            "step" to 0,
                                            "status" to "Assigned",
                                            "update" to "Trip assigned from approved booking • ${now()}",
                                            "createdAt" to nowTime,
                                            "updatedAt" to nowTime,
                                            "createdBy" to (auth.currentUser?.uid ?: "")
                                        )
                                        val tripRef = db.collection("trips").document()
                                        db.runTransaction { transaction ->
                                            val latestBooking = transaction.get(bookingRef)
                                            if (!latestBooking.exists() || latestBooking.getString("status") != "Approved") {
                                                throw IllegalStateException("This booking is no longer approved.")
                                            }
                                            if (latestBooking.getString("tripId").orEmpty().isNotBlank()) {
                                                throw IllegalStateException("This booking already has an assigned trip.")
                                            }
                                            transaction.set(tripRef, trip)
                                            transaction.update(bookingRef, mapOf(
                                                "tripId" to tripRef.id,
                                                "assignedAt" to nowTime,
                                                "updatedAt" to nowTime
                                            ))
                                            null
                                        }.addOnSuccessListener {
                                            toast("Driver assigned. Journey is now linked to the Parent account.")
                                            renderBookingApprovals()
                                        }.addOnFailureListener { error ->
                                            toast("Trip assignment failed: ${error.localizedMessage}")
                                        }
                                    }.setNegativeButton("CANCEL", null).show()
                            }.addOnFailureListener { error ->
                                toast("Unable to load approved drivers: ${error.localizedMessage}")
                            }
                    }.addOnFailureListener { error ->
                        toast("Unable to verify booking owner: ${error.localizedMessage}")
                    }
                }.addOnFailureListener { error ->
                    toast("Unable to check for an existing trip: ${error.localizedMessage}")
                }
        }.addOnFailureListener { error ->
            toast("Unable to verify booking approval: ${error.localizedMessage}")
        }
    }


    private fun approveBookingAndAssignToDutyGroup(bookingId: String) {
        if (currentRole != "admin") {
            toast("Only Admin can approve and assign bookings.")
            return
        }
        val bookingRef = db.collection("bookings").document(bookingId)
        bookingRef.get().addOnSuccessListener { booking ->
            if (!booking.exists() || booking.getString("status") != "Pending") {
                toast("This booking is no longer pending.")
                renderBookingApprovals()
                return@addOnSuccessListener
            }
            val institution = booking.getString("institutionName").orEmpty().lowercase(Locale.ROOT)
            val institutionGroups = when {
                institution.contains("anjuman") -> listOf(
                    "anjuman_school_morning" to "ANJUMAN SCHOOL GROUP • MORNING",
                    "anjuman_school_afternoon" to "ANJUMAN SCHOOL GROUP • AFTERNOON"
                )
                institution.contains("siet") -> listOf(
                    "siet_college_morning" to "SIET-COLLEGE GROUP • MORNING",
                    "siet_college_afternoon" to "SIET-COLLEGE GROUP • AFTERNOON"
                )
                institution.contains("ahi") || institution.contains("al hira") || institution.contains("al-hira") -> listOf(
                    "ahi_academy_morning" to "AHI ACADEMY GROUP • MORNING",
                    "ahi_academy_afternoon" to "AHI ACADEMY GROUP • AFTERNOON"
                )
                else -> emptyList()
            }
            if (institutionGroups.isEmpty()) {
                updateBookingStatus(bookingId, "Approved")
                return@addOnSuccessListener
            }
            AlertDialog.Builder(this)
                .setTitle("Choose duty group")
                .setItems(institutionGroups.map { it.second }.toTypedArray()) { _, which ->
                    val (groupKey, groupTitle) = institutionGroups[which]
                    val groupRef = db.collection("dutyGroupControls").document(groupKey)
                    val studentRef = groupRef.collection("students").document(bookingId)
                    groupRef.collection("students").get().addOnSuccessListener { currentStudents ->
                        studentRef.get().addOnSuccessListener { existingStudent ->
                            if (!existingStudent.exists() && currentStudents.size() >= 10) {
                                toast("This duty group already has 10 students. Choose the other shift or free a place.")
                                return@addOnSuccessListener
                            }
                            val parentUid = booking.getString("parentUid").orEmpty()
                            if (parentUid.isBlank()) {
                                toast("Booking has no linked Parent account. Please check the booking details.")
                                return@addOnSuccessListener
                            }
                            val nowTime = Timestamp.now()
                            val defaultScheduleTime = when (groupKey) {
                                "anjuman_school_morning" -> "07:30"
                                "anjuman_school_afternoon" -> "08:20"
                                "siet_college_morning" -> "07:00"
                                "siet_college_afternoon" -> "11:45"
                                else -> ""
                            }
                            val shiftName = if (groupKey == "anjuman_school_afternoon") "Morning" else if (groupKey.endsWith("_morning")) "Morning" else "Afternoon"
                            val bookingPickupTime = booking.getString("pickupTime").orEmpty().ifBlank { defaultScheduleTime }
                            val defaultDropTime = when (groupKey) {
                                "siet_college_morning" -> "13:00"
                                "siet_college_afternoon" -> "17:30"
                                else -> ""
                            }
                            val student = hashMapOf<String, Any>(
                                "studentName" to booking.getString("passengerName").orEmpty().ifBlank { "Passenger" },
                                "parentName" to booking.getString("parentName").orEmpty().ifBlank { "Parent" },
                                "parentPhone" to booking.getString("contactNumber").orEmpty(),
                                "pickupAddress" to booking.getString("pickupAddress").orEmpty(),
                                "pickupMapUrl" to "",
                                "dropAddress" to booking.getString("dropAddress").orEmpty(),
                                "dropMapUrl" to "",
                                "pickupTime" to bookingPickupTime,
                                "dropTime" to booking.getString("dropTime").orEmpty().ifBlank { defaultDropTime },
                                "shiftName" to shiftName,
                                "scheduleDays" to "EVERY_DAY",
                                "reminderEnabled" to defaultScheduleTime.isNotBlank(),
                                "reminderTime" to defaultScheduleTime,
                                "parentUid" to parentUid,
                                "source" to "booking",
                                "bookingId" to bookingId,
                                "active" to true,
                                "createdBy" to (auth.currentUser?.uid ?: ""),
                                "createdAt" to nowTime,
                                "updatedAt" to nowTime
                            )
                            val batch = db.batch()
                            batch.set(studentRef, student, com.google.firebase.firestore.SetOptions.merge())
                            val groupSchedule = hashMapOf<String, Any>(
                                "dutyKey" to groupKey,
                                "dutyTitle" to groupTitle,
                                "shiftName" to shiftName,
                                "scheduleDays" to "EVERY_DAY",
                                "enabled" to true,
                                "updatedBy" to (auth.currentUser?.uid ?: ""),
                                "updatedAt" to nowTime
                            )
                            if (defaultScheduleTime.isNotBlank()) groupSchedule["scheduleTime"] = defaultScheduleTime
                            batch.set(groupRef, groupSchedule, com.google.firebase.firestore.SetOptions.merge())
                            batch.update(bookingRef, mapOf(
                                "status" to "Approved",
                                "reviewedBy" to (auth.currentUser?.uid ?: ""),
                                "reviewedAt" to nowTime,
                                "groupKey" to groupKey,
                                "groupTitle" to groupTitle,
                                "groupStudentId" to bookingId,
                                "assignedToGroupAt" to nowTime,
                                "updatedAt" to nowTime
                            ))
                            batch.commit().addOnSuccessListener {
                                logDutyHistory(groupKey, "BOOKING_APPROVED_STUDENT_ASSIGNED", studentRef, "Booking approved and added to group")
                                toast("Booking approved and added to $groupTitle.")
                                renderDutyGroup(groupKey, groupTitle)
                            }.addOnFailureListener { error ->
                                toast("Booking/group assignment failed: ${error.localizedMessage}")
                            }
                        }.addOnFailureListener { error ->
                            toast("Could not check existing student: ${error.localizedMessage}")
                        }
                    }.addOnFailureListener { error ->
                        toast("Could not check group capacity: ${error.localizedMessage}")
                    }
                }
                .setNegativeButton("CANCEL", null)
                .show()
        }.addOnFailureListener { error ->
            toast("Unable to load booking: ${error.localizedMessage}")
        }
    }

    private fun updateBookingStatus(bookingId: String, status: String) {
        if (currentRole != "admin" || status !in listOf("Approved", "Rejected")) {
            toast("Booking approval is not permitted.")
            return
        }
        db.collection("bookings").document(bookingId).update(
            mapOf(
                "status" to status,
                "reviewedBy" to (auth.currentUser?.uid ?: ""),
                "reviewedAt" to Timestamp.now(),
                "updatedAt" to Timestamp.now()
            )
        ).addOnSuccessListener { toast("Booking $status") }
            .addOnFailureListener { error -> toast("Booking update failed: ${error.localizedMessage}") }
    }

    private fun showRoleDialog(uid: String, currentAccountRole: String) {
        if (currentRole != "admin") {
            toast("Only Admin can manage account roles")
            return
        }
        if (uid == auth.currentUser?.uid) {
            toast("You cannot change your own administrator role")
            return
        }
        val roles = arrayOf("Pending", "Parent", "College Student", "Driver", "Admin")
        val values = arrayOf("pending", "parent", "student", "driver", "admin")
        val selected = values.indexOf(currentAccountRole).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Assign account role")
            .setSingleChoiceItems(roles, selected) { dialog, which ->
                dialog.dismiss()
                updateAccountRole(uid, values[which])
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun updateAccountRole(uid: String, role: String) {
        if (currentRole != "admin" || uid == auth.currentUser?.uid) {
            toast("This role change is not permitted")
            return
        }
        val approvedAt: Any = if (role == "pending") {
            com.google.firebase.firestore.FieldValue.delete()
        } else {
            Timestamp.now()
        }
        val changes = hashMapOf<String, Any>(
            "role" to role,
            "approvedAt" to approvedAt,
            "accountEnabled" to (role != "pending"),
            "accountDisabled" to (role == "pending"),
            "accountStatusUpdatedAt" to Timestamp.now()
        )
        db.collection("users").document(uid).update(changes)
            .addOnSuccessListener {
                toast(if (role == "pending") "Account returned to Pending" else "Account role set to ${role.uppercase(Locale.getDefault())}")
            }
            .addOnFailureListener { error ->
                toast("Role update failed: ${error.localizedMessage}")
            }
    }


    private fun sendGroupWhatsAppUpdate(groupKey: String, status: String) {
        db.collection("dutyGroupControls").document(groupKey).collection("students").get()
            .addOnSuccessListener { roster ->
                val contacts = roster.documents.filter {
                    it.getString("parentPhone").orEmpty().filter(Char::isDigit).length >= 7
                }
                if (contacts.isEmpty()) {
                    toast("No parent phone numbers are available for this group.")
                    return@addOnSuccessListener
                }
                val names = contacts.map { student ->
                    "${student.getString("studentName").orEmpty().ifBlank { "Student" }} • ${student.getString("parentPhone").orEmpty()}"
                }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("WhatsApp • $status")
                    .setItems(names) { _, index ->
                        val student = contacts[index]
                        val name = student.getString("studentName").orEmpty().ifBlank { "Student" }
                        openWhatsAppMessage(
                            student.getString("parentPhone").orEmpty(),
                            "Z-CAB update for $name: $status."
                        )
                    }
                    .setNegativeButton("CANCEL", null)
                    .show()
            }
            .addOnFailureListener { error ->
                toast("Group contacts could not load: ${error.localizedMessage}")
            }
    }

    private fun openParentWhatsApp(phone: String, childName: String, pickupStatus: String, dropStatus: String) {
        openWhatsAppMessage(phone, "Z-CAB update for $childName: pickup status - $pickupStatus; drop status - $dropStatus.")
    }

    private fun openWhatsAppMessage(phone: String, message: String) {
        val digits = phone.filter { it.isDigit() }
        val international = when {
            digits.length == 10 -> "91$digits"
            digits.startsWith("0") && digits.length == 11 -> "91" + digits.drop(1)
            else -> digits
        }
        if (international.length < 10) {
            toast("Parent WhatsApp number is invalid.")
            return
        }
        val uri = android.net.Uri.parse("https://wa.me/$international?text=" + android.net.Uri.encode(message))
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: Exception) {
            toast("Unable to open WhatsApp: ${e.localizedMessage}")
        }
    }

    private fun openAdminWhatsApp() {
        val uri = android.net.Uri.parse("https://wa.me/919940071351")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
            toast("WhatsApp is not available. You can call 9940071351.")
        }
    }

    private fun dialPhone(phone: String) {
        val value = phone.trim()
        val digits = value.filter { it.isDigit() }
        if (digits.length < 7) { toast("Please check this phone number."); return }
        // Open the phone dialer. The user confirms the call; Z-CAB does not need direct-call permission.
        placePhoneCall(value)
    }

    private fun placePhoneCall(phone: String) {
        try {
            startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + android.net.Uri.encode(phone))))
        } catch (_: Exception) {
            toast("Phone dialer is not available on this device.")
        }
    }

    private data class AppPermissionItem(
        val title: String,
        val detail: String,
        val permissions: List<String>
    )

    private fun appPermissionItems(): List<AppPermissionItem> = listOf(
        AppPermissionItem("CONTACTS", "Allow Z-CAB to read contacts when choosing a parent or guardian.", listOf(Manifest.permission.READ_CONTACTS)),
        AppPermissionItem("LOCATION", "Allow location access for pickup navigation and driver live GPS during an active trip.", listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)),
        AppPermissionItem("MICROPHONE", "Allow microphone access for voice features when available.", listOf(Manifest.permission.RECORD_AUDIO)),
        AppPermissionItem("NOTIFICATIONS", "Allow duty alerts, pickup reminders and trip updates.", if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()),
        AppPermissionItem("PHONE", "Allow calling a parent or driver directly from a call button.", listOf(Manifest.permission.CALL_PHONE)),
        AppPermissionItem("PHYSICAL ACTIVITY", "Allow activity recognition for movement-aware duty features when available.", if (Build.VERSION.SDK_INT >= 29) listOf(Manifest.permission.ACTIVITY_RECOGNITION) else emptyList())
    )

    private fun permissionGranted(item: AppPermissionItem): Boolean =
        item.permissions.isEmpty() || item.permissions.any {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun requestAppPermission(item: AppPermissionItem) {
        if (item.permissions.isEmpty()) {
            toast(item.title + " permission is not required on this Android version.")
            return
        }
        val missing = item.permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            toast(item.title + " permission is already allowed.")
            return
        }
        requestPermissions(missing.toTypedArray(), APP_PERMISSION_REQUEST)
    }

    private fun renderAbout() {
        currentWorkspace = "About"
        renderShell("ABOUT Z-CAB", "School • College • Passenger transport management", true)

        val packageInfo = packageManager.getPackageInfo(packageName, 0)
        val versionName = packageInfo.versionName?.takeIf { it.isNotBlank() } ?: "Unavailable"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }

        val details = card()
        details.addView(label("Z-CAB", 22f, gold, true))
        details.addView(label("SCHOOL • COLLEGE • PASSENGER TRANSPORT", 11f, Color.rgb(69, 107, 87), true))
        details.addView(space(8))
        details.addView(label("Version $versionName  •  Build $versionCode", 14f, ink, true))
        details.addView(label("Package: $packageName", 11f, Color.rgb(69, 107, 87)))
        details.addView(dutyOutlineButton("CHECK FOR UPDATE") { checkForAppUpdate(versionName) }, LinearLayout.LayoutParams(-1, dp(46)))
        details.addView(space(14))

        details.addView(label("FOUR SIMPLE WORKSPACES", 13f, gold, true))
        details.addView(label("DRIVER — today's assigned pickups, drop-offs and live trip tools. ADMIN + DRIVER — your owner home with both approved roles on one account. ADMIN WORKPLACE — manage duty groups, students, schedules and drivers. PARENT APPROVALS — review parent, college student and driver registrations.", 13f, ink))
        details.addView(space(12))

        details.addView(label("ONE ACCOUNT • TWO WORKSPACES", 13f, gold, true))
        details.addView(label("The same approved account can use Admin and Driver workspaces. Your account role and permissions are preserved when switching workspaces.", 13f, ink))
        details.addView(space(12))

        details.addView(label("ADMIN WORKSPACE", 13f, gold, true))
        details.addView(label("Manage institutions, duty groups, approved drivers, student rosters, assignments and daily transport operations.", 13f, ink))
        details.addView(space(10))

        details.addView(label("DRIVER WORKSPACE", 13f, gold, true))
        details.addView(label("View only duties assigned to your signed-in driver account, update pickup and drop progress, and manage attendance where enabled.", 13f, ink))
        details.addView(space(10))

        details.addView(label("LIVE LOCATION & DATA", 13f, gold, true))
        details.addView(label("Z-CAB uses Firebase Authentication and Cloud Firestore for account and duty data. Live vehicle location is shared only when a driver starts the relevant duty and grants Android location permission.", 13f, ink))
        details.addView(space(10))

        details.addView(label("YOUR PRIVACY", 13f, gold, true))
        details.addView(label("Student and transport information is shown according to your account permissions. Keep your sign-in details private and sign out on shared devices.", 13f, ink))
        details.addView(space(10))

        details.addView(label("SUPPORT", 13f, gold, true))
        details.addView(label("For help, use the Call or WhatsApp support options available on the Z-CAB Home screen.", 13f, ink))
        body.addView(details)
        body.addView(space(12))
        body.addView(dutyOutlineButton("⌂  BACK TO Z-CAB HOME") { renderHome() })
    }

    private fun checkForAppUpdate(currentVersion: String) {
        toast("Checking GitHub Releases…")
        Thread {
            try {
                val connection = java.net.URL(
                    "https://api.github.com/repos/zcabchennai-gif/zcab-dutyapp/releases/latest"
                ).openConnection() as java.net.HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "Z-CAB-Android")
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val release = org.json.JSONObject(response)
                val latestVersion = release.optString("tag_name").removePrefix("v").removePrefix("V")
                val releaseUrl = release.optString("html_url")
                val assets = release.optJSONArray("assets")
                val apkUrl = (0 until (assets?.length() ?: 0))
                    .mapNotNull { assets?.optJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk", true) }
                    ?.optString("browser_download_url")
                    ?.takeIf { it.startsWith("https://") }
                runOnUiThread {
                    if (latestVersion.isBlank() || compareVersionNames(latestVersion, currentVersion) <= 0) {
                        toast("Z-CAB is up to date.")
                    } else {
                        val target = apkUrl ?: releaseUrl
                        AlertDialog.Builder(this)
                            .setTitle("Z-CAB update available")
                            .setMessage("Version $latestVersion is available. Open GitHub Releases to download it?")
                            .setPositiveButton("OPEN RELEASE") { _, _ ->
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(target)))
                                } catch (error: Exception) {
                                    toast("Could not open the release: ${error.localizedMessage}")
                                }
                            }
                            .setNegativeButton("LATER", null)
                            .show()
                    }
                }
            } catch (error: Exception) {
                android.util.Log.e("ZCAB_UPDATE", "GitHub release check failed", error)
                runOnUiThread { toast("Could not check for updates. Please try again later.") }
            }
        }.start()
    }

    private fun compareVersionNames(latest: String, installed: String): Int {
        val latestParts = latest.split(Regex("[^0-9]+")).filter(String::isNotBlank).mapNotNull(String::toLongOrNull)
        val installedParts = installed.split(Regex("[^0-9]+")).filter(String::isNotBlank).mapNotNull(String::toLongOrNull)
        for (index in 0 until maxOf(latestParts.size, installedParts.size)) {
            val latestPart = latestParts.getOrElse(index) { 0L }
            val installedPart = installedParts.getOrElse(index) { 0L }
            if (latestPart != installedPart) return latestPart.compareTo(installedPart)
        }
        return 0
    }

    private fun renderAppPermissions() {
        currentWorkspace = "App Permissions"
        renderShell("APP PERMISSIONS", "Choose which device features Z-CAB can access. You can change these later in Android Settings.", true)
        body.addView(label("YOUR DEVICE • PERMISSION STATUS", 13f, gold, true))
        body.addView(space(8))
        appPermissionItems().forEach { item ->
            val permissionCard = card()
            val allowed = permissionGranted(item)
            val status = if (allowed && item.permissions.isEmpty()) "NOT REQUIRED ON THIS ANDROID VERSION" else if (allowed) "ALLOWED" else "NOT ALLOWED"
            permissionCard.addView(label(item.title, 15f, gold, true))
            permissionCard.addView(label(item.detail, 12f, Color.rgb(69, 107, 87)))
            permissionCard.addView(space(6))
            permissionCard.addView(label("STATUS: " + status, 11f, if (allowed) Color.rgb(80, 210, 130) else Color.rgb(69, 107, 87), true))
            if (item.permissions.isNotEmpty() && !allowed) {
                permissionCard.addView(space(6))
                permissionCard.addView(dutyOutlineButton("ALLOW " + item.title) { requestAppPermission(item) }, LinearLayout.LayoutParams(-1, dp(42)))
            }
            body.addView(permissionCard, LinearLayout.LayoutParams(-1, -2))
            body.addView(space(10))
        }
        body.addView(dutyOutlineButton("OPEN ANDROID APP SETTINGS") {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + packageName)))
            } catch (_: Exception) { toast("Unable to open Android app settings.") }
        }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(8))
        body.addView(label("Privacy note: Z-CAB requests each permission only when you choose Allow or use a feature that needs it. Denying an optional permission does not block sign-in.", 11f, Color.rgb(69, 107, 87)))
    }

    private fun renderParentLiveGroupPicker() {
        val uid = auth.currentUser?.uid ?: return
        db.collectionGroup("students").whereEqualTo("parentUid", uid).get().addOnSuccessListener { students ->
            val refs = students.documents.mapNotNull { it.reference.parent.parent }.distinctBy { it.id }
            if (refs.isEmpty()) { toast("No assigned group vehicle is linked to this Parent account yet."); return@addOnSuccessListener }
            val names = mutableListOf<String>()
            val validRefs = mutableListOf<com.google.firebase.firestore.DocumentReference>()
            var remaining = refs.size
            refs.forEach { ref ->
                ref.get().addOnSuccessListener { group ->
                    if (group.exists()) { validRefs.add(ref); names.add(group.getString("dutyTitle") ?: ref.id) }
                    remaining--
                    if (remaining == 0) {
                        if (validRefs.isEmpty()) toast("No group vehicle is available.")
                        else AlertDialog.Builder(this).setTitle("Choose your child vehicle").setItems(names.toTypedArray()) { _, index -> showLiveVehicleMap(names[index], validRefs[index]) }.show()
                    }
                }.addOnFailureListener {
                    remaining--
                    if (remaining == 0 && validRefs.isNotEmpty()) AlertDialog.Builder(this).setTitle("Choose your child vehicle").setItems(names.toTypedArray()) { _, index -> showLiveVehicleMap(names[index], validRefs[index]) }.show()
                }
            }
        }.addOnFailureListener { e -> toast("Unable to find your group vehicles: " + e.localizedMessage) }
    }
    private fun renderParentGroupDuties(container: LinearLayout) {
        val uid = auth.currentUser?.uid ?: return
        parentGroupDutiesListener?.remove()
        container.removeAllViews()
        container.addView(label("MY CHILDREN'S GROUP DUTIES", 15f, gold, true))
        container.addView(label("Live pickup/drop updates, assigned driver and child tracking.", 12f, Color.rgb(69, 107, 87)))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(list)
        parentGroupDutiesListener = db.collectionGroup("students")
            .whereEqualTo("parentUid", uid)
            .addSnapshotListener { snapshot, error ->
                list.removeAllViews()
                if (error != null) {
                    android.util.Log.e("ZCAB_PARENT", "Parent group duties query failed", error)
                    list.addView(empty("Updates are taking a moment to load. Please retry."))
                    renderParentBookingFallback(list, uid)
                    return@addSnapshotListener
                }
                val students = snapshot?.documents.orEmpty().filter { it.getBoolean("active") != false }
                    .sortedBy { it.getString("pickupTime").orEmpty() }
                if (students.isEmpty()) {
                    selectedParentStudentId = null
                    list.addView(empty("No group students are linked yet. Checking approved booking assignments…"))
                    renderParentBookingFallback(list, uid)
                    return@addSnapshotListener
                }
                val selectedStudent = students.firstOrNull { it.id == selectedParentStudentId } ?: students.first()
                selectedParentStudentId = selectedStudent.id
                list.addView(dutyOutlineButton(
                    "SELECT GROUP / STUDENT • " +
                        (selectedStudent.getString("studentName").orEmpty().ifBlank { "Student" })
                ) {
                    AlertDialog.Builder(this)
                        .setTitle("Choose group and student")
                        .setItems(students.map {
                            "${it.getString("studentName").orEmpty().ifBlank { "Student" }} • ${it.getString("shiftName").orEmpty()}"
                        }.toTypedArray()) { _, selectedIndex ->
                            selectedParentStudentId = students[selectedIndex].id
                            renderParentGroupDuties(container)
                        }
                        .setNegativeButton("CANCEL", null)
                        .show()
                }, LinearLayout.LayoutParams(-1, dp(46)))
                students.filter { it.id == selectedStudent.id }.forEachIndexed { index, student ->
                    val groupRef = student.reference.parent.parent ?: return@forEachIndexed
                    groupRef.get().addOnSuccessListener { group ->
                        if (!group.exists() || !student.exists()) return@addOnSuccessListener
                        val groupTitle = group.getString("dutyTitle") ?: group.id
                        val item = card()
                        item.addView(label("${index + 1}. " + (student.getString("studentName") ?: "Student"), 16f, gold, true))
                        item.addView(label(groupTitle + " • " + (student.getString("shiftName") ?: ""), 12f, Color.rgb(6, 59, 37), true))
                        item.addView(label("Assigned driver: " + (group.getString("driverName") ?: "Not assigned"), 12f, Color.rgb(69, 107, 87)))
                        val scheduleTime = student.getString("pickupTime").orEmpty().ifBlank { group.getString("scheduleTime").orEmpty() }
                        item.addView(label("Every day • Pickup: " + scheduleTime + " • " + student.getString("pickupAddress").orEmpty(), 12f, Color.rgb(69, 107, 87)))
                        item.addView(label("Drop: " + student.getString("dropTime").orEmpty() + " • " + student.getString("dropAddress").orEmpty(), 12f, Color.rgb(69, 107, 87)))
                        item.addView(label("Pickup status: " + (student.getString("pickupStatus") ?: "Waiting for pickup"), 12f, gold, true))
                        val pickupStatus = student.getString("pickupStatus").orEmpty()
                        val dropStatus = student.getString("dropStatus").orEmpty()
                        val journeyStep = when {
                            dropStatus.equals("Arrived", true) || dropStatus.equals("Dropped off", true) -> 3
                            pickupStatus.equals("Child onboard", true) || pickupStatus.equals("En Route", true) -> 2
                            pickupStatus.equals("Trip started", true) || pickupStatus.equals("Pickup arrived", true) -> 1
                            else -> 0
                        }
                        val tracker = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER
                        }
                        listOf("Not Started", "Started", "Picked Up", "School").forEachIndexed { step, title ->
                            val chip = TextView(this).apply {
                                text = "${step + 1}. $title"
                                textSize = 9f
                                typeface = Typeface.DEFAULT_BOLD
                                gravity = Gravity.CENTER
                                setTextColor(if (step <= journeyStep) Color.WHITE else ink)
                                setPadding(dp(5), dp(8), dp(5), dp(8))
                                background = GradientDrawable().apply {
                                    setColor(if (step <= journeyStep) Color.rgb(5, 120, 87) else panel)
                                    cornerRadius = dp(10).toFloat()
                                    setStroke(dp(1), if (step <= journeyStep) Color.rgb(5, 120, 87) else Color.rgb(104, 130, 115))
                                }
                            }
                            tracker.addView(chip, LinearLayout.LayoutParams(0, -2, 1f))
                            if (step < 3) tracker.addView(space(3))
                        }
                        item.addView(tracker)
                        val updateFeed = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                        updateFeed.addView(label("SCHOOL GROUP UPDATES", 12f, Color.rgb(4, 120, 87), true))
                        updateFeed.addView(label("Only Admin and the assigned Driver can send updates. Parents can view them here.", 10f, Color.rgb(69, 107, 87)))
                        item.addView(updateFeed)
                        db.collection("dutyHistory").whereEqualTo("parentUid", uid).whereEqualTo("groupKey", groupRef.id).get()
                            .addOnSuccessListener { updates ->
                                val latest = updates.documents.sortedByDescending { it.getTimestamp("eventAt")?.toDate()?.time ?: 0L }.take(5)
                                if (latest.isEmpty()) updateFeed.addView(label("No group updates yet.", 11f, Color.rgb(69, 107, 87)))
                                else latest.forEach { update ->
                                    val message = update.getString("status")?.takeIf { it.isNotBlank() } ?: update.getString("eventType")?.replace("_", " ") ?: "School group update"
                                    val who = if (update.getString("actorRole") == "admin") "Admin" else "Driver"
                                    val whenText = update.getTimestamp("eventAt")?.toDate()?.let { formatIst(it) }.orEmpty()
                                    val bubble = card().apply { setPadding(dp(10), dp(8), dp(10), dp(8)); addView(label(message, 13f, Color.rgb(6, 78, 59), true)); addView(label("$who • $whenText", 9f, Color.rgb(69, 107, 87))) }
                                    updateFeed.addView(bubble)
                                }
                            }

                        item.addView(label("Drop status: " + (student.getString("dropStatus") ?: "Waiting for drop-off"), 12f, gold, true))
                        val delayMinutes = group.getLong("driverDelayMinutes") ?: 0L
                        if (delayMinutes > 0L) {
                            val reason = group.getString("driverDelayReason").orEmpty().ifBlank { "Traffic" }
                            item.addView(label("+${delayMinutes} min • $reason", 12f, Color.rgb(190, 130, 20), true))
                        }
                        item.addView(dutyOutlineButton("TODAY'S TRIP LOG") {
                            val pickupAt = student.getTimestamp("pickupUpdatedAt")?.toDate()?.let { formatIst(it) } ?: "Not recorded"
                            val dropAt = student.getTimestamp("dropUpdatedAt")?.toDate()?.let { formatIst(it) } ?: "Not recorded"
                            val startedAt = group.getTimestamp("groupTripStartedAt")?.toDate()?.let { formatIst(it) } ?: "Not recorded"
                            AlertDialog.Builder(this)
                                .setTitle("Today's Trip Log • ${student.getString("shiftName").orEmpty().ifBlank { "Duty" }}")
                                .setMessage("Trip started: $startedAt\\nPickup update: $pickupAt\\nDrop update: $dropAt")
                                .setPositiveButton("CLOSE", null)
                                .show()
                        }, LinearLayout.LayoutParams(-1, dp(40)))
                        item.addView(dutyOutlineButton("FOLLOW LIVE VEHICLE ON MAP") {
                            showLiveVehicleMap(groupTitle, groupRef)
                        }, LinearLayout.LayoutParams(-1, dp(42)))
                        group.getString("driverPhone")?.takeIf { it.isNotBlank() }?.let { phoneNumber ->
                            item.addView(dutyOutlineButton("CALL DRIVER") { dialPhone(phoneNumber) }, LinearLayout.LayoutParams(-1, dp(40)))
                            item.addView(dutyOutlineButton("WHATSAPP DRIVER") {
                                val childName = student.getString("studentName").orEmpty().ifBlank { "your child" }
                                openWhatsAppMessage(phoneNumber, "Hello, I am the parent of $childName. Could you please share a trip update?")
                            }, LinearLayout.LayoutParams(-1, dp(40)))
                        }
                        list.addView(item)
                        list.addView(space(8))
                    }.addOnFailureListener { e ->
                        toast("Could not load assigned group details: " + e.localizedMessage)
                    }
                }
            }
    }

    private fun renderParentBookingFallback(container: LinearLayout, uid: String) {
        db.collection("bookings").whereEqualTo("parentUid", uid).get()
            .addOnSuccessListener { bookings ->
                val approved = bookings.documents.filter {
                    it.getString("status") == "Approved" && it.getString("groupKey").orEmpty().isNotBlank()
                }
                approved.forEach { booking ->
                    val groupKey = booking.getString("groupKey").orEmpty()
                    val studentId = booking.getString("groupStudentId").orEmpty().ifBlank { booking.id }
                    val groupRef = db.collection("dutyGroupControls").document(groupKey)
                    groupRef.collection("students").document(studentId).get()
                        .addOnSuccessListener { student ->
                            groupRef.get().addOnSuccessListener { group ->
                                if (!student.exists() || !group.exists()) return@addOnSuccessListener
                                val studentName = student.getString("studentName")
                                    ?: booking.getString("passengerName").orEmpty().ifBlank { "Student" }
                                val cardView = card()
                                cardView.addView(label(studentName, 16f, gold, true))
                                cardView.addView(label(
                                    "${group.getString("dutyTitle").orEmpty().ifBlank { groupKey }} • " +
                                        student.getString("shiftName").orEmpty(), 12f, ink, true
                                ))
                                cardView.addView(label("Assigned driver: ${group.getString("driverName").orEmpty().ifBlank { "Not assigned" }}", 12f, ink))
                                cardView.addView(label("Pickup: ${student.getString("pickupTime").orEmpty()} • ${student.getString("pickupStatus").orEmpty().ifBlank { "Assigned" }}", 12f, ink))
                                cardView.addView(label("Drop: ${student.getString("dropTime").orEmpty()} • ${student.getString("dropStatus").orEmpty().ifBlank { "Scheduled" }}", 12f, ink))
                                cardView.addView(dutyOutlineButton("FOLLOW LIVE VEHICLE ON MAP") {
                                    showLiveVehicleMap(group.getString("dutyTitle").orEmpty().ifBlank { groupKey }, groupRef)
                                }, LinearLayout.LayoutParams(-1, dp(42)))
                                group.getString("driverPhone")?.takeIf { it.isNotBlank() }?.let { phone ->
                                    cardView.addView(dutyOutlineButton("CALL DRIVER") { dialPhone(phone) }, LinearLayout.LayoutParams(-1, dp(40)))
                                    cardView.addView(dutyOutlineButton("WHATSAPP DRIVER") {
                                        openWhatsAppMessage(phone, "Hello, I am the parent of $studentName. Could you please share a trip update?")
                                    }, LinearLayout.LayoutParams(-1, dp(40)))
                                }
                                container.addView(cardView)
                            }
                        }
                }
            }
            .addOnFailureListener { error ->
                android.util.Log.e("ZCAB_PARENT", "Approved parent bookings could not load", error)
            }
    }

    private fun listenForParentGroupNotices() {
        parentNoticeListener?.remove()
        val uid = auth.currentUser?.uid ?: return
        var lastNoticeErrorText: String? = null
        parentNoticeListener = db.collectionGroup("students")
            .whereEqualTo("parentUid", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("ZCAB_NOTICE", "Parent notice listener failed", error)
                    val errorText = error.localizedMessage ?: error.message ?: "Unknown error"
                    if (errorText != lastNoticeErrorText) {
                        lastNoticeErrorText = errorText
                        toast("Updates are taking a moment to load. Please retry.")
                    }
                    return@addSnapshotListener
                }
                lastNoticeErrorText = null
                if (snapshot == null) return@addSnapshotListener
                snapshot.documentChanges.forEach { change ->
                    val doc = change.document
                    val pickup = doc.getString("pickupStatus") ?: "Waiting for pickup"
                    val drop = doc.getString("dropStatus") ?: "Waiting for drop-off"
                    val pickupAt = doc.getTimestamp("pickupUpdatedAt")?.toDate()?.time ?: 0L
                    val dropAt = doc.getTimestamp("dropUpdatedAt")?.toDate()?.time ?: 0L
                    val updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                    val latestAt = maxOf(pickupAt, dropAt, updatedAt)
                    var changedAt = 0L
                    val event = when (change.type) {
                        com.google.firebase.firestore.DocumentChange.Type.MODIFIED -> {
                            changedAt = maxOf(pickupAt, dropAt)
                            when {
                                pickupAt > dropAt -> when {
                                    pickup.equals("Trip started", true) -> "trip started"
                                    pickup.equals("En Route", true) -> "child is en route to destination"
                                    pickup.equals("Child onboard", true) -> "child onboard"
                                    pickup.equals("Pickup arrived", true) -> "driver arrived at pickup"
                                    else -> null
                                }
                                dropAt > 0L -> when {
                                    drop.equals("Reached Home", true) -> "home reached"
                                    drop.equals("Arrived", true) || drop.equals("Dropped off", true) -> "school/destination reached"
                                    else -> null
                                }
                                else -> null
                            }
                        }
                        com.google.firebase.firestore.DocumentChange.Type.ADDED -> {
                            if (latestAt == 0L || System.currentTimeMillis() - latestAt > 15 * 60 * 1000L) {
                                return@forEach
                            }
                            changedAt = latestAt
                            if (pickupAt >= dropAt) {
                                when {
                                    pickup.equals("Trip started", true) -> "trip started"
                                    pickup.equals("En Route", true) -> "child is en route to destination"
                                    pickup.equals("Child onboard", true) -> "child onboard"
                                    pickup.equals("Pickup arrived", true) -> "driver arrived at pickup"
                                    else -> null
                                }
                            } else {
                                when {
                                    drop.equals("Reached Home", true) -> "home reached"
                                    drop.equals("Arrived", true) || drop.equals("Dropped off", true) -> "school/destination reached"
                                    else -> null
                                }
                            }
                        }
                        else -> null
                    } ?: return@forEach
                    val child = doc.getString("studentName") ?: "Your child"
                    val key = doc.reference.path + "|" + changedAt + "|" + event
                    if (!seenGroupNotices.add(key)) return@forEach
                    showChildStatusNotification(child, event)
                    toast("$child — $event")
                }
            }
    }
    private fun showChildStatusNotification(childName: String, status: String) {
        val channelId = "zcab_child_trip_updates_v2"
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(
                channelId, "Child trip updates", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Pickup, trip start, and arrival updates from Z-CAB drivers."
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 250L, 150L, 250L)
            })
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), APP_PERMISSION_REQUEST)
            toast("Allow notifications to receive child trip updates.")
            return
        }
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        } else {
            android.app.PendingIntent.FLAG_UPDATE_CURRENT
        }
        val contentIntent = android.app.PendingIntent.getActivity(
            this,
            (childName + status).hashCode(),
            openIntent,
            pendingFlags
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Z-CAB • Child trip update")
            .setContentText("$childName — $status")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$childName — $status"))
            .setContentIntent(contentIntent)
            .setColor(Color.rgb(46, 160, 92))
            .setColorized(true)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()
        try { manager.notify((childName + status).hashCode(), notification) }
        catch (_: SecurityException) { toast("Allow notifications in Android Settings to receive trip alerts.") }
    }

    private fun logDutyHistory(
        groupKey: String,
        eventType: String,
        studentRef: com.google.firebase.firestore.DocumentReference? = null,
        status: String = "",
        locationType: String = ""
    ) {
        val actorUid = auth.currentUser?.uid ?: return
        val groupRef = db.collection("dutyGroupControls").document(groupKey)
        groupRef.get().addOnSuccessListener { group ->
            val groupTitle = group.getString("dutyTitle") ?: groupKey
            val eventMinute = System.currentTimeMillis() / 60000L
            val studentIdPart = studentRef?.id ?: "group"
            val stableId = (groupKey + "_" + eventType + "_" + actorUid + "_" + studentIdPart + "_" + eventMinute)
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
            val eventRef = db.collection("dutyHistory").document(stableId)
            val base = hashMapOf<String, Any>(
                "groupKey" to groupKey, "groupTitle" to groupTitle, "eventType" to eventType,
                "status" to status, "driverUid" to group.getString("driverUid").orEmpty(),
                "driverName" to group.getString("driverName").orEmpty(), "actorUid" to actorUid,
                "actorRole" to currentRole, "eventAt" to Timestamp.now(), "locationType" to locationType,
                "eventLatitude" to (group.getDouble("driverLat") ?: 0.0),
                "eventLongitude" to (group.getDouble("driverLng") ?: 0.0),
                "driverSpeedKmh" to (group.getDouble("driverSpeedKmh") ?: 0.0),
                "gpsUpdatedAt" to (group.getTimestamp("groupLocationUpdatedAt") ?: group.getTimestamp("locationUpdatedAt") ?: Timestamp.now())
            )
            fun saveEvent() {
                eventRef.set(base).addOnFailureListener { e -> toast("History sync failed: " + e.localizedMessage) }
            }
            if (studentRef == null) saveEvent()
            else studentRef.get().addOnSuccessListener { student ->
                base["studentId"] = student.id
                base["studentName"] = student.getString("studentName").orEmpty()
                base["parentName"] = student.getString("parentName").orEmpty()
                base["parentPhone"] = student.getString("parentPhone").orEmpty()
                base["parentUid"] = student.getString("parentUid").orEmpty()
                base["attendanceStatus"] = student.getString("attendanceStatus").orEmpty()
                base["pickupStatus"] = student.getString("pickupStatus").orEmpty()
                base["dropStatus"] = student.getString("dropStatus").orEmpty()
                base["pickupAddress"] = student.getString("pickupAddress").orEmpty()
                base["dropAddress"] = student.getString("dropAddress").orEmpty()
                base["pickupMapUrl"] = student.getString("pickupMapUrl").orEmpty()
                base["dropMapUrl"] = student.getString("dropMapUrl").orEmpty()
                base["pickupTime"] = student.getString("pickupTime").orEmpty()
                base["dropTime"] = student.getString("dropTime").orEmpty()
                base["pickupUpdatedAt"] = student.getTimestamp("pickupUpdatedAt") ?: Timestamp.now()
                base["dropUpdatedAt"] = student.getTimestamp("dropUpdatedAt") ?: Timestamp.now()
                saveEvent()
            }.addOnFailureListener { e -> toast("Student history lookup failed: " + e.localizedMessage) }
        }.addOnFailureListener { e -> toast("Duty history group lookup failed: " + e.localizedMessage) }
    }
    private fun renderDutyHistory() {
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Duty History"
        dutyHistoryListener?.remove()
        dutyHistoryListener = null
        renderShell("DUTY HISTORY & BACKUP", "Student pickup, drop-off, attendance, driver assignment and cloud backup.", true)
        body.addView(label("LIVE CLOUD SYNC", 13f, Color.rgb(22, 132, 76), true))
        body.addView(label("Admin, Driver and Parent data uses the same Firestore records. History entries sync to this page when the device is online.", 11f, Color.rgb(69, 107, 87)))
        body.addView(button("↻ REFRESH DUTY HISTORY").apply { setOnClickListener { renderDutyHistory() } },
            LinearLayout.LayoutParams(-1, dp(40)))
        body.addView(space(8))
        body.addView(button("CREATE CLOUD BACKUP NOW").apply {
            setOnClickListener { createDutyCloudBackup(this) }
        }, LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(space(6))
        body.addView(label("RECENT CLOUD BACKUPS", 13f, Color.rgb(22, 132, 76), true))
        val backupList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(backupList)
        db.collection("dutyBackups").orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(10)
            .get().addOnSuccessListener { backups ->
                backupList.removeAllViews()
                if (backups.isEmpty) backupList.addView(empty("No cloud backups created yet."))
                backups.documents.forEach { backup ->
                    val created = backup.getTimestamp("createdAt")?.toDate()?.let {
                        java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(it)
                    } ?: "Date unavailable"
                    backupList.addView(label("Backup • $created • ${backup.getString("status") ?: "saved"}", 10f, Color.rgb(69, 107, 87), true))
                }
            }.addOnFailureListener { e -> backupList.addView(empty("Backup list unavailable: " + e.localizedMessage)) }
        body.addView(space(10))
        body.addView(label("STUDENT & DUTY EVENT HISTORY", 14f, Color.rgb(22, 132, 76), true))
        val historyList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(historyList)
        dutyHistoryListener = db.collection("dutyHistory")
            .orderBy("eventAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(250)
            .addSnapshotListener { snapshot, error ->
                historyList.removeAllViews()
                if (error != null) {
                    historyList.addView(empty("History sync unavailable: " + error.localizedMessage))
                    return@addSnapshotListener
                }
                if (snapshot == null || snapshot.isEmpty) {
                    historyList.addView(empty("No recorded events yet. New pickup, drop, attendance and assignment updates will appear here."))
                } else snapshot.documents.forEach { event ->
                    val item = card().apply { setPadding(dp(10), dp(8), dp(10), dp(8)) }
                    item.addView(label(event.getString("studentName")?.takeIf { it.isNotBlank() } ?: event.getString("groupTitle") ?: "Duty event", 13f, Color.rgb(22, 132, 76), true))
                    item.addView(label((event.getString("eventType") ?: "UPDATE").replace('_', ' ') + " • " + event.getString("status").orEmpty(), 11f, Color.rgb(6, 59, 37), true))
                    item.addView(label("Group: " + event.getString("groupTitle").orEmpty() + " • Driver: " + event.getString("driverName").orEmpty(), 10f, Color.rgb(69, 107, 87)))
                    if (event.getString("pickupAddress").orEmpty().isNotBlank())
                        item.addView(label("Pickup: " + event.getString("pickupTime").orEmpty() + " • " + event.getString("pickupAddress").orEmpty(), 10f, Color.rgb(69, 107, 87)))
                    if (event.getString("dropAddress").orEmpty().isNotBlank())
                        item.addView(label("Drop: " + event.getString("dropTime").orEmpty() + " • " + event.getString("dropAddress").orEmpty(), 10f, Color.rgb(69, 107, 87)))
                    val whenAt = event.getTimestamp("eventAt")?.toDate()?.let { java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(it) } ?: "Time unavailable"
                    item.addView(label("Updated: $whenAt", 10f, Color.rgb(69, 107, 87)))
                    val eventLat = event.getDouble("eventLatitude") ?: 0.0
                    val eventLng = event.getDouble("eventLongitude") ?: 0.0
                    if (eventLat != 0.0 || eventLng != 0.0) {
                        item.addView(label("Last GPS at event: %.5f, %.5f".format(Locale.US, eventLat, eventLng), 10f, Color.rgb(69, 107, 87)))
                    }
                    historyList.addView(item)
                    historyList.addView(space(5))
                }
            }
        body.addView(space(12))
        body.addView(button("BACK TO ADMIN DASHBOARD").apply { setOnClickListener { renderAdmin() } },
            LinearLayout.LayoutParams(-1, dp(44)))
    }

    private fun createDutyCloudBackup(button: android.widget.Button) {
        if (currentRole != "admin") { toast("Admin access required."); return }
        button.isEnabled = false
        button.text = "BACKING UP DUTY DATA…"
        val backupRef = db.collection("dutyBackups").document()
        val groupKeys = listOf(
            "anjuman_school_morning", "anjuman_school_afternoon",
            "siet_college_morning", "siet_college_afternoon",
            "ahi_academy_morning", "ahi_academy_afternoon",
            "al_hira_model_school_morning", "al_hira_model_school_afternoon"
        )
        val groupRows = mutableListOf<Map<String, Any>>()
        val studentRows = mutableListOf<Map<String, Any>>()
        fun loadGroup(index: Int) {
            if (index >= groupKeys.size) {
                val metadata = mapOf(
                    "createdAt" to Timestamp.now(),
                    "createdBy" to (auth.currentUser?.uid ?: ""),
                    "groupCount" to groupRows.size,
                    "studentCount" to studentRows.size,
                    "backupType" to "Z-CAB duty groups, students and event history",
                    "status" to "collecting_history"
                )
                backupRef.set(metadata).addOnSuccessListener {
                    val groupBatch = db.batch()
                    groupRows.forEachIndexed { i, row -> groupBatch.set(backupRef.collection("groups").document("group_$i"), row) }
                    val studentBatch = db.batch()
                    studentRows.forEachIndexed { i, row -> studentBatch.set(backupRef.collection("students").document("student_$i"), row) }
                    groupBatch.commit().addOnSuccessListener {
                        studentBatch.commit().addOnSuccessListener {
                            db.collection("dutyHistory").get().addOnSuccessListener { history ->
                                val docs = history.documents
                                fun writeHistoryChunk(start: Int) {
                                    if (start >= docs.size) {
                                        backupRef.update(mapOf("historyCount" to docs.size, "status" to "complete", "completedAt" to Timestamp.now()))
                                            .addOnSuccessListener {
                                                button.isEnabled = true
                                                button.text = "CREATE CLOUD BACKUP NOW"
                                                toast("Backup complete: ${groupRows.size} groups, ${studentRows.size} students, ${docs.size} history events.")
                                            }.addOnFailureListener { e -> backupFailed(button, e.localizedMessage) }
                                        return
                                    }
                                    val batch = db.batch()
                                    docs.drop(start).take(400).forEach { event ->
                                        batch.set(backupRef.collection("history").document(event.id),
                                            mapOf("sourceId" to event.id, "data" to (event.data ?: emptyMap<String, Any>())))
                                    }
                                    batch.commit().addOnSuccessListener { writeHistoryChunk(start + 400) }
                                        .addOnFailureListener { e -> backupFailed(button, e.localizedMessage) }
                                }
                                writeHistoryChunk(0)
                            }.addOnFailureListener { e -> backupFailed(button, e.localizedMessage) }
                        }.addOnFailureListener { e -> backupFailed(button, e.localizedMessage) }
                    }.addOnFailureListener { e -> backupFailed(button, e.localizedMessage) }
                }.addOnFailureListener { e -> backupFailed(button, e.localizedMessage) }
                return
            }
            val key = groupKeys[index]
            db.collection("dutyGroupControls").document(key).get().addOnSuccessListener { group ->
                if (group.exists()) {
                    groupRows.add((group.data ?: emptyMap<String, Any>()) + mapOf("sourceId" to key))
                    group.reference.collection("students").get().addOnSuccessListener { students ->
                        students.documents.forEach { student ->
                            studentRows.add((student.data ?: emptyMap<String, Any>()) + mapOf("sourceId" to student.id, "groupKey" to key))
                        }
                        loadGroup(index + 1)
                    }.addOnFailureListener { e -> backupFailed(button, e.localizedMessage) }
                } else loadGroup(index + 1)
            }.addOnFailureListener { e -> backupFailed(button, e.localizedMessage) }
        }
        loadGroup(0)
    }

    private fun backupFailed(button: android.widget.Button, message: String?) {
        button.isEnabled = true
        button.text = "CREATE CLOUD BACKUP NOW"
        toast("Backup failed: " + (message ?: "Unknown error"))
    }

    private fun renderParent() {
        currentWorkspace = "Parent"
        listenForParentGroupNotices()
        renderShell("Parent workspace", "Your child's assigned journeys and group duty updates.", true)
        body.addView(label("INDIVIDUAL JOURNEYS", 15f, gold, true))
        val trips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(trips)
        listenTrips(trips, "parent")
        body.addView(space(16))
        body.addView(button("LIVE VEHICLE MAP • MY CHILDREN").apply { setOnClickListener { renderParentLiveGroupPicker() } }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(8))
        body.addView(dutyOutlineButton("CALL Z-CAB ADMIN SUPPORT") { dialPhone("9940071351") }, LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(space(8))
        val groups = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(groups)
        renderParentGroupDuties(groups)
    }

    private fun renderDriver() {
        currentWorkspace = "Driver"
        tripListener?.remove()
        val root = ScrollView(this).apply {
            isFillViewport = false
            setBackgroundColor(this@MainActivity.background)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(this@MainActivity.background)
            setPadding(0, 0, 0, dp(104))
        }
        root.addView(content, android.view.ViewGroup.LayoutParams(-1, -2))
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(view.paddingLeft, systemBars.top, view.paddingRight, systemBars.bottom)
            windowInsets
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(14), dp(10))
        }
        val driverLogo = android.widget.ImageView(this).apply {
            setImageResource(if (composeNightMode) R.drawable.zcab_logo_night else R.drawable.zcab_logo)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            contentDescription = "Z-CAB crown logo"
        }
        header.addView(driverLogo, LinearLayout.LayoutParams(dp(52), dp(52)))
        header.addView(space(8))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("Z-CAB DRIVER DUTY", 18f, gold, true))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(space(6))
        header.addView(button("🔔").apply { setOnClickListener { toast("No new duty notifications.") } })
        content.addView(header)
        // Re-apply safe-area padding after the driver screen is attached.
        ViewCompat.requestApplyInsets(root)

        val driverIdentity = card()
        driverIdentity.addView(label("DRIVER WORKSPACE", 13f, gold, true))
        driverIdentity.addView(label(currentName.ifBlank { "Driver" }, 21f, if (composeNightMode) Color.WHITE else Color.rgb(6, 59, 37), true))
        driverIdentity.addView(label("Driver ID: " + currentDriverId.ifBlank { "—" }, 12f, Color.rgb(69, 107, 87)))
        val dutyStatusBanner = label("●  LOADING DUTY STATUS", 14f, Color.rgb(69, 107, 87), true)
        driverIdentity.addView(space(6))
        driverIdentity.addView(dutyStatusBanner)
        content.addView(driverIdentity, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(14), dp(4), dp(14), dp(8))
        })

        // Keep the same four destinations available from the dedicated Driver screen.
        addHamburgerMenu(content)
        addThemeSwitchRow(content) { renderDriver() }

        var dutyOn = false
        val dutyPanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
        }
        val dutyText = label("DUTY OFF", 15f, gold, true)
        dutyPanel.addView(dutyText, LinearLayout.LayoutParams(0, -2, 1f))
        val dutyToggle = button("OFF  ○").apply { textSize = 14f; backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(120, 128, 134)) }
        dutyPanel.addView(dutyToggle, LinearLayout.LayoutParams(dp(126), dp(48)))
        content.addView(dutyPanel)

        val assignedDutyPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        renderAssignedDutyGroups(assignedDutyPanel, onlyCurrentDriver = true, showHeading = true)
        content.addView(assignedDutyPanel, LinearLayout.LayoutParams(-1, -2))

        val mapFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(if (composeNightMode) Color.rgb(23, 37, 30) else Color.rgb(236, 253, 245))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(167, 243, 208))
            }
            setPadding(dp(16), dp(20), dp(16), dp(20))
        }
        mapFrame.addView(label("LIVE DRIVER LOCATION", 13f, gold, true).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(label("●  YOUR LOCATION", 19f, if (composeNightMode) Color.WHITE else ink, true).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(label("Open your location in Google Maps.", 12f, if (composeNightMode) Color.rgb(190, 205, 196) else Color.rgb(35, 70, 52)).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(button("◎  OPEN IN GOOGLE MAPS").apply { setOnClickListener { openDriverMap() } },
            LinearLayout.LayoutParams(-1, dp(48)))
        mapFrame.addView(space(6))
        mapFrame.addView(button("START / VIEW LIVE GROUP VEHICLE").apply { textSize = 12f; isAllCaps = false; setOnClickListener { openDriverLiveMapPicker() } },
            LinearLayout.LayoutParams(-1, dp(54)))
        mapFrame.minimumHeight = dp(250)
        content.addView(mapFrame, LinearLayout.LayoutParams(-1, -2))

        val quick = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        quick.addView(button("⌃  HOME").apply { setOnClickListener { renderHome() } },
            LinearLayout.LayoutParams(0, dp(48), 1f))
        quick.addView(space(8))
        quick.addView(button("HELP • WHATSAPP").apply {
            setOnClickListener { openAdminWhatsApp() }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        content.addView(quick)
        content.addView(button("♛  SUBSCRIPTION PLANS  ›").apply {
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle("Subscription Plans")
                    .setMessage("Ride at 0% commission. Contact Z-CAB administration for available plans.")
                    .setPositiveButton("OK", null).show()
            }
        }, LinearLayout.LayoutParams(-1, dp(58)))

        if (currentRole != "admin") {
            val nav = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(4), dp(8), dp(4), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), Color.rgb(167, 243, 208))
                }
            }
            listOf("HOME", "DRIVER", "STUDENT DUTY").forEach { item ->
                nav.addView(button(item).apply {
                    textSize = 10f
                    setOnClickListener {
                        when (item) {
                            "HOME" -> renderHome()
                            "DRIVER" -> renderDriver()
                            "STUDENT DUTY" -> showDriverTrips()
                        }
                    }
                }, LinearLayout.LayoutParams(0, dp(48), 1f))
            }
            content.addView(nav)
        }
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        applySystemBarTheme()

        fun paintDuty() {
            dutyText.text = if (dutyOn) "DUTY ON" else "DUTY OFF"
            dutyText.setTextColor(if (dutyOn) Color.rgb(80, 210, 130) else gold)
            dutyStatusBanner.text = if (dutyOn) "●  DUTY ON" else "○  DUTY OFF"
            dutyStatusBanner.setTextColor(if (dutyOn) Color.rgb(80, 210, 130) else gold)
            dutyToggle.text = if (dutyOn) "ON  ●" else "OFF  ○"
            dutyToggle.backgroundTintList = android.content.res.ColorStateList.valueOf(if (dutyOn) Color.rgb(5, 150, 105) else Color.rgb(120, 128, 134))
        }
        dutyToggle.setOnClickListener {
            val next = !dutyOn
            val uid = auth.currentUser?.uid ?: return@setOnClickListener
            dutyToggle.isEnabled = false
            db.collection("users").document(uid).update(
                mapOf("dutyStatus" to if (next) "on" else "off", "dutyUpdatedAt" to Timestamp.now())
            ).addOnSuccessListener {
                dutyOn = next
                paintDuty()
                dutyToggle.isEnabled = true
                if (!next) stopAllDriverGps()
                toast(if (next) "Duty switched ON" else "Duty switched OFF; GPS tracking stopped")
            }.addOnFailureListener { error ->
                dutyToggle.isEnabled = true
                toast("Could not update duty: ${error.localizedMessage}")
            }
        }
        usersListener?.remove()
        auth.currentUser?.uid?.let { uid ->
            usersListener = db.collection("users").document(uid).addSnapshotListener { doc, error ->
                if (error == null && doc != null) {
                    dutyOn = doc.getString("dutyStatus") == "on"
                    paintDuty()
                }
            }
        }
    }

    private fun stopAllDriverGps() {
        val uid = auth.currentUser?.uid ?: return
        db.collection("dutyGroupControls").whereEqualTo("driverUid", uid).get().addOnSuccessListener { groups ->
            groups.documents.filter { it.getBoolean("groupTripActive") == true }.forEach { group ->
                group.reference.update(mapOf("groupTripActive" to false, "groupTripUpdatedAt" to Timestamp.now()))
            }
        }
        db.collection("trips").whereEqualTo("driverUid", uid).get()
            .addOnSuccessListener { snapshot ->
                snapshot.documents.filter { it.getLong("step") in listOf(1L, 2L) }.forEach { trip ->
                    stopGpsService(trip.id)
                    trip.reference.update(
                        mapOf("isTrackingLive" to false, "locationUpdatedAt" to Timestamp.now())
                    )
                }
            }
            .addOnFailureListener { error ->
                toast("Duty is OFF, but active trip GPS cleanup needs retry: ${error.localizedMessage}")
            }
    }

    private fun openDriverMap() {
        val uri = android.net.Uri.parse("google.navigation:q=Current+Location")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps"))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps")))
            } catch (_: Exception) {
                toast("Google Maps is not available on this device.")
            }
        }
    }

    private fun showDriverTrips() {
        currentWorkspace = "Driver"
        renderShell("Driver trips", "Your assigned trips and group duty checkpoints.", true)
        body.addView(label("INDIVIDUAL TRIPS", 15f, gold, true))
        val trips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(trips)
        listenTrips(trips, "driver")
        body.addView(space(16))
        body.addView(label("ASSIGNED GROUP DUTIES", 15f, gold, true))
        val groups = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(groups)
        renderAssignedDutyGroups(groups)
    }

    private fun listenTrips(container: LinearLayout, role: String) {
        tripListener?.remove()
        val uid = auth.currentUser?.uid ?: return
        var query: Query = db.collection("trips")
        if (role == "driver") query = query.whereEqualTo("driverUid", uid)
        if (role == "parent") query = query.whereEqualTo("parentUid", uid)
        query = query.orderBy("createdAt", Query.Direction.DESCENDING)
        container.addView(label("Loading cloud trips…", 13f, Color.rgb(69, 107, 87)))
        tripListener = query.addSnapshotListener { snapshot, error ->
            container.removeAllViews()
            if (error != null) {
                container.addView(empty("Unable to load cloud trips: ${error.localizedMessage}"))
                return@addSnapshotListener
            }
            val docs = snapshot?.documents.orEmpty()
            if (docs.isEmpty()) {
                container.addView(empty(if (role == "parent") "No journeys are linked to your account yet." else "No cloud trips assigned yet."))
                return@addSnapshotListener
            }
            docs.forEach { doc ->
                val item = card()
                val childName = doc.getString("child") ?: "Passenger"
                item.addView(label(childName, 18f, gold, true))
                item.addView(label(doc.getString("route") ?: "", 14f, Color.rgb(6, 59, 37)))
                item.addView(label("Pickup: ${doc.getString("pickup") ?: "Not set"}", 12f, Color.rgb(69, 107, 87)))
                doc.getString("drop")?.takeIf { it.isNotBlank() }?.let { item.addView(label("Drop: $it", 12f, Color.rgb(69, 107, 87))) }
                val tripTimes = listOfNotNull(
                    doc.getString("pickupTime")?.takeIf { it.isNotBlank() }?.let { "Pickup time: $it" },
                    doc.getString("dropTime")?.takeIf { it.isNotBlank() }?.let { "Drop time: $it" }
                ).joinToString(" • ")
                if (tripTimes.isNotBlank()) item.addView(label(tripTimes, 11f, Color.rgb(69, 107, 87)))
                if (role != "parent") item.addView(label("Driver: ${doc.getString("driverName") ?: ""}", 12f, Color.rgb(69, 107, 87)))
                item.addView(label("Status: ${doc.getString("status") ?: "Assigned"}", 14f, Color.rgb(6, 59, 37), true))
                item.addView(label(doc.getString("update") ?: "", 12f, Color.rgb(69, 107, 87)))
                val journeyStep = (doc.getLong("step") ?: 0L).toInt().coerceIn(0, 4)
                val checkpoints = listOf("Pickup started", "Child onboard", "Reached destination", "Trip completed")
                item.addView(space(8))
                item.addView(label("JOURNEY TIMELINE", 11f, gold, true))
                checkpoints.forEachIndexed { index, checkpoint ->
                    val complete = index < journeyStep
                    item.addView(label("${if (complete) "✓" else "○"}  $checkpoint", 12f, if (complete) gold else Color.rgb(105, 119, 110), complete))
                }
                if (role == "parent") {
                    item.addView(dutyOutlineButton("FOLLOW LIVE VEHICLE ON MAP") { showLiveVehicleMap(childName, doc.reference) }, LinearLayout.LayoutParams(-1, dp(42)))
                    val lat = doc.getDouble("driverLat")
                    val lng = doc.getDouble("driverLng")
                    val speed = doc.getDouble("driverSpeedKmh") ?: 0.0
                    val trackingFlag = doc.getBoolean("isTrackingLive") == true
                    val locationTime = doc.getTimestamp("locationUpdatedAt")?.toDate()
                    val locationAgeMs = locationTime?.let { (System.currentTimeMillis() - it.time).coerceAtLeast(0L) }
                    val isFresh = locationAgeMs != null && locationAgeMs <= 60_000L
                    val completed = journeyStep >= 4 || doc.getString("status") == "Completed"
                    item.addView(space(8))
                    when {
                        completed -> item.addView(label("TRIP COMPLETED • GPS SHARING STOPPED", 12f, gold, true))
                        trackingFlag && isFresh -> item.addView(label("GPS LIVE • ${"%.1f".format(Locale.ENGLISH, speed)} km/h", 13f, gold, true))
                        lat != null && lng != null -> item.addView(label("Driver is off duty. Live location appears once the trip starts.", 12f, Color.rgb(69, 107, 87), true))
                        else -> item.addView(label("Waiting for driver GPS signal…", 12f, Color.rgb(69, 107, 87)))
                    }
                    if (locationTime != null) item.addView(label("Last GPS update: ${formatIst(locationTime)}", 11f, Color.rgb(69, 107, 87)))
                    if (lat != null && lng != null) {
                        item.addView(label("Coordinates: ${"%.5f".format(Locale.ENGLISH, lat)}, ${"%.5f".format(Locale.ENGLISH, lng)}", 12f, Color.rgb(69, 107, 87)))
                        item.addView(button("OPEN VEHICLE LOCATION IN MAPS").apply {
                            setOnClickListener {
                                val uri = android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=$lat,$lng")
                                try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                catch (_: Exception) { toast("No map application is available.") }
                            }
                        })
                    }
                }
                if (role == "admin") {
                    item.addView(space(8))
                    item.addView(button("EDIT TRIP DETAILS").apply {
                        setOnClickListener {
                            showEditTripDialog(
                                tripId = doc.id,
                                currentChild = childName,
                                currentRoute = doc.getString("route") ?: "",
                                currentPickup = doc.getString("pickup") ?: ""
                            )
                        }
                    })
                    item.addView(space(6))
                    item.addView(button("DELETE CLOUD TRIP").apply {
                        setOnClickListener {
                            db.collection("trips").document(doc.id).delete()
                                .addOnSuccessListener { toast("Cloud trip deleted") }
                                .addOnFailureListener { e -> toast("Delete failed: ${e.localizedMessage}") }
                        }
                    })
                }
                if (role == "driver") {
                    val step = journeyStep
                    val captions = listOf("START PICKUP", "CHILD ONBOARD", "REACHED DESTINATION", "COMPLETE TRIP")
                    val statuses = listOf("Pickup started", "Child onboard", "Reached destination", "Completed")
                    val messages = listOf("Pickup started", "Child onboard", "Reached destination", "Trip completed")
                    if (step < captions.size) {
                        item.addView(space(8))
                        item.addView(button(captions[step]).apply {
                            setOnClickListener {
                                val update = mutableMapOf<String, Any>(
                                    "step" to step + 1,
                                    "status" to statuses[step],
                                    "update" to "${messages[step]} • ${now()}",
                                    "updatedAt" to Timestamp.now()
                                )
                                if (step == 2) update["isTrackingLive"] = false
                                db.collection("trips").document(doc.id).update(update)
                                    .addOnSuccessListener {
                                        if (step == 0) requestGpsForTrip(doc.id, childName)
                                        if (step == 2) stopGpsService(doc.id)
                                        toast("Journey update synced")
                                    }
                                    .addOnFailureListener { e -> toast("Update failed: ${e.localizedMessage}") }
                            }
                        }, LinearLayout.LayoutParams(-1, dp(46)))
                    } else item.addView(label("Trip completed.", 13f, gold, true))
                }
                container.addView(item); container.addView(space(10))
            }
        }
    }

    private fun input(hintText: String) = EditText(this).apply {
        hint = hintText
        setHintTextColor(if (composeNightMode) Color.rgb(166, 190, 176) else Color.rgb(91, 125, 105))
        setTextColor(ink)
        textSize = 15f
        setSingleLine(true)
        minHeight = dp(50)
        setPadding(dp(16), dp(12), dp(16), dp(12))
        // Keep the focused field visible above the Android keyboard inside the shell ScrollView.
        onFocusChangeListener = View.OnFocusChangeListener { view, hasFocus ->
            if (hasFocus) view.post {
                view.requestRectangleOnScreen(android.graphics.Rect(0, 0, view.width, view.height), true)
            }
        }
        background = GradientDrawable().apply {
            setColor(panel)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(167, 243, 208))
        }
    }

    private fun button(textValue: String) = Button(this).apply {
        text = textValue
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(gold)
            cornerRadius = dp(16).toFloat()
        }
        isAllCaps = false
        minHeight = dp(50)
        minimumHeight = dp(50)
        isHapticFeedbackEnabled = true
        stateListAnimator = null
        elevation = dp(2).toFloat()
        setPadding(dp(16), dp(8), dp(16), dp(8))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = GradientDrawable().apply {
            setColor(panel)
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), if (composeNightMode) Color.rgb(49, 83, 66) else Color.rgb(167, 243, 208))
        }
        elevation = dp(3).toFloat()
    }

    private fun empty(message: String) = label(message, 13f, Color.rgb(69, 107, 87))
    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size + 1.5f
        setTextColor(color)
        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        includeFontPadding = true
    }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    // Display all journey event times in India Standard Time regardless of device timezone.
    private fun now(): String = SimpleDateFormat("hh:mm a", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }.format(Date())

    private fun formatIst(date: Date): String = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }.format(date)
    // Use a compact green in-app popup so important status messages are easy to notice.
    private fun toast(message: String) {
        if (isFinishing || isDestroyed) return
        val popup = Dialog(this)
        val textView = TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(14), dp(20), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.rgb(0, 190, 82))
                cornerRadius = dp(14).toFloat()
            }
            elevation = dp(8).toFloat()
        }
        popup.setContentView(textView)
        popup.setCancelable(false)
        popup.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0f)
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            setLayout(
                (resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(240)),
                android.view.WindowManager.LayoutParams.WRAP_CONTENT
            )
            attributes = attributes.apply { y = dp(34) }
        }
        popup.show()
        popup.window?.setBackgroundDrawableResource(android.R.color.transparent)
        popup.window?.setLayout(
            (resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(240)),
            android.view.WindowManager.LayoutParams.WRAP_CONTENT
        )
        Handler(Looper.getMainLooper()).postDelayed({
            if (popup.isShowing) popup.dismiss()
        }, 2200L)
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
