package com.bhaskar.tangle.data.persistence

import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SpaceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant

class RoomSpaceRepository(
    private val spaceDao: SpaceDao,
    private val chatDao: ChatDao? = null
) : SpaceRepository {
    override suspend fun save(space: Space) {
        spaceDao.insert(space.toEntity())
    }

    override suspend fun update(space: Space) {
        spaceDao.insert(space.toEntity())
    }

    override fun observeAll(): Flow<List<Space>> {
        return spaceDao.observeAll().map { list -> list.map { it.toDomain() } }
    }

    override suspend fun getById(id: SpaceId): Space? {
        return spaceDao.getById(id.value)?.toDomain()
    }

    override suspend fun delete(id: SpaceId) {
        chatDao?.deleteMessagesForSpace(id.value)
        spaceDao.deleteById(id.value)
    }

    private fun Space.toEntity(): SpaceEntity {
        return SpaceEntity(
            id = id.value,
            name = name,
            createdAt = createdAt.toEpochMilliseconds(),
            itemCount = itemCount,
            isUserCreated = isUserCreated
        )
    }

    private fun SpaceEntity.toDomain(): Space {
        return Space(
            id = SpaceId(id),
            name = name,
            createdAt = Instant.fromEpochMilliseconds(createdAt),
            itemCount = itemCount,
            isUserCreated = isUserCreated
        )
    }
}
