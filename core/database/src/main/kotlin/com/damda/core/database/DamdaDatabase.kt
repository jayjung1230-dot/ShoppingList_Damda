package com.damda.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val colorHex: Long,
    val iconKey: String,
    val isDefault: Boolean,
    val sortOrder: Int,
    val lastUsedAt: Long,
    val createdAt: Long,
)

@Entity(
    tableName = "products",
    indices = [Index("folderId"), Index("mallName"), Index("url", unique = true)],
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val folderId: Long,
    val url: String,
    val mallName: String,
    val brand: String?,
    val title: String,
    val imageUrl: String?,
    val initialPrice: Long,
    val currentPrice: Long,
    val lowestPrice: Long = 0L,
    val targetPrice: Long?,
    val currencyCode: String = "KRW",
    val originalCurrencyPrice: Double? = null,
    val quantity: Int = 1,
    val optionText: String? = null,
    val status: String,
    val consecutiveFailCount: Int,
    val isPurchased: Boolean,
    val memo: String? = null,
    val createdAt: Long,
    val lastCheckedAt: Long,
)

@Entity(tableName = "impulse_saved_records")
data class ImpulseSavedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val mallName: String,
    val savedAmount: Long,
    val deliberationDays: Int,
    val recordedAt: Long,
)

@Entity(
    tableName = "price_records",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("productId"), Index("recordedAt")],
)
data class PriceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val productId: Long,
    val price: Long,
    val status: String,
    val recordedAt: Long,
)

@Entity(
    tableName = "purchase_records",
    indices = [Index("purchasedAt"), Index("folderId"), Index("mallName")],
)
data class PurchaseRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val productId: Long?,
    val folderId: Long?,
    val title: String,
    val mallName: String,
    val brand: String?,
    val purchasedPrice: Long,
    val originalPrice: Long?,
    val quantity: Int = 1,
    val sourceType: String,
    val purchasedAt: Long,
    val memo: String?,
)

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): FolderEntity?

    @Query("SELECT COUNT(*) FROM folders")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(folders: List<FolderEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Update
    suspend fun update(folder: FolderEntity)

    @Query("UPDATE folders SET lastUsedAt = :timestamp WHERE id = :id")
    suspend fun touchLastUsed(id: Long, timestamp: Long)

    @Query("DELETE FROM folders WHERE id = :id AND name != '기타'")
    suspend fun deleteById(id: Long)
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE isPurchased = 0 ORDER BY createdAt DESC")
    fun observeActiveWishlist(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :id")
    fun observeById(id: Long): Flow<ProductEntity?>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): ProductEntity?

    @Query("SELECT * FROM products ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE isPurchased = 0 AND status != 'DISCONTINUED'")
    suspend fun getSyncCandidates(): List<ProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(product: ProductEntity): Long

    @Update
    suspend fun update(product: ProductEntity)

    @Query("UPDATE products SET isPurchased = 1 WHERE id = :id")
    suspend fun markPurchased(id: Long)

    @Query("UPDATE products SET folderId = :fallbackFolderId WHERE folderId = :deletedFolderId")
    suspend fun reassignFolder(deletedFolderId: Long, fallbackFolderId: Long)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM products WHERE isPurchased = 0 AND status = 'DISCONTINUED'")
    suspend fun deleteAllDiscontinued(): Int
}

@Dao
interface ImpulseSavedDao {
    @Query("SELECT * FROM impulse_saved_records ORDER BY recordedAt DESC")
    fun observeAll(): Flow<List<ImpulseSavedEntity>>

    @Query("SELECT * FROM impulse_saved_records ORDER BY recordedAt DESC")
    suspend fun getAllOnce(): List<ImpulseSavedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: ImpulseSavedEntity): Long
}

@Dao
interface PriceRecordDao {
    @Query("SELECT * FROM price_records WHERE productId = :productId ORDER BY recordedAt ASC")
    fun observeByProductId(productId: Long): Flow<List<PriceRecordEntity>>

    @Query("SELECT * FROM price_records WHERE productId = :productId ORDER BY recordedAt DESC LIMIT 1")
    suspend fun getLatestForProduct(productId: Long): PriceRecordEntity?

    @Query("SELECT * FROM price_records ORDER BY recordedAt ASC")
    suspend fun getAllOnce(): List<PriceRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: PriceRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<PriceRecordEntity>)
}

@Dao
interface PurchaseRecordDao {
    @Query("SELECT * FROM purchase_records ORDER BY purchasedAt DESC")
    fun observeAll(): Flow<List<PurchaseRecordEntity>>

    @Query("SELECT * FROM purchase_records ORDER BY purchasedAt DESC")
    suspend fun getAllOnce(): List<PurchaseRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: PurchaseRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<PurchaseRecordEntity>)

    @Query("UPDATE purchase_records SET folderId = :fallbackFolderId WHERE folderId = :deletedFolderId")
    suspend fun reassignFolder(deletedFolderId: Long, fallbackFolderId: Long)

    @Query("DELETE FROM purchase_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [
        FolderEntity::class,
        ProductEntity::class,
        PriceRecordEntity::class,
        PurchaseRecordEntity::class,
        ImpulseSavedEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class DamdaDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun productDao(): ProductDao
    abstract fun priceRecordDao(): PriceRecordDao
    abstract fun purchaseRecordDao(): PurchaseRecordDao
    abstract fun impulseSavedDao(): ImpulseSavedDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN lowestPrice INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE products ADD COLUMN memo TEXT")
                db.execSQL("UPDATE products SET lowestPrice = currentPrice WHERE lowestPrice = 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `impulse_saved_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `mallName` TEXT NOT NULL,
                        `savedAmount` INTEGER NOT NULL,
                        `deliberationDays` INTEGER NOT NULL,
                        `recordedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'KRW'")
                db.execSQL("ALTER TABLE products ADD COLUMN originalCurrencyPrice REAL")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN quantity INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE products ADD COLUMN optionText TEXT")
                db.execSQL("ALTER TABLE purchase_records ADD COLUMN quantity INTEGER NOT NULL DEFAULT 1")
            }
        }
    }
}
