package me.sanenuyan.surealmDelivery

import net.md_5.bungee.api.ChatColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

class DeliveryListener(private val plugin: SurealmDelivery) : Listener {

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        plugin.deliveryManager.lastGenerationTime.putIfAbsent(player.uniqueId, System.currentTimeMillis())
    }
    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        // lam sau
    }
    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        if (ColorUtils.translateHexColorCodes(event.view.title) != ColorUtils.translateHexColorCodes(plugin.deliveryConfig.guiTitle)) return
        if (event.currentItem == null) return
        event.isCancelled = true
        val player = event.whoClicked as Player
        val clickedSlot = event.rawSlot
        plugin.deliveryConfig.customButtons.forEach { buttonConfig ->
            if (clickedSlot == buttonConfig.slot) {
                val commandToExecute = buttonConfig.command.replace("%player%", player.name)
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commandToExecute)
                if (buttonConfig.closeOnClick) {
                    player.closeInventory()
                }
                return@onInventoryClick

            }
        }
        val deliverySlots = plugin.deliveryConfig.guiSlots
        val deliveryIndex = deliverySlots.indexOf(clickedSlot)
        if (deliveryIndex != -1) {
            val deliveries = plugin.deliveryManager.getDeliveries(player)
            if (deliveryIndex < deliveries.size) {
                val delivery = deliveries[deliveryIndex]
                when {
                    !delivery.isInProgress && event.isLeftClick -> {
                        val order = delivery.order
                        order.requiredRank?.let { requiredRank ->
                            if (!plugin.deliveryManager.isRankSufficient(player, requiredRank)) {
                                player.closeInventory()
                                val message = plugin.deliveryConfig.messages.deliveryNoRank
                                    .replace("{rank}", requiredRank)
                                player.sendMessage(ColorUtils.translateHexColorCodes(message))
                                return@onInventoryClick
                            }
                        }
                        plugin.deliveryManager.acceptDelivery(player, delivery)
                        plugin.deliveryGUI.open(player)
                    }
                    delivery.isInProgress && event.isLeftClick -> {

                        plugin.deliveryManager.completeDelivery(player, delivery)

                    }
                    delivery.isInProgress && event.isRightClick -> {

                        plugin.deliveryManager.cancelDelivery(player, delivery)
                        plugin.deliveryGUI.open(player)

                    }
                }
            }
        }
    }
}

