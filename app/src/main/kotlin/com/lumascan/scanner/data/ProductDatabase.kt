package com.lumascan.scanner.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.lumascan.scanner.model.ProductInfo
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_products")
data class CachedProductEntity(
  @PrimaryKey
  val barcode: String,
  val name: String,
  val brand: String = "",
  val category: String = "",
  val quantity: String = "",
  val originCountry: String = "",
  val imageUrl: String = "",
  val customNoteOrPrice: String = "",
  val source: String = "",
  val updatedAtMs: Long = 0L,
) {
  fun toProductInfo(): ProductInfo = ProductInfo(
    barcode = barcode,
    name = name,
    brand = brand,
    category = category,
    quantity = quantity,
    originCountry = originCountry,
    imageUrl = imageUrl,
    customNoteOrPrice = customNoteOrPrice,
    source = source,
  )
}

@Dao
interface ProductDao {
  @Query("SELECT * FROM cached_products WHERE barcode = :barcode LIMIT 1")
  suspend fun getByBarcode(barcode: String): CachedProductEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(product: CachedProductEntity)

  @Query("SELECT * FROM cached_products ORDER BY updatedAtMs DESC")
  fun observeAll(): Flow<List<CachedProductEntity>>

  @Query("DELETE FROM cached_products WHERE barcode = :barcode")
  suspend fun deleteByBarcode(barcode: String)
}

@Database(
  entities = [CachedProductEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class LumaScanDatabase : RoomDatabase() {
  abstract fun productDao(): ProductDao

  companion object {
    @Volatile
    private var instance: LumaScanDatabase? = null

    fun getInstance(context: Context): LumaScanDatabase =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          LumaScanDatabase::class.java,
          "lumascan_products.db",
        ).build().also { instance = it }
      }
  }
}
