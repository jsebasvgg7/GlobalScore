package me.globalscore.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun RefreshNotice(message: String, loading: Boolean = false, onReload: () -> Unit) {
    val group = LocalRefreshNotices.current
    if (group != null) {
        val token = remember { Any() }
        val callback by rememberUpdatedState(onReload)
        DisposableEffect(group, token, message, loading) {
            group[token] = RefreshFailure(message, loading) { callback() }
            onDispose { group.remove(token) }
        }
        return
    }
    RefreshNoticeCard(message, loading, onReload)
}

@Composable
private fun RefreshNoticeCard(message: String, loading: Boolean, onReload: () -> Unit, floating: Boolean = false) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (floating) MaterialTheme.colorScheme.surface else primary.copy(alpha = 0.06f),
        shadowElevation = if (floating) 5.dp else 0.dp,
        border = BorderStroke(1.dp, primary.copy(alpha = 0.12f)),
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(16.dp).border(1.dp, primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("!", color = primary, fontSize = 11.sp, lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold)
            }
            Text(
                message,
                modifier = Modifier.weight(1f),
                color = primary, fontSize = 11.sp, lineHeight = 13.sp,
            )
            TextButton(onClick = onReload, enabled = !loading,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                Text("Recargar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

internal data class RefreshFailure(val message: String, val loading: Boolean, val reload: () -> Unit)

private val LocalRefreshNotices = staticCompositionLocalOf<MutableMap<Any, RefreshFailure>?> { null }
private val LocalRefreshFallback = compositionLocalOf<RefreshFailure?> { null }

@Composable
internal fun RefreshNoticeScope(
    message: String? = null,
    loading: Boolean = false,
    onReload: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val failures = remember { mutableStateMapOf<Any, RefreshFailure>() }
    CompositionLocalProvider(
        LocalRefreshNotices provides failures,
        LocalRefreshFallback provides message?.let { RefreshFailure(it, loading, onReload) },
        content = content,
    )
}

@Composable
internal fun RefreshNoticeHost(modifier: Modifier = Modifier, floating: Boolean = false) {
    val failures = LocalRefreshNotices.current?.values?.toList().orEmpty()
    val fallback = LocalRefreshFallback.current
    val active = failures + listOfNotNull(fallback)
    if (active.isEmpty()) return
    val message = when {
        failures.size == 1 -> failures.first().message
        failures.size > 1 -> "No se pudieron actualizar algunos datos. Vuelve a intentarlo."
        else -> fallback?.message.orEmpty()
    }
    Box(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        RefreshNoticeCard(message, active.any { it.loading }, onReload = {
            active.forEach { it.reload() }
        }, floating = floating)
    }
}
