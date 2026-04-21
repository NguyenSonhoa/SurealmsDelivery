package me.sanenuyan.surealmDelivery

import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import java.util.concurrent.TimeUnit
import org.bukkit.NamespacedKey

class DeliveryGUI(private val plugin: SurealmDelivery) {

    fun open(player: Player) {
        val deliveries = plugin.deliveryManager.getDeliveries(player)
        val config = plugin.deliveryConfig
        val inventory = Bukkit.createInventory(null, config.guiRows * 9, ColorUtils.translateHexColorCodes(config.guiTitle))

        config.guiSlots.forEachIndexed { index, slot ->
            if (index < deliveries.size) {
                val delivery = deliveries[index]
                inventory.setItem(slot, createDeliveryItem(delivery))
            }
        }

        val playerInfoItemConfig = config.playerInfoItem
        inventory.setItem(playerInfoItemConfig.slot, createPlayerInfoItem(player, playerInfoItemConfig))

        config.customButtons.forEach { buttonConfig ->
            inventory.setItem(buttonConfig.slot, createCustomButtonItem(buttonConfig))
        }

        player.openInventory(inventory)
    }

    private fun createCustomButtonItem(buttonConfig: CustomButtonConfig): ItemStack {
        val item = ItemStack(Material.valueOf(buttonConfig.material.uppercase()), 1)
        val meta = item.itemMeta!!

        meta.setDisplayName(ColorUtils.translateHexColorCodes(buttonConfig.displayName))
        meta.lore = buttonConfig.lore.map { ColorUtils.translateHexColorCodes(it) }

        buttonConfig.customModelData?.let { modelData ->
            meta.setCustomModelData(modelData)
        }

        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
        item.itemMeta = meta
        return item
    }

    private fun createDeliveryItem(delivery: Delivery): ItemStack {
        val config = plugin.deliveryConfig

        val material: String
        val customModelData: Int?

        if (delivery.isInProgress) {
            val itemConfig = config.inProgressItem
            material = itemConfig.material
            customModelData = itemConfig.customModelData
        } else {
            val order = delivery.order
            material = order.material
            customModelData = order.customModelData
        }

        val item = ItemStack(Material.valueOf(material.uppercase()), 1)
        val meta = item.itemMeta!!

        meta.setDisplayName(ColorUtils.translateHexColorCodes(delivery.order.displayName))

        val lore = mutableListOf<String>()
        lore.addAll(delivery.order.lore)
        lore.add("")

        if (delivery.isInProgress) {
            val timeFormatted = formatTime(delivery.timeLeftSeconds.toLong())
            lore.add(config.inProgressTimeLore.replace("{time}", timeFormatted))
            lore.add("")
            lore.addAll(config.inProgressLore)
        } else {
            lore.addAll(config.availableLore)
        }

        meta.lore = lore.map { ColorUtils.translateHexColorCodes(it) }

        customModelData?.let {

            meta.setCustomModelData(it)
        }

        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
        item.itemMeta = meta
        return item
    }

    private fun formatTime(seconds: Long): String {
        val hours = TimeUnit.SECONDS.toHours(seconds)
        val minutes = TimeUnit.SECONDS.toMinutes(seconds) % 60
        val secs = seconds % 60
        return String.format("%02d:%02d:%02d", hours, minutes, secs)
    }

    private fun formatMillis(millis: Long): String {
        val totalSeconds = millis / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return "%02dh %02dm %02ds".format(hours, minutes, seconds)
    }

    private fun createPlayerInfoItem(player: Player, config: PlayerInfoItemConfig): ItemStack {
        val item = ItemStack(Material.valueOf(config.material.uppercase()), 1)
        val meta = item.itemMeta!!
        if (meta is SkullMeta) {
            meta.owningPlayer = player
        }
        meta.setDisplayName(ColorUtils.translateHexColorCodes(config.displayName))

        val lore = mutableListOf<String>()
        config.lore.forEach { line ->
            var processedLine = line
            processedLine = processedLine.replace("{xp}", plugin.deliveryManager.getPlayerStats(player).xp.toString())
            processedLine = processedLine.replace("{rank}", plugin.deliveryManager.getRank(player))
            processedLine = processedLine.replace(
                "{total_deliveries}",
                plugin.deliveryManager.getPlayerStats(player).completedDeliveries.toString()
            )
            if (processedLine.contains("{next_delivery_time}")) {
                val remainingMillis = plugin.deliveryManager.getNextDeliveryMillis(player)
                processedLine = processedLine.replace("{next_delivery_time}", formatMillis(remainingMillis))
            }
            if (processedLine.contains("{next_rank_xp}")) {
                val (currentXp, requiredXp) = plugin.deliveryManager.getNextRankXp(player)
                processedLine = processedLine.replace("{next_rank_xp}", "$currentXp/$requiredXp")
            }
            lore.add(processedLine)
        }
        meta.lore = lore.map { ColorUtils.translateHexColorCodes(it) }

        if (config.material.uppercase() == "PLAYER_HEAD") {
            config.itemModelKey?.let { itemModelKeyString ->
                val parts = itemModelKeyString.split(":")
                if (parts.size == 2) {
                    meta.setItemModel(NamespacedKey(parts[0], parts[1]))
                } else {
                    plugin.logger.warning("Invalid itemModelKey format for player info item: $itemModelKeyString. Expected 'namespace:key'.")
                }
            } ?: config.customModelData?.let { modelData ->
                meta.setCustomModelData(modelData)
            }
        } else {
            config.customModelData?.let { modelData ->
                meta.setCustomModelData(modelData)
            }
        }

        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES)
        item.itemMeta = meta
        return item
    }
}

