package com.bhaskar.tangle.data.persistence

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [ItemEntity::class, SpaceEntity::class, EmbeddingEntity::class],
    version = 1
)
@TypeConverters(FloatArrayConverter::class)
abstract class TangleDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun spaceDao(): SpaceDao
    abstract fun embeddingDao(): EmbeddingDao
}
