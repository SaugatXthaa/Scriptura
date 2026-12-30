package com.createsongs.ui

import androidx.compose.runtime.Composable

/* Scriptura host glue (the ONLY new file added to this package — every file
 * from the original CreateSongs project stays byte-for-byte 1:1). The
 * standalone app constructed its Platform inside MainActivity.onCreate /
 * MainViewController; embedded under Scriptura's Tools tab the platform
 * object is created at composition time instead, so the shared UI code
 * needs no changes at all. */
@Composable
expect fun rememberCreateSongsPlatform(): Platform
