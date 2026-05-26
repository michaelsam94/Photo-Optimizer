package com.michael.photo.optimizer.core.domain.usecase

import com.michael.photo.optimizer.core.domain.model.PhotoItem
import com.michael.photo.optimizer.core.domain.repository.PhotoRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class LoadPhotosUseCase @Inject constructor(
    private val repo: PhotoRepository
) {
    operator fun invoke(folderUri: android.net.Uri?): Flow<List<PhotoItem>> = repo.getPhotos(folderUri)
}
