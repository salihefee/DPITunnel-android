package com.nomoresat.dpitunnelcli.domain.usecases

import kotlinx.coroutines.flow.Flow
import com.nomoresat.dpitunnelcli.domain.entities.Profile

interface IFetchAllProfilesUseCase {
    suspend fun fetch(): List<Profile>
    /** All profiles, re-emitted when profiles or the default profile change. */
    fun fetchFlow(): Flow<List<Profile>>
}