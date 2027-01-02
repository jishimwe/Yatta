package com.jpishimwe.yatta.ui.library

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import com.jpishimwe.yatta.reader.comicIdFor
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.toComicInput
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

sealed interface SeriesPageGridUiState {
    data object Loading : SeriesPageGridUiState

    data object Error : SeriesPageGridUiState

    data class Loaded(
        val comic: Comic,
        val currentPage: Int,
    ) : SeriesPageGridUiState
}

@HiltViewModel
class SeriesPageGridViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val libraryRepository: LibraryRepository,
        private val sourceFactory: ComicSourceFactory,
        private val thumbnailStore: PageThumbnailStore,
        val paletteCache: CoverPaletteCache,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val comicId: Long = checkNotNull(savedStateHandle["comicId"])

        private val _uiState =
            MutableStateFlow<SeriesPageGridUiState>(SeriesPageGridUiState.Loading)
        val uiState: StateFlow<SeriesPageGridUiState> = _uiState.asStateFlow()

        private var source: ComicSource? = null
        private var comicInput: ComicInput? = null
        private var comicKey: String? = null

        init {
            viewModelScope.launch {
                libraryRepository.getComicWithProgressById(comicId).collect { cwp ->
                    if (cwp == null) {
                        _uiState.value = SeriesPageGridUiState.Error
                        return@collect
                    }

                    val input = cwp.toComicInput()
                    if (source == null || comicInput != input) {
                        try {
                            val prevSource = source
                            source = null
                            if (prevSource != null) {
                                withContext(ioDispatcher) {
                                    prevSource.close()
                                }
                            }
                            val opened =
                                withContext(ioDispatcher) {
                                    sourceFactory.open(input)
                                }
                            source = opened
                            comicInput = input
                            comicKey = comicIdFor(input.uri)
                        } catch (e: UnsupportedComicFormatException) {
                            handleOpenFailure(e)
                            return@collect
                        } catch (e: IOException) {
                            handleOpenFailure(e)
                            return@collect
                        } catch (e: SecurityException) {
                            handleOpenFailure(e)
                            return@collect
                        } catch (e: IllegalStateException) {
                            handleOpenFailure(e)
                            return@collect
                        } catch (e: IllegalArgumentException) {
                            handleOpenFailure(e)
                            return@collect
                        }
                    }

                    _uiState.value =
                        SeriesPageGridUiState.Loaded(
                            comic = cwp.comic,
                            currentPage = cwp.progress?.page ?: 0,
                        )
                }
            }
        }

        private fun handleOpenFailure(e: Exception) {
            Log.e("SeriesPageGridViewModel", "Failed to open comic", e)
            _uiState.value = SeriesPageGridUiState.Error
        }

        suspend fun thumbnailFile(index: Int): File? {
            val src = source ?: return null
            val key = comicKey ?: return null
            return thumbnailStore.getOrCreate(key, index) { dest ->
                src.pageThumbnail(index, dest)
            }
        }

        override fun onCleared() {
            val finalSource = source
            source = null
            if (finalSource != null) {
                CoroutineScope(ioDispatcher).launch(NonCancellable) {
                    finalSource.close()
                }
            }
        }
    }
