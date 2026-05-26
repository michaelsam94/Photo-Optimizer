package com.michael.photo.optimizer.core.data

import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.michael.photo.optimizer.core.domain.model.CompressionConfig
import com.michael.photo.optimizer.core.domain.model.OutputFormat
import com.michael.photo.optimizer.core.domain.repository.PreferencesRepository
import com.michael.photo.optimizer.core.util.ImageCompressor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : PreferencesRepository {

    companion object Keys {
        val TARGET_KB = intPreferencesKey("target_kb")
        val QUALITY = intPreferencesKey("quality")
        val FORMAT = stringPreferencesKey("output_format")
        val STRIP_EXIF = booleanPreferencesKey("strip_exif")
        val PRESERVE_ORIGINAL = booleanPreferencesKey("preserve_original")
        val OUTPUT_DIRECTORY_URI = stringPreferencesKey("output_directory_uri")
    }

    override val compressionConfig: Flow<CompressionConfig> = dataStore.data.map { prefs ->
        val uriStr = prefs[OUTPUT_DIRECTORY_URI]
        CompressionConfig(
            targetSizeKb = prefs[TARGET_KB] ?: 0,
            quality = prefs[QUALITY] ?: ImageCompressor.DEFAULT_QUALITY,
            outputFormat = OutputFormat.valueOf(prefs[FORMAT] ?: OutputFormat.WEBP_LOSSY.name),
            stripExif = prefs[STRIP_EXIF] ?: true,
            preserveOriginal = prefs[PRESERVE_ORIGINAL] ?: true,
            outputDirectoryUri = if (!uriStr.isNullOrEmpty()) Uri.parse(uriStr) else null
        )
    }

    override suspend fun saveCompressionConfig(config: CompressionConfig) {
        dataStore.edit { prefs ->
            prefs[TARGET_KB] = config.targetSizeKb
            prefs[QUALITY] = config.quality
            prefs[FORMAT] = config.outputFormat.name
            prefs[STRIP_EXIF] = config.stripExif
            prefs[PRESERVE_ORIGINAL] = config.preserveOriginal
            if (config.outputDirectoryUri != null) {
                prefs[OUTPUT_DIRECTORY_URI] = config.outputDirectoryUri.toString()
            } else {
                prefs[OUTPUT_DIRECTORY_URI] = ""
            }
        }
    }
}
