package com.llamacpp.mobile.ui.theme

import androidx.compose.ui.graphics.Color

// Obsidian & Alabaster neutral palette with an emerald signal accent.

// ---- Light (Warm Alabaster) ---------------------------------------------
val LightBackground = Color(0xFFFAFAFA)
val LightForeground = Color(0xFF111113)
val LightCard = Color(0xFFFFFFFF)
val LightCardForeground = Color(0xFF111113)
val LightPrimary = Color(0xFF141417)
val LightPrimaryForeground = Color(0xFFFAFAFA)
val LightSecondary = Color(0xFFF1F1F4)
val LightSecondaryForeground = Color(0xFF18181B)
val LightMuted = Color(0xFFF3F3F6)
val LightMutedForeground = Color(0xFF6B6B76)
val LightDestructive = Color(0xFFDC2626)
val LightDestructiveForeground = Color(0xFFFFFFFF)
val LightBorder = Color(0xFFE4E4E7)
val LightInput = Color(0xFFDCDCE2)
val LightSidebar = Color(0xFFF5F5F7)
val LightSidebarForeground = Color(0xFF111113)
val LightCodeBackground = Color(0xFFF4F4F6)
val LightCodeForeground = Color(0xFF18181B)
val LightEmerald = Color(0xFF059669)
val LightEmeraldSoft = Color(0x18059669)

// ---- Dark (True Obsidian OLED) ------------------------------------------
val DarkBackground = Color(0xFF0B0B0D)
val DarkForeground = Color(0xFFF4F4F5)
val DarkCard = Color(0xFF131316)
val DarkCardForeground = Color(0xFFF4F4F5)
val DarkPrimary = Color(0xFFF4F4F5)
val DarkPrimaryForeground = Color(0xFF0B0B0D)
val DarkSecondary = Color(0xFF1C1C21)
val DarkSecondaryForeground = Color(0xFFF4F4F5)
val DarkMuted = Color(0xFF17171B)
val DarkMutedForeground = Color(0xFF8E8E9A)
val DarkDestructive = Color(0xFFEF4444)
val DarkDestructiveForeground = Color(0xFFFFFFFF)
val DarkBorder = Color(0x16FFFFFF)
val DarkInput = Color(0x24FFFFFF)
val DarkSidebar = Color(0xFF0F0F12)
val DarkSidebarForeground = Color(0xFFF4F4F5)
val DarkCodeBackground = Color(0xFF111114)
val DarkCodeForeground = Color(0xFFE4E4E7)
val DarkEmerald = Color(0xFF34D399)
val DarkEmeraldSoft = Color(0x2234D399)

/**
 * Extra design tokens exposed through [LocalLlamaColors] for hairline borders,
 * sidebar surfaces, code blocks, and emerald active/online states.
 */
data class LlamaColors(
    val sidebar: Color,
    val sidebarForeground: Color,
    val border: Color,
    val borderStrong: Color,
    val codeBackground: Color,
    val codeForeground: Color,
    val muted: Color,
    val mutedForeground: Color,
    val statusOnline: Color,
    val accentSoft: Color,
    val elevatedSurface: Color,
    val isDark: Boolean,
)

internal val LightLlamaColors = LlamaColors(
    sidebar = LightSidebar,
    sidebarForeground = LightSidebarForeground,
    border = LightBorder,
    borderStrong = LightInput,
    codeBackground = LightCodeBackground,
    codeForeground = LightCodeForeground,
    muted = LightMuted,
    mutedForeground = LightMutedForeground,
    statusOnline = LightEmerald,
    accentSoft = LightEmeraldSoft,
    elevatedSurface = LightCard,
    isDark = false,
)

internal val DarkLlamaColors = LlamaColors(
    sidebar = DarkSidebar,
    sidebarForeground = DarkSidebarForeground,
    border = DarkBorder,
    borderStrong = DarkInput,
    codeBackground = DarkCodeBackground,
    codeForeground = DarkCodeForeground,
    muted = DarkMuted,
    mutedForeground = DarkMutedForeground,
    statusOnline = DarkEmerald,
    accentSoft = DarkEmeraldSoft,
    elevatedSurface = DarkCard,
    isDark = true,
)
