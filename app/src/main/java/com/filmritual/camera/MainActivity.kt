package com.filmritual.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("film-ritual", MODE_PRIVATE) }
    internal val lookArrangement by lazy { LookArrangement(preferences) }
    internal val quickSetups by lazy { QuickSetupLibrary(preferences) }
    internal var hardwareShutterBlocked = true
    private val volumeShutter by lazy { VolumeShutter({ entered && permitted && libraryReady && !hardwareShutterBlocked && !albumOpen && window.decorView.hasWindowFocus() },
        { if (movie.enabled) camera.ready || movie.busy else canShoot }, { if (!movie.enabled) preFocus() }, { shoot() }) }
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean =
        if (volumeShutter.handle(event)) true else super.onKeyDown(keyCode, event)
    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean =
        if (volumeShutter.handle(event)) true else super.onKeyUp(keyCode, event)
    lateinit var preview: PreviewView
        private set
    private var pipeline: CameraPipeline? = null
    internal val movie = MovieCapture(this)
    internal fun changeMovieMode(value: Boolean) {
        if (movie.busy || picker != null) return
        movie.mode(value, pipeline)
        preview.scaleType = if (!movie.enabled && medium == RecordingMedium.INSTANT) PreviewView.ScaleType.FILL_CENTER else PreviewView.ScaleType.FIT_CENTER
    }
    internal fun selectMovieLook(film: Film) = movie.select(film, pipeline)
    internal fun developMovie(value: FilmRender) = movie.update(value, pipeline)
    internal fun recordMovie() = movie.toggle(pipeline)
    internal fun openClips() { if (!movie.busy) { albumStart = movie.last; albumOpen = true } }

    private var frontCamera = false
    private lateinit var feedback: Feedback
    private lateinit var motion: MotionHint
    private lateinit var horizonSensor: HorizonSensor
    var autoAdvance by mutableStateOf(true)
        private set
    var horizonEnabled by mutableStateOf(true)
        private set
    internal var horizon by mutableStateOf<HorizonReading?>(null)
        private set
    var cubeToDelete by mutableStateOf<Film?>(null)
        private set
    var cubesToDelete by mutableStateOf<List<Film>>(emptyList())
        private set
    var lutManagerOpen by mutableStateOf(false)
        private set
    fun showLutManager(value: Boolean) { if (!deleteCubeBusy) lutManagerOpen = value }
    var deleteCubeBusy by mutableStateOf(false)
        private set
    private var feedbackPreview: Job? = null
    var camera by mutableStateOf(CameraState())
        private set
    var roll by mutableStateOf(Roll(Film.EKTAR))
        private set
    private var independentFinder by mutableStateOf<Finder?>(null)
    var shutter by mutableStateOf(Shutter.FM2)
        private set
    var brandLocked by mutableStateOf(true)
        private set
    private var independentAdvance by mutableStateOf<Advance?>(null)
    val advance get() = if (brandLocked) shutter.matchingAdvance else independentAdvance ?: shutter.matchingAdvance
    val finder get() = if (brandLocked) shutter.matchingFinder else independentFinder ?: shutter.matchingFinder
    var dial by mutableStateOf(DialStyle.BLACK)
        private set
    var meteringMode by mutableStateOf(MeteringMode.WEIGHTED)
        private set
    var imprintStyle by mutableStateOf(ImprintStyle.OFF)
        private set
    var exposureBias by mutableStateOf(0f)
        private set
    var imprintTime by mutableStateOf(false)
        private set
    var imprintBrightness by mutableStateOf(1f)
        private set
    var imprintOffsetX by mutableStateOf(DEFAULT_IMPRINT_OFFSET)
        private set
    var imprintOffsetY by mutableStateOf(DEFAULT_IMPRINT_OFFSET)
        private set
    var languageChoice by mutableStateOf(LanguageChoice.AUTO)
        private set
    var languageCountry by mutableStateOf<String?>(null)
        private set
    var languagePending by mutableStateOf(false)
        private set
    var compatibleZoom by mutableStateOf(false)
        private set
    private var languageJob: Job? = null
    val uiLanguage get() = resolveLanguage(languageChoice, languageCountry, Locale.getDefault().language)
    fun text(value: String) = translate(value, uiLanguage)
    var filmIso by mutableIntStateOf(100)
        private set
    var haptics by mutableStateOf(true)
        private set
    var hapticStrength by mutableStateOf(.84f)
        private set
    var edgeStyle by mutableStateOf(EdgeStyle.AUTO)
        private set
    var filmEdges by mutableStateOf(false)
        private set
    private var audioState by mutableStateOf(true)
    var audio: Boolean
        get()=audioState
        private set(value){audioState=value;if(::feedback.isInitialized)feedback.audioEnabled=value}
    var motionEnabled by mutableStateOf(true)
        private set
    var shaky by mutableStateOf(false)
        private set
    var permitted by mutableStateOf(false)
        private set
    var instantSaved by mutableStateOf<SavedFrame?>(null)
        private set
    var saved by mutableStateOf<SavedFrame?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var flash by mutableStateOf(0)
        private set
    var picker by mutableStateOf<Film?>(null)
        private set
    private var catalog by mutableStateOf(Film.originals)
        private set
    val films get() = (catalog.filter {
        if (medium == RecordingMedium.INSTANT) it.type.contains("即显") else !it.type.contains("即显")
    } + looks.filter { it.medium == medium && medium != RecordingMedium.SD }.map(LutPreset::film)).distinctBy(Film::key)
    var tiles by mutableStateOf<Map<String, Bitmap>>(emptyMap())
        private set
    private val library by lazy { LutLibrary(this) }
    var libraryReady by mutableStateOf(false)
        private set
    var looks by mutableStateOf<List<LutPreset>>(emptyList())
        private set
    var medium by mutableStateOf(RecordingMedium.FILM)
        private set
    var entered by mutableStateOf(false)
        private set
    var digitalCamera by mutableStateOf(DigitalCamera.GR3)
        private set
    var digitalFilm by mutableStateOf<Film?>(null)
        private set
    var printStock by mutableStateOf(PrintStock.PEARL)
        private set
    fun choosePrintStock(value: PrintStock) {
        printStock = value
        preferences.edit().putString("printStock", value.name).apply()
    }
    var instantCamera by mutableStateOf(InstantCamera.MINI90)
        private set
    var instantFilm by mutableStateOf(Film.EKTAR)
        private set
    var digitalPicker by mutableStateOf(false)
        private set
    var digitalStrength by mutableStateOf(1f)
        private set
    var digitalGrain by mutableStateOf(0f)
        private set
    internal var frameSeed by mutableStateOf(LabFinish.freshSeed())
        private set
    internal var lab by mutableStateOf(LabFinish())
        private set

    internal fun changeLab(value: LabFinish) {
        lab = value
        preferences.edit().putString("labFinish", value.encode()).apply()
        movie.look?.let { developMovie(it.copy(finish = value)) }
        previewFilm()
    }

    var filmGrainAmount by mutableStateOf(1f)
        private set
    private var directBusy by mutableStateOf(false)
    var directFrames by mutableIntStateOf(0)
        private set
    var instantFrames by mutableIntStateOf(0)
        private set
    var importing by mutableStateOf(false)
        private set
    var importReport by mutableStateOf<ImportReport?>(null)
        private set
    var importError by mutableStateOf<String?>(null)
        private set
    val busy get() = movie.busy || deleteCubeBusy || directBusy || roll.phase == Phase.CAPTURING
    val canShoot get() = canExpose(medium, roll.phase, busy, camera.ready) && picker == null && !digitalPicker
    val activeFilm get() = when (medium) {
        RecordingMedium.FILM -> roll.film
        RecordingMedium.INSTANT -> instantFilm
        RecordingMedium.SD -> digitalFilm ?: Film.EKTAR
    }
    var inputHelp by mutableStateOf<LutPreset?>(null)
        private set
    fun dismissInputHelp() { inputHelp = null }
    val selectedLooks get() = looks.filter { it.appearsIn(medium) && (medium != RecordingMedium.SD || it.matchesCamera(digitalCamera)) }
    fun metadata(film: Film) = looks.firstOrNull { it.film.key == film.key }
    fun instantSwatch(film: Film): List<Int> = library.cube(film).let { cube ->
        listOf(Triple(.65f, .75f, .85f), Triple(.8f, .55f, .35f), Triple(.2f, .35f, .3f)).map { (r, g, b) ->
            val c = cube.sample(r, g, b); android.graphics.Color.rgb(c[0], c[1], c[2])
        }
    }
    private fun filmStock(film: Film) = identifyFilmStock(film, metadata(film)?.group.orEmpty())
    fun filmBrand(film: Film) = filmStock(film)?.brand ?: canonicalFilmBrand(film.brand)
    fun filmGroupKey(film: Film) = filmStock(film)?.key ?: metadata(film)?.group ?: film.key
    fun filmGroupLabel(film: Film) = filmStock(film)?.label ?: film.label
    fun filmSource(film: Film) = film.source.ifBlank { filmStock(film)?.source.orEmpty() }
    fun filmVariantLabel(film: Film): String {
        val preset = metadata(film) ?: return text(if (film.upstream?.startsWith("spectral-film-lut/") == true || film.upstream?.startsWith("user-provided/") == true) film.badge else "原有预设") + " · " + film.label
        return listOf(preset.curator.ifBlank { if (preset.imported) text("我的导入") else text("本地预设") },
            preset.group, film.label, preset.variant.takeUnless { it == "原文件版本" || film.label.contains(it, true) }.orEmpty())
            .filter(String::isNotBlank).distinct().joinToString(" · ")
    }
    fun filmArtwork(film: Film): String? {
        (film.image ?: film.reference)?.let { return it }
        filmStock(film)?.let { stock ->
            stock.artwork?.let { return it }
            catalog.firstOrNull { it.key == stock.key }?.let { (it.image ?: it.reference)?.let { path -> return path } }
        }
        val name = (film.label + " " + metadata(film)?.group.orEmpty()).lowercase().replace(Regex("[^a-z0-9]"), "")
        val key = when {
            "portra400" in name || "pt400" in name -> "kodak-portra-400"
            "portra800" in name -> "kodak-portra-800"
            "portra160" in name || "pt160" in name -> "kodak-portra-160"
            "gold200" in name -> "kodak-gold-200"
            "ultramax400" in name -> "kodak-ultramax-400"
            "superia200" in name -> "fuji-superia-200"
            "ektar100" in name -> "ektar-100"
            "kodachrome" in name -> "kodachrome-64"
            else -> null
        }
        return catalog.firstOrNull { it.key == key }?.let { it.image ?: it.reference }
    }
    private val lutDocuments = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) importUris(uris, false)
    }
    private val lutFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) importUris(listOf(uri), true)
    }
    var meteringSpot by mutableStateOf<Pair<Float, Float>?>(null)
        private set
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        permitted = allowed
        if (allowed) connect()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        preview = PreviewView(this).apply {
            isSoundEffectsEnabled=false
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
        feedback = Feedback(this)
        motion = MotionHint(this) { shaky = it }
        horizonSensor = HorizonSensor(this, { display?.rotation ?: 0 }) { horizon = it }
        if (!preferences.getBoolean("advanceModeV3", false)) {
            preferences.edit().putBoolean("autoAdvance", true).putBoolean("advanceModeV3", true).apply()
        }
        autoAdvance = preferences.getBoolean("autoAdvance", true)
        horizonEnabled = preferences.getBoolean("horizonEnabled", true)
        independentFinder = preferences.getString("finder", null)?.let { enumOr(it, Finder.LEICA) }
        shutter = enumOr(preferences.getString("shutter", null), Shutter.FM2)
        brandLocked = preferences.getBoolean("brandLocked", true)
        independentAdvance = preferences.getString("advance", null)?.let { enumOr(it, Advance.NIKON) }
        dial = enumOr(preferences.getString("dial", null), DialStyle.BLACK)
        exposureBias = normalizedExposureBias(preferences.getFloat("exposureBias", 0f))
        meteringMode = enumOr(preferences.getString("meteringMode", null), MeteringMode.WEIGHTED)
        imprintStyle = enumOr(preferences.getString("imprintStyle", null), ImprintStyle.OFF)
        if (!preferences.getBoolean("softDotImprintV2", false)) {
            if (imprintStyle != ImprintStyle.OFF) imprintStyle = ImprintStyle.SOFT_DOT
            preferences.edit().putBoolean("softDotImprintV2", true).putString("imprintStyle", imprintStyle.name).apply()
        }
        imprintTime = preferences.getBoolean("imprintTime", false)
        imprintBrightness = normalizedImprintBrightness(preferences.getFloat("imprintBrightness", 1f))
        imprintOffsetX = normalizedImprintOffset(preferences.getFloat("imprintOffsetX", DEFAULT_IMPRINT_OFFSET))
        imprintOffsetY = normalizedImprintOffset(preferences.getFloat("imprintOffsetY", DEFAULT_IMPRINT_OFFSET))
        languageChoice = enumOr(preferences.getString("language", null), LanguageChoice.AUTO)
        languageCountry = preferences.getString("languageCountry", null)
        compatibleZoom = preferences.getBoolean("compatibleZoom", false)
        haptics = preferences.getBoolean("haptics", true)
        hapticStrength = preferences.getFloat("hapticStrength", .84f).coerceIn(.35f, 1f)
        filmEdges = preferences.getBoolean("filmEdges", false)
        edgeStyle = enumOr(preferences.getString("edgeStyle", null), EdgeStyle.AUTO)
        feedback.intensity = hapticStrength
        audio = preferences.getBoolean("audio", true)
        motionEnabled = preferences.getBoolean("motion", true)
        digitalCamera = enumOr(preferences.getString("digitalCamera", null), DigitalCamera.GR3)
        digitalStrength = preferences.getFloat("digitalStrength", 1f).coerceIn(0f, 1f)
        instantGrain = preferences.getFloat("instantGrain", .45f).coerceIn(0f,2f)
        digitalGrain = preferences.getFloat("digitalGrain", 0f).coerceIn(0f, 1f)
        lab = LabFinish.decode(preferences.getString("labFinish", null))
        filmGrainAmount = preferences.getFloat("filmGrainAmount",1f).takeIf(Float::isFinite)?.coerceIn(0f,2f) ?: 1f
        directFrames = preferences.getInt("digitalFrames", 0)
        instantFrames = preferences.getInt("instantFrames", 0)
        printStock = enumOr(preferences.getString("printStock", null), PrintStock.PEARL)
        instantCamera = enumOr(preferences.getString("instantCamera", null), InstantCamera.MINI90)
        permitted = hasCamera()
        setContent {
            val feedbackView=androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect { feedbackView.isSoundEffectsEnabled=false }
            val language = uiLanguage
            CompositionLocalProvider(LocalTranslator provides { value -> translate(value, language) }) { CameraScreen(this) }
        }
        detectLanguage()
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    runCatching { InstantPaperRenderer.load(assets) }.onFailure { android.util.Log.w("Curtayn", "Using plain paper", it) }
                    val catalog = assets.open("films/catalog.tsv").reader().use(Film::readCatalog)
                    catalog to library.load()
                }
            }
            loaded.onSuccess { (loadedCatalog, loadedLooks) ->
                catalog = loadedCatalog
                looks = loadedLooks
                lookArrangement.adoptBundledLooks(library::resolveKey)
                val oldKey = library.resolveKey(preferences.getString("film", null))
                val film = (catalog + looks.filter { it.medium == RecordingMedium.FILM }.map(LutPreset::film)).firstOrNull { it.key == oldKey } ?: when (oldKey) {
                    "KODACHROME" -> Film.KODACHROME
                    "DELTA100" -> Film.DELTA100
                    "DELTA3200" -> Film.DELTA3200
                    else -> Film.EKTAR
                }
                roll = Roll(film, preferences.getInt("frames", 0), if (preferences.getBoolean("armed", false)) Phase.ARMED else Phase.NEEDS_WIND).forAdvanceMode(autoAdvance)
                filmIso = preferences.getInt("grainIso", film.iso).coerceIn(25, 3200)
                val instantKey = library.resolveKey(preferences.getString("instantLook-${instantCamera.name}", preferences.getString("instantFilm", null)))
                instantFilm = (catalog.filter { it.type.contains("即显") } + looks.filter { it.medium == RecordingMedium.INSTANT }.map(LutPreset::film))
                    .let { candidates -> candidates.firstOrNull { it.key == instantKey } ?: candidates.firstOrNull { it.key == instantCamera.defaultLook } ?: candidates.first() }
                restoreDigitalLook()
                libraryReady = true
                connect()
            }
                .onFailure { notice = "胶卷资料读取失败：" + (it.message ?: "未知错误") }
        }
    }

    private fun atlas(name: String): List<Bitmap> {
        val sheet = checkNotNull(assets.open(name).use { BitmapFactory.decodeStream(it) })
        val halfWidth = sheet.width / 2
        val halfHeight = sheet.height / 2
        return List(4) { index -> Bitmap.createBitmap(sheet, (index % 2) * halfWidth, (index / 2) * halfHeight, halfWidth, halfHeight) }
            .also { sheet.recycle() }
    }

    private fun hasCamera() = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun permission() {
        if (preferences.getBoolean("asked", false) && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        } else {
            preferences.edit().putBoolean("asked", true).apply()
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun connect() {
        if (!libraryReady || !entered || !permitted || pipeline != null) return
        pipeline = CameraPipeline(this, this, preview, library::cube) { update -> if (entered) {
            camera = update
            if (update.exposureRange.supported) {
                val bounded = update.exposureRange.quantize(exposureBias)
                if (kotlin.math.abs(bounded - exposureBias) > .0001f) storeExposureBias(bounded)
            }
        } }.also { cameraPipeline ->
            cameraPipeline.setFrontCamera(frontCamera)
            cameraPipeline.setFilm(movie.look ?: currentRender())
            cameraPipeline.setMetering(meteringMode, meteringSpot)
            cameraPipeline.setExposureBias(exposureBias)
            cameraPipeline.setCompatibleZoom(compatibleZoom)
            preview.doOnLayout { cameraPipeline.start() }
        }
    }

    override fun onResume() {
        super.onResume()
        permitted = hasCamera()
        connect()
        pipeline?.onForeground()
        if (motionEnabled) motion.start()
        if (horizonEnabled) horizonSensor.start()
    }
    override fun onPause() { movie.stop(); volumeShutter.reset(); feedbackPreview?.cancel(); motion.stop(); horizonSensor.stop(); super.onPause() }
    override fun onDestroy() { pipeline?.close(); feedback.close(); super.onDestroy() }

    fun chooseLens(equivalent: Int) {
        if (busy) return
        if (camera.ready && camera.current == equivalent && camera.framingMm == null) return
        meteringSpot = null
        notice = null
        pipeline?.switchTo(equivalent)
        pipeline?.setMetering(meteringMode, null)
    }

    fun chooseFraming(mm: Int) {
        if (busy || camera.frontCamera) return
        meteringSpot = null
        notice = null
        pipeline?.chooseFraming(mm)
        pipeline?.setMetering(meteringMode, null)
    }

    private fun storeExposureBias(value: Float) {
        exposureBias = value
        preferences.edit().putFloat("exposureBias", value).apply()
        pipeline?.setExposureBias(value)
    }
    fun changeExposureBias(value: Float) {
        if (busy || !camera.ready || !camera.exposureRange.supported) return
        val next = camera.exposureRange.quantize(value)
        if (kotlin.math.abs(next - exposureBias) < .0001f) return
        storeExposureBias(next)
        feedback.exposureDetent(exposureDesign.pitch, haptics, audio)
    }

    fun chooseMetering(mode: MeteringMode) {
        if (busy || mode == meteringMode) return
        meteringMode = mode
        preferences.edit().putString("meteringMode", mode.name).apply()
        pipeline?.setMetering(mode, meteringSpot.takeIf { mode == MeteringMode.SPOT })
    }
    fun toggleFrontCamera() {
        if (!libraryReady || busy || !camera.canSwitchCamera) return
        val next = !camera.frontCamera
        if (pipeline?.setFrontCamera(next) == true) {
            frontCamera = next
            meteringSpot = null
            notice = null
            pipeline?.setMetering(meteringMode, null)
        }
    }

    fun chooseImprint(style: ImprintStyle) {
        imprintStyle = style
        preferences.edit().putString("imprintStyle", style.name).apply()
    }
    fun toggleImprintTime(value: Boolean) {
        imprintTime = value
        preferences.edit().putBoolean("imprintTime", value).apply()
    }
    fun chooseImprintBrightness(value: Float) {
        imprintBrightness = normalizedImprintBrightness(value)
        preferences.edit().putFloat("imprintBrightness", imprintBrightness).apply()
    }
    fun chooseImprintOffsetX(value: Float) {
        imprintOffsetX = normalizedImprintOffset(value)
        preferences.edit().putFloat("imprintOffsetX", imprintOffsetX).apply()
    }
    fun chooseImprintOffsetY(value: Float) {
        imprintOffsetY = normalizedImprintOffset(value)
        preferences.edit().putFloat("imprintOffsetY", imprintOffsetY).apply()
    }
    fun resetImprintPosition() {
        chooseImprintOffsetX(DEFAULT_IMPRINT_OFFSET)
        chooseImprintOffsetY(DEFAULT_IMPRINT_OFFSET)
    }
    fun chooseLanguage(choice: LanguageChoice) {
        languageChoice = choice
        notice = null
        preferences.edit().putString("language", choice.name).apply()
        languageJob?.cancel()
        languagePending = false
        if (choice == LanguageChoice.AUTO) detectLanguage()
    }
    fun detectLanguage(force: Boolean = false) {
        if (languageChoice != LanguageChoice.AUTO || languagePending) return
        val cachedAt = preferences.getLong("languageCountryAt", 0L)
        if (!force && languageCountry != null && System.currentTimeMillis() - cachedAt in 0L..86_400_000L) return
        languagePending = true
        languageJob = lifecycleScope.launch {
            val country = withContext(Dispatchers.IO) { lookupCountry() }
            if (languageChoice == LanguageChoice.AUTO) {
                languageCountry = country
                if (country != null) preferences.edit().putString("languageCountry", country)
                    .putLong("languageCountryAt", System.currentTimeMillis()).apply()
            }
            languagePending = false
        }
    }
    fun toggleCompatibleZoom(value: Boolean) {
        if (busy) return
        compatibleZoom = value
        meteringSpot = null
        preferences.edit().putBoolean("compatibleZoom", value).apply()
        pipeline?.setCompatibleZoom(value)
    }
    fun returnToPrimary() { if (!busy) pipeline?.returnToPrimary() }

    fun rescanLenses() {
        if (busy) return
        meteringSpot = null
        pipeline?.rescanLenses()
    }

    fun focus(x: Float, y: Float) {
        if (!camera.ready || busy || preview.width <= 0 || preview.height <= 0) return
        meteringSpot = x / preview.width to y / preview.height
        if (meteringMode == MeteringMode.SPOT) pipeline?.setMetering(meteringMode, meteringSpot)
        pipeline?.focus(x, y)
    }
    fun preFocus() {
        val (x, y) = meteringSpot ?: (.5f to .5f)
        pipeline?.focus(x * preview.width, y * preview.height)
        feedback.halfPress(haptics)
    }
    fun chooseFinder(value: Finder) {
        if (brandLocked) {
            chooseShutter(value.defaultShutter)
        } else {
            independentFinder = value
            preferences.edit().putString("finder", value.name).apply()
        }
    }
    fun chooseShutter(value: Shutter) { shutter = value; preferences.edit().putString("shutter", value.name).apply() }
    fun chooseAdvance(value: Advance) {
        if (brandLocked) {
            if (value != advance) chooseShutter(value.defaultShutter)
        } else {
            independentAdvance = value
            preferences.edit().putString("advance", value.name).apply()
        }
    }

    fun lockBrand(locked: Boolean) {
        if (locked == brandLocked) return
        if (!locked && independentAdvance == null) independentAdvance = advance
        if (!locked && independentFinder == null) independentFinder = finder
        brandLocked = locked
        preferences.edit().putBoolean("brandLocked", locked).putString("advance", independentAdvance?.name)
            .putString("finder", independentFinder?.name).apply()
    }
    fun chooseDial(value: DialStyle) { dial = value; preferences.edit().putString("dial", value.name).apply() }
    fun hearShutter() { if (!audio) return; confirmMediaVolume(); feedback.exposed(shutter, haptics, true) }
    fun hearAdvance() {
        if (!audio) return
        confirmMediaVolume()
        feedbackPreview?.cancel()
        val selected = advance
        feedbackPreview = lifecycleScope.launch {
            repeat(selected.teeth - 1) {
                feedback.ratchet(selected, haptics, true)
                delay(53)
            }
            feedback.wind(selected, haptics, true)
        }
    }
    fun hearDial() { if (!audio) return; confirmMediaVolume(); feedback.detent(dial, haptics, true) }
    private fun confirmMediaVolume() {
        if (feedback.mediaMuted) Toast.makeText(this, text("当前媒体音量为零"), Toast.LENGTH_SHORT).show()
    }
    fun changeHapticStrength(value: Float) {
        hapticStrength = value.coerceIn(.35f, 1f)
        feedback.intensity = hapticStrength
    }
    fun saveHapticStrength() {
        preferences.edit().putFloat("hapticStrength", hapticStrength).apply()
        feedback.wind(advance, haptics, false)
    }
    internal val canAdjustIso get() = medium == RecordingMedium.FILM && !exposureControlBusy && picker == null && libraryReady
    internal val rollGrainAmount get() = filmGrainAmount
    fun chooseIso(value: Int) {
        if (!canAdjustIso || value == filmIso || (value !in isoStops && value != roll.film.iso)) return
        filmIso = value
        preferences.edit().putInt("grainIso", value).apply()
        previewFilm()
        feedback.detent(dial, haptics, audio)
    }
    fun stepIso(direction: Int) = adjacentIso(filmIso, direction)?.let(::chooseIso)
    fun windTick() {
        if (picker == null && camera.ready && roll.phase == Phase.NEEDS_WIND) feedback.ratchet(advance, haptics, audio)
    }
    fun toggleAudio(value: Boolean) { if (!value) feedbackPreview?.cancel(); audio = value; preferences.edit().putBoolean("audio", value).apply() }
    fun toggleFilmEdges(value: Boolean) {
        filmEdges = value
        preferences.edit().putBoolean("filmEdges", value).apply()
        movie.look?.takeIf { it.followMedium }?.let { developMovie(it.movieBorder(null, captureFrame())) }
    }

    fun chooseEdgeStyle(value: EdgeStyle) {
        edgeStyle = value
        preferences.edit().putString("edgeStyle", value.name).apply()
        movie.look?.let { developMovie(it.copy(edgeStyle = value)) }
    }

    internal fun captureFrame(): FrameType = automaticFrame(filmEdges, medium == RecordingMedium.INSTANT, medium == RecordingMedium.SD)

    internal fun importFrame(film: Film): FrameType {
        val route = metadata(film)?.medium
        return automaticFrame(filmEdges, route == RecordingMedium.INSTANT || film.type.contains("即显"),
            route == RecordingMedium.SD || film.type.contains("数码"))
    }
    fun toggleHaptic(value: Boolean) { haptics = value; preferences.edit().putBoolean("haptics", value).apply() }
    fun toggleMotion(value: Boolean) {
        motionEnabled = value
        if (value) motion.start() else motion.stop()
        preferences.edit().putBoolean("motion", value).apply()
    }

    fun inspectFilm(film: Film) {
        if (!libraryReady || busy) return
        metadata(film)?.takeIf { it.needsAdapter }?.let { inputHelp = it; return }
        picker = film
        previewFilm()
    }
    private var instantGrain by mutableStateOf(.45f)
    internal val labGrainLimit get() = if (medium == RecordingMedium.SD) 1f else 2f
    internal fun adjustLabGrain(value: Float) {
        if (busy) return
        when (medium) {
            RecordingMedium.FILM -> changeFilmGrainAmount(value)
            RecordingMedium.SD -> changeDigitalGrain(value)
            RecordingMedium.INSTANT -> {
                instantGrain = value.coerceIn(0f,2f)
                preferences.edit().putFloat("instantGrain",instantGrain).apply()
                previewFilm()
            }
        }
    }

    internal fun currentRender(): FilmRender {
        val selected = picker ?: activeFilm
        val look = when (medium) {
            RecordingMedium.FILM -> FilmRender(selected, if (selected == roll.film) filmIso else selected.iso,grainAmount=filmGrainAmount)
            RecordingMedium.INSTANT -> FilmRender(selected, selected.iso, grainAmount = instantGrain, instantFrame = true,
                instantFormat = instantCamera.format, instantRotation = camera.deviceRotation * 90, printStock = printStock)
            RecordingMedium.SD -> FilmRender(selected, 100, digitalStrength, digitalGrain)
        }
        return look.copy(finish = lab, grainSeed = frameSeed, edgeStyle = edgeStyle)
    }
    internal fun importRenderer() = LutRenderer(library::cube, { _, _ -> }, {})
    internal fun importLooks(): List<Film> {
        val available = catalog + looks.filterNot { it.needsAdapter }.map(LutPreset::film)
        return (listOf(activeFilm) + lookArrangement.sort(available, Film::key)).distinctBy(Film::key)
    }
    private fun previewFilm() { pipeline?.setFilm(movie.look ?: currentRender()) }
    fun changeFilmGrainAmount(value: Float) {
        if(busy || !value.isFinite())return
        filmGrainAmount=value.coerceIn(0f,2f)
        preferences.edit().putFloat("filmGrainAmount",filmGrainAmount).apply();previewFilm()
    }
    fun cancelPicker() { picker = null; previewFilm() }
    fun load() {
        val selected = picker ?: return
        if (medium == RecordingMedium.INSTANT) {
            if (selected != instantFilm) {
                instantFilm = selected
                instantFrames = 0
                preferences.edit().putString("instantFilm", selected.key).putString("instantLook-${instantCamera.name}", selected.key).putInt("instantFrames", 0).apply()
            }
        } else if (selected != roll.film) {
            roll = Roll(selected).forAdvanceMode(autoAdvance)
            filmIso = selected.iso
            storeRoll()
        }
        cancelPicker()
        notice = null
    }
    fun toggleAutoAdvance(value: Boolean) {
        if (!libraryReady || busy || medium != RecordingMedium.FILM) return
        if (autoAdvance == value) return
        autoAdvance = value
        roll = roll.switchAdvanceMode(value)
        preferences.edit().putBoolean("autoAdvance", value).apply()
        storeRoll(); feedback.detent(dial, haptics, audio)
    }
    fun toggleHorizon(value: Boolean) {
        horizonEnabled = value
        preferences.edit().putBoolean("horizonEnabled", value).apply()
        if (value) horizonSensor.start() else horizonSensor.stop()
    }
    fun requestCubeDelete(film: Film) {
        requestCubeDeletes(listOf(film))
    }
    fun requestCubeDeletes(films: List<Film>) {
        if (busy || importing) return
        cubesToDelete = films.distinctBy { it.key }.filter { metadata(it)?.imported == true }
        cubeToDelete = cubesToDelete.firstOrNull()
    }
    fun cancelCubeDelete() { if (!deleteCubeBusy) { cubeToDelete = null; cubesToDelete = emptyList() } }
    fun confirmCubeDelete() {
        val selected = cubesToDelete.takeIf { it.isNotEmpty() } ?: return
        if (busy || importing) return
        deleteCubeBusy = true
        lifecycleScope.launch {
            val results = withContext(Dispatchers.IO) { selected.associate { it.key to runCatching { library.delete(it.key) }.getOrDefault(false) } }
            val deleted = results.filterValues { it }.keys
            if (deleted.isNotEmpty()) {
                looks = library.presets()
                if (roll.film.key in deleted) {
                    roll = Roll(catalog.firstOrNull { it.key == Film.EKTAR.key } ?: Film.EKTAR).forAdvanceMode(autoAdvance)
                    filmIso = roll.film.iso; storeRoll()
                }
                for (model in DigitalCamera.entries) {
                    val key = "digitalLook-${model.name}"
                    if (preferences.getString(key, null) in deleted) preferences.edit().remove(key).apply()
                }
                if (digitalFilm?.key in deleted) restoreDigitalLook()
                for (model in InstantCamera.entries) {
                    val key = "instantLook-${model.name}"
                    if (preferences.getString(key, null) in deleted) preferences.edit().remove(key).apply()
                }
                if (instantFilm.key in deleted) {
                    instantFilm = looks.firstOrNull { it.film.key == instantCamera.defaultLook }?.film ?: catalog.first { it.type.contains("即显") }; instantFrames = 0
                    preferences.edit().putString("instantFilm", instantFilm.key).putInt("instantFrames", 0).apply()
                }
                if (picker?.key in deleted) picker = activeFilm
                if (inputHelp?.film?.key in deleted) inputHelp = null
                previewFilm()
            }
            notice = if (deleted.size == selected.size) "CUBE 已删除" else "部分 CUBE 未能删除，请重试"
            deleteCubeBusy = false; cubeToDelete = null; cubesToDelete = emptyList()
        }
    }
    fun wind() {
        if (medium != RecordingMedium.FILM || picker != null || roll.phase != Phase.NEEDS_WIND || !camera.ready) return
        roll = roll.wind()
        storeRoll()
        feedback.wind(advance, haptics, audio)
        notice = null
    }
    fun shoot() {
        if (movie.enabled) { recordMovie(); return }
        if (!canShoot) return
        val captureMedium = medium
        val render = currentRender()
        val captureCamera = digitalCamera
        if (captureMedium == RecordingMedium.FILM) roll = roll.press() else directBusy = true
        val style = shutter
        val useHaptics = haptics
        val useAudio = audio
        notice = null
        val edge = filmEdgeFor(captureMedium, filmEdges, render.film, roll.frames + 1, render.edgeStyle)
        val imprint = imprintStyle.takeIf { it != ImprintStyle.OFF }?.let { DateImprint(it, imprintTime, Instant.now(), ZoneId.systemDefault(), imprintBrightness, imprintOffsetX, imprintOffsetY) }
        val accepted = pipeline?.shoot(render, edge, imprint, {
            flash++
            if (captureMedium == RecordingMedium.FILM) feedback.exposed(style, useHaptics, useAudio)
            else feedback.direct(captureMedium, captureCamera, useHaptics, useAudio)
        }, { result ->
            if (captureMedium == RecordingMedium.FILM) { roll = roll.complete(result.isSuccess, autoAdvance); storeRoll()
                if (result.isSuccess && autoAdvance) feedback.wind(advance, haptics, audio) }
            else {
                directBusy = false
                if (result.isSuccess) {
                    if (captureMedium == RecordingMedium.INSTANT) { instantFrames++; preferences.edit().putInt("instantFrames", instantFrames).apply() }
                    else { directFrames++; preferences.edit().putInt("digitalFrames", directFrames).apply() }
                }
            }
            result.onSuccess {
                lookArrangement.used(render.film.key)
                saved = it
                frameSeed = LabFinish.freshSeed()
                previewFilm()
                if (captureMedium == RecordingMedium.INSTANT) instantSaved = it
                notice = "${it.width} × ${it.height}"
            }.onFailure { error -> notice = when(error) {
                is MaximumResolutionException -> "该镜头未返回最高分辨率，请重试"
                is HighResolutionCaptureException, is LensMismatch -> error.message
                else -> "保存失败，可重拍"
            } }
        }) ?: false
        if (!accepted) {
            if (captureMedium == RecordingMedium.FILM) roll = roll.complete(false) else directBusy = false
            notice = "保存失败，可重拍"
        }
    }

    internal fun quickSetupFilm(setup: QuickSetup): Film? =
        (catalog + looks.map(LutPreset::film)).firstOrNull { it.key == library.resolveKey(setup.filmKey) }
    internal fun quickSetupSummary(setup: QuickSetup): String {
        val look = quickSetupFilm(setup)?.label ?: "滤镜已删除"
        val model = when (setup.medium) {
            RecordingMedium.FILM -> enumOr(setup.model, Shutter.FM2).title
            RecordingMedium.INSTANT -> enumOr(setup.model, InstantCamera.MINI90).title
            RecordingMedium.SD -> enumOr(setup.model, DigitalCamera.GR3).shortTitle
        }
        return model + " · " + look
    }
    internal fun saveQuickSetup(index: Int, name: String) {
        if (!libraryReady || busy) return
        quickSetups.save(index, QuickSetup(name, medium, when (medium) {
            RecordingMedium.FILM -> shutter.name; RecordingMedium.INSTANT -> instantCamera.name; RecordingMedium.SD -> digitalCamera.name
        }, activeFilm.key, mapOf("iso" to filmIso.toString(), "strength" to digitalStrength.toString(), "grain" to digitalGrain.toString(), "instantGrain" to instantGrain.toString(), "filmGrain" to filmGrainAmount.toString(), "lab" to lab.encode(),
            "shutter" to shutter.name, "dial" to dial.name, "finder" to finder.name, "advance" to advance.name,
            "brandLocked" to brandLocked.toString(), "metering" to meteringMode.name, "imprint" to imprintStyle.name,
            "imprintTime" to imprintTime.toString(), "imprintBrightness" to imprintBrightness.toString(),
            "imprintX" to imprintOffsetX.toString(), "imprintY" to imprintOffsetY.toString(),
            "ev" to exposureBias.toString(), "automatic" to autoAdvance.toString(), "printStock" to printStock.name, "horizon" to horizonEnabled.toString(),
            "front" to frontCamera.toString(), "haptics" to haptics.toString(),
            "hapticStrength" to hapticStrength.toString(), "motion" to motionEnabled.toString())))
        notice = "配置已保存"
    }
    internal fun loadQuickSetup(index: Int) {
        val setup = quickSetups.slots.getOrNull(index) ?: return
        if (!libraryReady || busy) return
        val chosen = (catalog + looks.map(LutPreset::film)).firstOrNull { it.key == library.resolveKey(setup.filmKey) }
        if (chosen == null || metadata(chosen)?.needsAdapter == true) { notice = "配置中的滤镜不可用，请重新保存"; return }
        val fields = setup.settings
        fun number(key: String, fallback: Float) = fields[key]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: fallback
        fun flag(key: String, fallback: Boolean) = fields[key]?.toBooleanStrictOrNull() ?: fallback
        shutter = enumOr(fields["shutter"], shutter)
        dial = enumOr(fields["dial"], dial)
        brandLocked = flag("brandLocked", brandLocked)
        independentFinder = enumOr(fields["finder"], finder)
        independentAdvance = enumOr(fields["advance"], advance)
        val previousAdvanceMode = autoAdvance
        autoAdvance = flag("automatic", autoAdvance)
        enterCamera(setup.medium, model = if (setup.medium == RecordingMedium.SD) enumOr(setup.model, DigitalCamera.GR3) else null,
            filmBody = if (setup.medium == RecordingMedium.FILM) enumOr(setup.model, Shutter.FM2) else null,
            instantModel = if (setup.medium == RecordingMedium.INSTANT) enumOr(setup.model, InstantCamera.MINI90) else null)
        when (setup.medium) {
            RecordingMedium.FILM -> roll = if (roll.film.key == chosen.key) {
                if (previousAdvanceMode != autoAdvance) roll.switchAdvanceMode(autoAdvance) else roll.forAdvanceMode(autoAdvance)
            } else Roll(chosen).forAdvanceMode(autoAdvance)
            RecordingMedium.INSTANT -> { if (instantFilm.key != chosen.key) instantFrames = 0; instantFilm = chosen }
            RecordingMedium.SD -> digitalFilm = chosen
        }
        if (medium == RecordingMedium.INSTANT) choosePrintStock(enumOr(fields["printStock"], printStock))
        filmIso = number("iso", chosen.iso.toFloat()).toInt().coerceIn(25, 3200)
        digitalStrength = number("strength", digitalStrength).coerceIn(0f, 1f)
        instantGrain = number("instantGrain", .45f).coerceIn(0f,2f)
        digitalGrain = number("grain", digitalGrain).coerceIn(0f, 1f)
        lab = LabFinish.decode(fields["lab"])
        filmGrainAmount = number("filmGrain",filmGrainAmount).coerceIn(0f,2f)
        meteringMode = enumOr(fields["metering"], meteringMode)
        imprintStyle = enumOr(fields["imprint"], imprintStyle)
        imprintTime = flag("imprintTime", imprintTime)
        imprintBrightness = normalizedImprintBrightness(number("imprintBrightness", imprintBrightness))
        imprintOffsetX = normalizedImprintOffset(number("imprintX", imprintOffsetX))
        imprintOffsetY = normalizedImprintOffset(number("imprintY", imprintOffsetY))
        storeExposureBias(normalizedExposureBias(number("ev", 0f)))
        horizonEnabled = flag("horizon", horizonEnabled)
        if (horizonEnabled) horizonSensor.start() else horizonSensor.stop()
        haptics = flag("haptics", haptics)
        hapticStrength = number("hapticStrength", hapticStrength).coerceIn(.35f, 1f); feedback.intensity = hapticStrength
        motionEnabled = flag("motion", motionEnabled)
        if (motionEnabled) motion.start() else { motion.stop(); shaky = false }
        val front = flag("front", false)
        if (pipeline?.setFrontCamera(front) == true) frontCamera = front
        preferences.edit().putString("shutter", shutter.name).putString("dial", dial.name).putBoolean("brandLocked", brandLocked)
            .putString("finder", finder.name).putString("advance", advance.name).putBoolean("autoAdvance", autoAdvance)
            .putFloat("instantGrain", instantGrain)
            .putFloat("digitalStrength", digitalStrength).putFloat("digitalGrain", digitalGrain)
            .putString("labFinish", lab.encode())
            .putFloat("filmGrainAmount",filmGrainAmount)
            .putString("digitalLook-${digitalCamera.name}", digitalFilm?.key).putString("instantFilm", instantFilm.key)
            .putString("instantLook-${instantCamera.name}", instantFilm.key).putInt("instantFrames", instantFrames)
            .putString("meteringMode", meteringMode.name).putString("imprintStyle", imprintStyle.name)
            .putBoolean("imprintTime", imprintTime).putFloat("imprintBrightness", imprintBrightness)
            .putFloat("imprintOffsetX", imprintOffsetX).putFloat("imprintOffsetY", imprintOffsetY)
            .putBoolean("horizonEnabled", horizonEnabled)
            .putBoolean("haptics", haptics).putFloat("hapticStrength", hapticStrength).putBoolean("motion", motionEnabled).apply()
        storeRoll(); pipeline?.setMetering(meteringMode, null); previewFilm()
        notice = null
    }

    fun enterCamera(value: RecordingMedium, model: DigitalCamera? = null, filmBody: Shutter? = null, instantModel: InstantCamera? = null) {
        if (!libraryReady || busy) return
        medium = value
        preview.scaleType = if (value == RecordingMedium.INSTANT) PreviewView.ScaleType.FILL_CENTER else PreviewView.ScaleType.FIT_CENTER
        if (instantModel != null) chooseInstantCamera(instantModel)
        if (model != null) { digitalCamera = model; preferences.edit().putString("digitalCamera", model.name).apply(); restoreDigitalLook() }
        filmBody?.let(::chooseShutter)
        entered = true
        picker = null
        digitalPicker = false
        notice = null
        if (permitted) connect() else permission()
    }

    fun returnToMedia() {
        if (busy) return
        if (movie.enabled) changeMovieMode(false)
        picker = null
        digitalPicker = false
        entered = false
        pipeline?.close()
        pipeline = null
        camera = CameraState()
    }

    fun chooseInstantCamera(model: InstantCamera) {
        if (!libraryReady || busy) return
        instantCamera = model
        val key = library.resolveKey(preferences.getString("instantLook-${model.name}", null))
        val candidates = catalog.filter { it.type.contains("即显") } + looks.filter { it.medium == RecordingMedium.INSTANT && !it.needsAdapter }.map { it.film }
        instantFilm = candidates.firstOrNull { it.key == key } ?: candidates.firstOrNull { it.key == model.defaultLook } ?: candidates.first()
        preferences.edit().putString("instantCamera", model.name).putString("instantFilm", instantFilm.key).apply()
        previewFilm()
    }
    fun stepInstantLook(direction: Int) {
        if (!libraryReady || busy || medium != RecordingMedium.INSTANT || picker != null || direction == 0) return
        val available = films.filter { metadata(it)?.needsAdapter != true }
        if (available.size < 2) return
        val index = available.indexOfFirst { it.key == instantFilm.key }.coerceAtLeast(0)
        val next = available[Math.floorMod(index + if (direction > 0) 1 else -1, available.size)]
        inspectFilm(next); load()
        feedback.detent(dial, haptics, audio)
    }
    private fun restoreDigitalLook() {
        val old = library.resolveKey(preferences.getString("digitalLook-${digitalCamera.name}", null))
        digitalFilm = recommendedDigitalLook(looks, digitalCamera, old)?.film
    }

    fun showDigitalPicker(value: Boolean) { if (!busy) digitalPicker = value }
    fun chooseDigitalLook(value: LutPreset) {
        if (busy) return
        if (value.needsAdapter) { inputHelp = value; return }
        digitalFilm = value.film
        preferences.edit().putString("digitalLook-${digitalCamera.name}", value.film.key).apply()
        previewFilm()
    }
    fun changeDigitalStrength(value: Float) {
        if (busy) return
        digitalStrength = value.coerceIn(0f, 1f)
        preferences.edit().putFloat("digitalStrength", digitalStrength).apply()
        previewFilm()
    }
    fun changeDigitalGrain(value: Float) {
        if (busy) return
        digitalGrain = value.coerceIn(0f, 1f)
        preferences.edit().putFloat("digitalGrain", digitalGrain).apply()
        previewFilm()
    }
    fun pickLuts() { if (!importing && !busy) lutDocuments.launch(arrayOf("*/*")) }
    fun pickLutFolder() { if (!importing && !busy) lutFolder.launch(null) }
    fun clearImportReport() { importReport = null; importError = null }
    private fun importUris(uris: List<Uri>, tree: Boolean) {
        if (importing) return
        importing = true
        importReport = null
        importError = null
        val fallback = medium
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { library.importDocuments(uris, fallback, tree) } }
            looks = library.presets()
            importing = false
            result.onSuccess { importReport = it }.onFailure { importError = text("导入已中断，已完成的文件已保留。") + "\n" + (it.message ?: text("导入失败")) }
        }
    }

    var albumOpen by mutableStateOf(false)
        private set
    var albumStart by mutableStateOf<Uri?>(null)
        private set
    fun openInstantLast() { albumStart = instantSaved?.uri; albumOpen = true }
    fun openLast() { albumStart = saved?.uri; albumOpen = true }
    fun closeAlbum() { albumOpen = false; albumStart = null }
    fun photosDeleted(uris: Set<Uri>) {
        if (movie.last in uris) movie.last = null
        if (saved?.uri in uris) saved = null
        if (instantSaved?.uri in uris) instantSaved = null
        if (albumStart in uris) albumStart = null
    }
    fun openSource(film: Film) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(filmSource(film)))) }
    }
    fun openUrl(url: String) { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    fun copyDiagnostics() {
        val report = cameraFullReport(this, camera, compatibleZoom)
        getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Curtayn camera diagnostics", report))
        Toast.makeText(this, text("诊断已复制"), Toast.LENGTH_SHORT).show()
    }
    fun copyLensResult() {
        getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText(
            "Curtayn lens result", cameraShortReport(camera, packageName)))
        Toast.makeText(this, text("检测结果已复制"), Toast.LENGTH_SHORT).show()
    }
    fun shareLensReport() {
        runCatching { startActivity(Intent.createChooser(cameraReportShareIntent(cameraFullReport(this, camera, compatibleZoom)), text("分享镜头报告"))) }
            .onFailure { Toast.makeText(this, text("无法分享，请复制诊断"), Toast.LENGTH_SHORT).show() }
    }
    private fun storeRoll() {
        preferences.edit().putString("film", roll.film.key).putInt("frames", roll.frames).putInt("grainIso", filmIso)
            .putBoolean("armed", roll.phase == Phase.ARMED).apply()
    }
    private inline fun <reified T : Enum<T>> enumOr(value: String?, fallback: T) = enumValues<T>().firstOrNull { it.name == value } ?: fallback
}
