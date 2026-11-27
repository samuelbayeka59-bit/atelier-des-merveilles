package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.audio.LocalAtelierAudio
import com.example.i18n.LocalAtelierStrings
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldBurnished
import com.example.ui.theme.SapphireDeep

@Composable
fun PseudoRegistrationDialog(
    initialName: String,
    isDismissible: Boolean = false,
    onConfirmPseudo: (String) -> Unit,
    onDismiss: () -> Unit = {}
) {
    val audio = LocalAtelierAudio.current
    val strings = LocalAtelierStrings.current
    var nameInput by remember(initialName) {
        mutableStateOf(if (initialName == "Architecte") "" else initialName)
    }
    val trimmed = nameInput.trim()
    val isValid = trimmed.length >= 2

    AlertDialog(
        onDismissRequest = { if (isDismissible) onDismiss() },
        icon = {
            Surface(
                shape = CircleShape,
                color = GoldBright.copy(alpha = 0.2f),
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Badge,
                    contentDescription = null,
                    tint = GoldBurnished,
                    modifier = Modifier.padding(14.dp)
                )
            }
        },
        title = {
            Text(
                text = strings.pseudoTitle,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.pseudoSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 32) nameInput = it },
                    label = { Text(strings.pseudoLabel) },
                    placeholder = { Text(strings.pseudoPlaceholder) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pseudo_input_field")
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    audio?.playGain()
                    onConfirmPseudo(trimmed)
                },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldBright,
                    contentColor = SapphireDeep
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_pseudo_button")
            ) {
                Text(strings.pseudoConfirm, style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}
