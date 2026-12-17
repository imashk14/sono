package dev.imashk.sono.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.imashk.sono.core.database.SonoDatabase
import dev.imashk.sono.core.database.dao.LibraryDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideSonoDatabase(
        @ApplicationContext context: Context,
    ): SonoDatabase = Room.databaseBuilder(
        context,
        SonoDatabase::class.java,
        "sono.db",
    )
        .addMigrations(
            SonoDatabase.MIGRATION_1_2,
            SonoDatabase.MIGRATION_2_3,
            SonoDatabase.MIGRATION_3_4,
        )
        .build()

    @Provides
    fun provideLibraryDao(database: SonoDatabase): LibraryDao = database.libraryDao()
}
