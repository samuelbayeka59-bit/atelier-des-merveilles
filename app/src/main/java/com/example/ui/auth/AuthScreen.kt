package com.example.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.i18n.LocalAtelierStrings
import com.example.ui.theme.EmeraldBuilt
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.SapphireDeep

@Composable
fun AuthScreen(
    onNexusAuthSuccess: (displayNameHint: String?) -> Unit,
    onContinueAsVisitor: (() -> Unit)? = null,
    onDismissModal: (() -> Unit)? = null
) {
    val strings = LocalAtelierStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val cloudAvailable = remember(context) { isCloudSignInAvailable(context) }

    // 0 = Créer un compte Nexus, 1 = Se connecter à un Compte Nexus
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var nexusPseudoInput by rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var existingAccountNotice by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = onDismissModal != null) {
        onDismissModal?.invoke()
    }

    val launchNexusCloudFlow: (String?, Boolean) -> Unit = { nameHint, isSignUp ->
        if (!cloudAvailable) {
            errorMessage = "Service Nexus Cloud indisponible sur cet appareil."
            existingAccountNotice = null
        } else {
            errorMessage = null
            existingAccountNotice = null
            isLoading = true
            onNexusCloudSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLoading = false
                    onNexusAuthSuccess(nameHint)
                },
                onAuthError = { msg ->
                    isLoading = false
                    errorMessage = msg
                },
                scope = scope,
                onAuthCancelled = {
                    isLoading = false
                },
                isSignUpAttempt = isSignUp,
                onAccountAlreadyExists = { msg ->
                    isLoading = false
                    errorMessage = null
                    existingAccountNotice = msg
                    selectedTab = 1
                }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SapphireDeep, Color(0xFF0B1422))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .height(175.dp)
                    .clip(RoundedCornerShape(26.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_atelier),
                    contentDescription = strings.appTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xD90D1829))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = GoldBright,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalance,
                            contentDescription = null,
                            tint = SapphireDeep,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Surface(
                            color = GoldBright.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "COMPTE NEXUS CLOUD • MULTI-JEUX",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.appTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Votre Compte Nexus Universel",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Connectez-vous à Internet et à votre Compte Nexus pour sauvegarder vos parties dans le Cloud et tout retrouver sur n'importe quel téléphone.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFD2DCEB),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 520.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF15243B)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color(0xFF0E1A2C),
                        contentColor = GoldBright,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = GoldBright
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = {
                                errorMessage = null
                                existingAccountNotice = null
                                selectedTab = 0
                            },
                            text = {
                                Text(
                                    text = "Créer un compte",
                                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selectedTab == 0) GoldBright else Color(0xFFB8C6DB)
                                )
                            },
                            modifier = Modifier.testTag("nexus_tab_signup")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = {
                                errorMessage = null
                                selectedTab = 1
                            },
                            text = {
                                Text(
                                    text = "Se connecter",
                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selectedTab == 1) GoldBright else Color(0xFFB8C6DB)
                                )
                            },
                            modifier = Modifier.testTag("nexus_tab_signin")
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (existingAccountNotice != null) {
                        Surface(
                            color = GoldBright.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("nexus_existing_account_notice")
                        ) {
                            Text(
                                text = existingAccountNotice ?: "",
                                color = GoldBright,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = errorMessage ?: "",
                                color = Color(0xFFFFB3B8),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (selectedTab == 0) {
                        Text(
                            text = "Nouvel Architecte Nexus",
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Choisissez votre nom d'Architecte puis associez votre adresse e-mail vérifiée pour créer votre Compte Nexus Cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD2DCEB)
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = nexusPseudoInput,
                            onValueChange = { nexusPseudoInput = it.take(40) },
                            label = { Text("Nom ou Pseudo Nexus") },
                            placeholder = { Text("Ex : Samuel") },
                            leadingIcon = {
                                Icon(Icons.Filled.Badge, contentDescription = null, tint = GoldBright)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = GoldBright,
                                unfocusedBorderColor = Color(0xFF42597A),
                                focusedLabelColor = GoldBright,
                                unfocusedLabelColor = Color(0xFFB8C6DB)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nexus_signup_pseudo_input")
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = {
                                val cleanName = nexusPseudoInput.trim()
                                if (cleanName.length < 2) {
                                    errorMessage = "Veuillez saisir votre nom ou pseudo Nexus (2 caractères minimum)."
                                    return@Button
                                }
                                launchNexusCloudFlow(cleanName, true)
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldBright,
                                contentColor = SapphireDeep
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("nexus_sign_up_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = SapphireDeep,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Création Nexus Cloud...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Créer mon Compte Nexus",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Connexion à votre Compte Nexus",
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Sélectionnez votre compte vérifié (ou ajoutez une autre adresse e-mail via le sélecteur sécurisé) pour récupérer instantanément toute votre progression.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD2DCEB)
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = { launchNexusCloudFlow(null, false) },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldBright,
                                contentColor = SapphireDeep
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("nexus_sign_in_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = SapphireDeep,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Connexion Nexus en cours...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Filled.Login, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Se connecter à mon Compte Nexus",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = EmeraldBuilt.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MarkEmailRead,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Synchronisation Cloud Nexus en temps réel : vous pouvez aussi ajouter une autre adresse dans le sélecteur sécurisé si besoin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFDCE7F7)
                            )
                        }
                    }
                }
            }

            if (onContinueAsVisitor != null) {
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onContinueAsVisitor,
                    enabled = !isLoading,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White,
                        containerColor = Color(0xFF15243B).copy(alpha = 0.72f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .height(54.dp)
                        .testTag("play_visitor_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Explore,
                        contentDescription = null,
                        tint = GoldBright
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Continuer en mode Visiteur (sans classement)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Joue librement sur ce téléphone sans créer de compte et sans apparaître dans les classements.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB8C6DB),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 500.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF172740)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FeatureRow(
                        icon = Icons.Filled.Devices,
                        title = "Même Compte Nexus sur plusieurs téléphones",
                        subtitle = "Reconnectez le même compte sur un autre appareil : vos points, niveaux et monuments reviennent immédiatement."
                    )
                    FeatureRow(
                        icon = Icons.Filled.CloudDone,
                        title = "Progression séparée pour chaque jeu",
                        subtitle = "Un seul Compte Nexus reconnu sur tous nos jeux, tout en gardant la progression propre à chaque jeu."
                    )
                }
            }

            if (onDismissModal != null) {
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onDismissModal,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .height(48.dp)
                ) {
                    Text("Retour au jeu")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = GoldBurnished.copy(alpha = 0.22f),
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = GoldBright,
                modifier = Modifier.padding(9.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB8C6DB)
            )
        }
    }
}
