package com.alcodb.optimizer.common.compose.theme

import androidx.compose.ui.graphics.Color

// ========================================================================================
// Светлая схема: фирменный тёмно-красный, тёплый фон и персиковые поверхности.
// ========================================================================================
internal val LightPrimary = Color(0xFF8C0006)
internal val LightOnPrimary = Color(0xFFFFFFFF)
internal val LightPrimaryContainer = Color(0xFFDE2D26)
internal val LightOnPrimaryContainer = Color(0xFFFFFFFF)
internal val LightInversePrimary = Color(0xFFFF7060)
internal val LightSecondaryContainer = Color(0xFFFFDBD0)
internal val LightOnSecondaryContainer = Color(0xFF663526)
internal val LightBackground = Color(0xFFFFF8F6)
internal val LightOnBackground = Color(0xFF40170A)
internal val LightSurfaceVariant = Color(0xFFFFDBD0)
internal val LightOnSurfaceVariant = Color(0xFF663526)
internal val LightOutline = Color(0xFF88513F)
internal val LightOutlineVariant = Color(0xFFA86B59)
internal val LightError = Color(0xFF85112F)
internal val LightOnError = Color(0xFFFFFFFF)
internal val LightErrorContainer = Color(0xFFFFCDD2)
internal val LightOnErrorContainer = Color(0xFF410002)
internal val LightInverseSurface = Color(0xFF1E0803)
internal val LightInverseOnSurface = Color(0xFFE9BAAD)
internal val LightTertiary = Color(0xFF8A5300)
internal val LightOnTertiary = Color(0xFFFFFFFF)
internal val LightTertiaryContainer = Color(0xFFFFE0B2)
internal val LightOnTertiaryContainer = Color(0xFF2B1700)

// ========================================================================================
// Тёмная схема: пастельный брендовый акцент на почти чёрном фоне.
// ========================================================================================
internal val DarkPrimary = Color(0xFFFFB4A8)
internal val DarkOnPrimary = Color(0xFF690005)
internal val DarkPrimaryContainer = Color(0xFFBA1A1A)
internal val DarkOnPrimaryContainer = Color(0xFFFFDAD6)
internal val DarkInversePrimary = Color(0xFFFFB4A8)
internal val DarkSecondaryContainer = Color(0xFF3A2A24)
internal val DarkOnSecondaryContainer = Color(0xFFE9BAAD)
internal val DarkBackground = Color(0xFF121212)
internal val DarkOnBackground = Color(0xFFE6E1E5)
internal val DarkSurfaceVariant = Color(0xFF1C1B1F)
internal val DarkOnSurfaceVariant = Color(0xFFCAC4D0)
internal val DarkOutline = Color(0xFF938F99)
internal val DarkOutlineVariant = Color(0xFF49454F)
internal val DarkError = Color(0xFFFFB4AB)
internal val DarkOnError = Color(0xFF690005)
internal val DarkErrorContainer = Color(0xFF5C1F1F)
internal val DarkOnErrorContainer = Color(0xFFFFDAD6)
internal val DarkInverseSurface = Color(0xFFE6E1E5)
internal val DarkInverseOnSurface = Color(0xFF313033)
internal val DarkTertiary = Color(0xFFFFB870)
internal val DarkOnTertiary = Color(0xFF4A2800)
internal val DarkTertiaryContainer = Color(0xFF5A3800)
internal val DarkOnTertiaryContainer = Color(0xFFFFDDB3)

// Кнопки верхнего бара и шапки диалога: белый круг и красная надпись в любой теме.
internal val InverseButtonContainer = Color(0xFFFFFFFF)
internal val InverseButtonContent = LightPrimaryContainer

/** Фон карточек: в тёмной теме заметно светлее фона экрана, как в CalendarKMP. */
internal val DarkCardBackground = DarkSurfaceVariant
internal val LightCardBackground = LightBackground
