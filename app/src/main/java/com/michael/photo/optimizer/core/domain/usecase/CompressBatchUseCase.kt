package com.michael.photo.optimizer.core.domain.usecase

import com.michael.photo.optimizer.core.domain.model.BatchProgress
import com.michael.photo.optimizer.core.domain.model.CompressionConfig
import com.michael.photo.optimizer.core.domain.model.PhotoItem
import com.michael.photo.optimizer.core.domain.model.ProcessingResult
import com.michael.photo.optimizer.core.domain.repository.CompressionRepository
import com.michael.photo.optimizer.core.util.CoroutineDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

class CompressBatchUseCase @Inject constructor(
    private val compressionRepo: CompressionRepository,
    private val dispatchers: CoroutineDispatchers
) {
    /** Emits BatchProgress updates as items complete */
    operator fun invoke(
        items: List<PhotoItem>,
        config: CompressionConfig
    ): Flow<BatchProgress> = flow {
        val total = items.size
        val results = mutableListOf<ProcessingResult>()

        emit(BatchProgress(total = total, completed = 0, currentFileName = "", results = emptyList()))

        for (i in items.indices) {
            val item = items[i]
            emit(BatchProgress(
                total = total,
                completed = i,
                currentFileName = item.displayName,
                results = results.toList()
            ))

            val result = compressionRepo.compress(item, config)
            results.add(result)

            emit(BatchProgress(
                total = total,
                completed = i + 1,
                currentFileName = item.displayName,
                results = results.toList()
            ))
        }
    }.flowOn(dispatchers.default) // CPU / estimation bound flow
}
