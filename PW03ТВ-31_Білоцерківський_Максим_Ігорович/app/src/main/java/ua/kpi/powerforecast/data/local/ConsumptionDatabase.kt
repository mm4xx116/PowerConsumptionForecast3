package ua.kpi.powerforecast.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ua.kpi.powerforecast.domain.ConsumerType

/** Локальна копія даних про об'єкт. local = true означає, що запис створено на цьому пристрої. */
@Entity(tableName = "consumption")
data class ConsumptionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: ConsumerType,
    val energyKwh: Double,
    val local: Boolean
)

@Dao
interface ConsumptionDao {

    @Query("SELECT * FROM consumption")
    fun observeAll(): Flow<List<ConsumptionEntity>>

    /** Вставляє новий запис або замінює наявний із тим самим id. */
    @Upsert
    suspend fun save(items: List<ConsumptionEntity>)

    @Query("DELETE FROM consumption WHERE id = :id")
    suspend fun delete(id: String)

    /** Прибирає записи, яких уже немає на сервері, але не чіпає створені на пристрої. */
    @Query("DELETE FROM consumption WHERE local = 0 AND id NOT IN (:ids)")
    suspend fun deleteMissing(ids: List<String>)
}

@Database(entities = [ConsumptionEntity::class], version = 1, exportSchema = false)
abstract class ConsumptionDatabase : RoomDatabase() {
    abstract fun dao(): ConsumptionDao

    companion object {
        fun create(context: Context): ConsumptionDatabase =
            Room.databaseBuilder(context, ConsumptionDatabase::class.java, "consumption.db").build()
    }
}
