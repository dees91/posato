package app.posato

import app.posato.di.IosApplicationRuntime

/**
 * The process's Posato runtime. The application delegate creates it at launch, before any scene, so a CloudKit push
 * that wakes Posato in the background finds the sync and the session owner (`SYNC-028`); the first scene's view
 * controller then uses the same runtime.
 */
class PosatoRuntime internal constructor(
    internal val runtime: IosApplicationRuntime,
)
