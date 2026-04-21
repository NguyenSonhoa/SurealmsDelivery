package me.sanenuyan.surealmDelivery

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.util.UUID
import kotlin.random.Random
import java.util.concurrent.ConcurrentHashMap

import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.meta.SkullMeta

class DeliveryManager(private val plugin: SurealmDelivery) {

    internal val activeDeliveries = ConcurrentHashMap<UUID, MutableList<Delivery>>()
    internal val playerStats = ConcurrentHashMap<UUID, PlayerStats>()

    val lastGenerationTime = ConcurrentHashMap<UUID, Long>()

    private val playerGenerationLocks = ConcurrentHashMap<UUID, Any>()

    fun getLeaderboard(): List<Pair<UUID, PlayerStats>> {
        return playerStats.entries
            .map { it.key to it.value }
            .sortedByDescending { it.second.completedDeliveries }
    }

    fun getDeliveries(player: Player): List<Delivery> {
        return activeDeliveries.getOrDefault(player.uniqueId, emptyList())
    }
    fun getNextDeliveryMillis(player: Player): Long {
        val lastGen = lastGenerationTime[player.uniqueId] ?: 0L
        val intervalMillis = plugin.deliveryConfig.deliveryIntervalTicks * 50L
        val now = System.currentTimeMillis()
        val nextTime = lastGen + intervalMillis
        return (nextTime - now).coerceAtLeast(0L)
    }

    fun generateNewDeliveries(player: Player) {
        generateNewDeliveries(player, false)
    }

    fun generateNewDeliveries(player: Player, force: Boolean = false) {
        val playerUUID = player.uniqueId
        val now = System.currentTimeMillis()
        val intervalMillis = plugin.deliveryConfig.deliveryIntervalTicks * 50
        val lastTime = lastGenerationTime[playerUUID] ?: 0L
        if (!force && now - lastTime < intervalMillis) return

        lastGenerationTime[playerUUID] = now
        val lock = playerGenerationLocks.computeIfAbsent(playerUUID) { Any() }

        synchronized(lock) {

            val currentDeliveries = activeDeliveries.computeIfAbsent(playerUUID) {
                java.util.Collections.synchronizedList(mutableListOf())

            }

            currentDeliveries.removeAll { it.timeLeftSeconds <= 0 }

            val maxDeliveries = plugin.deliveryConfig.maxDeliveriesPerPlayer
            if (currentDeliveries.size > maxDeliveries) {

                val deliveriesToRemove = currentDeliveries.size - maxDeliveries
                repeat(deliveriesToRemove) {
                    if (currentDeliveries.isNotEmpty()) {
                        currentDeliveries.removeAt(0)

                    }
                }
            }

            val deliveriesNeeded = maxDeliveries - currentDeliveries.size
            if (deliveriesNeeded <= 0) return

            val possibleOrders = plugin.deliveryConfig.orders.filter { orderConfig ->

                orderConfig.requiredRank?.let { requiredRank ->
                    if (!isRankSufficient(player, requiredRank)) {
                        return@filter false

                    }
                }

                if (!orderConfig.allowDuplicate) {

                    val alreadyHasOrder = currentDeliveries.any { it.order.id == orderConfig.id }
                    if (alreadyHasOrder) {
                        return@filter false

                    }
                }

                true
            }.toMutableList()

            repeat(deliveriesNeeded) {
                if (possibleOrders.isEmpty()) return@repeat
                val randomOrder = selectRandomOrder(possibleOrders) ?: return@repeat
                val delivery = Delivery(
                    playerUUID = playerUUID,
                    order = randomOrder,
                    timeLeftSeconds = randomOrder.timeLimitSeconds
                )
                currentDeliveries.add(delivery)
                if (!randomOrder.allowDuplicate) {
                    possibleOrders.remove(randomOrder)
                }
            }
        }
    }

    private fun selectRandomOrder(orders: List<DeliveryOrder>): DeliveryOrder? {
        val totalChance = orders.sumOf { it.chance }
        if (totalChance <= 0) return null
        var random = Random.nextDouble(totalChance)

        for (order in orders) {
            random -= order.chance
            if (random <= 0) {
                return order
            }
        }
        return null

    }

    fun acceptDelivery(player: Player, delivery: Delivery) {
        if (delivery.playerUUID != player.uniqueId) return
        val hasActiveDelivery = activeDeliveries[player.uniqueId]?.any { it.isInProgress } ?: false
        if (hasActiveDelivery) {
            player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.alreadyHaveOrder))
            return
        }
        delivery.isInProgress = true

        player.playSound(player.location, plugin.deliveryConfig.sounds.orderAccepted.sound, plugin.deliveryConfig.sounds.orderAccepted.volume, plugin.deliveryConfig.sounds.orderAccepted.pitch)
    }

    fun cancelDelivery(player: Player, delivery: Delivery) {
        if (delivery.playerUUID != player.uniqueId) return
        activeDeliveries[player.uniqueId]?.remove(delivery)
        player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.orderCancelled))

        player.playSound(player.location, plugin.deliveryConfig.sounds.orderCancelled.sound, plugin.deliveryConfig.sounds.orderCancelled.volume, plugin.deliveryConfig.sounds.orderCancelled.pitch)
    }

    fun completeDelivery(player: Player, delivery: Delivery) {
        if (delivery.playerUUID != player.uniqueId || !delivery.isInProgress) return

        if (hasRequiredItems(player, delivery.order.requiredItems)) {
            removeRequiredItems(player, delivery.order.requiredItems)
            executeReward(player, delivery.order.rewardCommands)
            activeDeliveries[player.uniqueId]?.remove(delivery)
            player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.orderCompleted))

            player.closeInventory()
            val stats = getPlayerStats(player)
            stats.completedDeliveries++

            val maxRankXp = plugin.deliveryConfig.rankingSystem.ranks.values.maxOfOrNull { it.requiredXp }
            val newXp = stats.xp + delivery.order.xpReward

            if (maxRankXp != null) {
                stats.xp = newXp.coerceAtMost(maxRankXp)
            } else {
                stats.xp = newXp
            }

            player.playSound(player.location, plugin.deliveryConfig.sounds.orderCompleted.sound, plugin.deliveryConfig.sounds.orderCompleted.volume, plugin.deliveryConfig.sounds.orderCompleted.pitch)
        } else {
            player.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.notEnoughItems))

            getPlayerStats(player).failedDeliveries++

            player.playSound(player.location, plugin.deliveryConfig.sounds.orderFailed.sound, plugin.deliveryConfig.sounds.orderFailed.volume, plugin.deliveryConfig.sounds.orderFailed.pitch)
        }
    }

    private fun hasRequiredItems(player: Player, items: List<RequiredItem>): Boolean {
        return items.all { requiredItem ->
            val itemStack = requiredItem.toItemStack() ?: return@all false
            player.inventory.containsAtLeast(itemStack, requiredItem.amount)
        }
    }

    private fun removeRequiredItems(player: Player, items: List<RequiredItem>) {
        items.forEach { requiredItem ->
            val itemStack = requiredItem.toItemStack() ?: return@forEach
            itemStack.amount = requiredItem.amount
            player.inventory.removeItem(itemStack)
        }
    }

    private fun executeReward(player: Player, commands: List<String>) {
        commands.forEach { command ->
            val formattedCommand = command.replace("%player%", player.name)
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), formattedCommand)
        }
    }

    fun tick() {
        activeDeliveries.values.forEach { deliveryList ->
            val iterator = deliveryList.iterator()
            while (iterator.hasNext()) {
                val delivery = iterator.next()

                delivery.timeLeftSeconds--

                if (delivery.timeLeftSeconds <= 0) {
                    val player = Bukkit.getPlayer(delivery.playerUUID)

                    if (delivery.isInProgress) {

                        if (player != null) {
                            getPlayerStats(player).failedDeliveries++
                        }
                    }

                    player?.sendMessage(ColorUtils.translateHexColorCodes(plugin.deliveryConfig.messages.orderExpired))
                    iterator.remove()
                }
            }
        }
    }

    fun clearDeliveries(playerUUID: UUID) {
        activeDeliveries[playerUUID] = java.util.Collections.synchronizedList(mutableListOf())
    }

    fun loadDeliveries(loadedDeliveries: MutableMap<UUID, MutableList<Delivery>>) {
        activeDeliveries.clear()
        val maxDeliveries = plugin.deliveryConfig.maxDeliveriesPerPlayer

        loadedDeliveries.forEach { (playerUUID, deliveryList) ->
            val trimmedList = if (deliveryList.size > maxDeliveries) {

                deliveryList.subList(deliveryList.size - maxDeliveries, deliveryList.size).toMutableList()
            } else {
                deliveryList
            }
            activeDeliveries[playerUUID] = java.util.Collections.synchronizedList(trimmedList)
        }
    }

    fun loadPlayerStats(loadedPlayerStats: MutableMap<UUID, PlayerStats>) {
        playerStats.clear()
        playerStats.putAll(loadedPlayerStats)
    }

    fun getPlayerStats(player: Player): PlayerStats {
        return playerStats.getOrPut(player.uniqueId) { PlayerStats() }
    }

    fun resetAllPlayerDeliveries() {
        playerStats.values.forEach { stats ->
            stats.completedDeliveries = 0
            stats.failedDeliveries = 0
        }
        activeDeliveries.clear()
    }

    fun getRank(player: Player): String {
        val stats = getPlayerStats(player)

        val sortedRanks = plugin.deliveryConfig.rankingSystem.ranks.entries.sortedByDescending { it.value.requiredXp }

        for (entry in sortedRanks) {
            val rankConfig = entry.value
            if (stats.xp >= rankConfig.requiredXp) {
                return rankConfig.displayName
            }
        }
        return "Unranked"
    }

    fun getNextRankXp(player: Player): Pair<Int, Int> {
        val stats = getPlayerStats(player)
        val currentXp = stats.xp

        val sortedRanks = plugin.deliveryConfig.rankingSystem.ranks.entries.sortedBy { it.value.requiredXp }

        for (entry in sortedRanks) {
            val rankConfig = entry.value
            if (currentXp < rankConfig.requiredXp) {
                return Pair(currentXp, rankConfig.requiredXp)
            }
        }

        val maxRankXp = sortedRanks.lastOrNull()?.value?.requiredXp

        return Pair(currentXp, maxRankXp ?: currentXp)
    }

    private fun getRankKey(player: Player): String? {
        val stats = getPlayerStats(player)

        val sortedRanks = plugin.deliveryConfig.rankingSystem.ranks.entries.sortedByDescending { it.value.requiredXp }

        for (entry in sortedRanks) {
            if (stats.xp >= entry.value.requiredXp) {
                return entry.key
            }
        }
        return null

    }

    fun isRankSufficient(player: Player, requiredRankKey: String): Boolean {
        val ranks = plugin.deliveryConfig.rankingSystem.ranks

        val requiredRank = ranks[requiredRankKey]
        if (requiredRank == null) {
            plugin.logger.warning("Unknown rank '$requiredRankKey' used in an order. Allowing by default.")
            return true
        }

        val playerRankKey = getRankKey(player) ?: return false

        val playerRank = ranks[playerRankKey]!!

        return playerRank.requiredXp >= requiredRank.requiredXp
    }

    fun getTotalCompletedDeliveries(): Int {
        return playerStats.values.sumOf { it.completedDeliveries }
    }

    fun getTopPlayerFormatted(rank: Int): String? {
        if (rank <= 0) return null
        val sortedStats = playerStats.entries.sortedByDescending { it.value.completedDeliveries }
        if (rank > sortedStats.size) return null
        val entry = sortedStats[rank - 1]
        val playerUUID = entry.key
        val stats = entry.value
        val playerName = Bukkit.getOfflinePlayer(playerUUID).name ?: "Unknown"
        return "$playerName - ${stats.completedDeliveries}"
    }

    fun getTopPlayerName(rank: Int): String? {
        if (rank <= 0) return null
        val sortedStats = playerStats.entries.sortedByDescending { it.value.completedDeliveries }
        if (rank > sortedStats.size) return null
        val entry = sortedStats[rank - 1]
        val playerUUID = entry.key
        return Bukkit.getOfflinePlayer(playerUUID).name
    }
}

