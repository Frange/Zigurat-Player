package com.frange.zigurat.shared.data.repository

import com.frange.zigurat.shared.data.remote.EngineApiClient
import com.frange.zigurat.shared.domain.core.NetworkError
import com.frange.zigurat.shared.domain.core.Result
import com.frange.zigurat.shared.domain.model.StreamInfo
import com.frange.zigurat.shared.domain.repository.EngineRepository
import io.ktor.util.network.UnresolvedAddressException
import kotlinx.coroutines.TimeoutCancellationException
import java.net.ConnectException

class EngineRepositoryImpl(
    private val apiClient: EngineApiClient
) : EngineRepository {

    override suspend fun getStreamUrl(contentId: String, preferPlain: Boolean): Result<StreamInfo, NetworkError> {
        val cleanId = contentId
            .trim()
            .replace("acestream://", "")
            .replace("http://", "")
            .replace("https://", "")

        if (cleanId.isEmpty()) {
            return Result.Error(NetworkError.ServerError)
        }

        return try {
            // HLS first (enables rewind); fall back to the plain MPEG-TS stream.
            val hls = if (preferPlain) null else try {
                apiClient.getManifest(cleanId).response
            } catch (e: TimeoutCancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val response = if (hls == null) apiClient.getStream(cleanId) else null
            val data = hls ?: response?.response
            val playbackUrl = data?.playbackUrl ?: data?.statUrl

            if (playbackUrl != null) {
                Result.Success(
                    StreamInfo(
                        playbackUrl = playbackUrl,
                        statUrl = data?.statUrl,
                        commandUrl = hls?.commandUrl
                    )
                )
            } else {
                println("Engine Engine Error: ${response?.error}")
                Result.Error(NetworkError.ServerError)
            }
        } catch (e: TimeoutCancellationException) {
            Result.Error(NetworkError.RequestTimeout)
        } catch (e: ConnectException) {
            Result.Error(NetworkError.RequestTimeout)
        } catch (e: UnresolvedAddressException) {
            Result.Error(NetworkError.NoInternet)
        } catch (e: Exception) {
            Result.Error(NetworkError.Unknown)
        }
    }
}