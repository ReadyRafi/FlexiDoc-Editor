package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.database.AppDatabase
import com.example.data.repository.FileRepository
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.EditorViewModelFactory

class MainActivity : ComponentActivity() {
  private val appDatabase by lazy { AppDatabase.getDatabase(applicationContext) }
  private val fileRepository by lazy { FileRepository(applicationContext, appDatabase.workspaceFileDao()) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        val editorViewModel: EditorViewModel = viewModel(
          factory = EditorViewModelFactory(fileRepository)
        )

        WorkspaceScreen(
          viewModel = editorViewModel,
          modifier = Modifier.fillMaxSize()
        )
      }
    }
  }
}

