package com.zcab.app

import android.widget.LinearLayout
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ZCabPageBg = Color(0xFF07100D)
private val ZCabWhite = Color(0xFF111C18)
private val ZCabGreen = Color(0xFF087F5B)
private val ZCabGreenBright = Color(0xFF10B981)
private val ZCabGreenLight = Color(0xFF183A2D)
private val ZCabBlack = Color(0xFFF4F7F5)
private val ZCabMuted = Color(0xFFB3C2BA)
private val ZCabBorder = Color(0xFF29483A)
private val ZCabRed = Color(0xFFDC2626)
private val LocalZCabNightMode = compositionLocalOf { false }

data class ZCabUserItem(
    val uid: String,
    val name: String,
    val email: String,
    val role: String,
    val requestedRole: String = ""
)

data class ZCabTripItem(
    val id: String,
    val child: String,
    val route: String,
    val pickup: String,
    val driver: String,
    val status: String,
    val update: String
)

data class ZCabDutyGroupItem(val key: String, val title: String, val subtitle: String, val enabled: Boolean, val driverUid: String = "")

@Composable
fun ZCabDutyDashboardScreen(
    userName: String,
    currentUserUid: String,
    driverId: String,
    userRole: String,
    isAdmin: Boolean,
    isDutyOn: Boolean,
    planLabel: String,
    users: List<ZCabUserItem>,
    trips: List<ZCabTripItem>,
    assignedDutyGroups: List<ZCabDutyGroupItem>,
    onRenderHomeDutyGroups: (LinearLayout, Boolean) -> Unit,
    onRenderQuickStudentAssignment: (LinearLayout) -> Unit,
    onToggleDuty: (Boolean) -> Unit,
    onOpenMap: () -> Unit,
    onOpenDriverMap: () -> Unit,
    onOpenMyTrips: () -> Unit,
    onOpenDutySchedules: () -> Unit,
    onOpenAssignedDutyGroups: () -> Unit,
    onOpenBooking: () -> Unit,
    onOpenBookingApprovals: () -> Unit,
    onOpenUserApprovals: () -> Unit,
    onManageDutyGroups: () -> Unit,
    onOpenAllGroupsStudents: () -> Unit,
    onAllTrips: () -> Unit,
    onOpenDutyHistory: () -> Unit,
    onCallAdmin: () -> Unit,
    onWhatsAppAdmin: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDedicatedDriverHome: () -> Unit,
    onSignOut: () -> Unit,
    onOpenPermissions: () -> Unit,
    isNightMode: Boolean,
    onToggleNightMode: (Boolean) -> Unit
) {
    CompositionLocalProvider(LocalZCabNightMode provides isNightMode) {
    val pending = users.count { it.role.equals("pending", true) && (it.requestedRole.isBlank() || it.requestedRole.equals("parent", true)) }
    val parentRole = userRole.equals("parent", true) || userRole.equals("student", true)
    val roleLabel = if (isAdmin) "ADMIN" else if (parentRole) "PARENT" else "DRIVER"
    val haptic = LocalHapticFeedback.current
    val homeScrollState = rememberScrollState()
    val homeScope = rememberCoroutineScope()
    var selectedWorkspace by rememberSaveable {
        mutableStateOf(if (isAdmin) "ADMIN_DRIVER" else if (parentRole) "PARENT" else "DRIVER")
    }
    var selectedBottomNav by rememberSaveable { mutableStateOf("HOME") }
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var quickHelpExpanded by rememberSaveable { mutableStateOf(true) }
    var highlightNextButton by rememberSaveable { mutableStateOf(true) }
    val homeWorkspace = if (isAdmin) "ADMIN_DRIVER" else if (parentRole) "PARENT" else "DRIVER"

    // Android system Back returns from the secondary workspace to the account's home workspace.
    BackHandler(enabled = menuExpanded) {
        menuExpanded = false
    }
    BackHandler(enabled = confirmSignOut) {
        confirmSignOut = false
    }
    BackHandler(enabled = selectedWorkspace != homeWorkspace) {
        selectedWorkspace = homeWorkspace
        selectedBottomNav = "HOME"
    }

    Column(
        Modifier.fillMaxSize()
            .background(if (isNightMode) ZCabPageBg else Color(0xFFF4F8F6))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(homeScrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Full Z-CAB identity is shown before the workspace tabs on the Admin + Driver page.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (isNightMode) Color(0xFF17251E) else Color.White,
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, if (isNightMode) Color(0xFF315342) else Color(0xFFE4EAE7)
                )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.zcab_logo),
                    contentDescription = "Z-CAB crown logo",
                    modifier = Modifier.size(58.dp).padding(5.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Z-CAB", color = if (isNightMode) Color(0xFFF4FFF8) else Color(0xFF087F5B),
                    fontSize = 25.sp, fontWeight = FontWeight.Black)
                Text("Z-CAB DUTY MANAGEMENT",
                    color = if (isNightMode) Color(0xFFD1FAE5) else Color(0xFF075B42),
                    fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Approved Z-CAB Workspace navigation: compact horizontal four-segment bar.
        Surface(
            color = if (isNightMode) Color(0xFF18251F) else Color(0xFFF0F3F8),
            shape = RoundedCornerShape(28.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (isNightMode) Color(0xFF315342) else Color(0xFFE4EAF0)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Z-CAB WORKSPACE",
                    color = if (isNightMode) Color(0xFF48C99A) else ZCabGreen,
                    fontSize = 17.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val workspaceOptions = if (isAdmin) {
                        listOf("ADMIN_DRIVER", "DRIVER", "ADMIN_WORKPLACE", "PARENT_APPROVALS")
                    } else {
                        listOf(if (parentRole) "PARENT" else "DRIVER")
                    }
                    workspaceOptions.forEach { tab ->
                        val active = selectedWorkspace == tab
                        Surface(
                            color = if (active) ZCabGreen else if (isNightMode) Color(0xFF26352E) else Color.White,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 66.dp).clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                when (tab) {
                                    "ADMIN_WORKPLACE" -> {
                                        selectedWorkspace = tab
                                        onManageDutyGroups()
                                    }
                                    "PARENT_APPROVALS" -> {
                                        selectedWorkspace = tab
                                        onOpenUserApprovals()
                                    }
                                    "DRIVER" -> {
                                        selectedWorkspace = tab
                                        onOpenDedicatedDriverHome()
                                    }
                                    else -> selectedWorkspace = tab
                                }
                            }
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    when (tab) {
                                        "ADMIN_DRIVER" -> "ADMIN +\nDRIVER"
                                        "ADMIN_WORKPLACE" -> "ADMIN\nWORKPLACE"
                                        "PARENT_APPROVALS" -> "PARENT\nAPPROVALS"
                                        else -> tab
                                    },
                                    color = if (active) Color.White else if (isNightMode) Color(0xFFE4ECE7) else Color(0xFF344054),
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 3
                                )
                                if (tab == "PARENT_APPROVALS" && pending > 0) {
                                    Surface(color = Color(0xFFE07800), shape = RoundedCornerShape(50),
                                        modifier = Modifier.align(Alignment.TopEnd).size(21.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(pending.coerceAtMost(99).toString(), color = Color.White,
                                                fontSize = 10.sp, fontWeight = FontWeight.Black)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isAdmin && selectedWorkspace == "ADMIN_DRIVER") {
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    shape = RoundedCornerShape(13.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.5.dp, if (isNightMode) Color(0xFF49C99A) else Color(0xFF087F5B)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isNightMode) Color(0xFF8CF0C5) else Color(0xFF087F5B)
                    )
                ) {
                    Text("≡ MENU", fontWeight = FontWeight.Black, fontSize = 12.sp,
                        color = if (isNightMode) Color(0xFF8CF0C5) else Color(0xFF087F5B))
                }
                if (menuExpanded) {
                    Box(
                        Modifier.fillMaxSize()
                            .background(Color.Black.copy(alpha = if (isNightMode) 0.66f else 0.48f))
                            .clickable(
                                indication = null,
                                interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()
                            ) { menuExpanded = false }
                    ) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                                .clickable(
                                    indication = null,
                                    interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()
                                ) { },
                            color = if (isNightMode) Color(0xFF14231C) else Color(0xFFF7F3FA),
                            shape = RoundedCornerShape(18.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, if (isNightMode) Color(0xFF3E8061) else Color(0xFFD8CDE1)
                            ),
                            shadowElevation = 18.dp
                        ) {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Z-CAB MENU", color = if (isNightMode) Color(0xFF8CF0C5) else Color(0xFF087F5B),
                                        fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { menuExpanded = false }) {
                                        Icon(Icons.Default.Close, contentDescription = "Close menu",
                                            tint = if (isNightMode) Color.White else Color(0xFF17251E))
                                    }
                                }
                                val menuColor = if (isNightMode) Color(0xFFEAF7F0) else Color(0xFF17251E)
                                @Composable fun MenuEntry(title: String, action: () -> Unit, danger: Boolean = false) {
                                    DropdownMenuItem(
                                        text = { Text(title, color = if (danger) Color(0xFFDC5555) else menuColor,
                                            fontWeight = if (danger) FontWeight.Bold else FontWeight.SemiBold, fontSize = 15.sp) },
                                        onClick = { menuExpanded = false; action() },
                                        modifier = Modifier.heightIn(min = 44.dp).padding(horizontal = 4.dp)
                                    )
                                }
                                MenuEntry("Admin Workplace", onManageDutyGroups)
                                MenuEntry("Driver", onOpenDedicatedDriverHome)
                                MenuEntry("Parent Approvals", onOpenUserApprovals)
                                MenuEntry("Permissions", onOpenPermissions)
                                MenuEntry("About Z-CAB", onOpenAbout)
                                MenuEntry("Sign Out", { confirmSignOut = true }, danger = true)
                            }
                        }
                    }
                }
            }
        }

        if (confirmSignOut) {
            AlertDialog(
                onDismissRequest = { confirmSignOut = false },
                title = { Text("Sign out of Z-CAB?") },
                text = { Text("You will need to sign in again to open your account.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmSignOut = false
                        onSignOut()
                    }) { Text("SIGN OUT", color = if (isNightMode) Color(0xFFFFB4AB) else Color(0xFFB3261E)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmSignOut = false }) { Text("CANCEL") }
                },
                containerColor = if (isNightMode) Color(0xFF17251E) else Color.White,
                titleContentColor = if (isNightMode) Color.White else Color(0xFF17251E),
                textContentColor = if (isNightMode) Color(0xFFD7E5DC) else Color(0xFF40534A)
            )
        }

        if (isAdmin && selectedWorkspace == "ADMIN_DRIVER") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isNightMode) "DARK MODE" else "LIGHT MODE",
                    color = if (isNightMode) Color(0xFFE0F5E9) else Color(0xFF065F46),
                    fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(8.dp))
                Switch(checked = !isNightMode, onCheckedChange = { lightModeOn ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleNightMode(!lightModeOn)
                }, modifier = Modifier.height(32.dp),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF06704A),
                        checkedBorderColor = Color(0xFF06704A),
                        uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF66736D),
                        uncheckedBorderColor = Color(0xFF66736D)
                    ))
            }
        }

        if ((!isAdmin && !parentRole) || (isAdmin && selectedWorkspace == "DRIVER")) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isNightMode) "DARK MODE" else "LIGHT MODE",
                        color = if (isNightMode) Color(0xFFD1E5DA) else Color(0xFF065F46),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = !isNightMode,
                        onCheckedChange = { onToggleNightMode(!it) },
                        modifier = Modifier.height(28.dp),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF06704A),
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFF8C9B95),
                            uncheckedBorderColor = Color(0xFF4F5E58)
                        )
                    )
                }
                Surface(
                    color = if (isNightMode) Color(0xFF19372B) else if (isDutyOn) Color(0xFFE9FBF4) else Color(0xFFE5E7EB),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).clickable { onToggleDuty(!isDutyOn) }
                ) {
                    Text(if (isDutyOn) "● DUTY ON" else "○ DUTY OFF",
                        color = if (isNightMode) Color(0xFFB9F6D5) else if (isDutyOn) Color(0xFF047857) else Color(0xFF4B5563),
                        fontSize = 18.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(16.dp))
                }
            }
        }

        
        when {
            isAdmin && selectedWorkspace == "ADMIN_DRIVER" -> {
                // New Admin + Driver home: keep this page focused only on assigning and managing duties.
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("DUTY ASSIGNMENT",
                        color = if (isNightMode) Color(0xFFF4FFF8) else Color(0xFF101A16),
                        fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Text("Create, assign and manage today's Z-CAB duties",
                        color = if (isNightMode) Color(0xFFD2E5DB) else Color(0xFF526174),
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Surface(
                    color = if (isNightMode) Color(0xFF14291F) else Color(0xFFE7F5F0),
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ZCabGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth().clickable { quickHelpExpanded = !quickHelpExpanded },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("QUICK HELP: HOW TO ADD STUDENT & CREATE GROUP",
                                color = if (isNightMode) Color(0xFF75E0B5) else ZCabGreen,
                                fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                            Text(if (quickHelpExpanded) "▴" else "▾",
                                color = if (isNightMode) Color(0xFF75E0B5) else ZCabGreen,
                                fontSize = 18.sp, fontWeight = FontWeight.Black)
                        }
                        if (quickHelpExpanded) {
                            listOf(
                                "1   Tap + ADD / MANAGE GROUPS & STUDENTS below (or approve a request in PARENT APPROVALS).",
                                "2   Save a Student or create a New Group.",
                                "3   Pick students in Step 2 and tap ASSIGN SELECTED TO GROUP."
                            ).forEach { step ->
                                Text(step, color = if (isNightMode) Color(0xFFF0FFF6) else Color(0xFF17251E),
                                    fontSize = 12.sp, lineHeight = 17.sp)
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Highlight Next Button", color = if (isNightMode) Color(0xFFE8F3ED) else Color(0xFF245344),
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = highlightNextButton,
                                    onCheckedChange = { highlightNextButton = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF087F5B),
                                        uncheckedThumbColor = Color.White, uncheckedTrackColor = if (isNightMode) Color(0xFF66736D) else Color(0xFF9AA8A1)
                                    )
                                )
                            }
                        }
                    }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { context ->
                        LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(0, 0, 0, 0)
                            onRenderQuickStudentAssignment(this)
                        }
                    },
                    update = { view ->
                        if (view.childCount == 0) onRenderQuickStudentAssignment(view)
                    }
                )

            }

            parentRole -> {
                SectionTitle("PARENT HOME", "Everything about your transport in one place")
                ActionGrid(
                    listOf(
                        ActionItem("Book transport", "School / college / office", "＋", onOpenBooking),
                        ActionItem("My child's trips", "Journey updates", "⌖", onOpenMyTrips),
                        ActionItem("Live vehicle", "When driver shares GPS", "↗", onOpenMap),
                        ActionItem("Call support", "Get help by phone", "☎", onCallAdmin),
                        ActionItem("WhatsApp support", "Message Z-CAB", "◉", onWhatsAppAdmin)
                    )
                )
                SectionTitle("JOURNEY HELP", "How to follow your child's trip")
                InfoCard("1. Open My child's trips", "Check the assigned driver and the latest trip status.")
                InfoCard("2. Select Live vehicle", "The map is available only while the driver is sharing a live location.")
                InfoCard("3. Contact support", "Call or WhatsApp Z-CAB if you need assistance.")
            }

            else -> {
                // Three large duty controls matching the supplied dashboard reference.
                Surface(color = if (isNightMode) Color(0xFF17251E) else Color(0xFFF0F3F8),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isNightMode) Color(0xFF315342) else Color(0xFFE1E8EF))) {
                    Row(Modifier.fillMaxWidth().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf("OFF DUTY", "ON DUTY", "GO TO").forEach { action ->
                            val selected = (action == "ON DUTY" && isDutyOn) || (action == "OFF DUTY" && !isDutyOn)
                            Surface(color = if (selected) ZCabGreen else Color.Transparent, shape = RoundedCornerShape(11.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    when (action) {
                                        "ON DUTY" -> if (!isDutyOn) onToggleDuty(true)
                                        "OFF DUTY" -> if (isDutyOn) onToggleDuty(false)
                                        else -> onOpenDriverMap()
                                    }
                                }) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(vertical = 10.dp)) {
                                    Text(action, color = if (selected) Color.White else if (isNightMode) Color(0xFFCFDED5) else Color(0xFF526174),
                                        fontSize = 12.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
                Surface(color = if (isNightMode) Color(0xFF153729) else Color(0xFFECFDF5),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isNightMode) Color(0xFF246448) else Color(0xFFB7F2D7)),
                    modifier = Modifier.fillMaxWidth()) {
                    Text("✓  Driver home: today’s duty, student stops, trip progress, fees and tools — all below.",
                        color = if (isNightMode) Color(0xFFD1FAE5) else Color(0xFF245344),
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp))
                }
                Surface(color = if (isNightMode) Color(0xFF17251E) else Color(0xFFF0FDF4),
                    shape = RoundedCornerShape(50),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isNightMode) Color(0xFF315342) else Color(0xFFB7F2D7)),
                    modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("DRIVER VIEW • LIVE ACCOUNT", color = if (isNightMode) Color(0xFFB7C9BF) else Color(0xFF477466),
                            fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("READY", color = ZCabGreen, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
                if (assignedDutyGroups.none { it.driverUid == currentUserUid && it.enabled }) {
                    Surface(color = ZCabWhite, shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
                        modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("🚐", fontSize = 28.sp)
                            Text("No Assigned Duties Yet", color = ZCabBlack,
                                fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text("Once you add and assign students in ADMIN + DRIVER, your daily pickup groups will appear here automatically.",
                                color = ZCabMuted, fontSize = 12.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            ActionButton("GO TO ADMIN + DRIVER TO ASSIGN STUDENTS", {
                                selectedWorkspace = "ADMIN_DRIVER"
                                selectedBottomNav = "HOME"
                                homeScope.launch { homeScrollState.animateScrollTo(0) }
                            }, Modifier.fillMaxWidth())
                        }
                    }
                }
                SectionTitle("DRIVER HOME", "Your daily duties and controls")
                Surface(
                    color = ZCabWhite,
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("DUTY STATUS", color = ZCabMuted, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Text(if (isDutyOn) "ON DUTY" else "OFF DUTY",
                                color = if (isDutyOn) ZCabGreen else ZCabRed, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text(if (isDutyOn) "Live duty controls are enabled." else "Switch on when you are ready to work.",
                                color = ZCabMuted, fontSize = 11.sp)
                        }
                        Switch(
                            checked = isDutyOn,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleDuty(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White, checkedTrackColor = ZCabGreen,
                                uncheckedThumbColor = Color.White, uncheckedTrackColor = ZCabRed,
                                checkedBorderColor = ZCabGreen, uncheckedBorderColor = ZCabRed
                            )
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricCard("ASSIGNED GROUPS", assignedDutyGroups.count { it.driverUid == currentUserUid }.toString(), "Assigned to this account", Modifier.weight(1f))
                    MetricCard("DUTY STATUS", if (isDutyOn) "ON" else "OFF", "GPS follows duty state", Modifier.weight(1f))
                }
                SectionTitle("DRIVER QUICK ACTIONS", "Big buttons for everyday work")
                ActionGrid(
                    listOf(
                        ActionItem("Assigned duties", "Student list and stops", "☷", onOpenAssignedDutyGroups),
                        ActionItem("Duty schedules", "See pickup timings", "◷", onOpenDutySchedules),
                        ActionItem("Live vehicle map", "Share / view live location", "⌖", onOpenDriverMap),
                        ActionItem("My trips", "Journey history", "▤", onOpenMyTrips),
                        ActionItem("WhatsApp support", "Message Z-CAB", "◉", onWhatsAppAdmin)
                    )
                )
                SectionTitle("TODAY'S DUTY", "Open your complete pickup and drop schedule in one tap")
                ActionButton("OPEN MY DAILY DUTY SCHEDULE  →", onOpenDutySchedules, Modifier.fillMaxWidth())
                ActionButton(
                    "⌃  HOME • BACK TO TOP",
                    { homeScope.launch { homeScrollState.animateScrollTo(0) } },
                    Modifier.fillMaxWidth()
                )
            }
        }

        if (!(isAdmin && selectedWorkspace == "ADMIN_DRIVER")) {
        // Persistent-feeling bottom navigation matching the supplied Home / Driver / Students reference.
        Surface(
            color = if (isNightMode) Color(0xFF062B20) else Color(0xFF064E3B),
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 7.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val navItems = listOf(
                    Triple("⌂", "HOME", {
                        selectedBottomNav = "HOME"
                        selectedWorkspace = homeWorkspace
                        homeScope.launch { homeScrollState.animateScrollTo(0) }
                    }),
                    Triple("▦", "CATALOG", {
                        selectedBottomNav = "CATALOG"
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (isAdmin) onManageDutyGroups() else onOpenAllGroupsStudents()
                    }),
                    Triple("◉", "UPDATES", {
                        selectedBottomNav = "UPDATES"
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenMyTrips()
                    }),
                    Triple("☰", "ACCOUNT", {
                        selectedBottomNav = "ACCOUNT"
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenAbout()
                    })
                )
                navItems.forEachIndexed { index, item ->
                    Surface(
                        color = if (selectedBottomNav == item.second) Color(0xFFD1FAE5) else Color.Transparent,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            item.third()
                        }
                    ) {
                        Column(
                            Modifier.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(item.first, color = if (selectedBottomNav == item.second) Color(0xFF064E3B) else Color.White,
                                fontSize = 22.sp, fontWeight = FontWeight.Black)
                            Text(item.second, color = if (selectedBottomNav == item.second) Color(0xFF064E3B) else Color.White,
                                fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        }

        if (!(isAdmin && selectedWorkspace == "ADMIN_DRIVER")) {
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = ZCabBorder)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Z-CAB • SECURE ACCOUNT", color = if (isNightMode) Color(0xFFF1F5F9) else ZCabBlack, fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text(planLabel, color = if (isNightMode) Color(0xFFB8C7C0) else ZCabMuted, fontSize = 9.sp)
            }
            TextButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onOpenAbout()
            }) { Text("ABOUT", color = if (isNightMode) Color(0xFFB7C9BF) else ZCabGreen, fontWeight = FontWeight.Bold) }
            TextButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSignOut()
            }) { Text("SIGN OUT", color = ZCabRed, fontWeight = FontWeight.Black) }
        }
        }
    }
    }
}

private data class ActionItem(
    val title: String,
    val subtitle: String,
    val symbol: String,
    val onClick: () -> Unit
)

@Composable
private fun ActionGrid(items: List<ActionItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { item ->
                    ActionTile(item, if (rowItems.size == 1) Modifier.fillMaxWidth() else Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ActionTile(item: ActionItem, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = ZCabWhite,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
        shadowElevation = 2.dp,
        modifier = modifier.heightIn(min = 112.dp).clickable {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            item.onClick()
        }
    ) {
        Column(
            Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(color = ZCabGreenLight, shape = RoundedCornerShape(12.dp)) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    Text(item.symbol, color = ZCabGreen, fontSize = 22.sp, fontWeight = FontWeight.Black)
                }
            }
            Text(item.title, color = ZCabBlack, fontSize = 13.sp, fontWeight = FontWeight.Black)
            Text(item.subtitle, color = ZCabMuted, fontSize = 10.sp, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    val night = LocalZCabNightMode.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = if (night) Color.White else Color(0xFF101820), fontSize = 15.sp, fontWeight = FontWeight.Black)
        Text(subtitle, color = if (night) Color(0xFFD1E5DA) else Color(0xFF475569), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MetricCard(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Surface(
        color = ZCabWhite,
        shape = RoundedCornerShape(17.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
        modifier = modifier
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = ZCabMuted, fontSize = 9.sp, fontWeight = FontWeight.Black)
            Text(value, color = ZCabGreen, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text(subtitle, color = ZCabMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun WorkspaceSummaryCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = ZCabBlack
) {
    Surface(
        color = ZCabWhite,
        shape = RoundedCornerShape(17.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
        shadowElevation = 1.dp,
        modifier = modifier.heightIn(min = 70.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(value, color = valueColor, fontSize = 25.sp, fontWeight = FontWeight.Black)
            Text(title, color = ZCabMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
@Composable
private fun InfoCard(title: String, message: String) {
    Surface(
        color = ZCabWhite,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = ZCabBlack, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(message, color = ZCabMuted, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun TripSummary(trip: ZCabTripItem) {
    InfoCard(trip.child, "${trip.route} • Pickup: ${trip.pickup} • Driver: ${trip.driver.ifBlank { "Not assigned" }} • ${trip.status}")
}

@Composable
private fun ActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ZCabGreen, contentColor = Color.White),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ZCabVanIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val road = Path().apply {
            moveTo(w * 0.08f, h * 0.92f)
            cubicTo(w * 0.28f, h * 0.62f, w * 0.68f, h * 0.82f, w * 0.94f, h * 0.12f)
        }
        drawPath(road, Color(0xFFB7F7D2), style = Stroke(width = 17.dp.toPx(), cap = StrokeCap.Round))
        drawPath(road, Color.White, style = Stroke(width = 2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()))))
        // Simple side-view school van
        drawRoundRect(Color.White, topLeft = Offset(w * 0.16f, h * 0.40f), size = Size(w * 0.66f, h * 0.34f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
        drawRoundRect(ZCabGreenBright, topLeft = Offset(w * 0.24f, h * 0.45f), size = Size(w * 0.18f, h * 0.12f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        drawRoundRect(ZCabGreenBright, topLeft = Offset(w * 0.46f, h * 0.45f), size = Size(w * 0.18f, h * 0.12f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        drawRoundRect(Color(0xFFFFD166), topLeft = Offset(w * 0.70f, h * 0.53f), size = Size(w * 0.07f, h * 0.10f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        drawCircle(ZCabBlack, radius = h * 0.085f, center = Offset(w * 0.32f, h * 0.75f))
        drawCircle(ZCabBlack, radius = h * 0.085f, center = Offset(w * 0.68f, h * 0.75f))
        drawCircle(Color.White, radius = h * 0.035f, center = Offset(w * 0.32f, h * 0.75f))
        drawCircle(Color.White, radius = h * 0.035f, center = Offset(w * 0.68f, h * 0.75f))
    }
}
