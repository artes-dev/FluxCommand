package com.artesdev.fluxcommand

import android.app.Activity
import flux.*
import kotlinx.coroutines.*

fun Model.runner(activity: Activity) =
    SequenceRunner(
        registry.value,
        object : Capabilities {
            override fun available(hit: Hit) =
                when (hit.cmd.capability) {
                    Capability.LOCAL -> true
                    Capability.SHIZUKU -> store.bridge.state.value == Connection.READY
                    Capability.WINDOW -> activity.isInMultiWindowMode
                }
        },
    )

suspend fun Model.sequence(m: Macro, activity: Activity): Report {
    val undo = mutableListOf<String>()
    val done = mutableListOf<Pair<String, String>>()
    val results =
        runner(activity).execute(
            m,
            { p ->
                progress.value = "Step ${p.index}/${p.total} · ${p.action}"
            },
        ) { step ->
            val out = runCommand(step, activity)
            if (out?.error == true) error(out.plain())
            if (out != null) undo.addAll(out.undo)
            done += step.title to (out?.plain() ?: "Launch requested")
            yield()
        }
    var successes = 0
    return Report(
        m.name,
        results.map { p ->
            if (p.failure == null) done[successes++] else p.action to "Failed · " + p.failure
        },
        results.any { it.failure != null },
        undo = undo.reversed(),
    )
}
