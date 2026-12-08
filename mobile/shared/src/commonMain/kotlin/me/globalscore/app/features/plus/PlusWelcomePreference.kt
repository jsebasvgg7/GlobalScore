package me.globalscore.app.features.plus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState

@Composable
internal expect fun rememberPlusWelcomeReference(authId: String, slot: String = "welcome"): MutableState<String?>
