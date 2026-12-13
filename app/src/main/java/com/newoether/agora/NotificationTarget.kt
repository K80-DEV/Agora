package com.newoether.agora

import kotlinx.coroutines.flow.MutableStateFlow

/** Consumes a notification-driven conversation target exactly once (compare-and-set). */
internal fun consumeNotificationTarget(
    target: MutableStateFlow<String?>,
    expectedId: String,
): Boolean = target.compareAndSet(expectedId, null)