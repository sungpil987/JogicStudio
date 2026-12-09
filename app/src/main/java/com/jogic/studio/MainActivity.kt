package com.jogic.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Ink = Color(0xFF111111)
internal val Panel = Color(0xFF222222)
internal val Muted = Color(0xFFB3B3B3)
internal val Lime = Series.PICKS.accent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = ProjectStore(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Lime, onPrimary = Ink, background = Ink, surface = Ink,
                onSurface = Color(0xFFF7F7F5), surfaceVariant = Panel, onSurfaceVariant = Muted
            )) {
                Studio(store)
            }
        }
    }
}

private enum class Tab { HOME, PROJECTS, IDEAS, ARCHIVE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Studio(store: ProjectStore) {
    var projects by remember { mutableStateOf(store.load()) }
    var ideas by remember { mutableStateOf(store.loadIdeas()) }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var activeId by rememberSaveable { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val active = projects.find { it.id == activeId }

    fun update(project: Project) {
        projects = listOf(project) + projects.filterNot { it.id == project.id }
        store.save(projects)
    }

    fun create(series: Series) {
        val project = Project(series = series)
        update(project)
        activeId = project.id
        choosing = false
    }

    BackHandler(active != null || choosing || tab != Tab.HOME) {
        when {
            choosing -> choosing = false
            active != null -> activeId = null
            else -> tab = Tab.HOME
        }
    }

    Scaffold(
        topBar = {
            if (active != null) {
                TopAppBar(
                    title = { Text("JOGIC ${active.series.name}", color = active.series.accent) },
                    navigationIcon = {
                        IconButton(onClick = { activeId = null }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "뒤로")
                        }
                    },
                    actions = {
                        TextButton(onClick = {
                            update(active.copy(archived = !active.archived))
                            tab = if (active.archived) Tab.PROJECTS else Tab.ARCHIVE
                            activeId = null
                        }) { Text(if (active.archived) "복원" else "보관") }
                    }
                )
            }
        },
        bottomBar = {
            if (active == null) {
                NavigationBar(containerColor = Panel) {
                    val labels = listOf("홈", "프로젝트", "아이디어", "보관함")
                    val icons = listOf(Icons.Default.Home, Icons.Default.List, Icons.Default.Edit, Icons.Default.FavoriteBorder)
                    Tab.entries.forEachIndexed { index, destination ->
                        NavigationBarItem(
                            selected = tab == destination, onClick = { tab = destination },
                            icon = { Icon(icons[index], contentDescription = null) },
                            label = { Text(labels[index]) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Ink, selectedTextColor = Lime,
                                indicatorColor = Lime
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        if (active != null) {
            key(active.id) {
                Editor(active, ::update, Modifier.padding(padding))
            }
        } else {
            key(tab) {
                Column(
                    Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(15.dp)
                ) {
                    when (tab) {
                        Tab.HOME -> {
                            Heading("JOGIC STUDIO")
                            Card(onClick = { choosing = true }, colors = CardDefaults.cardColors(containerColor = Panel)) {
                                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Lime)
                                    Spacer(Modifier.width(12.dp))
                                    Text("새로운 쇼츠 만들기", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                                }
                            }
                            SeriesGrid(::create)
                            Text("작업 중인 프로젝트", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            ProjectList(projects.filterNot { it.archived }.take(3), "새 쇼츠를 만들면 여기에 표시돼.") { activeId = it }
                        }
                        Tab.PROJECTS -> {
                            Heading("프로젝트")
                            ProjectList(projects.filterNot { it.archived }, "작업 중인 프로젝트가 없어.") { activeId = it }
                        }
                        Tab.IDEAS -> {
                            Heading("아이디어")
                            StudioField("쇼츠 소재와 메모", ideas, {
                                ideas = it
                                store.saveIdeas(it)
                            }, singleLine = false, minLines = 8)
                        }
                        Tab.ARCHIVE -> {
                            Heading("보관함")
                            ProjectList(projects.filter { it.archived }, "보관한 프로젝트가 없어.") { activeId = it }
                        }
                    }
                }
            }
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("시리즈 선택") },
            text = { SeriesGrid(::create) },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text("닫기") } }
        )
    }
}

@Composable
private fun Heading(title: String) {
    Text(title, fontSize = 32.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
}

@Composable
private fun SeriesGrid(onSelect: (Series) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Series.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { series ->
                    Card(
                        onClick = { onSelect(series) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Panel)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(series.name, color = series.accent, fontWeight = FontWeight.Black, fontSize = 16.sp)
                            Text(series.category, color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectList(projects: List<Project>, empty: String, onOpen: (String) -> Unit) {
    if (projects.isEmpty()) Text(empty, color = Muted)
    projects.forEach { project ->
        Row(
            Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp))
                .clickable { onOpen(project.id) }.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Cover(project.tracks.first().cover, project.series.accent, Modifier.size(52.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(project.title.ifBlank { "제목 없는 쇼츠" }, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(project.series.name, project.episode.takeIf { it.isNotBlank() }?.let { "EP.$it" })
                    .filterNotNull().joinToString(" · "), color = project.series.accent, fontSize = 12.sp)
            }
        }
    }
}
