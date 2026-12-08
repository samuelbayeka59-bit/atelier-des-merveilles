package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.ui.theme.GoldBright
import com.example.ui.theme.SapphireDeep

/**
 * Curated bank of 20 rotating wellness, memory, and focus quotes shown on startup.
 */
object SplashQuotes {
    val phrasesFr: List<String> = listOf(
        "Jouez 30 minutes par jour pour apaiser votre esprit et profiter d'un sommeil plus profond.",
        "Chaque sanctuaire illuminé stimule votre mémoire spatiale et entraîne votre concentration.",
        "Une pause de 15 à 30 minutes dans l'Atelier aide à réduire le stress de la journée.",
        "Prenez le temps d'observer tout le plateau avant votre premier coup : la patience est votre alliée.",
        "Entretenir sa logique chaque matin garde l'esprit vif, alerte et serein à tout âge.",
        "Respirez calmement, reliez la lumière dorée et offrez à votre cerveau un moment d'évasion.",
        "Un petit défi logique le soir prépare doucement votre esprit à une nuit paisible.",
        "Chaque énigme résolue renforce votre attention aux détails et votre clarté mentale.",
        "Il n'y a pas de précipitation : savourez chaque connexion comme une œuvre d'art.",
        "Stimuler sa réflexion 20 minutes par jour aide à préserver une excellente agilité d'esprit.",
        "Les meilleurs architectes voient le chemin complet avant même de pivoter la première pierre.",
        "Déconnectez du bruit quotidien et laissez la lumière des merveilles réorganiser vos pensées.",
        "Même un labyrinthe complexe s'éclaire pas à pas lorsqu'on garde son sang-froid.",
        "Faites travailler votre intuition et votre logique en harmonie pour bâtir des merveilles éternelles.",
        "Quelques énigmes avant de dormir remplacent le défilement par une satisfaction apaisante.",
        "Votre progression reste précieusement gardée : reprenez votre partie exactement là où vous étiez.",
        "Entraîner son sens de l'observation aujourd'hui rend chaque problème de demain plus simple.",
        "Accordez-vous ce rituel calme : clarté d'esprit, créativité et sérénité à chaque niveau.",
        "Chaque tour sur le plateau est une petite victoire pour votre mémoire et votre concentration.",
        "Prenez soin de votre esprit comme d'un temple précieux : nourrissez-le de beaux défis."
    )

    fun phraseAt(index: Int, language: AppLanguage = AppLanguage.FR): String {
        val safeIdx = ((index % phrasesFr.size) + phrasesFr.size) % phrasesFr.size
        if (language == AppLanguage.FR) {
            return phrasesFr[safeIdx]
        }
        return when (language) {
            AppLanguage.EN -> phrasesEn[safeIdx]
            AppLanguage.ES -> phrasesEs[safeIdx]
            AppLanguage.PT -> phrasesPt[safeIdx]
            AppLanguage.DE -> phrasesDe[safeIdx]
            else -> phrasesFr[safeIdx]
        }
    }

    fun nextQuoteIndex(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getInt(KEY_NEXT_INDEX, 0).coerceIn(0, phrasesFr.lastIndex)
        val next = (current + 1) % phrasesFr.size
        prefs.edit().putInt(KEY_NEXT_INDEX, next).apply()
        return current
    }

    private val phrasesEn: List<String> = listOf(
        "Play 30 minutes a day to calm your mind and enjoy deeper, more restful sleep.",
        "Every illuminated sanctuary sharpens your spatial memory and trains your focus.",
        "A peaceful 20-minute puzzle break helps melt away the stress of a busy day.",
        "Scan the entire board before your first move — calm patience is your greatest skill.",
        "Practicing logic every morning keeps your mind agile, bright, and sharp at every age.",
        "Breathe deeply, guide the golden beam, and gift your brain a serene creative escape.",
        "A few mindful puzzles in the evening gently prepare your thoughts for a quiet night.",
        "Each riddle solved strengthens your eye for detail and your mental clarity.",
        "There is no rush — enjoy shaping every golden pathway like a masterwork.",
        "Twenty minutes of daily brain training helps keep your thinking quick and resilient.",
        "Great architects picture the full path before rotating the very first stone tile.",
        "Step away from daily noise and let ancient wonders restore calm order to your thoughts.",
        "Even the deepest labyrinth reveals its secret path one thoughtful turn at a time.",
        "Blend intuition and pure logic to raise timeless monuments across enchanted realms.",
        "A calm puzzle before bedtime swaps restless scrolling for peaceful satisfaction.",
        "Your active board is always preserved — pick up right where you paused anytime.",
        "Training observation today makes tomorrow's toughest challenges feel effortless.",
        "Make this quiet ritual yours: clarity, creativity, and serenity in every level.",
        "Every thoughtful rotation on the board is a quiet win for your memory and focus.",
        "Care for your mind like a sacred temple — nourish it with inspiring challenges."
    )

    private val phrasesEs: List<String> = listOf(
        "Juega 30 minutos al día para relajar la mente y disfrutar de un sueño más profundo.",
        "Cada santuario iluminado entrena tu memoria espacial y fortalece tu concentración.",
        "Una pausa de 20 minutos en el Taller ayuda a liberar el estrés acumulado del día.",
        "Observa todo el tablero antes de tu primer giro: la paciencia es tu mejor aliada.",
        "Ejercitar la lógica cada mañana mantiene la mente ágil, despierta y serena a cualquier edad.",
        "Respira hondo, conecta la luz dorada y regálale a tu cerebro un momento de calma.",
        "Resolver un par de enigmas por la noche prepara la mente para un descanso reparador.",
        "Cada nivel superado afina tu atención al detalle y tu claridad mental.",
        "Sin prisas: disfruta cada conexión como si esculpieras una obra de arte.",
        "Veinte minutos diarios de lógica mantienen tu agilidad mental en plena forma.",
        "Los grandes arquitectos imaginan la ruta completa antes de girar la primera piedra.",
        "Desconecta del ruido diario y deja que la luz de las maravillas ordene tus ideas.",
        "Incluso el laberinto más complejo se aclara paso a paso manteniendo la calma.",
        "Une intuición y lógica pura para construir monumentos eternos.",
        "Un desafío tranquilo antes de dormir ofrece una satisfacción serena y sin estrés.",
        "Tu partida queda guardada con exactitud: retómala justo donde la dejaste.",
        "Entrenar hoy tu capacidad de observación hará más fáciles los retos de mañana.",
        "Haz de este juego tu ritual diario de calma, enfoque y creatividad.",
        "Cada giro pensado en el tablero es una pequeña victoria para tu memoria.",
        "Cuida tu mente como un templo valioso y aliméntala con hermosos desafíos."
    )

    private val phrasesPt: List<String> = listOf(
        "Jogue 30 minutos por dia para acalmar a mente e dormir com muito mais tranquilidade.",
        "Cada santuário iluminado estimula sua memória espacial e treina sua concentração.",
        "Uma pausa de 20 minutos no Ateliê ajuda a aliviar o estresse da rotina diária.",
        "Observe todo o tabuleiro antes do primeiro toque: a paciência é sua maior força.",
        "Praticar lógica todas as manhãs mantém a mente ágil e serena em qualquer idade.",
        "Respire fundo, guie o feixe dourado e ofereça ao seu cérebro um momento de paz.",
        "Alguns desafios relaxantes à noite preparam suavemente a mente para um bom sono.",
        "Cada enigma resolvido fortalece sua atenção aos detalhes e sua clareza mental.",
        "Não há pressa: aprecie cada conexão iluminada como uma verdadeira obra de arte.",
        "Vinte minutos diários de raciocínio preservam uma excelente agilidade mental.",
        "Os melhores arquitetos visualizam o caminho inteiro antes de girar a primeira peça.",
        "Desconecte-se do barulho do dia e deixe a luz das maravilhas organizar seus pensamentos.",
        "Mesmo o labirinto mais difícil se revela passo a passo com tranquilidade.",
        "Una intuição e lógica para erguer monumentos eternos por mundos encantados.",
        "Resolver um quebra-cabeça antes de dormir traz uma sensação leve e relaxante.",
        "Sua partida fica salva com precisão: continue exatamente de onde parou.",
        "Treinar sua observação hoje torna os desafios de amanhã muito mais simples.",
        "Adote este ritual diário de calma, concentração e criatividade.",
        "Cada movimento bem pensado é uma pequena vitória para sua memória.",
        "Cuide da sua mente como de um templo precioso com belos desafios."
    )

    private val phrasesDe: List<String> = listOf(
        "Spiele 30 Minuten am Tag, um den Geist zu beruhigen und tiefer zu schlafen.",
        "Jedes erleuchtete Heiligtum schärft dein räumliches Gedächtnis und deine Konzentration.",
        "Eine ruhige Pause von 20 Minuten hilft, den Stress des Alltags hinter sich zu lassen.",
        "Betrachte das ganze Spielfeld vor dem ersten Zug — Geduld ist dein bester Verbündeter.",
        "Tägliches Logiktraining am Morgen hält deinen Geist in jedem Alter wach und klar.",
        "Atme tief durch, leite den goldenen Lichtstrahl und gönne deinem Kopf Erholung.",
        "Ein paar ruhige Rätsel am Abend bereiten deinen Geist sanft auf eine erholsame Nacht vor.",
        "Jedes gelöste Labyrinth stärkt deine Aufmerksamkeit und geistige Klarheit.",
        "Ohne Eile: Genieße jede Verbindung wie ein kleines Kunstwerk.",
        "Zwanzig Minuten Denkspiel täglich erhalten deine geistige Beweglichkeit.",
        "Große Architekten sehen den gesamten Weg, bevor sie den ersten Stein drehen.",
        "Schalte vom Lärm des Alltags ab und finde Ruhe im Licht der Weltwunder.",
        "Selbst das tiefste Labyrinth öffnet sich Schritt für Schritt mit kühlem Kopf.",
        "Verbinde Intuition und reine Logik, um zeitlose Monumente zu erschaffen.",
        "Ein entspanntes Rätsel vor dem Schlafengehen schenkt ruhige Zufriedenheit.",
        "Dein Spielstand bleibt exakt gespeichert — mache genau dort weiter, wo du aufgehört hast.",
        "Wer heute genau hinsieht, meistert die Rätsel von morgen mit Leichtigkeit.",
        "Gönne dir dieses ruhige Ritual aus Klarheit, Fokus und Kreativität.",
        "Jeder überlegte Zug ist ein kleiner Gewinn für dein Gedächtnis.",
        "Pflege deinen Geist wie einen kostbaren Tempel mit inspirierenden Aufgaben."
    )

    private const val PREFS_NAME = "atelier_splash_quotes_v1"
    private const val KEY_NEXT_INDEX = "next_quote_index"
}

@SuppressLint("DiscouragedApi")
@Composable
fun BrandSplashScreen(
    durationMillis: Int = 5000,
    onSplashFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val langState = LocalAppLanguage.current
    val progress = remember { Animatable(0f) }

    val quoteIndex = remember { SplashQuotes.nextQuoteIndex(context) }
    val quoteText = remember(quoteIndex, langState.currentLanguage) {
        SplashQuotes.phraseAt(quoteIndex, langState.currentLanguage)
    }

    LaunchedEffect(Unit) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = durationMillis,
                easing = LinearEasing
            )
        )
        onSplashFinished()
    }

    val pct = (progress.value * 100f).toInt().coerceIn(0, 100)
    val loadingText = when (langState.currentLanguage) {
        AppLanguage.EN -> "Loading Workshop..."
        AppLanguage.ES -> "Cargando el Taller..."
        AppLanguage.PT -> "Carregando o Ateliê..."
        AppLanguage.DE -> "Werkstatt wird geladen..."
        else -> "Chargement de l'Atelier..."
    }

    val bgResId = remember(context) {
        context.resources.getIdentifier("img_splash_bg", "drawable", context.packageName)
            .takeIf { it != 0 } ?: R.drawable.img_world_celeste
    }
    val logoResId = remember(context) {
        context.resources.getIdentifier("logo_nexus_forge_games", "drawable", context.packageName)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("brand_splash_screen")
    ) {
        val compactHeight = maxHeight < 680.dp

        Image(
            painter = painterResource(id = bgResId),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle luminous ivory mist behind the upper-center logo zone so every black & blue stroke ("NEXUS", "G", "BBSB", "N", "F") reads crisply
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x45FFFDF8),
                        0.32f to Color(0xB8FFFDF8),
                        0.56f to Color(0x98FFFDF8),
                        1.0f to Color(0x700B1424)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = if (compactHeight) 18.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(if (compactHeight) 8.dp else 20.dp))

            // Hero Logo framed inside a soft radiant alabaster halo (never clips or obscures any word)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 390.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compactHeight) 250.dp else 310.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xF5FFFFFF),
                                    Color(0xDCFFFDF8),
                                    Color(0x00FFFDF8)
                                )
                            )
                        )
                )
                if (logoResId != 0) {
                    Image(
                        painter = painterResource(id = logoResId),
                        contentDescription = "Nexus Forge Games BBSB",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth(if (compactHeight) 0.78f else 0.86f)
                            .widthIn(max = 320.dp)
                            .height(if (compactHeight) 220.dp else 270.dp)
                            .testTag("splash_logo_image")
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .testTag("splash_logo_image")
                    ) {
                        Text(
                            text = "NEXUS FORGE GAMES",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = SapphireDeep,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "ATELIER DES MERVEILLES",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0077B6),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Rotating wellness / brain-training tip inspired by relaxing puzzle games
            Surface(
                color = Color(0xEAFFFFFF),
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .border(
                        width = 1.5.dp,
                        brush = Brush.horizontalGradient(
                            listOf(Color(0xFF00A8FF), GoldBright, Color(0xFF00A8FF))
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = SapphireDeep,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = quoteText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = if (compactHeight) 14.sp else 15.sp,
                            lineHeight = 20.sp
                        ),
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.SemiBold,
                        color = SapphireDeep,
                        textAlign = TextAlign.Start,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("splash_quote_text")
                    )
                }
            }

            // Bottom 5-second loading bar capsule
            Surface(
                color = Color(0xDE0B1424),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .shadow(10.dp, RoundedCornerShape(20.dp))
                    .border(1.dp, GoldBright.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = loadingText,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelLarge,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0x40FFFFFF))
                            .testTag("splash_progress_bar")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xFF00C2FF),
                                            GoldBright
                                        )
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}
