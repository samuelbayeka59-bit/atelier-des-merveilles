package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.WorldCatalog
import com.example.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

enum class AtelierNotificationType(
    val id: Int,
    val channelId: String,
    val prefKey: String
) {
    LIVES_FULL(1001, "atelier_lives_channel", "notif_lives_enabled"),
    DAILY_WHEEL(1002, "atelier_rewards_channel", "notif_wheel_enabled"),
    BOSS_CHALLENGE(1003, "atelier_play_channel", "notif_boss_enabled"),
    MISS_YOU_FLIRT(1004, "atelier_play_channel", "notif_flirt_enabled"),
    EVENING_CHEST(1005, "atelier_rewards_channel", "notif_chest_enabled")
}

data class NotificationSettingsState(
    val masterEnabled: Boolean = true,
    val livesEnabled: Boolean = true,
    val wheelEnabled: Boolean = true,
    val bossEnabled: Boolean = true,
    val flirtEnabled: Boolean = true,
    val chestEnabled: Boolean = true,
    val permissionGranted: Boolean = true
) {
    fun isTypeEnabled(type: AtelierNotificationType): Boolean = when (type) {
        AtelierNotificationType.LIVES_FULL -> livesEnabled
        AtelierNotificationType.DAILY_WHEEL -> wheelEnabled
        AtelierNotificationType.BOSS_CHALLENGE -> bossEnabled
        AtelierNotificationType.MISS_YOU_FLIRT -> flirtEnabled
        AtelierNotificationType.EVENING_CHEST -> chestEnabled
    }
}

object AtelierNotificationManager {

    private const val PREFS_NAME = "atelier_notification_prefs"
    private const val KEY_MASTER = "notif_master_enabled"
    private const val KEY_TEST_INDEX = "notif_test_cycle_index"
    private const val KEY_LAST_LEVEL = "notif_last_level"
    private const val KEY_LAST_PLAYER_NAME = "notif_last_player_name"

    const val EXTRA_NOTIF_TYPE = "extra_notif_type"
    const val EXTRA_LEVEL_NUM = "extra_level_num"
    const val EXTRA_PLAYER_NAME = "extra_player_name"

    private val _state = MutableStateFlow(NotificationSettingsState())
    val state: StateFlow<NotificationSettingsState> = _state.asStateFlow()

    fun hasNotificationPermission(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }.getOrDefault(false)

    fun loadState(context: Context): NotificationSettingsState = runCatching {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val loaded = NotificationSettingsState(
            masterEnabled = prefs.getBoolean(KEY_MASTER, true),
            livesEnabled = prefs.getBoolean(AtelierNotificationType.LIVES_FULL.prefKey, true),
            wheelEnabled = prefs.getBoolean(AtelierNotificationType.DAILY_WHEEL.prefKey, true),
            bossEnabled = prefs.getBoolean(AtelierNotificationType.BOSS_CHALLENGE.prefKey, true),
            flirtEnabled = prefs.getBoolean(AtelierNotificationType.MISS_YOU_FLIRT.prefKey, true),
            chestEnabled = prefs.getBoolean(AtelierNotificationType.EVENING_CHEST.prefKey, true),
            permissionGranted = hasNotificationPermission(context)
        )
        _state.value = loaded
        loaded
    }.getOrElse { _state.value }

    fun setMasterEnabled(context: Context, enabled: Boolean) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_MASTER, enabled).apply()
            loadState(context)
            if (!enabled) {
                cancelAllScheduled(context)
            }
        }
    }

    fun setTypeEnabled(context: Context, type: AtelierNotificationType, enabled: Boolean) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(type.prefKey, enabled).apply()
            loadState(context)
            if (!enabled) {
                cancelType(context, type)
            }
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channels = listOf(
                NotificationChannel(
                    "atelier_play_channel",
                    "Invitations & Défis",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Messages complices, niveaux Boss et rappels de jeu."
                },
                NotificationChannel(
                    "atelier_rewards_channel",
                    "Roue Quotidienne & Coffres",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Rappels pour vos tours gratuits et coffres quotidiens."
                },
                NotificationChannel(
                    "atelier_lives_channel",
                    "Recharge des Vies",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerte dès que vos 5 vies sont prêtes à jouer."
                }
            )
            nm.createNotificationChannels(channels)
        }
    }

    fun scheduleSmartReminders(context: Context, profile: UserProfile, nowMs: Long = System.currentTimeMillis()) {
        runCatching {
            val current = loadState(context)
            if (!current.masterEnabled || !hasNotificationPermission(context)) {
                return
            }
            ensureChannels(context)

            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val level = profile.highestUnlockedLevel.toInt().coerceIn(1, WorldCatalog.TOTAL_LEVELS)
            val playerName = profile.displayName.ifBlank { "Architecte" }
            prefs.edit()
                .putInt(KEY_LAST_LEVEL, level)
                .putString(KEY_LAST_PLAYER_NAME, playerName)
                .apply()

        // 1. Lives Full Recharge notification (when < 5 lives)
        val effectiveLives = profile.effectiveLives(nowMs)
        if (current.livesEnabled && !profile.isUnlimitedLivesActive(nowMs) && effectiveLives < UserProfile.MAX_LIVES) {
            val missing = (UserProfile.MAX_LIVES - effectiveLives).coerceAtLeast(1L)
            val fullAtMs = nowMs + (missing * UserProfile.LIFE_RECHARGE_INTERVAL_MS)
            scheduleOneShot(context, AtelierNotificationType.LIVES_FULL, fullAtMs, level, playerName)
        } else {
            cancelType(context, AtelierNotificationType.LIVES_FULL)
        }

        // 2. Daily Fortune Wheel reminder (~15 hours later or next morning 10:00)
        if (current.wheelEnabled) {
            scheduleOneShot(
                context,
                AtelierNotificationType.DAILY_WHEEL,
                nextTargetHourMs(nowMs, 10, 15),
                level,
                playerName
            )
        }

        // 3. Boss / Current Level Challenge (~6 hours after leaving)
        if (current.bossEnabled) {
            scheduleOneShot(
                context,
                AtelierNotificationType.BOSS_CHALLENGE,
                nowMs + 6L * 3_600_000L,
                level,
                playerName
            )
        }

        // 4. Playful "Miss You / Flirt" reminder (~26 hours after leaving)
        if (current.flirtEnabled) {
            scheduleOneShot(
                context,
                AtelierNotificationType.MISS_YOU_FLIRT,
                nowMs + 26L * 3_600_000L,
                level,
                playerName
            )
        }

            // 5. Evening Chest reminder (19:30)
            if (current.chestEnabled) {
                scheduleOneShot(
                    context,
                    AtelierNotificationType.EVENING_CHEST,
                    nextTargetHourMs(nowMs, 19, 30),
                    level,
                    playerName
                )
            }
        }
    }

    fun sendNextSampleNotification(context: Context, profile: UserProfile): AtelierNotificationType? {
        if (!hasNotificationPermission(context)) return null
        ensureChannels(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val idx = prefs.getInt(KEY_TEST_INDEX, 0)
        val types = AtelierNotificationType.entries
        val selected = types[idx % types.size]
        prefs.edit().putInt(KEY_TEST_INDEX, (idx + 1) % types.size).apply()

        val level = profile.highestUnlockedLevel.toInt().coerceIn(1, WorldCatalog.TOTAL_LEVELS)
        val playerName = profile.displayName.ifBlank { "Architecte" }
        showNotificationNow(context, selected, level, playerName)
        return selected
    }

    fun showNotificationNow(
        context: Context,
        type: AtelierNotificationType,
        levelNumber: Int,
        playerName: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val langPrefs = context.applicationContext.getSharedPreferences("atelier_language_prefs", Context.MODE_PRIVATE)
        val lang = AppLanguage.fromCode(langPrefs.getString("selected_language_code", AppLanguage.FR.code))
        val (title, body) = buildNotificationCopy(type, lang, levelNumber, playerName)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            type.id,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, type.channelId)
            .setSmallIcon(R.drawable.ic_stat_atelier)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (type == AtelierNotificationType.LIVES_FULL) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(type.id, notification)
        }
    }

    fun cancelAllScheduled(context: Context) {
        AtelierNotificationType.entries.forEach { cancelType(context, it) }
    }

    private fun cancelType(context: Context, type: AtelierNotificationType) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = receiverPendingIntent(context, type, 1, "Architecte")
            am.cancel(pi)
        }
    }

    private fun scheduleOneShot(
        context: Context,
        type: AtelierNotificationType,
        triggerAtMs: Long,
        levelNumber: Int,
        playerName: String
    ) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = receiverPendingIntent(context, type, levelNumber, playerName)
            runCatching {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }.onFailure {
                runCatching { am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi) }
            }
        }
    }

    private fun receiverPendingIntent(
        context: Context,
        type: AtelierNotificationType,
        levelNumber: Int,
        playerName: String
    ): PendingIntent {
        val intent = Intent(context, AtelierNotificationReceiver::class.java).apply {
            putExtra(EXTRA_NOTIF_TYPE, type.name)
            putExtra(EXTRA_LEVEL_NUM, levelNumber)
            putExtra(EXTRA_PLAYER_NAME, playerName)
        }
        return PendingIntent.getBroadcast(
            context,
            type.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun nextTargetHourMs(nowMs: Long, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs + 15 * 60_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun buildNotificationCopy(
        type: AtelierNotificationType,
        lang: AppLanguage,
        level: Int,
        name: String
    ): Pair<String, String> {
        val isBoss = WorldCatalog.isBossLevel(level)
        val worldNum = WorldCatalog.worldForLevel(level).number
        val variant = ((System.currentTimeMillis() / 1000L) % 3L).toInt()

        return when (lang) {
            AppLanguage.FR -> when (type) {
                AtelierNotificationType.LIVES_FULL -> when (variant) {
                    0 -> "Vos 5 cœurs battent pour vous, $name ❤️" to
                        "Toutes vos vies sont rechargées ! Venez illuminer le Niveau $level, votre Atelier vous attend."
                    1 -> "Plein d'énergie rien que pour vous ✨" to
                        "5/5 vies prêtes ! Et si on s'offrait une belle victoire dans le Monde $worldNum ?"
                    else -> "Votre cœur d'Architecte est prêt 💛" to
                        "Vos 5 vies vous attendent sagement. Revenez faire briller les conduits !"
                }
                AtelierNotificationType.DAILY_WHEEL -> when (variant) {
                    0 -> "La Roue Royale vous fait un clin d'œil 🎡" to
                        "Votre tour gratuit du jour vous attend, $name ! Vies, indices ou jackpot : tentez votre chance."
                    1 -> "Un cadeau tourne pour vous aujourd'hui ✨" to
                        "Venez faire tourner la Roue Quotidienne et récolter des bonus exclusifs !"
                    else -> "Votre chance brille aujourd'hui 🌟" to
                        "Un tour gratuit offert + 5 tours bonus vous attendent dans l'Atelier."
                }
                AtelierNotificationType.BOSS_CHALLENGE -> if (isBoss) {
                    "Un Boss murmure votre nom, $name 🔥" to
                        "La Citadelle Boss (Niveau $level) attend votre génie ! Prouvez que vous êtes le numéro 1."
                } else {
                    when (variant) {
                        0 -> "Le Monde $worldNum n'est plus le même sans vous 🏛️" to
                            "Le Niveau $level vous appelle, $name. Une petite partie pour grimper au Top 100 ?"
                        1 -> "Un défi sur mesure pour votre esprit ✨" to
                            "Juste un puzzle ou deux au Niveau $level ? Vos monuments n'attendent que votre touche."
                        else -> "Prêt(e) à impressionner le classement mondial ? 🏆" to
                            "Relevez le Niveau $level et dépassez vos rivaux dès maintenant !"
                    }
                }
                AtelierNotificationType.MISS_YOU_FLIRT -> when (variant) {
                    0 -> "Vous nous manquez déjà, $name... 💫" to
                        "Votre Atelier paraît si calme sans vous. Revenez passer un doux moment de réflexion !"
                    1 -> "On a gardé votre place bien au chaud 😉" to
                        "Les étoiles du Monde $worldNum brillent moins sans votre talent. On rejoue ensemble ?"
                    else -> "Juste 2 minutes rien que pour vous ✨" to
                        "Offrez-vous une pause royale dans Atelier des Merveilles. Promis, ça va vous plaire !"
                }
                AtelierNotificationType.EVENING_CHEST -> when (variant) {
                    0 -> "Votre Coffre Doré brille ce soir 🎁" to
                        "$name, passez ouvrir votre bonus quotidien (+250 pts et +1 Indice) avant minuit !"
                    1 -> "Une surprise scintille dans votre Atelier 🌙" to
                        "Ne laissez pas dormir votre Coffre du Jour ! Vos récompenses vous attendent."
                    else -> "Douce soirée dans l'Atelier ✨" to
                        "Un coffre rempli de points et un niveau détente vous attendent ce soir."
                }
            }
            AppLanguage.ES -> when (type) {
                AtelierNotificationType.LIVES_FULL -> "¡Tus 5 vidas están listas, $name ❤️!" to "Vuelve ahora para conquistar el Nivel $level."
                AtelierNotificationType.DAILY_WHEEL -> "La Ruleta Diaria te espera 🎡" to "Tienes un giro gratis hoy con vidas y puntos."
                AtelierNotificationType.BOSS_CHALLENGE -> "El Nivel $level te llama 🔥" to "Demuestra tu talento en el Mundo $worldNum y sube al Top 100."
                AtelierNotificationType.MISS_YOU_FLIRT -> "Te echamos de menos, $name 💫" to "Tu Taller te espera para un momento especial de ingenio."
                AtelierNotificationType.EVENING_CHEST -> "Tu Cofre Diario brilla hoy 🎁" to "Recoge +250 pts y +1 Pista antes de medianoche."
            }
            AppLanguage.PT -> when (type) {
                AtelierNotificationType.LIVES_FULL -> "Suas 5 vidas estão cheias, $name ❤️!" to "Volte agora para brilhar no Nível $level."
                AtelierNotificationType.DAILY_WHEEL -> "A Roleta Diária está chamando 🎡" to "Um giro grátis e prêmios especiais esperam por você!"
                AtelierNotificationType.BOSS_CHALLENGE -> "O Mundo $worldNum sente sua falta 🔥" to "Encare o Nível $level e suba no Top 100 mundial."
                AtelierNotificationType.MISS_YOU_FLIRT -> "Sentimos sua falta, $name 💫" to "Que tal relaxar com um desafio elegante agora?"
                AtelierNotificationType.EVENING_CHEST -> "Seu Baú Dourado está pronto 🎁" to "Garanta +250 pts e +1 Dica hoje!"
            }
            AppLanguage.AR -> when (type) {
                AtelierNotificationType.LIVES_FULL -> "قلوبك الخمسة جاهزة لك، $name ❤️" to "عُد الآن لإضاءة المستوى $level في ورشتك الملكية!"
                AtelierNotificationType.DAILY_WHEEL -> "عجلة الحظ اليومية تنتظرك 🎡" to "لفّة مجانية وجوائز رائعة بانتظارك اليوم."
                AtelierNotificationType.BOSS_CHALLENGE -> "المستوى $level يناديك 🔥" to "أثبت مهارتك في العالم $worldNum وتقدم نحو أفضل 100 لاعب."
                AtelierNotificationType.MISS_YOU_FLIRT -> "اشتقنا لإبداعك، $name 💫" to "الورشة هادئة بدونك، هيا نلعب جولة ممتعة الآن!"
                AtelierNotificationType.EVENING_CHEST -> "صندوقك الذهبي يلمع الليلة 🎁" to "احصل على 250 نقطة وتلميح مجاني قبل منتصف الليل."
            }
            else -> when (type) {
                AtelierNotificationType.LIVES_FULL -> "All 5 hearts are beating for you, $name ❤️" to
                    "Your lives are full! Come light up Level $level in Workshop of Wonders."
                AtelierNotificationType.DAILY_WHEEL -> "The Royal Wheel is winking at you 🎡" to
                    "Your free daily spin is ready, $name! Lives, hints & jackpots await."
                AtelierNotificationType.BOSS_CHALLENGE -> if (isBoss) {
                    "A Boss Level whispers your name, $name 🔥" to
                        "Boss Citadel (Level $level) awaits your brilliance. Ready to shine?"
                } else {
                    "World $worldNum misses your touch ✨" to
                        "Level $level is ready for you, $name. Climb into the Global Top 100!"
                }
                AtelierNotificationType.MISS_YOU_FLIRT -> when (variant) {
                    0 -> "We already miss you, $name 💫" to
                        "Your Workshop feels quiet without you. Come enjoy a sparkling puzzle!"
                    else -> "Saved your favorite seat just for you 😉" to
                        "Just a quick relaxing puzzle in Workshop of Wonders?"
                }
                AtelierNotificationType.EVENING_CHEST -> "Your Golden Chest glows tonight 🎁" to
                    "$name, claim your +250 pts and +1 Hint before midnight!"
            }
        }
    }
}
