package com.onthecrow.nimbus.internal

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.ui.node.ModifierNodeElement

/**
 * Carries `Modifier.nimbus`'s arguments to [NimbusNode] and keeps it up to date as they change.
 *
 * It is a data class on purpose: Compose compares elements by equality to decide whether a node
 * needs updating at all, so an unchanged set of arguments costs nothing.
 */
internal data class NimbusElement(
    val params: NimbusParams,
    val active: Boolean,
    val activationSpec: AnimationSpec<Float>,
) : ModifierNodeElement<NimbusNode>() {
    override fun create() = NimbusNode(params, active, activationSpec)

    override fun update(node: NimbusNode) = node.update(params, active, activationSpec)
}
