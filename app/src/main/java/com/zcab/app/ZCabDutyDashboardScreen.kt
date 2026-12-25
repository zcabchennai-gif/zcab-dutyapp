package com.zcab.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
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
private val ZCabBlack = Color(0xFF111C18) // Dark readable text on Light Mode; explicit white is used by dark surfaces
private val ZCabMuted = Color(0xFFB3C2BA)
private val ZCabBorder = Color(0xFF29483A)
private val ZCabRed = Color(0xFFDC2626)
private val LocalZCabNightMode = compositionLocalOf { false }
private val ZCabLightText = Color(0xFF17251E)
private val ZCabLightMuted = Color(0xFF52645A)
private val ZCabLightBorder = Color(0xFFD7E3DC)
private val ZCabDarkSurface = Color(0xFF111C18)
private val ZCabDarkCard = Color(0xFF17251E)
private val ZCabDarkText = Color(0xFFF1F8F4)
private val ZCabDarkMuted = Color(0xFFB9C9C0)

data class ZCabUserItem(
    val uid: String,
    val name: String,
    val email: String,
    val role: String,
    val requestedRole: String = "",
    val driverId: String = "",
    val driverEnabled: Boolean = false,
    val accountEnabled: Boolean = true,
    val accountDisabled: Boolean = false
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

data class ZCabDutyGroupItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val enabled: Boolean,
    val driverUid: String = "",
    val driverName: String = "",
    val studentCount: Int = 0,
    val tripActive: Boolean = false,
    val liveShareEndsAtMillis: Long = 0L
)

data class ZCabParentDutyItem(
    val studentId: String,
    val studentName: String,
    val groupKey: String,
    val groupTitle: String,
    val shiftName: String,
    val driverName: String,
    val driverPhone: String,
    val pickupStatus: String,
    val dropStatus: String,
    val pickupTime: String = "",
    val dropTime: String = "",
    val pickupAddress: String = "",
    val dropAddress: String = "",
    val pickupUpdatedAtMillis: Long = 0L,
    val dropUpdatedAtMillis: Long = 0L,
    val tripStartedAtMillis: Long = 0L,
    val delayMinutes: Long = 0L,
    val delayReason: String = "",
    val vehicleNumber: String = ""
)

data class ZCabParentTripUpdate(
    val groupKey: String,
    val message: String,
    val actor: String,
    val time: String
)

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
    parentDuties: List<ZCabParentDutyItem>,
    parentTripUpdates: List<ZCabParentTripUpdate>,
    onToggleDuty: (Boolean) -> Unit,
    onOpenMap: () -> Unit,
    onOpenDriverMap: () -> Unit,
    onOpenMyTrips: () -> Unit,
    onOpenParentWorkspace: () -> Unit,
    onOpenParentMap: () -> Unit,
    onCallDriver: (String) -> Unit,
    onWhatsAppDriver: (String, String) -> Unit,
    onOpenParentDutyMap: (String, String) -> Unit,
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
    onStartGroupTrip: (String, String) -> Unit,
    onStopGroupTrip: (String) -> Unit,
    onOpenGroupStudents: (String, String) -> Unit,
    onAssignGroupDriver: (String, String) -> Unit,
    onReachedSchool: (String) -> Unit,
    onReachedHome: (String) -> Unit,
    onWhatsAppGroupUpdate: (String, String) -> Unit,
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
        mutableStateOf(if (parentRole) "PARENT" else if (isAdmin) "ADMIN_DRIVER" else "DRIVER")
    }
    var selectedBottomNav by rememberSaveable { mutableStateOf("HOME") }
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var manageGroupsDialog by rememberSaveable { mutableStateOf(false) }
    var selectedDriverGroupKey by rememberSaveable { mutableStateOf("") }
    var clockNowMillis by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockNowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val homeWorkspace = if (parentRole) "PARENT" else "DRIVER"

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
                    painter = painterResource(id = if (isNightMode) R.drawable.zcab_logo_night else R.drawable.zcab_logo),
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

        // One MENU button for the signed-in workspace. Admin-only destinations stay hidden from other roles.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OutlinedButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.heightIn(min = 44.dp),
                shape = RoundedCornerShape(13.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, if (isNightMode) Color(0xFF49C99A) else Color(0xFF087F5B)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = if (isNightMode) Color(0xFF8CF0C5) else Color(0xFF087F5B))
            ) { Text("≡ MENU", fontWeight = FontWeight.Black, fontSize = 12.sp) }
        }
        if (menuExpanded) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { menuExpanded = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f))
                        .clickable(indication = null, interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()) { menuExpanded = false }
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable(indication = null,
                            interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()) { },
                        color = if (isNightMode) Color(0xFF14231C) else Color.White,
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isNightMode) Color(0xFF3E8061) else Color(0xFFB7DCCB)),
                        shadowElevation = 18.dp
                    ) {
                        Column(Modifier.padding(vertical = 2.dp)) {
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("Z-CAB MENU", color = if (isNightMode) Color(0xFF8CF0C5) else Color(0xFF087F5B),
                                    fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                                TextButton(onClick = { menuExpanded = false }) {
                                    Text("X", color = if (isNightMode) Color.White else Color(0xFF17251E), fontSize = 20.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            val menuColor = if (isNightMode) Color(0xFFEAF7F0) else Color(0xFF17251E)
                            @Composable fun MenuEntry(title: String, action: () -> Unit, danger: Boolean = false) {
                                DropdownMenuItem(
                                    text = { Text(title, color = if (danger) Color(0xFFFF3030) else menuColor, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
                                    onClick = { menuExpanded = false; action() },
                                    modifier = Modifier.heightIn(min = 40.dp).padding(horizontal = 4.dp)
                                )
                            }
                            if (isAdmin) {
                                MenuEntry("Admin + Driver", { selectedWorkspace = "ADMIN_DRIVER"; selectedBottomNav = "HOME" })
                                MenuEntry("Admin Workplace", onManageDutyGroups)
                                MenuEntry("Parent Approvals", onOpenUserApprovals)
                            }
                            if (!parentRole) {
                                MenuEntry("Driver (Home)", {
                                    selectedWorkspace = "DRIVER"
                                    selectedBottomNav = "HOME"
                                    homeScope.launch { homeScrollState.animateScrollTo(0) }
                                })
                            } else {
                                MenuEntry("Parent Home", {
                                    selectedWorkspace = "PARENT"
                                    selectedBottomNav = "HOME"
                                    homeScope.launch { homeScrollState.animateScrollTo(0) }
                                })
                            }
                            MenuEntry("Permissions", onOpenPermissions)
                            MenuEntry("About Z-CAB", onOpenAbout)
                            MenuEntry("Sign Out", { confirmSignOut = true }, danger = true)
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

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "LIGHT MODE",
                color = if (isNightMode) ZCabDarkText else ZCabLightText,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = !isNightMode,
                onCheckedChange = { lightModeOn ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleNightMode(!lightModeOn)
                },
                modifier = Modifier.height(30.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color(0xFF06704A),
                    checkedBorderColor = Color(0xFF06704A),
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color(0xFF66736D),
                    uncheckedBorderColor = Color(0xFF66736D)
                )
            )
        }

        if (isAdmin) {
            NavigationBar(
                containerColor = if (isNightMode) Color(0xFF14231C) else Color.White,
                contentColor = if (isNightMode) Color(0xFF8CF0C5) else ZCabGreen
            ) {
                NavigationBarItem(
                    selected = selectedWorkspace == "ADMIN_DRIVER",
                    onClick = { selectedWorkspace = "ADMIN_DRIVER"; selectedBottomNav = "GROUPS" },
                    icon = { Text("▦") },
                    label = { Text("Groups") },
                    colors = dashboardNavigationColors(isNightMode)
                )
                NavigationBarItem(
                    selected = selectedWorkspace == "DRIVER",
                    onClick = { selectedWorkspace = "DRIVER"; selectedBottomNav = "DRIVER" },
                    icon = { Text("⌖") },
                    label = { Text("Driver") },
                    colors = dashboardNavigationColors(isNightMode)
                )
                NavigationBarItem(
                    selected = selectedWorkspace == "PARENT",
                    onClick = { selectedWorkspace = "PARENT"; selectedBottomNav = "PARENT" },
                    icon = { Text("⌂") },
                    label = { Text("Parent") },
                    colors = dashboardNavigationColors(isNightMode)
                )
            }
        } else {
            NavigationBar(
                containerColor = if (isNightMode) Color(0xFF14231C) else Color.White,
                contentColor = if (isNightMode) Color(0xFF8CF0C5) else ZCabGreen
            ) {
                NavigationBarItem(
                    selected = true,
                    onClick = { selectedWorkspace = if (parentRole) "PARENT" else "DRIVER" },
                    icon = { Text(if (parentRole) "⌂" else "⌖") },
                    label = { Text(if (parentRole) "Parent" else "Driver") },
                    colors = dashboardNavigationColors(isNightMode)
                )
            }
        }

        when {
            isAdmin && selectedWorkspace == "ADMIN_DRIVER" -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("GROUPS",
                        color = if (isNightMode) ZCabDarkText else ZCabLightText,
                        fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Text("Manage all school and college duty groups",
                        color = if (isNightMode) Color(0xFFE7F7EE) else Color(0xFF526174),
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard("GROUPS", assignedDutyGroups.size.toString(), "Duty groups", Modifier.weight(1f))
                    val approvedDriverIds = users.filter { account ->
                        !account.accountDisabled && account.accountEnabled &&
                            (account.role.equals("driver", true) ||
                                (account.role.equals("admin", true) &&
                                    (account.driverEnabled ||
                                        (account.uid == currentUserUid && account.driverId.isNotBlank()))))
                    }.map { it.uid }.toSet()
                    val assignedApprovedDriverCount = assignedDutyGroups.map { it.driverUid }
                        .filter { it.isNotBlank() && it in approvedDriverIds }
                        .distinct()
                        .size
                    MetricCard("DRIVERS", assignedApprovedDriverCount.toString(),
                        "Approved & assigned", Modifier.weight(1f))
                    MetricCard("STUDENTS", assignedDutyGroups.sumOf { it.studentCount }.toString(),
                        "Across groups", Modifier.weight(1f))
                }
                ActionButton("+ ADD / MANAGE DRIVERS", { manageGroupsDialog = true }, Modifier.fillMaxWidth())
                if (manageGroupsDialog) {
                    AlertDialog(
                        onDismissRequest = { manageGroupsDialog = false },
                        title = { Text("Manage Z-CAB") },
                        text = { Text("Choose what to manage. Existing groups and student records are kept.") },
                        confirmButton = {
                            TextButton(onClick = { manageGroupsDialog = false; onOpenUserApprovals() }) {
                                Text("DRIVERS")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { manageGroupsDialog = false; onManageDutyGroups() }) {
                                Text("GROUPS & STUDENTS")
                            }
                        },
                        containerColor = if (isNightMode) Color(0xFF17251E) else Color.White,
                        titleContentColor = if (isNightMode) Color.White else Color(0xFF17251E),
                        textContentColor = if (isNightMode) Color(0xFFD7E5DC) else Color(0xFF40534A)
                    )
                }
                assignedDutyGroups.forEach { group ->
                    Surface(
                        color = if (isNightMode) Color(0xFF111C18) else Color.White,
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(group.title, color = if (isNightMode) ZCabDarkText else ZCabLightText,
                                fontWeight = FontWeight.Black, fontSize = 15.sp)
                            val studentLabel = if (group.studentCount == 1) "1 student" else "${group.studentCount} students"
                            Text("$studentLabel • ${group.driverName.ifBlank { "No driver assigned" }}",
                                color = if (isNightMode) ZCabDarkMuted else ZCabLightMuted, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        if (group.tripActive) onStopGroupTrip(group.key)
                                        else onStartGroupTrip(group.key, group.title)
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = dashboardOutlinedButtonColors(isNightMode)
                                ) { Text(if (group.tripActive) "STOP TRIP" else "START TRIP", fontSize = 10.sp) }
                                OutlinedButton(onClick = { onOpenGroupStudents(group.key, group.title) },
                                    colors = dashboardOutlinedButtonColors(isNightMode),
                                    modifier = Modifier.weight(1f)) { Text("STUDENTS", fontSize = 10.sp) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { onAssignGroupDriver(group.key, group.title) },
                                    enabled = !group.tripActive,
                                colors = dashboardOutlinedButtonColors(isNightMode),
                                    modifier = Modifier.weight(1f)) { Text("ASSIGN DRIVER", fontSize = 10.sp) }
                                OutlinedButton(onClick = { selectedWorkspace = "DRIVER"; selectedBottomNav = "DRIVER" },
                                colors = dashboardOutlinedButtonColors(isNightMode),
                                    modifier = Modifier.weight(1f)) { Text("OPEN DRIVER", fontSize = 10.sp) }
                            }
                        }
                    }
                }
            }

            (parentRole || isAdmin) && selectedWorkspace == "PARENT" -> {
                SectionTitle("PARENT HOME", "Everything about your transport in one place")
                SectionTitle("4-STEP TRACKER", "Not Started → Started → Picked Up → School")
                if (parentRole) {
                    var selectedParentStudentId by rememberSaveable { mutableStateOf("") }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        parentDuties.forEach { duty ->
                            FilterChip(
                                selected = duty.studentId == selectedParentStudentId ||
                                    (selectedParentStudentId.isBlank() && duty == parentDuties.firstOrNull()),
                                onClick = { selectedParentStudentId = duty.studentId },
                                label = { Text("${duty.studentName} • ${duty.groupTitle}", fontSize = 11.sp) },
                                colors = dashboardFilterChipColors(isNightMode)
                            )
                        }
                    }
                    val selectedDuty = parentDuties.firstOrNull { it.studentId == selectedParentStudentId }
                        ?: parentDuties.firstOrNull()
                    if (selectedDuty == null) {
                        InfoCard("No linked student yet", "Your assigned group and student will appear here when linked by Admin.")
                    } else {
                        InfoCard(
                            "${selectedDuty.studentName} • ${selectedDuty.groupTitle}",
                            "Driver: ${selectedDuty.driverName.ifBlank { "Not assigned" }} • " +
                                (selectedDuty.shiftName.ifBlank { "Duty group" }) +
                                "\nVehicle: " + selectedDuty.vehicleNumber.ifBlank { "Not listed" }
                        )
                        InfoCard(
                            "MORNING SLOT • HOME → SCHOOL",
                            "Pickup ${selectedDuty.pickupTime.ifBlank { "Not set" }} • " +
                                selectedDuty.pickupAddress.ifBlank { "Home pickup" }
                        )
                        InfoCard(
                            "AFTERNOON / EVENING • SCHOOL → HOME",
                            "Drop ${selectedDuty.dropTime.ifBlank { "Not set" }} • " +
                                selectedDuty.dropAddress.ifBlank { "Home drop" }
                        )
                        if (selectedDuty.delayMinutes > 0L) {
                            InfoCard("+${selectedDuty.delayMinutes} min • ${selectedDuty.delayReason.ifBlank { "Traffic" }}", "Driver delay update")
                        }
                        val step = when {
                            selectedDuty.dropStatus.equals("Arrived", true) ||
                                selectedDuty.dropStatus.equals("Dropped off", true) -> 3
                            selectedDuty.pickupStatus.equals("Child onboard", true) ||
                                selectedDuty.pickupStatus.equals("En Route", true) -> 2
                            selectedDuty.pickupStatus.equals("Trip started", true) ||
                                selectedDuty.pickupStatus.equals("Pickup arrived", true) -> 1
                            else -> 0
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Not Started", "Started", "Picked Up", "School").forEachIndexed { index, label ->
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    color = if (index <= step) Color(0xFF087F5B)
                                        else if (isNightMode) Color(0xFF263A30) else Color(0xFFE8F0EB),
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp, if (isNightMode) Color(0xFF41634F) else ZCabLightBorder
                                    )
                                ) {
                                    Text(
                                        "${index + 1}. $label",
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
                                        color = if (index <= step) Color.White
                                            else if (isNightMode) ZCabDarkMuted else ZCabLightMuted,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                        SectionTitle("TRIP UPDATES FEED", "Live parent updates for this group")
                        val updates = parentTripUpdates.filter { it.groupKey == selectedDuty.groupKey }.take(5)
                        if (updates.isEmpty()) {
                            InfoCard("No trip updates yet", "Updates will appear here when your driver starts or updates the trip.")
                        } else {
                            updates.forEach { update ->
                                InfoCard(update.message, "${update.actor} • ${update.time}")
                            }
                        }
                        val startedAt = selectedDuty.tripStartedAtMillis.takeIf { it > 0L }?.let {
                            java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(it))
                        } ?: "Not recorded"
                        val pickupAt = selectedDuty.pickupUpdatedAtMillis.takeIf { it > 0L }?.let {
                            java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(it))
                        } ?: "Not recorded"
                        val dropAt = selectedDuty.dropUpdatedAtMillis.takeIf { it > 0L }?.let {
                            java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date(it))
                        } ?: "Not recorded"
                        InfoCard("TODAY'S TRIP LOG", "Trip started $startedAt • Pickup $pickupAt • Drop $dropAt")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionButton(
                                "CALL DRIVER",
                                { onCallDriver(selectedDuty.driverPhone) },
                                Modifier.weight(1f),
                                enabled = selectedDuty.driverPhone.isNotBlank()
                            )
                            ActionButton(
                                "WHATSAPP DRIVER",
                                { onWhatsAppDriver(selectedDuty.driverPhone, selectedDuty.studentName) },
                                Modifier.weight(1f),
                                enabled = selectedDuty.driverPhone.isNotBlank()
                            )
                        }
                        ActionButton("CHOOSE LIVE VEHICLE", onOpenParentMap, Modifier.fillMaxWidth())
                        ActionButton(
                            "FOLLOW LIVE VEHICLE",
                            { onOpenParentDutyMap(selectedDuty.groupKey, selectedDuty.groupTitle) },
                            Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    InfoCard("Parent preview", "Parent trip details are private to the linked parent account.")
                    ActionButton("OPEN PARENT PREVIEW", onOpenParentWorkspace, Modifier.fillMaxWidth())
                }
                SectionTitle("JOURNEY HELP", "Trip updates, driver contact and live location")
                ActionGrid(
                    listOf(
                        ActionItem("Book transport", "School / college / office", "＋", onOpenBooking),
                        ActionItem("Call support", "Get help by phone", "☎", onCallAdmin),
                        ActionItem("WhatsApp support", "Message Z-CAB", "◉", onWhatsAppAdmin)
                    )
                )
            }

            !parentRole && selectedWorkspace == "DRIVER" -> {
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
                    Surface(color = if (isNightMode) Color(0xFF111C18) else Color.White, shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
                        modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("🚐", fontSize = 28.sp)
                            Text("No Assigned Duties Yet", color = if (isNightMode) ZCabDarkText else ZCabLightText,
                                fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text("Once you add and assign students in ADMIN + DRIVER, your daily pickup groups will appear here automatically.",
                                color = if (isNightMode) ZCabDarkMuted else ZCabLightMuted, fontSize = 12.sp,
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
                    color = if (isNightMode) Color(0xFF111C18) else Color.White,
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ZCabBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("DUTY STATUS", color = if (isNightMode) ZCabDarkMuted else ZCabLightMuted, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Text(if (isDutyOn) "ON DUTY" else "OFF DUTY",
                                color = if (isDutyOn) ZCabGreen else ZCabRed, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text(if (isDutyOn) "Live duty controls are enabled." else "Switch on when you are ready to work.",
                                color = if (isNightMode) ZCabDarkMuted else ZCabLightMuted, fontSize = 11.sp)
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
                val driverGroups = assignedDutyGroups.filter {
                    it.driverUid == currentUserUid && it.enabled
                }
                val selectedGroup = driverGroups.firstOrNull { it.key == selectedDriverGroupKey }
                    ?: driverGroups.firstOrNull()
                if (selectedGroup != null) {
                    SectionTitle("TODAY'S GROUP", "Select the school shift you are driving")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        driverGroups.forEach { group ->
                            FilterChip(
                                selected = selectedGroup.key == group.key,
                                onClick = { selectedDriverGroupKey = group.key },
                                label = { Text(group.subtitle, fontSize = 11.sp) }
                            )
                        }
                    }
                    val remainingSeconds = ((selectedGroup.liveShareEndsAtMillis - clockNowMillis) / 1_000L)
                        .coerceAtLeast(0L)
                    InfoCard(
                        if (selectedGroup.tripActive && remainingSeconds > 0L) "LIVE • %02d:%02d remaining".format(
                            remainingSeconds / 60L, remainingSeconds % 60L
                        ) else if (selectedGroup.tripActive) "TRIP RUNNING" else "Trip not started",
                        selectedGroup.title
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton(
                            if (selectedGroup.tripActive) "TRIP RUNNING" else "START TRIP",
                            { onStartGroupTrip(selectedGroup.key, selectedGroup.title) },
                            Modifier.weight(1f),
                            enabled = !selectedGroup.tripActive
                        )
                        if (selectedGroup.tripActive) {
                            ActionButton("STOP TRIP", { onStopGroupTrip(selectedGroup.key) }, Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("REACHED SCHOOL", { onReachedSchool(selectedGroup.key) }, Modifier.weight(1f))
                        ActionButton("REACHED HOME", { onReachedHome(selectedGroup.key) }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("WHATSAPP • TRIP STARTED",
                            { onWhatsAppGroupUpdate(selectedGroup.key, "Trip Started") }, Modifier.weight(1f))
                        ActionButton("WHATSAPP • AT SCHOOL",
                            { onWhatsAppGroupUpdate(selectedGroup.key, "At School") }, Modifier.weight(1f))
                        ActionButton("WHATSAPP • AT HOME",
                            { onWhatsAppGroupUpdate(selectedGroup.key, "At Home") }, Modifier.weight(1f))
                    }
                    ActionButton("OPEN LIVE GPS / MAP", onOpenDriverMap, Modifier.fillMaxWidth())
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
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = ZCabBorder)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Z-CAB • SECURE ACCOUNT", color = if (isNightMode) ZCabDarkText else ZCabLightText, fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text(planLabel, color = if (isNightMode) ZCabDarkMuted else ZCabLightMuted, fontSize = 9.sp)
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
    val night = LocalZCabNightMode.current
    val isWhatsApp = item.title.contains("WhatsApp", ignoreCase = true)
    val haptic = LocalHapticFeedback.current
    Surface(
        color = if (night) ZCabDarkSurface else Color.White,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (night) ZCabBorder else ZCabLightBorder),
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
            Surface(
                color = if (isWhatsApp) Color(0xFF16A34A) else if (night) ZCabGreenLight else Color(0xFFE3F4EA),
                shape = if (isWhatsApp) CircleShape else RoundedCornerShape(12.dp)
            ) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    Text(
                        item.symbol,
                        color = if (isWhatsApp) Color.White else if (night) Color(0xFF8CF0C5) else ZCabGreen,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
            Text(
                item.title,
                color = if (night) ZCabDarkText else ZCabLightText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black
            )
            Text(item.subtitle, color = if (night) ZCabDarkMuted else ZCabLightMuted, fontSize = 10.sp, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    val night = LocalZCabNightMode.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = if (night) ZCabDarkText else ZCabLightText, fontSize = 15.sp, fontWeight = FontWeight.Black)
        Text(subtitle, color = if (night) Color(0xFFD1E5DA) else Color(0xFF475569), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MetricCard(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    val night = LocalZCabNightMode.current
    Surface(
        color = if (night) ZCabDarkSurface else Color.White,
        shape = RoundedCornerShape(17.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (night) ZCabBorder else ZCabLightBorder),
        modifier = modifier
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = if (night) ZCabDarkMuted else ZCabLightMuted, fontSize = 9.sp, fontWeight = FontWeight.Black)
            Text(value, color = if (night) Color(0xFF62D4A6) else ZCabGreen, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text(subtitle, color = if (night) ZCabDarkMuted else ZCabLightMuted, fontSize = 10.sp)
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
    val night = LocalZCabNightMode.current
    Surface(
        color = if (night) ZCabDarkSurface else Color.White,
        shape = RoundedCornerShape(17.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (night) ZCabBorder else ZCabLightBorder),
        shadowElevation = 1.dp,
        modifier = modifier.heightIn(min = 70.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(value, color = valueColor, fontSize = 25.sp, fontWeight = FontWeight.Black)
            Text(title, color = if (night) ZCabDarkMuted else ZCabLightMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
@Composable
private fun InfoCard(title: String, message: String) {
    val night = LocalZCabNightMode.current
    Surface(
        color = if (night) ZCabDarkSurface else Color.White,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (night) ZCabBorder else ZCabLightBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = if (night) ZCabDarkText else ZCabLightText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(message, color = if (night) ZCabDarkMuted else ZCabLightMuted, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun TripSummary(trip: ZCabTripItem) {
    InfoCard(trip.child, "${trip.route} • Pickup: ${trip.pickup} • Driver: ${trip.driver.ifBlank { "Not assigned" }} • ${trip.status}")
}

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = ZCabGreen, contentColor = Color.White),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun dashboardNavigationColors(night: Boolean) = NavigationBarItemDefaults.colors(
    selectedIconColor = if (night) Color(0xFF8CF0C5) else ZCabGreen,
    selectedTextColor = if (night) Color(0xFF8CF0C5) else ZCabGreen,
    indicatorColor = if (night) Color(0xFF244333) else Color(0xFFDDF3E6),
    unselectedIconColor = if (night) ZCabDarkMuted else ZCabLightMuted,
    unselectedTextColor = if (night) ZCabDarkMuted else ZCabLightMuted
)

@Composable
private fun dashboardOutlinedButtonColors(night: Boolean) = ButtonDefaults.outlinedButtonColors(
    contentColor = if (night) Color(0xFF8CF0C5) else ZCabGreen,
    disabledContentColor = if (night) ZCabDarkMuted else ZCabLightMuted
)

@Composable
private fun dashboardFilterChipColors(night: Boolean) = FilterChipDefaults.filterChipColors(
    containerColor = if (night) ZCabDarkCard else Color.White,
    labelColor = if (night) ZCabDarkText else ZCabLightText,
    selectedContainerColor = if (night) Color(0xFF244333) else Color(0xFFDDF3E6),
    selectedLabelColor = if (night) Color(0xFF8CF0C5) else ZCabGreen
)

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
