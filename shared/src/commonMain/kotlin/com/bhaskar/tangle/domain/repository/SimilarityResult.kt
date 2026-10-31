package com.bhaskar.tangle.domain.repository

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId

data class SimilarityResult(val itemId: ItemId, val score: Float, val spaceId: SpaceId?)
