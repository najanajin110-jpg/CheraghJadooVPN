package com.quantorix.app

/**
 * Accepts only Android plain-text share intents. No network or URI opening occurs here.
 */
object SharedTextParser {
    fun extract(action: String?, mimeType: String?, text: CharSequence?): String? {
        if (action != "android.intent.action.SEND" || mimeType != "text/plain") return null
        return text?.toString()?.takeIf { it.isNotBlank() }
    }
}
