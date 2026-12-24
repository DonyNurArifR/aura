package com.aura.app.ui.screens

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

internal fun clipEntryOf(text: String) = ClipEntry(ClipData.newPlainText("AURA", text))
