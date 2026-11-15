package com.bhaskar.tangle.domain.network

import com.bhaskar.tangle.data.persistence.ChatDao
import com.bhaskar.tangle.data.persistence.ChatMessageEntity
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ChatRepository
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.repository.StoredChatMessage
import com.bhaskar.tangle.domain.repository.VectorStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Instant

/**
 * Synchronizes spaces, items, embeddings, and chat histories across local area network peers.
 *
 * Implements a conflict-free, state-based snapshot merge: entities are reconciled using immutable
 * identity matching and timestamp-based last-write-wins convergence. Missing binary payloads
 * are pulled on-demand from the peer's shared storage.
 */
class PeerSyncEngine(
    private val spaceRepo: SpaceRepository,
    private val itemRepo: ItemRepository,
    private val vectorStore: VectorStoreRepository,
    private val chatDao: ChatDao? = null,
    private val transport: PeerNetworkTransport? = null,
    private val fileExistsChecker: (String) -> Boolean = ::localFileExists,
    private val sharedFileWriter: (String, ByteArray) -> String? = ::writeSharedItemFileBytes,
    private val chatRepository: ChatRepository? = null
) {
    private val syncMutex = Mutex()

    suspend fun buildLocalSnapshot(localNode: PeerNodeInfo? = null): SyncPayload = withContext(Dispatchers.IO) {
        val spaces = spaceRepo.observeAll().first().map { space ->
            val createdMs = space.createdAt.toEpochMilliseconds()
            SyncSpaceDto(
                id = space.id.value,
                name = space.name,
                createdAtEpochMs = createdMs,
                updatedAtEpochMs = createdMs,
                itemCount = space.itemCount,
                isUserCreated = space.isUserCreated
            )
        }

        val items = itemRepo.observeAll().first().map { item ->
            val vector = vectorStore.getEmbedding(item.id)?.toList()
            val explanation = item.clusterExplanation
            val sharedFileName = extractSharedFileName(item.rawStoragePath, item.contentType)
            SyncItemDto(
                id = item.id.value,
                contentType = item.contentType.name,
                rawStoragePath = item.rawStoragePath,
                sharedFileName = sharedFileName,
                extractedText = item.extractedText,
                extractionStatus = item.extractionStatus.name,
                capturedAtEpochMs = item.capturedAt.toEpochMilliseconds(),
                spaceId = item.spaceId?.value,
                similarityScore = explanation?.similarityScore,
                decisionMethod = explanation?.decisionMethod?.name,
                matchedSignals = explanation?.matchedSignals.orEmpty().map { sig ->
                    SyncMatchedSignalDto(
                        label = sig.label,
                        detail = sig.detail
                    )
                },
                embedding = vector
            )
        }

        val chats = runCatching {
            if (chatRepository != null) {
                chatRepository.getAllMessages().map { msg ->
                    SyncChatMessageDto(
                        id = msg.id,
                        spaceId = msg.spaceId,
                        text = msg.text,
                        isUser = msg.isUser,
                        createdAt = msg.createdAt
                    )
                }
            } else {
                chatDao?.getAllMessages().orEmpty().map { msg ->
                    SyncChatMessageDto(
                        id = msg.id,
                        spaceId = msg.spaceId,
                        text = msg.text,
                        isUser = msg.isUser,
                        createdAt = msg.createdAt
                    )
                }
            }
        }.getOrDefault(emptyList())

        SyncPayload(
            sourceNode = localNode,
            spaces = spaces,
            items = items,
            chatMessages = chats
        )
    }

    suspend fun mergeSnapshot(
        remotePayload: SyncPayload,
        peerBaseUrl: String? = null
    ): SyncMergeResponse = withContext(Dispatchers.IO) {
        syncMutex.withLock {
        val localSpaces = spaceRepo.observeAll().first().associateBy { it.id.value }.toMutableMap()
        val spaceIdRemap = mutableMapOf<String, String>()
        var mergedSpaceCount = 0

        for (remoteSpace in remotePayload.spaces) {
            val existingById = localSpaces[remoteSpace.id]
            if (existingById != null) {
                val existingMs = existingById.createdAt.toEpochMilliseconds()
                val keepRemoteName = remoteSpace.updatedAtEpochMs >= existingMs
                val merged = Space(
                    id = SpaceId(remoteSpace.id),
                    name = if (keepRemoteName) remoteSpace.name else existingById.name,
                    createdAt = Instant.fromEpochMilliseconds(minOf(existingMs, remoteSpace.createdAtEpochMs)),
                    itemCount = maxOf(existingById.itemCount, remoteSpace.itemCount),
                    isUserCreated = existingById.isUserCreated || remoteSpace.isUserCreated
                )
                spaceRepo.save(merged)
                localSpaces[merged.id.value] = merged
                mergedSpaceCount++
            } else {
                val normalizedRemoteName = remoteSpace.name.trim().lowercase()
                val existingByName = localSpaces.values.firstOrNull {
                    it.name.trim().lowercase() == normalizedRemoteName
                }
                if (existingByName != null) {
                    val canonicalId = if (existingByName.id.value <= remoteSpace.id) {
                        existingByName.id.value
                    } else {
                        remoteSpace.id
                    }
                    if (canonicalId == existingByName.id.value) {
                        spaceIdRemap[remoteSpace.id] = existingByName.id.value
                        val merged = existingByName.copy(
                            isUserCreated = existingByName.isUserCreated || remoteSpace.isUserCreated
                        )
                        spaceRepo.save(merged)
                        localSpaces[merged.id.value] = merged
                    } else {
                        spaceIdRemap[existingByName.id.value] = remoteSpace.id
                        val oldLocalId = existingByName.id
                        val merged = Space(
                            id = SpaceId(remoteSpace.id),
                            name = remoteSpace.name,
                            createdAt = Instant.fromEpochMilliseconds(
                                minOf(existingByName.createdAt.toEpochMilliseconds(), remoteSpace.createdAtEpochMs)
                            ),
                            itemCount = maxOf(existingByName.itemCount, remoteSpace.itemCount),
                            isUserCreated = existingByName.isUserCreated || remoteSpace.isUserCreated
                        )
                        spaceRepo.save(merged)
                        spaceRepo.delete(oldLocalId)
                        localSpaces.remove(oldLocalId.value)
                        localSpaces[merged.id.value] = merged
                    }
                    mergedSpaceCount++
                } else {
                    val created = Space(
                        id = SpaceId(remoteSpace.id),
                        name = remoteSpace.name,
                        createdAt = Instant.fromEpochMilliseconds(remoteSpace.createdAtEpochMs),
                        itemCount = remoteSpace.itemCount,
                        isUserCreated = remoteSpace.isUserCreated
                    )
                    spaceRepo.save(created)
                    localSpaces[created.id.value] = created
                    mergedSpaceCount++
                }
            }
        }

        // Remap any local items if a local duplicate space was merged into a canonical remote space ID
        if (spaceIdRemap.isNotEmpty()) {
            val currentLocalItems = itemRepo.observeAll().first()
            for (localItem in currentLocalItems) {
                val oldSpaceId = localItem.spaceId?.value ?: continue
                val mappedSpaceId = spaceIdRemap[oldSpaceId] ?: continue
                val updated = localItem.copy(spaceId = SpaceId(mappedSpaceId))
                itemRepo.save(updated)
                val existingVec = vectorStore.getEmbedding(localItem.id)
                if (existingVec != null) {
                    vectorStore.upsertVector(localItem.id, existingVec, updated.spaceId)
                }
            }
        }

        val localItems = itemRepo.observeAll().first().associateBy { it.id.value }.toMutableMap()
        var mergedItemCount = 0

        for (remoteDto in remotePayload.items) {
            val resolvedRawPath = resolveAndSyncSharedFileIfNeeded(remoteDto, peerBaseUrl)
            val mappedSpaceId = remoteDto.spaceId?.let { rawId ->
                SpaceId(spaceIdRemap[rawId] ?: rawId)
            }
            val remoteExplanation = remoteDto.decisionMethod?.let { methodStr ->
                val method = runCatching { DecisionMethod.valueOf(methodStr) }
                    .getOrDefault(DecisionMethod.DETERMINISTIC_SIMILARITY)
                val signals = remoteDto.matchedSignals.map { sig ->
                    MatchedSignal(
                        label = sig.label,
                        detail = sig.detail
                    )
                }
                ClusterExplanation(
                    matchedSignals = signals,
                    similarityScore = remoteDto.similarityScore,
                    decisionMethod = method
                )
            }

            val remoteContentType = runCatching { ContentType.valueOf(remoteDto.contentType) }
                .getOrDefault(ContentType.TEXT)
            val remoteStatus = runCatching { ExtractionStatus.valueOf(remoteDto.extractionStatus) }
                .getOrDefault(ExtractionStatus.SUCCESS)

            val candidateItem = Item(
                id = ItemId(remoteDto.id),
                contentType = remoteContentType,
                rawStoragePath = resolvedRawPath,
                extractedText = remoteDto.extractedText,
                extractionStatus = remoteStatus,
                capturedAt = Instant.fromEpochMilliseconds(remoteDto.capturedAtEpochMs),
                spaceId = mappedSpaceId,
                clusterExplanation = remoteExplanation
            )

            val existing = localItems[remoteDto.id]
            val winner = if (existing == null) {
                candidateItem
            } else {
                selectBetterItemVersion(existing, candidateItem)
            }

            itemRepo.save(winner)
            localItems[winner.id.value] = winner
            mergedItemCount++

            val remoteVector = remoteDto.embedding?.takeIf { it.isNotEmpty() }?.toFloatArray()
            if (remoteVector != null) {
                vectorStore.upsertVector(winner.id, remoteVector, winner.spaceId)
            } else {
                val localVector = vectorStore.getEmbedding(winner.id)
                if (localVector != null) {
                    vectorStore.upsertVector(winner.id, localVector, winner.spaceId)
                }
            }
        }

        var mergedChatCount = 0
        if (chatRepository != null || chatDao != null) {
            for (chatDto in remotePayload.chatMessages) {
                val targetSpaceId = spaceIdRemap[chatDto.spaceId] ?: chatDto.spaceId
                if (chatRepository != null) {
                    chatRepository.insertMessage(
                        StoredChatMessage(
                            id = chatDto.id,
                            spaceId = targetSpaceId,
                            text = chatDto.text,
                            isUser = chatDto.isUser,
                            createdAt = chatDto.createdAt
                        )
                    )
                } else {
                    chatDao?.insertMessage(
                        ChatMessageEntity(
                            id = chatDto.id,
                            spaceId = targetSpaceId,
                            text = chatDto.text,
                            isUser = chatDto.isUser,
                            createdAt = chatDto.createdAt
                        )
                    )
                }
                mergedChatCount++
            }
        }

        // Recalculate space.itemCount across all spaces
        val finalItems = itemRepo.observeAll().first()
        val finalSpaces = spaceRepo.observeAll().first()
        for (space in finalSpaces) {
            val count = finalItems.count { it.spaceId == space.id }
            if (space.itemCount != count) {
                spaceRepo.save(space.copy(itemCount = count))
            }
        }

        SyncMergeResponse(
            mergedSpaces = mergedSpaceCount,
            mergedItems = mergedItemCount,
            mergedChats = mergedChatCount,
            totalSpaces = finalSpaces.size,
            totalItems = finalItems.size
        )
        }
    }

    private suspend fun resolveAndSyncSharedFileIfNeeded(
        dto: SyncItemDto,
        peerBaseUrl: String?
    ): String {
        val rawPath = dto.rawStoragePath
        val sharedFileName = dto.sharedFileName
            ?: if (rawPath.contains("shared_items/") || rawPath.contains("/items/")) {
                rawPath.substringAfterLast('/')
            } else {
                null
            }

        if (sharedFileName.isNullOrBlank()) return rawPath
        if (fileExistsChecker(rawPath)) return rawPath

        val endpoint = parseHostAndPort(peerBaseUrl) ?: return rawPath
        val activeTransport = transport ?: return rawPath

        val downloadedBytes = runCatching {
            activeTransport.downloadSharedFile(endpoint.first, endpoint.second, sharedFileName)
        }.getOrNull() ?: return rawPath

        return sharedFileWriter(sharedFileName, downloadedBytes) ?: rawPath
    }

    private fun selectBetterItemVersion(local: Item, remote: Item): Item {
        val localRank = extractionRank(local.extractionStatus)
        val remoteRank = extractionRank(remote.extractionStatus)
        if (remoteRank > localRank) return remote
        if (localRank > remoteRank) return local

        val localManual = local.clusterExplanation?.decisionMethod == DecisionMethod.USER_MANUAL
        val remoteManual = remote.clusterExplanation?.decisionMethod == DecisionMethod.USER_MANUAL
        if (remoteManual && !localManual) return remote
        if (localManual && !remoteManual) return local

        if (local.spaceId == null && remote.spaceId != null) return remote
        if (local.spaceId != null && remote.spaceId == null) return local

        return if (remote.capturedAt >= local.capturedAt) {
            remote.copy(
                rawStoragePath = if (fileExistsChecker(local.rawStoragePath)) local.rawStoragePath else remote.rawStoragePath
            )
        } else {
            local
        }
    }

    private fun extractionRank(status: ExtractionStatus): Int = when (status) {
        ExtractionStatus.SUCCESS -> 3
        ExtractionStatus.PENDING -> 2
        ExtractionStatus.FAILED -> 1
    }

    private fun extractSharedFileName(rawPath: String, contentType: ContentType): String? {
        if (rawPath.isBlank()) return null
        if (rawPath.contains("shared_items/") || rawPath.contains("/items/")) {
            return rawPath.substringAfterLast('/').takeIf { it.isNotBlank() }
        }
        if (contentType != ContentType.TEXT && rawPath.contains('/')) {
            return rawPath.substringAfterLast('/').takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun parseHostAndPort(peerBaseUrl: String?): Pair<String, Int>? {
        if (peerBaseUrl.isNullOrBlank()) return null
        val stripped = peerBaseUrl
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore('/')
            .trim()
        if (stripped.isBlank()) return null
        val host = stripped.substringBefore(':').trim()
        val port = stripped.substringAfter(':', "8462").toIntOrNull() ?: 8462
        return if (host.isNotBlank()) host to port else null
    }
}
