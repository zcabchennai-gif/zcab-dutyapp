package com.zcab.app

import android.Manifest
import android.content.Intent
import android.text.Editable
import android.text.TextWatcher
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
    private var composeAssignedDutyGroups by mutableStateOf<List<ZCabDutyGroupItem>>(emptyList())
    private var assignedDutyGroupsListener: ListenerRegistration? = null
    private var tripListener: ListenerRegistration? = null
    private var usersListener: ListenerRegistration? = null
    private var approvalsListener: ListenerRegistration? = null
    private var groupStudentsListener: ListenerRegistration? = null
    private var pendingGpsTripId: String? = null
    private var pendingGpsStudentName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Request a smooth 120 Hz window when the device supports it; Android may choose another supported rate.
        window.attributes = window.attributes.apply { preferredRefreshRate = 120f }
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
            if (granted && !id.isNullOrBlank()) startGpsService(id, pendingGpsStudentName)
            else toast("Location permission denied. Live GPS is not shared.")
            pendingGpsTripId = null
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
        groupStudentsListener?.remove()
        assignedDutyGroupsListener?.remove()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (currentWorkspace != null) renderHome() else super.onBackPressed()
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
        renderShell("Create account", "Choose the correct account type. College Student registrations are sent to the separate College Student approval list.", true)
        val name = input("Full name")
        val email = input("Email address")
        val password = input("Password (minimum 6 characters)").apply { inputType = 129 }
        val confirm = input("Confirm password").apply { inputType = 129 }
        var requestedRole = "parent"
        val accountType = button("ACCOUNT TYPE: PARENT  ▾")
        val collegeFields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val collegeName = input("College / institution name")
        val course = input("Course (e.g. B.Com, B.Sc)")
        val department = input("Department")
        val studyYear = input("Year of study")
        val guardianName = input("Parent / guardian name")
        val guardianPhone = input("Parent / guardian contact number")
        listOf(
            label("COLLEGE STUDENT DETAILS", 12f, gold, true),
            collegeName, course, department, studyYear, guardianName, guardianPhone
        ).forEach { view ->
            collegeFields.addView(view)
            collegeFields.addView(space(8))
        }
        accountType.setOnClickListener {
            val roles = arrayOf("Parent", "College Student", "Driver")
            AlertDialog.Builder(this).setTitle("Choose account type")
                .setItems(roles) { _, which ->
                    requestedRole = when (which) { 1 -> "student"; 2 -> "driver"; else -> "parent" }
                    accountType.text = "ACCOUNT TYPE: ${requestedRole.uppercase(Locale.getDefault())}  ▾"
                    collegeFields.visibility = if (requestedRole == "student") View.VISIBLE else View.GONE
                }.show()
        }
        listOf(name, email, accountType, password, confirm).forEach { body.addView(it); body.addView(space(10)) }
        body.addView(collegeFields)
        val create = button("REGISTER")
        create.setOnClickListener {
            val n = name.text.toString().trim()
            val e = email.text.toString().trim()
            val p = password.text.toString()
            val college = collegeName.text.toString().trim()
            val guardianPhoneValue = guardianPhone.text.toString().trim()
            if (n.isBlank() || e.isBlank() || p.length < 6 || p != confirm.text.toString()) {
                toast("Check name, email and matching password (6+ characters)")
            } else if (requestedRole == "student" && (college.isBlank() || guardianPhoneValue.isBlank())) {
                toast("College name and parent / guardian contact are required for College Student registration.")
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
                            toast("Account created. Please sign in to finish profile setup.")
                        } else {
                            val profile = hashMapOf<String, Any>(
                                "uid" to user.uid,
                                "displayName" to n,
                                "email" to e.lowercase(Locale.getDefault()),
                                "role" to "pending",
                                "requestedRole" to requestedRole,
                                "createdAt" to Timestamp.now()
                            )
                            if (requestedRole == "student") {
                                profile["collegeName"] = college
                                profile["course"] = course.text.toString().trim()
                                profile["department"] = department.text.toString().trim()
                                profile["yearOfStudy"] = studyYear.text.toString().trim()
                                profile["guardianName"] = guardianName.text.toString().trim()
                                profile["guardianPhone"] = guardianPhoneValue
                            }
                            val profileRef = db.collection("users").document(user.uid)
                            profileRef.set(profile)
                                .continueWithTask { writeTask ->
                                    if (!writeTask.isSuccessful) throw (writeTask.exception ?: IllegalStateException("Profile save failed"))
                                    profileRef.get()
                                }
                                .addOnSuccessListener { saved ->
                                    val savedRole = saved.getString("requestedRole")?.trim()?.lowercase(Locale.getDefault())
                                    if (!saved.exists() || savedRole != requestedRole || saved.getString("role") != "pending") {
                                        create.isEnabled = true
                                        toast("Profile verification failed. Your account was created but approval details were not saved correctly. Please contact Admin.")
                                    } else {
                                        currentName = n
                                        currentRole = "pending"
                                        renderPending()
                                    }
                                }
                                .addOnFailureListener { error ->
                                    create.isEnabled = true
                                    toast("Profile setup failed: ${error.localizedMessage}. Please contact Admin before trying to register again with this email.")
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
                    if (currentRole !in listOf("admin", "parent", "student", "driver")) renderPending() else renderHome()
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
        }
        // Edge-to-edge is enabled for the activity. Keep app content below the
        // status bar and above the navigation bar on phones with gesture or
        // three-button navigation, including devices with display cutouts.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                dp(22) + systemBars.left,
                dp(20) + systemBars.top,
                dp(22) + systemBars.right,
                dp(12) + systemBars.bottom
            )
            windowInsets
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("Z-CAB", 32f, gold, true))
        brand.addView(label("DUTY MANAGEMENT", 11f, Color.LTGRAY, true))
        heading.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        if (showBack) heading.addView(dutyOutlineButton("HOME") { renderHome() })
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

    private fun listenAssignedDutyGroups() {
        assignedDutyGroupsListener?.remove()
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || currentRole !in listOf("driver", "admin")) {
            composeAssignedDutyGroups = emptyList()
            return
        }
        val labels = mapOf(
            "anjuman_school_morning" to "Anjuman School • Morning pickup",
            "anjuman_school_afternoon" to "Anjuman School • Afternoon drop-off",
            "siet_college_morning" to "SIET College • Morning",
            "siet_college_afternoon" to "SIET College • Afternoon",
            "ahi_academy_morning" to "AHI Academy • Morning",
            "ahi_academy_afternoon" to "AHI Academy • Afternoon"
        )
        assignedDutyGroupsListener = db.collection("dutyGroupControls")
            .whereEqualTo("driverUid", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    toast("Assigned duty groups could not load: ${error.localizedMessage}")
                    composeAssignedDutyGroups = emptyList()
                    return@addSnapshotListener
                }
                composeAssignedDutyGroups = snapshot?.documents.orEmpty()
                    .map { doc ->
                        ZCabDutyGroupItem(
                            key = doc.id,
                            title = doc.getString("dutyTitle")?.takeIf { it.isNotBlank() } ?: labels[doc.id] ?: doc.id,
                            subtitle = labels[doc.id] ?: "Assigned duty group",
                            enabled = doc.getBoolean("enabled") == true,
                            pickupTimingEnabled = doc.getBoolean("pickupTimingEnabled") != false,
                            dropTimingEnabled = doc.getBoolean("dropTimingEnabled") != false
                        )
                    }.sortedBy { it.title }
            }
    }

    private fun refreshDashboard() {\n        window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            toast("Please sign in again.")
            return
        }
        val requests = mutableListOf<com.google.android.gms.tasks.Task<*>>()
        requests.add(db.collection("users").document(uid).get(com.google.firebase.firestore.Source.SERVER))
        if (currentRole == "driver" || currentRole == "admin") {
            requests.add(db.collection("dutyGroupControls").whereEqualTo("driverUid", uid)
                .get(com.google.firebase.firestore.Source.SERVER))
        }
        if (currentRole == "admin") {
            requests.add(db.collection("trips").get(com.google.firebase.firestore.Source.SERVER))
            requests.add(db.collection("users").get(com.google.firebase.firestore.Source.SERVER))
        }
        com.google.android.gms.tasks.Tasks.whenAllComplete(requests).addOnCompleteListener { completed ->
            val failed = completed.result?.any { !it.isSuccessful } == true
            toast(if (failed) "Some dashboard data could not refresh. Live updates remain enabled."
                  else "Dashboard refreshed")
        }
    }

    private fun renderHome() {
        currentWorkspace = "Dashboard"
        listenAssignedDutyGroups()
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
                            requestedRole = doc.getString("requestedRole") ?: ""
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
                    assignedDutyGroups = composeAssignedDutyGroups,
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
                    onOpenMyTrips = { when (currentRole) { "parent", "student" -> renderParent(); "admin" -> renderAdminTrips(); else -> showDriverTrips() } },
                    onOpenDutySchedules = { showDriverDutySchedules() },
                    onOpenAssignedDutyGroups = { showDriverDutySchedules() },
                    onOpenBooking = { showBooking() },
                    onOpenBookingApprovals = { renderBookingApprovals() },
                    onOpenUserApprovals = { renderUserApprovals() },
                    onManageDutyGroups = { renderDutyManagement() },
                    onCallFamily = { showDriverContacts() },
                    onRefresh = { refreshDashboard() },
                    onAllTrips = {
                        currentWorkspace = "Admin"
                        renderShell("All cloud trips", "Admin trip monitoring and management.", true)
                        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                        body.addView(list)
                        listenTrips(list, "admin")
                    },
                    onSignOut = { signOut() }
                )
            }
        }
    }

    private fun renderDutyManagement() {
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Duty Management"
        renderShell("ADMIN WORKSPACE", "Driver duty control and school / college schedules.", true)

        val groups = listOf(
            Triple("anjuman_school_morning", "ANJUMAN SCHOOL GROUP", "Morning pick-up • 7:30"),
            Triple("anjuman_school_afternoon", "ANJUMAN SCHOOL GROUP", "Afternoon drop-off • 3:15"),
            Triple("siet_college_morning", "SIET-COLLEGE GROUP", "Morning pickup"),
            Triple("siet_college_afternoon", "SIET-COLLEGE GROUP", "Afternoon shift"),
            Triple("ahi_academy_morning", "AHI ACADEMY GROUP", "Morning pickup"),
            Triple("ahi_academy_afternoon", "AHI ACADEMY GROUP", "Afternoon shift"),
            Triple("office_duty", "OFFICE DUTY GROUP", "Company / office passenger transport")
        )
        val features = listOf(
            "attendanceEnabled" to "Daily attendance and absence",
            "pickupConfirmationEnabled" to "Pickup confirmation with time and location",
            "institutionArrivalDepartureEnabled" to "School / college arrival and departure",
            "dropoffConfirmationEnabled" to "Drop-off confirmation with time and location",
            "lateDelayRecordsEnabled" to "Late arrival and delay records",
            "safetyIncidentReportsEnabled" to "Safety or incident reports",
            "guardianNotificationsHistoryEnabled" to "Guardian notifications and trip history"
        )
        val assignAllToMe = button("ASSIGN ALL ${groups.size} DUTY GROUPS TO MY ACCOUNT")
        assignAllToMe.setOnClickListener {
            val uid = auth.currentUser?.uid
            if (uid.isNullOrBlank()) { toast("Please sign in again."); return@setOnClickListener }
            assignAllToMe.isEnabled = false
            val refs = groups.map { (key, _, _) -> db.collection("dutyGroupControls").document(key) }
            val reads = refs.map { it.get() }
            com.google.android.gms.tasks.Tasks.whenAllSuccess<com.google.firebase.firestore.DocumentSnapshot>(reads)
                .addOnSuccessListener { snapshots ->
                    val batch = db.batch()
                    groups.forEachIndexed { index, (key, title, _) ->
                        val existing = snapshots[index]
                        batch.set(refs[index], mapOf(
                            "dutyKey" to key,
                            "dutyTitle" to title,
                            "enabled" to (existing.getBoolean("enabled") ?: false),
                            "driverUid" to uid,
                            "driverName" to currentName,
                            "updatedBy" to uid,
                            "updatedAt" to Timestamp.now()
                        ), com.google.firebase.firestore.SetOptions.merge())
                    }
                    batch.commit().addOnSuccessListener {
                        assignAllToMe.isEnabled = true
                        toast("All ${groups.size} duty groups assigned to $currentName. Existing ON/OFF settings were kept.")
                    }.addOnFailureListener { e ->
                        assignAllToMe.isEnabled = true
                        toast("Assignment failed: " + e.localizedMessage)
                    }
                }.addOnFailureListener { e ->
                    assignAllToMe.isEnabled = true
                    toast("Could not load current duty settings: " + e.localizedMessage)
                }
        }
        body.addView(assignAllToMe, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(10))
        groups.forEach { (key, title, subtitle) ->
            val groupRef = db.collection("dutyGroupControls").document(key)
            val featureRef = db.collection("dutyFeatureSettings").document(key)
            val groupCard = card()
            groupCard.addView(label(title, 17f, gold, true))
            groupCard.addView(label(subtitle, 11f, Color.LTGRAY))
            val driverStatus = label("Assigned driver: Loading…", 11f, Color.LTGRAY)
            groupCard.addView(driverStatus)
            val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val enabled = Switch(this).apply { text = "DUTY GROUP ON / OFF"; setTextColor(Color.WHITE) }
            controls.addView(enabled, LinearLayout.LayoutParams(0, dp(48), 1f))
            val chooseDriver = dutyOutlineButton("SELECT APPROVED DRIVER") {
                db.collection("users").whereEqualTo("role", "driver").get().addOnSuccessListener { snap ->
                    val options = snap.documents.map { doc ->
                        AccountOption(doc.getString("uid") ?: doc.id, doc.getString("displayName") ?: "", doc.getString("email") ?: "", "driver")
                    }.toMutableList()
                    val selfUid = auth.currentUser?.uid
                    if (currentRole == "admin" && !selfUid.isNullOrBlank() && options.none { it.uid == selfUid }) {
                        options.add(0, AccountOption(selfUid, currentName, auth.currentUser?.email.orEmpty(), "admin • driver"))
                    }
                    if (options.isEmpty()) toast("No approved drivers found.")
                    else AlertDialog.Builder(this).setTitle("Assign driver to $title")
                        .setItems(options.map { it.display() + " • " + it.email }.toTypedArray()) { _, index ->
                            val selected = options[index]
                            groupRef.set(mapOf("dutyKey" to key, "dutyTitle" to title, "driverUid" to selected.uid,
                                "driverName" to selected.display(), "updatedBy" to (auth.currentUser?.uid ?: ""),
                                "updatedAt" to Timestamp.now()), com.google.firebase.firestore.SetOptions.merge())
                                .addOnSuccessListener { driverStatus.text = "Assigned driver: " + selected.display(); toast("Driver assigned to $subtitle") }
                                .addOnFailureListener { e -> toast("Driver assignment failed: " + e.localizedMessage) }
                        }.show()
                }.addOnFailureListener { e -> toast("Driver list failed: " + e.localizedMessage) }
            }
            controls.addView(chooseDriver)
            groupCard.addView(controls)
            groupRef.get().addOnSuccessListener { doc ->
                enabled.setOnCheckedChangeListener(null)
                enabled.isChecked = doc.getBoolean("enabled") == true
                driverStatus.text = "Assigned driver: " + (doc.getString("driverName") ?: "Not set")
                enabled.setOnCheckedChangeListener { _, next ->
                    saveDutyGroupControl(groupRef, key, title, next, null, enabled, driverStatus)
                }
            }.addOnFailureListener { e -> toast("Group settings failed: " + e.localizedMessage) }

            val manage = dutyOutlineButton("MANAGE STUDENT GROUP") { renderDutyGroup(key, title) }
            groupCard.addView(manage, LinearLayout.LayoutParams(-1, dp(42)))
            groupCard.addView(space(8))
            groupCard.addView(label("STUDENT SAFETY & GUARDIAN SETTINGS", 12f, gold, true))
            groupCard.addView(label("Each duty has independent switches. Changes here do not affect other groups.", 10f, Color.LTGRAY))
            val featureList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            groupCard.addView(featureList)
            featureRef.get().addOnSuccessListener { saved ->
                featureList.removeAllViews()
                features.forEach { (field, caption) ->
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    row.addView(label(caption, 10f, Color.WHITE), LinearLayout.LayoutParams(0, dp(40), 1f))
                    val toggle = Switch(this).apply { isChecked = saved.getBoolean(field) ?: true }
                    toggle.setOnCheckedChangeListener { _, checked ->
                        featureRef.set(mapOf(
                            "dutyKey" to key, "dutyTitle" to title, field to checked,
                            "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()
                        ), com.google.firebase.firestore.SetOptions.merge())
                            .addOnFailureListener { e ->
                                toggle.setOnCheckedChangeListener(null); toggle.isChecked = !checked
                                toggle.setOnCheckedChangeListener { _, retry -> featureRef.set(mapOf(
                                    "dutyKey" to key, "dutyTitle" to title, field to retry,
                                    "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()
                                ), com.google.firebase.firestore.SetOptions.merge()) }
                                toast("Feature update failed: " + e.localizedMessage)
                            }
                    }
                    row.addView(toggle)
                    featureList.addView(row)
                }
            }.addOnFailureListener { e -> featureList.addView(empty("Feature settings unavailable: " + e.localizedMessage)) }
            body.addView(groupCard, LinearLayout.LayoutParams(-1, -2))
            body.addView(space(12))
        }
        body.addView(button("BACK TO DASHBOARD").apply { setOnClickListener { renderHome() } },
            LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun renderDutyGroup(groupKey: String, groupTitle: String) {
        groupStudentsListener?.remove()
        groupStudentsListener = null
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Duty Group"
        renderShell(groupTitle, if (groupKey == "office_duty") "Assigned driver • maximum 10 office passengers • pickup and drop schedule" else "Driver assigned group • maximum 10 students • pickup and drop schedule", true)
        val groupRef = db.collection("dutyGroupControls").document(groupKey)
        body.addView(label("EDIT GROUP NAME", 13f, gold, true))
        val groupName = input("Enter or edit group name").apply { setText(groupTitle) }
        groupRef.get().addOnSuccessListener { saved -> groupName.setText(saved.getString("dutyTitle")?.takeIf { it.isNotBlank() } ?: groupTitle) }
        body.addView(groupName)
        body.addView(dutyOutlineButton("SAVE GROUP NAME") {
            val editedName = groupName.text.toString().trim()
            if (editedName.isBlank()) toast("Enter a group name.")
            else groupRef.set(mapOf("dutyKey" to groupKey, "dutyTitle" to editedName, "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()), com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener { toast("Group name updated"); renderDutyGroup(groupKey, editedName) }
                .addOnFailureListener { e -> toast("Group name update failed: " + e.localizedMessage) }
        }, LinearLayout.LayoutParams(-1, dp(42)))
        val assigned = label("Assigned driver: Loading…", 12f, Color.LTGRAY)
        body.addView(assigned)
        val driverOptions = mutableListOf<AccountOption>()
        var chosenDriver: AccountOption? = null
        val assign = dutyOutlineButton("ASSIGN DRIVER") {
            if (driverOptions.isEmpty()) toast("No approved drivers found.") else AlertDialog.Builder(this).setTitle("Assign group driver").setItems(driverOptions.map { it.display() + " • " + it.email }.toTypedArray()) { _, index ->
                val d = driverOptions[index]
                groupRef.get().addOnSuccessListener { saved ->
                    val savedTitle = saved.getString("dutyTitle")?.takeIf { it.isNotBlank() } ?: groupTitle
                    groupRef.set(mapOf("dutyKey" to groupKey, "dutyTitle" to savedTitle, "driverUid" to d.uid, "driverName" to d.display(), "updatedBy" to (auth.currentUser?.uid ?: ""), "updatedAt" to Timestamp.now()), com.google.firebase.firestore.SetOptions.merge()).addOnSuccessListener { chosenDriver = d; assigned.text = "Assigned driver: " + d.display(); toast("Driver assigned") }.addOnFailureListener { e -> toast("Driver assignment failed: " + e.localizedMessage) }
                }.addOnFailureListener { e -> toast("Could not load group name: " + e.localizedMessage) }
            }.show()
        }
        body.addView(assign, LinearLayout.LayoutParams(-1, dp(42)))

        body.addView(space(10))
        body.addView(label("PICKUP & DROP TIMING CONTROLS", 13f, gold, true))
        body.addView(label("Control pickup and drop timing separately for this group only.", 11f, Color.LTGRAY))
        val pickupTimingSwitch = Switch(this).apply {
            text = "PICKUP TIMING  ON / OFF"
            setTextColor(Color.WHITE)
        }
        val dropTimingSwitch = Switch(this).apply {
            text = "DROP TIMING  ON / OFF"
            setTextColor(Color.WHITE)
        }
        body.addView(pickupTimingSwitch, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(dropTimingSwitch, LinearLayout.LayoutParams(-1, dp(46)))
        groupRef.get().addOnSuccessListener { saved ->
            pickupTimingSwitch.setOnCheckedChangeListener(null)
            dropTimingSwitch.setOnCheckedChangeListener(null)
            pickupTimingSwitch.isChecked = saved.getBoolean("pickupTimingEnabled") != false
            dropTimingSwitch.isChecked = saved.getBoolean("dropTimingEnabled") != false
            pickupTimingSwitch.setOnCheckedChangeListener { _, next ->
                saveGroupTimingSetting(groupRef, groupKey, groupTitle, "pickupTimingEnabled", next, pickupTimingSwitch)
            }
            dropTimingSwitch.setOnCheckedChangeListener { _, next ->
                saveGroupTimingSetting(groupRef, groupKey, groupTitle, "dropTimingEnabled", next, dropTimingSwitch)
            }
        }.addOnFailureListener { e -> toast("Timing settings could not load: ${e.localizedMessage}") }
        db.collection("users").whereEqualTo("role", "driver").get().addOnSuccessListener { snap ->
            driverOptions.clear()
            driverOptions.addAll(snap.documents.map { d -> AccountOption(d.getString("uid") ?: d.id, d.getString("displayName") ?: "", d.getString("email") ?: "", "driver") })
            groupRef.get().addOnSuccessListener { doc ->
                val uid = doc.getString("driverUid")
                chosenDriver = driverOptions.firstOrNull { it.uid == uid }
                assigned.text = "Assigned driver: " + (doc.getString("driverName") ?: "Not set")
            }
        }.addOnFailureListener { e -> toast("Driver list failed: " + e.localizedMessage) }
        body.addView(space(12))
        val officeGroup = groupKey == "office_duty"
        val students = groupRef.collection("students")
        body.addView(label(if (officeGroup) "ADD OFFICE PASSENGER" else "GROUP STUDENT MANAGEMENT", 15f, gold, true))
        body.addView(label("Open the form only when you need to add someone.", 11f, Color.LTGRAY))
        val addPerson = button(if (officeGroup) "＋  ADD OFFICE PASSENGER" else "＋  ADD STUDENT")
        addPerson.setOnClickListener {
            val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)) }
            fun field(hint: String): EditText {
                val edit = input(hint); form.addView(edit); form.addView(space(6)); return edit
            }
            val name = field(if (officeGroup) "Passenger full name" else "Student full name")
            val guardian = field(if (officeGroup) "Company / contact person" else "Parent / guardian name")
            val phone = field("Contact phone number")
            val pickup = field("Pickup address")
            val pickupUrl = field("Pickup Google Maps URL (optional)")
            val drop = field("Drop / office address")
            val dropUrl = field("Drop Google Maps URL (optional)")
            val pickupTime = field("Pickup time")
            val dropTime = field("Drop time")
            val scroll = ScrollView(this).apply { addView(form) }
            val dialog = AlertDialog.Builder(this).setTitle(if (officeGroup) "ADD OFFICE PASSENGER" else "ADD STUDENT TO GROUP")
                .setView(scroll).setNegativeButton("CANCEL", null).setPositiveButton("SAVE", null).create()
            dialog.setOnShowListener {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val n = name.text.toString().trim()
                    val g = guardian.text.toString().trim()
                    val p = phone.text.toString().trim()
                    val pu = pickup.text.toString().trim()
                    val dr = drop.text.toString().trim()
                    if (n.isBlank() || g.isBlank() || p.isBlank() || pu.isBlank() || dr.isBlank()) {
                        toast("Enter name, contact, phone, pickup and drop details."); return@setOnClickListener
                    }
                    val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    saveButton.isEnabled = false
                    students.get().addOnSuccessListener { existing ->
                        if (existing.size() >= 10) {
                            saveButton.isEnabled = true
                            toast("This group already has 10 entries."); return@addOnSuccessListener
                        }
                        val row = hashMapOf<String, Any>(
                            "studentName" to n, "parentName" to g, "parentPhone" to p,
                            "pickupAddress" to pu, "pickupMapUrl" to pickupUrl.text.toString().trim(),
                            "dropAddress" to dr, "dropMapUrl" to dropUrl.text.toString().trim(),
                            "pickupTime" to pickupTime.text.toString().trim(), "dropTime" to dropTime.text.toString().trim(),
                            "source" to "manual", "entryType" to if (officeGroup) "office_passenger" else "student",
                            "active" to true, "createdBy" to (auth.currentUser?.uid ?: ""),
                            "createdAt" to Timestamp.now(), "updatedAt" to Timestamp.now()
                        )
                        students.add(row).addOnSuccessListener {
                            dialog.dismiss(); toast(if (officeGroup) "Office passenger added" else "Student added")
                        }.addOnFailureListener { e ->
                            saveButton.isEnabled = true; toast("Save failed: ${e.localizedMessage}")
                        }
                    }.addOnFailureListener { e ->
                        saveButton.isEnabled = true; toast("Could not check group capacity: ${e.localizedMessage}")
                    }
                }
            }
            dialog.show()
        }
        body.addView(addPerson, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(space(8))
        val import = button("IMPORT EXISTING MONTHLY SCHEDULES")
        import.visibility = if (officeGroup) View.GONE else View.VISIBLE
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
        body.addView(label(if (officeGroup) "GROUP PASSENGERS" else "GROUP STUDENTS", 15f, gold, true))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        groupStudentsListener = students.addSnapshotListener { snap, error ->
            if (error != null) { toast("Student list failed: " + error.localizedMessage); return@addSnapshotListener }
            list.removeAllViews()
            val docs = snap?.documents.orEmpty()
            list.addView(label(docs.size.toString() + if (officeGroup) "/10 PASSENGERS" else "/10 STUDENTS", 12f, Color.LTGRAY, true))
            docs.forEach { d ->
                val item = card()
                item.addView(label(d.getString("studentName") ?: "Student", 14f, gold, true))
                item.addView(label((if (officeGroup) "Contact: " else "Parent: ") + d.getString("parentName").orEmpty() + " • " + d.getString("parentPhone").orEmpty(), 11f, Color.LTGRAY))
                item.addView(label("Pickup: " + d.getString("pickupTime").orEmpty() + " • " + d.getString("pickupAddress").orEmpty(), 11f, Color.WHITE))
                item.addView(label("Drop: " + d.getString("dropTime").orEmpty() + " • " + d.getString("dropAddress").orEmpty(), 11f, Color.WHITE))
                val quickActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val parentPhone = d.getString("parentPhone").orEmpty()
                if (parentPhone.isNotBlank()) quickActions.addView(dutyOutlineButton("CALL CONTACT") {
                    try { startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$parentPhone"))) }
                    catch (_: Exception) { toast("Unable to open phone dialer.") }
                }, LinearLayout.LayoutParams(0, dp(38), 1f))
                val pickupTarget = d.getString("pickupMapUrl").orEmpty().ifBlank { "geo:0,0?q=" + android.net.Uri.encode(d.getString("pickupAddress").orEmpty()) }
                quickActions.addView(dutyOutlineButton("PICKUP MAP") {
                    try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(pickupTarget))) }
                    catch (_: Exception) { toast("Unable to open pickup map.") }
                }, LinearLayout.LayoutParams(0, dp(38), 1f))
                val dropTarget = d.getString("dropMapUrl").orEmpty().ifBlank { "geo:0,0?q=" + android.net.Uri.encode(d.getString("dropAddress").orEmpty()) }
                quickActions.addView(dutyOutlineButton("DROP MAP") {
                    try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(dropTarget))) }
                    catch (_: Exception) { toast("Unable to open drop map.") }
                }, LinearLayout.LayoutParams(0, dp(38), 1f))
                item.addView(quickActions)
                item.addView(dutyOutlineButton(if (officeGroup) "EDIT PASSENGER DETAILS" else "EDIT STUDENT DETAILS") {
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
                    val dialog = AlertDialog.Builder(this).setTitle(if (officeGroup) "EDIT PASSENGER DETAILS" else "EDIT STUDENT DETAILS")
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
                            d.reference.update(mapOf(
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
                            )).addOnSuccessListener {
                                dialog.dismiss()
                                toast("Student details saved")
                            }.addOnFailureListener { e ->
                                saveButton.isEnabled = true
                                toast("Student save failed: " + e.localizedMessage)
                            }
                        }
                    }
                    dialog.show()
                }, LinearLayout.LayoutParams(-1, dp(40)))
                item.addView(dutyOutlineButton(if (officeGroup) "REMOVE PASSENGER" else "REMOVE STUDENT") { AlertDialog.Builder(this).setMessage(if (officeGroup) "Remove this passenger from the group?" else "Remove this student from the group?").setNegativeButton("CANCEL", null).setPositiveButton("REMOVE") { _, _ -> d.reference.delete().addOnSuccessListener { toast("Student removed") }.addOnFailureListener { e -> toast("Remove failed: " + e.localizedMessage) } }.show() })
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
                control.text = if (enabled) "DUTY GROUP ON" else "DUTY GROUP OFF"
                if (driver != null) assigned.text = "Assigned driver: ${driver.display()}"
                toast("$groupTitle: ${if (enabled) "ON" else "OFF"}")
            }
            .addOnFailureListener { error ->
                control.setOnCheckedChangeListener(null)
                control.isChecked = !enabled
                control.text = if (!enabled) "DUTY GROUP ON" else "DUTY GROUP OFF"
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

    private fun showDriverDutySchedules() {
        val uid = auth.currentUser?.uid ?: return
        db.collection("dutySchedules").whereEqualTo("driverUid", uid).get()
            .addOnSuccessListener { snapshot ->
                val schedules = snapshot.documents.sortedWith(
                    compareBy({ it.getString("scheduleKey") ?: "" }, { it.getString("pickupTime") ?: "" })
                )
                renderDriverDutySchedules(schedules)
            }
            .addOnFailureListener { e -> toast("Unable to load schedules: ${e.localizedMessage}") }
    }

    private fun renderDriverDutySchedules(schedules: List<com.google.firebase.firestore.DocumentSnapshot>) {
        currentWorkspace = "Driver Duty Schedules"
        renderShell("MY DUTY SCHEDULES", "PICKUP & DROP • Your assigned school and college duties.", true)

        body.addView(label("SCHOOL & COLLEGE STUDENTS", 18f, Color.WHITE, true))
        body.addView(label("Pickup and drop timings are highlighted. Map links stay hidden; use the navigation buttons.", 12f, Color.LTGRAY))
        body.addView(space(12))

        if (schedules.isEmpty()) {
            body.addView(label("No individual duty schedules assigned. Assigned student groups are shown below.", 12f, Color.LTGRAY))
            body.addView(space(8))
        } else {
            schedules.forEach { doc ->
                val title = doc.getString("title") ?: "School / College Duty"
                val month = doc.getString("monthLabel") ?: "Month not specified"
                val student = doc.getString("studentName") ?: "Student"
                val legacyUrl = doc.getString("locationUrl").orEmpty()
                val pickupAddress = doc.getString("pickupAddress") ?: doc.getString("location") ?: ""
                val dropAddress = doc.getString("dropAddress") ?: ""
                val pickupUrl = doc.getString("pickupMapUrl").orEmpty().ifBlank { legacyUrl }
                val dropUrl = doc.getString("dropMapUrl").orEmpty()
                val pickup = doc.getString("pickupTime") ?: "Not set"
                val drop = doc.getString("dropTime") ?: "Not set"

                val scheduleCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(13), dp(14), dp(13))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(panel)
                        setStroke(dp(1), Color.rgb(139, 91, 28))
                        cornerRadius = dp(14).toFloat()
                    }
                    elevation = dp(2).toFloat()
                }
                val heading = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                heading.addView(label("◆  $title", 15f, Color.WHITE, true),
                    LinearLayout.LayoutParams(0, -2, 1f))
                heading.addView(label("SCHOOL DUTY", 9f, gold, true))
                scheduleCard.addView(heading)
                scheduleCard.addView(space(4))
                scheduleCard.addView(label("$student  •  $month", 11f, Color.LTGRAY))
                scheduleCard.addView(space(12))

                val times = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                fun timeColumn(caption: String, value: String): LinearLayout {
                    return LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(4), dp(7), dp(4), dp(7))
                        addView(label(caption, 11f, gold, true).apply { gravity = Gravity.CENTER })
                        addView(space(4))
                        addView(label(value, 17f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
                    }
                }
                times.addView(timeColumn("PICKUP TIME", pickup), LinearLayout.LayoutParams(0, -2, 1f))
                val divider = View(this).apply {
                    setBackgroundColor(Color.rgb(139, 91, 28))
                }
                times.addView(divider, LinearLayout.LayoutParams(dp(1), dp(44)))
                times.addView(timeColumn("DROP TIME", drop), LinearLayout.LayoutParams(0, -2, 1f))
                scheduleCard.addView(times)
                scheduleCard.addView(space(10))

                val actions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                actions.addView(dutyOutlineButton("NAVIGATE TO PICKUP") {
                    openScheduleLocation(pickupUrl, "pickup", pickupAddress)
                }, LinearLayout.LayoutParams(0, dp(44), 1f))
                actions.addView(space(8))
                actions.addView(dutyOutlineButton("NAVIGATE TO DROP") {
                    openScheduleLocation(dropUrl.ifBlank { if (dropAddress.isBlank()) legacyUrl else "" }, "drop", dropAddress)
                }, LinearLayout.LayoutParams(0, dp(44), 1f))
                scheduleCard.addView(actions)
                body.addView(scheduleCard, LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = dp(12)
                })
            }
        }

        body.addView(space(14))
        renderAssignedDutyGroups(body)

        body.addView(space(4))
        body.addView(dutyOutlineButton("←  BACK TO DUTY DASHBOARD") { renderHome() },
            LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun renderAssignedDutyGroups(container: LinearLayout) {
        val uid = auth.currentUser?.uid ?: return
        container.addView(label("ASSIGNED STUDENT GROUPS", 16f, gold, true))
        container.addView(label("Pickup and drop checkpoints for your assigned student groups.", 12f, Color.DKGRAY))
        container.addView(dutyOutlineButton("↻  REFRESH DASHBOARD") { showDriverDutySchedules() }, LinearLayout.LayoutParams(-1, dp(42)))
        container.addView(space(8))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(list)

        // Only the six supported duty keys belong on the driver schedule page.
        // Group by dutyKey as well as document ID so legacy duplicate control
        // documents cannot render the same duty group more than once.
        val canonicalKeys = setOf(
            "anjuman_school_morning", "anjuman_school_afternoon",
            "siet_college_morning", "siet_college_afternoon",
            "ahi_academy_morning", "ahi_academy_afternoon"
        )
        db.collection("dutyGroupControls").whereEqualTo("driverUid", uid).get()
            .addOnSuccessListener { groups ->
                list.removeAllViews()
                val uniqueGroups = groups.documents
                    .mapNotNull { doc ->
                        val key = doc.getString("dutyKey")?.takeIf { it.isNotBlank() } ?: doc.id
                        if (key !in canonicalKeys) null else key to doc
                    }
                    .distinctBy { it.first }
                    .sortedBy { it.first }

                if (uniqueGroups.isEmpty()) {
                    list.addView(empty("No student groups are assigned to you."))
                    return@addOnSuccessListener
                }

                uniqueGroups.forEach { (key, group) ->
                    group.reference.collection("students").whereEqualTo("active", true).get()
                        .addOnSuccessListener { students ->
                            // Older admin flows may have created duplicate student
                            // documents. Collapse exact identity/schedule duplicates
                            // for display only; never modify or delete Firestore data.
                            val uniqueStudents = students.documents.distinctBy { student ->
                                val studentUid = student.getString("studentUid")
                                    ?: student.getString("parentUid")
                                if (!studentUid.isNullOrBlank()) {
                                    listOf(
                                        studentUid,
                                        student.getString("studentName").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("pickupTime").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("dropTime").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("pickupAddress").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("dropAddress").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("pickupMapUrl").orEmpty().trim(),
                                        student.getString("dropMapUrl").orEmpty().trim()
                                    ).joinToString("|")
                                } else {
                                    listOf(
                                        student.getString("studentName").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("pickupTime").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("dropTime").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("pickupAddress").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("dropAddress").orEmpty().trim().lowercase(Locale.ROOT),
                                        student.getString("pickupMapUrl").orEmpty().trim(),
                                        student.getString("dropMapUrl").orEmpty().trim()
                                    ).joinToString("|")
                                }
                            }

                            // Do not show empty SIET/AHI/Anjuman cards.
                            if (uniqueStudents.isEmpty()) return@addOnSuccessListener

                            val groupCard = LinearLayout(this).apply {
                                orientation = LinearLayout.VERTICAL
                                setPadding(dp(14), dp(14), dp(14), dp(14))
                                background = android.graphics.drawable.GradientDrawable().apply {
                                    setColor(Color.WHITE)
                                    setStroke(dp(1), Color.rgb(218, 222, 228))
                                    cornerRadius = dp(18).toFloat()
                                }
                                elevation = dp(3).toFloat()
                            }
                            val groupEnabled = group.getBoolean("enabled") == true
                            val pickupTimingEnabled = group.getBoolean("pickupTimingEnabled") != false
                            val dropTimingEnabled = group.getBoolean("dropTimingEnabled") != false
                            groupCard.addView(label(group.getString("dutyTitle") ?: group.id, 16f, Color.rgb(20, 24, 31), true))
                            groupCard.addView(label(
                                "PICKUP TIMING: ${if (pickupTimingEnabled) "ON" else "OFF"}  •  DROP TIMING: ${if (dropTimingEnabled) "ON" else "OFF"}",
                                10f, Color.DKGRAY, true
                            ))
                            groupCard.addView(label(
                                if (groupEnabled) "DUTY GROUP ON" else "DUTY GROUP OFF • Contact Admin to enable",
                                11f,
                                if (groupEnabled) Color.rgb(0, 150, 65) else Color.DKGRAY,
                                true
                            ))
                            uniqueStudents.forEach { student ->
                                val row = LinearLayout(this).apply {
                                    orientation = LinearLayout.VERTICAL
                                    setPadding(dp(10), dp(10), dp(10), dp(10))
                                    background = android.graphics.drawable.GradientDrawable().apply {
                                        setColor(Color.rgb(247, 248, 250))
                                        setStroke(dp(1), Color.rgb(226, 229, 234))
                                        cornerRadius = dp(13).toFloat()
                                    }
                                }
                                val studentName = student.getString("studentName") ?: "Student"
                                val pickupStatus = student.getString("pickupStatus") ?: "Waiting for pickup"
                                row.addView(label(studentName, 15f, Color.rgb(18, 22, 29), true))
                                val pickupUrl = student.getString("pickupMapUrl").orEmpty()
                                val dropUrl = student.getString("dropMapUrl").orEmpty()
                                val parentPhone = (student.getString("parentPhone") ?: student.getString("guardianPhone") ?: student.getString("contactPhone")).orEmpty()
                                row.addView(dutyOutlineButton("☎  CALL FAMILY") {
                                    if (parentPhone.isBlank()) toast("Family contact number has not been added by Admin.")
                                    else try { startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$parentPhone"))) }
                                    catch (e: Exception) { toast("Unable to open phone dialer: ${e.localizedMessage}") }
                                }.apply { isEnabled = parentPhone.isNotBlank() && groupEnabled }, LinearLayout.LayoutParams(-1, dp(40)))
                                row.addView(space(5))
                                if (pickupTimingEnabled) {
                                    row.addView(label("Pickup: " + student.getString("pickupTime").orEmpty() + " • " + student.getString("pickupAddress").orEmpty(), 11f, Color.DKGRAY))
                                    row.addView(label("Status: " + pickupStatus, 12f, Color.rgb(157, 112, 0), true))
                                    row.addView(dutyOutlineButton("NAVIGATE TO PICKUP") { openScheduleLocation(pickupUrl, "pickup", student.getString("pickupAddress").orEmpty()) }.apply { isEnabled = groupEnabled }, LinearLayout.LayoutParams(-1, dp(40)))
                                    row.addView(space(4))
                                    row.addView(dutyOutlineButton("MARK PICKUP ARRIVED / CHILD ONBOARD") {
                                        val next = if (pickupStatus == "Waiting for pickup") "Pickup arrived" else "Child onboard"
                                        student.reference.update(mapOf("pickupStatus" to next, "pickupUpdatedAt" to Timestamp.now(), "updatedAt" to Timestamp.now()))
                                            .addOnSuccessListener { toast(studentName + ": " + next); showDriverDutySchedules() }
                                            .addOnFailureListener { e -> toast("Pickup update failed: " + e.localizedMessage) }
                                    }.apply { isEnabled = groupEnabled }, LinearLayout.LayoutParams(-1, dp(40)))
                                } else {
                                    row.addView(label("PICKUP TIMING DISABLED BY ADMIN", 11f, Color.GRAY, true))
                                }
                                if (dropTimingEnabled) {
                                    row.addView(label("Drop: " + student.getString("dropTime").orEmpty() + " • " + student.getString("dropAddress").orEmpty(), 11f, Color.DKGRAY))
                                    row.addView(dutyOutlineButton("NAVIGATE TO DROP") { openScheduleLocation(dropUrl, "drop", student.getString("dropAddress").orEmpty()) }.apply { isEnabled = groupEnabled }, LinearLayout.LayoutParams(-1, dp(40)))
                                    row.addView(space(4))
                                    row.addView(dutyOutlineButton("MARK CHILD DROPPED OFF") {
                                        student.reference.update(mapOf("dropStatus" to "Dropped off", "dropUpdatedAt" to Timestamp.now(), "updatedAt" to Timestamp.now()))
                                            .addOnSuccessListener { toast(studentName + " dropped off"); showDriverDutySchedules() }
                                            .addOnFailureListener { e -> toast("Drop update failed: " + e.localizedMessage) }
                                    }.apply { isEnabled = groupEnabled }, LinearLayout.LayoutParams(-1, dp(40)))
                                } else {
                                    row.addView(label("DROP TIMING DISABLED BY ADMIN", 11f, Color.GRAY, true))
                                }
                                groupCard.addView(row)
                                groupCard.addView(space(8))
                            }
                            list.addView(groupCard)
                            list.addView(space(10))
                        }
                        .addOnFailureListener { e ->
                            list.addView(empty("Unable to load students for " + (group.getString("dutyTitle") ?: group.id) + ": " + e.localizedMessage))
                        }
                }
            }
            .addOnFailureListener { e ->
                list.removeAllViews()
                list.addView(empty("Unable to load assigned groups: " + e.localizedMessage))
            }
    }
    private fun saveGroupTimingSetting(
        groupRef: com.google.firebase.firestore.DocumentReference,
        groupKey: String,
        groupTitle: String,
        field: String,
        enabled: Boolean,
        control: Switch
    ) {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            control.isChecked = !enabled
            toast("Please sign in again.")
            return
        }
        control.isEnabled = false
        groupRef.get().addOnSuccessListener { saved ->
            val changes = hashMapOf<String, Any>(
                "dutyKey" to groupKey,
                "dutyTitle" to (saved.getString("dutyTitle")?.takeIf { it.isNotBlank() } ?: groupTitle),
                "enabled" to (saved.getBoolean("enabled") ?: false),
                "updatedBy" to uid,
                "updatedAt" to Timestamp.now(),
                field to enabled
            )
            saved.getString("driverUid")?.let { changes["driverUid"] = it }
            saved.getString("driverName")?.let { changes["driverName"] = it }
            groupRef.set(changes, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener {
                    control.isEnabled = true
                    toast(if (enabled) field.removeSuffix("Enabled").replaceFirstChar { it.uppercase() } + " timing ON" else field.removeSuffix("Enabled").replaceFirstChar { it.uppercase() } + " timing OFF")
                }
                .addOnFailureListener { error ->
                    control.isChecked = !enabled
                    control.isEnabled = true
                    toast("Timing setting failed: ${error.localizedMessage}")
                }
        }.addOnFailureListener { error ->
            control.isChecked = !enabled
            control.isEnabled = true
            toast("Could not load group settings: ${error.localizedMessage}")
        }
    }

    private fun dutyOutlineButton(textValue: String, onAction: () -> Unit): Button {
        return Button(this).apply {
            text = textValue
            textSize = 12f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(gold)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), Color.rgb(154, 99, 29))
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(8), dp(4), dp(8), dp(4))
            minHeight = dp(48)
            stateListAnimator = null
            setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); onAction() }
        }
    }

    private fun openScheduleLocation(url: String, leg: String, address: String = "") {
        val target = url.trim()
        try {
            val intent = if (target.isNotBlank()) {
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(target))
            } else if (address.isNotBlank()) {
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                    "google.navigation:q=" + android.net.Uri.encode(address) + "&mode=d"
                ))
            } else {
                toast("Admin has not added a $leg address or map link for this schedule.")
                return
            }
            intent.setPackage("com.google.android.apps.maps")
            if (intent.resolveActivity(packageManager) == null) intent.setPackage(null)
            startActivity(intent)
        } catch (e: Exception) {
            if (address.isNotBlank()) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                        "https://www.google.com/maps/dir/?api=1&destination=" + android.net.Uri.encode(address)
                    )))
                } catch (_: Exception) { toast("Unable to open $leg navigation: ${e.localizedMessage}") }
            } else toast("Unable to open $leg navigation: ${e.localizedMessage}")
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
        renderShell("Admin workspace", "Approve Driver applications, review bookings and create cloud trip assignments.", true)

        body.addView(label("DRIVER APPROVAL", 13f, gold, true))
        body.addView(label("Review new Driver applications. Only approved Drivers can be assigned to trips and duty schedules.", 12f, Color.LTGRAY))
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
                        application.addView(label(applicant.getString("displayName") ?: "New Driver", 16f, Color.WHITE, true))
                        application.addView(label(applicant.getString("email") ?: "", 12f, Color.LTGRAY))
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
        body.addView(label("Review School, College and Office transport requests.", 12f, Color.LTGRAY))
        body.addView(button("OPEN BOOKING APPROVALS").apply {
            setOnClickListener { renderBookingApprovals() }
        }, LinearLayout.LayoutParams(-1, dp(46)))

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
                    item.addView(label(doc.getString("passengerName") ?: "Passenger", 15f, Color.WHITE, true))
                    item.addView(label(doc.getString("institutionName") ?: "", 12f, Color.LTGRAY))
                    item.addView(label("Pickup: ${doc.getString("pickupAddress") ?: ""} • ${doc.getString("pickupTime") ?: ""}", 11f, Color.LTGRAY))
                    item.addView(label("Drop: ${doc.getString("dropAddress") ?: ""} • ${doc.getString("dropTime") ?: ""}", 11f, Color.LTGRAY))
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

    private fun renderUserApprovals() {
        if (currentRole != "admin") {
            toast("Only Admin can approve user accounts")
            return
        }
        currentWorkspace = "User Approvals"
        approvalsListener?.remove()
        renderShell("APPROVAL CENTRE", "One place to review Parent, College Student and Driver registrations.", true)

        val intro = card()
        intro.addView(label("PENDING ACCOUNT REGISTRATIONS", 14f, gold, true))
        intro.addView(label("Choose a registration category to review its own approval list.", 12f, Color.LTGRAY))
        body.addView(intro)
        body.addView(space(10))

        val totals = label("Loading registration totals…", 12f, Color.LTGRAY, true)
        body.addView(totals)
        body.addView(space(10))

        fun categoryCard(title: String, subtitle: String, role: String) {
            val item = card()
            item.addView(label(title, 16f, gold, true))
            item.addView(label(subtitle, 12f, Color.LTGRAY))
            item.addView(space(8))
            item.addView(dutyOutlineButton("OPEN $title LIST  ›") {
                renderApprovalCategory(role)
            }, LinearLayout.LayoutParams(-1, dp(46)))
            body.addView(item)
            body.addView(space(9))
        }

        categoryCard("PARENT & SCHOOL STUDENT APPROVALS", "Review parent accounts together with their linked school student / child details.", "parent")
        categoryCard("COLLEGE STUDENT APPROVALS", "Review college student registrations and institution details.", "student")
        categoryCard("DRIVER APPROVALS", "Review driver profiles and available licence / vehicle details.", "driver")

        val officeCard = card()
        officeCard.addView(label("OFFICE DUTY BOOKING APPROVALS", 16f, gold, true))
        officeCard.addView(label("Review company and office passenger transport booking requests separately from account registrations.", 12f, Color.LTGRAY))
        officeCard.addView(space(8))
        officeCard.addView(dutyOutlineButton("OPEN OFFICE DUTY APPROVAL LIST  ›") {
            renderOfficeDutyApprovals()
        }, LinearLayout.LayoutParams(-1, dp(46)))
        body.addView(officeCard)
        body.addView(space(9))

        approvalsListener = db.collection("users").addSnapshotListener { snapshot, error ->
            if (error != null) {
                totals.text = "Registration totals unavailable: ${error.localizedMessage}"
                return@addSnapshotListener
            }
            val accounts = snapshot?.documents.orEmpty()
            fun categoryOf(doc: com.google.firebase.firestore.DocumentSnapshot): String {
                val status = (doc.getString("role") ?: "pending").trim().lowercase(Locale.getDefault())
                return doc.getString("requestedRole")?.trim()?.lowercase(Locale.getDefault())
                    ?: when (status) {
                        "parent", "student", "driver" -> status
                        "pending", "rejected", "" -> "parent"
                        else -> status
                    }
            }
            val parents = accounts.count { categoryOf(it) == "parent" }
            val students = accounts.count { categoryOf(it) == "student" }
            val drivers = accounts.count { categoryOf(it) == "driver" }
            val pending = accounts.count { (it.getString("role") ?: "pending").equals("pending", true) }
            totals.text = "REGISTERED TOTAL • ${accounts.size}   PENDING • $pending\nPARENTS $parents     COLLEGE STUDENTS $students     DRIVERS $drivers"
        }

        body.addView(space(12))
        body.addView(dutyOutlineButton("← BACK TO ADMIN DASHBOARD") { renderHome() },
            LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun renderApprovalCategory(requestedRole: String) {
        if (currentRole != "admin" || requestedRole !in listOf("parent", "student", "driver")) {
            toast("Admin access required.")
            return
        }
        approvalsListener?.remove()
        val heading = when (requestedRole) {
            "parent" -> "PARENT & SCHOOL STUDENT APPROVAL LIST"
            "student" -> "COLLEGE STUDENT APPROVAL LIST"
            else -> "DRIVER APPROVAL LIST"
        }
        currentWorkspace = heading
        renderShell(heading, "Review each registration before assigning an account role.", true)

        val summary = label("Loading pending registrations…", 12f, Color.LTGRAY, true)
        body.addView(summary)
        body.addView(space(8))
        val refresh = button("↻  REFRESH LIST")
        refresh.setOnClickListener { renderApprovalCategory(requestedRole) }
        body.addView(refresh, LinearLayout.LayoutParams(-1, dp(44)))
        body.addView(space(10))

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        approvalsListener = db.collection("users")
            .addSnapshotListener { snapshot, error ->
                list.removeAllViews()
                if (error != null) {
                    summary.text = "Unable to load registrations."
                    list.addView(empty("Unable to load approval list: ${error.localizedMessage}"))
                    return@addSnapshotListener
                }
                // Read all user profiles. Pending-only queries hid approved drivers
                // that already appear in the duty assignment selector.
                val applicants = snapshot?.documents.orEmpty()
                    .filter { doc ->
                        val status = (doc.getString("role") ?: "pending").trim().lowercase(Locale.getDefault())
                        val savedRequest = doc.getString("requestedRole")?.trim()?.lowercase(Locale.getDefault()).orEmpty()
                        val legacyType = (doc.getString("accountType") ?: doc.getString("userType") ?: "")
                            .trim().lowercase(Locale.getDefault())
                        val category = when {
                            savedRequest in listOf("parent", "student", "driver") -> savedRequest
                            legacyType.contains("college") || legacyType == "student" -> "student"
                            legacyType.contains("driver") -> "driver"
                            legacyType.contains("parent") || legacyType.contains("school") -> "parent"
                            status in listOf("parent", "student", "driver") -> status
                            status == "pending" || status == "rejected" || status.isBlank() -> "parent"
                            else -> status
                        }
                        category == requestedRole
                    }
                    .sortedBy { it.getString("displayName") ?: it.getString("email") ?: it.id }
                fun accountStatus(doc: com.google.firebase.firestore.DocumentSnapshot): String {
                    val role = (doc.getString("role") ?: "pending").trim().lowercase(Locale.getDefault())
                    return when {
                        role == "pending" -> "PENDING"
                        role == "rejected" -> "REJECTED"
                        role == requestedRole -> "APPROVED"
                        else -> role.uppercase(Locale.getDefault())
                    }
                }
                val pendingCount = applicants.count { accountStatus(it) == "PENDING" }
                val approvedCount = applicants.count { accountStatus(it) == "APPROVED" }
                val rejectedCount = applicants.count { accountStatus(it) == "REJECTED" }
                summary.text = "ACCOUNTS • ${applicants.size}     PENDING • $pendingCount     APPROVED • $approvedCount     REJECTED • $rejectedCount"
                if (applicants.isEmpty()) {
                    list.addView(empty("No registered ${heading.removeSuffix(" APPROVAL LIST").lowercase(Locale.getDefault())} accounts found."))
                } else {
                    applicants.forEach { doc ->
                        val item = card()
                        val status = accountStatus(doc)
                        val hiddenApprovalFields = setOf("uid", "role", "requestedRole", "approvedAt", "password", "passwordHash", "token", "fcmToken", "deviceToken")
                        val registrationFields = doc.data.orEmpty().entries
                            .filter { (key, _) ->
                                key.lowercase(Locale.getDefault()) !in hiddenApprovalFields &&
                                    !key.lowercase(Locale.getDefault()).contains("password") &&
                                    !key.lowercase(Locale.getDefault()).contains("token")
                            }
                            .sortedBy { it.key }
                        item.addView(label(doc.getString("displayName") ?: doc.getString("email") ?: "Registered account", 16f, Color.WHITE, true))
                        item.addView(label("ACCOUNT ID • ${doc.id}", 10f, Color.LTGRAY))
                        item.addView(space(6))
                        registrationFields.forEach { (key, value) ->
                            item.addView(label(approvalFieldTitle(key).uppercase(Locale.getDefault()), 10f, gold, true))
                            item.addView(label(formatApprovalValue(value), 13f, Color.WHITE))
                            item.addView(space(5))
                        }
                        item.addView(label("ACCOUNT TYPE", 10f, gold, true))
                        item.addView(label(requestedRole.uppercase(Locale.getDefault()), 13f, Color.WHITE))
                        item.addView(space(5))
                        item.addView(label("ACCOUNT STATUS", 10f, gold, true))
                        item.addView(label(status, 13f, if (status == "PENDING") gold else Color.LTGRAY, true))
                        item.addView(space(5))
                        item.addView(dutyOutlineButton("VIEW FULL REGISTRATION") {
                            val details = buildString {
                                appendLine("Z-CAB REGISTRATION DETAILS")
                                appendLine("Account ID: ${doc.id}")
                                appendLine("Account type: ${requestedRole.uppercase(Locale.getDefault())}")
                                registrationFields.forEach { (key, value) ->
                                    appendLine("${approvalFieldTitle(key)}: ${formatApprovalValue(value)}")
                                }
                                appendLine("Account status: $status")
                            }
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Complete registration details")
                                .setMessage(details)
                                .setPositiveButton("CLOSE", null)
                                .show()
                        }, LinearLayout.LayoutParams(-1, dp(42)))
                        if (status == "PENDING") {
                            item.addView(space(6))
                            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                            actions.addView(button("APPROVE").apply {
                                setOnClickListener {
                                    isEnabled = false
                                    updateAccountRole(doc.id, requestedRole)
                                }
                            }, LinearLayout.LayoutParams(0, dp(44), 1f))
                            actions.addView(space(8))
                            actions.addView(dutyOutlineButton("REJECT") {
                                AlertDialog.Builder(this@MainActivity)
                                    .setTitle("Reject registration?")
                                    .setMessage("Reject ${doc.getString("displayName") ?: "this account"}?")
                                    .setNegativeButton("CANCEL", null)
                                    .setPositiveButton("REJECT") { _, _ -> rejectAccount(doc.id) }
                                    .show()
                            }, LinearLayout.LayoutParams(0, dp(44), 1f))
                            item.addView(actions)
                        }
                        list.addView(item)
                        list.addView(space(10))
                    }
                }
            }

        body.addView(space(12))
        body.addView(dutyOutlineButton("← BACK TO APPROVAL CENTRE") { renderUserApprovals() },
            LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun approvalFieldTitle(key: String): String {
        return Regex("([a-z])([A-Z])").replace(key) { match ->
            "${match.groupValues[1]} ${match.groupValues[2]}"
        }.replace('_', ' ')
            .trim()
            .split(Regex("\\s+"))
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase(Locale.getDefault()) } }
    }

    private fun formatApprovalValue(value: Any?): String {
        return when (value) {
            null -> "Not provided"
            is Timestamp -> formatIst(value.toDate())
            is Date -> formatIst(value)
            is List<*> -> value.joinToString(", ") { it?.toString() ?: "" }.ifBlank { "Not provided" }
            is Map<*, *> -> value.entries.joinToString("\n") { "${it.key}: ${it.value}" }.ifBlank { "Not provided" }
            else -> value.toString().ifBlank { "Not provided" }
        }
    }

    private fun rejectAccount(uid: String) {
        if (currentRole != "admin" || uid == auth.currentUser?.uid) {
            toast("This account action is not permitted.")
            return
        }
        db.collection("users").document(uid).update(mapOf(
            "role" to "rejected",
            "approvedAt" to Timestamp.now()
        )).addOnSuccessListener {
            toast("Registration rejected.")
        }.addOnFailureListener { error ->
            toast("Rejection failed: ${error.localizedMessage}")
        }
    }

    private fun renderBookingApprovals() {
        if (currentRole != "admin") { toast("Only Admin can approve booking requests."); return }
        currentWorkspace = "Booking Approvals"
        approvalsListener?.remove()
        renderShell("BOOKING APPROVALS", "Review School, College and Office transport requests.", true)
        body.addView(label("BOOKING DETAILS • ADMIN REVIEW", 13f, gold, true))
        body.addView(label("Filter requests by status. Open each card for complete booking details.", 11f, Color.LTGRAY))
        val summary = label("Loading booking requests…", 12f, Color.LTGRAY, true)
        body.addView(summary); body.addView(space(8))
        val filters = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(filters); body.addView(space(8)); body.addView(list)
        var allBookings: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()
        var selectedFilter = "ALL"
        fun drawBookings() {
            list.removeAllViews()
            val filtered = allBookings.filter { selectedFilter == "ALL" || (it.getString("status") ?: "Pending").equals(selectedFilter, true) }
            if (filtered.isEmpty()) {
                list.addView(empty(if (allBookings.isEmpty()) "No booking requests yet." else "No $selectedFilter booking requests."))
                return
            }
            filtered.forEach { doc ->
                val item = card()
                val status = doc.getString("status") ?: "Pending"
                val type = doc.getString("bookingType") ?: "Transport"
                val passenger = doc.getString("passengerName") ?: "Passenger"
                val institution = doc.getString("institutionName").orEmpty()
                item.addView(label("$type • ${doc.getString("monthLabel").orEmpty()}", 11f, gold, true))
                item.addView(label(passenger, 16f, Color.WHITE, true))
                item.addView(label(institution.ifBlank { "Institution not provided" }, 12f, Color.LTGRAY))
                item.addView(label("PICKUP • ${doc.getString("pickupTime").orEmpty()}  |  DROP • ${doc.getString("dropTime").orEmpty()}", 11f, Color.LTGRAY))
                item.addView(label("STATUS • ${status.uppercase(Locale.getDefault())}", 12f, gold, true))
                val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
                fun detail(title: String, value: String) {
                    details.addView(label(title.uppercase(Locale.getDefault()), 10f, gold, true))
                    details.addView(label(value.ifBlank { "Not provided" }, 12f, Color.WHITE))
                    details.addView(space(4))
                }
                detail("Booking ID", doc.id)
                detail("Booking type", type)
                detail("Month / year", doc.getString("monthLabel").orEmpty())
                detail("Student / passenger", passenger)
                detail("School / college / office", institution)
                detail("Parent / contact", doc.getString("contactNumber").orEmpty())
                detail("Pickup location", doc.getString("pickupAddress").orEmpty())
                detail("Pickup time", doc.getString("pickupTime").orEmpty())
                detail("Drop location", doc.getString("dropAddress").orEmpty())
                detail("Drop time", doc.getString("dropTime").orEmpty())
                detail("Parent account", doc.getString("parentName").orEmpty())
                detail("Additional details", doc.getString("notes").orEmpty())
                item.addView(dutyOutlineButton("VIEW FULL BOOKING DETAILS  ▾") {
                    details.visibility = if (details.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                }, LinearLayout.LayoutParams(-1, dp(40)))
                item.addView(details)
                if (status.equals("Pending", true)) {
                    val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    actions.addView(button("APPROVE").apply { setOnClickListener { updateBookingStatus(doc.id, "Approved") } },
                        LinearLayout.LayoutParams(0, dp(42), 1f))
                    actions.addView(space(8))
                    actions.addView(dutyOutlineButton("REJECT") { updateBookingStatus(doc.id, "Rejected") },
                        LinearLayout.LayoutParams(0, dp(42), 1f))
                    item.addView(space(6)); item.addView(actions)
                }
                list.addView(item); list.addView(space(8))
            }
        }
        listOf("ALL", "PENDING", "APPROVED", "REJECTED").forEach { filter ->
            filters.addView(dutyOutlineButton(filter) {
                selectedFilter = filter
                drawBookings()
            }, LinearLayout.LayoutParams(0, dp(40), 1f))
        }
        approvalsListener = db.collection("bookings")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    summary.text = "Booking list unavailable"
                    list.removeAllViews()
                    list.addView(empty("Unable to load booking requests: ${error.localizedMessage}"))
                    return@addSnapshotListener
                }
                allBookings = snapshot?.documents.orEmpty()
                val pending = allBookings.count { (it.getString("status") ?: "Pending").equals("Pending", true) }
                val approved = allBookings.count { (it.getString("status") ?: "").equals("Approved", true) }
                val rejected = allBookings.count { (it.getString("status") ?: "").equals("Rejected", true) }
                summary.text = "TOTAL • ${allBookings.size}   PENDING • $pending   APPROVED • $approved   REJECTED • $rejected"
                drawBookings()
            }
    }

    private fun renderOfficeDutyApprovals() {
        if (currentRole != "admin") { toast("Only Admin can approve office duty bookings."); return }
        currentWorkspace = "Office Duty Booking Approvals"
        approvalsListener?.remove()
        renderShell("OFFICE DUTY APPROVALS", "Review company and office passenger transport requests.", true)
        val summary = label("Loading office duty requests…", 12f, Color.LTGRAY, true)
        body.addView(summary); body.addView(space(8))
        val filters = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(filters); body.addView(space(8)); body.addView(list)
        var officeBookings: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()
        var selectedFilter = "ALL"
        fun drawOfficeBookings() {
            list.removeAllViews()
            val filtered = officeBookings.filter { selectedFilter == "ALL" || (it.getString("status") ?: "Pending").equals(selectedFilter, true) }
            if (filtered.isEmpty()) {
                list.addView(empty(if (officeBookings.isEmpty()) "No Office Duty bookings found." else "No $selectedFilter office duty bookings."))
                return
            }
            filtered.forEach { doc ->
                val item = card()
                val passenger = doc.getString("passengerName") ?: "Office passenger"
                val status = doc.getString("status") ?: "Pending"
                item.addView(label(passenger, 16f, Color.WHITE, true))
                item.addView(label(doc.getString("institutionName") ?: "Company / office", 12f, Color.LTGRAY))
                item.addView(label("CONTACT • ${doc.getString("contactNumber").orEmpty()}", 11f, Color.LTGRAY))
                item.addView(label("PICKUP • ${doc.getString("pickupTime").orEmpty()}   DROP • ${doc.getString("dropTime").orEmpty()}", 11f, Color.LTGRAY))
                item.addView(label("STATUS • ${status.uppercase(Locale.getDefault())}", 12f, gold, true))
                val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
                details.addView(space(6))
                val hidden = setOf("password", "passwordhash", "token", "fcmtoken", "devicetoken")
                doc.data.orEmpty().entries
                    .filter { (key, _) ->
                        key.lowercase(Locale.getDefault()) !in hidden &&
                            !key.lowercase(Locale.getDefault()).contains("password") &&
                            !key.lowercase(Locale.getDefault()).contains("token")
                    }
                    .sortedBy { it.key }
                    .forEach { (key, value) ->
                        details.addView(label(approvalFieldTitle(key).uppercase(Locale.getDefault()), 10f, gold, true))
                        details.addView(label(formatApprovalValue(value), 12f, Color.WHITE))
                        details.addView(space(4))
                    }
                item.addView(dutyOutlineButton("VIEW FULL OFFICE BOOKING  ▾") {
                    details.visibility = if (details.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                }, LinearLayout.LayoutParams(-1, dp(40)))
                item.addView(details)
                if (status.equals("Pending", true)) {
                    val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    actions.addView(button("APPROVE").apply {
                        setOnClickListener { updateBookingStatus(doc.id, "Approved") }
                    }, LinearLayout.LayoutParams(0, dp(42), 1f))
                    actions.addView(space(8))
                    actions.addView(dutyOutlineButton("REJECT") {
                        AlertDialog.Builder(this@MainActivity).setTitle("Reject office duty booking?")
                            .setMessage("Reject booking ${doc.id}?").setNegativeButton("CANCEL", null)
                            .setPositiveButton("REJECT") { _, _ -> updateBookingStatus(doc.id, "Rejected") }.show()
                    }, LinearLayout.LayoutParams(0, dp(42), 1f))
                    item.addView(space(6)); item.addView(actions)
                }
                list.addView(item); list.addView(space(8))
            }
        }
        listOf("ALL", "PENDING", "APPROVED", "REJECTED").forEach { filter ->
            filters.addView(dutyOutlineButton(filter) {
                selectedFilter = filter; drawOfficeBookings()
            }, LinearLayout.LayoutParams(0, dp(40), 1f))
        }
        approvalsListener = db.collection("bookings").addSnapshotListener { snapshot, error ->
            if (error != null) {
                summary.text = "Unable to load office duty bookings."
                list.removeAllViews(); list.addView(empty("Booking list error: ${error.localizedMessage}"))
                return@addSnapshotListener
            }
            officeBookings = snapshot?.documents.orEmpty().filter { doc ->
                val type = (doc.getString("bookingType") ?: "").trim().lowercase(Locale.getDefault())
                type == "office" || type == "office duty" || type == "work" || type == "company"
            }.sortedByDescending { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
            val pending = officeBookings.count { (it.getString("status") ?: "Pending").equals("Pending", true) }
            val approved = officeBookings.count { (it.getString("status") ?: "").equals("Approved", true) }
            val rejected = officeBookings.count { (it.getString("status") ?: "").equals("Rejected", true) }
            summary.text = "OFFICE BOOKINGS • ${officeBookings.size}   PENDING • $pending   APPROVED • $approved   REJECTED • $rejected"
            drawOfficeBookings()
        }
        body.addView(space(12))
        body.addView(dutyOutlineButton("← BACK TO APPROVAL CENTRE") { renderUserApprovals() },
            LinearLayout.LayoutParams(-1, dp(48)))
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
            setBackgroundColor(Color.rgb(242, 244, 248))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(14), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(25, 28, 35))
                cornerRadius = dp(18).toFloat()
            }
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
                setBackgroundColor(Color.WHITE)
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
            setBackgroundColor(Color.WHITE)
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
            progress.addView(label(item, 13f, if (index == 0) gold else Color.DKGRAY, true).apply {
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(0, dp(54), 1f))
        }
        root.addView(progress)

        val mapFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.WHITE)
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }
        mapFrame.addView(label("LIVE DRIVER LOCATION", 13f, gold, true).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(label("●  YOUR LOCATION", 19f, Color.rgb(20, 24, 31), true).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(label("Map opens in Google Maps. Live in-app map requires Maps SDK configuration.", 12f, Color.DKGRAY).apply { gravity = Gravity.CENTER })
        mapFrame.addView(space(16))
        mapFrame.addView(button("◎  OPEN LIVE MAP").apply { setOnClickListener { openDriverMap() } },
            LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(mapFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        val quick = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(Color.WHITE)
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
            setBackgroundColor(Color.rgb(255, 255, 255))
        }
        listOf("HOME", "DUTY", "GROUPS", "SCHEDULE", "TRIPS", "CALL", "NAVIGATE", "REPORTS", "REFRESH").forEach { item ->
            nav.addView(button(item).apply {
                textSize = 8f
                setOnClickListener {
                    when (item) {
                        "HOME", "DUTY" -> renderDriver()
                        "GROUPS", "SCHEDULE", "NAVIGATE" -> showDriverDutySchedules()
                        "TRIPS" -> showDriverTrips()
                        "CALL" -> toast("Use CALL FAMILY on an assigned student card.")
                        "REPORTS" -> toast("Driver reports will be available in a future update.")
                        "REFRESH" -> renderDriver()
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
        val uri = android.net.Uri.parse("geo:0,0?z=16")
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.apps.maps")
            }
            if (intent.resolveActivity(packageManager) != null) startActivity(intent)
            else startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps")))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps")))
            } catch (_: Exception) {
                toast("Google Maps is not available on this device.")
            }
        }
    }

    private fun showDriverContacts() {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) { toast("Please sign in again."); return }
        toast("Loading assigned family contacts…")
        db.collection("dutyGroupControls").whereEqualTo("driverUid", uid).get()
            .addOnSuccessListener { groups ->
                val activeGroups = groups.documents.filter { it.getBoolean("enabled") == true }
                if (activeGroups.isEmpty()) { toast("No active assigned duty groups found."); return@addOnSuccessListener }
                val reads = activeGroups.map { group ->
                    group.reference.collection("students").whereEqualTo("active", true).get()
                }
                com.google.android.gms.tasks.Tasks.whenAllSuccess<com.google.firebase.firestore.QuerySnapshot>(reads)
                    .addOnSuccessListener { snapshots ->
                        val contacts = snapshots.flatMap { it.documents }.mapNotNull { student ->
                            val phone = (student.getString("parentPhone") ?: student.getString("guardianPhone") ?: student.getString("contactPhone")).orEmpty().trim()
                            if (phone.isBlank()) null else (student.getString("studentName") ?: "Family contact") to phone
                        }.distinctBy { it.second }
                        if (contacts.isEmpty()) { toast("No family phone numbers are saved for your assigned students."); return@addOnSuccessListener }
                        AlertDialog.Builder(this).setTitle("CALL PARENT / FAMILY")
                            .setItems(contacts.map { "${it.first} • ${it.second}" }.toTypedArray()) { _, index ->
                                try {
                                    startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", contacts[index].second, null)))
                                } catch (e: Exception) {
                                    toast("Unable to open phone dialer: ${e.localizedMessage}")
                                }
                            }.show()
                    }
                    .addOnFailureListener { e -> toast("Unable to load family contacts: ${e.localizedMessage}") }
            }
            .addOnFailureListener { e -> toast("Unable to load assigned groups: ${e.localizedMessage}") }
    }

    private fun renderAdminTrips() {
        if (currentRole != "admin") { toast("Admin access required."); return }
        currentWorkspace = "Admin Trips"
        renderShell("All cloud trips", "Admin trip monitoring and management.", true)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(list)
        listenTrips(list, "admin")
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
        textSize = 16f; setSingleLine(true); setPadding(dp(14), dp(10), dp(14), dp(10)); setBackgroundColor(panel)
    }

    private fun button(textValue: String) = Button(this).apply {
        text = textValue; textSize = 14f; setTextColor(Color.BLACK); setBackgroundColor(gold); isAllCaps = false
        minHeight = dp(48)
        setOnTouchListener { view, event ->
            if (event.action == android.view.MotionEvent.ACTION_UP && view.isEnabled) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            }
            false
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)); setBackgroundColor(panel); elevation = dp(2).toFloat()
    }

    private fun empty(message: String) = label(message, 13f, Color.LTGRAY)
    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size * 1.15f; setTextColor(color); if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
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
