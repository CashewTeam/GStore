/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.state

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PatchProgressStateTest {

    @Test
    fun isRunning_tracksActiveLifecycleAndClearsOnFinishFailOrDismiss() {
        val state = PatchProgressState()
        assertThat(state.isRunning).isFalse()

        state.start("com.example.app", listOf("Patching", "Signing"))
        assertThat(state.isVisible).isTrue()
        assertThat(state.isRunning).isTrue()

        // finish() leaves isVisible=true for auto-dismiss timer, so isRunning must be false
        state.finish()
        assertThat(state.isVisible).isTrue()
        assertThat(state.isComplete).isTrue()
        assertThat(state.isRunning).isFalse()

        state.dismiss()
        assertThat(state.isVisible).isFalse()
        assertThat(state.isRunning).isFalse()

        state.start("com.example.app", listOf("Patching"))
        assertThat(state.isRunning).isTrue()
        state.failStep(0, "Failed")
        assertThat(state.isError).isTrue()
        assertThat(state.isRunning).isFalse()
    }
}
