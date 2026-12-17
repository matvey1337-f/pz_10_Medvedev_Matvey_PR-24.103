package com.example.pz_10_medvedev_matvey_pr_24103

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MediaEntry(
    val id: Long,
    val uri: Uri,
    val name: String,
    val isVideo: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(
                colorScheme = if (dark) darkColorScheme() else lightColorScheme()
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    GalleryScreen()
                }
            }
        }
    }
}

@Composable
fun GalleryScreen() {
    val context = LocalContext.current
    var mediaList by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }
    var hasPermission by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    fun requiredPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun checkPermission(): Boolean {
        val permissions = requiredPermissions()
        return permissions.any { permission ->
            ContextCompat.checkSelfPermission(context, permission) ==
                    PackageManager.PERMISSION_GRANTED
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = checkPermission()
        refreshTrigger++
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            refreshTrigger++
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) refreshTrigger++
        pendingCameraUri = null
    }

    LaunchedEffect(Unit) {
        hasPermission = checkPermission()
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermissions())
        }
    }

    LaunchedEffect(hasPermission, refreshTrigger) {
        if (hasPermission) {
            mediaList = withContext(Dispatchers.IO) {
                loadMedia(context)
            }
        }
    }

    val filteredMedia = when (selectedTab) {
        1 -> mediaList.filter { !it.isVideo }
        2 -> mediaList.filter { it.isVideo }
        else -> mediaList
    }

    fun deleteMedia(item: MediaEntry) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createDeleteRequest(
                context.contentResolver,
                listOf(item.uri)
            )
            deleteLauncher.launch(
                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            )
        } else {
            context.contentResolver.delete(item.uri, null, null)
            refreshTrigger++
        }
    }

    fun copyMedia(item: MediaEntry) {
        val resolver = context.contentResolver
        val copyName = "copy_${System.currentTimeMillis()}_${item.name}"
        val collection = if (item.isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, copyName)
            put(
                MediaStore.MediaColumns.MIME_TYPE,
                if (item.isVideo) "video/mp4" else "image/jpeg"
            )
        }
        val newUri = resolver.insert(collection, values) ?: return
        resolver.openInputStream(item.uri)?.use { input ->
            resolver.openOutputStream(newUri)?.use { output ->
                input.copyTo(output)
            }
        }
        refreshTrigger++
    }

    fun capturePhoto() {
        val values = ContentValues().apply {
            put(
                MediaStore.Images.Media.DISPLAY_NAME,
                "IMG_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
            )
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        }
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        )
        if (uri != null) {
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Моя галерея",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Button(onClick = { capturePhoto() }) {
                Text("📷 Снять")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        TabRow(selectedTabIndex = selectedTab) {
            listOf("Все", "Фото", "Видео").forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (!hasPermission) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Нет доступа к фотографиям и видео")
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = {
                    permissionLauncher.launch(requiredPermissions())
                }) {
                    Text("Предоставить доступ")
                }
            }
        } else if (filteredMedia.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Медиафайлы не найдены")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filteredMedia, key = { it.id }) { item ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clickable {
                                if (item.isVideo) {
                                    val intent = Intent(Intent.ACTION_VIEW, item.uri).apply {
                                        setDataAndType(item.uri, "video/*")
                                    }
                                    context.startActivity(intent)
                                } else {
                                    selectedImage = item.uri
                                }
                            }
                    ) {
                        AsyncImage(
                            model = item.uri,
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (item.isVideo) {
                            Text(
                                text = "▶",
                                fontSize = 28.sp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { copyMedia(item) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Text("📋", fontSize = 14.sp)
                            }
                            IconButton(
                                onClick = { deleteMedia(item) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Text("🗑", fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    selectedImage?.let { uri ->
        AlertDialog(
            onDismissRequest = { selectedImage = null },
            confirmButton = {
                TextButton(onClick = { selectedImage = null }) {
                    Text("Закрыть")
                }
            },
            text = {
                AsyncImage(
                    model = uri,
                    contentDescription = "Фото",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp)
                )
            }
        )
    }
}

suspend fun loadMedia(context: Context): List<MediaEntry> = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val result = mutableListOf<MediaEntry>()

    val collections = listOf(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false,
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true
    )

    collections.forEach { (collection, isVideo) ->
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME
        )
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        try {
            resolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn) ?: "unknown"
                    val uri = ContentUris.withAppendedId(collection, id)
                    result.add(MediaEntry(id, uri, name, isVideo))
                }
            }
        } catch (e: SecurityException) {
        }
    }
    result.sortedByDescending { it.id }
}