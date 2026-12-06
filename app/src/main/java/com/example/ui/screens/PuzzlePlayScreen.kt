package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.AudioSettingsState
import com.example.audio.LocalAtelierAudio
import com.example.audio.LocalAtelierVoice
import com.example.audio.PraiseBanner
import com.example.audio.PraiseCue
import com.example.data.model.PuzzleEngine
import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAtelierStrings
import com.example.ui.components.EmoticonPopupEvent
import com.example.ui.components.GameplayEmoticonOverlay
import com.example.ui.components.PuzzleBoardCanvas
import com.example.ui.components.VictoryCelebrationOverlay
import com.example.ui.components.formatDurationMmSs
import com.example.ui.theme.AmberStar
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.RubyHeart
import com.example.ui.theme.SapphireDeep
import com.example.ui.theme.WorldThemes
import com.example.ui.viewmodel.PuzzleSessionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Composable
fun PuzzlePlayScreen(
    session: PuzzleSessionState,
    profile: UserProfile,
    nowMs: Long,
    onTapTile: (Int) -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onBonusMove: () -> Unit,
    onRetry: () -> Unit,
    onNextLevel: (Int) -> Unit,
    onWatchAdForLife: (Int) -> Unit,
    onWatchAdForBonusMoves: () -> Unit = {},
    onOpenBuilder: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    nowMsFlow: StateFlow<Long>? = null,
    emoticonEvent: EmoticonPopupEvent? = null
) {
    BackHandler { onExit() }

    val audio = LocalAtelierAudio.current
    val audioSettings by (audio?.settings?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(AudioSettingsState()) })
    val christmasMode = audioSettings.christmasModeEnabled
    val voice = LocalAtelierVoice.current
    val langState = LocalAppLanguage.current
    val strings = LocalAtelierStrings.current
    var showTutorial by remember(session.level.levelNumber) {
        mutableStateOf(false)
    }
    var showVictoryDialog by remember(session.level.levelNumber, session.victorySummary == null) {
        mutableStateOf(false)
    }

    val liveBanner by (voice?.liveBanner?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<PraiseBanner?>(null) })

    DisposableEffect(session.level.levelNumber) {
        voice?.clearBanner()
        onDispose {
            voice?.clearBanner()
        }
    }

    val curPoweredTotal = session.cells.count { it.isPowered }
    var prevMovesUsed by remember(session.level.levelNumber) { mutableIntStateOf(session.movesUsed) }
    var prevSanctuaries by remember(session.level.levelNumber) { mutableIntStateOf(session.poweredSanctuaries) }
    var prevCrystals by remember(session.level.levelNumber) { mutableIntStateOf(session.poweredCrystals) }
    var prevPoweredTotal by remember(session.level.levelNumber) { mutableIntStateOf(curPoweredTotal) }
    var comboStreak by remember(session.level.levelNumber) { mutableIntStateOf(0) }

    LaunchedEffect(
        session.level.levelNumber,
        session.movesUsed,
        session.poweredSanctuaries,
        session.poweredCrystals,
        curPoweredTotal,
        session.victorySummary,
        session.isOutOfMoves
    ) {
        val advanced = session.movesUsed > prevMovesUsed
        val powerJump = curPoweredTotal - prevPoweredTotal
        if (advanced && session.victorySummary == null && !session.isOutOfMoves) {
            val madeProgress = session.poweredSanctuaries > prevSanctuaries ||
                session.poweredCrystals > prevCrystals ||
                powerJump >= 2
            comboStreak = if (madeProgress) comboStreak + 1 else 0

            when {
                session.poweredSanctuaries > prevSanctuaries -> {
                    val cue = when {
                        session.poweredSanctuaries >= 4 || comboStreak >= 4 -> PraiseCue.DIVINE
                        session.poweredSanctuaries == 3 || comboStreak == 3 -> PraiseCue.MAGNIFIQUE
                        session.poweredSanctuaries == 2 -> PraiseCue.SWEET
                        else -> PraiseCue.GOOD
                    }
                    audio?.playGain()
                    voice?.triggerBannerAndSpeak(
                        cue = cue,
                        language = langState.currentLanguage,
                        detailSubtitle = "${session.poweredSanctuaries}/${session.level.sanctuaryCount} ${strings.sanctuaries}"
                    )
                }
                session.poweredCrystals > prevCrystals -> {
                    audio?.playGain()
                    val cue = if (comboStreak >= 3) PraiseCue.MAGNIFIQUE else PraiseCue.SWEET
                    voice?.triggerBannerAndSpeak(
                        cue = cue,
                        language = langState.currentLanguage,
                        detailSubtitle = "+60 ${strings.ptsUnit}"
                    )
                }
                powerJump >= 3 -> {
                    val cue = when {
                        powerJump >= 9 -> PraiseCue.DIVINE
                        powerJump >= 6 || comboStreak >= 3 -> PraiseCue.MAGNIFIQUE
                        powerJump >= 4 -> PraiseCue.SWEET
                        else -> PraiseCue.GOOD
                    }
                    voice?.triggerBannerAndSpeak(
                        cue = cue,
                        language = langState.currentLanguage
                    )
                }
            }
        }
        prevMovesUsed = session.movesUsed
        prevSanctuaries = session.poweredSanctuaries
        prevCrystals = session.poweredCrystals
        prevPoweredTotal = curPoweredTotal
    }

    LaunchedEffect(session.victorySummary?.levelNumber) {
        val v = session.victorySummary ?: return@LaunchedEffect
        showVictoryDialog = false
        audio?.playVictory(v.isBossLevel)
        audio?.playFireworks()
        val winCue = when {
            v.isBossLevel -> PraiseCue.BOSS_CRUSHED
            v.stars >= 3 -> PraiseCue.LEGENDARY
            else -> PraiseCue.DIVINE
        }
        voice?.triggerBannerAndSpeak(
            cue = winCue,
            language = langState.currentLanguage,
            bypassCooldown = true,
            emitVisualBanner = false
        )
        delay(2600L)
        showVictoryDialog = true
    }

    LaunchedEffect(session.isDefeated) {
        if (session.isDefeated && session.victorySummary == null) {
            audio?.playError()
            voice?.triggerBannerAndSpeak(
                cue = PraiseCue.ALMOST,
                language = langState.currentLanguage,
                bypassCooldown = true,
                emitVisualBanner = false
            )
        }
    }

    LaunchedEffect(emoticonEvent?.id) {
        val evt = emoticonEvent ?: return@LaunchedEffect
        audio?.playEmoticonSfx(evt.tier)
    }

    val world = WorldCatalog.worldForNumber(session.level.worldNumber)
    val isBoss = session.level.isBossLevel
    val isFantastic = session.level.isFantasticLevel
    val worldTheme = remember(world.number, isBoss, isFantastic) {
        WorldThemes.themeFor(world.number, isBoss, isFantastic)
    }

    val victory = session.victorySummary

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompact = maxHeight < 680.dp || maxWidth < 360.dp
        val hPad = if (isCompact) 10.dp else 16.dp
        val vPad = if (isCompact) 6.dp else 12.dp
        val vGap = if (isCompact) 4.dp else 8.dp

        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(worldTheme.screenBgTop, worldTheme.screenBgBottom)
                        )
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = hPad, vertical = vPad),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    audio?.playClick()
                    onExit()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("puzzle_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                if (isBoss) {
                    Surface(
                        color = RubyHeart,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Whatshot, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.boss2xBanner,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Text(
                    text = "${strings.levelBtn(session.level.levelNumber)} • ${session.level.title}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${strings.worldXof100(world.number)} : ${world.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = {
                    audio?.playClick()
                    showTutorial = true
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = strings.howToPlayTitle)
            }
        }

        Spacer(modifier = Modifier.height(vGap))

        // Distinct World Atmosphere Strip (visually signals every world transition & Fantastic Mode)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = worldTheme.boardBgStart),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .border(
                    width = 1.5.dp,
                    color = worldTheme.boardBorder.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (isCompact) 5.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = world.imageRes),
                    contentDescription = world.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(if (isCompact) 34.dp else 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, worldTheme.boardBorder, RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when {
                                isBoss && isFantastic -> "${strings.fantasticBadge} • BOSS"
                                isFantastic -> strings.fantasticBadge
                                isBoss -> strings.boss2xBanner
                                else -> world.name
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = worldTheme.energyGlow,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = when {
                            isFantastic -> strings.fantasticModeHint
                            isBoss -> strings.ghostBossHint
                            else -> "${world.subtitle} • ${worldTheme.styleLabel}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = worldTheme.boardBorder.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "M${world.number}",
                        style = MaterialTheme.typography.labelMedium,
                        color = worldTheme.energyGlow,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(vGap))

        // Moves, Sanctuaries & Crystals Status Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .border(
                    width = 1.dp,
                    color = worldTheme.boardBorder.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (isCompact) 6.dp else 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${session.remainingMoves}",
                        style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        color = if (session.remainingMoves <= 2) RubyHeart else worldTheme.bannerAccent
                    )
                    Text(
                        text = strings.movesLeft,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${session.poweredSanctuaries}/${session.level.sanctuaryCount}",
                        style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        color = EmeraldBuilt
                    )
                    Text(
                        text = strings.sanctuaries,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (session.mandatoryCrystalsTotal > 0) {
                        Text(
                            text = "${session.mandatoryCrystalsLit}/${session.mandatoryCrystalsTotal}",
                            style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                            color = Color(0xFF00C2A8)
                        )
                        Text(
                            text = strings.mandatoryCrystalsLabel(session.mandatoryCrystalsLit, session.mandatoryCrystalsTotal),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (session.level.crystalCount > 0) {
                        Text(
                            text = "${session.poweredCrystals}/${session.level.crystalCount}",
                            style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                            color = GoldBurnished
                        )
                        Text(
                            text = strings.crystalsPlus60,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "3 ★",
                            style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                            color = AmberStar
                        )
                        Text(
                            text = if (isBoss) {
                                "${session.level.maxMoves}/${session.level.maxMoves}"
                            } else {
                                "≤ ${session.level.parMoves}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (session.hasTimeLimit) {
                    val lowTime = session.remainingTimeSeconds <= 30
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.testTag("fantastic_timer_badge")
                    ) {
                        Text(
                            text = formatDurationMmSs(session.remainingTimeSeconds * 1000L),
                            style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                            color = if (lowTime) RubyHeart else worldTheme.energyGlow,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.timeLeftLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (lowTime) RubyHeart else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(vGap))

        val isLevel1GuideActive = session.level.levelNumber == 1 &&
            session.victorySummary == null &&
            !session.isDefeated
        val guidedTileIndex = if (isLevel1GuideActive) {
            remember(session.level.gridSize, session.cells) {
                PuzzleEngine.nextGuidedTileIndex(session.level.gridSize, session.cells)
            }
        } else {
            null
        }
        val guidedTapsRemaining = if (guidedTileIndex != null) {
            val targetCell = session.cells.getOrNull(guidedTileIndex)
            if (targetCell != null) {
                PuzzleEngine.rotationsToMatch(targetCell.rotation, targetCell.solvedRotation, targetCell.type)
            } else {
                0
            }
        } else {
            0
        }

        if (guidedTileIndex != null && guidedTapsRemaining > 0) {
            Surface(
                color = GoldBright.copy(alpha = 0.18f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(bottom = 8.dp)
                    .border(1.5.dp, GoldBright, RoundedCornerShape(14.dp))
                    .testTag("level1_guide_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.TouchApp,
                        contentDescription = null,
                        tint = GoldBurnished,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.guideLevel1Title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = GoldBurnished
                        )
                        Text(
                            text = strings.guideTapTileLine(guidedTapsRemaining),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            PuzzleBoardCanvas(
                gridSize = session.level.gridSize,
                cells = session.cells,
                hapticsEnabled = profile.hapticsEnabled,
                lastHintedIndex = session.lastHintedIndex,
                worldTheme = worldTheme,
                guidedTileIndex = guidedTileIndex,
                onTileTap = { idx ->
                    audio?.playRotate()
                    onTapTile(idx)
                }
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = liveBanner != null && session.victorySummary == null,
                enter = fadeIn() + scaleIn(
                    initialScale = 0.62f,
                    animationSpec = spring(
                        dampingRatio = 0.50f,
                        stiffness = Spring.StiffnessMedium
                    )
                ),
                exit = fadeOut() + scaleOut(targetScale = 1.08f)
            ) {
                liveBanner?.let { banner ->
                    val badgeColors = when (banner.cue) {
                        PraiseCue.GOOD -> listOf(EmeraldBuilt, Color(0xFF0D9488))
                        PraiseCue.SWEET -> listOf(Color(0xFFEC4899), Color(0xFF9333EA))
                        PraiseCue.MAGNIFIQUE -> listOf(GoldBright, Color(0xFFD97706))
                        PraiseCue.DIVINE, PraiseCue.LEGENDARY -> listOf(Color(0xFF7C3AED), Color(0xFFEC4899))
                        PraiseCue.BOSS_CRUSHED -> listOf(RubyHeart, GoldBurnished)
                        PraiseCue.WONDER_BUILT -> listOf(EmeraldBuilt, GoldBurnished)
                        PraiseCue.ALMOST -> listOf(SapphireDeep, RubyHeart)
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .shadow(14.dp, RoundedCornerShape(24.dp))
                            .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                            .background(
                                brush = Brush.horizontalGradient(badgeColors),
                                shape = RoundedCornerShape(24.dp)
                            )
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (christmasMode) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = GoldBright,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = banner.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                if (christmasMode) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = GoldBright,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (banner.subtitle.isNotBlank()) {
                                Text(
                                    text = banner.subtitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.94f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (isCompact) 6.dp else 12.dp))

        if (!isCompact) {
            Text(
                text = strings.puzzleHintText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 460.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Action row: Undo (last 3 actions max), Hint, +4 Bonus Moves — NO Restart button!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    audio?.playClick()
                    onUndo()
                },
                enabled = session.undoStack.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("puzzle_undo_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("${strings.undoBtn} (${session.undoStack.size}/3)", maxLines = 1)
            }

            FilledTonalButton(
                onClick = {
                    if (profile.hints > 0L) audio?.playHint() else audio?.playClick()
                    onHint()
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("puzzle_hint_button")
            ) {
                Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = GoldBurnished, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.hintBtn(profile.hints), maxLines = 1)
            }

            FilledTonalButton(
                onClick = {
                    if (profile.bonusMoves > 0L) audio?.playHint() else audio?.playClick()
                    onBonusMove()
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("puzzle_bonus_moves_button")
            ) {
                Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("+4 (${profile.bonusMoves})", maxLines = 1)
            }
        }
        }

        // Gameplay Emoticon Popup Overlay (animated + distinct sound per performance tier)
        GameplayEmoticonOverlay(
            event = emoticonEvent,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (isCompact) 54.dp else 68.dp)
        )

        // Full-screen glitter paillettes + multi-burst fireworks reveal while solved board shines!
        VictoryCelebrationOverlay(
            visible = victory != null,
            isBoss = isBoss,
            christmasMode = christmasMode,
            modifier = Modifier.fillMaxSize()
        )

        if (victory != null && !showVictoryDialog && christmasMode) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 74.dp, start = 20.dp, end = 20.dp)
                    .shadow(16.dp, RoundedCornerShape(24.dp))
                    .border(2.dp, GoldBright, RoundedCornerShape(24.dp))
                    .background(
                        brush = Brush.horizontalGradient(listOf(RubyHeart, SapphireDeep, EmeraldBuilt)),
                        shape = RoundedCornerShape(24.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = GoldBright, modifier = Modifier.size(20.dp))
                    Text(
                        text = strings.christmasVictoryPill,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = GoldBright,
                        textAlign = TextAlign.Center
                    )
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = GoldBright, modifier = Modifier.size(20.dp))
                }
            }
        }
        }
    }

    if (showTutorial) {
        AlertDialog(
            onDismissRequest = { showTutorial = false },
            title = {
                Text(strings.howToPlayTitle, style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.howToPlayStep1, style = MaterialTheme.typography.bodyLarge)
                    Text(strings.howToPlayStep2, style = MaterialTheme.typography.bodyLarge)
                    Text(strings.howToPlayStep3, style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        audio?.playClick()
                        showTutorial = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.gotItBtn)
                }
            }
        )
    }

    if (victory != null && showVictoryDialog) {
        AlertDialog(
            onDismissRequest = {},
            icon = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (christmasMode) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    for (i in 1..3) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = if (i <= victory.stars) AmberStar else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    if (christmasMode) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = RubyHeart,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (victory.isBossLevel) strings.bossDefeatedTitle else strings.wonderLitTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    if (christmasMode) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = RubyHeart.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.border(1.dp, GoldBright.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        ) {
                            Text(
                                text = strings.christmasVictorySub,
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldBurnished,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ScoreLine(strings.rewardLevelLine(victory.levelNumber), "+${victory.basePoints} ${strings.ptsUnit}")
                    if (victory.efficiencyBonus > 0) {
                        ScoreLine(strings.efficiencyBonusLabel, "+${victory.efficiencyBonus} ${strings.ptsUnit}")
                    }
                    if (victory.crystalBonus > 0) {
                        ScoreLine(strings.crystalsLabel(victory.crystalsLit, victory.totalCrystals), "+${victory.crystalBonus} ${strings.ptsUnit}")
                    }
                    if (victory.monumentPassiveBonus > 0) {
                        ScoreLine(strings.monumentBonusLabel, "+${victory.monumentPassiveBonus} ${strings.ptsUnit}")
                    }
                    if (victory.diamondsEarned > 0L) {
                        ScoreLine(strings.diamondsEarnedLine(victory.diamondsEarned), "+${victory.diamondsEarned} 💎")
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.totalEarnedLabel, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "+${victory.totalPointsEarned} ${strings.ptsUnit}",
                                style = MaterialTheme.typography.titleLarge,
                                color = GoldBurnished,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (victory.levelNumber < WorldCatalog.TOTAL_LEVELS) {
                        Button(
                            onClick = {
                                audio?.playClick()
                                onNextLevel(victory.levelNumber + 1)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldBright,
                                contentColor = SapphireDeep
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("victory_next_level_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.levelBtn(victory.levelNumber + 1))
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            audio?.playClick()
                            onOpenBuilder()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.buildMonumentBtn)
                    }
                }
            }
        )
    }

    if (session.isDefeated && victory == null) {
        val effectiveNowMs = if (nowMsFlow != null) {
            val liveNow by nowMsFlow.collectAsStateWithLifecycle()
            liveNow
        } else {
            nowMs
        }
        val isUnlimited = profile.isUnlimitedLivesActive(effectiveNowMs)
        val effectiveLives = profile.effectiveLives(effectiveNowMs)
        val nextLifeMs = profile.nextLifeRemainingMs(effectiveNowMs)
        val canRetryDirectly = isUnlimited || effectiveLives > 0L
        AlertDialog(
            onDismissRequest = {},
            icon = {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = RubyHeart,
                    modifier = Modifier.size(40.dp)
                )
            },
            title = {
                Text(
                    text = when {
                        !canRetryDirectly -> strings.noLivesTitle
                        session.isOutOfTime -> strings.outOfTimeTitle
                        else -> strings.outOfMovesTitle
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = when {
                        isUnlimited -> strings.unlimitedActiveRetryMsg
                        effectiveLives > 0L -> strings.lostLifeRetryMsg(effectiveLives, formatDurationMmSs(nextLifeMs))
                        else -> strings.zeroLivesWaitAdMsg(formatDurationMmSs(nextLifeMs))
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canRetryDirectly) {
                        Button(
                            onClick = {
                                audio?.playClick()
                                onRetry()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("defeat_retry_button")
                        ) {
                            Text(strings.retryLevelBtn)
                        }
                    } else {
                        Button(
                            onClick = {
                                audio?.playClick()
                                onWatchAdForLife(session.level.levelNumber)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldBurnished,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("defeat_watch_ad_button")
                        ) {
                            Text(strings.watchAd10sLifeBtn)
                        }
                    }
                    if (!session.isOutOfTime) {
                        if (profile.bonusMoves > 0L) {
                            OutlinedButton(
                                onClick = {
                                    audio?.playHint()
                                    onBonusMove()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.use4MovesBtn(profile.bonusMoves))
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    audio?.playClick()
                                    onWatchAdForBonusMoves()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("defeat_watch_ad_moves_button")
                            ) {
                                Icon(Icons.Filled.PlayCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.watchAd10sMovesBtn)
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            audio?.playClick()
                            onExit()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.exitToMapBtn)
                    }
                }
            }
        )
    }
}

@Composable
private fun ScoreLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleMedium, color = EmeraldBuilt)
    }
}
