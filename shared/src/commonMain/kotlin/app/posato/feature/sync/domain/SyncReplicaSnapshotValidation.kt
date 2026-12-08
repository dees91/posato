package app.posato.feature.sync.domain

import app.posato.feature.sync.data.CheckpointBundle
import app.posato.feature.sync.data.CheckpointCodec
import app.posato.feature.sync.data.DecodeBundleResult
import app.posato.feature.sync.data.DurableClockState
import app.posato.feature.sync.data.EncryptedBundleCodec
import app.posato.feature.sync.data.MergedCheckpoint
import app.posato.feature.sync.data.OpenCheckpointResult
import app.posato.feature.sync.data.ReadCheckpointHeadResult
import app.posato.feature.sync.data.ReplicaBaseCodec
import app.posato.feature.sync.data.StoredAcceptedBundle
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.data.SyncOperationCodec
import app.posato.feature.sync.data.SyncReplicaSnapshot
import app.posato.feature.sync.data.useAndClear

/** The reduction of [this] snapshot's accepted operations, built once when a writer opens. */
internal fun SyncReplicaSnapshot.reduction(): ReplicaReduction {
    val reduction = ReplicaReduction()
    checkpoints.forEach { merged -> reduction.merge(merged.state.authors.map(CheckpointBundle::operation), merged.state.entries) }
    base?.let { base -> reduction.merge(base.state.authors.map(CheckpointBundle::operation), base.state.entries) }
    acceptedBundles.values.forEach { stored -> reduction.apply(stored.operation) }
    return reduction
}

/** The key each merged checkpoint and the base give their authors; null when two of them disagree. */
private fun SyncReplicaSnapshot.checkpointKeys(): Map<AuthorId, PublicSigningKey>? {
    val keys = mutableMapOf<AuthorId, PublicSigningKey>()
    (checkpoints.flatMap { merged -> merged.state.authors } + base?.state?.authors.orEmpty()).forEach { author ->
        val held = keys.getOrPut(author.operation.authorId) { author.operation.publicSigningKey }
        if (held != author.operation.publicSigningKey) return null
    }
    return keys
}

internal fun SyncReplicaSnapshot.isAuthenticatedBy(
    cryptoProvider: SyncCryptoProvider,
    transportKey: TransportKey,
    reduction: ReplicaReduction,
): Boolean {
    val codec = EncryptedBundleCodec(cryptoProvider)
    val checkpointKeys = checkpointKeys() ?: return false

    return reduction.isConsistent &&
        checkpointsAreValid(CheckpointCodec(cryptoProvider), transportKey) &&
        (base == null || ReplicaBaseCodec(cryptoProvider).isAuthentic(base, context, transportKey)) &&
        acceptedBundlesAreValid(codec, transportKey) &&
        acceptedBundles.values.haveValidAuthorHistories(checkpointKeys) &&
        hasClockStateWithinConservativeReachabilityBounds() &&
        hasValidStagingState(checkpointKeys.keys) &&
        stagedBundlesAreValid(codec, transportKey) &&
        terminalExpiryFacts.all(reduction.applicableSessionStartIds()::contains)
}

private fun SyncReplicaSnapshot.acceptedBundlesAreValid(
    codec: EncryptedBundleCodec,
    transportKey: TransportKey,
): Boolean {
    return acceptedBundles.all { (bundleId, stored) ->
        val decoded = codec.decode(stored.bundle, context, transportKey)
        decoded is DecodeBundleResult.Success &&
            bundleId == stored.operation.operationId &&
            decoded.operation == stored.operation &&
            SyncOperationCodec.encode(stored.operation)
                ?.useAndClear(stored.operationBytes::contentEquals) == true
    }
}

/** Each merged checkpoint's chunks still open, with every reader check, to exactly the state the replica keeps. */
private fun SyncReplicaSnapshot.checkpointsAreValid(
    codec: CheckpointCodec,
    transportKey: TransportKey,
): Boolean {
    return checkpoints.map(MergedCheckpoint::checkpointId).distinct().size == checkpoints.size &&
        checkpoints.all { merged ->
            val first = merged.chunks.firstOrNull() ?: return@all false
            val head = (codec.readHead(first, context, transportKey) as? ReadCheckpointHeadResult.Success)?.head
            val opened = head?.let { codec.open(it, merged.chunks, context, transportKey, merged.mergedAtMillis) } as? OpenCheckpointResult.Success
            opened != null &&
                opened.checkpoint.checkpointId == merged.checkpointId &&
                opened.checkpoint.horizonMillis == merged.horizonMillis &&
                opened.checkpoint.signer == merged.signer &&
                opened.checkpoint.state == merged.state
        }
}

private fun SyncReplicaSnapshot.hasClockStateWithinConservativeReachabilityBounds(): Boolean {
    val initialClock = HybridLogicalClock(0, 0)
    val terminalClock = HybridLogicalClock(SyncFormatLimits.MAX_PHYSICAL_MILLIS, SyncFormatLimits.MAX_LOGICAL_COUNTER)
    val operations = acceptedBundles.values.map(StoredAcceptedBundle::operation)
    // A compaction deletes rows the bound below would count, so the base's clock at compaction stands for them.
    val checkpointClocks = checkpoints.map { merged -> merged.state.greatestClock } + listOfNotNull(base?.state?.greatestClock, base?.clock)
    val hasConsistentExhaustion = (clockState.last == terminalClock) == clockState.isExhausted
    val isWithinReachabilityBounds = if (operations.isEmpty() && checkpointClocks.isEmpty()) {
        clockState == DurableClockState(initialClock, false)
    } else {
        val lowerClock = checkNotNull((operations.map(SyncOperation::clock) + checkpointClocks).maxOrNull())
        val remoteUpperState = checkpointClocks.fold(
            advanceRemoteClock(DurableClockState(lowerClock, lowerClock == terminalClock), operations),
        ) { state, clock -> advancePast(state, clock) }
        val canExhaustWithoutAnotherOperation = reserveLocalClocks(
            remoteUpperState,
            remoteUpperState.last.physicalMillis,
            2,
        ) == null
        val upperClock = if (canExhaustWithoutAnotherOperation) terminalClock else remoteUpperState.last

        clockState.last != initialClock && clockState.last in lowerClock..upperClock
    }

    return hasConsistentExhaustion && isWithinReachabilityBounds
}

private fun SyncReplicaSnapshot.stagedBundlesAreValid(
    codec: EncryptedBundleCodec,
    transportKey: TransportKey,
): Boolean {
    return stagedBundles.all { (bundleId, stored) ->
        val decoded = codec.decode(stored.bundle, context, transportKey)
        decoded is DecodeBundleResult.Success &&
            bundleId == stored.operation.operationId &&
            decoded.operation == stored.operation &&
            stored.operation.authorSequence > 1L &&
            stored.operation.payload != SyncOperationPayload.AuthorRegister &&
            SyncOperationCodec.encode(stored.operation)
                ?.useAndClear(stored.operationBytes::contentEquals) == true
    }
}

private fun SyncReplicaSnapshot.hasValidStagingState(checkpointAuthorIds: Set<AuthorId>): Boolean {
    val acceptedAuthorIds = acceptedBundles.values.mapTo(mutableSetOf()) { stored -> stored.operation.authorId } + checkpointAuthorIds
    val operationsByAuthor = stagedBundles.values.map { stored -> stored.operation }.groupBy(SyncOperation::authorId)

    return stagedBundles.size <= SyncFormatLimits.MAX_STAGED_BUNDLES &&
        stagedBundles.keys.none(acceptedBundles::containsKey) &&
        operationsByAuthor.keys.none(acceptedAuthorIds::contains) &&
        operationsByAuthor.values.all { operations ->
            val sequences = operations.map(SyncOperation::authorSequence)
            operations.size <= SyncFormatLimits.MAX_UNKNOWN_AUTHOR_BUNDLES &&
                sequences.distinct().size == sequences.size
        }
}

/** Every author has its registration row, or a merged checkpoint that gives its key; all of its rows carry that key. */
private fun Collection<StoredAcceptedBundle>.haveValidAuthorHistories(checkpointKeys: Map<AuthorId, PublicSigningKey>): Boolean {
    return map(StoredAcceptedBundle::operation).groupBy(SyncOperation::authorId).entries.all { (authorId, operations) ->
        val registration = operations.singleOrNull { operation -> operation.authorSequence == 1L }
        val key = registration?.publicSigningKey ?: checkpointKeys[authorId] ?: return@all false
        val sequences = operations.map(SyncOperation::authorSequence)

        (registration == null || registration.payload == SyncOperationPayload.AuthorRegister) &&
            checkpointKeys[authorId].let { checkpointKey -> checkpointKey == null || checkpointKey == key } &&
            sequences.distinct().size == sequences.size &&
            operations.all { operation ->
                operation.publicSigningKey == key &&
                    (operation.payload != SyncOperationPayload.AuthorRegister || operation.authorSequence == 1L)
            }
    }
}
