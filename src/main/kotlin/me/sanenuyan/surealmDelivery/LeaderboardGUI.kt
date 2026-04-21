package me.sanenuyan.surealmDelivery

import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.scheduler.BukkitRunnable
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.inventory.InventoryView

class LeaderboardGUI(private val plugin: SurealmDelivery) {

    private val openInventories = ConcurrentHashMap<Player, Inventory>()

    init {
        startUpdateTask()
    }

    fun openLeaderboard(player: Player, targetPlayer: Player = player) {
        val config = plugin.deliveryConfig.leaderboardGui
        val inv = Bukkit.createInventory(null, config.rows * 9, ColorUtils.translateHexColorCodes(config.title))
        openInventories[targetPlayer] = inv
        targetPlayer.openInventory(inv)
        updateLeaderboard(targetPlayer, inv)
    }

    fun isLeaderboardInventory(inventory: Inventory): Boolean {

        if (openInventories.containsValue(inventory)) {
            return true
        }

        val configTitle = ColorUtils.translateHexColorCodes(plugin.deliveryConfig.leaderboardGui.title)

        val actualInventoryTitle: String? = if (inventory.viewers.isNotEmpty()) {

            inventory.viewers.firstOrNull()?.getOpenInventory()?.title
        } else {

            null
        }

        return actualInventoryTitle == configTitle
    }

    private fun updateLeaderboard(player: Player, inv: Inventory) {
        val leaderboardData = plugin.deliveryManager.getLeaderboard()
        val config = plugin.deliveryConfig.leaderboardGui

        inv.clear()

        val topPlayerSlots = config.topPlayerSlots
        for (i in 0 until minOf(leaderboardData.size, topPlayerSlots.size)) {
            val (uuid, stats) = leaderboardData[i]
            val rank = i + 1
            val topPlayerConfig = topPlayerSlots[i]
            val topPlayerOffline = Bukkit.getOfflinePlayer(uuid)

            val head = ItemStack(Material.PLAYER_HEAD)
            val meta = head.itemMeta as SkullMeta

            meta.owningPlayer = topPlayerOffline

            val displayName = config.topPlayerItem.displayName
                .replace("{rank}", rank.toString())
                .replace("{player_name}", topPlayerOffline.name ?: "Unknown")
            meta.setDisplayName(ColorUtils.translateHexColorCodes(displayName))

            val lore = config.topPlayerItem.lore.map {
                it.replace("{completed}", stats.completedDeliveries.toString())
                    .replace("{failed}", stats.failedDeliveries.toString())
            }
            meta.lore = lore.map { ColorUtils.translateHexColorCodes(it) }

            topPlayerConfig.itemModelKey?.let { itemModelKeyString ->
                val parts = itemModelKeyString.split(":")
                if (parts.size == 2) {
                    meta.setItemModel(NamespacedKey(parts[0], parts[1]))
                } else {
                    plugin.logger.warning("Invalid itemModelKey format for top player slot ${topPlayerConfig.slot}: $itemModelKeyString. Expected 'namespace:key'.")
                }
            } ?: topPlayerConfig.customModelData?.let { modelData ->
                meta.setCustomModelData(modelData)
            }

            head.itemMeta = meta
            inv.setItem(topPlayerConfig.slot, head)
        }

        val playerInfoConfig = config.playerInfoItem
        val playerStats = plugin.deliveryManager.playerStats[player.uniqueId]
        val playerRank = leaderboardData.indexOfFirst { it.first == player.uniqueId }

        val infoItem = ItemStack(Material.valueOf(playerInfoConfig.material))
        val infoMeta = infoItem.itemMeta!!

        if (infoMeta is SkullMeta) {
            infoMeta.owningPlayer = player
        }

        infoMeta.setDisplayName(ColorUtils.translateHexColorCodes(playerInfoConfig.displayName))
        val infoLore = playerInfoConfig.lore.map {
            it.replace("{rank}", if (playerRank != -1) (playerRank + 1).toString() else "N/A")
                .replace("{completed}", playerStats?.completedDeliveries?.toString() ?: "0")
                .replace("{failed}", playerStats?.failedDeliveries?.toString() ?: "0")
        }
        infoMeta.lore = infoLore.map { ColorUtils.translateHexColorCodes(it) }

        if (playerInfoConfig.material == "PLAYER_HEAD") {
            playerInfoConfig.itemModelKey?.let { itemModelKeyString ->
                val parts = itemModelKeyString.split(":")
                if (parts.size == 2) {
                    infoMeta.setItemModel(NamespacedKey(parts[0], parts[1]))
                } else {
                    plugin.logger.warning("Invalid itemModelKey format for player info item: $itemModelKeyString. Expected 'namespace:key'.")
                }
            } ?: playerInfoConfig.customModelData?.let { modelData ->
                infoMeta.setCustomModelData(modelData)
            }
        } else {
            playerInfoConfig.customModelData?.let { modelData ->
                infoMeta.setCustomModelData(modelData)
            }
        }

        infoItem.itemMeta = infoMeta
        inv.setItem(playerInfoConfig.slot, infoItem)

        config.customButtons.forEach { buttonConfig ->
            val item = ItemStack(Material.valueOf(buttonConfig.material))
            val meta = item.itemMeta!!

            meta.setDisplayName(ColorUtils.translateHexColorCodes(buttonConfig.displayName))
            meta.lore = buttonConfig.lore.map { ColorUtils.translateHexColorCodes(it) }

            buttonConfig.customModelData?.let { modelData ->

                meta.setCustomModelData(modelData)
            }

            item.itemMeta = meta
            inv.setItem(buttonConfig.slot, item)
        }
    }

    private fun startUpdateTask() {
        object : BukkitRunnable() {
            override fun run() {
                openInventories.forEach { (player, inv) ->
                    if (player.openInventory.topInventory == inv) {
                        updateLeaderboard(player, inv)
                    } else {

                        openInventories.remove(player)
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 100L)

    }
}