package org.jetbrains.amper.fswatching;

import java.nio.file.Path;
import java.util.Set;
import kotlinx.coroutines.CoroutineScope;
import kotlinx.coroutines.channels.BufferOverflow;
import kotlinx.coroutines.flow.SharedFlow;

import static kotlinx.coroutines.flow.SharedFlowKt.MutableSharedFlow;

/** Overrides the Kotlin Toolchain 0.14.1 watcher only in the manual hot reload launcher. */
public final class WatchPathsKt {
    private WatchPathsKt() {}

    public static SharedFlow<?> watchPaths(CoroutineScope scope, Set<Path> paths) {
        System.err.println("Compose Hot Reload: file watching disabled; reload manually via MCP.");
        return MutableSharedFlow(0, 0, BufferOverflow.SUSPEND);
    }
}
