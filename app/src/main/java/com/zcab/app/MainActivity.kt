package com.zcab.app

import android.app.Activity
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
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val gold = Color.rgb(212, 175, 55)
    private val background = Color.rgb(13, 13, 15)
    private val panel = Color.rgb(29, 29, 33)
    private val prefs by lazy { getSharedPreferences("zcab_local_v2", MODE_PRIVATE) }
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private lateinit var body: LinearLayout
    private var currentWorkspace: String? = null
    private var currentRole: String = "pending"
    private var currentName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = background
        window.navigationBarColor = background
        val user = auth.currentUser
        if (user == null) renderAuth() else loadProfile(user.uid)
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
        body.addView(email)
        body.addView(space(10))
        body.addView(label("PASSWORD", 12f, gold, true))
        val password = input("Enter password")
        password.inputType = 129
        body.addView(password)
        body.addView(space(14))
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
                    if (task.isSuccessful) {
                        val uid = auth.currentUser?.uid
                        if (uid != null) loadProfile(uid)
                    } else toast(task.exception?.localizedMessage ?: "Sign in failed")
                }
            }
        }
        body.addView(login, LinearLayout.LayoutParams(-1, dp(52)))
        body.addView(space(10))
        val register = button("CREATE ACCOUNT")
        register.setOnClickListener { renderRegistration() }
        body.addView(register, LinearLayout.LayoutParams(-1, dp(48)))
        body.addView(space(18))
        body.addView(label("New accounts remain PENDING until an administrator assigns a role. Registration does not grant Admin, Parent or Driver access.", 12f, Color.LTGRAY))
    }

    private fun renderRegistration() {
        renderShell("Create account", "Register with your email. Admin approval is required.", true)
        val name = input("Full name")
        val email = input("Email address")
        val password = input("Password (minimum 6 characters)")
        password.inputType = 129
        val confirm = input("Confirm password")
        confirm.inputType = 129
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
                                "uid" to user.uid,
                                "displayName" to n,
                                "email" to e,
                                "role" to "pending",
                                "createdAt" to Timestamp.now()
                            )
                            db.collection("users").document(user.uid).set(profile)
                                .addOnSuccessListener {
                                    currentRole = "pending"
                                    currentName = n
                                    renderPending()
                                }
                                .addOnFailureListener { error ->
                                    create.isEnabled = true
                                    toast("Account created but profile setup failed: ${error.localizedMessage}")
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
                    if (currentRole !in listOf("admin", "parent", "driver")) renderPending()
                    else renderHome()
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
        body.addView(label("Your Z-CAB role has not been assigned yet. An administrator must approve your account and set your role before you can access a workspace.", 14f, Color.LTGRAY))
        body.addView(space(18))
        val signOut = button("SIGN OUT")
        signOut.setOnClickListener { auth.signOut(); currentRole = "pending"; renderAuth() }
        body.addView(signOut, LinearLayout.LayoutParams(-1, dp(50)))
    }

    private fun signOutButton(): Button = button("SIGN OUT").apply {
        setOnClickListener {
            auth.signOut()
            currentRole = "pending"
            currentName = ""
            renderAuth()
        }
    }

    private fun renderShell(title: String, subtitle: String, showBack: Boolean) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(this@MainActivity.background)
            setPadding(dp(22), dp(20), dp(22), dp(12))
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("Z-CAB", 32f, gold, true))
        brand.addView(label("DUTY MANAGEMENT", 11f, Color.LTGRAY, true))
        heading.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        if (showBack) {
            val back = button("HOME")
            back.setOnClickListener { renderHome() }
            heading.addView(back)
        } else if (auth.currentUser != null && title != "Approval pending") {
            heading.addView(signOutButton())
        }
        root.addView(heading)
        root.addView(space(20))
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(16))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(this@MainActivity.background)
            addView(body)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(label(if (auth.currentUser != null) "SECURE ACCOUNT • Role: $currentRole" else "Z-CAB DUTY MANAGEMENT", 10f, Color.GRAY))
        setContentView(root)
        body.addView(label(title, 24f, Color.WHITE, true))
        body.addView(label(subtitle, 14f, Color.LTGRAY))
        body.addView(space(18))
    }

    private fun renderHome() {
        currentWorkspace = null
        renderShell("Welcome, $currentName", "Your school and college transport companion.", false)
        val started = prefs.getBoolean("duty_started", false)
        val time = prefs.getString("duty_time", "") ?: ""
        val statusCard = card()
        statusCard.addView(label("TODAY'S DUTY", 12f, gold, true))
        statusCard.addView(label(if (started) "Duty started • $time" else "No duty started", 19f, Color.WHITE, true))
        statusCard.addView(label("Trip and checkpoint updates appear in your workspace.", 13f, Color.LTGRAY))
        body.addView(statusCard)
        body.addView(space(22))
        body.addView(label("YOUR WORKSPACE", 18f, Color.WHITE, true))
        body.addView(space(10))
        when (currentRole) {
            "admin" -> addRole("Admin", "Create trip assignments and manage the duty list")
            "parent" -> addRole("Parent", "Find your child and view journey updates")
            "driver" -> addRole("Driver", "View assigned trips and update duty checkpoints")
        }
        body.addView(space(10))
        if (currentRole == "admin" || currentRole == "driver") {
            val start = button(if (started) "DUTY STARTED" else "START DUTY")
            start.isEnabled = !started
            start.setOnClickListener {
                val now = now()
                prefs.edit().putBoolean("duty_started", true).putString("duty_time", now).apply()
                toast("Duty started")
                renderHome()
            }
            body.addView(start, LinearLayout.LayoutParams(-1, dp(54)))
        }
        body.addView(space(10))
        body.addView(label("V3 authentication is connected. Trip data is still local until Firestore trip sync is implemented.", 11f, Color.GRAY))
    }

    private fun addRole(title: String, subtitle: String) {
        val box = card()
        box.addView(label(title, 18f, gold, true))
        box.addView(label(subtitle, 13f, Color.LTGRAY))
        box.setOnClickListener {
            when (title) {
                "Admin" -> renderAdmin()
                "Parent" -> renderParent()
                "Driver" -> renderDriver()
            }
        }
        body.addView(box)
        body.addView(space(10))
    }

    private fun renderAdmin() {
        currentWorkspace = "Admin"
        renderShell("Admin workspace", "Create and manage school and college trip assignments.", true)
        body.addView(label("NEW TRIP ASSIGNMENT", 13f, gold, true))
        val child = input("Child / passenger name")
        val driver = input("Driver name")
        val route = input("Route or school / college")
        val pickup = input("Pickup time (e.g. 7:00 AM)")
        listOf(child, driver, route, pickup).forEach { body.addView(it); body.addView(space(8)) }
        val save = button("SAVE TRIP")
        save.setOnClickListener {
            if (child.text.isBlank() || driver.text.isBlank() || route.text.isBlank()) toast("Enter child, driver and route")
            else {
                val trip = JSONObject().put("id", System.currentTimeMillis().toString())
                    .put("child", child.text.toString().trim()).put("driver", driver.text.toString().trim())
                    .put("route", route.text.toString().trim()).put("pickup", pickup.text.toString().trim().ifBlank { "Not set" })
                    .put("step", 0).put("status", "Assigned").put("update", "Trip assigned • ${now()}")
                val trips = getTrips(); trips.add(trip); saveTrips(trips); toast("Trip assignment saved"); renderAdmin()
            }
        }
        body.addView(save, LinearLayout.LayoutParams(-1, dp(50)))
        body.addView(space(22))
        body.addView(label("TRIP ASSIGNMENTS", 13f, gold, true))
        val trips = getTrips()
        if (trips.isEmpty()) body.addView(empty("No trips yet. Create the first assignment above."))
        trips.forEach { trip ->
            val item = card()
            item.addView(label(trip.optString("child"), 17f, Color.WHITE, true))
            item.addView(label("${trip.optString("route")} • ${trip.optString("pickup")}", 13f, Color.LTGRAY))
            item.addView(label("Driver: ${trip.optString("driver")}", 13f, Color.LTGRAY))
            item.addView(label("${trip.optString("status")} — ${trip.optString("update")}", 12f, gold))
            val remove = button("DELETE ASSIGNMENT")
            remove.setOnClickListener { saveTrips(getTrips().filterNot { it.optString("id") == trip.optString("id") }); toast("Assignment deleted"); renderAdmin() }
            item.addView(space(8)); item.addView(remove); body.addView(item); body.addView(space(10))
        }
    }

    private fun renderParent() {
        currentWorkspace = "Parent"
        renderShell("Parent workspace", "Search using the child's name to see their latest journey update.", true)
        val search = input("Enter child's name")
        body.addView(search); body.addView(space(8))
        val find = button("VIEW JOURNEY")
        body.addView(find, LinearLayout.LayoutParams(-1, dp(48)))
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(space(16)); body.addView(results)
        find.setOnClickListener {
            results.removeAllViews()
            val query = search.text.toString().trim()
            if (query.isBlank()) results.addView(empty("Enter the child's name first."))
            else {
                val matches = getTrips().filter { it.optString("child").equals(query, true) }
                if (matches.isEmpty()) results.addView(empty("No matching trip found."))
                matches.forEach { trip ->
                    val item = card()
                    item.addView(label(trip.optString("child"), 18f, gold, true))
                    item.addView(label(trip.optString("route"), 14f, Color.WHITE))
                    item.addView(label("Driver: ${trip.optString("driver")}", 13f, Color.LTGRAY))
                    item.addView(label("Status: ${trip.optString("status")}", 15f, Color.WHITE, true))
                    item.addView(label(trip.optString("update"), 13f, Color.LTGRAY))
                    results.addView(item); results.addView(space(10))
                }
            }
        }
    }

    private fun renderDriver() {
        currentWorkspace = "Driver"
        renderShell("Driver workspace", "Open an assigned trip and record each journey checkpoint.", true)
        val trips = getTrips()
        if (trips.isEmpty()) { body.addView(empty("No trips assigned yet. Ask Admin to create a trip assignment.")); return }
        trips.forEach { trip ->
            val item = card()
            item.addView(label(trip.optString("child"), 18f, gold, true))
            item.addView(label(trip.optString("route"), 14f, Color.WHITE))
            item.addView(label("Pickup: ${trip.optString("pickup")} • Driver: ${trip.optString("driver")}", 12f, Color.LTGRAY))
            item.addView(label("Current status: ${trip.optString("status")}", 14f, Color.WHITE, true))
            item.addView(label(trip.optString("update"), 12f, Color.LTGRAY))
            val step = trip.optInt("step", 0)
            val captions = listOf("START PICKUP", "CHILD ONBOARD", "REACHED DESTINATION", "COMPLETE TRIP")
            if (step < captions.size) {
                val action = button(captions[step])
                action.setOnClickListener {
                    val updated = getTrips()
                    val index = updated.indexOfFirst { it.optString("id") == trip.optString("id") }
                    if (index >= 0) {
                        val next = updated[index]
                        val messages = listOf("Pickup started • ${now()}", "Child onboard • ${now()}", "Reached destination • ${now()}", "Trip completed • ${now()}")
                        val statuses = listOf("Pickup started", "Child onboard", "Reached destination", "Completed")
                        next.put("step", step + 1).put("status", statuses[step]).put("update", messages[step])
                        saveTrips(updated); toast("Journey update saved"); renderDriver()
                    }
                }
                item.addView(space(8)); item.addView(action, LinearLayout.LayoutParams(-1, dp(46)))
            } else item.addView(label("This trip is complete.", 13f, gold, true))
            body.addView(item); body.addView(space(12))
        }
    }

    private fun getTrips(): MutableList<JSONObject> {
        val array = try { JSONArray(prefs.getString("trips", "[]")) } catch (_: Exception) { JSONArray() }
        val result = mutableListOf<JSONObject>()
        for (i in 0 until array.length()) array.optJSONObject(i)?.let { result.add(it) }
        return result
    }

    private fun saveTrips(trips: List<JSONObject>) {
        val array = JSONArray(); trips.forEach { array.put(it) }
        prefs.edit().putString("trips", array.toString()).apply()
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
    private fun now(): String = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
