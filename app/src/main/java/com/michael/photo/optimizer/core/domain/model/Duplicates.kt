package com.michael.photo.optimizer.core.domain.model

data class DuplicateGroup(
    val original: PhotoItem,
    val duplicates: List<PhotoItem>
)
