package me.sanenuyan.surealmDelivery

import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class DeliveryAdminCommand(private val plugin: SurealmDelivery) : CommandExecutor {

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        if (!sender.hasPermission("surealmdelivery.admin")) {
            sender.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.noPermission))
            return true
        }

        if (args.isEmpty()) {
            sender.sendMessage("§cUsage: /deliveryadmin <top|setxp|setrankxp> [player] [value] | /deliveryadmin resetdeliveries <player|all>")
            return true
        }

        val subCommand = args[0].lowercase()

        when (subCommand) {
            "top" -> {
                val targetName = if (args.size > 1) args[1] else sender.name
                val targetPlayer = Bukkit.getPlayer(targetName)
                if (targetPlayer == null) {
                    sender.sendMessage("§cPlayer not found: $targetName")
                    return true
                }
                plugin.leaderboardGUI.openLeaderboard(targetPlayer)
                if (sender.name != targetPlayer.name) {
                    sender.sendMessage("§aOpened leaderboard for ${targetPlayer.name}.")
                }
                return true
            }
            "setxp", "setrankxp" -> {
                if (args.size < 2) {
                    sender.sendMessage("§cUsage: /deliveryadmin $subCommand <player> <value>")
                    return true
                }
                val playerName = args[1]
                val player = Bukkit.getPlayer(playerName)
                if (player == null) {
                    sender.sendMessage("§cPlayer not found: $playerName")
                    return true
                }

                when (subCommand) {
                    "setxp" -> {
                        if (args.size < 3) {
                            sender.sendMessage("§cUsage: /deliveryadmin setxp <player> <amount>")
                            return true
                        }
                        val amount = args[2].toIntOrNull()
                        if (amount == null || amount < 0) {
                            sender.sendMessage("§cInvalid XP amount.")
                            return true
                        }
                        val stats = plugin.deliveryManager.getPlayerStats(player)
                        val maxRankXp = plugin.deliveryConfig.rankingSystem.ranks.values.maxOfOrNull { it.requiredXp }
                        if (maxRankXp != null) {
                            stats.xp = amount.coerceAtMost(maxRankXp)
                        } else {
                            stats.xp = amount
                        }
                        sender.sendMessage("§aSet ${player.name}'s XP to ${stats.xp}.")
                    }
                    "setrankxp" -> {
                        if (args.size < 3) {
                            sender.sendMessage("§cUsage: /deliveryadmin setrankxp <player> <rankKey>")
                            return true
                        }
                        val rankKey = args[2]
                        val rankConfig = plugin.deliveryConfig.rankingSystem.ranks[rankKey]
                        if (rankConfig == null) {
                            sender.sendMessage("§cInvalid rank key: $rankKey")
                            return true
                        }
                        val stats = plugin.deliveryManager.getPlayerStats(player)
                        stats.xp = rankConfig.requiredXp
                        sender.sendMessage("§aSet ${player.name}'s XP to ${stats.xp} (corresponding to rank $rankKey).")
                    }
                }
            }
            "resetdeliveries" -> {
                if (args.size < 2) {
                    sender.sendMessage("§cUsage: /deliveryadmin resetdeliveries <player|all>")
                    return true
                }
                val target = args[1].lowercase()
                if (target == "all") {
                    plugin.deliveryManager.resetAllPlayerDeliveries()
                    sender.sendMessage("§aReset all players' total completed deliveries.")
                } else {
                    val player = Bukkit.getPlayer(target)
                    if (player == null) {
                        sender.sendMessage("§cPlayer not found: $target")
                        return true
                    }
                    val stats = plugin.deliveryManager.getPlayerStats(player)
                    stats.completedDeliveries = 0
                    sender.sendMessage("§aReset ${player.name}'s total completed deliveries.")
                }
                return true
            }
            else -> {
                sender.sendMessage("§cUnknown subcommand. Usage: /deliveryadmin <top|setxp|setrankxp> [player] [value] | /deliveryadmin resetdeliveries <player|all>")
                return true
            }
        }
        return true
    }
}
