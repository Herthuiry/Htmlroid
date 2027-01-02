package com.herthuiry.htmlroid.app

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.widget.CodeEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.eclipse.tm4e.core.registry.IThemeSource
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "htmlroid_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LANGUAGE = stringPreferencesKey("app_language")
    }

    suspend fun getDarkTheme(): Boolean {
        val prefs = context.dataStore.data.first()
        return prefs[Keys.DARK_THEME] ?: true
    }
    suspend fun getOrInitLanguage(): String {
        val prefs = context.dataStore.data.first()
        val saved = prefs[Keys.LANGUAGE]
        if (!saved.isNullOrEmpty()) {
            return saved
        }

        val deviceLocale = context.resources.configuration.locales[0]

        val initialLanguage =
            if (deviceLocale.language.equals("zh", ignoreCase = true)) "zh" else "en"

        context.dataStore.edit { preferences ->
            preferences[Keys.LANGUAGE] = initialLanguage
        }
        return initialLanguage
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = isDark }
    }

    suspend fun setLanguage(language: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language }
    }
}

private fun createLocalizedContext(base: Context, languageTag: String): Context {
    val locale = Locale.forLanguageTag(languageTag)
    Locale.setDefault(locale)

    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    val localizedResources = base.createConfigurationContext(config).resources

    return object : ContextWrapper(base) {
        override fun getResources() = localizedResources
    }
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        initEditor(applicationContext)

        val settingsRepository = SettingsRepository(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            var isDarkTheme by remember { mutableStateOf<Boolean?>(null) }
            var appLanguage by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                isDarkTheme = settingsRepository.getDarkTheme()
                appLanguage = settingsRepository.getOrInitLanguage()
            }

            val currentDark = isDarkTheme
            val currentLanguage = appLanguage

            if (currentDark != null && currentLanguage != null) {
                val localizedContext = remember(currentLanguage) {
                    createLocalizedContext(this@MainActivity, currentLanguage)
                }
                val localizedConfiguration = remember(currentLanguage) {
                    localizedContext.resources.configuration
                }

                CompositionLocalProvider(
                    LocalContext provides localizedContext,
                    LocalConfiguration provides localizedConfiguration
                ) {
                    HtmlroidTheme(isDarkTheme = currentDark) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            AppNavHost(
                                isDarkTheme = currentDark,
                                appLanguage = currentLanguage,
                                onThemeChange = { newTheme ->
                                    isDarkTheme = newTheme
                                    scope.launch {
                                        settingsRepository.setDarkTheme(newTheme)
                                    }
                                },
                                onLanguageChange = { newLanguage ->
                                    appLanguage = newLanguage
                                    scope.launch {
                                        settingsRepository.setLanguage(newLanguage)
                                    }
                                }
                            )
                        }
                    }
                }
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
            Log.e("Htmlroid", "Failed to load theme: ${e.message}")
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
                    Log.d("Htmlroid", "Autosave debounce:length${latestText.length}")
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
                        ?: error("Failed to open input stream.")
                } catch (e: Exception) {
                    e.printStackTrace()
                    Log.e("Htmlroid", "Failed to open file: ${e.message}")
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
                        ?: error("Failed to open output stream.")
                    true
                } catch (e: Exception) {
                    e.printStackTrace()
                    Log.e("Htmlroid", "Failed to save file: ${e.message}")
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
    const val SETTING = "appsetting"
}

@Composable
fun AppNavHost(
    viewModel: EditorViewModel = viewModel(),
    isDarkTheme: Boolean,
    appLanguage: String,
    onThemeChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Route.EDITOR,
        enterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(300)
            )
        },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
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
                    onThemeChange(dark)
                }
            )
        }
        composable(Route.PREVIEW) {
            HtmlPreview(
                htmlContext = viewModel.codeText,
                onClose = { navController.popBackStack() }
            )
        }
        composable(Route.SETTING) {
            AppSetting(
                onClose = { navController.popBackStack() },
                isDarkTheme = isDarkTheme,
                onThemeChange = onThemeChange,
                appLanguage = appLanguage,
                onLanguageChange = onLanguageChange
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
    val localizedResources = LocalResources.current

    val localizedConfiguration = LocalConfiguration.current

    var showWelcomeDialog by remember { mutableStateOf(false) }
    var messageRes by remember { mutableStateOf<Int?>(null) }
    var isMenuExpanded by remember { mutableStateOf(false) }

    val uriHandler = LocalUriHandler.current

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.loadFromUri(uri) { success ->
                messageRes = if (success) R.string.fileOpened else R.string.fileOpenFailed
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.saveToUri(uri) { success ->
                messageRes = if (success) R.string.fileSaved else R.string.fileSaveFailed
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                actions = {
                    IconButton(onClick = { navController.navigate(Route.PREVIEW) }) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Run",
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
                            CompositionLocalProvider(LocalResources provides localizedResources, LocalConfiguration provides localizedConfiguration) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.open)) },
                                    onClick = {
                                        isMenuExpanded = false
                                        openLauncher.launch(arrayOf("text/html", "text/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save)) },
                                    onClick = {
                                        isMenuExpanded = false
                                        saveLauncher.launch("example.html")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.aboutHtmlroid)) },
                                    onClick = {
                                        isMenuExpanded = false
                                        showWelcomeDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings)) },
                                    onClick = {
                                        isMenuExpanded = false
                                        navController.navigate(Route.SETTING)
                                    }
                                )
                            }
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
                title = { Text(localizedResources.getString(R.string.aboutHtmlroid)) },
                icon = {
                    Image(
                        painter = painterResource(id = R.drawable.app_icon),
                        contentDescription = "App Icon",
                        modifier = Modifier.size(48.dp)
                    )
                },
                text = { Text(localizedResources.getString(R.string.changeLog)) },
                confirmButton = {
                    TextButton(onClick = { showWelcomeDialog = false }) {
                        Text(localizedResources.getString(R.string.confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        uriHandler.openUri("https://github.com/herthuiry/Htmlroid")
                    }) {
                        Text(localizedResources.getString(R.string.openGithub))
                    }
                }
            )
        }

        messageRes?.let { resId ->
            AlertDialog(
                onDismissRequest = { messageRes = null },
                title = { Text(localizedResources.getString(R.string.tips)) },
                text = { Text(localizedResources.getString(resId)) },
                confirmButton = {
                    TextButton(onClick = { messageRes = null }) {
                        Text(localizedResources.getString(R.string.confirm))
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

    LaunchedEffect(isDarkTheme) {
        val themeName = if (isDarkTheme) "dark" else "light"
        ThemeRegistry.getInstance().setTheme(themeName)

        codeEditor.setEditorLanguage(
            TextMateLanguage.create("text.html.basic", true)
        )

        val newColorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
        codeEditor.setColorScheme(newColorScheme)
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
        AppNavHost(
            isDarkTheme = true,
            appLanguage = "zh",
            onThemeChange = {},
            onLanguageChange = {}
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreview(
    htmlContext: String,
    onClose: () -> Unit,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    val localizedResources = LocalResources.current

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.preview)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                actions = {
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
                            CompositionLocalProvider(LocalResources provides localizedResources) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(id = R.string.refresh)) },
                                    onClick = {
                                        webView?.reload()
                                        isMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        AndroidView(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    webView = this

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
                                .setTitle(context.getString(R.string.tips))
                                .setMessage(message)
                                .setPositiveButton(context.getString(R.string.confirm)) { _, _ ->
                                    result?.confirm()
                                }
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
                                .setTitle(R.string.confirm)
                                .setMessage(message)
                                .setPositiveButton(context.getString(R.string.confirm)) { _, _ ->
                                    result?.confirm()
                                }
                                .setNegativeButton(context.getString(R.string.cancel)) { _, _ ->
                                    result?.cancel()
                                }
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
                                .setTitle(R.string.inputTips)
                                .setMessage(message)
                                .setView(input)
                                .setPositiveButton(context.getString(R.string.confirm), null)
                                .setNegativeButton(context.getString(R.string.cancel)) { _, _ ->
                                    result?.cancel()
                                }
                                .setCancelable(false)
                                .create()

                            dialog.window?.setLayout(
                                (context.resources.displayMetrics.widthPixels * 0.85).toInt(),
                                android.view.WindowManager.LayoutParams.WRAP_CONTENT
                            )
                            dialog.window?.setGravity(android.view.Gravity.CENTER)

                            dialog.show()
                            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
                                .setOnClickListener {
                                    val text = input.text.toString()
                                    if (text.isBlank()) {
                                        android.widget.Toast.makeText(
                                            context,
                                            context.getString(R.string.inputTips),
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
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

@Composable
fun AppSetting(
    onClose: () -> Unit,
    isDarkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit,
    appLanguage: String,
    onLanguageChange: (String) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            item {
                val selectedIndex = if (isDarkTheme) 1 else 0

                SegmentedButtonListItem(
                    title = stringResource(R.string.themeMode),
                    subtitle = stringResource(R.string.chooseEditorThemeSubtitle),
                    options = listOf(
                        stringResource(R.string.light),
                        stringResource(R.string.dark)
                    ),
                    selectedIndex = selectedIndex,
                    onSelected = { newIndex ->
                        onThemeChange(newIndex == 1)
                    }
                )
            }

            item {
                val selectedLanguageIndex = if (appLanguage == "zh") 0 else 1

                SegmentedButtonListItem(
                    title = stringResource(R.string.languageMode),
                    subtitle = stringResource(R.string.chooseLanguageSubtitle),
                    options = listOf(
                        stringResource(R.string.languageChinese),
                        stringResource(R.string.languageEnglish)
                    ),
                    selectedIndex = selectedLanguageIndex,
                    onSelected = { newIndex ->
                        val newLanguage = if (newIndex == 0) "zh" else "en"
                        if (newLanguage != appLanguage) {
                            onLanguageChange(newLanguage)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun SegmentedButtonListItem(
    title: String,
    subtitle: String,
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            SingleChoiceSegmentedButtonRow {
                options.forEachIndexed { index, option ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = options.size
                        ),
                        selected = index == selectedIndex,
                        onClick = { onSelected(index) }
                    ) {
                        Text(text = option)
                    }
                }
            }
        }
    )
}