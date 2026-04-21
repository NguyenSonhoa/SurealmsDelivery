
package me.sanenuyan.surealmDelivery

import net.md_5.bungee.api.ChatColor
import java.util.regex.Pattern

object ColorUtils {

    private val HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})")

    fun translateHexColorCodes(message: String): String {
        var translatedMessage = message
        val matcher = HEX_PATTERN.matcher(translatedMessage)
        val buffer = StringBuffer()

        while (matcher.find()) {
            val hexCode = matcher.group(1)
            val replacement = ChatColor.of("#$hexCode").toString()
            matcher.appendReplacement(buffer, replacement)
        }

        matcher.appendTail(buffer)
        translatedMessage = buffer.toString()

        return ChatColor.translateAlternateColorCodes('&', translatedMessage)
    }

//    fun stripColor(message: String): String {
//        return message.replace("§[0-9a-fk-or]".toRegex(), "")
//    }
}
