package me.sanenuyan.surealmDelivery

import me.sanenuyan.surealmDelivery.DeliveryManager
import me.clip.placeholderapi.expansion.PlaceholderExpansion
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player
import java.util.concurrent.TimeUnit

class SurealmDeliveryExpansion(private val plugin: SurealmDelivery) : PlaceholderExpansion() {

    override fun getIdentifier(): String {
        return "surealmdelivery"
    }

    override fun getAuthor(): String {
        return plugin.description.authors.joinToString(", ")
    }

    override fun getVersion(): String {
        return plugin.description.version
    }

    override fun persist(): Boolean {
        return true

    }

    override fun onPlaceholderRequest(player: Player, params: String): String? {
        return when {
            params.startsWith("time_remaining_") -> {
                val deliveryId = params.substringAfter("time_remaining_")
                val delivery = plugin.deliveryManager.activeDeliveries[player.uniqueId]?.firstOrNull()
                if (delivery != null && delivery.id == deliveryId) {
                    val remainingTimeSeconds = delivery.timeLimitSeconds - (System.currentTimeMillis() / 1000 - delivery.assignedTime)
                    if (remainingTimeSeconds > 0) {
                        val hours = TimeUnit.SECONDS.toHours(remainingTimeSeconds)
                        val minutes = TimeUnit.SECONDS.toMinutes(remainingTimeSeconds) - TimeUnit.HOURS.toMinutes(hours)
                        val seconds = TimeUnit.SECONDS.toSeconds(remainingTimeSeconds) - TimeUnit.MINUTES.toSeconds(minutes) - TimeUnit.HOURS.toSeconds(hours)

                        when {
                            hours > 0 -> String.format("%dh %dm %ds", hours, minutes, seconds)
                            minutes > 0 -> String.format("%dm %ds", minutes, seconds)
                            else -> String.format("%ds", seconds)
                        }
                    } else {
                        "0s"
                    }
                } else {
                    "N/A"
                }
            }
            params == "next_delivery_time" -> {
                val playerUUID = player.uniqueId
                val lastGen = plugin.deliveryManager.lastGenerationTime[playerUUID] ?: 0L
                val intervalMillis = plugin.deliveryConfig.deliveryIntervalTicks * 50
                val now = System.currentTimeMillis()
                val remainingMillis = (lastGen + intervalMillis) - now
                if (remainingMillis > 0) {
                    val seconds = remainingMillis / 1000
                    val hours = seconds / 3600
                    val minutes = (seconds % 3600) / 60
                    val secs = seconds % 60
                    when {
                        hours > 0 -> String.format("%dh %dm %ds", hours, minutes, secs)
                        minutes > 0 -> String.format("%dm %ds", minutes, secs)
                        else -> String.format("%ds", secs)
                    }
                } else {
                    "0s"
                }
            }
            params == "current_delivery_id" -> {
                plugin.deliveryManager.activeDeliveries[player.uniqueId]?.firstOrNull()?.id ?: "N/A"
            }
            params == "completed_deliveries" -> {
                plugin.deliveryManager.getPlayerStats(player).completedDeliveries.toString()
            }
            params == "failed_deliveries" -> {
                plugin.deliveryManager.getPlayerStats(player).failedDeliveries.toString()
            }
            params == "xp" -> {
                plugin.deliveryManager.getPlayerStats(player).xp.toString()
            }
            params == "rank" -> {
                plugin.deliveryManager.getRank(player)
            }
            params == "total_completed_deliveries" -> {
                plugin.deliveryManager.getTotalCompletedDeliveries().toString()
            }
            params.startsWith("total_completed_deliveries_top_") && params.endsWith("_name") -> {
                val rankString = params.removePrefix("total_completed_deliveries_top_").removeSuffix("_name")
                val rank = rankString.toIntOrNull()
                if (rank != null && rank in 1..50) {
                    plugin.deliveryManager.getTopPlayerName(rank) ?: "N/A"
                } else {
                    null
                }
            }
            params.startsWith("total_completed_deliveries_top_") -> {
                val rank = params.substringAfter("total_completed_deliveries_top_").toIntOrNull()
                if (rank != null && rank in 1..50) {
                    plugin.deliveryManager.getTopPlayerFormatted(rank) ?: "N/A"
                } else {
                    null
                }
            }
            else -> null
        }
    }
}

