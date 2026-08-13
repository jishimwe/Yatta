package com.jpishimwe.yatta.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.di.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** One bundled license's title, SPDX id, and full text — read once off [IoDispatcher] from the
 * app's assets ([BundledLicense.assetFileName]). */
data class LicenseText(
    val title: String,
    val spdxId: String,
    val body: String,
)

sealed interface AboutLicensesUiState {
    data object Loading : AboutLicensesUiState

    /** No `Empty` case — [BUNDLED_LICENSES] is a fixed constant list, not data that can come back
     * empty. */
    data class Loaded(
        val licenses: List<LicenseText>,
    ) : AboutLicensesUiState
}

/**
 * Reads the three bundled license texts off [ioDispatcher], not a synchronous `remember{}` read —
 * consistent with the rest of this codebase's discipline ([SettingsViewModel] already reads two
 * on-disk sizes via `withContext(ioDispatcher)`), not because three few-KB asset reads are
 * meaningfully slow. No error handling around the read: a missing bundled asset is a build defect
 * (caught by `AboutLicensesViewModelTest`), not a runtime condition to design around.
 */
@HiltViewModel
class AboutLicensesViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<AboutLicensesUiState>(AboutLicensesUiState.Loading)
        val uiState: StateFlow<AboutLicensesUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                val licenses =
                    withContext(ioDispatcher) {
                        BUNDLED_LICENSES.map { entry ->
                            LicenseText(
                                title = entry.title,
                                spdxId = entry.spdxId,
                                body =
                                    context.assets.open(entry.assetFileName).bufferedReader().use {
                                        it.readText()
                                    },
                            )
                        }
                    }
                _uiState.value = AboutLicensesUiState.Loaded(licenses)
            }
        }
    }
