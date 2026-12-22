package com.kyledenver.productionlab.data

import com.kyledenver.productionlab.data.db.AreaEntity
import com.kyledenver.productionlab.data.db.CatalogDao
import com.kyledenver.productionlab.data.db.CrateSizeEntity
import com.kyledenver.productionlab.data.db.PresetEntity
import com.kyledenver.productionlab.data.db.ProductEntity
import com.kyledenver.productionlab.data.db.StoreEntity
import com.kyledenver.productionlab.domain.Area
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.Store
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PresetContent(val shownProducts: List<Long>, val crateSizes: Map<Long, Int>)

data class NewProduct(
    val name: String,
    val stations: Set<Station>,
    val photo: String?,
    val seasonal: Boolean,
    val crateSize: Int?,
    val areaId: Long?,
)

@Singleton
class CatalogRepository @Inject constructor(private val dao: CatalogDao) {

    val products: Flow<List<Product>> = combine(dao.products(), dao.crateSizes()) { products, sizes ->
        val byProduct = sizes.groupBy({ it.productId }, { it.pieces })
        products.map { it.toDomain(byProduct[it.id].orEmpty()) }
    }

    val areas: Flow<List<Area>> = dao.areas().map { rows -> rows.map { Area(it.id, it.name) } }

    val stores: Flow<List<Store>> = combine(dao.stores(), dao.areas()) { stores, areas ->
        val names = areas.associate { it.id to it.name }
        stores.map { Store(it.id, it.name, it.areaId, names[it.areaId]) }
    }

    fun presets(station: Station): Flow<List<PresetEntity>> = dao.presets(station)

    suspend fun addProduct(new: NewProduct) {
        new.stations.forEach { station ->
            val id = dao.insertProduct(
                ProductEntity(
                    station = station,
                    name = new.name.trim(),
                    photo = new.photo,
                    seasonal = new.seasonal,
                    areaId = new.areaId,
                    crateSize = new.crateSize,
                ),
            )
            new.crateSize?.let { dao.insertSizes(listOf(CrateSizeEntity(id, it))) }
        }
    }

    suspend fun setHidden(productId: Long, hidden: Boolean) = edit(productId) { it.copy(hidden = hidden) }

    /** Saves the size if it is new and makes it the one the Count screen uses. */
    suspend fun useCrateSize(productId: Long, pieces: Int) {
        require(pieces > 0)
        dao.insertSizes(listOf(CrateSizeEntity(productId, pieces)))
        edit(productId) { it.copy(crateSize = pieces) }
    }

    suspend fun removeCrateSize(productId: Long, pieces: Int) {
        dao.deleteSize(productId, pieces)
        val next = dao.crateSizes().first().firstOrNull { it.productId == productId }?.pieces
        edit(productId) { if (it.crateSize == pieces) it.copy(crateSize = next) else it }
    }

    suspend fun setPiecesPerScreen(productId: Long, pieces: Int?) = edit(productId) { it.copy(piecesPerScreen = pieces) }

    suspend fun saveStore(id: Long?, name: String, areaName: String) {
        val area = areaName.trim().ifEmpty { null }?.let { findOrAddArea(it) }
        if (id == null) dao.insertStore(StoreEntity(name = name.trim(), areaId = area))
        else dao.updateStore(StoreEntity(id = id, name = name.trim(), areaId = area))
    }

    suspend fun removeStore(store: Store) =
        dao.updateStore(StoreEntity(store.id, store.name, store.areaId, hidden = true))

    suspend fun findOrAddArea(name: String): Long =
        dao.areaNamed(name.trim())?.id ?: dao.insertArea(AreaEntity(name = name.trim()))

    suspend fun savePreset(station: Station, name: String) {
        val products = products.first().filter { it.station == station }
        val content = PresetContent(
            shownProducts = products.filterNot { it.hidden }.map { it.id },
            crateSizes = products.mapNotNull { p -> p.crateSize?.let { p.id to it } }.toMap(),
        )
        dao.insertPreset(PresetEntity(station = station, name = name.trim(), content = Json.encodeToString(content)))
    }

    suspend fun applyPreset(preset: PresetEntity) {
        val content = Json.decodeFromString<PresetContent>(preset.content)
        products.first().filter { it.station == preset.station }.forEach { product ->
            edit(product.id) {
                it.copy(
                    hidden = product.id !in content.shownProducts,
                    crateSize = content.crateSizes[product.id] ?: it.crateSize,
                )
            }
        }
    }

    suspend fun deletePreset(id: Long) = dao.deletePreset(id)

    private suspend fun edit(id: Long, change: (ProductEntity) -> ProductEntity) {
        dao.product(id)?.let { dao.updateProduct(change(it)) }
    }

    private fun ProductEntity.toDomain(sizes: List<Int>) = Product(
        id = id, station = station, name = name, photo = photo, seasonal = seasonal, hidden = hidden,
        areaId = areaId, crateSize = crateSize, crateSizes = sizes, piecesPerScreen = piecesPerScreen,
    )
}
