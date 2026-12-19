package com.nomoresat.dpitunnelcli.data.usecases

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import com.nomoresat.dpitunnelcli.database.AppDatabase
import com.nomoresat.dpitunnelcli.domain.entities.DesyncFirstAttack
import com.nomoresat.dpitunnelcli.domain.entities.DesyncZeroAttack
import com.nomoresat.dpitunnelcli.domain.entities.Profile
import com.nomoresat.dpitunnelcli.domain.usecases.IFetchAllProfilesUseCase
import com.nomoresat.dpitunnelcli.preferences.AppPreferences

class FetchAllProfilesUseCase(private val context: Context): IFetchAllProfilesUseCase {

    private val profileDao = AppDatabase.getInstance(context).profileDao()
    private val appPreferences = AppPreferences.getInstance(context)

    override suspend fun fetch(): List<Profile> = convertList(profileDao.getAll())

    override fun fetchFlow(): Flow<List<Profile>> =
        combine(profileDao.getAllFlow(), appPreferences.changes.onStart { emit(Unit) }) { list, _ -> list }
            .map { convertList(it) }
            .distinctUntilChanged()

    private fun convertList(list: List<com.nomoresat.dpitunnelcli.database.Profile>): List<Profile> {
        val newList = mutableListOf<Profile>()
        val defaultProfileId = appPreferences.defaultProfileId
        var defaultExist = false
        list.forEach { profile ->
            if (profile.id == defaultProfileId)
                defaultExist = true
            newList += Profile(
                id = profile.id,
                enabled = profile.enabled,
                name = profile.name,
                title = profile.title,
                bufferSize = profile.bufferSize,
                splitPosition = profile.splitPosition,
                splitAtSni = profile.splitAtSni,
                wrongSeq = profile.wrongSeq,
                autoTtl = profile.autoTtl,
                fakePacketsTtl = profile.fakePacketsTtl,
                windowSize = profile.windowSize,
                windowScaleFactor = profile.windowScaleFactor,
                inBuiltDNS = profile.inBuiltDNS,
                inBuiltDNSIP = profile.inBuiltDNSIP,
                inBuiltDNSPort = profile.inBuiltDNSPort,
                doh = profile.doh,
                dohServer = profile.dohServer,
                desyncAttacks = profile.desyncAttacks,
                desyncZeroAttack = profile.desyncZeroAttack?.ordinal?.let { DesyncZeroAttack.values()[it] },
                desyncFirstAttack = profile.desyncFirstAttack?.ordinal?.let { DesyncFirstAttack.values()[it] },
                default = profile.id == defaultProfileId
            )
        }
        newList.sortWith { lhs, rhs ->
            // -1 - less than, 1 - greater than, 0 - equal
            if (lhs.default) -1 else if (lhs.enabled && !rhs.default) -1 else 1
        }

        if (!defaultExist) {
            newList.getOrNull(0)?.let {
                it.default = true
                appPreferences.defaultProfileId = it.id
            }
        }
        return newList
    }
}