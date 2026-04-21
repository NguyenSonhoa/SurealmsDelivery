package me.sanenuyan.surealmDelivery

import net.Indyuce.mmoitems.MMOItems
import org.bukkit.inventory.ItemStack
import java.util.UUID


data class DeliveryOrder(
    val id: String,
    val displayName: String,
    val lore: List<String>,
    val chance: Double,
    val timeLimitSeconds: Int,
    val material: String,
    val customModelData: Int? = null,
    val requiredItems: List<RequiredItem>,
    val rewardCommands: List<String>,
    val xpReward: Int = 0, // Added xpReward to Order
    val allowDuplicate: Boolean = false, // Added allowDuplicate
    val requiredRank: String? = null
)
data class Delivery(
    val playerUUID: UUID,
    val order: DeliveryOrder, // Changed from Order to DeliveryOrder
    var timeLeftSeconds: Int,
    var isInProgress: Boolean = false,
    val assignedTime: Long = System.currentTimeMillis() / 1000,
    var status: me.sanenuyan.surealmDelivery.delivery.DeliveryStatus = me.sanenuyan.surealmDelivery.delivery.DeliveryStatus.PENDING
) {
    val id: String
        get() = order.id
    val timeLimitSeconds: Int
        get() = order.timeLimitSeconds
    val xpReward: Int
        get() = order.xpReward
}

data class RequiredItem(
    val material: String?,
    val nexoId: String?,
    val mmoitemType: String?,
    val mmoitemId: String?,
    val amount: Int
) {
    fun toItemStack(): ItemStack? {
        return if (nexoId != null) {
            try {
                val item = com.nexomc.nexo.api.NexoItems.itemFromId(nexoId)?.build()
                item?.let { it.amount = amount }
                item
            } catch (e: NoClassDefFoundError) {
                null
            }
        } else if (mmoitemType != null && mmoitemId != null) {
            try {
                val type = MMOItems.plugin.getTypes().get(mmoitemType.uppercase())
                if (type != null) {
                    val item = MMOItems.plugin.getItem(type, mmoitemId.uppercase())
                    item?.let { it.amount = amount }
                    item
                } else {
                    null
                }
            } catch (e: NoClassDefFoundError) {
                null
            }
        } else {
            material?.let {
                ItemStack(org.bukkit.Material.valueOf(it.uppercase()), amount)
            }
        }
    }
}

data class GuiItemConfig(
    val material: String,
    val customModelData: Int? = null,
    val hex: Boolean = false
)

data class Rank(
    val requiredXp: Int,
    val displayName: String
)


data class RankingSystemConfig(
    val ranks: Map<String, Rank>
)

data class PlayerInfoItemConfig(
    val slot: Int,
    val material: String,
    val customModelData: Int? = null,
    val itemModelKey: String?,
    val displayName: String,
    val lore: List<String>
)

data class SoundConfig(
    val sound: String,
    val volume: Float,
    val pitch: Float
)
