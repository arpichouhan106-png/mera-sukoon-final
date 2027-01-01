package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.onGoogleSignInClicked
import com.example.auth.rememberClassicGoogleSignInLauncher
import com.example.data.MeraSukoonRepository
import com.example.data.SavedAccount
import com.example.data.SavedAccountsStore
import com.example.data.UserPublicProfile
import com.example.data.appStringsFor
import com.example.ui.components.AvatarBadge
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSwitcherBottomSheet(
    currentUid: String,
    currentAuthUid: String,
    currentEmail: String,
    currentProfile: UserPublicProfile?,
    savedAccounts: List<SavedAccount>,
    onSelectSameAccountProfile: (SavedAccount) -> Unit,
    onSwitchGoogleAccount: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onCreateLinkedProfile: (
        nickname: String,
        requestedUsername: String,
        avatarIndex: Long,
        onResult: (Result<UserPublicProfile>) -> Unit
    ) -> Unit = { _, _, _, _ -> },
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    allowCreateNewId: Boolean = false,
    allowAddGoogleAccount: Boolean = true,
    headerTitle: String = "Switch Account",
    headerSubtitle: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val savedStore = remember(context) { SavedAccountsStore(context) }

    var remoteAccounts by remember { mutableStateOf<List<SavedAccount>>(emptyList()) }
    var verifiedLocalAccounts by remember { mutableStateOf<List<SavedAccount>>(emptyList()) }
    var deletedLocalUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isLoadingRemote by remember(currentEmail, currentAuthUid) { mutableStateOf(true) }
    var switchingAccountUid by remember { mutableStateOf<String?>(null) }
    var switchError by remember { mutableStateOf<String?>(null) }
    var passwordPromptAccount by remember { mutableStateOf<SavedAccount?>(null) }
    var switchPasswordInput by remember { mutableStateOf("") }
    var isVerifyingSwitchPassword by remember { mutableStateOf(false) }
    var switchPasswordError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentEmail, currentAuthUid, savedAccounts) {
        isLoadingRemote = true
        val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
        val fetched = MeraSukoonRepository.fetchLinkedProfilesForGoogleAccount(
            db = db,
            email = currentEmail,
            ownerUid = currentAuthUid
        ).getOrNull().orEmpty()

        val idPattern = Regex("^[a-zA-Z0-9_\\-]+$")
        val candidateMap = LinkedHashMap<String, SavedAccount>()
        fetched.forEach { profile ->
            val profileId = profile.userId.ifBlank { profile.id }
            if (profileId.isNotBlank() && idPattern.matches(profileId)) {
                candidateMap[profileId] = SavedAccount(
                    uid = profileId,
                    isGuest = false,
                    nickname = profile.nickname.ifBlank { "Dost" },
                    uniqueId = profile.uniqueId.ifBlank { "#SUK0000" },
                    avatarIndex = profile.avatarIndex,
                    avatarBase64 = profile.avatarBase64,
                    email = profile.email.ifBlank { currentEmail },
                    ownerUid = profile.ownerUid.ifBlank { currentAuthUid }
                )
            }
        }
        savedAccounts.forEach { acc ->
            if (!acc.isGuest && !acc.uid.startsWith("guest_") && acc.uid.isNotBlank() &&
                idPattern.matches(acc.uid) && !candidateMap.containsKey(acc.uid)
            ) {
                candidateMap[acc.uid] = acc
            }
        }

        val removedIds = mutableSetOf<String>()
        val verifiedCandidates = if (db != null && candidateMap.isNotEmpty()) {
            coroutineScope {
                candidateMap.values.map { acc ->
                    async {
                        val snapResult = runCatching {
                            db.collection("users").document(acc.uid).get(Source.SERVER).await()
                        }
                        val snap = snapResult.getOrNull()
                        val err = snapResult.exceptionOrNull()
                        when {
                            snap != null && snap.exists() -> {
                                acc.copy(
                                    nickname = snap.getString("nickname").orEmpty().ifBlank { acc.nickname },
                                    uniqueId = snap.getString("uniqueId").orEmpty().ifBlank { acc.uniqueId },
                                    email = snap.getString("email").orEmpty().ifBlank { acc.email },
                                    ownerUid = snap.getString("ownerUid").orEmpty().ifBlank { acc.ownerUid },
                                    avatarIndex = snap.getLong("avatarIndex") ?: acc.avatarIndex,
                                    avatarBase64 = snap.getString("avatarBase64") ?: acc.avatarBase64
                                )
                            }
                            snap != null && !snap.exists() -> {
                                removedIds.add(acc.uid)
                                null
                            }
                            err is FirebaseFirestoreException &&
                                (err.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                                    err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) -> {
                                removedIds.add(acc.uid)
                                null
                            }
                            else -> {
                                if (acc.uid in deletedLocalUids) null else acc
                            }
                        }
                    }
                }.awaitAll().filterNotNull()
            }
        } else {
            candidateMap.values.filter { it.uid !in deletedLocalUids }
        }

        removedIds.forEach { deletedId ->
            savedStore.removeAccount(deletedId)
        }
        if (removedIds.isNotEmpty()) {
            deletedLocalUids = deletedLocalUids + removedIds
        }

        val verifiedIds = verifiedCandidates.mapTo(HashSet()) { it.uid }
        remoteAccounts = verifiedCandidates.filter { acc ->
            fetched.any { (it.userId.ifBlank { it.id }) == acc.uid }
        }
        verifiedLocalAccounts = verifiedCandidates.filter { it.uid in verifiedIds }
        isLoadingRemote = false
    }

    val displayAccounts = remember(
        verifiedLocalAccounts,
        remoteAccounts,
        deletedLocalUids,
        currentUid,
        currentAuthUid,
        currentEmail,
        currentProfile
    ) {
        val merged = LinkedHashMap<String, SavedAccount>()
        if (currentProfile != null && currentUid.isNotBlank() && currentUid !in deletedLocalUids) {
            val activeId = currentProfile.userId.ifBlank { currentUid }
            merged[activeId] = SavedAccount(
                uid = activeId,
                isGuest = false,
                nickname = currentProfile.nickname.ifBlank { "Dost" },
                uniqueId = currentProfile.uniqueId.ifBlank { "#SUK0000" },
                avatarIndex = currentProfile.avatarIndex,
                avatarBase64 = currentProfile.avatarBase64,
                email = currentProfile.email.ifBlank { currentEmail },
                ownerUid = currentProfile.ownerUid.ifBlank { currentAuthUid }
            )
        }
        remoteAccounts.forEach { acc ->
            if (!acc.isGuest && !acc.uid.startsWith("guest_") && acc.uid.isNotBlank() && acc.uid !in deletedLocalUids) {
                merged[acc.uid] = acc
            }
        }
        verifiedLocalAccounts.forEach { acc ->
            if (!acc.isGuest && !acc.uid.startsWith("guest_") && acc.uid.isNotBlank() &&
                acc.uid !in deletedLocalUids && !merged.containsKey(acc.uid)
            ) {
                merged[acc.uid] = acc
            }
        }
        merged.values.sortedWith(
            compareByDescending<SavedAccount> { it.uid == currentUid }
                .thenByDescending { acc ->
                    (currentAuthUid.isNotBlank() && acc.ownerUid == currentAuthUid) ||
                        (currentEmail.isNotBlank() && acc.email.equals(currentEmail, ignoreCase = true))
                }
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (switchingAccountUid == null) onDismiss() },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitle = headerSubtitle ?: if (currentEmail.isNotBlank()) {
                        "Linked to $currentEmail • Tap any ID to switch instantly"
                    } else {
                        "Apne @username profiles ke beech turant switch karein"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isLoadingRemote) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Linked IDs check ho rahi hain...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            displayAccounts.forEach { acc ->
                val isCurrent = acc.uid == currentUid
                val isSwitchingThis = switchingAccountUid == acc.uid
                val belongsToSameGoogle =
                    (currentAuthUid.isNotBlank() && (acc.ownerUid == currentAuthUid || acc.uid == currentAuthUid)) ||
                        (currentEmail.isNotBlank() && acc.email.equals(currentEmail, ignoreCase = true))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    border = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("switcher_account_row_${acc.uid}")
                        .clickable(enabled = !isCurrent && switchingAccountUid == null) {
                            if (belongsToSameGoogle) {
                                onSelectSameAccountProfile(acc)
                            } else {
                                val savedPwd = savedStore.getDecryptedReauthPassword(acc.uid, acc.email)
                                if (!savedPwd.isNullOrEmpty() && acc.email.isNotBlank()) {
                                    switchingAccountUid = acc.uid
                                    switchError = null
                                    scope.launch {
                                        val signInRes = runCatching {
                                            FirebaseAuth.getInstance()
                                                .signInWithEmailAndPassword(acc.email.trim().lowercase(), savedPwd)
                                                .await()
                                        }
                                        switchingAccountUid = null
                                        if (signInRes.isSuccess) {
                                            savedStore.saveActiveSession(
                                                userId = acc.uid,
                                                username = acc.uniqueId,
                                                email = acc.email
                                            )
                                            onSelectSameAccountProfile(acc)
                                        } else {
                                            switchPasswordInput = ""
                                            switchPasswordError = "Please confirm password for ${acc.uniqueId}"
                                            passwordPromptAccount = acc
                                        }
                                    }
                                } else if (acc.email.isNotBlank()) {
                                    switchPasswordInput = ""
                                    switchPasswordError = null
                                    passwordPromptAccount = acc
                                } else {
                                    savedStore.recordActiveUsername(acc.uniqueId)
                                    onDismiss()
                                    onSwitchGoogleAccount()
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarBadge(
                            avatarIndex = acc.avatarIndex,
                            avatarBase64 = acc.avatarBase64,
                            size = 46.dp,
                            showOnlineDot = isCurrent,
                            isOnline = isCurrent
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = acc.nickname.ifBlank { "Dost" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = acc.uniqueId.ifBlank { "@username" },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (acc.email.isNotBlank()) {
                                Text(
                                    text = acc.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Active ID",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        } else if (isSwitchingThis) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "Switch",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!switchError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = switchError.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (allowAddGoogleAccount) {
                Button(
                    enabled = switchingAccountUid == null,
                    onClick = {
                        onDismiss()
                        onSwitchGoogleAccount()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("switcher_add_google_account_button")
                ) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Account with Another Gmail", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    val promptTarget = passwordPromptAccount
    if (promptTarget != null) {
        AlertDialog(
            onDismissRequest = {
                if (!isVerifyingSwitchPassword) {
                    passwordPromptAccount = null
                    switchPasswordError = null
                }
            },
            title = {
                Text("Switch to ${promptTarget.uniqueId}", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter password for ${promptTarget.email} to switch smoothly without signing out.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = switchPasswordInput,
                        onValueChange = {
                            switchPasswordInput = it
                            switchPasswordError = null
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("switcher_password_confirm_input")
                    )
                    if (!switchPasswordError.isNullOrBlank()) {
                        Text(
                            text = switchPasswordError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isVerifyingSwitchPassword && switchPasswordInput.isNotBlank(),
                    onClick = {
                        isVerifyingSwitchPassword = true
                        switchPasswordError = null
                        scope.launch {
                            val signInRes = runCatching {
                                FirebaseAuth.getInstance()
                                    .signInWithEmailAndPassword(promptTarget.email.trim().lowercase(), switchPasswordInput)
                                    .await()
                            }
                            isVerifyingSwitchPassword = false
                            if (signInRes.isSuccess) {
                                savedStore.saveReauthCredential(
                                    uid = promptTarget.uid,
                                    email = promptTarget.email,
                                    password = switchPasswordInput
                                )
                                savedStore.saveActiveSession(
                                    userId = promptTarget.uid,
                                    username = promptTarget.uniqueId,
                                    email = promptTarget.email
                                )
                                passwordPromptAccount = null
                                onSelectSameAccountProfile(promptTarget)
                            } else {
                                switchPasswordError = signInRes.exceptionOrNull()?.localizedMessage
                                    ?: "Incorrect password."
                            }
                        }
                    },
                    modifier = Modifier.testTag("switcher_password_confirm_button")
                ) {
                    if (isVerifyingSwitchPassword) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Switch Account", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isVerifyingSwitchPassword,
                    onClick = {
                        passwordPromptAccount = null
                        switchPasswordError = null
                    }
                ) {
                    Text(com.example.data.LocalAppStrings.current.cancelLabel)
                }
            }
        )
    }
}

@Composable
fun CreateLinkedUsernameDialog(
    onCreate: (
        nickname: String,
        requestedUsername: String,
        avatarIndex: Long,
        onDone: (Result<UserPublicProfile>) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var nickname by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var selectedAvatar by remember { mutableLongStateOf(0L) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.PersonAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("Create New @Username ID", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Isi Google account par ek naya @username profile banayein. Aap jab chahein dono IDs ke beech switch kar sakte hain.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = nickname,
                    onValueChange = {
                        nickname = it.take(30)
                        errorMsg = null
                    },
                    label = { Text("Nickname (2-30 letters)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_linked_nickname_input")
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it.take(25)
                        errorMsg = null
                    },
                    label = { Text("@Username (e.g. @arpi_02)") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_linked_username_input")
                )

                Text(
                    text = "Avatar chunein:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (idx in 0L..6L) {
                        val selected = selectedAvatar == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { selectedAvatar = idx }
                        ) {
                            Box(modifier = Modifier.padding(3.dp)) {
                                AvatarBadge(avatarIndex = idx, avatarBase64 = null, size = 34.dp)
                            }
                        }
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    isSaving = true
                    errorMsg = null
                    onCreate(nickname, username, selectedAvatar) { res ->
                        isSaving = false
                        res.onFailure { err ->
                            errorMsg = err.localizedMessage ?: "ID create nahi ho saki."
                        }
                    }
                },
                modifier = Modifier.testTag("create_linked_submit_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Create ID", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text(com.example.data.LocalAppStrings.current.cancelLabel)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsSettingsScreen(
    currentUid: String,
    currentAuthUid: String,
    currentEmail: String,
    currentProfile: UserPublicProfile?,
    savedAccounts: List<SavedAccount>,
    appLanguage: String,
    onSwitchLinkedProfile: (SavedAccount) -> Unit,
    onCreateLinkedProfile: (
        nickname: String,
        requestedUsername: String,
        avatarIndex: Long,
        onResult: (Result<UserPublicProfile>) -> Unit
    ) -> Unit,
    onGoogleAccountAuthenticated: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val strings = com.example.data.LocalAppStrings.current
    val snackbarHostState = remember { SnackbarHostState() }
    val savedStore = remember(context) { SavedAccountsStore(context) }

    var isSwitchingGoogle by remember { mutableStateOf(false) }
    var showCreateLinkedDialog by remember { mutableStateOf(false) }
    var remoteAccounts by remember { mutableStateOf<List<SavedAccount>>(emptyList()) }

    LaunchedEffect(currentEmail, currentAuthUid) {
        val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
        val fetched = MeraSukoonRepository.fetchLinkedProfilesForGoogleAccount(
            db = db,
            email = currentEmail,
            ownerUid = currentAuthUid
        ).getOrNull().orEmpty()
        if (fetched.isNotEmpty()) {
            savedStore.mergeRemoteAccounts(fetched, currentEmail, currentAuthUid)
            remoteAccounts = fetched.map { profile ->
                val pid = profile.userId.ifBlank { profile.id }
                SavedAccount(
                    uid = pid,
                    isGuest = false,
                    nickname = profile.nickname.ifBlank { "Dost" },
                    uniqueId = profile.uniqueId.ifBlank { "#SUK0000" },
                    avatarIndex = profile.avatarIndex,
                    avatarBase64 = profile.avatarBase64,
                    email = profile.email.ifBlank { currentEmail },
                    ownerUid = profile.ownerUid.ifBlank { currentAuthUid }
                )
            }
        }
    }

    val classicLauncher = rememberClassicGoogleSignInLauncher(
        onAuthSuccess = { user ->
            isSwitchingGoogle = false
            onGoogleAccountAuthenticated(user.uid)
        },
        onAuthError = { err ->
            isSwitchingGoogle = false
            scope.launch { snackbarHostState.showSnackbar(err) }
        },
        onAuthCancelled = {
            isSwitchingGoogle = false
        }
    )

    fun launchGoogleAccountPicker() {
        isSwitchingGoogle = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { user ->
                isSwitchingGoogle = false
                onGoogleAccountAuthenticated(user.uid)
            },
            onAuthError = { err ->
                isSwitchingGoogle = false
                scope.launch { snackbarHostState.showSnackbar(err) }
            },
            scope = scope,
            onAuthCancelled = {
                isSwitchingGoogle = false
            },
            classicSignInLauncher = classicLauncher,
            forceAccountPicker = true
        )
    }

    val displayAccounts = remember(savedAccounts, remoteAccounts, currentUid, currentProfile, currentEmail, currentAuthUid) {
        val merged = LinkedHashMap<String, SavedAccount>()
        if (currentProfile != null && currentUid.isNotBlank()) {
            val pid = currentProfile.userId.ifBlank { currentUid }
            merged[pid] = SavedAccount(
                uid = pid,
                isGuest = false,
                nickname = currentProfile.nickname.ifBlank { "Dost" },
                uniqueId = currentProfile.uniqueId.ifBlank { "#SUK0000" },
                avatarIndex = currentProfile.avatarIndex,
                avatarBase64 = currentProfile.avatarBase64,
                email = currentProfile.email.ifBlank { currentEmail },
                ownerUid = currentProfile.ownerUid.ifBlank { currentAuthUid }
            )
        }
        remoteAccounts.forEach { acc ->
            if (!acc.isGuest && !acc.uid.startsWith("guest_") && acc.uid.isNotBlank()) {
                merged[acc.uid] = acc
            }
        }
        savedAccounts.forEach { acc ->
            if (!acc.isGuest && !acc.uid.startsWith("guest_") && acc.uid.isNotBlank() && !merged.containsKey(acc.uid)) {
                merged[acc.uid] = acc
            }
        }
        merged.values.toList()
    }

    if (showCreateLinkedDialog) {
        CreateLinkedUsernameDialog(
            onCreate = { nickname, username, avatarIdx, onDone ->
                onCreateLinkedProfile(nickname, username, avatarIdx) { res ->
                    res.onSuccess { createdProfile ->
                        val createdAccount = SavedAccount(
                            uid = createdProfile.userId,
                            isGuest = false,
                            nickname = createdProfile.nickname,
                            uniqueId = createdProfile.uniqueId,
                            avatarIndex = createdProfile.avatarIndex,
                            avatarBase64 = createdProfile.avatarBase64,
                            email = createdProfile.email.ifBlank { currentEmail },
                            ownerUid = createdProfile.ownerUid.ifBlank { currentAuthUid }
                        )
                        savedStore.upsertAccount(createdAccount)
                        showCreateLinkedDialog = false
                        onSwitchLinkedProfile(createdAccount)
                    }
                    onDone(res)
                }
            },
            onDismiss = { showCreateLinkedDialog = false }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.accountsCenterTitle, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("accounts_settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backLabel
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ManageAccounts,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Apne Google account se judi kisi bhi @username ID par turant switch karein ya ek naya Google account jodein — aapki chats aur profile hamesha safe rehti hain.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                if (isSwitchingGoogle) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Google account selector khul raha hai...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Linked & Saved Accounts (${displayAccounts.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        displayAccounts.forEach { acc ->
                            val isCurrent = acc.uid == currentUid
                            val belongsToSameGoogle =
                                (currentAuthUid.isNotBlank() && (acc.ownerUid == currentAuthUid || acc.uid == currentAuthUid)) ||
                                    (currentEmail.isNotBlank() && acc.email.equals(currentEmail, ignoreCase = true))

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                border = if (isCurrent) {
                                    BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("saved_account_row_${acc.uid}")
                                    .clickable(enabled = !isCurrent && !isSwitchingGoogle) {
                                        if (belongsToSameGoogle) {
                                            onSwitchLinkedProfile(acc)
                                        } else {
                                            launchGoogleAccountPicker()
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarBadge(
                                        avatarIndex = acc.avatarIndex,
                                        avatarBase64 = acc.avatarBase64,
                                        size = 44.dp,
                                        showOnlineDot = isCurrent,
                                        isOnline = isCurrent
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = acc.nickname.ifBlank { "Dost" },
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(acc.uniqueId.ifBlank { "@username" })
                                                if (acc.email.isNotBlank()) {
                                                    append(" • ")
                                                    append(acc.email)
                                                }
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isCurrent) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Active",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Text(
                                            text = if (belongsToSameGoogle) "Switch" else "Sign In",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.addAnotherAccount,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        OutlinedButton(
                            onClick = { showCreateLinkedDialog = true },
                            enabled = !isSwitchingGoogle,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("create_linked_id_button")
                        ) {
                            Icon(Icons.Default.AlternateEmail, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create New @Username ID", fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { launchGoogleAccountPicker() },
                            enabled = !isSwitchingGoogle,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("add_google_account_button")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add / Sign in Google Account", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
