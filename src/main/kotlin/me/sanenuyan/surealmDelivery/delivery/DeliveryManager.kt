package me.sanenuyan.surealmDelivery.delivery

import me.sanenuyan.surealmDelivery.ColorUtils
import me.sanenuyan.surealmDelivery.Delivery
import me.sanenuyan.surealmDelivery.delivery.DeliveryStatus
import me.sanenuyan.surealmDelivery.SurealmDelivery
import me.sanenuyan.surealmDelivery.RequiredItem
import net.Indyuce.mmoitems.MMOItems
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.Material
import java.util.*
import java.util.concurrent.ConcurrentHashMap

data class PlayerStats(
    var xp: Int = 0,
    var completedDeliveries: Int = 0,
    var failedDeliveries: Int = 0
)

class DeliveryManager(private val plugin: SurealmDelivery) {
    val activeDeliveries: ConcurrentHashMap<UUID, MutableList<Delivery>> = ConcurrentHashMap()
    val playerStats: ConcurrentHashMap<UUID, PlayerStats> = ConcurrentHashMap()

    fun getPlayerStats(player: Player): PlayerStats {
        return playerStats.getOrPut(player.uniqueId) { PlayerStats() }
    }

    fun getPlayerStats(uuid: UUID): PlayerStats {
        return playerStats.getOrPut(uuid) { PlayerStats() }
    }

    fun createDelivery(player: Player, delivery: Delivery) {
        activeDeliveries.computeIfAbsent(player.uniqueId) { mutableListOf() }.add(delivery)
        player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.deliveryAssigned))
    }

    fun getActiveDelivery(player: Player): Delivery? {
        return activeDeliveries[player.uniqueId]?.firstOrNull()
    }

    fun completeDelivery(player: Player) {
        val playerDeliveries = activeDeliveries[player.uniqueId] ?: return
        val delivery = playerDeliveries.firstOrNull() ?: return

        if (!hasRequiredItems(player, delivery.order.requiredItems)) {
            player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.deliveryFailed))

            return
        }

        removeRequiredItems(player, delivery.order.requiredItems)
        playerDeliveries.removeFirstOrNull()

        if (playerDeliveries.isEmpty()) {
            activeDeliveries.remove(player.uniqueId)
        }
        delivery.status = DeliveryStatus.COMPLETED
        player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.deliveryCompleted))

        val stats = getPlayerStats(player)
        stats.completedDeliveries++
        stats.xp += delivery.xpReward
    }

    fun failDelivery(player: Player) {
        val playerDeliveries = activeDeliveries[player.uniqueId] ?: return
        val delivery = playerDeliveries.removeFirstOrNull() ?: return
        if (playerDeliveries.isEmpty()) {
            activeDeliveries.remove(player.uniqueId)
        }
        delivery.status = DeliveryStatus.FAILED
        player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.deliveryFailed))

        val stats = getPlayerStats(player)
        stats.failedDeliveries++
    }

    fun cancelDelivery(player: Player) {
        activeDeliveries.remove(player.uniqueId)
        player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.deliveryCancelled))
    }

    fun loadDeliveries(deliveries: Map<UUID, MutableList<Delivery>>) {
        activeDeliveries.clear()
        activeDeliveries.putAll(deliveries)
    }

    fun loadPlayerStats(stats: Map<UUID, PlayerStats>) {
        playerStats.clear()
        playerStats.putAll(stats)
    }

    fun getRank(player: Player): String {
        val xp = getPlayerStats(player).xp
        val ranks = plugin.deliveryConfig.rankingSystem.ranks.entries.sortedByDescending { it.value.requiredXp }

        for ((_, rank) in ranks) {
            if (xp >= rank.requiredXp) {
                return rank.displayName
            }
        }

        val defaultRank = plugin.deliveryConfig.rankingSystem.ranks.values.minByOrNull { it.requiredXp }
        return defaultRank?.displayName ?: "Unranked"
    }

    fun getNextRankXp(player: Player): Int {
        val currentXp = getPlayerStats(player).xp
        val ranks = plugin.deliveryConfig.rankingSystem.ranks.entries.sortedBy { it.value.requiredXp }

        for ((_, rankConfig) in ranks) {
            if (rankConfig.requiredXp > currentXp) {
                return rankConfig.requiredXp - currentXp
            }
        }
        return -1

    }

    fun getPlayerRankKey(player: Player): String? {
        val xp = getPlayerStats(player).xp

        val ranks = plugin.deliveryConfig.rankingSystem.ranks.entries.sortedByDescending { it.value.requiredXp }
        for ((key, rank) in ranks) {
            if (xp >= rank.requiredXp) {
                return key
            }
        }
        return null

    }

    fun isRankSufficient(player: Player, requiredRankKey: String): Boolean {
        val playerRankKey = getPlayerRankKey(player) ?: return false

        val rankSystem = plugin.deliveryConfig.rankingSystem.ranks
        val playerRank = rankSystem[playerRankKey] ?: return false
        val requiredRank = rankSystem[requiredRankKey] ?: return false

        return playerRank.requiredXp >= requiredRank.requiredXp
    }

    private fun hasRequiredItems(player: Player, items: List<RequiredItem>): Boolean {
        val playerInventory = player.inventory

        for (requiredItem in items) {
            var foundAmount = 0
            var itemVerified = false

            if (requiredItem.nexoId != null) {
                try {
                    for (inventoryItem in playerInventory.contents) {
                        if (inventoryItem == null || inventoryItem.type == Material.AIR) continue
                        val inventoryNexoId = com.nexomc.nexo.api.NexoItems.idFromItem(inventoryItem)
                        if (inventoryNexoId != null && inventoryNexoId == requiredItem.nexoId) {
                            foundAmount += inventoryItem.amount
                        }
                    }
                    if (foundAmount >= requiredItem.amount) {
                        itemVerified = true
                    } else {
                        plugin.logger.warning("Nexo item '${requiredItem.nexoId}' not found in player inventory or insufficient amount. Found: $foundAmount, Required: ${requiredItem.amount}")
                    }
                } catch (e: NoClassDefFoundError) {
                    plugin.logger.warning("NexoItems API not found. Cannot check for Nexo item: ${requiredItem.nexoId}. Attempting material fallback if available.")
                } catch (e: NoSuchMethodError) {
                    plugin.logger.warning("NexoItems.getNexoItemId method not found. Falling back to isSimilar for Nexo item: ${requiredItem.nexoId}.")
                    val nexoItem = com.nexomc.nexo.api.NexoItems.itemFromId(requiredItem.nexoId)?.build()
                    if (nexoItem != null) {
                        for (inventoryItem in playerInventory.contents) {
                            if (inventoryItem == null || inventoryItem.type == Material.AIR) continue
                            if (inventoryItem.isSimilar(nexoItem)) {
                                foundAmount += inventoryItem.amount
                            }
                        }
                        if (foundAmount >= requiredItem.amount) {
                            itemVerified = true
                        } else {
                            plugin.logger.warning("Nexo item '${requiredItem.nexoId}' (via isSimilar fallback) not found in player inventory or insufficient amount. Found: $foundAmount, Required: ${requiredItem.amount}")
                        }
                    } else {
                        plugin.logger.warning("Could not build Nexo item from ID '${requiredItem.nexoId}'.")
                    }
                }
            } else if (requiredItem.mmoitemType != null && requiredItem.mmoitemId != null) {
                try {
                    for (inventoryItem in playerInventory.contents) {
                        if (inventoryItem == null || inventoryItem.type == Material.AIR) continue

                        val itemType = MMOItems.getTypeName(inventoryItem)
                        val itemId = MMOItems.getID(inventoryItem)

                        if (itemType != null && itemId != null &&
                            itemType.equals(requiredItem.mmoitemType, ignoreCase = true) &&
                            itemId.equals(requiredItem.mmoitemId, ignoreCase = true)) {
                            foundAmount += inventoryItem.amount
                        }
                    }

                    if (foundAmount >= requiredItem.amount) {
                        itemVerified = true
                    }
                } catch (e: NoClassDefFoundError) {
                    plugin.logger.warning("MMOItems API not found. Cannot check for MMOItem: ${requiredItem.mmoitemType}:${requiredItem.mmoitemId}. Attempting material fallback if available.")
                }
            }

            if (!itemVerified && requiredItem.material != null) {
                foundAmount = 0

                for (inventoryItem in playerInventory.contents) {
                    if (inventoryItem == null || inventoryItem.type == Material.AIR) continue
                    if (inventoryItem.type == Material.valueOf(requiredItem.material.uppercase())) {
                        foundAmount += inventoryItem.amount
                    }
                }
                if (foundAmount >= requiredItem.amount) {
                    itemVerified = true
                }
            }

            if (!itemVerified) {
                return false
            }
        }
        return true
    }

    private fun removeRequiredItems(player: Player, items: List<RequiredItem>) {
        val playerInventory = player.inventory

        for (requiredItem in items) {
            var amountToRemove = requiredItem.amount
            val itemsToRemove = mutableListOf<ItemStack>()
            var removedSuccessfully = false

            if (requiredItem.nexoId != null) {
                try {
                    for (inventoryItem in playerInventory.contents) {
                        if (inventoryItem == null || inventoryItem.type == Material.AIR) continue

                        val inventoryNexoId = com.nexomc.nexo.api.NexoItems.idFromItem(inventoryItem)
                        if (inventoryNexoId != null && inventoryNexoId == requiredItem.nexoId) {
                            val currentAmount = inventoryItem.amount
                            if (currentAmount <= amountToRemove) {
                                itemsToRemove.add(inventoryItem)
                                amountToRemove -= currentAmount
                            } else {
                                inventoryItem.amount -= amountToRemove
                                amountToRemove = 0
                            }
                        }
                        if (amountToRemove <= 0) break
                    }
                    if (amountToRemove <= 0) {

                        removedSuccessfully = true
                    } else {
                        plugin.logger.warning("Failed to remove all of Nexo item '${requiredItem.nexoId}'. Remaining: $amountToRemove")
                    }
                } catch (e: NoClassDefFoundError) {
                    plugin.logger.warning("NexoItems API not found. Cannot remove Nexo item: ${requiredItem.nexoId}. Attempting material fallback if available.")
                } catch (e: NoSuchMethodError) {
                    plugin.logger.warning("NexoItems.getNexoItemId method not found. Falling back to isSimilar for Nexo item: ${requiredItem.nexoId}.")
                    val nexoItem = com.nexomc.nexo.api.NexoItems.itemFromId(requiredItem.nexoId)?.build()
                    if (nexoItem != null) {
                        for (inventoryItem in playerInventory.contents) {
                            if (inventoryItem == null || inventoryItem.type == Material.AIR) continue

                            if (inventoryItem.isSimilar(nexoItem)) {
                                val currentAmount = inventoryItem.amount
                                if (currentAmount <= amountToRemove) {
                                    itemsToRemove.add(inventoryItem)
                                    amountToRemove -= currentAmount
                                } else {
                                    inventoryItem.amount -= amountToRemove
                                    amountToRemove = 0
                                }
                            }
                            if (amountToRemove <= 0) break
                        }
                        if (amountToRemove <= 0) {

                            removedSuccessfully = true
                        } else {
                            plugin.logger.warning("Failed to remove all of Nexo item '${requiredItem.nexoId}' (via isSimilar fallback). Remaining: $amountToRemove")
                        }
                    }
                    else {
                        plugin.logger.warning("Could not build Nexo item from ID '${requiredItem.nexoId}'.")
                    }
                }
            } else if (requiredItem.mmoitemType != null && requiredItem.mmoitemId != null) {
                try {
                    for (inventoryItem in playerInventory.contents) {
                        if (inventoryItem == null || inventoryItem.type == Material.AIR) continue
                        if (amountToRemove <= 0) break

                        val itemType = MMOItems.getTypeName(inventoryItem)
                        val itemId = MMOItems.getID(inventoryItem)

                        if (itemType != null && itemId != null &&
                            itemType.equals(requiredItem.mmoitemType, ignoreCase = true) &&
                            itemId.equals(requiredItem.mmoitemId, ignoreCase = true)) {

                            val currentAmount = inventoryItem.amount
                            if (currentAmount <= amountToRemove) {
                                itemsToRemove.add(inventoryItem)
                                amountToRemove -= currentAmount
                            } else {
                                inventoryItem.amount -= amountToRemove
                                amountToRemove = 0
                            }
                        }
                    }

                    if (amountToRemove <= 0) {
                        removedSuccessfully = true
                    } else {
                        plugin.logger.warning("Failed to remove all of MMOItem '${requiredItem.mmoitemType}:${requiredItem.mmoitemId}'. Remaining: $amountToRemove")
                    }
                } catch (e: NoClassDefFoundError) {
                    plugin.logger.warning("MMOItems API not found. Cannot remove MMOItem: ${requiredItem.mmoitemType}:${requiredItem.mmoitemId}. Attempting material fallback if available.")
                }
            }

            if (!removedSuccessfully && requiredItem.material != null) {
                amountToRemove = requiredItem.amount

                itemsToRemove.clear()

                for (inventoryItem in playerInventory.contents) {
                    if (inventoryItem == null || inventoryItem.type == Material.AIR) continue

                    if (inventoryItem.type == Material.valueOf(requiredItem.material.uppercase())) {
                        val currentAmount = inventoryItem.amount
                        if (currentAmount <= amountToRemove) {
                            itemsToRemove.add(inventoryItem)
                            amountToRemove -= currentAmount
                        } else {
                            inventoryItem.amount -= amountToRemove
                            amountToRemove = 0
                        }
                    }
                    if (amountToRemove <= 0) break
                }
            }

            for (item in itemsToRemove) {
                playerInventory.remove(item)
            }
        }
    }

    fun tick() {
    }

//    fun generateNewDeliveries(player: Player) {
//}
}

