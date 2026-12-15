package com.zcab.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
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
    private val gold = Color.rgb(212, 175, 55)
    private val background = Color.rgb(13, 13, 15)
    private val panel = Color.rgb(29, 29, 33)
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private lateinit var body: LinearLayout
    private var currentWorkspace: String? = null
    private var currentRole = "pending"
    private var currentName = ""
    private var composeUsers by mutableStateOf<List<ZCabUserItem>>(emptyList())
    private var composeTrips by mutableStateOf<List<ZCabTripItem>>(emptyList())
    private var composeDutyOn by mutableStateOf(false)
    private var tripListener: ListenerRegistration? = null
    private var usersListener: ListenerRegistration? = null
    private var approvalsListener: ListenerRegistration? = null
    private var pendingGpsTripId: String? = null
    private var pendingGpsStudentName: String = ""
    private var pendingScheduleId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(background)
        )
        val user = auth.currentUser
        if (user == null) renderAuth() else loadProfile(user.uid)
    }

    companion object { private const val GPS_PERMISSION_REQUEST = 731 }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == GPS_PERMISSION_REQUEST) {
            val granted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            val id = pendingGpsTripId
            val scheduleId = pendingScheduleId
            if (granted && !scheduleId.isNullOrBlank()) startScheduleGpsService(scheduleId, pendingGpsStudentName)
            else if (granted && !id.isNullOrBlank()) startGpsService(id, pendingGpsStudentName)
            else toast("Location permission denied. Live GPS is not shared.")
            pendingGpsTripId = null
            pendingScheduleId = null
            pendingGpsStudentName = ""
        }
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

    private fun stopGpsService(tripId: String) {
        val intent = Intent(this, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_STOP
            putExtra(LocationTrackingService.EXTRA_TRIP_ID, tripId)
        }
        try { startService(intent) } catch (_: Exception) { }
    }
    override fun onDestroy() {
        tripListener?.remove()
        usersListener?.remove()
        approvalsListener?.remove()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (currentWorkspace != null) renderHome() else super.onBackPressed()
    }

    private fun renderAuth(message: String = "") {
        currentWorkspace = null
        renderShell("Secure sign in", "Z-CAB account access • Admin, Parent and Driver", false)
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
                auth.signInWithEmailAndPassword(e, p).addOnCompleteListener { task ->
                    login.isEnabled = true
                    if (task.isSuccessful) auth.currentUser?.uid?.let { loadProfile(it) }
                    else toast(task.exception?.localizedMessage ?: "Sign in failed")
                }
            }
        }
        body.addView(login, LinearLayout.LayoutParams(-1, dp(52)))
        body.addView(space(10))
        val register = button("CREATE ACCOUNT")
        register.setOnClickListener { renderRegistration() }
        body.addView(register, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(space(18))
        body.addView(label("New accounts remain PENDING until an administrator assigns a role.", 12f, Color.LTGRAY))
    }

    private fun renderRegistration() {
        renderShell("Create account", "Register with your email. Admin approval is required.", true)
        val name = input("Full name")
        val email = input("Email address")
        val password = input("Password (minimum 6 characters)").apply { inputType = 129 }
        val confirm = input("Confirm password").apply { inputType = 129 }
        listOf(name, email, password, confirm).forEach { body.addView(it); body.addView(space(10)) }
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
                                "role" to "pending", "createdAt" to Timestamp.now()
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
        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    auth.signOut()
                    renderAuth("Account profile is missing. Contact the Z-CAB administrator.")
                } else {
                    currentRole = doc.getString("role") ?: "pending"
                    currentName = doc.getString("displayName") ?: auth.currentUser?.email.orEmpty()
                    if (currentRole !in listOf("admin", "parent", "driver")) renderPending() else renderHome()
                }
            }
            .addOnFailureListener { error ->
                toast("Unable to load account profile: ${error.localizedMessage}")
                renderAuth("Check your internet connection and try again.")
            }
    }

    private fun renderPending() {
        renderShell("Approval pending", "Your account has been created.", false)
        body.addView(label("Hello, $currentName", 18f, Color.WHITE, true))
        body.addView(space(10))
        body.addView(label("An administrator must verify your account and assign a role before you can access a workspace.", 14f, Color.LTGRAY))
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

    private fun renderShell(title: String, subtitle: String, showBack: Boolean) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(this@MainActivity.background)
            setPadding(dp(22), dp(20), dp(22), dp(12))
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("Z-CAB", 32f, gold, true))
        brand.addView(label("DUTY MANAGEMENT", 11f, Color.LTGRAY, true))
        heading.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        if (showBack) heading.addView(button("HOME").apply { setOnClickListener { renderHome() } })
        else if (auth.currentUser != null && title != "Approval pending") heading.addView(button("SIGN OUT").apply { setOnClickListener { signOut() } })
        root.addView(heading); root.addView(space(20))
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(16)) }
        val scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(this@MainActivity.background); addView(body) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(label(if (auth.currentUser != null) "SECURE ACCOUNT • Role: $currentRole" else "Z-CAB DUTY MANAGEMENT", 10f, Color.GRAY))
        setContentView(root)
        body.addView(label(title, 24f, Color.WHITE, true))
        body.addView(label(subtitle, 14f, Color.LTGRAY))
        body.addView(space(18))
    }

    private fun renderHome() {
        currentWorkspace = "Dashboard"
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
                            role = doc.getString("role") ?: "pending"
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
                    driverId = auth.currentUser?.uid?.take(8)?.uppercase(Locale.getDefault()) ?: "—",
                    userRole = currentRole,
                    isAdmin = currentRole == "admin",
                    isDutyOn = composeDutyOn,
                    planLabel = "FLEET STATUS • CONNECTED",
                    users = composeUsers,
                    trips = composeTrips,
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
                    onOpenMap = { openDriverMap() },
                    onOpenMyTrips = { showDriverTrips() },
                    onOpenDutySchedules = { showDriverDutySchedules() },
                    onChangeUserRole = { member -> showRoleDialog(member.uid, member.role) },
                    onNewCloudTrip = { renderAdmin() },
                    onAllTrips = {
                        currentWorkspace = "Admin"
                        renderShell("All cloud trips", "Admin trip monitoring and management.", true)
                        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                        body.addView(list)
                        listenTrips(list, "admin")
                    },
                    onManageMonthlySchedules = { renderDutyAdmin() },
                    onSignOut = { signOut() }
                )
            }
        }
    }

    private fun renderDutyAdmin() {
        if (currentRole != "admin") { toast("Only Admin can manage duty schedules"); return }
        currentWorkspace = "Admin Duty"
        renderShell("MY DUTY SCHEDULES • PICKUP & DROP", "Create groups and manage student pickup and drop columns.", true)

        val driverCard = card()
        driverCard.addView(label("DRIVER DUTY CONTROL", 15f, gold, true))
        val driverChoice = button("SELECT APPROVED DRIVER")
        val dutyStatus = label("Select a driver to view duty status.", 13f, Color.LTGRAY)
        val dutySwitch = button("DUTY ON / OFF")
        driverCard.addView(driverChoice); driverCard.addView(space(8)); driverCard.addView(dutyStatus)
        driverCard.addView(space(8)); driverCard.addView(dutySwitch, LinearLayout.LayoutParams(-1, dp(38)))
        body.addView(driverCard); body.addView(space(14))

        val drivers = mutableListOf<AccountOption>()
        var selectedDriver: AccountOption? = null
        db.collection("users").whereEqualTo("role", "driver").addSnapshotListener { snapshot, error ->
            if (error != null) { toast("Unable to load drivers: " + error.localizedMessage); return@addSnapshotListener }
            drivers.clear()
            drivers.addAll(snapshot?.documents.orEmpty().map { doc ->
                AccountOption(doc.getString("uid") ?: doc.id, doc.getString("displayName") ?: "", doc.getString("email") ?: "", "driver")
            })
            if (selectedDriver == null) driverChoice.text = "SELECT APPROVED DRIVER (" + drivers.size + ")"
        }
        driverChoice.setOnClickListener {
            if (drivers.isEmpty()) toast("No approved Driver accounts found.")
            else AlertDialog.Builder(this).setTitle("Select Driver")
                .setItems(drivers.map { it.display() + " • " + it.email }.toTypedArray()) { _, which ->
                    selectedDriver = drivers[which]
                    dutyStatus.text = "Selected: " + selectedDriver!!.display()
                    db.collection("users").document(selectedDriver!!.uid).get().addOnSuccessListener { doc ->
                        val on = doc.getString("dutyStatus") == "on"
                        dutyStatus.text = "DRIVER: " + selectedDriver!!.display() + " • DUTY " + if (on) "ON" else "OFF"
                        dutySwitch.text = if (on) "SWITCH DUTY OFF" else "SWITCH DUTY ON"
                    }
                }.show()
        }
        dutySwitch.setOnClickListener {
            val driver = selectedDriver ?: run { toast("Select a driver first."); return@setOnClickListener }
            val ref = db.collection("users").document(driver.uid)
            ref.get().addOnSuccessListener { doc ->
                val next = doc.getString("dutyStatus") != "on"
                ref.update(mapOf("dutyStatus" to if (next) "on" else "off", "dutyUpdatedAt" to Timestamp.now()))
                    .addOnSuccessListener {
                        dutyStatus.text = "DRIVER: " + driver.display() + " • DUTY " + if (next) "ON" else "OFF"
                        dutySwitch.text = if (next) "SWITCH DUTY OFF" else "SWITCH DUTY ON"
                        if (!next) stopDriverGpsByUid(driver.uid)
                        toast("Driver duty switched " + if (next) "ON" else "OFF")
                    }.addOnFailureListener { e -> toast("Duty update failed: " + e.localizedMessage) }
            }.addOnFailureListener { e -> toast("Could not read driver status: " + e.localizedMessage) }
        }

        body.addView(label("CREATE DUTY GROUP", 15f, gold, true))
        body.addView(label("Create groups manually, then save each student's schedule inside the group.", 12f, Color.LTGRAY))
        body.addView(space(8))
        val groupName = input("Group name (e.g. ANJUMAN SCHOOL STUDENTS)")
        body.addView(groupName); body.addView(space(7))
        val createGroup = button("CREATE GROUP")
        createGroup.setOnClickListener {
            val driver = selectedDriver
            val name = groupName.text.toString().trim()
            if (name.isBlank()) { toast("Enter a group name."); return@setOnClickListener }
            val now = Timestamp.now()
            val data = hashMapOf<String, Any>(
                "groupName" to name, "driverUid" to "", "driverName" to "Not assigned",
                "createdBy" to (auth.currentUser?.uid ?: ""), "createdAt" to now, "updatedAt" to now
            )
            createGroup.isEnabled = false
            db.collection("dutyGroups").add(data).addOnSuccessListener {
                groupName.text.clear(); createGroup.isEnabled = true; toast(name + " group created")
            }.addOnFailureListener { e ->
                createGroup.isEnabled = true; toast("Group creation failed: " + e.localizedMessage)
            }
        }
        body.addView(createGroup, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(6))
        fun createPresetGroup(presetName: String) {
            db.collection("dutyGroups").whereEqualTo("groupName", presetName).get()
                .addOnSuccessListener { existing ->
                    if (!existing.isEmpty) { toast(presetName + " group already exists."); return@addOnSuccessListener }
                    val now = Timestamp.now()
                    val data = hashMapOf<String, Any>(
                        "groupName" to presetName, "driverUid" to "", "driverName" to "Not assigned",
                        "createdBy" to (auth.currentUser?.uid ?: ""), "createdAt" to now, "updatedAt" to now
                    )
                    db.collection("dutyGroups").add(data)
                        .addOnSuccessListener { toast(presetName + " group created") }
                        .addOnFailureListener { e -> toast("Group creation failed: " + e.localizedMessage) }
                }.addOnFailureListener { e -> toast("Could not check existing groups: " + e.localizedMessage) }
        }
        body.addView(button("👥  CREATE ANJUMAN SCHOOL STUDENTS").apply {
            setOnClickListener { createPresetGroup("ANJUMAN SCHOOL STUDENTS") }
        }, LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(space(6))
        body.addView(button("🎓  CREATE SIET COLLEGE MORNING").apply {
            setOnClickListener { createPresetGroup("SIET COLLEGE MORNING") }
        }, LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(space(16))
        body.addView(label("DUTY GROUPS • MANAGE COLUMNS", 15f, gold, true))
        val groupsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(groupsContainer)
        db.collection("dutyGroups").addSnapshotListener { snapshot, error ->
            groupsContainer.removeAllViews()
            if (error != null) { groupsContainer.addView(empty("Unable to load duty groups: " + error.localizedMessage)); return@addSnapshotListener }
            val groups = snapshot?.documents.orEmpty().sortedBy { it.getString("groupName") ?: "" }
            if (groups.isEmpty()) groupsContainer.addView(empty("No groups created yet. Create your first group above."))
            groups.forEach { group ->
                val groupId = group.id
                val name = group.getString("groupName") ?: "Duty group"
                val groupCard = card()
                groupCard.addView(label((if (name.contains("ANJUMAN", ignoreCase = true)) "👥  " else if (name.contains("SIET", ignoreCase = true)) "🎓  " else "▦  ") + name, 16f, gold, true))
                groupCard.addView(label("DRIVER: " + (group.getString("driverName") ?: "Not assigned"), 11f, Color.LTGRAY))
                groupCard.addView(button("ASSIGN / CHANGE DRIVER").apply {
                    setOnClickListener {
                        if (drivers.isEmpty()) { toast("No approved Driver accounts found."); return@setOnClickListener }
                        AlertDialog.Builder(this@MainActivity).setTitle("Assign driver to " + name)
                            .setItems((listOf("UNASSIGN DRIVER") + drivers.map { it.display() + " • " + it.email }).toTypedArray()) { _, which ->
                                val chosen = if (which == 0) null else drivers[which - 1]
                                val driverUid = chosen?.uid ?: ""
                                val driverName = chosen?.display() ?: "Not assigned"
                                val updates = mapOf<String, Any>("driverUid" to driverUid, "driverName" to driverName, "updatedAt" to Timestamp.now())
                                group.reference.update(updates).addOnSuccessListener {
                                    db.collection("dutySchedules").whereEqualTo("groupId", groupId).get()
                                        .addOnSuccessListener { schedules ->
                                            val batch = db.batch()
                                            schedules.documents.forEach { batch.update(it.reference, "driverUid", driverUid, "driverName", driverName) }
                                            batch.commit().addOnSuccessListener { toast("Group driver assignment updated") }
                                                .addOnFailureListener { e -> toast("Schedule assignment update failed: " + e.localizedMessage) }
                                        }.addOnFailureListener { e -> toast("Could not update saved schedules: " + e.localizedMessage) }
                                }.addOnFailureListener { e -> toast("Driver assignment failed: " + e.localizedMessage) }
                            }.show()
                    }
                })
                groupCard.addView(space(8))
                val month = input("Month and year")
                val student = input("1. Student Name")
                val pickupTime = input("2. Pickup Time")
                val pickupLocation = input("3. Pickup Location / Google Maps URL")
                val dropTime = input("4. Drop Time")
                val dropLocation = input("5. Drop Location / Google Maps URL")
                val parentContact = input("6. Parent Contact")
                val notes = input("7. Notes")
                val fields = listOf(month, student, pickupTime, pickupLocation, dropTime, dropLocation, parentContact, notes)
                val headings = listOf("MONTH", "STUDENT NAME", "PICKUP TIME", "PICKUP LOCATION", "DROP TIME", "DROP LOCATION", "PARENT CONTACT", "NOTES")
                fields.forEachIndexed { index, field ->
                    groupCard.addView(label(headings[index], 10f, Color.LTGRAY, true))
                    groupCard.addView(field); groupCard.addView(space(6))
                }
                val saveSchedule = button("SAVE STUDENT DUTY")
                saveSchedule.setOnClickListener {
                    val studentValue = student.text.toString().trim()
                    val pickupValue = pickupTime.text.toString().trim()
                    val pickupPlace = pickupLocation.text.toString().trim()
                    val dropValue = dropTime.text.toString().trim()
                    val dropPlace = dropLocation.text.toString().trim()
                    if (studentValue.isBlank() || pickupValue.isBlank() || pickupPlace.isBlank() || dropValue.isBlank() || dropPlace.isBlank()) {
                        toast("Enter student name, pickup time/location and drop time/location."); return@setOnClickListener
                    }
                    val now = Timestamp.now()
                    val data = hashMapOf<String, Any>(
                        "scheduleKey" to groupId, "groupId" to groupId, "groupName" to name, "title" to name,
                        "monthLabel" to month.text.toString().trim(), "studentName" to studentValue,
                        "pickupTime" to pickupValue, "pickupLocation" to pickupPlace,
                        "dropTime" to dropValue, "dropLocation" to dropPlace,
                        "parentContact" to parentContact.text.toString().trim(), "notes" to notes.text.toString().trim(),
                        "locationUrl" to pickupPlace, "driverUid" to (group.getString("driverUid") ?: ""),
                        "driverName" to (group.getString("driverName") ?: ""),
                        "createdBy" to (auth.currentUser?.uid ?: ""), "createdAt" to now, "updatedAt" to now
                    )
                    saveSchedule.isEnabled = false
                    db.collection("dutySchedules").add(data).addOnSuccessListener {
                        saveSchedule.isEnabled = true
                        fields.forEach { it.text.clear() }
                        toast("Student duty saved in " + name)
                    }.addOnFailureListener { e ->
                        saveSchedule.isEnabled = true; toast("Schedule save failed: " + e.localizedMessage)
                    }
                }
                groupCard.addView(saveSchedule, LinearLayout.LayoutParams(-1, dp(44)))
                groupCard.addView(space(6))
                groupCard.addView(label("SAVED STUDENT DUTIES", 11f, gold, true))
                val savedEntries = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                groupCard.addView(savedEntries)
                db.collection("dutySchedules").whereEqualTo("groupId", groupId).addSnapshotListener { entries, entryError ->
                    savedEntries.removeAllViews()
                    if (entryError != null) savedEntries.addView(empty("Unable to load saved duties: " + entryError.localizedMessage))
                    else {
                        val docs = entries?.documents.orEmpty().sortedBy { it.getString("studentName") ?: "" }
                        if (docs.isEmpty()) savedEntries.addView(empty("No student duties saved in this group yet."))
                        docs.forEach { entry ->
                            val row = card()
                            row.addView(label(entry.getString("studentName") ?: "Student", 13f, Color.WHITE, true))
                            row.addView(label("Pickup: " + (entry.getString("pickupTime") ?: "—") + " • " + (entry.getString("pickupLocation") ?: "—"), 11f, Color.LTGRAY))
                            row.addView(label("Drop: " + (entry.getString("dropTime") ?: "—") + " • " + (entry.getString("dropLocation") ?: "—"), 11f, Color.LTGRAY))
                            row.addView(button("DELETE STUDENT DUTY").apply {
                                setOnClickListener {
                                    AlertDialog.Builder(this@MainActivity).setTitle("Delete student duty?")
                                        .setNegativeButton("CANCEL", null).setPositiveButton("DELETE") { _, _ ->
                                            entry.reference.delete().addOnSuccessListener { toast("Student duty deleted") }
                                                .addOnFailureListener { e -> toast("Delete failed: " + e.localizedMessage) }
                                        }.show()
                                }
                            })
                            savedEntries.addView(row); savedEntries.addView(space(6))
                        }
                    }
                }
                groupCard.addView(button("DELETE GROUP").apply {
                    setOnClickListener {
                        AlertDialog.Builder(this@MainActivity).setTitle("Delete duty group?")
                            .setMessage("The group and its saved student schedules will be deleted.")
                            .setNegativeButton("CANCEL", null).setPositiveButton("DELETE") { _, _ ->
                                db.collection("dutySchedules").whereEqualTo("groupId", groupId).get().addOnSuccessListener { entries ->
                                    val batch = db.batch()
                                    entries.documents.forEach { batch.delete(it.reference) }
                                    batch.delete(group.reference)
                                    batch.commit().addOnSuccessListener { toast("Duty group deleted") }
                                        .addOnFailureListener { e -> toast("Group delete failed: " + e.localizedMessage) }
                                }.addOnFailureListener { e -> toast("Could not load group schedules: " + e.localizedMessage) }
                            }.show()
                    }
                })
                groupsContainer.addView(groupCard); groupsContainer.addView(space(10))
            }
        }
        body.addView(button("BACK TO DASHBOARD").apply { setOnClickListener { renderHome() } },
            LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun showDriverDutySchedules() {
        val uid = auth.currentUser?.uid ?: return
        currentWorkspace = "Driver Duty Schedules"
        renderShell("MY DUTY SCHEDULES • PICKUP & DROP", "Your assigned school and college duty groups.", true)
        val groupsList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(groupsList)
        db.collection("dutyGroups").whereEqualTo("driverUid", uid).addSnapshotListener { snapshot, error ->
            groupsList.removeAllViews()
            if (error != null) { groupsList.addView(empty("Unable to load duty groups: " + error.localizedMessage)); return@addSnapshotListener }
            val groups = snapshot?.documents.orEmpty().sortedBy { it.getString("groupName") ?: "" }
            if (groups.isEmpty()) groupsList.addView(empty("No duty groups have been assigned to your driver account yet."))
            groups.forEach { group ->
                val groupCard = card()
                val name = group.getString("groupName") ?: "Duty group"
                groupCard.addView(label((if (name.contains("ANJUMAN", ignoreCase = true)) "👥  " else if (name.contains("SIET", ignoreCase = true)) "🎓  " else "▦  ") + name, 16f, gold, true))
                groupCard.addView(label("Assigned driver: " + (group.getString("driverName") ?: currentName), 11f, Color.LTGRAY))
                groupCard.addView(button("OPEN PICKUP & DROP SCHEDULES").apply {
                    setOnClickListener { showDriverDutyGroup(group.id, name) }
                }, LinearLayout.LayoutParams(-1, dp(44)))
                groupsList.addView(groupCard); groupsList.addView(space(8))
            }
        }
        body.addView(button("BACK TO DASHBOARD").apply { setOnClickListener { renderHome() } },
            LinearLayout.LayoutParams(-1, dp(48)))
    }

    private var pendingScheduleId: String? = null

    private fun requestGpsForSchedule(scheduleId: String, studentName: String) {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) { startScheduleGpsService(scheduleId, studentName); return }
        pendingScheduleId = scheduleId
        pendingGpsStudentName = studentName
        val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        requestPermissions(permissions.toTypedArray(), GPS_PERMISSION_REQUEST)
    }

    private fun startScheduleGpsService(scheduleId: String, studentName: String) {
        val serviceIntent = Intent(this, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_START
            putExtra(LocationTrackingService.EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(LocationTrackingService.EXTRA_STUDENT_NAME, studentName)
        }
        try { ContextCompat.startForegroundService(this, serviceIntent); toast("Live location sharing started") }
        catch (e: Exception) { toast("Unable to start live GPS: " + e.localizedMessage) }
    }

    private fun driverMilestoneAlert(title: String, message: String) {
        try {
            val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 100)
            tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 700)
            AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK", null).show()
        } catch (_: Exception) { toast(message) }
    }

    private fun showDriverDutyGroup(groupId: String, groupName: String) {
        currentWorkspace = "Driver Duty Group"
        renderShell(groupName, "MY DUTY SCHEDULES • PICKUP & DROP", true)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        db.collection("dutySchedules").whereEqualTo("groupId", groupId)
            .whereEqualTo("driverUid", auth.currentUser?.uid ?: "")
            .addSnapshotListener { snapshot, error ->
                list.removeAllViews()
                if (error != null) { list.addView(empty("Unable to load schedules: " + error.localizedMessage)); return@addSnapshotListener }
                val schedules = snapshot?.documents.orEmpty().sortedBy { it.getString("studentName") ?: "" }
                if (schedules.isEmpty()) list.addView(empty("No student duties saved in this group yet."))
                schedules.forEach { doc ->
                    val student = doc.getString("studentName") ?: "Student"
                    val pickupPlace = doc.getString("pickupLocation") ?: doc.getString("locationUrl").orEmpty()
                    val dropPlace = doc.getString("dropLocation").orEmpty()
                    val contact = doc.getString("parentContact").orEmpty()
                    val progress = doc.getString("driverProgress") ?: "NOT_STARTED"
                    val item = card()
                    item.addView(label(student, 17f, Color.WHITE, true))
                    val month = doc.getString("monthLabel").orEmpty()
                    if (month.isNotBlank()) item.addView(label("MONTH: " + month, 11f, Color.LTGRAY))
                    item.addView(space(8))
                    item.addView(label("PICKUP • " + (doc.getString("pickupTime") ?: "Not set"), 14f, gold, true))
                    item.addView(label("Location: " + pickupPlace.ifBlank { "Not set" }, 11f, Color.LTGRAY))
                    item.addView(button("🧭  NAVIGATE TO PICKUP").apply { setOnClickListener { openScheduleLocation(pickupPlace, "pickup") } })
                    if (contact.isNotBlank()) item.addView(button("📞  CALL PARENT").apply {
                        setOnClickListener {
                            val number = contact.filter { it.isDigit() || it == '+' }
                            if (number.isBlank()) toast("Parent contact number is invalid")
                            else try { startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + number))) }
                            catch (_: Exception) { toast("Unable to open phone dialler") }
                        }
                    })
                    item.addView(button(if (doc.getBoolean("isTrackingLive") == true) "📍  LIVE LOCATION SHARING ON" else "📍  START LIVE LOCATION").apply {
                        setOnClickListener { requestGpsForSchedule(doc.id, student) }
                    })
                    item.addView(button("🗺️  VIEW DRIVER LIVE LOCATION").apply {
                        setOnClickListener {
                            doc.reference.get().addOnSuccessListener { latest ->
                                val lat = latest.getDouble("driverLat")
                                val lng = latest.getDouble("driverLng")
                                if (lat == null || lng == null) toast("Live location not available yet")
                                else startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=" + lat + "," + lng)))
                            }
                        }
                    })
                    item.addView(button("🟢  PICKUP POINT ARRIVED").apply {
                        isEnabled = progress == "NOT_STARTED"
                        setOnClickListener {
                            doc.reference.update(mapOf("driverProgress" to "PICKUP_ARRIVED", "pickupArrivedAt" to Timestamp.now(), "updatedAt" to Timestamp.now()))
                                .addOnSuccessListener { driverMilestoneAlert("Pickup point arrived", student + " • Pickup point reached.") }
                                .addOnFailureListener { e -> toast("Update failed: " + e.localizedMessage) }
                        }
                    })
                    item.addView(space(8))
                    item.addView(label("DROP • " + (doc.getString("dropTime") ?: "Not set"), 14f, gold, true))
                    item.addView(label("Location: " + dropPlace.ifBlank { "Not set" }, 11f, Color.LTGRAY))
                    item.addView(button("🧭  NAVIGATE TO DROP").apply { setOnClickListener { openScheduleLocation(dropPlace, "drop") } })
                    item.addView(button("🏁  REACHED DESTINATION / SCHOOL").apply {
                        isEnabled = progress != "REACHED_DESTINATION" && progress != "COMPLETED"
                        setOnClickListener {
                            doc.reference.update(mapOf("driverProgress" to "REACHED_DESTINATION", "destinationReachedAt" to Timestamp.now(), "isTrackingLive" to false, "updatedAt" to Timestamp.now()))
                                .addOnSuccessListener {
                                    stopGpsService(doc.id)
                                    driverMilestoneAlert("Reached destination", student + " has reached the school / destination.")
                                }
                                .addOnFailureListener { e -> toast("Update failed: " + e.localizedMessage) }
                        }
                    })
                    if (contact.isNotBlank()) item.addView(label("PARENT CONTACT: " + contact, 11f, Color.LTGRAY))
                    val notes = doc.getString("notes").orEmpty()
                    if (notes.isNotBlank()) item.addView(label("NOTES: " + notes, 11f, Color.LTGRAY))
                    item.addView(label("DUTY STATUS: " + progress.replace("_", " "), 11f, gold, true))
                    list.addView(item); list.addView(space(10))
                }
            }
        body.addView(button("BACK TO DUTY GROUPS").apply { setOnClickListener { showDriverDutySchedules() } }, LinearLayout.LayoutParams(-1, dp(48)))
    }
    private fun showScheduleRouteSteps(doc: com.google.firebase.firestore.DocumentSnapshot) {
        val title = doc.getString("title") ?: "Duty"
        val month = doc.getString("monthLabel") ?: "Month not specified"
        val student = doc.getString("studentName") ?: "Student"
        val pickupPlace = doc.getString("pickupLocation") ?: doc.getString("locationUrl").orEmpty()
        val dropPlace = doc.getString("dropLocation").orEmpty()
        val pickup = doc.getString("pickupTime") ?: "Not set"
        val drop = doc.getString("dropTime") ?: "Not set"
        val steps = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(4)) }
        steps.addView(label("MONTH: " + month, 13f, gold, true))
        steps.addView(label("STUDENT: " + student, 16f, Color.WHITE, true))
        steps.addView(space(8)); steps.addView(label("STEP 1 • PICKUP", 14f, gold, true))
        steps.addView(label("Pickup time: " + pickup, 13f, Color.LTGRAY))
        steps.addView(label("Pickup location: " + (pickupPlace.ifBlank { "Not set" }), 11f, Color.LTGRAY))
        steps.addView(space(8)); steps.addView(label("STEP 2 • DROP", 14f, gold, true))
        steps.addView(label("Drop time: " + drop, 13f, Color.LTGRAY))
        steps.addView(label("Drop location: " + (dropPlace.ifBlank { "Not set" }), 11f, Color.LTGRAY))
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(steps).setNegativeButton("CLOSE", null)
            .setNeutralButton("OPEN PICKUP MAP", null).setPositiveButton("OPEN DROP MAP", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { openScheduleLocation(pickupPlace, "pickup") }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { openScheduleLocation(dropPlace, "drop") }
        }
        dialog.show()
    }

    private fun openScheduleLocation(url: String, leg: String) {
        if (url.isBlank()) {
            toast("Admin has not added a location URL for this schedule.")
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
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
        box.addView(label(title, 18f, gold, true)); box.addView(label(subtitle, 13f, Color.LTGRAY))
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
        renderShell("Admin workspace", "Approve accounts and create cloud trip assignments.", true)

        body.addView(label("USER APPROVAL & ROLE MANAGEMENT", 13f, gold, true))
        body.addView(label("Review every account and assign or change its access role.", 12f, Color.LTGRAY))
        val approvals = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(approvals)
        approvalsListener = db.collection("users").addSnapshotListener { snapshot, error ->
            approvals.removeAllViews()
            if (error != null) {
                approvals.addView(empty("Unable to load accounts: ${error.localizedMessage}"))
                return@addSnapshotListener
            }
            val accounts = snapshot?.documents.orEmpty().sortedWith(
                compareBy<com.google.firebase.firestore.DocumentSnapshot> {
                    if (it.getString("role") == "pending") 0 else 1
                }.thenBy { it.getString("displayName") ?: it.getString("email") ?: it.id }
            )
            if (accounts.isEmpty()) approvals.addView(empty("No registered accounts yet."))
            accounts.forEach { user ->
                val account = card()
                val name = user.getString("displayName") ?: "New account"
                val email = user.getString("email") ?: ""
                val role = user.getString("role") ?: "pending"
                val isSelf = user.id == auth.currentUser?.uid
                account.addView(label(name, 16f, Color.WHITE, true))
                account.addView(label(email, 12f, Color.LTGRAY))
                account.addView(space(5))
                account.addView(label("CURRENT ROLE: ${role.uppercase(Locale.getDefault())}", 12f, gold, true))
                if (isSelf) {
                    account.addView(label("Your signed-in administrator account is protected from role changes.", 11f, Color.LTGRAY))
                } else {
                    account.addView(space(6))
                    account.addView(button(if (role == "pending") "APPROVE / ASSIGN ROLE" else "CHANGE ROLE").apply {
                        setOnClickListener { showRoleDialog(user.id, role) }
                    }, LinearLayout.LayoutParams(-1, dp(44)))
                }
                approvals.addView(account)
                approvals.addView(space(8))
            }
        }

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
        body.addView(label("Select approved accounts by name. Their Firebase UIDs are saved automatically.", 11f, Color.LTGRAY))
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

    private fun showRoleDialog(uid: String, currentAccountRole: String) {
        if (currentRole != "admin") {
            toast("Only Admin can manage account roles")
            return
        }
        if (uid == auth.currentUser?.uid) {
            toast("You cannot change your own administrator role")
            return
        }
        val roles = arrayOf("Pending", "Parent", "Driver", "Admin")
        val values = arrayOf("pending", "parent", "driver", "admin")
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
            "approvedAt" to approvedAt
        )
        db.collection("users").document(uid).update(changes)
            .addOnSuccessListener {
                toast(if (role == "pending") "Account returned to Pending" else "Account role set to ${role.uppercase(Locale.getDefault())}")
            }
            .addOnFailureListener { error ->
                toast("Role update failed: ${error.localizedMessage}")
            }
    }

    private fun renderParent() {
        currentWorkspace = "Parent"
        renderShell("Parent workspace", "Your child's assigned journeys and latest updates.", true)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        listenTrips(list, "parent")
    }

    private fun renderDriver() {
        currentWorkspace = "Driver"
        tripListener?.remove()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(this@MainActivity.background)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(14), dp(10))
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("Z-CAB", 29f, gold, true))
        brand.addView(label("DRIVER DUTY", 11f, Color.LTGRAY, true))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(button("🔔  2").apply { setOnClickListener { toast("No new duty notifications.") } })
        root.addView(header)

        // Admins may switch workspaces without changing their Firebase-authorized role.
        if (currentRole == "admin") {
            val rolePanel = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setBackgroundColor(panel)
            }
            rolePanel.addView(button("◉  DRIVER").apply {
                setOnClickListener { renderDriver() }
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
            rolePanel.addView(space(8))
            rolePanel.addView(button("▦  ADMIN").apply {
                setOnClickListener { renderAdmin() }
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
            root.addView(rolePanel)
        }

        var dutyOn = false
        val dutyPanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
        }
        val dutyText = label("DUTY OFF", 15f, gold, true)
        dutyPanel.addView(dutyText, LinearLayout.LayoutParams(0, -2, 1f))
        val dutyToggle = button("OFF  ○").apply { textSize = 14f }
        dutyPanel.addView(dutyToggle, LinearLayout.LayoutParams(dp(126), dp(48)))
        root.addView(dutyPanel)

        val progress = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }
        listOf("◉\nOFF DUTY", "●\nON DUTY", "➜\nGO TO").forEachIndexed { index, item ->
            progress.addView(label(item, 13f, if (index == 0) gold else Color.LTGRAY, true).apply {
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(0, dp(54), 1f))
        }
        root.addView(progress)

        val mapFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(24, 29, 39))
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }
        mapFrame.addView(label("LIVE DRIVER LOCATION", 13f, gold, true).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(label("●  YOUR LOCATION", 19f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(label("Map opens in Google Maps. Live in-app map requires Maps SDK configuration.", 12f, Color.LTGRAY).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(button("◎  OPEN LIVE MAP").apply { setOnClickListener { openDriverMap() } },
            LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(mapFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        val quick = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        quick.addView(button("⌃  HOME").apply { setOnClickListener { renderHome() } },
            LinearLayout.LayoutParams(0, dp(48), 1f))
        quick.addView(space(8))
        quick.addView(button("HELP").apply {
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle("Z-CAB Driver Help")
                    .setMessage("For duty or trip assistance, contact your Z-CAB administrator.")
                    .setPositiveButton("OK", null).show()
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(quick)
        root.addView(button("♛  SUBSCRIPTION PLANS  ›").apply {
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle("Subscription Plans")
                    .setMessage("Ride at 0% commission. Contact Z-CAB administration for available plans.")
                    .setPositiveButton("OK", null).show()
            }
        }, LinearLayout.LayoutParams(-1, dp(58)))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            setBackgroundColor(Color.rgb(8, 8, 10))
        }
        listOf("DUTY", "EARNINGS", "TRIPS", "ACCOUNT", "PROFILE").forEach { item ->
            nav.addView(button(item).apply {
                textSize = 9f
                setOnClickListener {
                    when (item) {
                        "DUTY" -> renderDriver()
                        "TRIPS" -> showDriverTrips()
                        "ACCOUNT", "PROFILE" -> renderHome()
                        "EARNINGS" -> toast("Earnings dashboard will be available in a future update.")
                    }
                }
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        root.addView(nav)
        setContentView(root)

        fun paintDuty() {
            dutyText.text = if (dutyOn) "DUTY ON" else "DUTY OFF"
            dutyText.setTextColor(if (dutyOn) Color.rgb(80, 210, 130) else gold)
            dutyToggle.text = if (dutyOn) "ON  ●" else "OFF  ○"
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
        auth.currentUser?.uid?.let { uid ->
            db.collection("users").document(uid).get().addOnSuccessListener { doc ->
                dutyOn = doc.getString("dutyStatus") == "on"
                paintDuty()
            }
        }
    }

    private fun stopAllDriverGps() {
        val uid = auth.currentUser?.uid ?: return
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
        renderShell("Driver trips", "Your assigned trips and journey checkpoints.", true)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        listenTrips(list, "driver")
    }

    private fun listenTrips(container: LinearLayout, role: String) {
        tripListener?.remove()
        val uid = auth.currentUser?.uid ?: return
        var query: Query = db.collection("trips")
        if (role == "driver") query = query.whereEqualTo("driverUid", uid)
        if (role == "parent") query = query.whereEqualTo("parentUid", uid)
        query = query.orderBy("createdAt", Query.Direction.DESCENDING)
        container.addView(label("Loading cloud trips…", 13f, Color.LTGRAY))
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
                item.addView(label(doc.getString("route") ?: "", 14f, Color.WHITE))
                item.addView(label("Pickup: ${doc.getString("pickup") ?: "Not set"}", 12f, Color.LTGRAY))
                if (role != "parent") item.addView(label("Driver: ${doc.getString("driverName") ?: ""}", 12f, Color.LTGRAY))
                item.addView(label("Status: ${doc.getString("status") ?: "Assigned"}", 14f, Color.WHITE, true))
                item.addView(label(doc.getString("update") ?: "", 12f, Color.LTGRAY))
                val journeyStep = (doc.getLong("step") ?: 0L).toInt().coerceIn(0, 4)
                val checkpoints = listOf("Pickup started", "Child onboard", "Reached destination", "Trip completed")
                item.addView(space(8))
                item.addView(label("JOURNEY TIMELINE", 11f, gold, true))
                checkpoints.forEachIndexed { index, checkpoint ->
                    val complete = index < journeyStep
                    item.addView(label("${if (complete) "✓" else "○"}  $checkpoint", 12f, if (complete) gold else Color.GRAY, complete))
                }
                if (role == "parent") {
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
                        lat != null && lng != null -> item.addView(label("LAST KNOWN LOCATION • SIGNAL STALE", 12f, Color.LTGRAY, true))
                        else -> item.addView(label("Waiting for driver GPS signal…", 12f, Color.LTGRAY))
                    }
                    if (locationTime != null) item.addView(label("Last GPS update: ${formatIst(locationTime)}", 11f, Color.LTGRAY))
                    if (lat != null && lng != null) {
                        item.addView(label("Coordinates: ${"%.5f".format(Locale.ENGLISH, lat)}, ${"%.5f".format(Locale.ENGLISH, lng)}", 12f, Color.LTGRAY))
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
        hint = hintText; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
        textSize = 14f; setSingleLine(true); setPadding(dp(14), dp(10), dp(14), dp(10)); setBackgroundColor(panel)
    }

    private fun button(textValue: String) = Button(this).apply {
        text = textValue; textSize = 12f; setTextColor(Color.BLACK); setBackgroundColor(gold); isAllCaps = false
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)); setBackgroundColor(panel); elevation = dp(2).toFloat()
    }

    private fun empty(message: String) = label(message, 13f, Color.LTGRAY)
    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
    }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    // Display all journey event times in India Standard Time regardless of device timezone.
    private fun now(): String = SimpleDateFormat("hh:mm a", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }.format(Date())

    private fun formatIst(date: Date): String = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }.format(date)
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
