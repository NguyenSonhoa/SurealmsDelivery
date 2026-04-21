package me.sanenuyan.surealmDelivery

import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

class SurealmDelivery : JavaPlugin(), CommandExecutor, TabCompleter {

    lateinit var deliveryConfig: DeliveryConfig
    lateinit var deliveryManager: DeliveryManager
    lateinit var deliveryGUI: DeliveryGUI
    lateinit var leaderboardGUI: LeaderboardGUI

    lateinit var dataManager: DataManager

    override fun onEnable() {

        saveDefaultConfig()
        deliveryConfig = DeliveryConfig(config)

        deliveryManager = DeliveryManager(this)
        deliveryGUI = DeliveryGUI(this)
        leaderboardGUI = LeaderboardGUI(this)

        dataManager = DataManager(this)

        val pluginData = dataManager.loadData()
        deliveryManager.loadDeliveries(pluginData.deliveries.toMutableMap())
        deliveryManager.loadPlayerStats(pluginData.playerStats.toMutableMap())
        logger.info("Generating initial deliveries for all online players...")

        Bukkit.getPluginManager().registerEvents(DeliveryListener(this), this)
        Bukkit.getPluginManager().registerEvents(LeaderboardGUIListener(this), this)
        for (player in Bukkit.getOnlinePlayers()) {
            deliveryManager.generateNewDeliveries(player, true)
        }
        logger.info("Initial delivery generation complete.")

        getCommand("delivery")?.let {
            it.setExecutor(this)
            it.tabCompleter = this
        }
        getCommand("deliveryadmin")?.let {
            it.setExecutor(DeliveryAdminCommand(this))
            it.tabCompleter = this
        }

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            SurealmDeliveryExpansion(this).register()
        }

        startTasks()

        logger.info("SurealmDelivery has been enabled!")
    }

    override fun onDisable() {

        logger.info("Saving plugin data...")
        dataManager.saveData(deliveryManager.activeDeliveries, deliveryManager.playerStats)
        logger.info("Plugin data saved.")

        Bukkit.getScheduler().cancelTasks(this)
        logger.info("SurealmDelivery has been disabled.")
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        when (command.name.lowercase()) {
            "delivery" -> {
                if (args.isEmpty()) {
                    if (sender is Player) {
                        deliveryManager.generateNewDeliveries(sender)
                        deliveryGUI.open(sender)
                    } else {
                        sender.sendMessage("This command can only be used by players.")
                    }
                    return true
                }

                when (args[0].lowercase()) {
                    "top" -> {
                        if (sender is Player) {
                            leaderboardGUI.openLeaderboard(sender)
                        } else {
                            sender.sendMessage("This command can only be used by players.")
                        }
                        return true
                    }
                    "create" -> {
                        if (sender.hasPermission("surealmdelivery.admin")) {
                            if (sender is Player) {
                                logger.info("Command /delivery create executed by ${sender.name}")
                                logger.info("Before clearDeliveries: Player ${sender.name} has ${deliveryManager.getDeliveries(sender).size} deliveries.")

                                deliveryManager.clearDeliveries(sender.uniqueId)
                                logger.info("After clearDeliveries: Player ${sender.name} has ${deliveryManager.getDeliveries(sender).size} deliveries.")

                                deliveryManager.generateNewDeliveries(sender, true)

                                logger.info("After generateNewDeliveries: Player ${sender.name} has ${deliveryManager.getDeliveries(sender).size} deliveries.")
                                sender.sendMessage("§aNew deliveries have been created and refreshed!")
                            } else {
                                sender.sendMessage("This command can only be used by players.")
                            }
                        } else {
                            sender.sendMessage("§cYou do not have permission to use this command.")
                        }
                        return true
                    }
                    "reload" -> {
                        if (sender.hasPermission("surealmdelivery.admin")) {
                            Bukkit.getScheduler().cancelTasks(this)
                            reloadConfig()
                            deliveryConfig = DeliveryConfig(config)
                            startTasks()
                            sender.sendMessage("§aConfiguration reloaded successfully!")
                        } else {
                            sender.sendMessage("§cYou do not have permission to use this command.")
                        }
                        return true
                    }
                    "open" -> {
                        if (sender.hasPermission("surealmdelivery.admin")) {
                            if (args.size < 2) {
                                sender.sendMessage("§cUsage: /delivery open <player>")
                                return true
                            }
                            val targetPlayer = Bukkit.getPlayer(args[1])
                            if (targetPlayer != null) {
                                deliveryManager.generateNewDeliveries(targetPlayer)
                                deliveryGUI.open(targetPlayer)
                                sender.sendMessage("§aOpened delivery GUI for ${targetPlayer.name}.")
                            } else {
                                sender.sendMessage("§cCould not find player '${args[1]}'.")
                            }
                        } else {
                            sender.sendMessage("§cYou do not have permission to use this command.")
                        }
                        return true
                    }
                    else -> {
                        sender.sendMessage("§cUsage: /delivery [top|create|reload|open <player>]")
                        return true
                    }
                }
            }
            "deliveryadmin" -> {
                return getCommand("deliveryadmin")?.executor?.onCommand(sender, command, label, args) ?: false
            }
        }
        return false
    }

    override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): List<String> {
        val completions = mutableListOf<String>()
        if (command.name.equals("delivery", ignoreCase = true)) {
            if (args.size == 1) {
                val playerCommands = listOf("top")
                completions.addAll(playerCommands.filter { it.startsWith(args[0], ignoreCase = true) })
                if (sender.hasPermission("surealmdelivery.admin")) {
                    completions.addAll(listOf("create", "reload", "open").filter { it.startsWith(args[0], ignoreCase = true) })
                }
            } else if (args.size == 2 && args[0].equals("open", ignoreCase = true) && sender.hasPermission("surealmdelivery.admin")) {
                completions.addAll(Bukkit.getOnlinePlayers().map { it.name }.filter { it.startsWith(args[1], ignoreCase = true) })
            }
        } else if (command.name.equals("deliveryadmin", ignoreCase = true)) {
            if (sender.hasPermission("surealmdelivery.admin")) {
                if (args.size == 1) {
                    completions.addAll(listOf("setxp", "setrankxp", "resetdeliveries", "top").filter { it.startsWith(args[0], ignoreCase = true) })
                } else if (args.size == 2) {
                    completions.addAll(Bukkit.getOnlinePlayers().map { it.name }.filter { it.startsWith(args[1], ignoreCase = true) })
                } else if (args.size == 3 && args[0].equals("setrankxp", ignoreCase = true)) {
                    completions.addAll(deliveryConfig.rankingSystem.ranks.keys.filter { it.startsWith(args[2], ignoreCase = true) })
                }
            }
        }
        return completions
    }

    private fun startTasks() {

        server.scheduler.runTaskTimer(this, Runnable {
            deliveryManager.tick()
        }, 20L, 20L)

        server.scheduler.runTaskTimer(this, Runnable {
            server.onlinePlayers.forEach {
                logger.info("Scheduled task: Generating deliveries for ${it.name}. Current deliveries: ${deliveryManager.getDeliveries(it).size}")
                deliveryManager.generateNewDeliveries(it)
                logger.info("Scheduled task: After generation for ${it.name}. Current deliveries: ${deliveryManager.getDeliveries(it).size}")
            }
        }, 20L, deliveryConfig.deliveryIntervalTicks)

        server.scheduler.runTaskTimer(this, Runnable {
            logger.info("Auto-saving plugin data...")
            dataManager.saveData(deliveryManager.activeDeliveries, deliveryManager.playerStats)
            logger.info("Plugin data auto-saved.")
        }, 6000L, 6000L)

    }
}