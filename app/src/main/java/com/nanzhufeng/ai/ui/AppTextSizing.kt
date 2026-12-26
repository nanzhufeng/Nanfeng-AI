package com.nanzhufeng.ai.ui

internal const val ConversationStandardFontSizeSp = 16.5f
internal const val ConversationTextScaleFactor = 0.99f

internal fun composerNativeTextSizeSp(appTextScale: Float): Float =
    ConversationStandardFontSizeSp * ConversationTextScaleFactor * appTextScale
