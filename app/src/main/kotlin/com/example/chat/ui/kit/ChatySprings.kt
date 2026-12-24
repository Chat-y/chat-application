package com.example.chat.ui.kit

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.Alignment

/** Compose form of a token. Interrupting it keeps the current position and velocity. */
fun <T> ChatySpringToken.spec(visibilityThreshold: T? = null): SpringSpec<T> =
    spring(dampingRatio = dampingRatio, stiffness = stiffness, visibilityThreshold = visibilityThreshold)

/** Same end state without movement when motion is reduced. */
fun <T> ChatySpringToken.specOrSnap(reduceMotion: Boolean): FiniteAnimationSpec<T> =
    if (reduceMotion) snap() else spec()

/** A panel rising from the edge below it. */
fun chatyRiseIn(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) EnterTransition.None
    else expandVertically(ChatySprings.expand.spec(), expandFrom = Alignment.Top) + fadeIn(tween(ChatyMotion.fastMs))

fun chatySinkOut(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) ExitTransition.None
    else shrinkVertically(ChatySprings.expand.spec(), shrinkTowards = Alignment.Top) + fadeOut(tween(ChatyMotion.instantMs))
