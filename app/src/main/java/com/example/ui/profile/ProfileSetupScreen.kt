package com.example.ui.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserPublicProfile
import com.example.ui.FollowConnectionItem
import com.example.ui.components.AvatarBadge
import com.example.ui.components.BUILT_IN_AVATARS
import com.example.ui.components.DeleteAccountConfirmDialog
import com.example.ui.components.GuestGoogleGateDialog
import com.example.ui.components.PrivacyPolicyDialog
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    profile: UserPublicProfile?,
    isEditingExisting: Boolean,
    isGuestMode: Boolean = false,
    isDeletingAccount: Boolean = false,
    appLanguage: String = "Hinglish",
    onSelectLanguage: (String) -> Unit = {},
    followers: List<FollowConnectionItem> = emptyList(),
    following: List<FollowConnectionItem> = emptyList(),
    onAcceptFollowerRequest: (FollowConnectionItem) -> Unit = {},
    onRemoveConnection: (FollowConnectionItem) -> Unit = {},
    onSave: (nickname: String, avatarIndex: Long, avatarBase64: String?, removeCustomPhoto: Boolean) -> Unit,
    onResetToDefault: () -> Unit,
    onDeleteAccount: (() -> Unit)? = null,
    onSkipOrBack: () -> Unit
) {
    BackHandler { onSkipOrBack() }

    val context = LocalContext.current
    var nickname by remember(profile?.nickname) { mutableStateOf(profile?.nickname ?: "") }
    var selectedAvatar by remember(profile?.avatarIndex) { mutableLongStateOf(profile?.avatarIndex ?: 1L) }
    var customAvatarBase64 by remember(profile?.avatarBase64) { mutableStateOf(profile?.avatarBase64) }
    var removePhotoFlag by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showGuestGoogleDialog by remember { mutableStateOf(false) }
    var activeConnectionModalTitle by remember { mutableStateOf<String?>(null) }

    if (showGuestGoogleDialog) {
        GuestGoogleGateDialog(onDismiss = { showGuestGoogleDialog = false })
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(
            selectedLanguage = appLanguage,
            onSelectLanguage = onSelectLanguage,
            onDismiss = { showPrivacyDialog = false }
        )
    }
    if (showDeleteDialog && onDeleteAccount != null) {
        DeleteAccountConfirmDialog(
            isDeleting = isDeletingAccount,
            isGuestMode = isGuestMode,
            onConfirmDelete = onDeleteAccount,
            onDismiss = { showDeleteDialog = false }
        )
    }

    activeConnectionModalTitle?.let { title ->
        val list = if (title == "Followers") followers else following
        AlertDialog(
            onDismissRequest = { activeConnectionModalTitle = null },
            title = { Text("$title (${list.size})", fontWeight = FontWeight.Bold) },
            text = {
                if (list.isEmpty()) {
                    Text(
                        text = if (title == "Followers") "Abhi koi follower nahi hai." else "Aapne abhi kisi ko follow nahi kiya hai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        list.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarBadge(avatarIndex = item.avatarIndex, size = 36.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.nickname,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = if (item.isPending) "${item.uniqueId} • Pending" else item.uniqueId,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (item.isPending && title == "Followers") {
                                        TextButton(onClick = { onAcceptFollowerRequest(item) }) {
                                            Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    TextButton(onClick = { onRemoveConnection(item) }) {
                                        Text(
                                            text = if (title == "Followers") "Remove" else "Unfollow",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeConnectionModalTitle = null }) {
                    Text("Close")
                }
            }
        )
    }

    // Zero-permission Android Photo Picker per Google Play Policy
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val decoded = BitmapFactory.decodeStream(stream)
                    if (decoded != null) {
                        val scaled = Bitmap.createScaledBitmap(decoded, 112, 112, true)
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                        customAvatarBase64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        removePhotoFlag = false
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    Scaffold(
        topBar = {
            if (isEditingExisting) {
                TopAppBar(
                    title = { Text("Edit Profile", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onSkipOrBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Apna Nickname aur DP Chunein (Optional)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Aap kabhi bhi top profile icon se apna naam ya photo badal ya hata sakte hain.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = "Unique Chat ID: ${profile?.uniqueId ?: "..."}",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    if (isEditingExisting) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_followers_card")
                                    .clickable {
                                        if (isGuestMode) {
                                            showGuestGoogleDialog = true
                                        } else {
                                            activeConnectionModalTitle = "Followers"
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${followers.size}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Followers",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_following_card")
                                    .clickable {
                                        if (isGuestMode) {
                                            showGuestGoogleDialog = true
                                        } else {
                                            activeConnectionModalTitle = "Following"
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${following.size}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Following",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    AvatarBadge(
                        avatarIndex = selectedAvatar,
                        avatarBase64 = if (removePhotoFlag) null else customAvatarBase64,
                        size = 84.dp,
                        showOnlineDot = true,
                        isOnline = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("upload_dp_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Upload DP", fontSize = 12.sp)
                        }

                        if (!customAvatarBase64.isNullOrBlank() && !removePhotoFlag) {
                            TextButton(
                                onClick = {
                                    customAvatarBase64 = null
                                    removePhotoFlag = true
                                }
                            ) {
                                Text("Remove Photo", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = nickname,
                        onValueChange = { if (it.length <= 30) nickname = it },
                        label = { Text("Nickname (jaise ChaiLover, Dost_309)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nickname_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "6 Built-in Avatars mein se chunein:",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BUILT_IN_AVATARS.forEach { preset ->
                            val isSelected = selectedAvatar == preset.index && (customAvatarBase64.isNullOrBlank() || removePhotoFlag)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        selectedAvatar = preset.index
                                        customAvatarBase64 = null
                                        removePhotoFlag = true
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .border(
                                            width = if (isSelected) 3.dp else 0.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .padding(2.dp)
                                ) {
                                    AvatarBadge(avatarIndex = preset.index, size = 42.dp)
                                }
                                Text(
                                    text = preset.label,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            val finalName = nickname.trim().ifBlank { profile?.nickname ?: "Dost_309" }
                            onSave(finalName, selectedAvatar, customAvatarBase64, removePhotoFlag)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_profile_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Save Profile & Continue", fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (isEditingExisting) {
                        TextButton(
                            onClick = onResetToDefault,
                            modifier = Modifier.testTag("reset_profile_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove Nickname & DP (Guest Mode)", color = MaterialTheme.colorScheme.outline)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = { showPrivacyDialog = true },
                                modifier = Modifier.testTag("edit_profile_privacy_button")
                            ) {
                                Icon(Icons.Default.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Privacy Policy", fontSize = 12.sp)
                            }
                            if (onDeleteAccount != null) {
                                TextButton(
                                    onClick = { showDeleteDialog = true },
                                    modifier = Modifier.testTag("edit_profile_delete_account_button")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteForever,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Delete My Account",
                                        color = MaterialTheme.colorScheme.error,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    } else {
                        TextButton(
                            onClick = onSkipOrBack,
                            modifier = Modifier.testTag("skip_profile_button")
                        ) {
                            Text(
                                text = "Skip",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
