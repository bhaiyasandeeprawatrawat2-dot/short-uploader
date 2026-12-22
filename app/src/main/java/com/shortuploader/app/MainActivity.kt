package com.shortuploader.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import com.shortuploader.app.data.Settings
import com.shortuploader.app.data.UploadStatus
import com.shortuploader.app.data.VideoItem
import com.shortuploader.app.upload.WorkScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: ShortUploaderApp) : ViewModel() {
    private val dao = app.db.videoDao()
    private val store = app.settings
    private val ctx: android.content.Context = app

    val videos = dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = store.flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())

    var pendingUri by mutableStateOf<String?>(null)

    fun add(uri: String, title: String, desc: String) = viewModelScope.launch {
        dao.insert(VideoItem(uri = uri, title = title, description = desc))
    }

    fun delete(v: VideoItem) = viewModelScope.launch { dao.delete(v) }

    fun clearDone() = viewModelScope.launch { dao.clearDone() }

    fun saveSettings(s: Settings) = viewModelScope.launch {
        store.save(s)
        WorkScheduler.scheduleDaily(ctx, s.dailyTime)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: AppViewModel) {
    var tab by remember { mutableStateOf(0) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(listOf("वीडियो कतार", "सेटिंग्स", "गाइड")[tab]) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.List, null) }, label = { Text("कतार") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Settings, null) }, label = { Text("सेटिंग्स") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.Info, null) }, label = { Text("गाइड") })
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> QueueScreen(vm)
                1 -> SettingsScreen(vm)
                else -> GuideScreen()
            }
        }
    }
}

@Composable
fun QueueScreen(vm: AppViewModel) {
    val list by vm.videos.collectAsState()
    val pending = list.count { it.status == UploadStatus.PENDING || it.status == UploadStatus.FAILED }
    val done = list.count { it.status == UploadStatus.DONE }

    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) vm.pendingUri = uri.toString() }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("कुल: ${list.size} | बाकी: $pending | हो गए: $done",
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { picker.launch("video/*") }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("वीडियो जोड़ें")
            }
        }
        if (list.isNotEmpty() && done > 0) {
            TextButton(onClick = { vm.clearDone() }) { Text("पूरे किए हुए हटाएँ") }
        }
        vm.pendingUri?.let { uri ->
            AddDialog(uri, onDismiss = { vm.pendingUri = null },
                onSave = { t, d -> vm.add(uri, t, d); vm.pendingUri = null })
        }
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.id }) { v ->
                VideoRow(v, onDelete = { vm.delete(v) })
            }
        }
    }
}

@Composable
fun VideoRow(v: VideoItem, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when (v.status) {
                    UploadStatus.DONE -> Icons.Default.CheckCircle
                    UploadStatus.FAILED -> Icons.Default.Error
                    UploadStatus.UPLOADING -> Icons.Default.Sync
                    else -> Icons.Default.Schedule
                }, null,
                tint = when (v.status) {
                    UploadStatus.DONE -> MaterialTheme.colorScheme.primary
                    UploadStatus.FAILED -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.outline
                }
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(v.title.ifBlank { "(बिना शीर्षक)" }, style = MaterialTheme.typography.titleSmall)
                Text(v.status.name, style = MaterialTheme.typography.labelSmall)
                if (v.error.isNotBlank()) Text(v.error, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error, maxLines = 2)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, null) }
        }
    }
}

@Composable
fun AddDialog(uri: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("वीडियो विवरण") },
        text = {
            Column {
                OutlinedTextField(title, { title = it }, label = { Text("शीर्षक") },
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(desc, { desc = it }, label = { Text("विवरण") },
                    modifier = Modifier.fillMaxWidth(), maxLines = 4)
            }
        },
        confirmButton = { Button(onClick = { onSave(title, desc) }) { Text("जोड़ें") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("रद्द") } }
    )
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val s by vm.settings.collectAsState()
    var cur by remember(s) { mutableStateOf(s) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("YouTube", style = MaterialTheme.typography.titleMedium)
        Field(cur.ytClientId, { cur = cur.copy(ytClientId = it) }, "Client ID")
        Field(cur.ytClientSecret, { cur = cur.copy(ytClientSecret = it) }, "Client Secret")
        Field(cur.ytRefreshToken, { cur = cur.copy(ytRefreshToken = it) }, "Refresh Token")

        Spacer(Modifier.height(16.dp))
        Text("Facebook / Instagram", style = MaterialTheme.typography.titleMedium)
        Field(cur.fbPageId, { cur = cur.copy(fbPageId = it) }, "Page ID")
        Field(cur.fbPageToken, { cur = cur.copy(fbPageToken = it) }, "Page Access Token")
        Field(cur.igUserId, { cur = cur.copy(igUserId = it) }, "Instagram User ID")
        Field(cur.igAccessToken, { cur = cur.copy(igAccessToken = it) }, "IG Access Token")

        Spacer(Modifier.height(16.dp))
        Field(cur.dailyTime, { cur = cur.copy(dailyTime = it) }, "रोज़ का समय (HH:mm)", KeyboardType.Text)

        Spacer(Modifier.height(16.dp))
        Button(onClick = { vm.saveSettings(cur) }, Modifier.fillMaxWidth()) {
            Text("सेटिंग्स सहेजें + शेड्यूल सेट करें")
        }
        Text("शेड्यूल रोज़ ${cur.dailyTime} पर एक वीडियो अपलोड करेगा।",
            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, kb: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = kb),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
fun GuideScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("YouTube वीडियो अपलोड गाइड", style = MaterialTheme.typography.titleMedium)
        Text(
            "1. console.cloud.google.com → नया प्रोजेक्ट → YouTube Data API v3 चालू करें।\n" +
            "2. OAuth consent screen → External → अपना ईमेल जोड़ें, scope: youtube.upload।\n" +
            "3. OAuth Client ID (Desktop app) बनाएँ → Client ID व Secret कॉपी करें।\n" +
            "4. Google OAuth Playground (developers.google.com/oauthplayground) खोलें → Settings में 'Use your own OAuth credentials' पर Client ID/Secret डालें → scope https://www.googleapis.com/auth/youtube.upload → Authorize → Refresh token कॉपी करें।\n" +
            "5. तीनों मान ऐप की सेटिंग्स में डालें।"
        )
        Spacer(Modifier.height(16.dp))
        Text("Facebook / Instagram गाइड", style = MaterialTheme.typography.titleMedium)
        Text(
            "1. developers.facebook.com → App बनाएँ → Instagram Graph API + Pages API जोड़ें।\n" +
            "2. Graph API Explorer से अपने Page का access_token जेनरेट करें (long-lived); Page ID व Page Token डालें।\n" +
            "3. Instagram Business account को Page से जोड़ें → IG User ID व access token डालें।\n" +
            "4. Reels के लिए Graph API video_url (public URL) माँगता है; फ़ाइल सीधे अपलोड नहीं होती।"
        )
        Spacer(Modifier.height(16.dp))
        Text("नोट: यह ऐप स्थानीय समयानुसार 6:00 AM पर WorkManager से काम करता है। फ़ोन में कम-बैटरी मोड/बैटरी ऑप्टिमाइज़ेशन बंद रखें ताकि शेड्यूल न छूटे।",
            style = MaterialTheme.typography.bodySmall)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vm = AppViewModel(application as ShortUploaderApp)
        setContent {
            MaterialTheme {
                App(vm)
            }
        }
    }
}
