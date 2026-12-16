package app.posato.feature.onboarding.data

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.posato.core.database.PosatoDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal enum class SetupCompletion {
    UNKNOWN,
    INCOMPLETE,
    COMPLETE
}

internal sealed interface LocalSetupResult<out T> {
    data class Success<T>(
        val value: T
    ) : LocalSetupResult<T>

    data class Failure(
        val reason: LocalSetupFailure
    ) : LocalSetupResult<Nothing>
}

internal enum class LocalSetupFailure {
    CORRUPTION,
    STORAGE_FAILURE
}

internal interface LocalSetupStore {
    suspend fun read(): LocalSetupResult<SetupCompletion>

    suspend fun markComplete(): LocalSetupResult<Unit>

    /** Whether this device already told a linked workspace to update its other devices for pause sets. */
    suspend fun readPauseSetNoticeShown(): LocalSetupResult<Boolean>

    suspend fun markPauseSetNoticeShown(): LocalSetupResult<Unit>

    /** The last version, as "1.9", whose "What's new" this device showed or that setup recorded; null before either. */
    suspend fun readWhatsNewVersion(): LocalSetupResult<String?>

    suspend fun markWhatsNewVersion(version: String): LocalSetupResult<Unit>
}

internal class SqlLocalSetupStore(
    private val database: PosatoDatabase,
    private val databaseDispatcher: CoroutineDispatcher
) : LocalSetupStore {
    override suspend fun read(): LocalSetupResult<SetupCompletion> {
        return databaseCall {
            val rows = database.localSetupQueries.selectSetupState().awaitAsList()
            if (rows.size > 1) {
                failLocalSetupStore(LocalSetupFailure.CORRUPTION)
            }
            val singleton = rows.singleOrNull() ?: return@databaseCall SetupCompletion.INCOMPLETE
            if (singleton != 1L) {
                failLocalSetupStore(LocalSetupFailure.CORRUPTION)
            }
            SetupCompletion.COMPLETE
        }
    }

    override suspend fun markComplete(): LocalSetupResult<Unit> {
        return databaseCall {
            database.localSetupQueries.markSetupComplete()
        }
    }

    override suspend fun readPauseSetNoticeShown(): LocalSetupResult<Boolean> {
        return databaseCall {
            database.localSetupQueries.selectPauseSetNotice().awaitAsList().isNotEmpty()
        }
    }

    override suspend fun markPauseSetNoticeShown(): LocalSetupResult<Unit> {
        return databaseCall {
            database.localSetupQueries.markPauseSetNoticeShown()
        }
    }

    override suspend fun readWhatsNewVersion(): LocalSetupResult<String?> {
        return databaseCall {
            database.localSetupQueries.selectWhatsNewVersion().awaitAsList().singleOrNull()
        }
    }

    override suspend fun markWhatsNewVersion(version: String): LocalSetupResult<Unit> {
        return databaseCall {
            database.localSetupQueries.markWhatsNewVersion(version)
        }
    }

    private suspend fun <T> databaseCall(block: suspend () -> T): LocalSetupResult<T> {
        return withContext(databaseDispatcher) {
            try {
                LocalSetupResult.Success(
                    database.transactionWithResult {
                        block()
                    },
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: LocalSetupStoreException) {
                LocalSetupResult.Failure(failure.reason)
            } catch (_: Exception) {
                LocalSetupResult.Failure(LocalSetupFailure.STORAGE_FAILURE)
            }
        }
    }
}

private class LocalSetupStoreException(
    val reason: LocalSetupFailure
) : Exception()

private fun failLocalSetupStore(reason: LocalSetupFailure): Nothing {
    throw LocalSetupStoreException(reason)
}
