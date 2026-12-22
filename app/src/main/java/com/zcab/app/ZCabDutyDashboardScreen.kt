package com.zcab.app

import android.widget.LinearLayout
import android.content.Intent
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
    onSignOut: () -> Unit,
    isNightMode: Boolean,
    onToggleNightMode: (Boolean) -> Unit
) {
    CompositionLocalProvider(LocalZCabNightMode provides isNightMode) {
    val pending = users.count { it.role.equals("pending", true) }
    val parentRole = userRole.equals("parent", true) || userRole.equals("student", true)
    val roleLabel = if (isAdmin) "ADMIN" else if (parentRole) "PARENT" else "DRIVER"
    val haptic = LocalHapticFeedback.current
    val homeScrollState = rememberScrollState()
    val homeScope = rememberCoroutineScope()
    var selectedWorkspace by rememberSaveable {
        mutableStateOf(if (isAdmin) "ADMIN_DRIVER" else if (parentRole) "PARENT" else "DRIVER")
    }
    var selectedBottomNav by rememberSaveable { mutableStateOf("HOME") }
    val homeWorkspace = if (isAdmin) "ADMIN_DRIVER" else if (parentRole) "PARENT" else "DRIVER"

    // Android system Back returns from the secondary workspace to the account's home workspace.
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
        // Brand and account identity
        Surface(
            color = if (isNightMode) Color(0xFF13231D) else ZCabWhite,
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, if (isNightMode) Color(0xFF315342) else ZCabBorder),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.zcab_logo),
                    contentDescription = "Z-CAB logo",
                    modifier = Modifier.size(54.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Z-CAB", color = if (isNightMode) Color.White else ZCabBlack, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("ALL-IN-ONE HOME  •  SCHOOL  •  COLLEGE  •  TRANSPORT", color = if (isNightMode) Color(0xFFA9C4B8) else ZCabMuted, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Hello, $userName", color = if (isNightMode) Color.White else ZCabBlack, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Surface(color = ZCabGreenLight, shape = RoundedCornerShape(50)) {
                    Text(roleLabel, color = ZCabGreen, fontSize = 10.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp))
                }
            }
        }

        // V10 BUSINESS PROFILE — native Android version of the supplied HTML reference.
        val shareContext = LocalContext.current
        Surface(
            color = if (isNightMode) Color(0xFF13231D) else Color(0xFFFFFFFF),
            shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp, if (isNightMode) Color(0xFF315342) else ZCabBorder
            ),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth()) {
                Surface(
                    color = if (isNightMode) Color(0xFF10251D) else Color(0xFFE8F6EF),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Z-CAB", color = if (isNightMode) Color.White else ZCabBlack,
                                fontSize = 25.sp, fontWeight = FontWeight.Black)
                            Text("SAFE & RELIABLE RIDES", color = if (isNightMode) Color(0xFFB7E8D0) else ZCabGreen,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("MAXI CAB & AUTO SERVICES", color = if (isNightMode) Color(0xFFD7E8DE) else ZCabMuted,
                                fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Surface(
                            color = if (isNightMode) Color(0xFF1C382B) else Color(0xFFD1FAE5),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Z", color = ZCabGreen, fontSize = 42.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 17.dp, vertical = 5.dp))
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Z-CAB School & College Transport",
                        color = if (isNightMode) Color.White else ZCabBlack,
                        fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text("Two-way school and college transportation services",
                        color = if (isNightMode) Color(0xFFB8C7C0) else ZCabMuted, fontSize = 12.sp)
                    Text("☎  +91 99400 71351  ·  zcab.rides@gmail.com",
                        color = if (isNightMode) Color(0xFFB8C7C0) else ZCabMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        OutlinedButton(onClick = onOpenAbout, shape = RoundedCornerShape(13.dp)) {
                            Text("BUSINESS DETAILS", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Z-CAB School & College Transport")
                                    putExtra(Intent.EXTRA_TEXT,
                                        "Z-CAB — Safe & Reliable Rides\\nTwo-way school and college transportation services\\nCall: +91 99400 71351\\nEmail: zcab.rides@gmail.com")
                                }
                                try { shareContext.startActivity(Intent.createChooser(send, "Share Z-CAB")) }
                                catch (_: Exception) { }
                            },
                            shape = RoundedCornerShape(13.dp)
                        ) { Text("SHARE", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // V10 school service catalogue entry point. Live group details remain in the existing secure workspace.
        Surface(
            color = if (isNightMode) Color(0xFF13231D) else Color.White,
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp, if (isNightMode) Color(0xFF315342) else ZCabBorder
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("School service catalog", color = if (isNightMode) Color.White else ZCabBlack,
                        fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    Text("4 GROUPS", color = if (isNightMode) Color(0xFFB8C7C0) else ZCabMuted,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Text("SIET College  ·  Anjuman School  ·  Al Hira Model School  ·  AHI Academy for Women",
                    color = if (isNightMode) Color(0xFFD5E5DC) else ZCabMuted,
                    fontSize = 12.sp, lineHeight = 18.sp)
                Button(
                    onClick = { if (isAdmin) onManageDutyGroups() else onOpenAllGroupsStudents() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZCabGreen),
                    shape = RoundedCornerShape(13.dp)
                ) { Text("OPEN SCHOOL GROUPS", fontSize = 11.sp, fontWeight = FontWeight.Black) }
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
                        listOf("ADMIN_DRIVER", "ADMIN_WORKPLACE", "PARENT_APPROVALS", "DRIVER")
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
                                        "ADMIN_DRIVER" -> "OWNER\nADMIN\nDRIVER"
                                        "ADMIN_WORKPLACE" -> "ADMIN\nWORKPLACE"
                                        "PARENT_APPROVALS" -> "PARENT"
                                        else -> tab
                                    },
                                    color = if (active) Color.White else if (isNightMode) Color(0xFFE4ECE7) else Color(0xFF344054),
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 3
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isAdmin && selectedWorkspace == "ADMIN_DRIVER") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isNightMode) "DARK MODE" else "LIGHT MODE",
                    color = if (isNightMode) Color(0xFFA9C4B8) else ZCabMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Switch(checked = isNightMode, onCheckedChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleNightMode(it)
                }, modifier = Modifier.height(28.dp),
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF06704A),
                        uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF8C9B95), uncheckedBorderColor = Color(0xFF4F5E58)))
            }
        }

        if (!isAdmin || selectedWorkspace != "ADMIN_DRIVER") {
        // Compact day and availability status pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (isNightMode) Color(0xFF183B2A) else Color(0xFFFFF9E8),
                shape = RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (isNightMode) Color(0xFF10B981) else Color(0xFFFDE68A)),
                modifier = Modifier.clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleNightMode(!isNightMode)
                }
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isNightMode) "☾" else "☀", color = if (isNightMode) Color(0xFF6EE7B7) else Color(0xFFB45309), fontSize = 16.sp)
                    Text(if (isNightMode) "Night" else "Sun", color = if (isNightMode) Color.White else Color(0xFF854D0E), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Switch(checked = isNightMode, onCheckedChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleNightMode(it)
                    }, modifier = Modifier.height(27.dp),
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF06704A),
                            uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF8C9B95), uncheckedBorderColor = Color(0xFF4F5E58)))
                }
            }
            Surface(
                color = if (isDutyOn) Color(0xFFE9FBF4) else Color(0xFFFFF0F0),
                shape = RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(
                    2.dp,
                    if (isDutyOn) Color(0xFF86E6C1) else Color(0xFFFCA5A5)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 68.dp)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleDuty(!isDutyOn)
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier.size(14.dp)
                            .background(
                                if (isDutyOn) Color(0xFF10B981) else Color(0xFFDC2626),
                                RoundedCornerShape(50)
                            )
                    )
                    Text(
                        if (isDutyOn) "Online" else "Offline",
                        color = if (isDutyOn) Color(0xFF047857) else Color(0xFFB91C1C),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 78.dp, height = 48.dp)
                            .background(
                                if (isDutyOn) Color(0xFF10B981) else Color(0xFFDC2626),
                                RoundedCornerShape(50)
                            )
                            .padding(horizontal = 5.dp),
                        contentAlignment = if (isDutyOn) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(
                            Modifier.size(38.dp)
                                .background(Color.White, RoundedCornerShape(50))
                        )
                    }
                }
            }
        }

        // One clear hero panel with a simple transport illustration
        Surface(
            color = ZCabGreen,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().shadow(5.dp, RoundedCornerShape(24.dp))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, top = 16.dp, end = 10.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        when {
                            isAdmin -> "YOUR FLEET, ONE PLACE"
                            parentRole -> "YOUR CHILD'S JOURNEY"
                            else -> "TODAY'S DUTY"
                        },
                        color = Color(0xFFD1FAE5), fontSize = 10.sp, fontWeight = FontWeight.Black
                    )
                    Text(
                        when {
                            isAdmin -> "Manage Z-CAB easily"
                            parentRole -> "Stay informed at every step"
                            else -> if (isDutyOn) "You are on duty" else "Ready when you are"
                        },
                        color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, lineHeight = 25.sp
                    )
                    Text(
                        when {
                            isAdmin -> "$pending approvals • ${trips.size} cloud trips"
                            parentRole -> "Bookings, updates and live vehicle"
                            else -> "Driver ID: ${driverId.ifBlank { "—" }} • ${assignedDutyGroups.size} assigned duties"
                        },
                        color = Color(0xFFE7FFF1), fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                    )
                    if (!isAdmin && !parentRole) {
                        Surface(color = if (isDutyOn) Color(0xFFBBF7D0) else Color.White, shape = RoundedCornerShape(50)) {
                            Text(if (isDutyOn) "● DUTY ON" else "● DUTY OFF",
                                color = if (isDutyOn) Color(0xFF14532D) else ZCabBlack,
                                fontSize = 10.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                ZCabVanIllustration(Modifier.size(width = 116.dp, height = 104.dp))
            }
        }

        }

        when {
            isAdmin && selectedWorkspace == "ADMIN_DRIVER" -> {
                SectionTitle("OWNER HOME", "All Z-CAB schedules and student journeys")
                // Keep the first screen short and understandable; open detailed duty settings only on request.
                Surface(color = if (isNightMode) Color(0xFF13231D) else ZCabWhite,
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isNightMode) Color(0xFF315342) else ZCabBorder),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("TODAY AT A GLANCE", color = if (isNightMode) Color(0xFFE6F2EC) else ZCabBlack,
                            fontSize = 15.sp, fontWeight = FontWeight.Black)
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                            WorkspaceSummaryCard("DUTY GROUPS", assignedDutyGroups.size.toString(), Modifier.weight(1f))
                            WorkspaceSummaryCard("ACTIVE", assignedDutyGroups.count { it.enabled }.toString(), Modifier.weight(1f), valueColor = ZCabGreen)
                            WorkspaceSummaryCard("PENDING", pending.toString(), Modifier.weight(1f))
                        }
                        Text("Manage your Z-CAB fleet and daily duties in one place.",
                            color = if (isNightMode) Color(0xFFA9C4B8) else ZCabMuted, fontSize = 12.sp)
                    }
                }
                Surface(color = if (isNightMode) Color(0xFF13231D) else ZCabWhite,
                    shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isNightMode) Color(0xFF315342) else ZCabBorder),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("MY DRIVER DUTY", color = if (isNightMode) Color(0xFFE6F2EC) else ZCabBlack,
                            fontSize = 15.sp, fontWeight = FontWeight.Black)
                        Text("Driver ID • ${driverId.ifBlank { "—" }}",
                            color = if (isNightMode) Color(0xFFA9C4B8) else Color(0xFF1F3B31),
                            fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(if (isDutyOn) "You are currently on duty." else "You are currently off duty.",
                            color = if (isNightMode) Color(0xFFA9C4B8) else ZCabMuted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isDutyOn) {
                                OutlinedButton(onClick = {}, enabled = false,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Text("START DUTY", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                Button(onClick = { onToggleDuty(false) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB42318), contentColor = Color.White)) {
                                    Text("END DUTY", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                            } else {
                                Button(onClick = { onToggleDuty(true) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ZCabGreen, contentColor = Color.White)) {
                                    Text("START DUTY", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                OutlinedButton(onClick = {}, enabled = false,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Text("END DUTY", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        ActionButton("OPEN TODAY'S DUTY SCHEDULE  →", onOpenDutySchedules, Modifier.fillMaxWidth())
                    }
                }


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
        Text(title, color = if (night) Color.White else ZCabBlack, fontSize = 15.sp, fontWeight = FontWeight.Black)
        Text(subtitle, color = if (night) Color(0xFFD1E5DA) else ZCabMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
