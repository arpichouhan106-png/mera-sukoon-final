package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatHelper
import com.example.data.CloudinaryPostMediaUploader
import com.example.notifications.SukoonNotificationHelper
import com.example.data.CallSession
import com.example.data.ChatGestureOption
import com.example.data.ChatRequest
import com.example.data.ConnectionStatus
import com.example.data.DilKiBaatPost
import com.example.data.canViewDilKiBaatFeedPost
import com.example.data.FREE_DAILY_AI_LIMIT
import com.example.data.FREE_DAILY_POST_LIMIT
import com.example.data.GUPSHUP_MESSAGE_LIFETIME_MS
import com.example.data.GUPSHUP_MESSAGE_MAX_COUNT
import com.example.data.GlobalNotice
import com.example.data.GuestSessionStore
import com.example.data.HostChatMessage
import com.example.data.HostChatThread
import com.example.data.LISTENER_MOOD_TOPICS
import com.example.data.listenerTopicMatches
import com.example.data.LiveListenerRequest
import com.example.data.DEFAULT_FREE_INTRO_MINUTES
import com.example.data.LiveSettings
import com.example.data.MIN_REWARD_WITHDRAWAL_RS
import com.example.data.RewardsConfig
import com.example.data.MeraSukoonRepository
import com.example.data.OWNER_EMAIL
import com.example.data.OwnerEscalationNotification
import com.example.data.PrivateChat
import com.example.data.PrivateMessage
import com.example.data.RewardClaim
import com.example.data.ReelComment
import com.example.data.ReelItem
import com.example.data.ReelReport
import com.example.data.ReelsRepository
import com.example.data.RoomMessage
import com.example.data.StoryItem
import com.example.data.UiState
import com.example.data.UserPrivateInfo
import com.example.data.UserPublicProfile
import com.example.data.ProfanityFilter
import com.example.data.ThemePreferences
import com.example.data.UserNotificationItem
import com.example.data.VOICE_MAX_BASE64_LEN
import com.example.data.VOICE_MAX_SECONDS
import com.example.data.ANONYMOUS_LISTENER_SESSION_NAME
import com.example.data.ANONYMOUS_SESSION_HANDLE
import com.example.data.ANONYMOUS_USER_SESSION_NAME
import com.example.data.effectivePostLikeGoal
import com.example.data.formatAudioDuration
import com.example.data.formatFriendUsernameHandle
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.example.data.cache.FirestoreCacheConfig
import com.example.data.cache.SukoonOfflineCacheRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

private const val TAG = "MeraSukoonVM"
private const val STOP_TIMEOUT_MS = 5000L

data class FollowConnectionItem(
    val pairId: String,
    val userId: String,
    val nickname: String,
    val uniqueId: String,
    val avatarIndex: Long,
    val isPending: Boolean = false,
    val request: ChatRequest? = null
)

data class MatchedListenerNavTarget(
    val chatId: String,
    val friendId: String,
    val friendName: String,
    val friendAvatarIndex: Long,
    val friendUniqueId: String
)

private const val LISTENER_ESCALATION_TIMEOUT_SEC = 20

class MeraSukoonViewModel(
    private val repository: MeraSukoonRepository,
    private val aiHelper: AiChatHelper,
    val currentUserId: String,
    val currentUserEmail: String,
    private val currentUserGoogleName: String,
    private val guestStore: GuestSessionStore? = null,
    private val appContext: Context? = null
) : ViewModel() {

    val isGuestMode: Boolean = repository.isGuestMode
    val isOwner: Boolean
        get() {
            if (isGuestMode) return false
            if (FirebaseAuth.getInstance().currentUser?.email?.equals(OWNER_EMAIL, ignoreCase = true) == true) return true
            if (currentUserEmail.trim().equals(OWNER_EMAIL, ignoreCase = true)) return true
            val authEmail = runCatching { Firebase.auth.currentUser?.email }.getOrNull().orEmpty()
            if (authEmail.trim().equals(OWNER_EMAIL, ignoreCase = true)) return true
            if (currentUserId == "owner_uid_999") return true
            val privEmail = runCatching { (myPrivateInfo.value as? UiState.Success)?.data?.email }.getOrNull().orEmpty()
            if (privEmail.trim().equals(OWNER_EMAIL, ignoreCase = true)) return true
            val profEmail = runCatching { (myPublicProfile.value as? UiState.Success)?.data?.email }.getOrNull().orEmpty()
            if (profEmail.trim().equals(OWNER_EMAIL, ignoreCase = true)) return true
            return false
        }

    @Volatile
    private var isAppInForeground: Boolean = true

    @Volatile
    private var isMeriChatsOpen: Boolean = false

    private val _migratedGuestIds = MutableStateFlow(guestStore?.getMigratedGuestIds().orEmpty())
    val migratedGuestIds: StateFlow<Set<String>> = _migratedGuestIds.asStateFlow()

    private val _isCheckingBootstrap = MutableStateFlow(true)
    val isCheckingBootstrap: StateFlow<Boolean> = _isCheckingBootstrap.asStateFlow()

    private val _showInitialProfileSetup = MutableStateFlow(false)
    val showInitialProfileSetup: StateFlow<Boolean> = _showInitialProfileSetup.asStateFlow()

    private val _bootstrapError = MutableStateFlow<String?>(null)
    val bootstrapError: StateFlow<String?> = _bootstrapError.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    private val _streamingAiText = MutableStateFlow<String?>(null)
    val streamingAiText: StateFlow<String?> = _streamingAiText.asStateFlow()

    private val _isAiGenerating = MutableStateFlow(false)
    val isAiGenerating: StateFlow<Boolean> = _isAiGenerating.asStateFlow()

    private val _aiErrorMessage = MutableStateFlow<String?>(null)
    val aiErrorMessage: StateFlow<String?> = _aiErrorMessage.asStateFlow()

    private val _clearedTimestamps = MutableStateFlow<Map<String, Long>>(emptyMap())
    val clearedTimestamps: StateFlow<Map<String, Long>> = _clearedTimestamps.asStateFlow()

    private val _locallyDeletedMessageIds = MutableStateFlow<Set<String>>(emptySet())
    val locallyDeletedMessageIds: StateFlow<Set<String>> = _locallyDeletedMessageIds.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _profileSaveError = MutableStateFlow<String?>(null)
    val profileSaveError: StateFlow<String?> = _profileSaveError.asStateFlow()

    private val _searchResults = MutableStateFlow<List<UserPublicProfile>>(emptyList())
    val searchResults: StateFlow<List<UserPublicProfile>> = _searchResults.asStateFlow()

    private val _isSearchingUsers = MutableStateFlow(false)
    val isSearchingUsers: StateFlow<Boolean> = _isSearchingUsers.asStateFlow()

    private val _searchUsersError = MutableStateFlow<String?>(null)
    val searchUsersError: StateFlow<String?> = _searchUsersError.asStateFlow()

    private var searchJob: Job? = null
    private var humanFallbackJob: Job? = null

    private val themePrefs: ThemePreferences? = appContext?.let { ThemePreferences(it.applicationContext) }
    private val offlineCache: SukoonOfflineCacheRepository? =
        appContext?.let { SukoonOfflineCacheRepository.getInstance(it.applicationContext) }
    private val _chatReadTimestamps = MutableStateFlow(themePrefs?.loadChatReadTimestamps(currentUserId).orEmpty())
    val chatReadTimestamps: StateFlow<Map<String, Long>> = _chatReadTimestamps.asStateFlow()

    private val _optimisticRoomMessages = MutableStateFlow<Map<String, List<RoomMessage>>>(emptyMap())
    private val _optimisticPrivateMessages = MutableStateFlow<Map<String, List<PrivateMessage>>>(emptyMap())
    private val _optimisticHostMessages = MutableStateFlow<List<HostChatMessage>>(emptyList())

    private val _optimisticAcceptedRequests = MutableStateFlow<Map<String, ChatRequest>>(emptyMap())
    val optimisticAcceptedRequests: StateFlow<Map<String, ChatRequest>> = _optimisticAcceptedRequests.asStateFlow()

    private val _optimisticRemovedRequestIds = MutableStateFlow<Set<String>>(emptySet())
    val optimisticRemovedRequestIds: StateFlow<Set<String>> = _optimisticRemovedRequestIds.asStateFlow()

    private val _pendingFollowBackUserIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingFollowBackUserIds: StateFlow<Set<String>> = _pendingFollowBackUserIds.asStateFlow()

    private val _activeRoomId = MutableStateFlow<String?>(null)
    private val _activePrivateChatId = MutableStateFlow<String?>(null)
    private val _selectedHostUserId = MutableStateFlow<String?>(null)

    private val _selectedListenerMood = MutableStateFlow(LISTENER_MOOD_TOPICS.first())
    val selectedListenerMood: StateFlow<String> = _selectedListenerMood.asStateFlow()

    private val _isRefreshingHome = MutableStateFlow(false)
    val isRefreshingHome: StateFlow<Boolean> = _isRefreshingHome.asStateFlow()
    private val _homeRefreshNonce = MutableStateFlow(0)

    private val _activeLiveRequestId = MutableStateFlow<String?>(null)
    val activeLiveRequestId: StateFlow<String?> = _activeLiveRequestId.asStateFlow()

    private val _isSearchingLiveListener = MutableStateFlow(false)
    val isSearchingLiveListener: StateFlow<Boolean> = _isSearchingLiveListener.asStateFlow()

    private val _liveCountdownSec = MutableStateFlow(0)
    val liveCountdownSec: StateFlow<Int> = _liveCountdownSec.asStateFlow()

    private val _matchedListenerNavigation = MutableStateFlow<MatchedListenerNavTarget?>(null)
    val matchedListenerNavigation: StateFlow<MatchedListenerNavTarget?> = _matchedListenerNavigation.asStateFlow()

    private val _fallbackToHostAiSignal = MutableStateFlow<String?>(null)
    val fallbackToHostAiSignal: StateFlow<String?> = _fallbackToHostAiSignal.asStateFlow()

    private var liveMatchObserveJob: Job? = null
    private var liveMatchCountdownJob: Job? = null

    private val markedSeenMessageIds = mutableSetOf<String>()
    private val notificationListenerRegistrations = mutableListOf<ListenerRegistration>()

    private fun <T> Flow<T>.toUiStateFlow(initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .flowOn(Dispatchers.Default)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Stream error", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Data load error"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = initial
            )

    private val _unfollowedPairIds = MutableStateFlow(themePrefs?.getUnfollowedPairIds(currentUserId).orEmpty())
    val unfollowedPairIds: StateFlow<Set<String>> = _unfollowedPairIds.asStateFlow()

    private val _deletedPrivateChatIds = MutableStateFlow<Set<String>>(emptySet())

    val myPublicProfile: StateFlow<UiState<UserPublicProfile?>> = run {
        var cachedProfile: UserPublicProfile? = if (!isGuestMode) {
            appContext?.let { ctx ->
                com.example.data.FriendProfileCache.get(ctx, currentUserId)?.toUserPublicProfile()
            }
        } else null
        repository.observePublicProfile(currentUserId)
            .map<UserPublicProfile?, UiState<UserPublicProfile?>> { profile ->
                if (profile != null) {
                    cachedProfile = profile
                    if (!isGuestMode) {
                        appContext?.let { ctx ->
                            viewModelScope.launch(Dispatchers.IO) {
                                com.example.data.FriendProfileCache.putFromProfile(ctx, currentUserId, profile)
                            }
                        }
                    }
                    UiState.Success(profile)
                } else {
                    cachedProfile?.let { UiState.Success(it) } ?: UiState.Success(null)
                }
            }
            .flowOn(Dispatchers.IO)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (cachedProfile != null) {
                    emit(UiState.Success(cachedProfile))
                } else {
                    Log.w(TAG, "Stream error", firestoreError ?: error)
                    emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Data load error"))
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = cachedProfile?.let { UiState.Success(it) } ?: UiState.Loading
            )
    }

    val myPrivateInfo: StateFlow<UiState<UserPrivateInfo?>> =
        repository.observePrivateInfo(currentUserId).toUiStateFlow()

    val privateChats: StateFlow<UiState<List<PrivateChat>>> = run {
        var cachedChats: List<PrivateChat> = emptyList()
        combine(
            repository.observeMyPrivateChats(),
            _deletedPrivateChatIds
        ) { chats, deletedIds ->
            val filtered = if (deletedIds.isEmpty()) chats else chats.filterNot { it.id in deletedIds }
            if (!isGuestMode && offlineCache != null && filtered.isNotEmpty()) {
                cachedChats = filtered
                viewModelScope.launch(Dispatchers.IO) {
                    offlineCache.savePrivateChats(currentUserId, filtered.take(15))
                }
            }
            UiState.Success(filtered) as UiState<List<PrivateChat>>
        }
            .flowOn(Dispatchers.Default)
            .onStart {
                if (!isGuestMode && offlineCache != null) {
                    val cached = offlineCache.getLatestPrivateChats(currentUserId)
                    if (cached.isNotEmpty()) {
                        cachedChats = cached
                        emit(UiState.Success(cached))
                    }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (cachedChats.isNotEmpty()) {
                    emit(UiState.Success(cachedChats))
                } else {
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Stream error", rootError)
                    emit(UiState.Error(rootError.localizedMessage ?: "Data load error"))
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )
    }

    val chatRequests: StateFlow<UiState<List<ChatRequest>>> =
        repository.observeChatRequests().toUiStateFlow()

    private val _storiesPageLimit = MutableStateFlow(20)
    private val _isStoriesFeedActive = MutableStateFlow(true)
    private var cachedStories: List<StoryItem> = emptyList()

    private val _confessionsPageLimit = MutableStateFlow(15)
    private val _isConfessionsFeedActive = MutableStateFlow(false)
    private var cachedConfessions: List<DilKiBaatPost> = emptyList()

    val activeStories: StateFlow<UiState<List<StoryItem>>> =
        combine(_isStoriesFeedActive, _storiesPageLimit, _homeRefreshNonce) { active, limit, _ -> active to limit }
            .distinctUntilChanged()
            .flatMapLatest { (active, limit) ->
                if (!active) {
                    flowOf(UiState.Success(cachedStories))
                } else {
                    repository.observeActiveStories(limitCount = limit)
                        .map { list ->
                            cachedStories = list
                            UiState.Success(list) as UiState<List<StoryItem>>
                        }
                        .onStart {
                            emit(
                                if (cachedStories.isNotEmpty()) UiState.Success(cachedStories)
                                else UiState.Success(emptyList())
                            )
                        }
                        .catch { error ->
                            if (error is CancellationException) throw error
                            emit(UiState.Error(error.localizedMessage ?: "Stories load nahi ho sake."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Success(emptyList())
            )

    val confessions: StateFlow<UiState<List<DilKiBaatPost>>> =
        combine(_isConfessionsFeedActive, _confessionsPageLimit, _homeRefreshNonce) { active, limit, _ -> active to limit }
            .distinctUntilChanged()
            .flatMapLatest { (active, limit) ->
                if (!active) {
                    flow {
                        if (cachedConfessions.isEmpty() && !isGuestMode && offlineCache != null) {
                            val cached = offlineCache.getLatestFeedPosts()
                            if (cached.isNotEmpty()) cachedConfessions = cached
                        }
                        emit(UiState.Success(cachedConfessions))
                    }
                } else {
                    repository.observeConfessions(limitCount = limit)
                        .map { list ->
                            cachedConfessions = list
                            if (!isGuestMode && offlineCache != null && list.isNotEmpty()) {
                                viewModelScope.launch(Dispatchers.IO) {
                                    offlineCache.saveFeedPosts(list.take(15))
                                }
                            }
                            UiState.Success(list) as UiState<List<DilKiBaatPost>>
                        }
                        .onStart {
                            if (cachedConfessions.isEmpty() && !isGuestMode && offlineCache != null) {
                                val cached = offlineCache.getLatestFeedPosts()
                                if (cached.isNotEmpty()) cachedConfessions = cached
                            }
                            emit(
                                if (cachedConfessions.isNotEmpty()) UiState.Success(cachedConfessions)
                                else UiState.Loading
                            )
                        }
                        .catch { error ->
                            if (error is CancellationException) throw error
                            if (cachedConfessions.isNotEmpty()) {
                                emit(UiState.Success(cachedConfessions))
                            } else {
                                emit(UiState.Error(error.localizedMessage ?: "Posts load nahi ho sake."))
                            }
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    fun setStoriesFeedActive(active: Boolean) {
        _isStoriesFeedActive.value = active
    }

    fun loadMoreStories() {
        val current = _storiesPageLimit.value
        if (current < 100 && cachedStories.size >= (current - 2).coerceAtLeast(1)) {
            _storiesPageLimit.value = (current + 20).coerceAtMost(100)
        }
    }

    fun setConfessionsFeedActive(active: Boolean) {
        _isConfessionsFeedActive.value = active
    }

    fun loadMoreConfessions() {
        if (isGuestMode) return
        viewModelScope.launch {
            repository.loadMoreConfessionsPage()
        }
    }

    fun refreshHomeFeed() {
        if (_isRefreshingHome.value) return
        viewModelScope.launch {
            _isRefreshingHome.value = true
            repository.resetFeedPagination()
            _homeRefreshNonce.value = _homeRefreshNonce.value + 1
            runCatching { repository.fetchUserPublicProfile(currentUserId) }
            delay(650L)
            _isRefreshingHome.value = false
        }
    }

    val notificationsList: StateFlow<UiState<List<UserNotificationItem>>> =
        repository.observeAllNotifications().toUiStateFlow(UiState.Success(emptyList()))

    val onlineListeners: StateFlow<List<UserPublicProfile>> =
        repository.observeOnlineListeners()
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )

    val myRewardClaims: StateFlow<List<RewardClaim>> =
        repository.observeMyRewardClaims()
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )

    val liveSettings: StateFlow<LiveSettings> =
        repository.observeLiveSettings()
            .catch { error ->
                if (error is CancellationException) throw error
                emit(LiveSettings())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = LiveSettings()
            )

    val rewardsConfig: StateFlow<RewardsConfig> =
        combine(liveSettings, myPublicProfile) { ls, profileState ->
            val profile = (profileState as? UiState.Success)?.data
            val effectiveGoal = effectivePostLikeGoal(
                baseGoal = ls.postLikeTarget.toLong(),
                isFoundingVip = profile?.isFoundingVip == true
            )
            RewardsConfig(
                likeGoalPerPost = effectiveGoal,
                postRewardRs = ls.postRewardAmount.toDouble(),
                talkRatePerMinRs = ls.listenerRatePer10Min / 10.0,
                minWithdrawalRs = ls.minWithdrawalAmount.toLong(),
                freeIntroMinutes = DEFAULT_FREE_INTRO_MINUTES
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = RewardsConfig()
        )

    private val _localSukoonHideMyId = MutableStateFlow(themePrefs?.isSukoonHideMyIdNow() ?: false)
    val sukoonHideMyId: StateFlow<Boolean> =
        combine(_localSukoonHideMyId, myPublicProfile) { localHidden, profileState ->
            (profileState as? UiState.Success)?.data?.hideIdInSukoon ?: localHidden
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = themePrefs?.isSukoonHideMyIdNow() ?: false
        )

    private val _localPrivateAccount = MutableStateFlow(themePrefs?.isPrivateAccountNow(currentUserId) ?: false)
    private val _hasLocalPrivateOverride = MutableStateFlow(false)

    val isPrivateAccount: StateFlow<Boolean> = combine(
        myPublicProfile,
        _localPrivateAccount,
        _hasLocalPrivateOverride
    ) { profState, localVal, hasOverride ->
        val profile = (profState as? UiState.Success)?.data
        if (hasOverride) localVal else (profile?.isPrivateAccount ?: localVal)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = themePrefs?.isPrivateAccountNow(currentUserId) ?: false
    )

    val acceptedFollowerIds: StateFlow<Set<String>> = combine(
        chatRequests,
        privateChats,
        _unfollowedPairIds,
        _optimisticAcceptedRequests
    ) { reqState, chatState, unfollowed, optAccepted ->
        val ids = mutableSetOf<String>()
        (reqState as? UiState.Success)?.data.orEmpty().forEach { req ->
            if (req.status == "ACCEPTED" && req.id !in unfollowed) {
                val otherId = if (req.requesterId == currentUserId) req.receiverId else req.requesterId
                if (otherId.isNotBlank() && otherId != currentUserId) ids.add(otherId)
            }
        }
        optAccepted.values.forEach { req ->
            if (req.id !in unfollowed) {
                val otherId = if (req.requesterId == currentUserId) req.receiverId else req.requesterId
                if (otherId.isNotBlank() && otherId != currentUserId) ids.add(otherId)
            }
        }
        (chatState as? UiState.Success)?.data.orEmpty().forEach { chat ->
            if (chat.id !in unfollowed) {
                val otherId = if (chat.user1Id == currentUserId) chat.user2Id else chat.user1Id
                if (otherId.isNotBlank() && otherId != currentUserId) ids.add(otherId)
            }
        }
        ids
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptySet()
        )

    val pendingFollowUserIds: StateFlow<Set<String>> = chatRequests
        .map { reqState ->
            (reqState as? UiState.Success)?.data.orEmpty()
                .filter { it.status == "PENDING" && it.requesterId == currentUserId && it.receiverId.isNotBlank() }
                .map { it.receiverId }
                .toSet()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptySet()
        )

    val connectedFriendChats: StateFlow<List<PrivateChat>> = combine(
        privateChats,
        _unfollowedPairIds,
        _deletedPrivateChatIds
    ) { chatState, unfollowed, deleted ->
        (chatState as? UiState.Success)?.data.orEmpty()
            .filter { chat ->
                chat.id !in unfollowed &&
                    chat.id !in deleted &&
                    !chat.listenerChat &&
                    (chat.user1Id == currentUserId || chat.user2Id == currentUserId)
            }
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val visibleConfessionsFeed: StateFlow<UiState<List<DilKiBaatPost>>> = combine(
        confessions,
        acceptedFollowerIds
    ) { state, followers ->
        when (state) {
            is UiState.Success -> UiState.Success(
                state.data.filter { post ->
                    canViewDilKiBaatFeedPost(
                        post = post,
                        currentUserId = currentUserId,
                        acceptedFollowerIds = followers
                    )
                }
            )
            else -> state
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val officialHostPhotoBase64: StateFlow<String?> =
        repository.observeOfficialHostPhotoBase64()
            .catch { error ->
                if (error is CancellationException) throw error
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = null
            )

    val myDilKiBaatPosts: StateFlow<List<DilKiBaatPost>> = confessions
        .map { state ->
            (state as? UiState.Success)?.data
                // Strictly exclude photo/video media_post entries from ₹51 Dil Ki Baat reward calculations
                ?.filter { it.authorId == currentUserId && !it.isMediaPost() }
                ?.sortedByDescending { it.heartUserIds.size }
                .orEmpty()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val myMediaPosts: StateFlow<List<DilKiBaatPost>> = confessions
        .map { state ->
            (state as? UiState.Success)?.data
                ?.filter { it.authorId == currentUserId && it.isMediaPost() && it.isLive() }
                ?.sortedByDescending { it.createdAtMs }
                ?.take(com.example.data.AppFeatureFlags.MAX_PERSONAL_PROFILE_POSTS)
                .orEmpty()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val myDilKiBaatLikes: StateFlow<Long> = myDilKiBaatPosts
        .map { posts -> posts.sumOf { it.heartUserIds.size.toLong() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = 0L
        )

    val likeGameCoins: StateFlow<Long> = myDilKiBaatLikes

    val paidTalkMinutes: StateFlow<Long> = myPublicProfile
        .map { profState -> (profState as? UiState.Success)?.data?.paidTalkMinutes ?: 0L }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = 0L
        )

    val estimatedRewardBalanceDouble: StateFlow<Double> = combine(
        myPublicProfile,
        myDilKiBaatPosts,
        rewardsConfig
    ) { profState, posts, cfg ->
        val talkMins = (profState as? UiState.Success)?.data?.paidTalkMinutes ?: 0L
        val talkEarnings = talkMins.toDouble() * cfg.talkRatePerMinRs
        val eligibleUnclaimedCount = posts.count { !it.rewardClaimed && it.heartUserIds.size.toLong() >= cfg.likeGoalPerPost }
        val postEarnings = eligibleUnclaimedCount.toDouble() * cfg.postRewardRs
        talkEarnings + postEarnings
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = 0.0
    )

    val estimatedRewardBalance: StateFlow<Long> = estimatedRewardBalanceDouble
        .map { kotlin.math.floor(it + 1e-6).toLong() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = 0L
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val waitingListenerRequests: StateFlow<List<LiveListenerRequest>> =
        myPublicProfile
            .flatMapLatest { profState ->
                val profile = (profState as? UiState.Success)?.data
                if (profile == null || !profile.listenerMode || profile.listenerStatus == "BUSY") {
                    flowOf(emptyList())
                } else {
                    val myTopics = profile.listenerTopics
                    repository.observeWaitingListenerRequests()
                        .map { requests ->
                            if (myTopics.isEmpty()) requests
                            else {
                                val matched = requests.filter { it.mood in myTopics }
                                if (matched.isNotEmpty()) matched else requests
                            }
                        }
                        .catch { emit(emptyList()) }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )

    val unreadNotificationCount: StateFlow<Int> = combine(
        notificationsList,
        chatRequests,
        myPrivateInfo,
        _optimisticAcceptedRequests,
        _optimisticRemovedRequestIds
    ) { notifsState, chatReqsState, privState, optAccepted, optRemoved ->
        val blockedIds = (privState as? UiState.Success)?.data?.blockedUserIds.orEmpty().toSet()
        val pendingRequests = (chatReqsState as? UiState.Success)?.data.orEmpty().filter {
            it.status == "PENDING" &&
                it.receiverId == currentUserId &&
                it.requesterId !in blockedIds &&
                it.id !in optAccepted &&
                it.id !in optRemoved
        }
        val pendingRequesterIds = pendingRequests.map { it.requesterId }.toSet()
        val notifs = (notifsState as? UiState.Success)?.data.orEmpty()
        val visibleUnreadNotifs = notifs.filter { notif ->
            !notif.isRead && when (notif.type) {
                "POST_LIKE" -> true
                "FOLLOW_REQUEST", "CHAT_REQUEST" -> {
                    notif.senderUid !in pendingRequesterIds && notif.senderUid !in blockedIds
                }
                else -> false
            }
        }
        pendingRequests.size + visibleUnreadNotifs.size
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = 0
        )

    val unreadChatIds: StateFlow<Set<String>> = combine(
        privateChats,
        chatReadTimestamps,
        myPrivateInfo
    ) { chatsState, readMap, privState ->
        val blocked = (privState as? UiState.Success)?.data?.blockedUserIds.orEmpty().toSet()
        val chats = (chatsState as? UiState.Success)?.data.orEmpty()
        chats.mapNotNull { chat ->
            val friendId = if (chat.user1Id == currentUserId) chat.user2Id else chat.user1Id
            val isIncoming = friendId !in blocked &&
                chat.lastSenderId.isNotBlank() &&
                chat.lastSenderId != currentUserId &&
                chat.lastMessage.isNotBlank()
            if (!isIncoming) return@mapNotNull null
            val msgMs = chat.updatedAt?.toDate()?.time ?: chat.createdAt?.toDate()?.time ?: 0L
            val readMs = readMap[chat.id] ?: 0L
            if (msgMs > readMs) chat.id else null
        }.toSet()
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptySet()
        )

    val globalNotice: StateFlow<GlobalNotice?> = combine(
        repository.observeGlobalNotice(),
        liveSettings
    ) { repoNotice, ls ->
        if (ls.bannerEnabled && ls.bannerText.isNotBlank()) {
            GlobalNotice(
                id = "live_settings_banner",
                message = ls.bannerText,
                isActive = true,
                updatedBy = ls.updatedBy,
                updatedAt = ls.updatedAt
            )
        } else {
            repoNotice
        }
    }.catch { err ->
        if (err is CancellationException) throw err
        emit(null)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val ownerEscalations: StateFlow<List<OwnerEscalationNotification>> = myPublicProfile
        .flatMapLatest {
            if (isOwner) repository.observeOwnerEscalations() else flowOf(emptyList())
        }
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val allUsersForOwner: StateFlow<List<UserPublicProfile>> = myPublicProfile
        .flatMapLatest {
            if (isOwner) repository.observeAllUsersForOwner() else flowOf(emptyList())
        }
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val allRewardClaimsForOwner: StateFlow<List<RewardClaim>> = myPublicProfile
        .flatMapLatest {
            if (isOwner) repository.observeAllRewardClaimsForOwner() else flowOf(emptyList())
        }
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val myHostThread: StateFlow<UiState<HostChatThread?>> =
        repository.observeHostThread(currentUserId).toUiStateFlow()

    val myHostMessages: StateFlow<UiState<List<HostChatMessage>>> =
        combine(
            repository.observeHostMessages(currentUserId)
                .map<List<HostChatMessage>, UiState<List<HostChatMessage>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Data load error"))
                },
            _optimisticHostMessages
        ) { serverState, optimistic ->
            when (serverState) {
                is UiState.Success -> {
                    val serverIds = serverState.data.mapTo(HashSet()) { it.id }
                    val pending = optimistic.filter { it.id !in serverIds }
                    UiState.Success(serverState.data + pending)
                }
                else -> {
                    if (optimistic.isNotEmpty()) UiState.Success(optimistic) else serverState
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val allHostThreads: StateFlow<UiState<List<HostChatThread>>> =
        repository.observeAllHostThreads()
            .map<List<HostChatThread>, UiState<List<HostChatThread>>> { UiState.Success(it) }
            .catch { err ->
                Log.w(TAG, "allHostThreads error: ${err.message}", err)
                emit(UiState.Success(emptyList()))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeRoomMessages: StateFlow<UiState<List<RoomMessage>>> =
        combine(
            _activeRoomId.flatMapLatest { roomId ->
                if (roomId == null) flowOf<UiState<List<RoomMessage>>>(UiState.Success(emptyList()))
                else repository.observeRoomMessages(roomId)
                    .map<List<RoomMessage>, UiState<List<RoomMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Data load error"))
                    }
            },
            _activeRoomId,
            _optimisticRoomMessages
        ) { serverState, roomId, optimisticMap ->
            val nowMs = System.currentTimeMillis()
            val cutoffMs = nowMs - GUPSHUP_MESSAGE_LIFETIME_MS
            val optimistic = if (roomId != null) {
                optimisticMap[roomId].orEmpty().filter { it.effectiveCreatedAtMs(nowMs) >= cutoffMs }
            } else emptyList()
            when (serverState) {
                is UiState.Success -> {
                    val serverActive = serverState.data.filter { it.effectiveCreatedAtMs(nowMs) >= cutoffMs }
                    val serverIds = serverActive.mapTo(HashSet()) { it.id }
                    val pending = optimistic.filter { it.id !in serverIds }
                    UiState.Success((serverActive + pending).takeLast(GUPSHUP_MESSAGE_MAX_COUNT))
                }
                else -> {
                    if (optimistic.isNotEmpty()) UiState.Success(optimistic.takeLast(GUPSHUP_MESSAGE_MAX_COUNT)) else serverState
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val activePrivateMessages: StateFlow<UiState<List<PrivateMessage>>> =
        combine(
            _activePrivateChatId.flatMapLatest { chatId ->
                if (chatId == null) flowOf<UiState<List<PrivateMessage>>>(UiState.Success(emptyList()))
                else {
                    var hasCachedChatMessages = false
                    var cachedChatMessages: List<PrivateMessage> = emptyList()
                    repository.observePrivateMessages(chatId)
                        .map<List<PrivateMessage>, UiState<List<PrivateMessage>>> { msgs ->
                            if (!isGuestMode && offlineCache != null && msgs.isNotEmpty()) {
                                cachedChatMessages = msgs
                                hasCachedChatMessages = true
                                viewModelScope.launch(Dispatchers.IO) {
                                    offlineCache.savePrivateMessages(chatId, currentUserId, msgs.takeLast(15))
                                }
                            }
                            UiState.Success(msgs)
                        }
                        .onStart {
                            if (!isGuestMode && offlineCache != null) {
                                val cached = offlineCache.getLatestPrivateMessages(chatId, currentUserId)
                                if (cached.isNotEmpty()) {
                                    cachedChatMessages = cached
                                    hasCachedChatMessages = true
                                    emit(UiState.Success(cached))
                                }
                            }
                        }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            if (hasCachedChatMessages) {
                                emit(UiState.Success(cachedChatMessages))
                            } else {
                                emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Data load error"))
                            }
                        }
                }
            },
            _activePrivateChatId,
            _optimisticPrivateMessages
        ) { serverState, chatId, optimisticMap ->
            val optimistic = if (chatId != null) optimisticMap[chatId].orEmpty() else emptyList()
            when (serverState) {
                is UiState.Success -> {
                    val serverIds = serverState.data.mapTo(HashSet()) { it.id }
                    val pending = optimistic.filter { it.id !in serverIds }
                    UiState.Success(serverState.data + pending)
                }
                else -> {
                    if (optimistic.isNotEmpty()) UiState.Success(optimistic) else serverState
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    fun loadMorePrivateMessages(chatId: String) {
        if (isGuestMode || chatId.isBlank()) return
        viewModelScope.launch {
            repository.loadMorePrivateMessages(chatId)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedHostThread: StateFlow<UiState<HostChatThread?>> =
        _selectedHostUserId.flatMapLatest { targetUid ->
            if (targetUid == null) flowOf<UiState<HostChatThread?>>(UiState.Success(null))
            else repository.observeHostThread(targetUid)
                .map<HostChatThread?, UiState<HostChatThread?>> { UiState.Success(it) }
                .catch { err ->
                    Log.w(TAG, "selectedHostThread error: ${err.message}", err)
                    emit(UiState.Success(null))
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedHostMessages: StateFlow<UiState<List<HostChatMessage>>> =
        _selectedHostUserId.flatMapLatest { targetUid ->
            if (targetUid == null) flowOf<UiState<List<HostChatMessage>>>(UiState.Success(emptyList()))
            else repository.observeHostMessages(targetUid)
                .map<List<HostChatMessage>, UiState<List<HostChatMessage>>> { UiState.Success(it) }
                .catch { err ->
                    Log.w(TAG, "selectedHostMessages error: ${err.message}", err)
                    emit(UiState.Success(emptyList()))
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    @Volatile
    private var isViewModelCleared: Boolean = false

    init {
        runBootstrapCheck()
        if (!isGuestMode && appContext != null) {
            val ctx = appContext.applicationContext
            viewModelScope.launch(Dispatchers.IO) {
                delay(350L)
                if (!isViewModelCleared) {
                    startRealTimeNotificationObservers(ctx)
                }
            }
        }
        viewModelScope.launch {
            myPublicProfile.collect { state ->
                val profile = (state as? UiState.Success)?.data ?: return@collect
                if (!profile.isOwnerAccount()) {
                    themePrefs?.setOnlineVisibilityEnabled(profile.showOnlineStatus)
                }
            }
        }
    }

    fun deleteMessageForMe(messageId: String) {
        _locallyDeletedMessageIds.value = _locallyDeletedMessageIds.value + messageId
        _statusBannerMessage.value = "Message aapke liye delete ho gaya."
    }

    fun deleteMessageForEveryone(
        roomIdOrChatId: String,
        messageId: String,
        isRoom: Boolean,
        isHostChat: Boolean = false
    ) {
        viewModelScope.launch {
            val res = when {
                isHostChat -> repository.deleteHostMessage(currentUserId, messageId)
                isRoom -> repository.deleteRoomMessage(roomIdOrChatId, messageId)
                else -> repository.deletePrivateMessage(roomIdOrChatId, messageId)
            }
            res.onSuccess {
                when {
                    isHostChat -> {
                        _optimisticHostMessages.value = _optimisticHostMessages.value.filter { it.id != messageId }
                    }
                    isRoom -> {
                        val copy = _optimisticRoomMessages.value.toMutableMap()
                        copy[roomIdOrChatId] = copy[roomIdOrChatId].orEmpty().filter { it.id != messageId }
                        _optimisticRoomMessages.value = copy
                    }
                    else -> {
                        val copy = _optimisticPrivateMessages.value.toMutableMap()
                        copy[roomIdOrChatId] = copy[roomIdOrChatId].orEmpty().filter { it.id != messageId }
                        _optimisticPrivateMessages.value = copy
                    }
                }
                _statusBannerMessage.value = "Message sabke liye unsend / delete ho gaya."
            }.onFailure { err ->
                _statusBannerMessage.value = err.localizedMessage ?: "Message delete nahi ho saka."
            }
        }
    }

    fun clearRoomMessagesForEveryone(roomId: String) {
        if (!isOwner || roomId.isBlank()) return
        viewModelScope.launch {
            repository.clearRoomMessages(roomId)
                .onSuccess { deletedCount ->
                    val copy = _optimisticRoomMessages.value.toMutableMap()
                    copy.remove(roomId)
                    _optimisticRoomMessages.value = copy
                    _statusBannerMessage.value = if (deletedCount > 0) {
                        "🧹 GupShup Room ke $deletedCount messages saaf ho gaye!"
                    } else {
                        "🧹 GupShup Room pehle se hi bilkul saaf hai!"
                    }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Room messages saaf nahi ho sake."
                }
        }
    }

    fun markChatRead(chatId: String, timestampMs: Long = System.currentTimeMillis()) {
        if (chatId.isBlank()) return
        val prefs = themePrefs ?: return
        prefs.markChatRead(currentUserId, chatId, timestampMs)
        _chatReadTimestamps.value = prefs.chatReadTimestamps.value
    }

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
    }

    fun onAppLifecycleStart() {
        isAppInForeground = true
        if (isOwner) return
        val showStatus = (myPublicProfile.value as? UiState.Success)?.data?.showOnlineStatus
            ?: (themePrefs?.isOnlineVisibilityEnabledNow() ?: true)
        viewModelScope.launch {
            repository.updatePresenceLifecycle(
                isCurrentlyOnline = true,
                showOnlineStatus = showStatus
            )
        }
    }

    fun onAppLifecycleStop() {
        isAppInForeground = false
        if (isOwner) return
        val showStatus = (myPublicProfile.value as? UiState.Success)?.data?.showOnlineStatus
            ?: (themePrefs?.isOnlineVisibilityEnabledNow() ?: true)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            repository.updatePresenceLifecycle(
                isCurrentlyOnline = false,
                showOnlineStatus = showStatus
            )
        }
    }

    fun setMeriChatsOpen(isOpen: Boolean) {
        isMeriChatsOpen = isOpen
    }

    private var activeCallListener: ListenerRegistration? = null

    private fun clearNotificationListeners() {
        synchronized(notificationListenerRegistrations) {
            notificationListenerRegistrations.forEach { reg ->
                runCatching { reg.remove() }
            }
            notificationListenerRegistrations.clear()
        }
        runCatching { activeCallListener?.remove() }
        activeCallListener = null
    }

    private fun registerNotificationListener(reg: ListenerRegistration) {
        val shouldRemoveImmediately = synchronized(notificationListenerRegistrations) {
            if (isViewModelCleared) {
                true
            } else {
                notificationListenerRegistrations.add(reg)
                false
            }
        }
        if (shouldRemoveImmediately) {
            runCatching { reg.remove() }
        }
    }

    override fun onCleared() {
        isViewModelCleared = true
        clearNotificationListeners()
        super.onCleared()
    }

    private fun startRealTimeNotificationObservers(context: Context) {
        SukoonNotificationHelper.ensureNotificationChannel(context)
        SukoonNotificationHelper.ensureAlertsNotificationChannel(context)
        clearNotificationListeners()

        val firestore = repository.firestoreInstanceOrNull() ?: return
        val authUid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty()
            .ifBlank { currentUserId }
        val prefs = ThemePreferences(context)
        @OptIn(ExperimentalCoroutinesApi::class)
        val observerWorker = Dispatchers.Default.limitedParallelism(1)

        // 1. Instant direct snapshot listener for personal chat messages & voice notes (routed to Meri Chats, never Bell)
        val chatsQuery = if (currentUserId == authUid) {
            firestore.collection("private_chats").whereArrayContains("participantIds", currentUserId)
        } else {
            firestore.collection("private_chats").whereArrayContains("ownerUids", authUid)
        }
        var chatsInitialized = false
        val lastKnownChats = mutableMapOf<String, Pair<Long, String>>()
        registerNotificationListener(chatsQuery.addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
            if (error != null) {
                Log.w(TAG, "Instant private chats listener error: ${error.message}")
                return@addSnapshotListener
            }
            viewModelScope.launch(observerWorker) {
                val chats = snap?.toObjects(PrivateChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .orEmpty()
                    .filter { currentUserId in it.participantIds }
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }

                val blockedIds = runCatching {
                    (myPrivateInfo.value as? UiState.Success)?.data?.blockedUserIds.orEmpty()
                }.getOrDefault(emptyList())

                if (!chatsInitialized) {
                    chats.forEach { chat ->
                        val updatedMs = chat.updatedAt?.toDate()?.time ?: 0L
                        lastKnownChats[chat.id] = updatedMs to chat.lastMessage
                    }
                    chatsInitialized = true
                    return@launch
                }

                chats.forEach { chat ->
                    val updatedMs = chat.updatedAt?.toDate()?.time ?: 0L
                    val prev = lastKnownChats[chat.id]
                    val isIncoming = chat.lastSenderId.isNotBlank() &&
                        chat.lastSenderId != currentUserId &&
                        chat.lastSenderId !in blockedIds &&
                        chat.lastMessage.isNotBlank()
                    val hasChanged = prev == null ||
                        updatedMs > prev.first ||
                        (chat.lastMessage != prev.second && updatedMs >= prev.first)

                    lastKnownChats[chat.id] = updatedMs to chat.lastMessage

                    if (isIncoming && hasChanged) {
                        val isViewingThisChat = isAppInForeground && _activePrivateChatId.value == chat.id
                        if (!isViewingThisChat) {
                            val isUser1Sender = chat.user1Id == chat.lastSenderId
                            val senderName = if (isUser1Sender) chat.user1Name else chat.user2Name
                            val senderUniqueId = if (isUser1Sender) chat.user1UniqueId else chat.user2UniqueId
                            val senderAvatar = if (isUser1Sender) chat.user1AvatarIndex else chat.user2AvatarIndex
                            SukoonNotificationHelper.showPrivateMessageNotification(
                                context = context,
                                chatId = chat.id,
                                friendId = chat.lastSenderId,
                                senderName = senderName,
                                senderUniqueId = senderUniqueId,
                                friendAvatarIndex = senderAvatar,
                                rawPreview = chat.lastMessage
                            )
                        }
                    }
                }
            }
        })

        // 2. Instant direct snapshot listener for incoming Follow / Chat Requests
        val requestsQuery = if (currentUserId == authUid) {
            firestore.collection("chat_requests").whereArrayContains("participantIds", currentUserId)
        } else {
            firestore.collection("chat_requests").whereArrayContains("ownerUids", authUid)
        }
        val alertedReqIds = prefs.getAlertedNotificationIds("${currentUserId}_req").toMutableSet()
        var requestsInitialized = false
        registerNotificationListener(requestsQuery.addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
            if (error != null) {
                Log.w(TAG, "Instant chat requests listener error: ${error.message}")
                return@addSnapshotListener
            }
            viewModelScope.launch(observerWorker) {
                val blockedIds = runCatching {
                    (myPrivateInfo.value as? UiState.Success)?.data?.blockedUserIds.orEmpty()
                }.getOrDefault(emptyList())
                val incoming = snap?.toObjects(ChatRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .orEmpty()
                    .filter {
                        it.status == "PENDING" &&
                            it.receiverId == currentUserId &&
                            it.requesterId !in blockedIds
                    }
                if (!requestsInitialized) {
                    incoming.forEach { req ->
                        if (req.id.isNotBlank() && alertedReqIds.add(req.id)) {
                            prefs.markNotificationAlerted("${currentUserId}_req", req.id)
                        }
                    }
                    requestsInitialized = true
                    return@launch
                }
                incoming.forEach { req ->
                    if (req.id.isNotBlank() && alertedReqIds.add(req.id)) {
                        prefs.markNotificationAlerted("${currentUserId}_req", req.id)
                        SukoonNotificationHelper.showFollowRequestNotification(
                            context = context,
                            pairId = req.id,
                            requesterName = req.requesterName.ifBlank { "Dost" },
                            requesterUniqueId = req.requesterUniqueId
                        )
                    }
                }
            }
        })

        // 3. Instant direct snapshot listener for Bell alerts (Follow Requests & Post Likes ONLY)
        val handledNotifIds = prefs.getAlertedNotificationIds(currentUserId).toMutableSet()
        registerNotificationListener(firestore.collection("notifications")
            .document(currentUserId)
            .collection("items")
            .whereEqualTo("isRead", false)
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Instant central notifications listener error: ${error.message}")
                    return@addSnapshotListener
                }
                viewModelScope.launch(observerWorker) {
                    val docs = snap?.documents.orEmpty()
                        .sortedByDescending { it.getTimestamp("timestamp")?.toDate()?.time ?: 0L }
                    docs.forEach { doc ->
                        val type = doc.getString("type").orEmpty()
                        val title = doc.getString("title").orEmpty()
                        val body = doc.getString("body").orEmpty()
                        val isAllowedSystemBellAlert = type == "POST_LIKE" ||
                            type == "FOLLOW_REQUEST" ||
                            type == "CHAT_REQUEST" ||
                            type == "SUNDAY_VIP_WINNER"
                        if (isAllowedSystemBellAlert && doc.id.isNotBlank() && handledNotifIds.add(doc.id)) {
                            prefs.markNotificationAlerted(currentUserId, doc.id)
                            if (title.isNotBlank() && body.isNotBlank()) {
                                SukoonNotificationHelper.showGeneralAlertNotification(
                                    context = context,
                                    notifId = doc.id,
                                    title = title,
                                    body = body
                                )
                            }
                        }
                    }
                }
            })

        // 4. Instant direct snapshot listener for Owner priority escalations
        if (isOwner) {
            SukoonNotificationHelper.ensureHostServiceChannel(context)
            SukoonNotificationHelper.ensureOwnerEscalationsChannel(context)
            registerNotificationListener(firestore.collection("owner_notifications")
                .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                    if (error != null) {
                        Log.w(TAG, "Instant owner escalations listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    viewModelScope.launch(observerWorker) {
                        val escalations = snap?.documents.orEmpty().mapNotNull { doc ->
                            runCatching {
                                doc.toObject(OwnerEscalationNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                    ?.copy(id = doc.id)
                            }.getOrNull()
                        }.filter { !it.isRead && it.type == "owner_listener_escalation" }
                            .sortedByDescending { it.timestamp }
                        escalations.forEach { esc ->
                            SukoonNotificationHelper.showOwnerEscalationNotification(
                                context = context,
                                ownerUid = authUid,
                                escalationId = esc.id,
                                title = esc.title.ifBlank { "🔔 Urgent Listener Escalation" },
                                body = esc.message.ifBlank {
                                    "${esc.userName.ifBlank { "A user" }} ko Sukoon Host se baat karni hai"
                                }
                            )
                        }
                    }
                })
        }

        // 5. System Alerts via Android Notification Bar (Owner Offers, 500 Likes Goal, Talking Minutes, UPI Approvals)
        val sysAlertBucket = "${currentUserId}_sys_alerts"
        val bannerBucket = "${currentUserId}_banner_alerts"
        val handledSysAlerts = prefs.getAlertedNotificationIds(sysAlertBucket).toMutableSet()
        val handledBannerAlerts = prefs.getAlertedNotificationIds(bannerBucket).toMutableSet()

        // 5a. Owner Live Offers / Announcements (delivered in system notification bar instead of Home banner)
        registerNotificationListener(firestore.collection("app_config")
            .document("live_settings")
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null || snap == null || !snap.exists()) return@addSnapshotListener
                val bannerEnabled = snap.getBoolean("bannerEnabled") ?: false
                val bannerText = snap.getString("bannerText").orEmpty().trim()
                if (bannerEnabled && bannerText.isNotBlank()) {
                    val bannerKey = "offer_${bannerText.hashCode()}"
                    if (handledBannerAlerts.add(bannerKey)) {
                        prefs.markNotificationAlerted(bannerBucket, bannerKey)
                        SukoonNotificationHelper.showGeneralAlertNotification(
                            context = context,
                            notifId = bannerKey,
                            title = "🎁 Mera Sukoon Offer & Update",
                            body = bannerText
                        )
                    }
                }
            })

        // 5b. Post Reaches Likes Milestone (250 for Founding 50 VIP, else liveSettings.postLikeTarget)
        registerNotificationListener(firestore.collection("confessions")
            .whereEqualTo("authorId", currentUserId)
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null || snap == null) return@addSnapshotListener
                val myProfile = (myPublicProfile.value as? UiState.Success)?.data
                val isFoundingVip = myProfile?.isFoundingVip == true
                val target = effectivePostLikeGoal(
                    baseGoal = liveSettings.value.postLikeTarget.toLong(),
                    isFoundingVip = isFoundingVip
                ).toInt()
                val rewardAmount = liveSettings.value.postRewardAmount.coerceAtLeast(1)
                snap.documents.forEach { doc ->
                    val heartsCount = (doc.get("heartUserIds") as? List<*>)?.size ?: 0
                    if (heartsCount >= target) {
                        val goalKey = "post_goal_${doc.id}_$target"
                        if (handledSysAlerts.add(goalKey)) {
                            prefs.markNotificationAlerted(sysAlertBucket, goalKey)
                            val titleText = if (isFoundingVip) {
                                "👑 Founding VIP: $target Likes Poore!"
                            } else {
                                "🎉 $target Likes Poore Ho Gaye!"
                            }
                            val bodyText = if (isFoundingVip) {
                                "🎉 बधाई हो Founding VIP! आपकी पोस्ट पर $target असली Likes पूरे हो गए हैं—आपके वॉलेट में ₹$rewardAmount जुड़ गए हैं!"
                            } else {
                                "Badhai ho! Aapki Dil Ki Baat post par $target Likes poore ho gaye hain — ₹$rewardAmount reward jud gaya hai!"
                            }
                            SukoonNotificationHelper.showGeneralAlertNotification(
                                context = context,
                                notifId = goalKey,
                                title = titleText,
                                body = bodyText
                            )
                        }
                    }
                }
            })

        // 5c. Listener Talking-Minutes Milestone (every 10 paidTalkMinutes)
        registerNotificationListener(firestore.collection("users")
            .document(currentUserId)
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null || snap == null || !snap.exists()) return@addSnapshotListener
                val talkMins = snap.getLong("paidTalkMinutes") ?: 0L
                val milestone = (talkMins / 10L) * 10L
                if (milestone >= 10L) {
                    val talkKey = "talk_milestone_${currentUserId}_$milestone"
                    if (handledSysAlerts.add(talkKey)) {
                        prefs.markNotificationAlerted(sysAlertBucket, talkKey)
                        SukoonNotificationHelper.showGeneralAlertNotification(
                            context = context,
                            notifId = talkKey,
                            title = "🎉 $milestone Talking Minutes Completed!",
                            body = "Shukriya! Aapne $milestone talking minutes poore kar liye hain — Listener reward update ho gaya hai!"
                        )
                    }
                }
            })

        // 5d. Owner Approves UPI Payment Request
        if (currentUserId == authUid || isOwner) {
            registerNotificationListener(firestore.collection("reward_claims")
                .whereEqualTo("uid", authUid)
                .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                    if (error != null || snap == null) return@addSnapshotListener
                    snap.documents.forEach { doc ->
                        val status = doc.getString("status").orEmpty()
                        if (status.equals("paid", ignoreCase = true) || status.equals("approved", ignoreCase = true)) {
                            val amount = doc.getLong("amount") ?: 51L
                            val paidKey = "upi_paid_${doc.id}"
                            if (handledSysAlerts.add(paidKey)) {
                                prefs.markNotificationAlerted(sysAlertBucket, paidKey)
                                SukoonNotificationHelper.showGeneralAlertNotification(
                                    context = context,
                                    notifId = paidKey,
                                    title = "✅ UPI Payment Approved!",
                                    body = "Aapki ₹$amount UPI payment request swikar kar li gayi hai! 💰"
                                )
                            }
                        }
                    }
                })
        }

        // 6. Real-time listener for incoming WebRTC Audio / Video Calls
        registerNotificationListener(firestore.collection("calls")
            .whereEqualTo("receiverId", currentUserId)
            .whereEqualTo("status", "ringing")
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Incoming call listener error: ${error.message}")
                    val errText = error.localizedMessage ?: error.message
                    if (!errText.isNullOrBlank()) {
                        _callErrorMessage.value = errText
                        _statusBannerMessage.value = errText
                    }
                    return@addSnapshotListener
                }
                viewModelScope.launch(observerWorker) {
                    val prevIncoming = _incomingCallSession.value
                    val activeId = _activeCallSession.value?.id
                    val cutoffMs = System.currentTimeMillis() - 90_000L
                    val calls = snap?.documents.orEmpty().mapNotNull { doc ->
                        runCatching {
                            doc.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?.copy(id = doc.id)
                        }.getOrNull()
                    }.filter { session ->
                        val tsMs = session.createdAtMs.takeIf { it > 0L }
                            ?: session.createdAt?.toDate()?.time
                            ?: System.currentTimeMillis()
                        session.id.isNotBlank() &&
                            session.id != activeId &&
                            session.callerId != currentUserId &&
                            tsMs >= cutoffMs
                    }.sortedByDescending {
                        it.createdAtMs.takeIf { ms -> ms > 0L } ?: it.createdAt?.toDate()?.time ?: 0L
                    }
                    val nextIncoming = calls.firstOrNull()
                    withContext(Dispatchers.Main) {
                        if (prevIncoming != null && nextIncoming?.id != prevIncoming.id) {
                            SukoonNotificationHelper.dismissIncomingCallNotification(context, prevIncoming.id)
                        }
                        if (nextIncoming != null && nextIncoming.id != prevIncoming?.id) {
                            SukoonNotificationHelper.showIncomingCallNotification(
                                context = context,
                                callId = nextIncoming.id,
                                callerName = nextIncoming.callerName,
                                callType = nextIncoming.effectiveCallType()
                            )
                        }
                        _incomingCallSession.value = nextIncoming
                    }
                }
            })
    }

    fun retryBootstrap() {
        if (_isCheckingBootstrap.value) return
        _bootstrapError.value = null
        _isCheckingBootstrap.value = true
        runBootstrapCheck()
    }

    private fun runBootstrapCheck() {
        viewModelScope.launch {
            _isCheckingBootstrap.value = true
            _bootstrapError.value = null
            repository.ensureUserBootstrapped(
                email = currentUserEmail,
                googleName = currentUserGoogleName
            ).onSuccess { isNewUser ->
                if (!isGuestMode && !isNewUser) {
                    // Returning Google user: keep existing Nickname, Custom Username, and chats intact
                    repository.migrateGuestDataToGoogleUser(isNewGoogleUser = false)
                        .onSuccess { migrated ->
                            _migratedGuestIds.value = guestStore?.getMigratedGuestIds().orEmpty()
                            if (migrated) {
                                _statusBannerMessage.value =
                                    "Aapki purani Guest chats Google account me transfer ho gayi hain! ✨"
                            }
                        }
                    _showInitialProfileSetup.value = false
                    runCatching { repository.ensureFoundingVipBackfillIfEligible() }
                } else if (isNewUser) {
                    // Brand-new Google user (or first-time guest): open ProfileSetupScreen first
                    _showInitialProfileSetup.value = true
                }
            }.onFailure { err ->
                _bootstrapError.value = err.localizedMessage ?: "Failed to initialize profile."
            }
            _isCheckingBootstrap.value = false
        }
    }

    fun draftProfileForInitialSetup(): UserPublicProfile? {
        if (!isGuestMode && guestStore?.hasCustomProfile() == true) {
            return guestStore.loadGuestPublicProfile().copy(
                id = currentUserId,
                userId = currentUserId
            )
        }
        return null
    }
    fun markNotificationAsRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun markAllNotificationsAsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
        }
    }
    fun connectionStateFor(targetUserId: String): Pair<ConnectionStatus, ChatRequest?> {
        val requests = (chatRequests.value as? UiState.Success)?.data.orEmpty()
        val pairId = repository.pairIdFor(currentUserId, targetUserId)
        val req = requests.firstOrNull { it.id == pairId }
        if (req != null) {
            return when {
                req.status == "ACCEPTED" -> ConnectionStatus.ACCEPTED to req
                req.requesterId == currentUserId -> ConnectionStatus.PENDING_SENT to req
                else -> ConnectionStatus.PENDING_RECEIVED to req
            }
        }
        if (pairId in _unfollowedPairIds.value) {
            return ConnectionStatus.NONE to null
        }
        val existingChat = (privateChats.value as? UiState.Success)?.data.orEmpty().any { it.id == pairId }
        return if (existingChat) ConnectionStatus.ACCEPTED to null else ConnectionStatus.NONE to null
    }

    fun isFollowingFriend(targetUserId: String): Boolean {
        val pairId = repository.pairIdFor(currentUserId, targetUserId)
        val requests = (chatRequests.value as? UiState.Success)?.data.orEmpty()
        val req = requests.firstOrNull { it.id == pairId }
        if (req != null) {
            return req.status == "ACCEPTED"
        }
        if (pairId in _unfollowedPairIds.value) return false
        return (privateChats.value as? UiState.Success)?.data.orEmpty().any { it.id == pairId }
    }

    private fun effectiveProfile(): UserPublicProfile {
        return (myPublicProfile.value as? UiState.Success)?.data ?: UserPublicProfile(
            id = currentUserId,
            userId = currentUserId,
            nickname = currentUserGoogleName.ifBlank { "Dost" },
            uniqueId = "#SUK0000",
            avatarIndex = 0L,
            online = true
        )
    }

    fun setActiveRoom(roomId: String?) {
        _activeRoomId.value = roomId
        if (!roomId.isNullOrBlank()) {
            triggerRoomAutoClean(roomId)
        }
    }

    private fun triggerRoomAutoClean(roomId: String) {
        if (roomId.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val cutoffMs = System.currentTimeMillis() - GUPSHUP_MESSAGE_LIFETIME_MS
            val existingOpt = _optimisticRoomMessages.value[roomId].orEmpty()
            val prunedOpt = existingOpt
                .filter { it.effectiveCreatedAtMs() >= cutoffMs }
                .takeLast(GUPSHUP_MESSAGE_MAX_COUNT)
            if (prunedOpt.size != existingOpt.size) {
                val copy = _optimisticRoomMessages.value.toMutableMap()
                copy[roomId] = prunedOpt
                _optimisticRoomMessages.value = copy
            }
            repository.autoCleanRoomMessages(roomId)
        }
    }

    fun setActivePrivateChat(chatId: String?) {
        _activePrivateChatId.value = chatId
    }

    fun setSelectedHostUser(userId: String?) {
        _selectedHostUserId.value = userId
    }

    fun dismissInitialProfileSetup() {
        if (isGuestMode) {
            guestStore?.setProfileCompleted(true)
            _showInitialProfileSetup.value = false
            return
        }
        val existingProfile = (myPublicProfile.value as? UiState.Success)?.data
        if (existingProfile != null) {
            _showInitialProfileSetup.value = false
            return
        }
        if (_isSavingProfile.value) return
        viewModelScope.launch {
            _isSavingProfile.value = true
            _profileSaveError.value = null
            repository.createDefaultGoogleProfileIfMissing(
                email = currentUserEmail,
                googleName = currentUserGoogleName
            ).onSuccess {
                repository.migrateGuestDataToGoogleUser(isNewGoogleUser = false)
                    .onSuccess { migrated ->
                        _migratedGuestIds.value = guestStore?.getMigratedGuestIds().orEmpty()
                        if (migrated) {
                            _statusBannerMessage.value =
                                "Aapki purani Guest chats Google account me transfer ho gayi hain! ✨"
                        }
                    }
                _isSavingProfile.value = false
                _showInitialProfileSetup.value = false
            }.onFailure { err ->
                _isSavingProfile.value = false
                val msg = err.localizedMessage ?: "Profile setup complete nahi ho saka."
                _profileSaveError.value = msg
                _statusBannerMessage.value = msg
            }
        }
    }

    fun clearBannerMessage() {
        _statusBannerMessage.value = null
    }

    fun showStatusBanner(message: String) {
        _statusBannerMessage.value = message
    }

    fun clearAiError() {
        _aiErrorMessage.value = null
    }

    fun clearChatLocally(key: String) {
        val updated = _clearedTimestamps.value.toMutableMap()
        updated[key] = System.currentTimeMillis()
        _clearedTimestamps.value = updated
        _statusBannerMessage.value = "Chat cleared from your view."
    }

    fun clearProfileSaveError() {
        _profileSaveError.value = null
    }

    fun saveProfile(
        nickname: String,
        customUsername: String,
        avatarIndex: Long,
        avatarBase64: String?,
        removeCustomPhoto: Boolean,
        onComplete: () -> Unit
    ) {
        if (profileStateValueLoading() || _isSavingProfile.value) return
        val currentProfile = (myPublicProfile.value as? UiState.Success)?.data
        val existingUniqueId = currentProfile?.uniqueId.orEmpty()
        viewModelScope.launch {
            _isSavingProfile.value = true
            _profileSaveError.value = null
            repository.updateProfile(
                uniqueId = existingUniqueId,
                nickname = nickname,
                avatarIndex = avatarIndex,
                avatarBase64 = avatarBase64,
                removeCustomPhoto = removeCustomPhoto,
                requestedUniqueId = customUsername
            ).onSuccess {
                if (!isGuestMode && currentProfile == null) {
                    repository.migrateGuestDataToGoogleUser(isNewGoogleUser = false)
                        .onSuccess { migrated ->
                            _migratedGuestIds.value = guestStore?.getMigratedGuestIds().orEmpty()
                            if (migrated) {
                                _statusBannerMessage.value =
                                    "Profile save ho gaya aur purani Guest chats transfer ho gayi hain! ✨"
                            }
                        }
                }
                _isSavingProfile.value = false
                _showInitialProfileSetup.value = false
                if (_statusBannerMessage.value.isNullOrBlank()) {
                    _statusBannerMessage.value = "Profile updated!"
                }
                onComplete()
            }.onFailure { err ->
                _isSavingProfile.value = false
                val msg = err.localizedMessage ?: "Profile update failed."
                _profileSaveError.value = msg
                _statusBannerMessage.value = msg
            }
        }
    }

    private fun profileStateValueLoading(): Boolean = myPublicProfile.value is UiState.Loading

    fun resetProfileToDefault(onComplete: () -> Unit) {
        val currentProfile = (myPublicProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.resetProfileToDefault(currentProfile.uniqueId)
                .onSuccess {
                    _showInitialProfileSetup.value = false
                    _statusBannerMessage.value = "Reset to guest Dost profile."
                    onComplete()
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Reset failed."
                }
        }
    }

    fun sendRoomMessage(
        roomId: String,
        text: String,
        replyToText: String = "",
        replyToSenderName: String = "",
        isAnonymous: Boolean = false,
        onSent: () -> Unit = {}
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000) {
            _statusBannerMessage.value = "Message 1 se 1000 characters ke beech hona chahiye."
            return
        }
        if (ProfanityFilter.containsProfanity(trimmed)) {
            _statusBannerMessage.value = "Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."
            return
        }
        val cleanReplyText = replyToText.trim().take(300)
        val cleanReplySender = replyToSenderName.trim().take(60)
        val profile = effectiveProfile()
        val messageId = UUID.randomUUID().toString()
        val optimisticMsg = RoomMessage(
            id = messageId,
            senderId = currentUserId,
            senderName = if (isAnonymous) com.example.data.ANONYMOUS_ROOM_DISPLAY_NAME else profile.nickname.ifBlank { "Dost" },
            senderUniqueId = if (isAnonymous) com.example.data.ANONYMOUS_ROOM_UNIQUE_ID else profile.uniqueId,
            senderAvatarIndex = if (isAnonymous) 0L else profile.avatarIndex,
            senderAvatarBase64 = if (isAnonymous) null else profile.avatarBase64,
            text = trimmed,
            roomId = roomId,
            replyToText = cleanReplyText,
            replyToSenderName = cleanReplySender,
            createdAt = Timestamp.now()
        )
        val currentMap = _optimisticRoomMessages.value.toMutableMap()
        currentMap[roomId] = currentMap[roomId].orEmpty() + optimisticMsg
        _optimisticRoomMessages.value = currentMap
        onSent()

        viewModelScope.launch {
            repository.sendRoomMessage(
                roomId = roomId,
                profile = profile,
                rawText = trimmed,
                messageId = messageId,
                replyToText = cleanReplyText,
                replyToSenderName = cleanReplySender,
                isAnonymous = isAnonymous
            )
                .onSuccess {
                    triggerRoomAutoClean(roomId)
                }
                .onFailure { err ->
                    val updatedMap = _optimisticRoomMessages.value.toMutableMap()
                    updatedMap[roomId] = updatedMap[roomId].orEmpty().filter { it.id != messageId }
                    _optimisticRoomMessages.value = updatedMap
                    _statusBannerMessage.value = err.localizedMessage ?: "Message failed."
                }
        }
    }

    fun sendRoomVoiceMessage(
        roomId: String,
        audioBase64: String,
        durationSec: Long,
        voiceEffectTag: String? = null,
        isAnonymous: Boolean = false,
        onSent: () -> Unit = {}
    ) {
        val safeDuration = durationSec.coerceIn(1L, VOICE_MAX_SECONDS.toLong())
        if (audioBase64.isBlank() || audioBase64.length > VOICE_MAX_BASE64_LEN) {
            _statusBannerMessage.value = "Voice note $VOICE_MAX_SECONDS seconds ke andar honi chahiye."
            return
        }
        val profile = effectiveProfile()
        val messageId = UUID.randomUUID().toString()
        val baseLabel = "🎤 Voice message (${formatAudioDuration(safeDuration)})"
        val label = if (!voiceEffectTag.isNullOrBlank()) "$baseLabel [FX:$voiceEffectTag]" else baseLabel
        val optimisticMsg = RoomMessage(
            id = messageId,
            senderId = currentUserId,
            senderName = if (isAnonymous) com.example.data.ANONYMOUS_ROOM_DISPLAY_NAME else profile.nickname.ifBlank { "Dost" },
            senderUniqueId = if (isAnonymous) com.example.data.ANONYMOUS_ROOM_UNIQUE_ID else profile.uniqueId,
            senderAvatarIndex = if (isAnonymous) 0L else profile.avatarIndex,
            senderAvatarBase64 = if (isAnonymous) null else profile.avatarBase64,
            text = label,
            audioBase64 = audioBase64,
            durationSec = safeDuration,
            roomId = roomId,
            createdAt = Timestamp.now()
        )
        val currentMap = _optimisticRoomMessages.value.toMutableMap()
        currentMap[roomId] = currentMap[roomId].orEmpty() + optimisticMsg
        _optimisticRoomMessages.value = currentMap
        onSent()

        viewModelScope.launch {
            repository.sendRoomMessage(
                roomId = roomId,
                profile = profile,
                rawText = label,
                messageId = messageId,
                audioBase64 = audioBase64,
                durationSec = safeDuration,
                isAnonymous = isAnonymous
            ).onSuccess {
                triggerRoomAutoClean(roomId)
            }.onFailure { err ->
                val updatedMap = _optimisticRoomMessages.value.toMutableMap()
                updatedMap[roomId] = updatedMap[roomId].orEmpty().filter { it.id != messageId }
                _optimisticRoomMessages.value = updatedMap
                _statusBannerMessage.value = err.localizedMessage ?: "Voice message failed."
            }
        }
    }

    fun clearSearchResults() {
        searchJob?.cancel()
        _isSearchingUsers.value = false
        _searchUsersError.value = null
        _searchResults.value = emptyList()
    }

    fun searchUsers(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            clearSearchResults()
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _isSearchingUsers.value = true
            _searchUsersError.value = null
            repository.searchUsers(trimmed)
                .onSuccess { list ->
                    _searchResults.value = list
                    _isSearchingUsers.value = false
                }
                .onFailure { err ->
                    _searchResults.value = emptyList()
                    _isSearchingUsers.value = false
                    _searchUsersError.value = err.localizedMessage ?: "Search failed."
                }
        }
    }

    fun searchByUniqueId(
        query: String,
        onResult: (UserPublicProfile?) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.searchUserByUniqueId(query)
                .onSuccess { onResult(it) }
                .onFailure { err -> onError(err.localizedMessage ?: "Search failed.") }
        }
    }

    fun sendFollowRequest(targetProfile: UserPublicProfile, onDone: (String) -> Unit = {}) {
        val myProfile = effectiveProfile()
        val pairId = repository.pairIdFor(currentUserId, targetProfile.userId)
        viewModelScope.launch {
            repository.sendChatRequest(myProfile, targetProfile)
                .onSuccess { status ->
                    _unfollowedPairIds.value = _unfollowedPairIds.value - pairId
                    themePrefs?.clearPairUnfollowed(currentUserId, pairId)
                    _statusBannerMessage.value = if (status == "ACCEPTED") {
                        "${targetProfile.nickname} ab aapke friend ban gaye hain! 🤝"
                    } else {
                        "${targetProfile.nickname} ko Follow / Chat Request bhej di gayi hai! ✨"
                    }
                    onDone(status)
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Request nahi bheji ja saki."
                }
        }
    }

    fun acceptFollowRequest(request: ChatRequest, onChatReady: (String) -> Unit = {}) {
        val pairId = request.id.ifBlank { repository.pairIdFor(request.requesterId, request.receiverId) }
        val wasAlreadyFollowing = request.requesterId in acceptedFollowerIds.value ||
            request.requesterId in pendingFollowUserIds.value
        val acceptedCopy = request.copy(id = pairId, status = "ACCEPTED")
        // Apply instantly in local state so follower count increments and pending entry clears on frame 0
        _optimisticAcceptedRequests.value = _optimisticAcceptedRequests.value + (pairId to acceptedCopy)
        _optimisticRemovedRequestIds.value = _optimisticRemovedRequestIds.value - pairId
        _unfollowedPairIds.value = _unfollowedPairIds.value - pairId
        _deletedPrivateChatIds.value = _deletedPrivateChatIds.value - pairId
        if (!wasAlreadyFollowing && request.requesterId.isNotBlank() && request.requesterId != currentUserId) {
            _pendingFollowBackUserIds.value = _pendingFollowBackUserIds.value + request.requesterId
        }
        viewModelScope.launch {
            repository.acceptChatRequest(request)
                .onSuccess { chatId ->
                    _unfollowedPairIds.value = _unfollowedPairIds.value - pairId
                    _deletedPrivateChatIds.value = _deletedPrivateChatIds.value - chatId
                    themePrefs?.clearPairUnfollowed(currentUserId, pairId)
                    val safeHandle = formatFriendUsernameHandle(request.requesterUniqueId).ifBlank { "@user" }
                    _statusBannerMessage.value = "$safeHandle ab aapke followers mein aa gaye hain."
                    onChatReady(chatId)
                }
                .onFailure { err ->
                    _optimisticAcceptedRequests.value = _optimisticAcceptedRequests.value - pairId
                    if (!wasAlreadyFollowing && request.requesterId.isNotBlank()) {
                        _pendingFollowBackUserIds.value = _pendingFollowBackUserIds.value - request.requesterId
                    }
                    _statusBannerMessage.value = err.localizedMessage ?: "Request accept nahi ho saki."
                }
        }
    }

    fun followBackUser(
        targetUserId: String,
        uniqueId: String = "",
        avatarIndex: Long = 0L
    ) {
        if (targetUserId.isBlank() || targetUserId == currentUserId) return
        val handle = formatFriendUsernameHandle(uniqueId).ifBlank { "@user" }
        _pendingFollowBackUserIds.value = _pendingFollowBackUserIds.value - targetUserId
        val pairId = repository.pairIdFor(currentUserId, targetUserId)
        _unfollowedPairIds.value = _unfollowedPairIds.value - pairId
        themePrefs?.clearPairUnfollowed(currentUserId, pairId)
        val targetProfile = UserPublicProfile(
            id = targetUserId,
            userId = targetUserId,
            username = handle.removePrefix("@"),
            uniqueId = handle,
            avatarIndex = avatarIndex
        )
        viewModelScope.launch {
            repository.sendChatRequest(effectiveProfile(), targetProfile)
                .onSuccess {
                    _statusBannerMessage.value = "Aapne $handle ko follow back kiya."
                }
                .onFailure { err ->
                    _pendingFollowBackUserIds.value = _pendingFollowBackUserIds.value + targetUserId
                    _statusBannerMessage.value = err.localizedMessage ?: "Follow back nahi ho saka."
                }
        }
    }

    fun declineOrCancelRequest(pairId: String) {
        _optimisticRemovedRequestIds.value = _optimisticRemovedRequestIds.value + pairId
        viewModelScope.launch {
            repository.declineOrCancelChatRequest(pairId)
                .onSuccess { _statusBannerMessage.value = "Request hata di gayi." }
                .onFailure { err ->
                    _optimisticRemovedRequestIds.value = _optimisticRemovedRequestIds.value - pairId
                    _statusBannerMessage.value = err.localizedMessage ?: "Action failed."
                }
        }
    }

    fun unfollowOnly(pairId: String, targetUserId: String, onDone: () -> Unit = {}) {
        _unfollowedPairIds.value = _unfollowedPairIds.value + pairId
        themePrefs?.markPairUnfollowed(currentUserId, pairId)
        viewModelScope.launch {
            repository.unfollowOnly(pairId, targetUserId, effectiveProfile())
                .onSuccess {
                    _statusBannerMessage.value = "Unfollow ho gaya. Ab menu se Remove kar sakte hain."
                    onDone()
                }
                .onFailure { err ->
                    _unfollowedPairIds.value = _unfollowedPairIds.value - pairId
                    themePrefs?.clearPairUnfollowed(currentUserId, pairId)
                    _statusBannerMessage.value = err.localizedMessage ?: "Unfollow failed."
                }
        }
    }

    fun removeUnfollowedChat(pairId: String, onDone: () -> Unit = {}) {
        _deletedPrivateChatIds.value = _deletedPrivateChatIds.value + pairId
        val copy = _optimisticPrivateMessages.value.toMutableMap()
        copy.remove(pairId)
        _optimisticPrivateMessages.value = copy
        viewModelScope.launch {
            repository.unfollowOrRemoveFriend(pairId)
                .onSuccess {
                    _unfollowedPairIds.value = _unfollowedPairIds.value - pairId
                    themePrefs?.clearPairUnfollowed(currentUserId, pairId)
                    _statusBannerMessage.value = "User ko chat list se remove kar diya gaya."
                    onDone()
                }
                .onFailure { err ->
                    _deletedPrivateChatIds.value = _deletedPrivateChatIds.value - pairId
                    _statusBannerMessage.value = err.localizedMessage ?: "Remove failed."
                }
        }
    }

    fun unfollowFriend(pairId: String, onDone: () -> Unit = {}) {
        _deletedPrivateChatIds.value = _deletedPrivateChatIds.value + pairId
        viewModelScope.launch {
            repository.unfollowOrRemoveFriend(pairId)
                .onSuccess {
                    _unfollowedPairIds.value = _unfollowedPairIds.value - pairId
                    themePrefs?.clearPairUnfollowed(currentUserId, pairId)
                    _statusBannerMessage.value = "Unfollow ho gaya."
                    onDone()
                }
                .onFailure { err ->
                    _deletedPrivateChatIds.value = _deletedPrivateChatIds.value - pairId
                    _statusBannerMessage.value = err.localizedMessage ?: "Unfollow failed."
                }
        }
    }

    fun deletePrivateConversation(chatId: String, onDone: () -> Unit = {}) {
        _deletedPrivateChatIds.value = _deletedPrivateChatIds.value + chatId
        val optCopy = _optimisticPrivateMessages.value.toMutableMap()
        optCopy.remove(chatId)
        _optimisticPrivateMessages.value = optCopy
        viewModelScope.launch {
            repository.deletePrivateConversation(chatId)
                .onSuccess {
                    _statusBannerMessage.value = "Poori conversation delete ho gayi."
                    onDone()
                }
                .onFailure { err ->
                    _deletedPrivateChatIds.value = _deletedPrivateChatIds.value - chatId
                    _statusBannerMessage.value = err.localizedMessage ?: "Conversation delete nahi ho saki."
                }
        }
    }

    fun deleteDilSeConversation(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteHostConversation(currentUserId)
                .onSuccess {
                    _optimisticHostMessages.value = emptyList()
                    _statusBannerMessage.value = "Dil Se Sukoon conversation delete ho gayi."
                    onDone()
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Conversation delete nahi ho saki."
                }
        }
    }

    fun startPrivateChatWith(
        friendProfile: UserPublicProfile,
        onChatReady: (String) -> Unit
    ) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Message bhejne ke liye Google account se sign in karein."
            return
        }
        val (status, _) = connectionStateFor(friendProfile.userId)
        val pairId = repository.pairIdFor(currentUserId, friendProfile.userId)
        val myProfile = effectiveProfile()
        val initialConsent = if (status == ConnectionStatus.ACCEPTED) "interested" else "pending"
        viewModelScope.launch {
            repository.createOrGetPrivateChat(
                myProfile = myProfile,
                friendProfile = friendProfile,
                initialConsentStatus = initialConsent,
                initiatorUid = currentUserId
            )
                .onSuccess { chatId ->
                    _deletedPrivateChatIds.value = _deletedPrivateChatIds.value - chatId
                    _unfollowedPairIds.value = _unfollowedPairIds.value - pairId
                    themePrefs?.clearPairUnfollowed(currentUserId, pairId)
                    onChatReady(chatId)
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Could not open chat."
                }
        }
    }

    fun respondToChatConsent(chatId: String, consentStatus: String) {
        if (chatId.isBlank() || isGuestMode) return
        viewModelScope.launch {
            repository.updateChatConsentStatus(chatId, consentStatus)
                .onSuccess {
                    _statusBannerMessage.value = if (consentStatus == "interested") {
                        "Chat active ho gayi!"
                    } else {
                        "Is chat mein aage message band hain"
                    }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Update fail ho gaya."
                }
        }
    }

    fun observeFriendProfile(friendId: String): Flow<UserPublicProfile?> =
        repository.observeUserPublicProfile(friendId)

    fun fetchUserProfile(userId: String, onLoaded: (UserPublicProfile?) -> Unit) {
        viewModelScope.launch {
            repository.fetchUserPublicProfile(userId)
                .onSuccess { profile ->
                    if (profile != null) {
                        appContext?.let { ctx ->
                            com.example.data.FriendProfileCache.putFromProfile(ctx, userId, profile)
                        }
                    }
                    onLoaded(profile)
                }
                .onFailure { onLoaded(null) }
        }
    }

    fun sendPrivateMessage(
        chatId: String,
        participantIds: List<String>,
        text: String,
        replyToText: String = "",
        replyToSenderName: String = "",
        onSent: () -> Unit = {}
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000) {
            _statusBannerMessage.value = "Message 1 se 1000 characters ke beech hona chahiye."
            return
        }
        if (ProfanityFilter.containsProfanity(trimmed)) {
            _statusBannerMessage.value = "Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."
            return
        }
        val activeChat = (privateChats.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
        if (activeChat?.consentStatus == "not_interested" &&
            activeChat.initiatorUid.isNotBlank() &&
            activeChat.initiatorUid == currentUserId
        ) {
            _statusBannerMessage.value = "Is chat mein aage message band hain"
            return
        }
        val cleanReplyText = replyToText.trim().take(300)
        val cleanReplySender = replyToSenderName.trim().take(60)
        val myProfile = effectiveProfile()
        val messageId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        val optimisticMsg = PrivateMessage(
            id = messageId,
            chatId = chatId,
            participantIds = participantIds,
            senderId = currentUserId,
            senderName = myProfile.nickname.ifBlank { "Dost" },
            text = trimmed,
            timestamp = nowMs,
            isSeen = false,
            seenAt = 0L,
            reaction = "",
            messageType = "text",
            replyToText = cleanReplyText,
            replyToSenderName = cleanReplySender,
            createdAt = Timestamp.now()
        )
        val mapCopy = _optimisticPrivateMessages.value.toMutableMap()
        mapCopy[chatId] = mapCopy[chatId].orEmpty() + optimisticMsg
        _optimisticPrivateMessages.value = mapCopy
        onSent()

        viewModelScope.launch {
            repository.sendPrivateMessage(
                chatId = chatId,
                participantIds = participantIds,
                myProfile = myProfile,
                rawText = trimmed,
                messageId = messageId,
                replyToText = cleanReplyText,
                replyToSenderName = cleanReplySender
            )
                .onFailure { err ->
                    val updated = _optimisticPrivateMessages.value.toMutableMap()
                    updated[chatId] = updated[chatId].orEmpty().filter { it.id != messageId }
                    _optimisticPrivateMessages.value = updated
                    _statusBannerMessage.value = err.localizedMessage ?: "Failed to send message."
                }
        }
    }

    fun sendPrivateVoiceMessage(
        chatId: String,
        participantIds: List<String>,
        audioBase64: String,
        durationSec: Long,
        onSent: () -> Unit = {}
    ) {
        val safeDuration = durationSec.coerceIn(1L, VOICE_MAX_SECONDS.toLong())
        if (audioBase64.isBlank() || audioBase64.length > VOICE_MAX_BASE64_LEN) {
            _statusBannerMessage.value = "Voice note $VOICE_MAX_SECONDS seconds ke andar honi chahiye."
            return
        }
        val myProfile = effectiveProfile()
        val messageId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        val label = "🎤 Voice message (${formatAudioDuration(safeDuration)})"
        val optimisticMsg = PrivateMessage(
            id = messageId,
            chatId = chatId,
            participantIds = participantIds,
            senderId = currentUserId,
            senderName = myProfile.nickname.ifBlank { "Dost" },
            text = label,
            audioBase64 = audioBase64,
            durationSec = safeDuration,
            timestamp = nowMs,
            isSeen = false,
            seenAt = 0L,
            reaction = "",
            messageType = "voice",
            createdAt = Timestamp.now()
        )
        val mapCopy = _optimisticPrivateMessages.value.toMutableMap()
        mapCopy[chatId] = mapCopy[chatId].orEmpty() + optimisticMsg
        _optimisticPrivateMessages.value = mapCopy
        onSent()

        viewModelScope.launch {
            repository.sendPrivateMessage(
                chatId = chatId,
                participantIds = participantIds,
                myProfile = myProfile,
                rawText = label,
                messageId = messageId,
                audioBase64 = audioBase64,
                durationSec = safeDuration,
                messageType = "voice"
            ).onFailure { err ->
                val updated = _optimisticPrivateMessages.value.toMutableMap()
                updated[chatId] = updated[chatId].orEmpty().filter { it.id != messageId }
                _optimisticPrivateMessages.value = updated
                _statusBannerMessage.value = err.localizedMessage ?: "Failed to send voice message."
            }
        }
    }

    fun markPrivateMessagesSeen(chatId: String, unseenMessages: List<PrivateMessage>) {
        if (isGuestMode || chatId.isBlank()) return
        val idsToMark = unseenMessages
            .filter { it.senderId != currentUserId && !it.isSeen && it.id.isNotBlank() && it.id !in markedSeenMessageIds }
            .map { it.id }
        if (idsToMark.isEmpty()) return
        markedSeenMessageIds.addAll(idsToMark)
        viewModelScope.launch {
            repository.markPrivateMessagesSeen(chatId, idsToMark)
                .onFailure {
                    markedSeenMessageIds.removeAll(idsToMark.toSet())
                }
        }
    }

    fun savePreferredAppLanguage(languageCode: String) {
        viewModelScope.launch {
            repository.updatePreferredAppLanguage(languageCode)
        }
    }

    fun updateMyLiveMood(
        mood: String,
        chatId: String? = null,
        emoji: String = "",
        moodText: String = ""
    ) {
        viewModelScope.launch {
            repository.updateUserLiveMood(
                mood = mood,
                chatId = chatId,
                moodEmoji = emoji,
                moodText = moodText
            )
                .onSuccess {
                    val display = mood.trim().ifBlank { "$emoji $moodText".trim() }
                    _statusBannerMessage.value = "Live Mood updated: $display"
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Mood update nahi ho paaya."
                }
        }
    }

    fun sendHeartbeatTouch(chatId: String, participantIds: List<String>) {
        sendChatGesture(
            chatId = chatId,
            participantIds = participantIds,
            gesture = com.example.data.CHAT_GESTURE_OPTIONS.first()
        )
    }

    fun sendCustomEmojiTouch(
        chatId: String,
        participantIds: List<String>,
        emoji: String,
        label: String = "Favorite Touch"
    ) {
        val cleanEmoji = emoji.trim().take(16).ifBlank { "❤️" }
        val cleanLabel = label.trim().take(40).ifBlank { "Favorite Touch" }
        sendChatGesture(
            chatId = chatId,
            participantIds = participantIds,
            gesture = ChatGestureOption(
                id = "custom_emoji",
                emoji = cleanEmoji,
                label = cleanLabel,
                messageText = "$cleanEmoji Sent a Special Touch"
            )
        )
    }

    fun sendChatGesture(
        chatId: String,
        participantIds: List<String>,
        gesture: ChatGestureOption
    ) {
        val myProfile = effectiveProfile()
        val messageId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        val msgType = if (gesture.id == "heartbeat") "heartbeat" else "gesture"
        val optimisticMsg = PrivateMessage(
            id = messageId,
            chatId = chatId,
            participantIds = participantIds,
            senderId = currentUserId,
            senderName = myProfile.publicDisplayName(),
            text = gesture.messageText,
            timestamp = nowMs,
            isSeen = false,
            seenAt = 0L,
            reaction = "",
            messageType = msgType,
            createdAt = Timestamp.now()
        )
        val mapCopy = _optimisticPrivateMessages.value.toMutableMap()
        mapCopy[chatId] = mapCopy[chatId].orEmpty() + optimisticMsg
        _optimisticPrivateMessages.value = mapCopy

        viewModelScope.launch {
            repository.sendChatGesture(chatId, participantIds, myProfile, gesture, messageId)
                .onFailure { err ->
                    val updated = _optimisticPrivateMessages.value.toMutableMap()
                    updated[chatId] = updated[chatId].orEmpty().filter { it.id != messageId }
                    _optimisticPrivateMessages.value = updated
                    _statusBannerMessage.value = err.localizedMessage ?: "Gesture bhejne mein error aaya."
                }
        }
    }

    fun togglePrivateMessageReaction(chatId: String, message: PrivateMessage, targetEmoji: String) {
        val nextReaction = if (message.reaction == targetEmoji) "" else targetEmoji
        viewModelScope.launch {
            repository.togglePrivateMessageReaction(chatId, message.id, nextReaction)
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Reaction update nahi ho paaya."
                }
        }
    }

    fun remainingFreeMessagesToday(): Int {
        val priv = (myPrivateInfo.value as? UiState.Success)?.data ?: return FREE_DAILY_AI_LIMIT
        if (priv.extraMessagesUnlocked) return Int.MAX_VALUE
        val today = repository.todayDateString()
        val used = if (priv.dailyAiDate == today) priv.dailyAiCount.toInt() else 0
        return (FREE_DAILY_AI_LIMIT - used).coerceAtLeast(0)
    }

    fun isSukoonModeUnlocked(): Boolean {
        val priv = (myPrivateInfo.value as? UiState.Success)?.data ?: return false
        return priv.sukoonUnlocked
    }

    fun unlockSukoonReward() {
        viewModelScope.launch {
            repository.updateAiQuotaAndRewards(sukoonUnlocked = true, extraMessagesUnlocked = true)
                .onSuccess {
                    _statusBannerMessage.value = "🎉 Sukoon Mode & Unlimited Messages Unlocked!"
                }
        }
    }

    fun sendDilSeMessage(
        style: String,
        text: String,
        onNeedRewardAd: () -> Unit,
        onSent: () -> Unit = {}
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 2000) {
            _statusBannerMessage.value = "Message 1 se 2000 characters ke beech hona chahiye."
            return
        }
        if (ProfanityFilter.containsProfanity(trimmed)) {
            _statusBannerMessage.value = "Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."
            return
        }
        if (remainingFreeMessagesToday() <= 0) {
            onNeedRewardAd()
            return
        }

        val myProfile = effectiveProfile()
        val priv = (myPrivateInfo.value as? UiState.Success)?.data
        val messageId = UUID.randomUUID().toString()
        val optimisticUserMsg = HostChatMessage(
            id = messageId,
            userId = currentUserId,
            senderId = currentUserId,
            senderName = myProfile.nickname.ifBlank { "Dost" },
            senderRole = "USER",
            style = style,
            text = trimmed,
            createdAt = Timestamp.now()
        )
        _optimisticHostMessages.value = _optimisticHostMessages.value + optimisticUserMsg
        onSent()

        viewModelScope.launch {
            val sendRes = repository.sendUserHostMessage(myProfile, style, trimmed, messageId)
            if (sendRes.isFailure) {
                Log.w(TAG, "Host message Firestore save warning", sendRes.exceptionOrNull())
            }

            val mode = sendRes.getOrDefault("AI")
            val historySnapshot = ((myHostMessages.value as? UiState.Success)?.data ?: emptyList())
                .map { it.senderRole to it.text }

            if (mode == "AI") {
                generateAndSaveAiReply(style, trimmed, historySnapshot, priv, audioBase64 = null)
            }
        }
    }

    fun sendDilSeVoiceMessage(
        style: String,
        audioBase64: String,
        durationSec: Long,
        onNeedRewardAd: () -> Unit,
        onSent: () -> Unit = {}
    ) {
        val safeDuration = durationSec.coerceIn(1L, VOICE_MAX_SECONDS.toLong())
        if (audioBase64.isBlank() || audioBase64.length > VOICE_MAX_BASE64_LEN) {
            _statusBannerMessage.value = "Voice note $VOICE_MAX_SECONDS seconds ke andar honi chahiye."
            return
        }
        if (remainingFreeMessagesToday() <= 0) {
            onNeedRewardAd()
            return
        }

        val myProfile = effectiveProfile()
        val priv = (myPrivateInfo.value as? UiState.Success)?.data
        val messageId = UUID.randomUUID().toString()
        val label = "🎤 Voice message (${formatAudioDuration(safeDuration)})"
        val optimisticUserMsg = HostChatMessage(
            id = messageId,
            userId = currentUserId,
            senderId = currentUserId,
            senderName = myProfile.nickname.ifBlank { "Dost" },
            senderRole = "USER",
            style = style,
            text = label,
            audioBase64 = audioBase64,
            durationSec = safeDuration,
            createdAt = Timestamp.now()
        )
        _optimisticHostMessages.value = _optimisticHostMessages.value + optimisticUserMsg
        onSent()

        viewModelScope.launch {
            val sendRes = repository.sendUserHostMessage(
                myProfile = myProfile,
                style = style,
                rawText = label,
                messageId = messageId,
                audioBase64 = audioBase64,
                durationSec = safeDuration
            )
            if (sendRes.isFailure) {
                Log.w(TAG, "Host voice message Firestore save warning", sendRes.exceptionOrNull())
            }

            val mode = sendRes.getOrDefault("AI")
            val historySnapshot = ((myHostMessages.value as? UiState.Success)?.data ?: emptyList())
                .map { it.senderRole to it.text }

            if (mode == "AI") {
                generateAndSaveAiReply(
                    style = style,
                    userMessage = label,
                    historySnapshot = historySnapshot,
                    priv = priv,
                    audioBase64 = audioBase64
                )
            }
        }
    }

    private fun resolvePreferredLanguage(): String {
        val profileLang = effectiveProfile().preferredAppLanguage.trim()
        if (profileLang.isNotBlank()) return profileLang
        return themePrefs?.appLanguage?.value?.trim().orEmpty()
    }

    private suspend fun generateAndSaveAiReply(
        style: String,
        userMessage: String,
        historySnapshot: List<Pair<String, String>>,
        priv: UserPrivateInfo?,
        audioBase64: String? = null
    ) {
        _isAiGenerating.value = true
        _aiErrorMessage.value = null
        _streamingAiText.value = ""
        val preferredLang = resolvePreferredLanguage()
        try {
            val reply = aiHelper.streamReply(
                styleLabel = style,
                userMessage = userMessage,
                historyPairs = historySnapshot,
                audioBase64 = audioBase64,
                preferredLanguage = preferredLang,
                onChunk = { accumulated ->
                    _streamingAiText.value = accumulated
                }
            )
            if (reply.isNotBlank()) {
                val aiMessageId = UUID.randomUUID().toString()
                val optimisticAiMsg = HostChatMessage(
                    id = aiMessageId,
                    userId = currentUserId,
                    senderId = "saathi",
                    senderName = "Dil Se Sukoon",
                    senderRole = "AI",
                    style = style,
                    text = reply,
                    createdAt = Timestamp.now()
                )
                _optimisticHostMessages.value = _optimisticHostMessages.value + optimisticAiMsg
                repository.saveAiHostReply(currentUserId, style, reply, aiMessageId)
                repository.updateAiQuotaAndRewards(
                    incrementDailyCount = true,
                    currentPrivateInfo = priv
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Auto-reply failed", e)
            val fallbackReply = aiHelper.offlineFallbackReplyFor(preferredLang)
            val fallbackMsgId = UUID.randomUUID().toString()
            _optimisticHostMessages.value = _optimisticHostMessages.value + HostChatMessage(
                id = fallbackMsgId,
                userId = currentUserId,
                senderId = "saathi",
                senderName = "Dil Se Sukoon",
                senderRole = "AI",
                style = style,
                text = fallbackReply,
                createdAt = Timestamp.now()
            )
            repository.saveAiHostReply(currentUserId, style, fallbackReply, fallbackMsgId)
        } finally {
            _isAiGenerating.value = false
            _streamingAiText.value = null
        }
    }

    fun generateListenerAutoReplyAfterTimeout(
        userMessage: String,
        onReplyReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            val mode = repository.getHostChatModeOrDefault(currentUserId)
            if (mode == "HUMAN") {
                return@launch
            }
            val preferredLang = resolvePreferredLanguage()
            val historySnapshot = ((myHostMessages.value as? UiState.Success)?.data ?: emptyList())
                .takeLast(8)
                .map { it.senderRole to it.text }
            val replyText = aiHelper.generateShortAutoReply(
                preferredLanguage = preferredLang,
                userMessage = userMessage,
                styleLabel = "Dil Se Sukoon",
                historyPairs = historySnapshot
            )
            if (replyText.isNotBlank()) {
                val replyId = UUID.randomUUID().toString()
                _optimisticHostMessages.value = _optimisticHostMessages.value + HostChatMessage(
                    id = replyId,
                    userId = currentUserId,
                    senderId = "saathi",
                    senderName = "Dil Se Sukoon",
                    senderRole = "AI",
                    style = "Dil Se Sukoon",
                    text = replyText,
                    createdAt = Timestamp.now()
                )
                repository.saveAiHostReply(currentUserId, "Dil Se Sukoon", replyText, replyId)
                onReplyReady(replyText)
            }
        }
    }

    fun toggleUserHostMode(targetUserId: String, newMode: String) {
        if (!isOwner) return
        viewModelScope.launch {
            repository.setHostMode(targetUserId, newMode)
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Mode switch failed."
                }
        }
    }

    fun sendOwnerHostReply(targetUserId: String, text: String, onSent: () -> Unit = {}) {
        if (!isOwner) return
        viewModelScope.launch {
            repository.sendOwnerHostReply(targetUserId, text)
                .onSuccess { onSent() }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Failed to send reply."
                }
        }
    }

    fun markOwnerEscalationRead(notifId: String) {
        if (!isOwner) return
        viewModelScope.launch {
            repository.markOwnerEscalationRead(notifId)
        }
    }

    fun setUserBlockedByOwner(targetUserId: String, blocked: Boolean) {
        if (!isOwner) return
        viewModelScope.launch {
            repository.setUserBlockedByOwner(targetUserId, blocked)
                .onSuccess {
                    _statusBannerMessage.value = if (blocked) "User blocked by Owner." else "User unblocked."
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Block status update nahi ho saka."
                }
        }
    }

    fun setUserListenerByOwner(targetUserId: String, enabled: Boolean) {
        if (!isOwner) return
        viewModelScope.launch {
            repository.setUserListenerByOwner(targetUserId, enabled)
                .onSuccess {
                    _statusBannerMessage.value = if (enabled) {
                        "🎧 Listener Status ON kar diya gaya."
                    } else {
                        "🎧 Listener Status OFF kar diya gaya."
                    }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Listener status update nahi ho saka."
                }
        }
    }

    fun updateRewardClaimStatus(claimId: String, newStatus: String) {
        if (!isOwner) return
        viewModelScope.launch {
            repository.updateRewardClaimStatus(claimId, newStatus)
                .onSuccess {
                    _statusBannerMessage.value = "Payout status updated to ${newStatus.uppercase()} ✓"
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Status update failed."
                }
        }
    }

    fun publishGlobalNotice(message: String, onDone: () -> Unit = {}) {
        if (!isOwner) return
        viewModelScope.launch {
            repository.publishGlobalNotice(message)
                .onSuccess {
                    _statusBannerMessage.value = "📢 Live Notice sabhi users ke liye publish ho gaya!"
                    onDone()
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Notice publish failed."
                }
        }
    }

    fun clearGlobalNotice() {
        if (!isOwner) return
        viewModelScope.launch {
            repository.clearGlobalNotice()
                .onSuccess {
                    _statusBannerMessage.value = "Live Notice hata diya gaya."
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Notice clear failed."
                }
        }
    }

    fun updateLiveSettings(settings: LiveSettings, onDone: (Boolean) -> Unit = {}) {
        if (!isOwner) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            repository.updateLiveSettings(settings)
                .onSuccess {
                    _statusBannerMessage.value = "☁️ Live settings published instantly to all users!"
                    onDone(true)
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Failed to publish live settings."
                    onDone(false)
                }
        }
    }

    fun escalateListenerChatToOwner(
        listenerProfile: UserPublicProfile?,
        userMessagePreview: String,
        mood: String,
        chatId: String
    ) {
        if (isGuestMode) return
        val myProfile = effectiveProfile()
        viewModelScope.launch {
            repository.escalateListenerChatToOwner(
                myProfile = myProfile,
                listenerProfile = listenerProfile,
                userMessagePreview = userMessagePreview,
                mood = mood,
                chatId = chatId
            ).onSuccess {
                _statusBannerMessage.value = "🔔 Official Host ko live request bhej di gayi hai!"
            }
        }
    }

    fun submitHelpCenterTicket(
        categoryTag: String,
        message: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val myProfile = effectiveProfile()
        viewModelScope.launch {
            val res = repository.submitHelpCenterTicket(
                myProfile = myProfile,
                categoryTag = categoryTag,
                rawMessage = message
            )
            res.onSuccess {
                _statusBannerMessage.value =
                    "⏳ Aapka message darj ho gaya hai — Official Host 👑 24 se 48 ghante ke andar aapko jawab denge."
            }
            onResult(res)
        }
    }

    fun blockUser(targetUserId: String) {
        viewModelScope.launch {
            repository.blockUser(targetUserId)
                .onSuccess { _statusBannerMessage.value = "User blocked. Their messages are now hidden." }
                .onFailure { err -> _statusBannerMessage.value = err.localizedMessage ?: "Block failed." }
        }
    }

    fun unblockUser(targetUserId: String, userName: String = "") {
        viewModelScope.launch {
            repository.unblockUser(targetUserId)
                .onSuccess {
                    val label = userName.ifBlank { "User" }
                    _statusBannerMessage.value = "$label ko unblock kar diya gaya hai."
                }
                .onFailure { err -> _statusBannerMessage.value = err.localizedMessage ?: "Unblock failed." }
        }
    }

    fun reportUser(
        reportedUserId: String,
        reportedUserName: String,
        contextType: String,
        contextId: String,
        reason: String
    ) {
        viewModelScope.launch {
            repository.reportUser(reportedUserId, reportedUserName, contextType, contextId, reason)
                .onSuccess { _statusBannerMessage.value = "Report submitted. Thank you for keeping Mera Sukoon safe." }
                .onFailure { err -> _statusBannerMessage.value = err.localizedMessage ?: "Report failed." }
        }
    }

    fun setOnline(online: Boolean) {
        val showStatus = (myPublicProfile.value as? UiState.Success)?.data?.showOnlineStatus
            ?: (themePrefs?.isOnlineVisibilityEnabledNow() ?: true)
        viewModelScope.launch {
            repository.updatePresenceLifecycle(
                isCurrentlyOnline = online,
                showOnlineStatus = showStatus
            )
        }
    }

    fun toggleOnlineVisibility(enabled: Boolean) {
        themePrefs?.setOnlineVisibilityEnabled(enabled)
        viewModelScope.launch {
            repository.updateShowOnlineStatus(
                showOnlineStatus = enabled,
                isCurrentlyOnline = isAppInForeground
            )
                .onSuccess {
                    _statusBannerMessage.value = if (enabled) {
                        "🟢 Aap ab dusre users ko Active now dikhenge"
                    } else {
                        "⚪ Aap ab Not Active (hidden) hain"
                    }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Status update failed."
                }
        }
    }

    fun togglePrivateAccount(enabled: Boolean) {
        _localPrivateAccount.value = enabled
        _hasLocalPrivateOverride.value = true
        themePrefs?.setPrivateAccount(currentUserId, enabled)
        viewModelScope.launch {
            repository.updatePrivateAccount(enabled)
                .onSuccess {
                    _statusBannerMessage.value = if (enabled) {
                        "🔒 Private Account ON — Aapke photo/video POST sirf accepted followers ko dikhenge."
                    } else {
                        "🌐 Public Account ON — Aapke photo/video POST sabhi users ko dikhenge."
                    }
                }
                .onFailure {
                    _statusBannerMessage.value = if (enabled) {
                        "🔒 Private Account ON (local saved). Cross-device sync ke liye Firestore rules mein isPrivateAccount allow karein."
                    } else {
                        "🌐 Public Account ON (local saved)."
                    }
                }
        }
    }

    fun createLinkedAccountId(
        nickname: String,
        requestedUsername: String,
        avatarIndex: Long,
        onResult: (Result<UserPublicProfile>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.createLinkedProfileForCurrentAccount(
                nickname = nickname,
                requestedUsername = requestedUsername,
                avatarIndex = avatarIndex
            )
            res.onSuccess {
                _statusBannerMessage.value = "Nayi ID ${it.uniqueId} ban gayi! ✨"
            }.onFailure { err ->
                _statusBannerMessage.value = err.localizedMessage ?: "Nayi ID nahi ban saki."
            }
            onResult(res)
        }
    }

    fun deleteMyAccount(
        hasOtherLinkedAccounts: Boolean = false,
        onFinishSignOut: () -> Unit,
        onCompleted: (String) -> Unit
    ) {
        if (_isDeletingAccount.value) return
        val currentUniqueId = (myPublicProfile.value as? UiState.Success)?.data?.uniqueId
        _isDeletingAccount.value = true
        viewModelScope.launch {
            try {
                val dataRes = repository.deleteMyAccountData(currentUniqueId)
                if (dataRes.isFailure) {
                    _statusBannerMessage.value =
                        dataRes.exceptionOrNull()?.localizedMessage ?: "Account data delete karne mein samasya aayi."
                    return@launch
                }

                var message = if (hasOtherLinkedAccounts) {
                    "Yeh ID (${currentUniqueId.orEmpty()}) delete ho gayi hai."
                } else {
                    "Aapka Mera Sukoon account aur data permanently delete ho gaya hai."
                }
                if (!isGuestMode && !hasOtherLinkedAccounts) {
                    try {
                        Firebase.auth.currentUser?.delete()?.await()
                    } catch (e: FirebaseAuthRecentLoginRequiredException) {
                        Log.w(TAG, "Recent login required to remove Auth token; Firestore data deleted.", e)
                        message = "Aapka profile aur chat data delete ho gaya hai. Security ke liye dubara sign-in session clear kiya gaya."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Auth user delete warning after Firestore cleanup", e)
                    }
                    onFinishSignOut()
                }
                onCompleted(message)
            } finally {
                _isDeletingAccount.value = false
            }
        }
    }

    // --- 24-Hour Personal Stories & Dil Ki Baat Quota / Rewards / VIP Frame ---

    fun remainingDailyPostsAndStories(): Int {
        val priv = (myPrivateInfo.value as? UiState.Success)?.data ?: return FREE_DAILY_POST_LIMIT
        val today = repository.todayDateString()
        val isSameDay = priv.dailyStoryPostDate == today
        val used = if (isSameDay) priv.dailyPostCount.toInt() else 0
        val bonus = if (isSameDay) priv.extraPostBonus.toInt() else 0
        return ((FREE_DAILY_POST_LIMIT + bonus) - used).coerceAtLeast(0)
    }

    fun hasActiveVipFrame(): Boolean {
        val profile = (myPublicProfile.value as? UiState.Success)?.data ?: return false
        return profile.hasActiveVipFrame()
    }

    fun vipFrameUntilMs(): Long {
        return (myPublicProfile.value as? UiState.Success)?.data?.vipFrameUntilMs ?: 0L
    }

    private fun acceptedFollowerIds(): List<String> {
        val acceptedChats = (privateChats.value as? UiState.Success)?.data.orEmpty()
        return acceptedChats.mapNotNull { chat ->
            val other = if (chat.user1Id == currentUserId) chat.user2Id else chat.user1Id
            other.takeIf { it.isNotBlank() && it != currentUserId }
        }.distinct()
    }

    fun firestoreForMedia(): com.google.firebase.firestore.FirebaseFirestore? =
        repository.firestoreInstanceOrNull()

    fun postRichStory(
        storyType: String,
        imageBase64: String? = null,
        imageUrl: String? = null,
        isAiGenerated: Boolean = false,
        aiStyleName: String? = null,
        videoBase64: String? = null,
        videoChunks: List<String> = emptyList(),
        videoDurationMs: Long = 0L,
        musicTitle: String? = null,
        musicArtist: String? = null,
        musicCoverUrl: String? = null,
        musicUrl: String? = null,
        musicAudioBase64: String? = null,
        musicStartMs: Long = 0L,
        musicDurationMs: Long = 0L,
        musicShowLyrics: Boolean = false,
        musicLyricsText: String? = null,
        musicFontStyle: String = "POETIC_ITALIC",
        overlayText: String? = null,
        overlayTextColor: Long = 0xFFFFFFFFL,
        overlayTextFont: String = "CLASSIC_SANS",
        overlayTextX: Double = 0.5,
        overlayTextY: Double = 0.5,
        caption: String,
        bgStyleIndex: Long = 0L,
        visibility: String = "EVERYONE",
        mentionedUserIds: List<String> = emptyList(),
        mentionedUsernames: List<String> = emptyList(),
        originalAuthorUsername: String = "",
        originalAuthorName: String = "",
        saveToArchive: Boolean = true,
        closeFriendsOnly: Boolean = false,
        hiddenFromUserIds: List<String> = emptyList(),
        allowReplies: String = "EVERYONE",
        allowShareToStory: Boolean = true,
        allowShareAsMessage: Boolean = true,
        overlayTextScale: Double = 1.0,
        overlayTextRotation: Double = 0.0,
        overlayTextBgBox: Boolean = false,
        overlayTextAlign: String = "CENTER",
        overlayStickersJson: String = "",
        drawStrokesJson: String = "",
        captureMode: String = "NORMAL",
        bypassDailyQuota: Boolean = false,
        onNeedRewardAd: () -> Unit,
        onPosted: () -> Unit
    ) {
        if (!bypassDailyQuota && remainingDailyPostsAndStories() <= 0) {
            onNeedRewardAd()
            return
        }
        val myProfile = effectiveProfile()
        val priv = (myPrivateInfo.value as? UiState.Success)?.data
        val allowedIds = when {
            closeFriendsOnly -> appContext?.let { ctx ->
                com.example.ui.stories.StoryPrivacyStore.load(ctx, currentUserId).closeFriendsIds
            }.orEmpty().ifEmpty { acceptedFollowerIds() }
            visibility == "FOLLOWERS" -> acceptedFollowerIds()
            else -> emptyList()
        }
        val allowedOwnerUids = if (visibility == "FOLLOWERS" || closeFriendsOnly) {
            ((privateChats.value as? UiState.Success)?.data.orEmpty()
                .flatMap { it.ownerUids } + allowedIds).filter { it.isNotBlank() }.distinct()
        } else emptyList()
        viewModelScope.launch {
            repository.createStory(
                myProfile = myProfile,
                storyType = storyType,
                imageBase64 = imageBase64,
                imageUrl = imageUrl,
                isAiGenerated = isAiGenerated,
                aiStyleName = aiStyleName,
                videoBase64 = videoBase64,
                videoChunks = videoChunks,
                videoDurationMs = videoDurationMs,
                musicTitle = musicTitle,
                musicArtist = musicArtist,
                musicCoverUrl = musicCoverUrl,
                musicUrl = musicUrl,
                musicAudioBase64 = musicAudioBase64,
                musicStartMs = musicStartMs,
                musicDurationMs = musicDurationMs,
                musicShowLyrics = musicShowLyrics,
                musicLyricsText = musicLyricsText,
                musicFontStyle = musicFontStyle,
                overlayText = overlayText,
                overlayTextColor = overlayTextColor,
                overlayTextFont = overlayTextFont,
                overlayTextX = overlayTextX,
                overlayTextY = overlayTextY,
                caption = caption,
                bgStyleIndex = bgStyleIndex,
                visibility = visibility,
                allowedViewerIds = allowedIds,
                allowedOwnerUids = allowedOwnerUids,
                mentionedUserIds = mentionedUserIds,
                mentionedUsernames = mentionedUsernames,
                originalAuthorUsername = originalAuthorUsername,
                originalAuthorName = originalAuthorName,
                saveToArchive = saveToArchive,
                closeFriendsOnly = closeFriendsOnly,
                hiddenFromUserIds = hiddenFromUserIds,
                allowReplies = allowReplies,
                allowShareToStory = allowShareToStory,
                allowShareAsMessage = allowShareAsMessage,
                overlayTextScale = overlayTextScale,
                overlayTextRotation = overlayTextRotation,
                overlayTextBgBox = overlayTextBgBox,
                overlayTextAlign = overlayTextAlign,
                overlayStickersJson = overlayStickersJson,
                drawStrokesJson = drawStrokesJson,
                captureMode = captureMode
            ).onSuccess {
                if (saveToArchive) {
                    appContext?.let { ctx ->
                        val localArchiveItem = StoryItem(
                            id = UUID.randomUUID().toString(),
                            authorId = currentUserId,
                            authorName = myProfile.publicDisplayName(),
                            authorUniqueId = myProfile.uniqueId,
                            authorAvatarIndex = myProfile.avatarIndex,
                            storyType = storyType,
                            imageBase64 = if (storyType == "PHOTO") imageBase64 else null,
                            imageUrl = if (storyType == "PHOTO") imageUrl else null,
                            isAiGenerated = if (storyType == "PHOTO") isAiGenerated else false,
                            aiStyleName = if (storyType == "PHOTO" && isAiGenerated) aiStyleName else null,
                            caption = caption,
                            bgStyleIndex = bgStyleIndex,
                            overlayText = overlayText,
                            overlayTextColor = overlayTextColor,
                            overlayTextFont = overlayTextFont,
                            overlayTextX = overlayTextX,
                            overlayTextY = overlayTextY,
                            overlayStickersJson = overlayStickersJson,
                            drawStrokesJson = drawStrokesJson,
                            saveToArchive = true,
                            createdAtMs = System.currentTimeMillis(),
                            expiresAtMs = System.currentTimeMillis() + 86_400_000L
                        )
                        viewModelScope.launch(Dispatchers.IO) {
                            com.example.ui.stories.StoryArchiveHighlightsStore.archiveStory(
                                context = ctx,
                                uid = currentUserId,
                                story = localArchiveItem,
                                firestore = repository.firestoreInstanceOrNull()
                            )
                        }
                    }
                }
                repository.incrementDailyStoryOrPostCount(priv)
                val cleanMentions = mentionedUserIds
                    .filter { it.isNotBlank() && it != currentUserId }
                    .distinct()
                    .take(20)
                if (cleanMentions.isNotEmpty()) {
                    val myHandle = myProfile.uniqueId
                        .trim()
                        .removePrefix("@")
                        .removePrefix("#")
                        .ifBlank { myProfile.publicDisplayName() }
                    val safeThumb = imageBase64?.takeIf { it.isNotBlank() && it.length <= 155_000 }
                    val previewCaption = caption.trim().ifBlank {
                        overlayText?.trim()?.takeIf { it.isNotBlank() } ?: "Story Mention ✨"
                    }.take(240)
                    viewModelScope.launch(Dispatchers.IO) {
                        cleanMentions.forEachIndexed { idx, targetUid ->
                            val fallbackName = mentionedUsernames.getOrNull(idx)
                                ?.removePrefix("@")
                                ?.ifBlank { "Friend" }
                                ?: "Friend"
                            val targetProfile = repository.fetchUserPublicProfile(targetUid).getOrNull()
                                ?: UserPublicProfile(
                                    userId = targetUid,
                                    nickname = fallbackName,
                                    uniqueId = "@$fallbackName"
                                )
                            repository.createOrGetPrivateChat(myProfile, targetProfile)
                                .onSuccess { chatId ->
                                    val participants = listOf(currentUserId, targetUid).sorted()
                                    repository.sendPrivateMessage(
                                        chatId = chatId,
                                        participantIds = participants,
                                        myProfile = myProfile,
                                        rawText = "🏷️ @$myHandle mentioned you in their story ✨",
                                        messageType = "story_reaction",
                                        storyId = "",
                                        storyPreviewCaption = previewCaption,
                                        storyThumbnailBase64 = safeThumb
                                    )
                                }
                        }
                    }
                }
                _statusBannerMessage.value = when (storyType) {
                    "VIDEO" -> "Aapki Video Story post ho gayi! 🎥✨"
                    "PHOTO" -> "Aapki Full HD Photo Story post ho gayi! ✨"
                    else -> "Aapki Shayari / Text Story post ho gayi! ✨"
                }
                onPosted()
            }.onFailure { err ->
                _statusBannerMessage.value = err.localizedMessage ?: "Story post nahi ho saki."
                onPosted()
            }
        }
    }

    fun updateStoryOverlays(
        storyId: String,
        caption: String,
        overlayText: String?,
        overlayTextAlign: String,
        overlayTextBgBox: Boolean,
        onDone: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            repository.updateStoryOverlays15Min(
                storyId = storyId,
                caption = caption,
                overlayText = overlayText,
                overlayTextAlign = overlayTextAlign,
                overlayTextBgBox = overlayTextBgBox
            ).onSuccess {
                _statusBannerMessage.value = "Story overlays updated ✨"
                onDone(true, "Updated")
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Edit failed."
                _statusBannerMessage.value = msg
                onDone(false, msg)
            }
        }
    }

    fun incrementStoryReplyCount(storyId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.incrementStoryReplyCount(storyId)
        }
    }

    fun incrementStoryShareCount(storyId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.incrementStoryShareCount(storyId)
        }
    }

    suspend fun searchMentionableUsers(query: String): List<Pair<String, String>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val blocked = (myPrivateInfo.value as? UiState.Success)?.data?.blockedUserIds.orEmpty().toSet()
        return repository.searchUsers(trimmed)
            .getOrDefault(emptyList())
            .filter { user ->
                user.userId.isNotBlank() &&
                    user.userId != currentUserId &&
                    user.userId !in blocked
            }
            .map { user ->
                val handle = user.uniqueId.trim().removePrefix("@").removePrefix("#")
                val label = buildString {
                    append(user.publicDisplayName())
                    if (handle.isNotBlank()) append(" (@$handle)")
                }
                user.userId to label
            }
            .distinctBy { it.first }
    }

    fun postPhotoStory(
        imageBase64: String,
        caption: String,
        visibility: String,
        bypassDailyQuota: Boolean = false,
        onNeedRewardAd: () -> Unit,
        onPosted: () -> Unit
    ) {
        postRichStory(
            storyType = "PHOTO",
            imageBase64 = imageBase64,
            caption = caption,
            visibility = visibility,
            bypassDailyQuota = bypassDailyQuota,
            onNeedRewardAd = onNeedRewardAd,
            onPosted = onPosted
        )
    }

    fun postTextStory(
        caption: String,
        bgStyleIndex: Long,
        visibility: String,
        bypassDailyQuota: Boolean = false,
        onNeedRewardAd: () -> Unit,
        onPosted: () -> Unit
    ) {
        postRichStory(
            storyType = "TEXT",
            caption = caption,
            bgStyleIndex = bgStyleIndex,
            visibility = visibility,
            bypassDailyQuota = bypassDailyQuota,
            onNeedRewardAd = onNeedRewardAd,
            onPosted = onPosted
        )
    }

    fun markStoryViewed(story: StoryItem) {
        if (currentUserId in story.viewerIds) return
        viewModelScope.launch {
            repository.markStoryViewed(story.id)
        }
    }

    fun updateOfficialHostPhoto(photoBase64: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            repository.updateOfficialHostPhoto(photoBase64)
                .onSuccess {
                    _statusBannerMessage.value = "✅ Official Host 👑 DP update ho gayi!"
                    onDone(true)
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "DP update nahi ho saki."
                    onDone(false)
                }
        }
    }

    private fun buildStoryPreviewMeta(story: StoryItem): Pair<String, String?> {
        val caption = when {
            story.caption.isNotBlank() -> story.caption.trim().take(120)
            !story.overlayText.isNullOrBlank() -> story.overlayText.trim().take(120)
            !story.musicTitle.isNullOrBlank() -> "🎵 ${story.musicTitle}"
            story.storyType == "VIDEO" -> "🎥 Video Story"
            else -> "Story"
        }
        val safeThumb = story.imageBase64?.takeIf { it.isNotBlank() && it.length <= 155_000 }
        return caption to safeThumb
    }

    fun toggleStoryLike(story: StoryItem, onDone: (Boolean) -> Unit = {}) {
        val myProfile = effectiveProfile()
        viewModelScope.launch {
            repository.toggleStoryLike(story.id, myProfile).fold(
                onSuccess = { isLiked ->
                    if (isLiked && story.authorId.isNotBlank() && story.authorId != currentUserId) {
                        val targetProfile = UserPublicProfile(
                            userId = story.authorId,
                            nickname = story.authorName,
                            uniqueId = story.authorUniqueId,
                            avatarIndex = story.authorAvatarIndex,
                            avatarBase64 = story.authorAvatarBase64
                        )
                        val (previewCaption, previewThumb) = buildStoryPreviewMeta(story)
                        viewModelScope.launch(Dispatchers.IO) {
                            repository.createOrGetPrivateChat(myProfile, targetProfile)
                                .onSuccess { chatId ->
                                    val participants = listOf(currentUserId, story.authorId).sorted()
                                    repository.sendPrivateMessage(
                                        chatId = chatId,
                                        participantIds = participants,
                                        myProfile = myProfile,
                                        rawText = "❤️ Liked your story",
                                        messageType = "story_reaction",
                                        storyId = story.id,
                                        storyPreviewCaption = previewCaption,
                                        storyThumbnailBase64 = previewThumb
                                    )
                                }
                        }
                    }
                    onDone(isLiked)
                },
                onFailure = { err ->
                    showStatusBanner(err.message ?: "Story like update nahi ho saki.")
                }
            )
        }
    }

    fun toggleStoryLike(storyId: String, onDone: (Boolean) -> Unit = {}) {
        val match = (activeStories.value as? UiState.Success)?.data?.firstOrNull { it.id == storyId }
        if (match != null) {
            toggleStoryLike(match, onDone)
            return
        }
        val myProfile = effectiveProfile()
        viewModelScope.launch {
            repository.toggleStoryLike(storyId, myProfile).fold(
                onSuccess = { isLiked -> onDone(isLiked) },
                onFailure = { err -> showStatusBanner(err.message ?: "Story like update nahi ho saki.") }
            )
        }
    }

    fun deleteStory(storyId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteStory(storyId)
                .onSuccess {
                    _statusBannerMessage.value = "Story delete ho gayi."
                    onDone()
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Story delete nahi ho saki."
                }
        }
    }

    fun replyToStory(story: StoryItem, replyText: String, onDone: () -> Unit = {}) {
        val trimmed = replyText.trim()
        if (trimmed.isEmpty() || story.authorId == currentUserId) return
        if (ProfanityFilter.containsProfanity(trimmed)) {
            _statusBannerMessage.value = "Kripya shisht bhasha ka upyog karein."
            return
        }
        val myProfile = effectiveProfile()
        val targetProfile = UserPublicProfile(
            userId = story.authorId,
            nickname = story.authorName,
            uniqueId = story.authorUniqueId,
            avatarIndex = story.authorAvatarIndex,
            avatarBase64 = story.authorAvatarBase64
        )
        val (previewCaption, previewThumb) = buildStoryPreviewMeta(story)
        onDone()
        viewModelScope.launch(Dispatchers.IO) {
            repository.createOrGetPrivateChat(myProfile, targetProfile)
                .onSuccess { chatId ->
                    val participants = listOf(currentUserId, story.authorId).sorted()
                    repository.sendPrivateMessage(
                        chatId = chatId,
                        participantIds = participants,
                        myProfile = myProfile,
                        rawText = trimmed,
                        messageType = "story_reaction",
                        storyId = story.id,
                        storyPreviewCaption = previewCaption,
                        storyThumbnailBase64 = previewThumb
                    )
                        .onSuccess {
                            val (status, _) = connectionStateFor(story.authorId)
                            if (status == ConnectionStatus.NONE) {
                                runCatching { repository.sendChatRequest(myProfile, targetProfile) }
                            }
                        }
                        .onFailure { err ->
                            _statusBannerMessage.value = err.localizedMessage ?: "Reply nahi bheja ja saka."
                        }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Chat open nahi ho saki."
                }
        }
    }

    fun sendPrivateMediaFromUri(
        context: Context,
        chat: PrivateChat,
        uri: Uri,
        caption: String = "",
        isVideo: Boolean = false,
        musicTitle: String? = null,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val cleanCaption = caption.trim().take(200)
        if (cleanCaption.isNotEmpty() && ProfanityFilter.containsProfanity(cleanCaption)) {
            val msg = "Kripya shisht bhasha ka upyog karein."
            _statusBannerMessage.value = msg
            onResult(false, msg)
            return
        }
        val myProfile = effectiveProfile()
        val participantIds = listOf(chat.user1Id, chat.user2Id).filter { it.isNotBlank() }.distinct()
        val friendName = if (chat.user1Id == currentUserId) chat.user2Name else chat.user1Name
        val safeFriend = friendName.ifBlank { "Friend" }
        val musicSuffix = musicTitle?.trim()?.takeIf { it.isNotBlank() }?.let { " • 🎵 $it" }.orEmpty()
        val previewMeta = buildString {
            append(if (isVideo) "🎥 Video" else "📸 Photo")
            if (cleanCaption.isNotEmpty()) append(": $cleanCaption")
            append(musicSuffix)
        }.take(240)
        val messageText = if (cleanCaption.isNotEmpty()) {
            cleanCaption
        } else if (isVideo) {
            "🎥 Sent a Video$musicSuffix"
        } else {
            "📸 Sent a Photo$musicSuffix"
        }.take(1000)

        viewModelScope.launch {
            var tempFile: File? = null
            try {
                val secureUrl = withContext(Dispatchers.IO) {
                    val ts = System.currentTimeMillis()
                    val fileName = if (isVideo) "chat_vid_$ts.mp4" else "chat_img_$ts.jpg"
                    val copiedFile = File(context.cacheDir, fileName)
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IOException("Selected media could not be opened.")
                    input.use { src ->
                        FileOutputStream(copiedFile).use { dst ->
                            src.copyTo(dst, bufferSize = 64 * 1024)
                        }
                    }
                    if (!copiedFile.exists() || copiedFile.length() <= 0L) {
                        throw IOException("Selected media file is empty.")
                    }
                    tempFile = copiedFile
                    CloudinaryPostMediaUploader.uploadMediaFile(
                        file = copiedFile,
                        isVideo = isVideo,
                        thumbnailUri = uri,
                        statusLabel = "Posting...",
                        clearOnSuccess = false
                    ).getOrThrow()
                }

                repository.sendPrivateMessage(
                    chatId = chat.id,
                    participantIds = participantIds,
                    myProfile = myProfile,
                    rawText = messageText,
                    messageType = if (isVideo) "video" else "image",
                    storyId = if (isVideo) "direct_snap_video" else "direct_snap",
                    storyPreviewCaption = previewMeta,
                    storyThumbnailBase64 = secureUrl,
                    mediaUrl = secureUrl
                ).onSuccess {
                    val okMsg = if (isVideo) "$safeFriend ko Video bhej diya gaya!" else "$safeFriend ko Photo bhej di gayi!"
                    _statusBannerMessage.value = okMsg
                    onResult(true, okMsg)
                }.onFailure { err ->
                    val failMsg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "Photo send failed."
                    _statusBannerMessage.value = failMsg
                    onResult(false, failMsg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failMsg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Photo upload failed."
                _statusBannerMessage.value = failMsg
                onResult(false, failMsg)
            } finally {
                com.example.data.UploadProgressManager.completeAndClear()
                runCatching { tempFile?.delete() }
            }
        }
    }

    fun sendDirectSnapToFriend(
        chat: PrivateChat,
        thumbnailBase64: String,
        caption: String,
        isVideo: Boolean = false,
        musicTitle: String? = null,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val trimmedInput = thumbnailBase64.trim()
        val remoteUrl = trimmedInput.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
        val cleanThumb = remoteUrl ?: trimmedInput.takeIf { it.isNotBlank() && it.length <= 160_000 }
        val cleanCaption = caption.trim().take(200)
        if (cleanCaption.isNotEmpty() && ProfanityFilter.containsProfanity(cleanCaption)) {
            val msg = "Kripya shisht bhasha ka upyog karein."
            _statusBannerMessage.value = msg
            onResult(false, msg)
            return
        }
        val myProfile = effectiveProfile()
        val participantIds = listOf(chat.user1Id, chat.user2Id).filter { it.isNotBlank() }.distinct()
        val friendName = if (chat.user1Id == currentUserId) chat.user2Name else chat.user1Name
        val safeFriend = friendName.ifBlank { "Friend" }
        val musicSuffix = musicTitle?.trim()?.takeIf { it.isNotBlank() }?.let { " • 🎵 $it" }.orEmpty()
        val previewMeta = buildString {
            append(if (isVideo) "🎥 Video Snap" else "📸 Snap")
            if (cleanCaption.isNotEmpty()) append(": $cleanCaption")
            append(musicSuffix)
        }.take(240)
        val messageText = if (cleanCaption.isNotEmpty()) {
            cleanCaption
        } else if (isVideo) {
            "🎥 Sent a Video Snap$musicSuffix"
        } else {
            "📸 Sent a Snap$musicSuffix"
        }.take(1000)

        viewModelScope.launch {
            repository.sendPrivateMessage(
                chatId = chat.id,
                participantIds = participantIds,
                myProfile = myProfile,
                rawText = messageText,
                messageType = if (remoteUrl != null) (if (isVideo) "video" else "image") else "story_reaction",
                storyId = if (isVideo) "direct_snap_video" else "direct_snap",
                storyPreviewCaption = previewMeta,
                storyThumbnailBase64 = cleanThumb,
                mediaUrl = remoteUrl
            ).onSuccess {
                val okMsg = "$safeFriend ko Snap bhej diya gaya! 📸"
                _statusBannerMessage.value = okMsg
                onResult(true, okMsg)
            }.onFailure { err ->
                val failMsg = err.localizedMessage ?: "Snap send nahi ho saka."
                _statusBannerMessage.value = failMsg
                onResult(false, failMsg)
            }
        }
    }

    fun postConfession(
        text: String,
        category: String,
        moodTag: String = "✨ Sukoon",
        bgThemeId: String = "SHAAM_CHAI_MOON",
        customImageBase64: String? = null,
        particleEffect: String = "NONE",
        fontStyle: String = "POETIC_ITALIC",
        musicTitle: String? = null,
        musicArtist: String? = null,
        musicCoverUrl: String? = null,
        musicUrl: String? = null,
        musicAudioBase64: String? = null,
        musicStartMs: Long = 0L,
        musicDurationMs: Long = 15_000L,
        musicShowLyrics: Boolean = false,
        musicLyricsText: String? = null,
        musicFontStyle: String = "POETIC_ITALIC",
        bypassDailyQuota: Boolean = false,
        onNeedRewardAd: () -> Unit,
        onPosted: () -> Unit
    ) {
        if (!bypassDailyQuota && remainingDailyPostsAndStories() <= 0) {
            onNeedRewardAd()
            return
        }
        val priv = (myPrivateInfo.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.createConfession(
                rawText = text,
                category = category,
                moodTag = moodTag,
                bgThemeId = bgThemeId,
                customImageBase64 = customImageBase64,
                particleEffect = particleEffect,
                fontStyle = fontStyle,
                musicTitle = musicTitle,
                musicArtist = musicArtist,
                musicCoverUrl = musicCoverUrl,
                musicUrl = musicUrl,
                musicAudioBase64 = musicAudioBase64,
                musicStartMs = musicStartMs,
                musicDurationMs = musicDurationMs,
                musicShowLyrics = musicShowLyrics,
                musicLyricsText = musicLyricsText,
                musicFontStyle = musicFontStyle
            )
                .onSuccess {
                    repository.incrementDailyStoryOrPostCount(priv)
                    _statusBannerMessage.value = "Aapki Dil Ki Baat anonymously share ho gayi! ✨"
                    onPosted()
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Post share nahi ho saki."
                }
        }
    }

    fun postMediaPost(
        mediaType: String,
        caption: String,
        imageBase64: String? = null,
        videoBase64: String? = null,
        videoDurationMs: Long = 0L,
        mediaUrl: String? = null,
        scale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        musicTitle: String? = null,
        musicArtist: String? = null,
        musicCoverUrl: String? = null,
        musicUrl: String? = null,
        musicAudioBase64: String? = null,
        musicStartMs: Long = 0L,
        musicDurationMs: Long = 0L,
        musicShowLyrics: Boolean = false,
        musicLyricsText: String? = null,
        musicFontStyle: String = "POETIC_ITALIC",
        onResult: (Result<String>) -> Unit = {}
    ) {
        val myProfile = effectiveProfile()
        if (myMediaPosts.value.size >= com.example.data.AppFeatureFlags.MAX_PERSONAL_PROFILE_POSTS) {
            val limitErr = IllegalStateException("Max ${com.example.data.AppFeatureFlags.MAX_PERSONAL_PROFILE_POSTS} personal profile posts allowed. Naya post daalne ke liye purana delete karein.")
            _statusBannerMessage.value = limitErr.message
            onResult(Result.failure(limitErr))
            return
        }
        val privateFlag = true
        viewModelScope.launch {
            val res = repository.createMediaPost(
                myProfile = myProfile,
                isPrivateAccount = privateFlag,
                mediaType = mediaType,
                caption = caption,
                imageBase64 = imageBase64,
                videoBase64 = videoBase64,
                videoDurationMs = videoDurationMs,
                mediaUrl = mediaUrl,
                scale = scale,
                offsetX = offsetX,
                offsetY = offsetY,
                musicTitle = musicTitle,
                musicArtist = musicArtist,
                musicCoverUrl = musicCoverUrl,
                musicUrl = musicUrl,
                musicAudioBase64 = musicAudioBase64,
                musicStartMs = musicStartMs,
                musicDurationMs = musicDurationMs,
                musicShowLyrics = musicShowLyrics,
                musicLyricsText = musicLyricsText,
                musicFontStyle = musicFontStyle
            )
            res.onSuccess {
                _statusBannerMessage.value = "🔒 Private post aapke Profile par save ho gayi!"
            }.onFailure { err ->
                val rawMsg = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: err.message?.takeIf { it.isNotBlank() }
                    ?: "Post upload nahi ho saki."
                _statusBannerMessage.value = rawMsg
            }
            onResult(res)
        }
    }

    fun toggleConfessionReaction(post: DilKiBaatPost, reactionType: String) {
        val (field, active) = when (reactionType) {
            "HEART" -> "heartUserIds" to (currentUserId in post.heartUserIds)
            "HUG" -> "hugUserIds" to (currentUserId in post.hugUserIds)
            else -> "sparkleUserIds" to (currentUserId in post.sparkleUserIds)
        }
        val myProfile = effectiveProfile()
        viewModelScope.launch {
            repository.toggleConfessionReaction(post.id, field, active)
                .onSuccess {
                    if (reactionType == "HEART" && !active && post.authorId.isNotBlank() && post.authorId != currentUserId) {
                        repository.sendPostLikeNotification(
                            targetUserId = post.authorId,
                            senderProfile = myProfile
                        )
                    }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Reaction update failed."
                }
        }
    }

    fun incrementConfessionShareCount(confessionId: String) {
        if (confessionId.isBlank()) return
        viewModelScope.launch {
            repository.incrementConfessionShareCount(confessionId)
        }
    }

    fun highlightConfessionGold(confessionId: String) {
        viewModelScope.launch {
            repository.highlightConfessionGold(confessionId)
                .onSuccess {
                    _statusBannerMessage.value = "✨ Aapki post 2 hours ke liye Gold me top par highlight ho gayi!"
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Highlight failed."
                }
        }
    }

    fun deleteConfession(confessionId: String) {
        viewModelScope.launch {
            repository.deleteConfession(confessionId)
                .onSuccess { _statusBannerMessage.value = "Post delete ho gayi." }
                .onFailure { err -> _statusBannerMessage.value = err.localizedMessage ?: "Delete failed." }
        }
    }

    fun unlockExtraDailyPostsReward(onUnlocked: () -> Unit = {}) {
        val priv = (myPrivateInfo.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.grantExtraDailyPostsReward(priv)
                .onSuccess {
                    _statusBannerMessage.value = "🎉 +3 Extra Stories / Dil Ki Baat posts unlocked for today!"
                    onUnlocked()
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Reward unlock failed."
                }
        }
    }

    fun unlockGoldenVipFrame(onUnlocked: () -> Unit = {}) {
        viewModelScope.launch {
            repository.unlockVipProfileFrame()
                .onSuccess {
                    _statusBannerMessage.value = "👑 24-Hour Golden VIP Profile Frame Unlocked!"
                    onUnlocked()
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "VIP frame unlock failed."
                }
        }
    }

    // ==================== LISTENER MODE, AUTO-ROUTING, RATING & WALLET ====================

    fun saveListenerSettings(
        listenerMode: Boolean,
        listenerStatus: String,
        listenerTopics: List<String>,
        listenerLanguages: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            repository.updateListenerSettings(listenerMode, listenerStatus, listenerTopics, listenerLanguages)
                .onSuccess {
                    _statusBannerMessage.value = if (listenerMode) {
                        "🎧 Listener Mode Active! Ab aap live requests accept kar sakte hain."
                    } else {
                        "Listener Mode off kar diya gaya."
                    }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Listener settings save nahi ho sakin."
                }
        }
    }

    fun recordPaidTalkMinute() {
        if (isGuestMode) return
        viewModelScope.launch {
            repository.incrementOwnPaidTalkMinutes(1L)
        }
    }

    fun saveUpiId(upiId: String) {
        viewModelScope.launch {
            repository.saveUpiId(upiId)
                .onSuccess {
                    _statusBannerMessage.value = "💳 UPI ID save ho gayi!"
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "UPI ID save nahi ho saki."
                }
        }
    }

    fun withdrawToUpi(upiIdInput: String) {
        val profile = effectiveProfile()
        val effectiveUpi = upiIdInput.trim().ifBlank { profile.upiId.trim() }
        val cfg = rewardsConfig.value
        val likes = myDilKiBaatLikes.value
        val talkMins = profile.paidTalkMinutes
        val claimablePosts = myDilKiBaatPosts.value.filter {
            !it.rewardClaimed && it.heartUserIds.size.toLong() >= cfg.likeGoalPerPost
        }
        val balance = estimatedRewardBalance.value
        val rating = profile.computedListenerRating()
        val hasHighRating = profile.ratingCount > 0L && rating >= 4.0
        val hasMilestonePost = claimablePosts.isNotEmpty()

        if (balance < cfg.minWithdrawalRs) {
            _statusBannerMessage.value = "Minimum withdrawal ₹${cfg.minWithdrawalRs} hai (abhi ₹$balance)."
            return
        }
        if (!hasHighRating && !hasMilestonePost) {
            _statusBannerMessage.value = "Withdrawal ke liye kam se kam 4.0★ Listener Rating ya kisi ek post par ${cfg.likeGoalPerPost} Likes zaroori hain."
            return
        }
        viewModelScope.launch {
            if (effectiveUpi != profile.upiId && effectiveUpi.contains("@")) {
                repository.saveUpiId(effectiveUpi)
            }
            repository.submitRewardClaim(
                myProfile = profile,
                upiId = effectiveUpi,
                amount = balance,
                sessionsCount = profile.listenerSessionsCount,
                likesCount = likes,
                minWithdrawalRs = cfg.minWithdrawalRs,
                postIds = claimablePosts.map { it.id },
                paidTalkMinutes = talkMins
            ).onSuccess {
                _statusBannerMessage.value = "✅ ₹$balance UPI withdrawal request submit ho gayi! 24-48 hrs me review hogi."
            }.onFailure { err ->
                _statusBannerMessage.value = err.localizedMessage ?: "Withdrawal request submit nahi ho saki."
            }
        }
    }

    fun selectListenerMood(mood: String) {
        _selectedListenerMood.value = mood
    }

    fun connectWithSelectedListener(
        listenerProfile: UserPublicProfile,
        mood: String,
        onChatReady: (MatchedListenerNavTarget) -> Unit
    ) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Live Listener se judne ke liye pehle Google Sign-In karein."
            return
        }
        val targetId = listenerProfile.userId.ifBlank { listenerProfile.id }
        if (targetId == currentUserId) {
            _statusBannerMessage.value = "Aap apne khud ke Listener card par click kar rahe hain."
            return
        }
        if (listenerProfile.isOwnerAccount()) {
            triggerFallbackToHostAi(moodStyleForTopic(mood))
            return
        }
        val myProfile = effectiveProfile()
        viewModelScope.launch {
            repository.createOrGetPrivateChat(
                myProfile = myProfile,
                friendProfile = listenerProfile,
                listenerChat = true,
                listenerId = targetId,
                listenerMood = mood
            ).onSuccess { chatId ->
                val isOffline = !listenerProfile.effectiveIsOnline() ||
                    listenerProfile.listenerStatus.equals("OFFLINE", ignoreCase = true)
                if (isOffline) {
                    viewModelScope.launch {
                        repository.escalateListenerChatToOwner(
                            myProfile = myProfile,
                            listenerProfile = listenerProfile,
                            userMessagePreview = "User ne offline listener (${listenerProfile.publicDisplayName()}) ke saath chat shuru ki hai.",
                            mood = mood,
                            chatId = chatId
                        )
                    }
                }
                onChatReady(
                    MatchedListenerNavTarget(
                        chatId = chatId,
                        friendId = targetId,
                        friendName = listenerProfile.nickname.ifBlank { "Saathi" },
                        friendAvatarIndex = listenerProfile.avatarIndex,
                        friendUniqueId = listenerProfile.uniqueId.ifBlank { "#SUK0000" }
                    )
                )
            }.onFailure { err ->
                _statusBannerMessage.value = err.localizedMessage ?: "Listener se connect nahi ho paaya."
            }
        }
    }

    fun startLiveListenerAutoRoute(mood: String = _selectedListenerMood.value) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Live Listener matching ke liye pehle Google Sign-In karein."
            return
        }
        cancelLiveListenerSearch()
        val myProfile = effectiveProfile()
        val chosenMood = mood.ifBlank { LISTENER_MOOD_TOPICS.first() }
        _selectedListenerMood.value = chosenMood

        val matchingOnlineListeners = onlineListeners.value.filter { listener ->
            val uid = listener.userId.ifBlank { listener.id }
            uid != currentUserId &&
                !listener.isOwnerAccount() &&
                listener.effectiveIsOnline() &&
                !listener.listenerStatus.equals("OFFLINE", ignoreCase = true) &&
                listenerTopicMatches(chosenMood, listener.listenerTopics)
        }

        // If no online Listener is available right now, immediately route to Dil Se Sukoon live saathi
        if (matchingOnlineListeners.isEmpty()) {
            viewModelScope.launch {
                repository.escalateListenerChatToOwner(
                    myProfile = myProfile,
                    listenerProfile = null,
                    userMessagePreview = "Abhi koi online Listener uplabdh nahi hai — immediate Sukoon routing ($chosenMood).",
                    mood = chosenMood,
                    chatId = ""
                )
            }
            _statusBannerMessage.value = "Abhi koi online Listener free nahi hai — aapke liye live Sukoon saathi connect kar rahe hain ✨"
            _fallbackToHostAiSignal.value = moodStyleForTopic(chosenMood)
            return
        }

        _isSearchingLiveListener.value = true
        _liveCountdownSec.value = LISTENER_ESCALATION_TIMEOUT_SEC

        viewModelScope.launch {
            repository.createLiveListenerRequest(myProfile, chosenMood)
                .onSuccess { reqId ->
                    _activeLiveRequestId.value = reqId
                    liveMatchObserveJob = viewModelScope.launch {
                        repository.observeLiveListenerRequest(reqId).collect { req ->
                            if (req != null && req.status == "matched" && req.chatId.isNotBlank() && req.acceptedByUid.isNotBlank()) {
                                val listenerProf = repository.fetchUserPublicProfile(req.acceptedByUid).getOrNull()
                                stopLiveSearchJobsOnly()
                                _isSearchingLiveListener.value = false
                                _activeLiveRequestId.value = null
                                _liveCountdownSec.value = 0
                                _matchedListenerNavigation.value = MatchedListenerNavTarget(
                                    chatId = req.chatId,
                                    friendId = req.acceptedByUid,
                                    friendName = listenerProf?.nickname ?: req.acceptedByName.ifBlank { "Sukoon Saathi" },
                                    friendAvatarIndex = listenerProf?.avatarIndex ?: 2L,
                                    friendUniqueId = listenerProf?.uniqueId ?: "#SUK0000"
                                )
                            }
                        }
                    }
                    liveMatchCountdownJob = viewModelScope.launch {
                        for (sec in LISTENER_ESCALATION_TIMEOUT_SEC downTo 1) {
                            _liveCountdownSec.value = sec
                            delay(1000L)
                        }
                        if (_isSearchingLiveListener.value && _activeLiveRequestId.value == reqId) {
                            stopLiveSearchJobsOnly()
                            _isSearchingLiveListener.value = false
                            _activeLiveRequestId.value = null
                            _liveCountdownSec.value = 0
                            repository.updateLiveListenerRequestStatus(reqId, "timeout")
                            repository.escalateListenerChatToOwner(
                                myProfile = myProfile,
                                listenerProfile = null,
                                userMessagePreview = "20s tak kisi online Listener ne accept nahi kiya ($chosenMood).",
                                mood = chosenMood,
                                chatId = ""
                            )
                            _statusBannerMessage.value = "20s mein koi listener join nahi hua — aapke liye Dil Se Sukoon live saathi connect kar diya gaya hai ✨"
                            _fallbackToHostAiSignal.value = moodStyleForTopic(chosenMood)
                        }
                    }
                }
                .onFailure { err ->
                    _isSearchingLiveListener.value = false
                    _liveCountdownSec.value = 0
                    _statusBannerMessage.value = err.localizedMessage ?: "Live request nahi bheji ja saki."
                }
        }
    }

    fun cancelLiveListenerSearch() {
        val reqId = _activeLiveRequestId.value
        stopLiveSearchJobsOnly()
        _isSearchingLiveListener.value = false
        _activeLiveRequestId.value = null
        _liveCountdownSec.value = 0
        if (!reqId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.updateLiveListenerRequestStatus(reqId, "cancelled")
            }
        }
    }

    private fun stopLiveSearchJobsOnly() {
        liveMatchObserveJob?.cancel()
        liveMatchCountdownJob?.cancel()
        liveMatchObserveJob = null
        liveMatchCountdownJob = null
    }

    fun acceptIncomingLiveRequest(request: LiveListenerRequest) {
        val myProfile = effectiveProfile()
        viewModelScope.launch {
            repository.acceptLiveListenerRequest(myProfile, request)
                .onSuccess { chatId ->
                    _statusBannerMessage.value = "🎧 Request accept ho gayi! +1 Session credit earned."
                    _matchedListenerNavigation.value = MatchedListenerNavTarget(
                        chatId = chatId,
                        friendId = request.requesterId,
                        friendName = request.requesterName.ifBlank { "Dost" },
                        friendAvatarIndex = request.requesterAvatarIndex,
                        friendUniqueId = request.requesterUniqueId.ifBlank { "#SUK0000" }
                    )
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Ye request kisi aur saathi ne accept kar li."
                }
        }
    }

    fun triggerFallbackToHostAi(style: String = "Dil Se Sukoon") {
        _fallbackToHostAiSignal.value = style
    }

    fun consumeMatchedListenerNavigation() {
        _matchedListenerNavigation.value = null
    }

    fun consumeFallbackToHostAiSignal() {
        _fallbackToHostAiSignal.value = null
    }

    fun awardAdSessionCredit() {
        viewModelScope.launch {
            repository.incrementOwnListenerSessions(1L)
                .onSuccess {
                    _statusBannerMessage.value = "🎉 Ad completed! +1 Session credit & extra chat time unlocked."
                }
        }
    }

    fun rateListener(listenerUid: String, stars: Int, onRated: (Double) -> Unit = {}) {
        viewModelScope.launch {
            repository.rateListener(listenerUid, stars)
                .onSuccess { avg ->
                    _statusBannerMessage.value = "⭐ Shukriya! Listener ko $stars★ rating di gayi (Avg: $avg★)."
                    onRated(avg)
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Rating submit nahi ho saki."
                }
        }
    }

    fun setSukoonHideMyId(hidden: Boolean) {
        _localSukoonHideMyId.value = hidden
        themePrefs?.setSukoonHideMyId(hidden)
        viewModelScope.launch {
            repository.updateHideIdInSukoon(hidden)
                .onSuccess {
                    val isListener = (myPublicProfile.value as? UiState.Success)?.data?.listenerMode == true
                    _statusBannerMessage.value = if (hidden) {
                        if (isListener) {
                            "🎭 Hide My ID ON: Users will see '$ANONYMOUS_LISTENER_SESSION_NAME'"
                        } else {
                            "🎭 Hide My ID ON: Listeners will see '$ANONYMOUS_USER_SESSION_NAME'"
                        }
                    } else {
                        "👤 Show My ID ON: Real profile name & DP visible in Dil Se Sukoon"
                    }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Privacy mode update failed."
                }
        }
    }

    fun pickSundayVipWinner(
        allUsers: List<UserPublicProfile>,
        onResult: (Result<UserPublicProfile>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.pickSundayFoundingVipWinner(allUsers)
            result.onSuccess { winner ->
                _statusBannerMessage.value =
                    "🏆 Sunday VIP Winner chuna gaya: ${winner.publicDisplayName()} (VIP #${winner.vipNumber.coerceAtLeast(1L)})!"
            }.onFailure { err ->
                _statusBannerMessage.value = err.localizedMessage ?: "Winner select nahi ho saka."
            }
            onResult(result)
        }
    }

    private fun moodStyleForTopic(mood: String): String = when {
        mood.contains("Comedy", ignoreCase = true) -> "Comedy Dost"
        mood.contains("Advice", ignoreCase = true) || mood.contains("Friendship", ignoreCase = true) -> "Friendly Saathi"
        else -> "Dil Se Sukoon"
    }

    // ==================== ISOLATED REELS MODULE ====================
    // Strictly uses `reels` and `reel_reports` collections.
    // Completely excluded from `myDilKiBaatPosts`, `myDilKiBaatLikes`, and ₹51 reward calculation.

    private val reelsRepository: ReelsRepository by lazy {
        val dbInstance = if (repository.isGuestMode) {
            null
        } else {
            FirestoreCacheConfig.getConfiguredFirestore()
        }
        ReelsRepository(
            db = dbInstance,
            isGuestMode = repository.isGuestMode,
            currentUserId = currentUserId
        )
    }

    private val _myLikedReelIds = MutableStateFlow<Set<String>>(emptySet())
    val myLikedReelIds: StateFlow<Set<String>> = _myLikedReelIds.asStateFlow()

    private val _myReelUploadsLast24h = MutableStateFlow(0)
    val myReelUploadsLast24h: StateFlow<Int> = _myReelUploadsLast24h.asStateFlow()

    val hasCompletedInitialReelServerSync: StateFlow<Boolean>
        get() = reelsRepository.hasCompletedInitialServerSync

    val liveReels: StateFlow<List<ReelItem>> by lazy {
        val instantCached = if (!isGuestMode) {
            com.example.data.cache.InstantReelsCache.load(appContext)
        } else emptyList()
        var cachedReels: List<ReelItem> = instantCached
        reelsRepository.observeLiveReels(15L)
            .map { list ->
                if (!isGuestMode && list.isNotEmpty()) {
                    cachedReels = list
                    viewModelScope.launch(Dispatchers.IO) {
                        offlineCache?.saveReels(list.take(15))
                        com.example.data.cache.InstantReelsCache.save(appContext, list.take(15))
                    }
                    list
                } else if (!isGuestMode && list.isEmpty() && !reelsRepository.hasCompletedInitialServerSync.value && cachedReels.isNotEmpty()) {
                    // Never flash empty before initial server sync completes
                    cachedReels
                } else {
                    if (!isGuestMode && reelsRepository.hasCompletedInitialServerSync.value && list.isEmpty()) {
                        cachedReels = emptyList()
                        viewModelScope.launch(Dispatchers.IO) {
                            com.example.data.cache.InstantReelsCache.save(appContext, emptyList())
                        }
                    }
                    list
                }
            }
            .onStart {
                if (!isGuestMode && cachedReels.isEmpty() && offlineCache != null) {
                    val cached = offlineCache.getLatestReels()
                    if (cached.isNotEmpty()) {
                        cachedReels = cached
                        viewModelScope.launch(Dispatchers.IO) {
                            com.example.data.cache.InstantReelsCache.save(appContext, cached.take(15))
                        }
                        emit(cached)
                    }
                }
            }
            .catch {
                emit(cachedReels)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = instantCached
            )
    }

    fun loadMoreReels() {
        if (isGuestMode) return
        viewModelScope.launch {
            reelsRepository.loadMoreLiveReels()
        }
    }

    val myLiveReels: StateFlow<List<ReelItem>> by lazy {
        reelsRepository.observeCreatorLiveReels(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )
    }

    val allReelsForAdmin: StateFlow<List<ReelItem>> by lazy {
        if (isOwner) {
            reelsRepository.observeAllReelsForAdmin()
                .catch { emit(emptyList()) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                    initialValue = emptyList()
                )
        } else {
            MutableStateFlow<List<ReelItem>>(emptyList()).asStateFlow()
        }
    }

    val allReelReportsForAdmin: StateFlow<List<ReelReport>> by lazy {
        if (isOwner) {
            reelsRepository.observeAllReelReportsForAdmin()
                .catch { emit(emptyList()) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                    initialValue = emptyList()
                )
        } else {
            MutableStateFlow<List<ReelReport>>(emptyList()).asStateFlow()
        }
    }

    fun observeCreatorLiveReels(creatorId: String): Flow<List<ReelItem>> =
        reelsRepository.observeCreatorLiveReels(creatorId)

    fun observeReelComments(reelId: String): Flow<List<ReelComment>> =
        reelsRepository.observeReelComments(reelId)

    fun refreshLikedReelIds(reels: List<ReelItem>) {
        if (isGuestMode || reels.isEmpty()) return
        viewModelScope.launch {
            val liked = reelsRepository.fetchLikedReelIdsForUser(reels.map { it.id }, currentUserId)
            _myLikedReelIds.value = liked
        }
    }

    fun refreshMyReelUploadsQuota() {
        viewModelScope.launch {
            _myReelUploadsLast24h.value = reelsRepository.getMyUploadsCountLast24h(currentUserId)
        }
    }

    suspend fun checkDuplicateReelHash(fileHash: String): Boolean =
        reelsRepository.isDuplicateFileHash(fileHash)

    private fun currentUserReelProfile(): UserPublicProfile {
        val loaded = (myPublicProfile.value as? UiState.Success)?.data
        if (loaded != null) return loaded
        return UserPublicProfile(
            id = currentUserId,
            userId = currentUserId,
            nickname = currentUserGoogleName.ifBlank { "Dost" },
            uniqueId = "@${currentUserId.take(6).ifBlank { "user" }}",
            email = currentUserEmail
        )
    }

    fun publishReel(
        videoUrl: String,
        thumbnailUrl: String,
        caption: String,
        durationSeconds: Long,
        fileHash: String,
        hashtags: List<String> = emptyList(),
        category: String = "Sukoon",
        audience: String = "Sabhi ke liye",
        isAiGenerated: Boolean,
        copyrightConfirmed: Boolean,
        highQualityUpload: Boolean = false,
        hideLikeShareCounts: Boolean = false,
        hideId: Boolean = true,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val result = reelsRepository.publishReel(
                creatorProfile = currentUserReelProfile(),
                videoUrl = videoUrl,
                thumbnailUrl = thumbnailUrl,
                caption = caption,
                durationSeconds = durationSeconds,
                fileHash = fileHash,
                hashtags = hashtags,
                category = category,
                audience = audience,
                isAiGenerated = isAiGenerated,
                copyrightConfirmed = copyrightConfirmed,
                highQualityUpload = highQualityUpload,
                hideLikeShareCounts = hideLikeShareCounts,
                hideId = hideId
            )
            result.onSuccess {
                refreshMyReelUploadsQuota()
                _statusBannerMessage.value = "🎬 Reel successfully live ho gayi!"
            }.onFailure { err ->
                _statusBannerMessage.value = err.localizedMessage ?: "Reel upload fail ho gaya."
            }
            onResult(result)
        }
    }

    fun toggleReelLike(reel: ReelItem) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Reels like karne ke liye Google account se sign in karein."
            return
        }
        val reelId = reel.id
        if (reelId.isBlank()) return
        val wasLiked = reelId in _myLikedReelIds.value
        _myLikedReelIds.value = if (wasLiked) _myLikedReelIds.value - reelId else _myLikedReelIds.value + reelId
        viewModelScope.launch {
            reelsRepository.toggleReelLike(reelId)
                .onSuccess { nowLiked ->
                    _myLikedReelIds.value = if (nowLiked) _myLikedReelIds.value + reelId else _myLikedReelIds.value - reelId
                }
                .onFailure { err ->
                    _myLikedReelIds.value = if (wasLiked) _myLikedReelIds.value + reelId else _myLikedReelIds.value - reelId
                    _statusBannerMessage.value = err.localizedMessage ?: "Like update nahi ho saka."
                }
        }
    }

    fun postReelComment(reelId: String, text: String, hideId: Boolean = true, onDone: (Boolean) -> Unit = {}) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Comment karne ke liye Google account se sign in karein."
            onDone(false)
            return
        }
        viewModelScope.launch {
            reelsRepository.addReelComment(reelId, text, hideId, currentUserReelProfile())
                .onSuccess { onDone(true) }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Comment post nahi ho saka."
                    onDone(false)
                }
        }
    }

    fun reportReel(reelId: String, reason: String, note: String) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Report bhejne ke liye Google account se sign in karein."
            return
        }
        viewModelScope.launch {
            reelsRepository.reportReel(reelId, reason, note, currentUserReelProfile())
                .onSuccess { autoHidden ->
                    _statusBannerMessage.value = if (autoHidden) {
                        "🚩 Report submit! 3 reports ke baad yeh reel review ke liye hide kar di gayi hai."
                    } else {
                        "🚩 Report submit ho gayi. Shukriya!"
                    }
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Report submit nahi ho saki."
                }
        }
    }

    fun adminRestoreReel(reelId: String) {
        if (!isOwner) return
        viewModelScope.launch {
            reelsRepository.restoreReelForAdmin(reelId)
                .onSuccess { _statusBannerMessage.value = "✅ Reel restore karke wapas Live kar di gayi." }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Reel restore nahi ho saki."
                }
        }
    }

    fun adminDeleteReel(reelId: String) {
        if (!isOwner) return
        viewModelScope.launch {
            reelsRepository.deleteReelForAdminOrCreator(reelId)
                .onSuccess { _statusBannerMessage.value = "🗑️ Reel permanently delete kar di gayi." }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Reel delete nahi ho saki."
                }
        }
    }

    fun deleteOwnReel(reel: ReelItem, onDone: (Boolean) -> Unit = {}) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Reel delete karne ke liye Google account se sign in karein."
            onDone(false)
            return
        }
        val canDelete = currentUserId.isNotBlank() && reel.creatorId == currentUserId
        if (!canDelete) {
            _statusBannerMessage.value = "Aap sirf apni banayi hui Reel hi delete kar sakte hain."
            onDone(false)
            return
        }
        viewModelScope.launch {
            reelsRepository.deleteReelForAdminOrCreator(reel.id)
                .onSuccess {
                    _statusBannerMessage.value = "🗑️ Aapki Reel delete kar di gayi."
                    onDone(true)
                }
                .onFailure { err ->
                    _statusBannerMessage.value = err.localizedMessage ?: "Reel delete nahi ho saki."
                    onDone(false)
                }
        }
    }

    fun incrementReelShareCount(reelId: String) {
        if (reelId.isBlank()) return
        viewModelScope.launch {
            reelsRepository.incrementReelShareCount(reelId)
        }
    }

    fun shareReelToFriend(reel: ReelItem, chat: PrivateChat, onDone: (Boolean) -> Unit = {}) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Friend ko Reel bhejne ke liye Google account se sign in karein."
            onDone(false)
            return
        }
        val participants = chat.participantIds.ifEmpty {
            listOf(chat.user1Id, chat.user2Id).filter { it.isNotBlank() }
        }
        val captionSnippet = reel.caption.trim().take(120)
        val shareMessage = buildString {
            append("🎬 Reel by ${reel.creatorName.ifBlank { "Creator" }}")
            if (captionSnippet.isNotBlank()) append("\n\"$captionSnippet\"")
            if (reel.videoUrl.isNotBlank()) append("\n${reel.videoUrl}")
        }.take(950)
        sendPrivateMessage(
            chatId = chat.id,
            participantIds = participants,
            text = shareMessage,
            onSent = {
                incrementReelShareCount(reel.id)
                onDone(true)
            }
        )
    }

    fun toggleFollowCreatorFromReel(reel: ReelItem) {
        if (isGuestMode) {
            _statusBannerMessage.value = "Follow karne ke liye Google account se sign in karein."
            return
        }
        val creatorId = reel.creatorId.trim()
        if (creatorId.isBlank() || creatorId == currentUserId) return
        val (status, req) = connectionStateFor(creatorId)
        val pairId = repository.pairIdFor(currentUserId, creatorId)
        when (status) {
            ConnectionStatus.ACCEPTED -> unfollowOnly(pairId, creatorId)
            ConnectionStatus.PENDING_SENT -> declineOrCancelRequest(pairId)
            ConnectionStatus.PENDING_RECEIVED -> if (req != null) acceptFollowRequest(req)
            ConnectionStatus.NONE -> {
                viewModelScope.launch {
                    val fetched = repository.fetchUserPublicProfile(creatorId).getOrNull()
                    val targetProfile = fetched ?: UserPublicProfile(
                        id = creatorId,
                        userId = creatorId,
                        nickname = reel.creatorName.ifBlank { "Creator" },
                        uniqueId = reel.creatorUniqueId,
                        avatarIndex = reel.creatorAvatarIndex,
                        avatarBase64 = reel.creatorAvatarBase64
                    )
                    sendFollowRequest(targetProfile)
                }
            }
        }
    }

    private val _activeCallSession = MutableStateFlow<CallSession?>(null)
    val activeCallSession: StateFlow<CallSession?> = _activeCallSession.asStateFlow()

    private val _incomingCallSession = MutableStateFlow<CallSession?>(null)
    val incomingCallSession: StateFlow<CallSession?> = _incomingCallSession.asStateFlow()

    private val _callErrorMessage = MutableStateFlow<String?>(null)
    val callErrorMessage: StateFlow<String?> = _callErrorMessage.asStateFlow()

    fun clearCallError() {
        _callErrorMessage.value = null
    }

    fun reportCallError(message: String) {
        val text = message.trim().ifBlank { "Call error occurred." }
        _callErrorMessage.value = text
        _statusBannerMessage.value = text
    }

    private fun observeActiveCallSession(callId: String) {
        runCatching { activeCallListener?.remove() }
        activeCallListener = null
        val firestore = firestoreForMedia() ?: return
        activeCallListener = firestore.collection("calls").document(callId)
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null) {
                    val errText = error.localizedMessage ?: "Call session listener error."
                    _callErrorMessage.value = errText
                    _statusBannerMessage.value = errText
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (!snap.exists()) {
                    _activeCallSession.value = null
                    runCatching { activeCallListener?.remove() }
                    activeCallListener = null
                    return@addSnapshotListener
                }
                val latest = runCatching {
                    snap.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = snap.id)
                }.getOrNull() ?: return@addSnapshotListener
                if (latest.status == "ended" || latest.status == "rejected") {
                    appContext?.let { SukoonNotificationHelper.dismissIncomingCallNotification(it, callId) }
                    _activeCallSession.value = null
                    runCatching { activeCallListener?.remove() }
                    activeCallListener = null
                } else {
                    _activeCallSession.value = latest
                }
            }
    }

    fun startCall(chatId: String, receiverId: String, receiverName: String, receiverAvatarIndex: Long, callType: String) {
        if (isGuestMode) {
            val msg = "Call karne ke liye Google account se sign in karein."
            _statusBannerMessage.value = msg
            _callErrorMessage.value = msg
            return
        }
        val firestore = firestoreForMedia()
        if (firestore == null) {
            val msg = "Firestore unavailable — call start nahi ho saki."
            _statusBannerMessage.value = msg
            _callErrorMessage.value = msg
            return
        }
        val callId = UUID.randomUUID().toString()
        val profile = (myPublicProfile.value as? UiState.Success)?.data
        val nowMs = System.currentTimeMillis()
        val callerName = profile?.publicDisplayName()?.ifBlank { "Dost" } ?: "Dost"
        val callerAvatarIndex = profile?.avatarIndex ?: 0L
        val session = CallSession(
            id = callId,
            chatId = chatId,
            callerId = currentUserId,
            callerName = callerName,
            callerAvatarIndex = callerAvatarIndex,
            receiverId = receiverId,
            receiverName = receiverName,
            receiverAvatarIndex = receiverAvatarIndex,
            type = callType,
            callType = callType,
            status = "ringing",
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        _callErrorMessage.value = null
        _activeCallSession.value = session
        observeActiveCallSession(callId)

        // Write initial call_log message into chat history ("calling")
        val participantIds = listOf(currentUserId, receiverId).filter { it.isNotBlank() }.sorted()
        viewModelScope.launch {
            writeOrUpdateCallLogMessage(
                firestore = firestore,
                chatId = chatId,
                callId = callId,
                callType = callType,
                callerId = currentUserId,
                receiverId = receiverId,
                callerName = callerName,
                participantIds = participantIds,
                callStatus = "calling",
                isInitialCreate = true
            )
        }

        viewModelScope.launch {
            val payload = hashMapOf<String, Any>(
                "id" to callId,
                "chatId" to chatId,
                "callerId" to currentUserId,
                "callerName" to callerName,
                "callerAvatarIndex" to callerAvatarIndex,
                "receiverId" to receiverId,
                "receiverName" to receiverName,
                "receiverAvatarIndex" to receiverAvatarIndex,
                "type" to callType,
                "callType" to callType,
                "status" to "ringing",
                "createdAtMs" to nowMs,
                "updatedAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            runCatching {
                firestore.collection("calls").document(callId)
                    .set(payload, SetOptions.merge())
                    .await()
            }.onFailure { err ->
                runCatching { activeCallListener?.remove() }
                activeCallListener = null
                _activeCallSession.value = null
                val errText = err.localizedMessage ?: err.message ?: "Call start nahi ho saki."
                _statusBannerMessage.value = errText
                _callErrorMessage.value = errText
            }
        }
    }

    private suspend fun writeOrUpdateCallLogMessage(
        firestore: FirebaseFirestore,
        chatId: String,
        callId: String,
        callType: String,
        callerId: String,
        receiverId: String,
        callerName: String,
        participantIds: List<String>,
        callStatus: String,
        isInitialCreate: Boolean
    ) {
        if (chatId.isBlank() || callId.isBlank()) return
        val nowMs = System.currentTimeMillis()
        val label = if (callType.equals("video", ignoreCase = true)) "Video call" else "Voice call"
        val lastMsgPreview = if (callType.equals("video", ignoreCase = true)) "📹 Video call" else "📞 Voice call"
        val messagesCol = firestore.collection("private_chats").document(chatId).collection("messages")
        val callMsgRef = messagesCol.document("call_$callId")
        val authUid = FirebaseAuth.getInstance().currentUser?.uid ?: currentUserId

        val chatSnap = runCatching { firestore.collection("private_chats").document(chatId).get().await() }.getOrNull()
        val chatParticipants = (chatSnap?.get("participantIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
        val safeParticipants = chatParticipants.ifEmpty { participantIds.ifEmpty { listOf(callerId, receiverId).filter { it.isNotBlank() }.sorted() } }
        val chatOwners = (chatSnap?.get("ownerUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
        val ownerUids = (chatOwners + authUid + safeParticipants).filter { it.isNotBlank() }.distinct()
        val safeSenderId = callerId.ifBlank { currentUserId }
        val safeSenderName = callerName.ifBlank { "Dost" }

        if (isInitialCreate) {
            val fullPayload = mutableMapOf<String, Any>(
                "chatId" to chatId,
                "participantIds" to safeParticipants,
                "ownerUids" to ownerUids,
                "senderId" to safeSenderId,
                "senderName" to safeSenderName,
                "text" to label,
                "timestamp" to nowMs,
                "isSeen" to false,
                "seenAt" to 0L,
                "reaction" to "",
                "messageType" to "call_log",
                "type" to "call_log",
                "callType" to callType,
                "callerId" to callerId,
                "receiverId" to receiverId,
                "callStatus" to callStatus,
                "status" to callStatus,
                "createdAt" to FieldValue.serverTimestamp()
            )
            try {
                callMsgRef.set(fullPayload, SetOptions.merge()).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    val ruleSafePayload = mutableMapOf<String, Any>(
                        "chatId" to chatId,
                        "participantIds" to safeParticipants,
                        "ownerUids" to ownerUids,
                        "senderId" to safeSenderId,
                        "senderName" to safeSenderName,
                        "text" to label,
                        "timestamp" to nowMs,
                        "isSeen" to false,
                        "seenAt" to 0L,
                        "reaction" to "",
                        "messageType" to "story_reaction",
                        "storyId" to "call_log_${callType.lowercase()}_$callStatus",
                        "storyPreviewCaption" to callStatus,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    runCatching { callMsgRef.set(ruleSafePayload).await() }
                        .onFailure { Log.w(TAG, "Rule-safe call_log create warning: ${it.message}") }
                } else {
                    Log.w(TAG, "call_log create warning: ${e.message}")
                }
            }
            runCatching {
                firestore.collection("private_chats").document(chatId).set(
                    mapOf(
                        "lastMessage" to lastMsgPreview,
                        "lastSenderId" to safeSenderId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
        } else {
            try {
                callMsgRef.set(
                    mapOf(
                        "callStatus" to callStatus,
                        "status" to callStatus
                    ),
                    SetOptions.merge()
                ).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    val senderNow = currentUserId.ifBlank { safeSenderId }
                    val senderNameNow = effectiveProfile().publicDisplayName().ifBlank { safeSenderName }
                    val followUpRef = messagesCol.document("call_${callId}_$callStatus")
                    val followUpPayload = mutableMapOf<String, Any>(
                        "chatId" to chatId,
                        "participantIds" to safeParticipants,
                        "ownerUids" to ownerUids,
                        "senderId" to senderNow,
                        "senderName" to senderNameNow,
                        "text" to label,
                        "timestamp" to nowMs,
                        "isSeen" to false,
                        "seenAt" to 0L,
                        "reaction" to "",
                        "messageType" to "story_reaction",
                        "storyId" to "call_log_${callType.lowercase()}_$callStatus",
                        "storyPreviewCaption" to callStatus,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    runCatching { followUpRef.set(followUpPayload).await() }
                        .onFailure { Log.w(TAG, "Rule-safe call_log status write warning: ${it.message}") }
                } else {
                    Log.w(TAG, "call_log status update warning: ${e.message}")
                }
            }
        }
    }

    fun acceptIncomingCall(session: CallSession) {
        appContext?.let { SukoonNotificationHelper.dismissIncomingCallNotification(it, session.id) }
        _incomingCallSession.value = null
        val accepted = session.copy(status = "connected", updatedAtMs = System.currentTimeMillis())
        _activeCallSession.value = accepted
        observeActiveCallSession(session.id)
        viewModelScope.launch {
            val firestore = firestoreForMedia() ?: run {
                val msg = "Firestore unavailable — call accept nahi ho saki."
                _statusBannerMessage.value = msg
                _callErrorMessage.value = msg
                return@launch
            }
            runCatching {
                firestore.collection("calls").document(session.id)
                    .set(
                        mapOf(
                            "status" to "connected",
                            "updatedAtMs" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
                    .await()
            }.onFailure { err ->
                val errText = err.localizedMessage ?: err.message ?: "Call accept nahi ho saki."
                _statusBannerMessage.value = errText
                _callErrorMessage.value = errText
            }
            if (session.chatId.isNotBlank()) {
                writeOrUpdateCallLogMessage(
                    firestore = firestore,
                    chatId = session.chatId,
                    callId = session.id,
                    callType = session.effectiveCallType(),
                    callerId = session.callerId,
                    receiverId = session.receiverId,
                    callerName = session.callerName,
                    participantIds = listOf(session.callerId, session.receiverId).filter { it.isNotBlank() }.sorted(),
                    callStatus = "connected",
                    isInitialCreate = false
                )
            }
        }
    }

    fun declineIncomingCall(callId: String) {
        appContext?.let { SukoonNotificationHelper.dismissIncomingCallNotification(it, callId) }
        val priorIncoming = _incomingCallSession.value?.takeIf { it.id == callId }
        _incomingCallSession.value = null
        if (callId.isBlank()) return
        viewModelScope.launch {
            val firestore = firestoreForMedia() ?: return@launch
            runCatching {
                firestore.collection("calls").document(callId)
                    .set(
                        mapOf(
                            "status" to "ended",
                            "updatedAtMs" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
                    .await()
            }.onFailure { err ->
                val errText = err.localizedMessage ?: err.message ?: "Call decline update failed."
                _statusBannerMessage.value = errText
                _callErrorMessage.value = errText
            }
            val callDoc = runCatching { firestore.collection("calls").document(callId).get().await() }.getOrNull()
            val chatId = priorIncoming?.chatId?.takeIf { it.isNotBlank() } ?: callDoc?.getString("chatId").orEmpty()
            if (chatId.isNotBlank()) {
                val cType = priorIncoming?.effectiveCallType() ?: callDoc?.getString("callType") ?: callDoc?.getString("type") ?: "audio"
                val cId = priorIncoming?.callerId ?: callDoc?.getString("callerId").orEmpty()
                val rId = priorIncoming?.receiverId ?: callDoc?.getString("receiverId").orEmpty()
                val cName = priorIncoming?.callerName ?: callDoc?.getString("callerName").orEmpty()
                writeOrUpdateCallLogMessage(
                    firestore = firestore,
                    chatId = chatId,
                    callId = callId,
                    callType = cType,
                    callerId = cId,
                    receiverId = rId,
                    callerName = cName,
                    participantIds = listOf(cId, rId).filter { it.isNotBlank() }.sorted(),
                    callStatus = "missed",
                    isInitialCreate = false
                )
            }
        }
    }

    fun endCall(callId: String, remoteTriggered: Boolean = false) {
        appContext?.let { SukoonNotificationHelper.dismissIncomingCallNotification(it, callId) }
        val priorActive = _activeCallSession.value?.takeIf { it.id == callId }
        runCatching { activeCallListener?.remove() }
        activeCallListener = null
        _activeCallSession.value = null
        if (callId.isNotBlank()) {
            val endStatus = if (!remoteTriggered && priorActive?.status == "ringing") "missed" else "ended"
            viewModelScope.launch {
                val firestore = firestoreForMedia()
                if (firestore != null) {
                    runCatching {
                        firestore.collection("calls").document(callId)
                            .set(
                                mapOf(
                                    "status" to "ended",
                                    "updatedAtMs" to System.currentTimeMillis()
                                ),
                                SetOptions.merge()
                            )
                            .await()
                    }
                    val callDoc = runCatching { firestore.collection("calls").document(callId).get().await() }.getOrNull()
                    val chatId = priorActive?.chatId?.takeIf { it.isNotBlank() } ?: callDoc?.getString("chatId").orEmpty()
                    if (chatId.isNotBlank()) {
                        val cType = priorActive?.effectiveCallType() ?: callDoc?.getString("callType") ?: callDoc?.getString("type") ?: "audio"
                        val cId = priorActive?.callerId ?: callDoc?.getString("callerId").orEmpty()
                        val rId = priorActive?.receiverId ?: callDoc?.getString("receiverId").orEmpty()
                        val cName = priorActive?.callerName ?: callDoc?.getString("callerName").orEmpty()
                        writeOrUpdateCallLogMessage(
                            firestore = firestore,
                            chatId = chatId,
                            callId = callId,
                            callType = cType,
                            callerId = cId,
                            receiverId = rId,
                            callerName = cName,
                            participantIds = listOf(cId, rId).filter { it.isNotBlank() }.sorted(),
                            callStatus = endStatus,
                            isInitialCreate = false
                        )
                    }
                }
            }
        }
        if (remoteTriggered || callId.isBlank()) return
    }
}

