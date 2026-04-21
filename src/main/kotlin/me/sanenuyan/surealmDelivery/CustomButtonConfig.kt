package me.sanenuyan.surealmDelivery

data class CustomButtonConfig(
    val slot: Int,
    val material: String,
    val displayName: String,
    val lore: List<String>,
    val command: String,
    val closeOnClick: Boolean,
    val customModelData: Int? = null
)
