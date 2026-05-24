package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.PowerPointPresentationState
import com.example.data.model.PresentationSlide
import com.example.data.model.WordDocumentState
import com.example.data.model.WorkspaceFile
import com.example.data.repository.FileRepository
import com.example.util.PdfDocumentExporter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class EditorViewModel(private val repository: FileRepository) : ViewModel() {

    // Active Screen Tab Selection
    val activeTab = MutableStateFlow("MY_FILES") // "WORD_EDITOR", "PPT_EDITOR", "PDF_UTILITIES", "MY_FILES"

    // Raw reactive workspace list from database
    val files: StateFlow<List<WorkspaceFile>> = repository.allFiles
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Active Word Document State
    val activeDocState = MutableStateFlow(WordDocumentState())
    val editingDocFile = MutableStateFlow<WorkspaceFile?>(null)

    // Active PowerPoint Slides State
    val activePptState = MutableStateFlow(PowerPointPresentationState())
    val editingPptFile = MutableStateFlow<WorkspaceFile?>(null)

    // Helper accessor for resolved paths on disk
    fun getPhysicalFile(fileName: String): File = repository.getPhysicalFile(fileName)

    // PDF Tool State
    val selectedFilesForMerge = MutableStateFlow<List<WorkspaceFile>>(emptyList())
    val selectedFileForSplit = MutableStateFlow<WorkspaceFile?>(null)
    val splitPageRangeInput = MutableStateFlow("")
    val selectedPagesForSplit = MutableStateFlow<Set<Int>>(emptySet())

    // Global UI Alerts & Feedbacks
    val previewFile = MutableStateFlow<WorkspaceFile?>(null)
    val messageText = MutableStateFlow<String?>(null)
    val isSuccessAlert = MutableStateFlow(true)
    val isLoading = MutableStateFlow(false)

    // JSON adapters
    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
    private val docAdapter = moshi.adapter(WordDocumentState::class.java)
    private val pptAdapter = moshi.adapter(PowerPointPresentationState::class.java)

    fun setActiveTab(tab: String) {
        activeTab.value = tab
    }

    fun selectDocForEditing(file: WorkspaceFile) {
        viewModelScope.launch {
            try {
                val state = docAdapter.fromJson(file.contentJson)
                if (state != null) {
                    activeDocState.value = state
                    editingDocFile.value = file
                    activeTab.value = "WORD_EDITOR"
                } else {
                    postMessage("Fehler beim Öffnen des Dokuments", false)
                }
            } catch (e: Exception) {
                postMessage("Fehler beim Parsen der Datei", false)
            }
        }
    }

    fun selectPptForEditing(file: WorkspaceFile) {
        viewModelScope.launch {
            try {
                val state = pptAdapter.fromJson(file.contentJson)
                if (state != null) {
                    activePptState.value = state
                    editingPptFile.value = file
                    activeTab.value = "PPT_EDITOR"
                } else {
                    postMessage("Fehler beim Öffnen der Präsentation", false)
                }
            } catch (e: Exception) {
                postMessage("Fehler beim Parsen der Folien", false)
            }
        }
    }

    fun prepareNewWordDoc() {
        activeDocState.value = WordDocumentState()
        editingDocFile.value = null
        activeTab.value = "WORD_EDITOR"
    }

    fun prepareNewPptDoc() {
        activePptState.value = PowerPointPresentationState()
        editingPptFile.value = null
        activeTab.value = "PPT_EDITOR"
    }

    // --- WORD DOCUMENT SAVE & EXPORT ---
    fun saveActiveDoc(context: Context) {
        viewModelScope.launch {
            isLoading.value = true
            val state = activeDocState.value
            val json = docAdapter.toJson(state)

            val curFile = editingDocFile.value
            val timestamp = System.currentTimeMillis()
            
            // Clean filename
            val rawName = if (state.title.isBlank()) "Unbenannt" else state.title
            val wordName = if (rawName.endsWith(".txt")) rawName else "$rawName.txt"

            if (curFile == null) {
                // New word file
                val fileRecord = WorkspaceFile(
                    fileName = wordName,
                    fileType = "DOCUMENT",
                    contentJson = json,
                    sizeBytes = 0L,
                    lastModified = timestamp
                )
                try {
                    // Update content representation on disk
                    val diskFile = repository.writeBytesToDisk(wordName, state.text.toByteArray())
                    val finalRecord = fileRecord.copy(sizeBytes = diskFile.length())
                    val id = repository.insertFile(finalRecord)
                    editingDocFile.value = finalRecord.copy(id = id.toInt())
                    postMessage("Dokument '$wordName' erfolgreich gespeichert!", true)
                } catch (e: Exception) {
                    postMessage("Speichern fehlgeschlagen: ${e.localizedMessage}", false)
                }
            } else {
                // Update existing file
                val updatedRecord = curFile.copy(
                    fileName = wordName,
                    contentJson = json,
                    lastModified = timestamp
                )
                try {
                    // Overwrite filesDir txt target
                    val diskFile = repository.writeBytesToDisk(wordName, state.text.toByteArray())
                    val finalRecord = updatedRecord.copy(sizeBytes = diskFile.length())
                    repository.updateFile(finalRecord)
                    editingDocFile.value = finalRecord
                    postMessage("Dokument aktualisiert!", true)
                } catch (e: Exception) {
                    postMessage("Update fehlgeschlagen: ${e.localizedMessage}", false)
                }
            }
            isLoading.value = false
        }
    }

    fun exportActiveDocToPdf(context: Context) {
        viewModelScope.launch {
            isLoading.value = true
            val state = activeDocState.value
            val label = if (state.title.isBlank()) "Unbenannt" else state.title
            val pdfName = "${label.replace(".txt", "")}_export_${System.currentTimeMillis() / 1000}.pdf"
            
            try {
                val tempFile = repository.getPhysicalFile(pdfName)
                PdfDocumentExporter.generatePdfFromWord(context, state, tempFile)
                
                val outputRecord = WorkspaceFile(
                    fileName = pdfName,
                    fileType = "PDF",
                    contentJson = "",
                    sizeBytes = tempFile.length(),
                    lastModified = System.currentTimeMillis()
                )
                repository.insertFile(outputRecord)
                postMessage("Erfolgreich als PDF in deine Workspace-Dateien exportiert!", true)
            } catch (e: Exception) {
                postMessage("PDF-Export fehlgeschlagen: ${e.localizedMessage}", false)
            }
            isLoading.value = false
        }
    }

    // --- POWERPOINT SLIDE SAVE & EXPORT ---
    fun saveActivePpt() {
        viewModelScope.launch {
            isLoading.value = true
            val state = activePptState.value
            val json = pptAdapter.toJson(state)
            val curFile = editingPptFile.value
            val timestamp = System.currentTimeMillis()

            val rawName = if (state.title.isBlank()) "Praesentation" else state.title
            val slideName = if (rawName.endsWith(".slides")) rawName else "$rawName.slides"

            if (curFile == null) {
                // Save New
                val fileRecord = WorkspaceFile(
                    fileName = slideName,
                    fileType = "PRESENTATION",
                    contentJson = json,
                    sizeBytes = 0L,
                    lastModified = timestamp
                )
                try {
                    // Write readable plain index summary text for disk
                    val textSummary = buildString {
                        appendLine("PRÄSENTATION: ${state.title}")
                        state.slides.forEachIndexed { i, s ->
                            appendLine("[Folie ${i+1}] ${s.title}: ${s.body}")
                        }
                    }
                    val diskFile = repository.writeBytesToDisk(slideName, textSummary.toByteArray())
                    val finalRecord = fileRecord.copy(sizeBytes = diskFile.length())
                    val id = repository.insertFile(finalRecord)
                    editingPptFile.value = finalRecord.copy(id = id.toInt())
                    postMessage("Präsentation '$slideName' erfolgreich gespeichert!", true)
                } catch (e: Exception) {
                    postMessage("Fehler beim Speichern der Präsentation: ${e.localizedMessage}", false)
                }
            } else {
                // Update
                val updatedRecord = curFile.copy(
                    fileName = slideName,
                    contentJson = json,
                    lastModified = timestamp
                )
                try {
                    val textSummary = buildString {
                        appendLine("PRÄSENTATION: ${state.title}")
                        state.slides.forEach { s ->
                            appendLine("[Folie] ${s.title}: ${s.body}")
                        }
                    }
                    val diskFile = repository.writeBytesToDisk(slideName, textSummary.toByteArray())
                    val finalRecord = updatedRecord.copy(sizeBytes = diskFile.length())
                    repository.updateFile(finalRecord)
                    editingPptFile.value = finalRecord
                    postMessage("Präsentation aktualisiert!", true)
                } catch (e: Exception) {
                    postMessage("Speichern fehlgeschlagen: ${e.localizedMessage}", false)
                }
            }
            isLoading.value = false
        }
    }

    fun exportActivePptToPdf(context: Context) {
        viewModelScope.launch {
            isLoading.value = true
            val state = activePptState.value
            val label = if (state.title.isBlank()) "Praesentation" else state.title
            val pdfName = "${label.replace(".slides", "")}_Presentation_${System.currentTimeMillis() / 1000}.pdf"

            try {
                val destFile = repository.getPhysicalFile(pdfName)
                PdfDocumentExporter.generatePdfFromSlides(context, state, destFile)

                val outputRecord = WorkspaceFile(
                    fileName = pdfName,
                    fileType = "PDF",
                    contentJson = "",
                    sizeBytes = destFile.length(),
                    lastModified = System.currentTimeMillis()
                )
                repository.insertFile(outputRecord)
                postMessage("Präsentation erfolgreich als Landscape-PDF exportiert!", true)
            } catch (e: Exception) {
                postMessage("Slides-PDF-Export fehlgeschlagen: ${e.localizedMessage}", false)
            }
            isLoading.value = false
        }
    }

    // --- GENERAL MANAGEMENT ---
    fun deleteFile(file: WorkspaceFile) {
        viewModelScope.launch {
            try {
                repository.deleteFile(file)
                postMessage("Datei '${file.fileName}' gelöscht.", true)
                clearActiveStatesIfMatching(file)
            } catch (e: Exception) {
                postMessage("Löschen fehlgeschlagen", false)
            }
        }
    }

    private fun clearActiveStatesIfMatching(file: WorkspaceFile) {
        if (editingDocFile.value?.id == file.id) {
            editingDocFile.value = null
            activeDocState.value = WordDocumentState()
        }
        if (editingPptFile.value?.id == file.id) {
            editingPptFile.value = null
            activePptState.value = PowerPointPresentationState()
        }
        if (selectedFileForSplit.value?.id == file.id) {
            selectedFileForSplit.value = null
        }
        if (selectedFilesForMerge.value.any { it.id == file.id }) {
            selectedFilesForMerge.value = selectedFilesForMerge.value.filter { it.id != file.id }
        }
    }

    fun importUri(context: Context, uri: Uri, displayName: String) {
        viewModelScope.launch {
            isLoading.value = true
            try {
                val extension = displayName.substringAfterLast('.', "").lowercase()
                val detectedType = when (extension) {
                    "pdf" -> "PDF"
                    else -> "DOCUMENT"
                }
                val record = repository.importFileFromUri(uri, displayName, detectedType)
                postMessage("Datei '${record.fileName}' erfolgreich importiert!", true)
            } catch (e: Exception) {
                postMessage("Import fehlgeschlagen: ${e.localizedMessage}", false)
            }
            isLoading.value = false
        }
    }

    // --- PDF UTILITIES: MERGING ---
    fun toggleMergeFileSelection(file: WorkspaceFile) {
        val current = selectedFilesForMerge.value.toMutableList()
        if (current.any { it.id == file.id }) {
            current.removeAll { it.id == file.id }
        } else {
            current.add(file)
        }
        selectedFilesForMerge.value = current
    }

    fun moveMergeFileUp(index: Int) {
        if (index <= 0) return
        val current = selectedFilesForMerge.value.toMutableList()
        if (index < current.size) {
            val item = current.removeAt(index)
            current.add(index - 1, item)
            selectedFilesForMerge.value = current
        }
    }

    fun moveMergeFileDown(index: Int) {
        val current = selectedFilesForMerge.value.toMutableList()
        if (index >= current.size - 1) return
        val item = current.removeAt(index)
        current.add(index + 1, item)
        selectedFilesForMerge.value = current
    }

    fun mergeSelectedPdfs(context: Context, outputTitle: String) {
        viewModelScope.launch {
            if (selectedFilesForMerge.value.size < 2) {
                postMessage("Bitte wähle mindestens 2 PDF-Dateien zum Zusammenfügen", false)
                return@launch
            }
            isLoading.value = true
            val nameClean = if (outputTitle.isBlank()) "Zusammengefuegt" else outputTitle
            val targetName = if (nameClean.endsWith(".pdf")) nameClean else "$nameClean.pdf"
            val srcFiles = selectedFilesForMerge.value
                .map { repository.getPhysicalFile(it.fileName) }

            try {
                val targetFile = repository.getPhysicalFile(targetName)
                val success = PdfDocumentExporter.mergePdfs(context, srcFiles, targetFile)

                if (success) {
                    val record = WorkspaceFile(
                        fileName = targetName,
                        fileType = "PDF",
                        contentJson = "",
                        sizeBytes = targetFile.length(),
                        lastModified = System.currentTimeMillis()
                    )
                    repository.insertFile(record)
                    selectedFilesForMerge.value = emptyList()
                    
                    // Directly download the merged file to the public Downloads folder
                    val dlPath = PdfDocumentExporter.saveFileToDownloads(context, targetFile, targetName)
                    if (dlPath != null) {
                        postMessage("PDFs zusammengefügt! Direkt heruntergeladen in Downloads: $targetName", true)
                    } else {
                        postMessage("PDFs erfolgreich zusammengefügt in '$targetName'!", true)
                    }
                } else {
                    postMessage("Zusammenfügen fehlgeschlagen. Überprüfe die PDF-Kompatibilität", false)
                }
            } catch (e: Exception) {
                postMessage("Fehler: ${e.localizedMessage}", false)
            }
            isLoading.value = false
        }
    }

    // --- PDF UTILITIES: SPLITTING ---
    fun selectFileForSplit(file: WorkspaceFile) {
        selectedFileForSplit.value = file
        splitPageRangeInput.value = ""
        selectedPagesForSplit.value = emptySet()
    }

    fun togglePageSelectionForSplit(idx: Int) {
        val current = selectedPagesForSplit.value.toMutableSet()
        if (current.contains(idx)) {
            current.remove(idx)
        } else {
            current.add(idx)
        }
        selectedPagesForSplit.value = current
        
        if (current.isEmpty()) {
            splitPageRangeInput.value = ""
        } else {
            splitPageRangeInput.value = current.sorted().map { it + 1 }.joinToString(", ")
        }
    }

    fun splitActivePdf(context: Context, outputTitle: String) {
        viewModelScope.launch {
            val fileRecord = selectedFileForSplit.value
            if (fileRecord == null) {
                postMessage("Bitte wähle zuerst eine PDF-Datei aus", false)
                return@launch
            }
            val rangeInput = splitPageRangeInput.value.trim()
            if (rangeInput.isBlank()) {
                postMessage("Bitte gib die Seitenzahlen ein oder klicke auf die Seiten in der Vorschau", false)
                return@launch
            }

            isLoading.value = true
            val srcFile = repository.getPhysicalFile(fileRecord.fileName)
            val maxPages = PdfDocumentExporter.getPdfPageCount(srcFile)
            
            if (maxPages == 0) {
                postMessage("PDF-Datei ist ungültig oder leer", false)
                isLoading.value = false
                return@launch
            }

            val pageIndices = parsePageRanges(rangeInput, maxPages)
            if (pageIndices.isEmpty()) {
                postMessage("Ungültiger Seitenbereich. Maximale Seiten: $maxPages", false)
                isLoading.value = false
                return@launch
            }

            val nameClean = if (outputTitle.isBlank()) "Getrennt" else outputTitle
            val targetName = if (nameClean.endsWith(".pdf")) nameClean else "$nameClean.pdf"
            val targetFile = repository.getPhysicalFile(targetName)

            try {
                val success = PdfDocumentExporter.splitPdf(context, srcFile, pageIndices, targetFile)
                if (success) {
                    val record = WorkspaceFile(
                        fileName = targetName,
                        fileType = "PDF",
                        contentJson = "",
                        sizeBytes = targetFile.length(),
                        lastModified = System.currentTimeMillis()
                    )
                    repository.insertFile(record)
                    selectedFileForSplit.value = null
                    splitPageRangeInput.value = ""
                    selectedPagesForSplit.value = emptySet()

                    // Directly download the split file to the public Downloads folder
                    val dlPath = PdfDocumentExporter.saveFileToDownloads(context, targetFile, targetName)
                    if (dlPath != null) {
                        postMessage("PDF getrennt! Direkt heruntergeladen in Downloads: $targetName", true)
                    } else {
                        postMessage("Seiten $rangeInput erfolgreich in '$targetName' gespeichert!", true)
                    }
                } else {
                    postMessage("Trennen der PDF fehlgeschlagen.", false)
                }
            } catch (e: Exception) {
                postMessage("Fehler beim PDF-Splitting: ${e.localizedMessage}", false)
            }
            isLoading.value = false
        }
    }

    // Safe parsing algorithm described in thought
    fun parsePageRanges(rangeStr: String, maxPageCount: Int): List<Int> {
        val pages = mutableListOf<Int>()
        val tokens = rangeStr.split(",")
        for (token in tokens) {
            val trimmed = token.trim()
            if (trimmed.isEmpty()) continue
            
            if (trimmed.contains("-")) {
                val parts = trimmed.split("-")
                if (parts.size == 2) {
                    val start = parts[0].trim().toIntOrNull()
                    val end = parts[1].trim().toIntOrNull()
                    if (start != null && end != null) {
                        val rangeStart = minOf(start, end)
                        val rangeEnd = maxOf(start, end)
                        for (p in rangeStart..rangeEnd) {
                            val zeroIndex = p - 1
                            if (zeroIndex in 0 until maxPageCount) {
                                pages.add(zeroIndex)
                            }
                        }
                    }
                }
            } else {
                val p = trimmed.toIntOrNull()
                if (p != null) {
                    val zeroIndex = p - 1
                    if (zeroIndex in 0 until maxPageCount) {
                        pages.add(zeroIndex)
                    }
                }
            }
        }
        return pages.distinct().sorted()
    }

    fun getSelectedSplitPageCount(): Int {
        val f = selectedFileForSplit.value ?: return 0
        val physical = repository.getPhysicalFile(f.fileName)
        return PdfDocumentExporter.getPdfPageCount(physical)
    }

    // Clear alert feedback on close trigger
    fun clearMessage() {
        messageText.value = null
    }

    private fun postMessage(text: String, success: Boolean) {
        messageText.value = text
        isSuccessAlert.value = success
    }
}

class EditorViewModelFactory(private val repository: FileRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(EditorViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return EditorViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
