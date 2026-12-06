package com.nico.assistant.data.repository

import com.nico.assistant.data.local.AppLanguage
import com.nico.assistant.data.local.ModelDownloader
import com.nico.assistant.data.local.ModelFileManager
import com.nico.assistant.domain.model.ModelStatus
import com.nico.assistant.domain.repository.ModelAvailabilityRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

// Tracks whether everything the assistant needs is on disk and downloads what is missing:
// speech-to-text and the voice for the app language, each verified by size and SHA-256.
@Singleton
class ModelAvailabilityRepositoryImpl @Inject constructor(
    private val fileManager: ModelFileManager,
    private val downloader: ModelDownloader,
    private val lang: AppLanguage,
) : ModelAvailabilityRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(currentStatus())
    override val status: StateFlow<ModelStatus> = _status.asStateFlow()

    private var downloadJob: Job? = null

    override fun startDownload() {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch {
            val tag = lang.tag.value
            val missing = fileManager.missing(tag)
            val total = fileManager.artifacts(tag).sumOf { it.bytes }
            var done = total - missing.sumOf { it.bytes }
            val needed = missing.sumOf { it.bytes }
            val free = fileManager.modelFile.parentFile?.also { it.mkdirs() }?.usableSpace ?: Long.MAX_VALUE
            if (free < needed + SPARE_BYTES) {
                _status.value = ModelStatus.Failed("Not enough storage: ${(needed + SPARE_BYTES - free) / 1_000_000} MB more needed.")
                return@launch
            }
            for (artifact in missing) {
                var failure: String? = null
                downloader.download(artifact, fileManager.file(artifact)).collect { progress ->
                    when (progress) {
                        is ModelDownloader.DownloadProgress.Progress ->
                            _status.value = ModelStatus.Downloading(done + progress.bytesDone, total)
                        is ModelDownloader.DownloadProgress.Complete -> done += artifact.bytes
                        is ModelDownloader.DownloadProgress.Failed -> failure = progress.message
                    }
                }
                failure?.let {
                    _status.value = ModelStatus.Failed(it)
                    return@launch
                }
            }
            Timber.i("Model files complete for $tag")
            // shortcut: the router is not downloadable yet (see ModelFileManager.modelFile).
            _status.value = if (fileManager.isModelPresent()) ModelStatus.Ready else ModelStatus.Failed("The router model is not published yet.")
        }
    }

    override fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _status.value = currentStatus()
    }

    override fun modelFilePath(): String? =
        fileManager.modelFile.takeIf { fileManager.isModelPresent() }?.absolutePath

    private fun currentStatus(): ModelStatus =
        if (fileManager.isModelPresent() && fileManager.missing(lang.tag.value).isEmpty()) ModelStatus.Ready else ModelStatus.Missing

    private companion object {
        const val SPARE_BYTES = 100_000_000L
    }
}
