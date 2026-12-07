package com.xveon.rebuild.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation

@Composable
fun XveonApp(
    model: AppModel,
    onToggle: () -> Unit,
    onImportFile: () -> Unit,
    onExport: () -> Unit,
    onBackup: (String) -> Unit,
    onRestore: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(model.message) {
        model.message?.let { snack.showSnackbar(it); model.message = null }
    }
    val items = listOf("Home", "Profil", "Setelan", "Petunjuk")
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                items.forEachIndexed { i, label ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = {}, label = { Text(label) },
                        alwaysShowLabel = true)
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(model, onToggle, onImportFile, onExport)
                1 -> ProfilesScreen(model, onImportFile, onExport)
                2 -> SettingsScreen(model, onBackup, onRestore)
                else -> GuideScreen()
            }
        }
    }

    val pending = model.pendingRestore
    if (pending != null) {
        var pw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { model.pendingRestore = null },
            title = { Text("Cadangan terenkripsi") },
            text = {
                OutlinedTextField(pw, { pw = it }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation())
            },
            confirmButton = { TextButton(onClick = { model.finishRestore(pending, pw) }) { Text("Pulihkan") } },
            dismissButton = { TextButton(onClick = { model.pendingRestore = null }) { Text("Batal") } }
        )
    }
}
