package com.frange.zigurat.shared.domain.repository

import com.frange.zigurat.shared.domain.core.NetworkError
import com.frange.zigurat.shared.domain.core.Result
import com.frange.zigurat.shared.domain.model.StreamInfo

interface EngineRepository {
    /** [preferPlain]: ask for the plain MPEG-TS stream first (for streams whose HLS playlist the engine never serves). */
    suspend fun getStreamUrl(contentId: String, preferPlain: Boolean = false): Result<StreamInfo, NetworkError>
}