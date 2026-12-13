package it.privacyshield.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        SessionEntity::class,
        DictionaryEntryEntity::class,
        GlobalRuleEntity::class,
        AuditLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PrivacyShieldDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun globalRuleDao(): GlobalRuleDao
    abstract fun auditLogDao(): AuditLogDao

    companion object {
        const val DB_NAME = "privacyshield_vault.db"

        fun create(context: Context, passphrase: ByteArray): PrivacyShieldDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(passphrase)
            return Room.databaseBuilder(
                context.applicationContext,
                PrivacyShieldDatabase::class.java,
                DB_NAME
            )
                .openHelperFactory(factory)
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
        }
    }
}
