package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.model.UiOptionsDto
import com.example.ui.SuqiViewModel

/**
 * Server-driven option lists (item-type emojis/groups, staff tiers, staff roles, broadcast audiences,
 * platform-switch groups) from GET config/ui-options. The screen renders [UiOptionsDto] defaults until
 * the response arrives, and keeps them when the call fails (offline / older server).
 */
@Composable
fun rememberUiOptions(viewModel: SuqiViewModel): UiOptionsDto {
    var options by remember { mutableStateOf(viewModel.cachedUiOptions ?: UiOptionsDto()) }
    LaunchedEffect(Unit) {
        val res = viewModel.repository.getUiOptions()
        res.data?.let {
            options = it
            viewModel.cachedUiOptions = it
        }
    }
    return options
}

/** Title-cases an unknown server code (e.g. "NEW_TIER" -> "New Tier") when no localized label exists. */
fun codeFallbackLabel(code: String): String =
    code.lowercase().split('_', ' ').filter { it.isNotBlank() }.joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
