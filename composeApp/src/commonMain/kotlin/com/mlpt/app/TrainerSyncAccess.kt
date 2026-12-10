package com.mlpt.app

internal const val localTrainerSync = "http://127.0.0.1:8787"
internal val trainerSyncCredential = Regex("[A-Za-z0-9_-]{43}")
private val httpsOrigin = Regex("https://(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,63}")
private const val inviteQrPrefix = "mzfit-client-invite:v1:"

internal data class TrainerSyncAccess(val origin: String, val credential: String) {
    fun code(): String = if (origin == localTrainerSync) credential else "$origin#$credential"
}

internal fun parseTrainerSyncCode(code: String, allowLocal: Boolean = false): TrainerSyncAccess? {
    val value = code.trim()
    if (allowLocal && trainerSyncCredential.matches(value)) return TrainerSyncAccess(localTrainerSync, value)
    val origin = value.substringBefore('#')
    val credential = value.substringAfter('#', "")
    return if (origin.length <= 261 && httpsOrigin.matches(origin) && trainerSyncCredential.matches(credential)) {
        TrainerSyncAccess(origin, credential)
    } else null
}

internal fun TrainerSyncAccess.inviteQrPayload(): String = inviteQrPrefix + code()

internal fun parseTrainerInviteQr(payload: String, allowLocal: Boolean = false): TrainerSyncAccess? {
    if (!payload.startsWith(inviteQrPrefix) || payload.length > inviteQrPrefix.length + 320) return null
    return parseTrainerSyncCode(payload.removePrefix(inviteQrPrefix), allowLocal = allowLocal)
}
