package me.sanenuyan.surealmDelivery

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import me.sanenuyan.surealmDelivery.PlayerStats
import me.sanenuyan.surealmDelivery.delivery.DeliveryStatus
import java.io.File
import java.util.UUID

data class PluginData(
    val deliveries: Map<UUID, MutableList<Delivery>>,
    val playerStats: Map<UUID, PlayerStats>
)

class DataManager(private val plugin: SurealmDelivery) {

    private val dataFile = File(plugin.dataFolder, "data.json")
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun saveData(deliveries: Map<UUID, MutableList<Delivery>>, playerStats: Map<UUID, PlayerStats>) {
        try {
            dataFile.parentFile.mkdirs()
            val pluginData = PluginData(deliveries, playerStats)
            val json = gson.toJson(pluginData)
            dataFile.writeText(json)
        } catch (e: Exception) {
            plugin.logger.severe("Could not save plugin data: " + e.message)
            e.printStackTrace()
        }
    }
  // load 1
    fun loadData(): PluginData {
        if (!dataFile.exists()) {
            return PluginData(emptyMap(), emptyMap())
        }
        return try {
            val json = dataFile.readText()
            val type = object : TypeToken<PluginData>() {}.type
            val loadedData: PluginData? = gson.fromJson(json, type)

            if (loadedData != null) {
                val filteredDeliveries = loadedData.deliveries.mapValues { (_, deliveries) ->
                    deliveries.filter { it.status != DeliveryStatus.PENDING }.toMutableList()
                }.filterValues { it.isNotEmpty() }

                PluginData(filteredDeliveries, loadedData.playerStats)
            } else {
                PluginData(emptyMap(), emptyMap())
            }
        } catch (e: Exception) {
            plugin.logger.severe("Could not load plugin data: " + e.message)
            e.printStackTrace()

            PluginData(emptyMap(), emptyMap())

        }
    }
}