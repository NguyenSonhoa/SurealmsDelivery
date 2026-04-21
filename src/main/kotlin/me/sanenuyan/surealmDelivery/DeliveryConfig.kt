package me.sanenuyan.surealmDelivery

import org.bukkit.configuration.file.FileConfiguration

data class MessagesConfig(
    val duplicateOrderDenied: String,
    val orderNotFound: String,
    val orderNotAvailable: String,
    val notEnoughItems: String,
    val orderCompleted: String,
    val orderFailed: String,
    val orderCooldown: String,
    val notHighEnoughRank: String,
    val guiTitle: String,
    val playerInfoItemName: String,
    val noOrdersAvailable: String,
    val orderItemName: String,
    val orderItemLoreAvailable: List<String>,
    val orderItemLoreUnavailable: List<String>,
    val orderItemLoreCompleted: List<String>,
    val orderExpired: String,
    val orderCancelled: String,
    val deliveryAssigned: String,
    val deliveryFailed: String,
    val deliveryCompleted: String,
    val deliveryCancelled: String,
    val alreadyHaveOrder: String,
    val deliveryNoRank: String,
    val noPermission: String
)

data class SoundsConfig(
    val orderCompleted: SoundConfig,
    val orderFailed: SoundConfig,
    val orderAccepted: SoundConfig,
    val orderCancelled: SoundConfig
)

data class LeaderboardPlayerInfoItem(
    val slot: Int,
    val material: String,
    val customModelData: Int?,
    val itemModelKey: String?,
    val displayName: String,
    val lore: List<String>
)

data class LeaderboardTopPlayerItem(
    val displayName: String,
    val itemModelKey: String?,
    val lore: List<String>
)

data class TopPlayerSlotConfig(
    val slot: Int,
    val customModelData: Int?,
    val itemModelKey: String?

)

data class LeaderboardCustomButtonConfig(
    val key: String,
    val slot: Int,
    val material: String,
    val customModelData: Int?,
    val displayName: String,
    val lore: List<String>,
    val actions: List<String>
)

data class LeaderboardGuiConfig(
    val title: String,
    val rows: Int,
    val playerInfoItem: LeaderboardPlayerInfoItem,
    val topPlayerItem: LeaderboardTopPlayerItem,
    val topPlayerSlots: List<TopPlayerSlotConfig>,
    val customButtons: List<LeaderboardCustomButtonConfig>
)

class DeliveryConfig(private val config: FileConfiguration) {

    lateinit var guiTitle: String
    var guiRows: Int = 0
    lateinit var guiSlots: List<Int>
    lateinit var availableItem: GuiItemConfig
    lateinit var inProgressItem: GuiItemConfig
    lateinit var inProgressLore: List<String>
    lateinit var availableLore: List<String>
    lateinit var inProgressTimeLore: String
    var deliveryIntervalTicks: Long = 0
    var maxDeliveriesPerPlayer: Int = 0
    lateinit var orders: List<DeliveryOrder>
    lateinit var rankingSystem: RankingSystemConfig
    lateinit var messages: MessagesConfig
    lateinit var playerInfoItem: PlayerInfoItemConfig
    lateinit var sounds: SoundsConfig
    lateinit var customButtons: List<CustomButtonConfig>
    lateinit var leaderboardGui: LeaderboardGuiConfig

    init {
        load()
    }

    fun load() {
        config.options().copyDefaults(true)

        guiTitle = config.getString("gui.title", "&6&lDeliveries")!!.replace('§', '§')
        guiRows = config.getInt("gui.rows", 6)
        guiSlots = config.getIntegerList("gui.slots")
        availableItem = loadGuiItemConfig("gui.available-item")
        inProgressItem = loadGuiItemConfig("gui.in-progress-item")
        inProgressLore = config.getStringList("gui.in-progress-lore").map { it.replace('§', '§') }
        availableLore = config.getStringList("gui.available-lore").map { it.replace('§', '§') }
        inProgressTimeLore = config.getString("gui.in-progress-time-lore", "&eTime Remaining: &f{time}")!!.replace('§', '§')

        deliveryIntervalTicks = config.getLong("delivery-interval-hours", 1) * 60 * 60 * 20
        maxDeliveriesPerPlayer = config.getInt("max-deliveries-per-player", 7)
        orders = loadOrders()
        rankingSystem = loadRankingSystemConfig()
        messages = loadMessagesConfig()
        playerInfoItem = loadPlayerInfoItemConfig()
        sounds = loadSoundsConfig()
        customButtons = loadCustomButtonsConfig()
        leaderboardGui = loadLeaderboardGuiConfig()

    }

    private fun getCustomModelData(section: org.bukkit.configuration.ConfigurationSection?): Int? {
        if (section == null) return null
        return section.get("custom-model-data")?.toString()?.toIntOrNull()
    }

    private fun loadLeaderboardGuiConfig(): LeaderboardGuiConfig {
        val section = config.getConfigurationSection("leaderboard-gui")
        val title = section?.getString("title", "&8&lDelivery Leaderboard")?.replace('§', '§') ?: "&8&lDelivery Leaderboard"
        val rows = section?.getInt("rows", 4) ?: 4

        val playerInfoSection = section?.getConfigurationSection("player-info-item")
        val playerInfoItem = LeaderboardPlayerInfoItem(
            slot = playerInfoSection?.getInt("slot", 31) ?: 31,
            material = playerInfoSection?.getString("material", "PLAYER_HEAD") ?: "PLAYER_HEAD",
            customModelData = getCustomModelData(playerInfoSection),
            itemModelKey = playerInfoSection?.getString("item-model-key"),

            displayName = playerInfoSection?.getString("display-name", "&aYour Stats")?.replace('§', '§') ?: "&aYour Stats",
            lore = playerInfoSection?.getStringList("lore")?.map { it.replace('§', '§') } ?: listOf(
                "&7Rank: &f{rank}",
                "&7Successful Deliveries: &a{completed}",
                "&7Failed Deliveries: &c{failed}"
            )
        )

        val topPlayerSection = section?.getConfigurationSection("top-player-item")
        val topPlayerItem = LeaderboardTopPlayerItem(
            itemModelKey = topPlayerSection?.getString("item-model-key"),

            displayName = topPlayerSection?.getString("display-name", "&6&lTop {rank} - &e{player_name}")?.replace('§', '§') ?: "&6&lTop {rank} - &e{player_name}",
            lore = topPlayerSection?.getStringList("lore")?.map { it.replace('§', '§') } ?: listOf(
                "&7Successful Deliveries: &a{completed}",
                "&7Failed Deliveries: &c{failed}"
            )
        )

        val topPlayerSlotsList = section?.getMapList("top-player-slots")
        val topPlayerSlots = if (topPlayerSlotsList.isNullOrEmpty()) {
            listOf(4, 10, 11, 12, 13, 14, 15, 16).map { TopPlayerSlotConfig(it, null, null) }

        } else {
            topPlayerSlotsList.map { map ->
                val customModelData = map["custom-model-data"]?.toString()?.toIntOrNull()
                val itemModelKey = map["item-model-key"] as? String

                TopPlayerSlotConfig(
                    slot = map["slot"] as Int,
                    customModelData = customModelData,
                    itemModelKey = itemModelKey
                )
            }
        }

        val customButtons = loadLeaderboardCustomButtons(section?.getConfigurationSection("custom-buttons"))

        return LeaderboardGuiConfig(title, rows, playerInfoItem, topPlayerItem, topPlayerSlots, customButtons)
    }

    private fun loadLeaderboardCustomButtons(buttonsSection: org.bukkit.configuration.ConfigurationSection?): List<LeaderboardCustomButtonConfig> {
        val buttonsList = mutableListOf<LeaderboardCustomButtonConfig>()
        if (buttonsSection == null) return buttonsList

        for (key in buttonsSection.getKeys(false)) {
            val section = buttonsSection.getConfigurationSection(key)!!
            buttonsList.add(
                LeaderboardCustomButtonConfig(
                    key = key,
                    slot = section.getInt("slot"),
                    material = section.getString("material", "STONE")!!,
                    displayName = section.getString("display-name", "")!!.replace('§', '§'),
                    lore = section.getStringList("lore").map { it.replace('§', '§') },
                    actions = section.getStringList("actions"),
                    customModelData = getCustomModelData(section)
                )
            )
        }
        return buttonsList
    }

    private fun loadGuiItemConfig(path: String): GuiItemConfig {
        val section = config.getConfigurationSection(path)
        val material = section?.getString("material", "PAPER") ?: "PAPER"
        val customModelData = getCustomModelData(section)
        return GuiItemConfig(material, customModelData)
    }

    private fun loadOrders(): List<DeliveryOrder> {
        val orderList = mutableListOf<DeliveryOrder>()
        val ordersSection = config.getConfigurationSection("orders") ?: return emptyList()

        for (key in ordersSection.getKeys(false)) {
            val section = ordersSection.getConfigurationSection(key)!!
            val requiredItems = section.getMapList("required-items").map {
                RequiredItem(
                    material = it["material"] as? String,
                    nexoId = it["nexo-id"] as? String,
                    mmoitemType = it["mmoitem-type"] as? String,
                    mmoitemId = it["mmoitem-id"] as? String,
                    amount = it["amount"] as Int
                )
            }

            orderList.add(
                DeliveryOrder(
                    id = key,
                    displayName = section.getString("display-name", "")!!.replace('§', '§'),
                    lore = section.getStringList("lore").map { it.replace('§', '§') },
                    chance = section.getDouble("chance", 50.0),
                    timeLimitSeconds = section.getInt("time-limit-seconds", 1800),
                    requiredItems = requiredItems,
                    rewardCommands = section.getStringList("reward-commands"),
                    material = section.getString("material", "PAPER")!!,
                    customModelData = getCustomModelData(section),
                    xpReward = section.getInt("xp-reward", 0),
                    allowDuplicate = section.getBoolean("allow-duplicate", false),
                    requiredRank = section.getString("required-rank")
                )
            )
        }
        return orderList
    }

    private fun loadRankingSystemConfig(): RankingSystemConfig {
        val ranksSection = config.getConfigurationSection("rankingSystem.ranks")
        val ranks = mutableMapOf<String, Rank>()
        ranksSection?.getKeys(false)?.forEach { key ->
            val requiredXp = ranksSection.getInt("$key.required-xp")
            val displayName = ranksSection.getString("$key.display-name")!!.replace('§', '§')
            ranks[key] = Rank(requiredXp, displayName)
        }
        return RankingSystemConfig(ranks)
    }

    private fun loadMessagesConfig(): MessagesConfig {
        val messagesSection = config.getConfigurationSection("messages")
        return MessagesConfig(
            duplicateOrderDenied = messagesSection?.getString("duplicate-order-denied", "&cYou have already completed this order and cannot retake it.")?.replace('§', '§') ?: "",
            orderNotFound = messagesSection?.getString("order-not-found", "&cThis order was not found.")?.replace('§', '§') ?: "",
            orderNotAvailable = messagesSection?.getString("order-not-available", "&cThis order is currently unavailable.")?.replace('§', '§') ?: "",
            notEnoughItems = messagesSection?.getString("not-enough-items", "&cYou do not have enough items to complete this order.")?.replace('§', '§') ?: "",
            orderCompleted = messagesSection?.getString("order-completed", "&aOrder completed successfully!")?.replace('§', '§') ?: "",
            orderFailed = messagesSection?.getString("order-failed", "&cOrder failed.")?.replace('§', '§') ?: "",
            orderCooldown = messagesSection?.getString("order-cooldown", "&cThis order is currently on cooldown.")?.replace('§', '§') ?: "",
            notHighEnoughRank = messagesSection?.getString("not-high-enough-rank", "&cYour rank is not high enough to accept this order.")?.replace('§', '§') ?: "",
            guiTitle = messagesSection?.getString("gui-title", "&6&lDeliveries")?.replace('§', '§') ?: "",
            playerInfoItemName = messagesSection?.getString("player-info-item-name", "&bPlayer Information")?.replace('§', '§') ?: "",
            noOrdersAvailable = messagesSection?.getString("no-orders-available", "&7No orders currently available.")?.replace('§', '§') ?: "",
            orderItemName = messagesSection?.getString("order-item-name", "&fOrder: &b{order_name}")?.replace('§', '§') ?: "",
            orderItemLoreAvailable = messagesSection?.getStringList("order-item-lore-available")?.map { it.replace('§', '§') } ?: emptyList(),
            orderItemLoreUnavailable = messagesSection?.getStringList("order-item-lore-unavailable")?.map { it.replace('§', '§') } ?: emptyList(),
            orderItemLoreCompleted = messagesSection?.getStringList("order-item-lore-completed")?.map { it.replace('§', '§') } ?: emptyList(),
            orderCancelled = messagesSection?.getString("order-cancelled", "&cOrder has been cancelled.")?.replace('§', '§') ?: "",
            deliveryAssigned = messagesSection?.getString("delivery-assigned", "&aDelivery has been assigned.")?.replace('§', '§') ?: "",
            deliveryFailed = messagesSection?.getString("delivery-failed", "&cDelivery failed.")?.replace('§', '§') ?: "",
            deliveryCompleted = messagesSection?.getString("delivery-completed", "&aDelivery completed successfully.")?.replace('§', '§') ?: "",
            deliveryCancelled = messagesSection?.getString("delivery-cancelled", "&cDelivery cancelled.")?.replace('§', '§') ?: "",
            orderExpired = messagesSection?.getString("order-expired", "&cOrder has expired.")?.replace('§', '§') ?: "",
            alreadyHaveOrder = messagesSection?.getString("already-have-order", "&cYou already have an active order.")?.replace('§', '§') ?: "",
            deliveryNoRank = messagesSection?.getString("delivery-no-rank", "&cThis order requires rank {rank} or higher!")?.replace('§', '§') ?: "",
            noPermission = messagesSection?.getString("no-permission", "&cNo permission.")?.replace('§', '§') ?: ""
        )
    }

    private fun loadPlayerInfoItemConfig(): PlayerInfoItemConfig {
        val section = config.getConfigurationSection("gui.player-info-item")
        val slot = section?.getInt("slot", 8) ?: 8
        val material = section?.getString("material", "PLAYER_HEAD") ?: "PLAYER_HEAD"
        val customModelData = getCustomModelData(section)
        val itemModelKey = section?.getString("item-model-key")
        val displayName = section?.getString("display-name", "&bPlayer Information")!!.replace('§', '§')
        val lore = section?.getStringList("lore")?.map { it.replace('§', '§') } ?: emptyList()
        return PlayerInfoItemConfig(slot, material, customModelData, itemModelKey, displayName, lore)
    }
    private fun loadSoundsConfig(): SoundsConfig {
        val soundsSection = config.getConfigurationSection("sounds")
        return SoundsConfig(
            orderCompleted = loadSoundConfig(soundsSection?.getConfigurationSection("order-completed")),
            orderFailed = loadSoundConfig(soundsSection?.getConfigurationSection("order-failed")),
            orderAccepted = loadSoundConfig(soundsSection?.getConfigurationSection("order-accepted")),
            orderCancelled = loadSoundConfig(soundsSection?.getConfigurationSection("order-cancelled"))
        )
    }

    private fun loadSoundConfig(section: org.bukkit.configuration.ConfigurationSection?): SoundConfig {
        val sound = section?.getString("sound", "ENTITY_PLAYER_LEVELUP") ?: "ENTITY_PLAYER_LEVELUP"
        val volume = section?.getDouble("volume", 1.0)?.toFloat() ?: 1.0f
        val pitch = section?.getDouble("pitch", 1.0)?.toFloat() ?: 1.0f
        return SoundConfig(sound, volume, pitch)
    }

    private fun loadCustomButtonsConfig(): List<CustomButtonConfig> {
        val buttonsList = mutableListOf<CustomButtonConfig>()
        val buttonsSection = config.getConfigurationSection("gui.custom-buttons") ?: return emptyList()

        for (key in buttonsSection.getKeys(false)) {
            val section = buttonsSection.getConfigurationSection(key)!!
            buttonsList.add(
                CustomButtonConfig(
                    slot = section.getInt("slot"),
                    material = section.getString("material", "STONE")!!,
                    displayName = section.getString("display-name", "")!!.replace('§', '§'),
                    lore = section.getStringList("lore").map { it.replace('§', '§') },
                    command = section.getString("command", "")!!,
                    closeOnClick = section.getBoolean("close-on-click", true),
                    customModelData = getCustomModelData(section)
                )
            )
        }
        return buttonsList
    }
}