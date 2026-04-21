package me.sanenuyan.surealmDelivery

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent

class LeaderboardGUIListener(private val plugin: SurealmDelivery) : Listener {

    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        val topInventory = player.openInventory.topInventory
        if (plugin.leaderboardGUI.isLeaderboardInventory(topInventory)) {

            event.isCancelled = true

            val clickedSlot = event.slot
            val config = plugin.deliveryConfig.leaderboardGui

            val clickedButton = config.customButtons.find { it.slot == clickedSlot }
            clickedButton?.actions?.forEach { action ->
                val command = action.replace("{player}", player.name)
                if (command.startsWith("[player]")) {
                    player.performCommand(command.substring("[player]".length).trim())
                } else if (command.startsWith("[console]")) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.substring("[console]".length).trim())
                } else {

                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)
                }
            }
        }
    }
}

