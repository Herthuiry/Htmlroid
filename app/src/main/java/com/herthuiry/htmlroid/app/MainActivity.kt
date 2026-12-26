package com.herthuiry.htmlroid.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.app.Application
import android.util.Log
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.JsPromptResult
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.herthuiry.htmlroid.app.ui.theme.HtmlroidTheme
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.withContext
import org.eclipse.tm4e.core.registry.IThemeSource
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        initEditor(applicationContext)

        setContent {
            HtmlroidTheme {
                AppNavHost()
            }
        }
    }

    private fun initEditor(context: Context) {
        FileProviderRegistry.getInstance().addFileProvider(
            AssetsFileResolver(context.assets)
        )
        GrammarRegistry.getInstance().loadGrammars("textmate/languages.json")

        val themeRegistry = ThemeRegistry.getInstance()

        try {
            val darkThemeModel = ThemeModel(
                IThemeSource.fromInputStream(
                    context.assets.open("textmate/themes/dark.json"),
                    "dark.json",
                    null
                ),
                "dark"
            ).apply { isDark = true }
            themeRegistry.loadTheme(darkThemeModel)

            val lightThemeModel = ThemeModel(
                IThemeSource.fromInputStream(
                    context.assets.open("textmate/themes/light.json"),
                    "light.json",
                    null
                ),
                "light"
            ).apply { isDark = false }
            themeRegistry.loadTheme(lightThemeModel)

            themeRegistry.setTheme("dark")

        } catch (e: Exception) {
            e.printStackTrace()
            Log.e("Htmlroid", "主题加载失败: ${e.message}")
        }
    }
}

private fun getEditorTypeface(context: Context): Typeface? {
    return ResourcesCompat.getFont(context, R.font.jetbrainsmono)
}

@OptIn(FlowPreview::class)
class EditorViewModel(application: Application) : AndroidViewModel(application) {

    var codeText by mutableStateOf("")
        private set

    private val _codeTextFlow = MutableStateFlow(codeText)
    init {
        loadDefaultHtml()
        viewModelScope.launch {
            _codeTextFlow
                .debounce(500L.milliseconds)
                .collect { latestText ->
                    Log.d("Htmlroid","Autosave debounce:length${latestText.length}")
                }
        }
    }
    private fun loadDefaultHtml() {
        viewModelScope.launch {
            val text = getDefaultHtmlFromAssets()
            withContext(Dispatchers.Main) {
                codeText = text
                _codeTextFlow.value = text
            }
        }
    }

    private suspend fun getDefaultHtmlFromAssets(): String {
        val fileName = "files/example.html"
        return withContext(Dispatchers.IO) {
            try {
                val inputStream = getApplication<Application>().assets.open(fileName)
                inputStream.bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                e.printStackTrace()
                "<h1>Error: Template not found in assets!</h1>"
            }
        }
    }
    fun updateCode(newText: String) {
        if (codeText != newText) {
            codeText = newText
            _codeTextFlow.value = newText
        }
    }

    fun loadFromUri(uri: Uri, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val text = withContext(Dispatchers.IO) {
                try {
                    app.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: error("无法打开输入流")
                } catch (e: Exception) {
                    e.printStackTrace()
                    Log.e("Htmlroid", "打开文件失败: ${e.message}")
                    null
                }
            }
            withContext(Dispatchers.Main) {
                if (text != null) {
                    codeText = text
                    _codeTextFlow.value = text
                    onResult(true)
                } else {
                    onResult(false)
                }
            }
        }
    }
    fun saveToUri(uri: Uri, onResult: (Boolean) -> Unit = {}) {
        val snapshot = codeText
        viewModelScope.launch {
            val app = getApplication<Application>()
            val ok = withContext(Dispatchers.IO) {
                try {
                    app.contentResolver.openOutputStream(uri, "wt")
                        ?.bufferedWriter()
                        ?.use { it.write(snapshot) }
                        ?: error("无法打开输出流")
                    true
                } catch (e: Exception) {
                    e.printStackTrace()
                    Log.e("Htmlroid", "保存文件失败: ${e.message}")
                    false
                }
            }
            withContext(Dispatchers.Main) { onResult(ok) }
        }
    }
}

object Route {
    const val EDITOR = "editor"
    const val PREVIEW = "preview"
}

@Composable
fun AppNavHost(viewModel: EditorViewModel = viewModel()) {
    val navController = rememberNavController()
    var isDarkTheme by rememberSaveable { mutableStateOf(true) }

    NavHost(
        navController = navController,
        startDestination = Route.EDITOR,
        enterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(300)
            )
        },
        exitTransition = {
            ExitTransition.None
        },
        popEnterTransition = {
            EnterTransition.None
        },
        popExitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(300)
            )
        }
    ) {
        composable(Route.EDITOR) {
            EditorScreen(
                viewModel = viewModel,
                navController = navController,
                isDarkTheme = isDarkTheme,
                onToggleTheme = { dark ->
                    ThemeRegistry.getInstance().setTheme(if (dark) "dark" else "light")
                    isDarkTheme = dark
                }
            )
        }
        composable(Route.PREVIEW) {
            HtmlPreview(
                htmlContext = viewModel.codeText,
                onClose = { navController.popBackStack() }
            )
        }
    }
}


@Composable
fun EditorScreen(
    viewModel: EditorViewModel = viewModel(),
    navController: NavHostController,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit
) {
    var showWelcomeDialog by remember { mutableStateOf(false) }

    var message by remember { mutableStateOf<String?>(null) }

    var isMenuExpanded by remember { mutableStateOf(false) }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.loadFromUri(uri) { success ->
                message = if (success) "已打开文件" else "打开失败"
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.saveToUri(uri) { success ->
                message = if (success) "已保存文件" else "保存失败"
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Htmlroid") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                actions = {
                    IconButton(onClick = { navController.navigate(Route.PREVIEW) }) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "运行",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Box {
                        IconButton(onClick = { isMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        DropdownMenu(
                            expanded = isMenuExpanded,
                            onDismissRequest = { isMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("打开") },
                                onClick = {
                                    openLauncher.launch(arrayOf("text/html", "text/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("保存") },
                                onClick = {
                                    saveLauncher.launch("example.html")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("关于") },
                                onClick = {
                                    showWelcomeDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { if (isDarkTheme) Text("切换亮色主题") else Text("切换暗色主题") },
                                onClick = {
                                    onToggleTheme(!isDarkTheme)
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Editor(
            modifier = Modifier.padding(innerPadding),
            viewModel = viewModel,
            isDarkTheme = isDarkTheme
        )
        if (showWelcomeDialog) {
            AlertDialog(
                onDismissRequest = { showWelcomeDialog = false },
                title = { Text("关于 Htmlroid") },
                icon = {
                    Image(
                        painter = painterResource(id = R.drawable.app_icon),
                        contentDescription = "App 图标",
                        modifier = Modifier.size(48.dp),
                    )
                },
                text = { Text("Htmlroid 1.0 preview-2.1"+
                        "\n更新日志"+
                        "\n1.0 preview-2.1 我大体是又病了，把保存和打开写反了😵"+
                        "\n别想了只是改了保存和打开😂") },
                confirmButton = {
                    TextButton(onClick = { showWelcomeDialog = false }) {
                        Text("知道了")
                    }
                }
            )
        }
        message?.let { msg ->
            AlertDialog(
                onDismissRequest = { message = null },
                title = { Text("提示") },
                text = { Text(msg) },
                confirmButton = {
                    TextButton(onClick = { message = null }) {
                        Text("知道了")
                    }
                }
            )
        }
    }
}

@Composable
fun Editor(
    modifier: Modifier = Modifier,
    viewModel: EditorViewModel = viewModel(),
    isDarkTheme: Boolean
) {
    val context = LocalContext.current

    val codeEditor = remember {
        CodeEditor(context).apply {
            setEditorLanguage(TextMateLanguage.create("text.html.basic", true))
            colorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
            val monoTypeface = getEditorTypeface(context)
            typefaceText = monoTypeface
            typefaceLineNumber = monoTypeface
            setTextSize(16f)
        }
    }

    // 👇 放在 remember 外面，和 codeEditor 同级
    LaunchedEffect(isDarkTheme) {
        codeEditor.colorScheme =
            TextMateColorScheme.create(ThemeRegistry.getInstance())
        codeEditor.invalidate()
    }

    DisposableEffect(codeEditor) {
        val subscriber = codeEditor.subscribeEvent(
            io.github.rosemoe.sora.event.ContentChangeEvent::class.java
        ) { _, _ ->
            val currentText = codeEditor.text.toString()
            viewModel.updateCode(currentText)
        }
        onDispose {
            subscriber.unsubscribe()
            codeEditor.release()
        }
    }

    AndroidView(
        factory = { codeEditor },
        modifier = modifier.fillMaxSize(),
        update = { editor ->
            if (editor.text.toString() != viewModel.codeText) {
                editor.setText(viewModel.codeText)
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun EditorPreview() {
    HtmlroidTheme {
        AppNavHost()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreview(htmlContext: String, onClose: () -> Unit){
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("预览") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { innerPadding ->
        AndroidView(
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.useWideViewPort = true
                    settings.allowContentAccess = true
                    settings.loadsImagesAutomatically = true
                    settings.loadWithOverviewMode = true
                    setBackgroundColor(android.graphics.Color.WHITE)

                    webChromeClient = object : WebChromeClient() {

                        override fun onJsAlert(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            result: JsResult?
                        ): Boolean {
                            val dialog = android.app.AlertDialog.Builder(context)
                                .setTitle("提示")
                                .setMessage(message)
                                .setPositiveButton("确定") { _, _ -> result?.confirm() }
                                .setCancelable(false)
                                .create()

                            dialog.window?.setLayout(
                                (context.resources.displayMetrics.widthPixels * 0.85).toInt(),
                                android.view.WindowManager.LayoutParams.WRAP_CONTENT
                            )
                            dialog.window?.setGravity(android.view.Gravity.CENTER)
                            dialog.show()
                            return true
                        }

                        override fun onJsConfirm(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            result: JsResult?
                        ): Boolean {
                            val dialog = android.app.AlertDialog.Builder(context)
                                .setTitle("确认")
                                .setMessage(message)
                                .setPositiveButton("确定") { _, _ -> result?.confirm() }
                                .setNegativeButton("取消") { _, _ -> result?.cancel() }
                                .setCancelable(false)
                                .create()

                            dialog.window?.setLayout(
                                (context.resources.displayMetrics.widthPixels * 0.85).toInt(),
                                android.view.WindowManager.LayoutParams.WRAP_CONTENT
                            )
                            dialog.window?.setGravity(android.view.Gravity.CENTER)
                            dialog.show()
                            return true
                        }

                        override fun onJsPrompt(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            defaultValue: String?,
                            result: JsPromptResult?
                        ): Boolean {
                            val input = android.widget.EditText(context).apply {
                                setText(defaultValue)
                                setSingleLine()
                            }

                            val dialog = android.app.AlertDialog.Builder(context)
                                .setTitle("请输入")
                                .setMessage(message)
                                .setView(input)
                                .setPositiveButton("确定", null)
                                .setNegativeButton("取消") { _, _ -> result?.cancel() }
                                .setCancelable(false)
                                .create()

                            dialog.window?.setLayout(
                                (context.resources.displayMetrics.widthPixels * 0.85).toInt(),
                                android.view.WindowManager.LayoutParams.WRAP_CONTENT
                            )
                            dialog.window?.setGravity(android.view.Gravity.CENTER)

                            dialog.show()
                            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                                val text = input.text.toString()
                                if (text.isBlank()) {
                                    android.widget.Toast.makeText(context, "请输入内容", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    result?.confirm(text)
                                    dialog.dismiss()
                                }
                            }
                            return true
                        }
                    }
                }
            },
            update = { webView: WebView ->
                if (webView.tag != htmlContext) {
                    webView.tag = htmlContext
                    webView.loadDataWithBaseURL(
                        null,
                        htmlContext,
                        "text/html",
                        "UTF-8",
                        null
                    )
                }
            }
        )
    }
}