package com.example.data.policies

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream

data class PolicyDocumentSpec(
    val id: String,
    val title: String,
    val shortDescription: String,
    val fileName: String,
    val paragraphs: List<String>
) {
    val bundledAssetUrl: String
        get() = "file:///android_asset/policies/$fileName"
}

object GamePolicies {

    const val CONTACT_EMAIL = "samuelbayeka59@gmail.com"
    private const val PREFS_NAME = "atelier_policies_prefs"
    private const val KEY_CUSTOM_BASE_URL = "custom_base_url"

    val documents: List<PolicyDocumentSpec> = listOf(
        PolicyDocumentSpec(
            id = "privacy",
            title = "Politique de Confidentialité",
            shortDescription = "Collecte, sauvegarde locale ou Cloud et protection de vos données.",
            fileName = "confidentialite.html",
            paragraphs = listOf(
                "Dernière mise à jour : Novembre 2026 — Application : Atelier des Merveilles.",
                "1. Données traitées : Le jeu enregistre votre pseudonyme d'Architecte, votre progression à travers les 100 mondes (5 000 niveaux), vos points, vos vies, vos monuments construits et vos préférences d'affichage (confort senior, thème, haptique).",
                "2. Stockage local et Cloud optionnel : Sans connexion Google, toutes vos données restent strictement sur votre appareil (stockage privé Android). Si vous activez la connexion Google optionnelle, votre progression et votre score public de classement sont synchronisés via Google Firebase Firestore de manière sécurisée.",
                "3. Absence de données sensibles : L'application ne demande ni accès aux photos, ni localisation GPS, ni carnet d'adresses, ni caméra, ni microphone.",
                "4. Droits des utilisateurs : Vous pouvez modifier votre pseudonyme, désactiver la synchronisation Cloud ou demander la suppression définitive de vos données à tout moment via l'adresse : $CONTACT_EMAIL."
            )
        ),
        PolicyDocumentSpec(
            id = "terms",
            title = "Conditions Générales d'Utilisation",
            shortDescription = "Règles d'accès au jeu, achats virtuels et bon usage.",
            fileName = "conditions.html",
            paragraphs = listOf(
                "1. Objet : Atelier des Merveilles est un jeu mobile de réflexion architecturale composé de 100 mondes et 5 000 niveaux progressifs avec niveaux Boss.",
                "2. Monnaie et objets virtuels : Les points architecturaux, vies, indices et jetons de coups n'ont aucune valeur monétaire réelle et sont utilisables exclusivement dans l'application.",
                "3. Achats intégrés (Pass Vies Illimitées 48h — 1,99 $ et 1 Semaine — 5,00 $) : Lors de la publication sur Google Play, les paiements sont traités de façon sécurisée par Google Play Billing. En mode aperçu/test, aucune facturation réelle n'est déclenchée.",
                "4. Classement mondial : Les pseudonymes choisis doivent rester respectueux. Tout comportement frauduleux ou altération artificielle des scores peut entraîner le retrait du classement."
            )
        ),
        PolicyDocumentSpec(
            id = "ads",
            title = "Politique Publicitaire & AdMob",
            shortDescription = "Fonctionnement des bannières en ligne et des vidéos récompensées.",
            fileName = "publicites.html",
            paragraphs = listOf(
                "1. Publicités bannières : Lorsque votre appareil dispose d'une connexion Internet active, une bannière publicitaire discrète est affichée afin de financer gratuitement le développement du jeu.",
                "2. Publicités récompensées volontaires : Vous pouvez choisir librement de regarder une courte vidéo publicitaire (10 secondes en test, ou 15 à 30 secondes via Google AdMob après publication) pour recevoir +1 Vie ou des tours supplémentaires sur la Roue Quotidienne (jusqu'à 5 par jour).",
                "3. Partenaires & consentement : Lors de l'activation du SDK Google AdMob pour Google Play, un formulaire de consentement (RGPD / UMP) permettra de choisir entre publicités personnalisées ou non personnalisées."
            )
        ),
        PolicyDocumentSpec(
            id = "deletion",
            title = "Suppression des Données & Contact",
            shortDescription = "Procédure pour effacer votre compte et contacter l'éditeur.",
            fileName = "suppression-donnees.html",
            paragraphs = listOf(
                "1. Suppression locale : La désinstallation de l'application ou l'effacement du stockage de l'application sur Android supprime immédiatement toute sauvegarde locale.",
                "2. Suppression Cloud : Si vous avez lié votre compte Google, envoyez un e-mail à $CONTACT_EMAIL avec l'objet « Suppression Atelier des Merveilles » en précisant votre identifiant ou adresse Google pour effacer votre profil Firestore et votre ligne du classement mondial sous 7 jours.",
                "3. Éditeur & Support : Contact direct disponible à $CONTACT_EMAIL."
            )
        )
    )

    fun getCustomBaseUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_CUSTOM_BASE_URL, "")?.trim().orEmpty()
    }

    fun saveCustomBaseUrl(context: Context, rawUrl: String): String {
        val cleaned = rawUrl.trim().trimEnd('/')
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_BASE_URL, cleaned).apply()
        return cleaned
    }

    fun resolvedExternalUrl(context: Context, doc: PolicyDocumentSpec): String? {
        val base = getCustomBaseUrl(context)
        if (!base.startsWith("https://") && !base.startsWith("http://")) return null
        return if (base.endsWith(".html", ignoreCase = true)) {
            base
        } else {
            "$base/${doc.fileName}"
        }
    }

    fun exportPoliciesPdf(context: Context): File {
        val dir = File(context.cacheDir, "policies").apply { mkdirs() }
        val outFile = File(dir, "Politiques_Atelier_des_Merveilles.pdf")
        val baseUrl = getCustomBaseUrl(context)

        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 44f
        val maxTextWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(19, 34, 56)
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(168, 124, 32)
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 48, 60)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val urlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 95, 116)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = margin + 10f

        fun newPageIfNeeded(neededHeight: Float) {
            if (y + neededHeight > pageHeight - margin) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = margin
            }
        }

        fun drawWrapped(text: String, paint: Paint, lineHeight: Float) {
            val words = text.split(" ")
            var line = StringBuilder()
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) > maxTextWidth && line.isNotEmpty()) {
                    newPageIfNeeded(lineHeight)
                    canvas.drawText(line.toString(), margin, y, paint)
                    y += lineHeight
                    line = StringBuilder(word)
                } else {
                    line = StringBuilder(candidate)
                }
            }
            if (line.isNotEmpty()) {
                newPageIfNeeded(lineHeight)
                canvas.drawText(line.toString(), margin, y, paint)
                y += lineHeight
            }
        }

        canvas.drawText("ATELIER DES MERVEILLES — POLITIQUES OFFICIELLES", margin, y, titlePaint)
        y += 22f
        drawWrapped("Contact éditeur : $CONTACT_EMAIL • 100 Mondes / 5 000 Niveaux", bodyPaint, 15f)
        y += 14f

        for (doc in documents) {
            newPageIfNeeded(44f)
            canvas.drawText(doc.title, margin, y, sectionPaint)
            y += 16f
            val urlLine = if (baseUrl.startsWith("https://") || baseUrl.startsWith("http://")) {
                "Lien web : $baseUrl/${doc.fileName}"
            } else {
                "Page HTML prête dans le projet : docs/${doc.fileName}"
            }
            drawWrapped(urlLine, urlPaint, 14f)
            y += 4f
            for (para in doc.paragraphs) {
                drawWrapped(para, bodyPaint, 14.5f)
                y += 4f
            }
            y += 12f
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { fos ->
            pdf.writeTo(fos)
        }
        pdf.close()
        return outFile
    }
}
