package com.sonivo.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * For what the listener asked for and has to be finished although its page is closed meanwhile. A page's own scope ends with the page:
 * likes, deletions and answers were lost that way, and "Undo" did nothing once the page was gone.
 */
val lasting = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** [write] is finished in any case; [then], which usually moves to another page, only happens while the page is still there. */
fun <T> ViewModel.lasting(write: suspend () -> T, then: (T) -> Unit) { val job = lasting.async { write() }; viewModelScope.launch { then(job.await()) } }
