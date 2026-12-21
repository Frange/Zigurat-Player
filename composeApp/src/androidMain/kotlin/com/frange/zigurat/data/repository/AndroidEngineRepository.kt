package com.frange.zigurat.data.repository

import com.frange.zigurat.platform.EngineAndroidController
import com.frange.zigurat.shared.domain.core.NetworkError
import com.frange.zigurat.shared.domain.core.Result
import com.frange.zigurat.shared.domain.model.StreamInfo
import com.frange.zigurat.shared.domain.repository.EngineRepository

class AndroidEngineRepository(
    private val controller: EngineAndroidController
) : EngineRepository {

    override suspend fun getStreamUrl(contentId: String, preferPlain: Boolean): Result<StreamInfo, NetworkError> {
        val result = controller.startSession(contentId, preferPlain)

        return if (result.isSuccess) {
            Result.Success(result.getOrThrow())
        } else {
            val failure = result.exceptionOrNull()
            val errorMessage = failure?.message ?: ""
            com.frange.zigurat.presentation.main.PlaybackFlags.lastError =
                "${failure?.javaClass?.simpleName.orEmpty()}: ${errorMessage.take(160)}"

            val networkError = when {
                errorMessage.contains("premium", ignoreCase = true) -> NetworkError.Premium
                errorMessage.contains("refused", ignoreCase = true) -> NetworkError.Refused
                else -> NetworkError.Unknown
            }

            Result.Error(networkError)
        }
    }
}