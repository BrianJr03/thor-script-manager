package jr.brian.thorsm.ui

import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel

/**
 * The [VM] for script profile [profileId], made by its assisted [VMF] factory. One instance per class and profile in
 * the current ViewModel store, so every section (and the side panel) on a screen shares it, and switching back to a
 * profile finds its screens as they were left.
 */
@Composable
inline fun <reified VM : ViewModel, reified VMF> profileViewModel(
    profileId: String,
    noinline create: (VMF, String) -> VM,
): VM = hiltViewModel<VM, VMF>(key = profileViewModelKey(VM::class.java.name, profileId)) { factory -> create(factory, profileId) }

/**
 * A ViewModel store key for [viewModelClass] and [profileId]. A key replaces the class name in the store, so it
 * carries the class too: two classes under one key would replace each other.
 */
fun profileViewModelKey(viewModelClass: String, profileId: String): String = "$viewModelClass:$profileId"
