package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.ScrollApplication
import com.example.data.ScrollRepository
import com.example.leaderboard.ApiErrorCode
import com.example.leaderboard.ApiResult
import com.example.leaderboard.LastWeekWinners
import com.example.leaderboard.LeaderboardBoard
import com.example.leaderboard.LeaderboardLoadState
import com.example.leaderboard.LeaderboardRepository
import com.example.leaderboard.LeaderboardRow
import com.example.leaderboard.SupabaseConfig
import com.example.ui.components.BrainMascot
import com.example.ui.components.MascotMood
import com.example.ui.components.WeeklyResultsCard
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.DeepAmberBrown
import com.example.ui.theme.GlassStrokeMedium
import com.example.ui.theme.GlassStrokeSoft
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LeaderboardMagenta
import com.example.ui.theme.LeaderboardPlum
import com.example.ui.theme.OnGoldDark
import com.example.ui.theme.PodiumChipBlue
import com.example.ui.theme.PodiumChipGold
import com.example.ui.theme.PodiumChipGreen
import com.example.ui.theme.PodiumChipLilac
import com.example.ui.theme.PodiumChipYellow
import com.example.ui.theme.ScrolyCard
import com.example.ui.theme.ScrolyOutlinedButton
import com.example.ui.theme.ScrolyPrimaryButton
import com.example.ui.theme.ScrolyStatusPill
import com.example.ui.theme.ScrolyTextStyles
import com.example.ui.theme.TextPureWhite
import com.example.ui.theme.TextSecondaryWarm
import com.example.ui.theme.TextWarmGrey
import com.example.ui.theme.TextWarmWhite
import com.example.ui.theme.WarmCardSubtle
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmCream
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

private data class PodiumSlotSpec(
    val rank: Int,
    val barHeight: Dp,
    val chipColor: Color
)

private val PODIUM_SLOTS = listOf(
    PodiumSlotSpec(rank = 4, barHeight = 72.dp, chipColor = PodiumChipLilac),
    PodiumSlotSpec(rank = 2, barHeight = 108.dp, chipColor = PodiumChipBlue),
    PodiumSlotSpec(rank = 1, barHeight = 134.dp, chipColor = PodiumChipGold),
    PodiumSlotSpec(rank = 3, barHeight = 88.dp, chipColor = PodiumChipGreen),
    PodiumSlotSpec(rank = 5, barHeight = 58.dp, chipColor = PodiumChipYellow)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BattleLeaderboardContent(
    repository: ScrollRepository
) {
    val context = LocalContext.current
    val app = context.applicationContext as ScrollApplication
    val leaderboardRepo = app.leaderboardRepository
    val syncManager = app.leaderboardSyncManager
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val leaderboardJoined by repository.preferencesManager.leaderboardJoinedFlow.collectAsState(initial = false)
    val userName by repository.preferencesManager.userNameFlow.collectAsState(initial = "")
    val rejoinBlockedUntilSec by repository.preferencesManager.leaderboardRejoinBlockedUntilEpochSecFlow.collectAsState(initial = 0L)
    val dismissedResultsWeekStart by repository.preferencesManager.dismissedResultsWeekStartFlow.collectAsState(initial = "")

    var selectedBoard by remember { mutableStateOf(LeaderboardBoard.DOOMSCROLLER) }
    var podiumState by remember { mutableStateOf(LeaderboardLoadState(isLoading = true)) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    var lastWeekWinners by remember { mutableStateOf<LastWeekWinners?>(null) }
    var nowEpochSec by remember { mutableStateOf(System.currentTimeMillis() / 1000L) }

    var showFullSheet by remember { mutableStateOf(false) }
    var sheetBoard by remember { mutableStateOf(LeaderboardBoard.DOOMSCROLLER) }
    var sheetState by remember { mutableStateOf(LeaderboardLoadState()) }

    val countdownText = rememberIstWeekCountdown()

    LaunchedEffect(rejoinBlockedUntilSec) {
        nowEpochSec = System.currentTimeMillis() / 1000L
        while (rejoinBlockedUntilSec > nowEpochSec) {
            delay(30_000L)
            nowEpochSec = System.currentTimeMillis() / 1000L
        }
    }

    LaunchedEffect(leaderboardJoined) {
        val cachedWinners = leaderboardRepo.getCachedLastWeekWinners()
        if (cachedWinners != null) {
            lastWeekWinners = cachedWinners
        }
        if (!leaderboardJoined) {
            lastWeekWinners = null
            return@LaunchedEffect
        }
        val fetchedWinners = leaderboardRepo.fetchLastWeekWinners()
        if (fetchedWinners != null) {
            lastWeekWinners = fetchedWinners
        }
    }

    suspend fun refreshPodium(board: LeaderboardBoard, uploadFirst: Boolean, showSpinnerIfEmpty: Boolean) {
        val cached = leaderboardRepo.getCachedTop5(board)
        if (cached != null) {
            podiumState = podiumState.copy(
                rows = cached.rows,
                isLoading = false,
                lastUpdatedMs = cached.fetchedAtMs
            )
        } else if (showSpinnerIfEmpty) {
            podiumState = podiumState.copy(isLoading = true, errorMessage = null)
        }

        if (!leaderboardJoined) {
            podiumState = podiumState.copy(
                rows = cached?.rows.orEmpty(),
                isLoading = false,
                isOffline = false,
                errorMessage = null
            )
            return
        }

        if (uploadFirst) {
            syncManager.syncBeforeLeaderboardOpen()
        }

        val (snapshot, result) = leaderboardRepo.fetchTop5(board)
        podiumState = when (result) {
            is ApiResult.Success -> LeaderboardLoadState(
                rows = result.data.rows,
                isLoading = false,
                isOffline = false,
                errorMessage = null,
                lastUpdatedMs = result.data.fetchedAtMs
            )
            is ApiResult.Error -> {
                val fallbackRows = snapshot?.rows ?: podiumState.rows
                LeaderboardLoadState(
                    rows = fallbackRows,
                    isLoading = false,
                    isOffline = result.code == ApiErrorCode.NETWORK,
                    errorMessage = if (fallbackRows.isEmpty()) result.message else null,
                    lastUpdatedMs = snapshot?.fetchedAtMs ?: podiumState.lastUpdatedMs
                )
            }
        }
    }

    suspend fun loadFullBoard(board: LeaderboardBoard, forceRefresh: Boolean) {
        sheetState = sheetState.copy(isLoading = true, errorMessage = null)
        val (snapshot, result) = leaderboardRepo.fetchFull50(board, forceRefresh = forceRefresh)
        sheetState = when (result) {
            is ApiResult.Success -> LeaderboardLoadState(
                rows = result.data.rows,
                isLoading = false,
                isOffline = false,
                errorMessage = null,
                lastUpdatedMs = result.data.fetchedAtMs
            )
            is ApiResult.Error -> {
                val fallbackRows = snapshot?.rows.orEmpty()
                LeaderboardLoadState(
                    rows = fallbackRows,
                    isLoading = false,
                    isOffline = result.code == ApiErrorCode.NETWORK,
                    errorMessage = if (fallbackRows.isEmpty()) result.message else null,
                    lastUpdatedMs = snapshot?.fetchedAtMs ?: 0L
                )
            }
        }
    }

    // Active-only polling (every 60s while Battle tab is open and lifecycle RESUMED)
    LaunchedEffect(selectedBoard, leaderboardJoined, lifecycleOwner) {
        var firstPass = true
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                refreshPodium(
                    board = selectedBoard,
                    uploadFirst = firstPass,
                    showSpinnerIfEmpty = firstPass
                )
                firstPass = false
                if (!leaderboardJoined || !SupabaseConfig.isConfigured) break
                delay(60_000L)
            }
        }
    }

    val pullState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = isPullRefreshing,
        onRefresh = {
            scope.launch {
                isPullRefreshing = true
                refreshPodium(
                    board = selectedBoard,
                    uploadFirst = true,
                    showSpinnerIfEmpty = false
                )
                isPullRefreshing = false
            }
        },
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isPullRefreshing,
                containerColor = WarmCardSurface,
                color = GoldPrimary,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val visibleWinners = lastWeekWinners?.takeIf {
                    leaderboardJoined &&
                        it.doomscroller != null &&
                        dismissedResultsWeekStart != it.weekStart
                }
                if (visibleWinners != null) {
                    WeeklyResultsCard(
                        winners = visibleWinners,
                        onDismiss = {
                            scope.launch {
                                repository.preferencesManager.setDismissedResultsWeekStart(visibleWinners.weekStart)
                            }
                        }
                    )
                }

                if (!leaderboardJoined) {
                    JoinLeaderboardCard(
                        suggestedName = userName,
                        blockedUntilEpochSec = rejoinBlockedUntilSec,
                        nowEpochSec = nowEpochSec,
                        onJoinSuccess = {
                            scope.launch {
                                refreshPodium(
                                    board = selectedBoard,
                                    uploadFirst = false,
                                    showSpinnerIfEmpty = true
                                )
                            }
                        },
                        onJoinRequest = { nickname ->
                            leaderboardRepo.joinLeaderboard(nickname, syncManager)
                        }
                    )
                }

                // Segmented Board Toggle: Doomscroller 🔥 (default) vs Champion 🏆
                BoardSegmentedToggle(
                    selectedBoard = selectedBoard,
                    onSelectBoard = { board ->
                        selectedBoard = board
                    }
                )

                // Purple-Magenta Weekly Podium Card (reused visual style)
                WeeklyPodiumCard(
                    board = selectedBoard,
                    loadState = podiumState,
                    isJoined = leaderboardJoined,
                    countdownText = countdownText,
                    onRetry = {
                        scope.launch {
                            refreshPodium(
                                board = selectedBoard,
                                uploadFirst = true,
                                showSpinnerIfEmpty = true
                            )
                        }
                    },
                    onOpenFullList = {
                        if (leaderboardJoined) {
                            sheetBoard = selectedBoard
                            showFullSheet = true
                            scope.launch {
                                loadFullBoard(selectedBoard, forceRefresh = false)
                            }
                        }
                    }
                )

                if (leaderboardJoined) {
                    Text(
                        text = "Tap the podium card to view the top 50 rankings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextWarmGrey,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    if (showFullSheet) {
        val modalSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFullSheet = false },
            sheetState = modalSheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = WarmCardSurface,
            contentColor = TextWarmWhite
        ) {
            FullLeaderboardSheetContent(
                selectedBoard = sheetBoard,
                loadState = sheetState,
                countdownText = countdownText,
                onSelectBoard = { nextBoard ->
                    sheetBoard = nextBoard
                    scope.launch {
                        loadFullBoard(nextBoard, forceRefresh = false)
                    }
                },
                onRetry = {
                    scope.launch {
                        loadFullBoard(sheetBoard, forceRefresh = true)
                    }
                }
            )
        }
    }
}

@Composable
private fun JoinLeaderboardCard(
    suggestedName: String,
    blockedUntilEpochSec: Long,
    nowEpochSec: Long,
    onJoinRequest: suspend (String) -> ApiResult<String>,
    onJoinSuccess: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val initialDraft = remember(suggestedName) {
        if (LeaderboardRepository.isDefaultPlaceholderName(suggestedName)) ""
        else suggestedName.trim().take(16)
    }
    var nickname by remember(initialDraft) { mutableStateOf(initialDraft) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val isRejoinBlocked = blockedUntilEpochSec > nowEpochSec
    val remainingBlockText = if (isRejoinBlocked) {
        formatRemainingBlockDuration(blockedUntilEpochSec - nowEpochSec)
    } else {
        ""
    }

    ScrolyCard(
        cornerRadius = 26.dp,
        borderColor = GoldPrimary.copy(alpha = 0.35f),
        contentPadding = PaddingValues(18.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrainMascot(
                mood = MascotMood.HAPPY,
                size = 52.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Join the weekly leaderboard",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPureWhite
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Pick a nickname (2–16 chars, letters, numbers, space or _).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryWarm
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = nickname,
            onValueChange = { next ->
                if (next.length <= 16) {
                    nickname = next
                    errorText = null
                }
            },
            label = { Text("Nickname") },
            placeholder = { Text("e.g. FocusNinja") },
            singleLine = true,
            enabled = !isSubmitting && !isRejoinBlocked,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = GoldPrimary,
                unfocusedBorderColor = GlassStrokeMedium,
                focusedLabelColor = GoldPrimary,
                unfocusedLabelColor = TextWarmGrey,
                focusedTextColor = TextWarmWhite,
                unfocusedTextColor = TextWarmWhite,
                focusedContainerColor = WarmCardSubtle,
                unfocusedContainerColor = WarmCardSubtle
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("join_leaderboard_nickname_input")
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Only your nickname and weekly reel counts are shared.",
            style = MaterialTheme.typography.labelSmall,
            color = TextWarmGrey
        )

        if (isRejoinBlocked) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(GoldPrimary.copy(alpha = 0.14f))
                    .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Wait for next week's battle 🕒",
                    style = MaterialTheme.typography.titleSmall,
                    color = GoldPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "You can rejoin on Monday 12:00 AM • $remainingBlockText",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondaryWarm
                )
            }
        } else if (errorText != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorText!!,
                style = MaterialTheme.typography.bodySmall,
                color = DangerCrimson
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        ScrolyPrimaryButton(
            text = when {
                isRejoinBlocked -> "Wait for next week's battle 🕒"
                isSubmitting -> "Joining..."
                else -> "Join"
            },
            icon = Icons.Rounded.EmojiEvents,
            enabled = !isSubmitting && !isRejoinBlocked,
            onClick = {
                val localError = LeaderboardRepository.validateNickname(nickname)
                if (localError != null) {
                    errorText = localError
                    return@ScrolyPrimaryButton
                }
                isSubmitting = true
                errorText = null
                scope.launch {
                    when (val res = onJoinRequest(nickname)) {
                        is ApiResult.Success -> {
                            isSubmitting = false
                            onJoinSuccess()
                        }
                        is ApiResult.Error -> {
                            isSubmitting = false
                            if (res.code != ApiErrorCode.REJOIN_BLOCKED) {
                                errorText = res.message
                            }
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("join_leaderboard_button")
        )
    }
}

@Composable
private fun BoardSegmentedToggle(
    selectedBoard: LeaderboardBoard,
    onSelectBoard: (LeaderboardBoard) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(WarmCardSurface)
            .border(1.dp, GlassStrokeSoft, CircleShape)
            .padding(4.dp)
    ) {
        val options = listOf(
            LeaderboardBoard.DOOMSCROLLER to "Doomscroller 🔥",
            LeaderboardBoard.CHAMPION to "Champion 🏆"
        )
        options.forEach { (board, label) ->
            val active = selectedBoard == board
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (active) GoldPrimary else Color.Transparent)
                    .testTag("board_toggle_${board.rpcValue}")
                    .clickable { onSelectBoard(board) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) OnGoldDark else TextWarmGrey,
                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WeeklyPodiumCard(
    board: LeaderboardBoard,
    loadState: LeaderboardLoadState,
    isJoined: Boolean,
    countdownText: String,
    onRetry: () -> Unit,
    onOpenFullList: () -> Unit
) {
    val myRow = remember(loadState.rows) { loadState.rows.firstOrNull { it.isMe } }
    val rankPillText = when {
        !isJoined -> "Not joined"
        myRow != null -> "You #${myRow.rank}"
        else -> "Unranked"
    }
    val subtitleText = if (board == LeaderboardBoard.CHAMPION) {
        "Fewest reels wins"
    } else {
        "Most reels this week"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(LeaderboardPlum, LeaderboardMagenta)))
            .border(1.dp, GlassStrokeMedium, RoundedCornerShape(28.dp))
            .testTag("weekly_podium_card")
            .clickable(enabled = isJoined) { onOpenFullList() }
            .padding(18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Weekly podium 👑",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPureWhite
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryWarm
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    ScrolyStatusPill(
                        text = rankPillText,
                        color = GoldPrimary,
                        backgroundColor = Color.Black.copy(alpha = 0.35f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmCream
                    )
                }
            }

            if (loadState.isOffline) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.32f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = WarmCream,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Offline • showing last data",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmCream
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            when {
                loadState.isLoading && loadState.rows.isEmpty() -> {
                    PodiumLoadingPlaceholder()
                }
                loadState.errorMessage != null && loadState.rows.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = loadState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarmCream,
                            textAlign = TextAlign.Center
                        )
                        ScrolyOutlinedButton(
                            text = "Retry",
                            icon = Icons.Rounded.Refresh,
                            accentColor = GoldPrimary,
                            onClick = onRetry
                        )
                    }
                }
                loadState.rows.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isJoined) "Be the first this week 👑" else "Join above to enter this week's podium 👑",
                            style = MaterialTheme.typography.titleMedium,
                            color = WarmCream,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
                    val podiumRows = remember(loadState.rows) {
                        loadState.rows.filter { it.rank in 1..5 }
                    }
                    val brainLevelByTotal = remember(podiumRows) {
                        podiumBrainLevelMap(podiumRows)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        PODIUM_SLOTS.forEach { slot ->
                            val row = loadState.rows.firstOrNull { it.rank == slot.rank }
                            val isPopulated = row != null
                            val isUser = row?.isMe == true
                            val level = if (row != null) (brainLevelByTotal[row.total] ?: 3) else 3
                            val iconSize = if (slot.rank == 1) 52.dp else 40.dp

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Image(
                                    painter = painterResource(id = stillBrainDrawableForLevel(level)),
                                    contentDescription = if (row != null) "${row.displayName} brain level $level" else "Empty podium slot",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(iconSize)
                                        .alpha(if (isPopulated) 1f else 0.32f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(slot.barHeight)
                                        .clip(
                                            RoundedCornerShape(
                                                topStart = 14.dp,
                                                topEnd = 14.dp,
                                                bottomStart = 8.dp,
                                                bottomEnd = 8.dp
                                            )
                                        )
                                        .background(
                                            if (isUser) {
                                                Brush.verticalGradient(listOf(GoldPrimary, AmberGlow))
                                            } else {
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color.White.copy(alpha = if (isPopulated) 0.24f else 0.10f),
                                                        Color.White.copy(alpha = if (isPopulated) 0.08f else 0.03f)
                                                    )
                                                )
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (isUser) WarmCream else GlassStrokeSoft,
                                            RoundedCornerShape(
                                                topStart = 14.dp,
                                                topEnd = 14.dp,
                                                bottomStart = 8.dp,
                                                bottomEnd = 8.dp
                                            )
                                        )
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "#${slot.rank}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isUser) DeepAmberBrown else WarmCream,
                                            fontWeight = FontWeight.Black
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = row?.total?.toString() ?: "—",
                                            style = ScrolyTextStyles.tabularNumberMedium.copy(fontSize = 15.sp),
                                            color = if (isUser) OnGoldDark else TextPureWhite,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (isPopulated) slot.chipColor else Color.White.copy(alpha = 0.14f)
                                        )
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = row?.displayName?.take(9) ?: "—",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = if (isPopulated) OnGoldDark else WarmCream,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodiumLoadingPlaceholder() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        PODIUM_SLOTS.forEach { slot ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(if (slot.rank == 1) 46.dp else 36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(slot.barHeight)
                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                )
            }
        }
    }
}

@Composable
private fun FullLeaderboardSheetContent(
    selectedBoard: LeaderboardBoard,
    loadState: LeaderboardLoadState,
    countdownText: String,
    onSelectBoard: (LeaderboardBoard) -> Unit,
    onRetry: () -> Unit
) {
    val top50Rows = remember(loadState.rows) { loadState.rows.filter { it.rank <= 50 } }
    val pinnedOutsideMe = remember(loadState.rows) { loadState.rows.firstOrNull { it.isMe && it.rank > 50 } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Weekly standings 👑",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPureWhite
                )
                Text(
                    text = if (selectedBoard == LeaderboardBoard.CHAMPION) {
                        "Champion • Fewest reels wins"
                    } else {
                        "Doomscroller • Most reels this week"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextWarmGrey
                )
            }
            Text(
                text = countdownText,
                style = MaterialTheme.typography.labelMedium,
                color = GoldPrimary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        BoardSegmentedToggle(
            selectedBoard = selectedBoard,
            onSelectBoard = onSelectBoard
        )

        if (loadState.isOffline) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Offline • showing last cached rankings",
                style = MaterialTheme.typography.labelSmall,
                color = WarmCream
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            loadState.isLoading && loadState.rows.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = GoldPrimary)
                }
            }
            loadState.errorMessage != null && loadState.rows.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = loadState.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryWarm,
                        textAlign = TextAlign.Center
                    )
                    ScrolyOutlinedButton(
                        text = "Retry",
                        icon = Icons.Rounded.Refresh,
                        accentColor = GoldPrimary,
                        onClick = onRetry
                    )
                }
            }
            top50Rows.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Be the first this week 👑",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextSecondaryWarm
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(top50Rows, key = { "${selectedBoard.rpcValue}_${it.rank}_${it.displayName}" }) { row ->
                        LeaderboardListRowItem(row = row)
                    }
                }
            }
        }

        if (pinnedOutsideMe != null) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = GlassStrokeSoft)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(GoldPrimary.copy(alpha = 0.22f))
                    .border(1.2.dp, GoldPrimary, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "You • #${pinnedOutsideMe.rank} • ${pinnedOutsideMe.total}",
                    style = MaterialTheme.typography.titleSmall,
                    color = GoldPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${pinnedOutsideMe.total} reels",
                    style = ScrolyTextStyles.tabularNumberMedium,
                    color = GoldPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun LeaderboardListRowItem(row: LeaderboardRow) {
    val bgColor = if (row.isMe) GoldPrimary.copy(alpha = 0.20f) else WarmCardSubtle
    val borderColor = if (row.isMe) GoldPrimary else GlassStrokeSoft

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = "#${row.rank}",
                style = ScrolyTextStyles.tabularNumberMedium,
                color = if (row.isMe) GoldPrimary else TextWarmGrey,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = if (row.isMe) "${row.displayName} (You)" else row.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = if (row.isMe) GoldPrimary else TextWarmWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "${row.total} reels",
            style = ScrolyTextStyles.tabularNumberMedium,
            color = if (row.isMe) GoldPrimary else TextPureWhite,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun rememberIstWeekCountdown(): String {
    var text by remember { mutableStateOf(computeIstWeekCountdown()) }
    LaunchedEffect(Unit) {
        while (true) {
            text = computeIstWeekCountdown()
            delay(30_000L)
        }
    }
    return text
}

private fun computeIstWeekCountdown(): String {
    val tz = TimeZone.getTimeZone("Asia/Kolkata")
    val now = Calendar.getInstance(tz)
    val nextMonday = Calendar.getInstance(tz).apply {
        timeInMillis = now.timeInMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        // Advance day-by-day until strictly in the future and dayOfWeek == MONDAY
        do {
            add(Calendar.DAY_OF_MONTH, 1)
        } while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY)
    }
    val diffMs = (nextMonday.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
    val totalMinutes = diffMs / 60_000L
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L
    return if (days > 0) "${days}d ${hours}h left" else "${hours}h ${minutes}m left"
}

private fun formatRemainingBlockDuration(remainingSeconds: Long): String {
    val clamped = remainingSeconds.coerceAtLeast(0L)
    val totalMinutes = clamped / 60L
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L
    return when {
        days > 0 -> "${days}d ${hours}h left"
        hours > 0 -> "${hours}h ${minutes}m left"
        else -> "${minutes.coerceAtLeast(1)}m left"
    }
}

private fun podiumBrainLevelMap(podiumRows: List<LeaderboardRow>): Map<Int, Int> {
    val distinctTotals = podiumRows.map { it.total }.distinct().sorted()
    val n = distinctTotals.size
    if (n == 0) return emptyMap()
    if (n == 1) return mapOf(distinctTotals[0] to 3)
    return distinctTotals.mapIndexed { index, total ->
        val level = (1 + ((index * 4f) / (n - 1)).roundToInt()).coerceIn(1, 5)
        total to level
    }.toMap()
}

private fun stillBrainDrawableForLevel(level: Int): Int = when (level.coerceIn(1, 5)) {
    1 -> R.drawable.brain_still_1
    2 -> R.drawable.brain_still_2
    3 -> R.drawable.brain_still_3
    4 -> R.drawable.brain_still_4
    else -> R.drawable.brain_still_5
}
