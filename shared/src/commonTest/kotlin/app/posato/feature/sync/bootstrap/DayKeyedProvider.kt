package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.data.SyncCryptoProvider

/**
 * The fake provider with an HMAC over every message byte: the fake's own HMAC reads only the first 32 bytes, so every
 * day's checkpoint head name would be the same record.
 */
internal class DayKeyedProvider(
    private val fake: FakeSyncCryptoProvider,
) : SyncCryptoProvider by fake {
    override fun hmacSha256(
        key: ByteArray,
        message: ByteArray,
    ): ByteArray {
        val folded = ByteArray(FOLD_BYTES)
        message.forEachIndexed { index, byte -> folded[index % FOLD_BYTES] = (folded[index % FOLD_BYTES] * 31 + byte).toByte() }
        return fake.hmacSha256(key, folded)
    }

    private companion object {
        const val FOLD_BYTES = 16
    }
}
