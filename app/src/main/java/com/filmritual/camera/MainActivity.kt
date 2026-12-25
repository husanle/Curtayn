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
    internal var hardwareShutterBlocked = true
    private val volumeShutter by lazy { VolumeShutter({ permitted && libraryReady && !hardwareShutterBlocked && !albumOpen && window.decorView.hasWindowFocus() },
        { if (movie.enabled) camera.ready || movie.busy else roll.phase == Phase.ARMED && camera.ready && !importingCubes && !deleteCubeBusy && picker == null && cubeInputHelp == null },
        { if (!movie.enabled) preFocus() }, { shoot() }) }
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
    }
    internal fun selectMovieLook(film: Film) = movie.select(film, pipeline)
    internal fun developMovie(value: FilmRender) = movie.update(value, pipeline)
    internal fun recordMovie() = movie.toggle(pipeline)
    internal fun openClips() { if (!movie.busy) { albumStart = movie.last; albumOpen = true } }

    private lateinit var feedback: Feedback
    private lateinit var motion: MotionHint
    private lateinit var horizonSensor: HorizonSensor
    var autoAdvance by mutableStateOf(true)
        private set
    var horizonEnabled by mutableStateOf(true)
        private set
    internal var horizon by mutableStateOf<HorizonReading?>(null)
        private set
    var cubesToDelete by mutableStateOf(emptyList<Film>())
        private set
    val cubeToDelete get() = cubesToDelete.firstOrNull()
    var lutManagerOpen by mutableStateOf(false)
        private set
    fun showLutManager(open: Boolean) { if (!deleteCubeBusy) lutManagerOpen = open }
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
    var exposureBias by mutableStateOf(0f)
        private set
    var meteringMode by mutableStateOf(MeteringMode.WEIGHTED)
        private set
    var imprintStyle by mutableStateOf(ImprintStyle.OFF)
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
    var saved by mutableStateOf<SavedFrame?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var flash by mutableStateOf(0)
        private set
    var picker by mutableStateOf<Film?>(null)
        private set
    var films by mutableStateOf(Film.originals)
        private set
    private var catalog: List<Film> = Film.originals
    private val cubeLibrary by lazy { CustomCubeLibrary(this) }
    var libraryReady by mutableStateOf(false)
        private set
    var importingCubes by mutableStateOf(false)
        private set
    var cubeImportReport by mutableStateOf<CubeImportReport?>(null)
        private set
    var cubeStrength by mutableStateOf(1f)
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
    var cubeGrain by mutableStateOf(0f)
        private set
    fun cubeInput(film: Film) = cubeLibrary.find(film)?.input
    var cubeInputHelp by mutableStateOf<Film?>(null)
        private set
    fun dismissCubeInputHelp() { cubeInputHelp = null }
    var tiles by mutableStateOf<Map<String, Bitmap>>(emptyMap())
        private set
    private val cubePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) importCubeFiles(uris)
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
        cubeStrength = preferences.getFloat("cubeStrength", 1f).coerceIn(0f, 1f)
        cubeGrain = preferences.getFloat("cubeGrain", 0f).coerceIn(0f, 1f)
        lab = LabFinish.decode(preferences.getString("labFinish", null))
        filmGrainAmount = preferences.getFloat("filmGrainAmount",1f).takeIf(Float::isFinite)?.coerceIn(0f,2f) ?: 1f
        feedback.intensity = hapticStrength
        audio = preferences.getBoolean("audio", true)
        motionEnabled = preferences.getBoolean("motion", true)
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
                    runCatching { InstantPaperRenderer.load(assets) }
                        .onFailure { android.util.Log.w("Curtayn", "Using plain paper", it) }
                    val catalog = assets.open("films/catalog.tsv").reader().use(Film::readCatalog)
                    Triple(catalog, cubeLibrary.load().map(CustomCube::film),
                        Film.originals.map(Film::key).zip(atlas("materials/film-atlas.png")).toMap())
                }
            }
            loaded.onSuccess { (loadedCatalog, customs, filmTiles) ->
                catalog = loadedCatalog
                films = catalog + customs
                val oldKey = preferences.getString("film", null)
                val film = films.firstOrNull { it.key == oldKey && cubeInput(it)?.needsAdapter != true } ?: when (oldKey) {
                    "KODACHROME" -> Film.KODACHROME
                    "DELTA100" -> Film.DELTA100
                    "DELTA3200" -> Film.DELTA3200
                    else -> Film.EKTAR
                }
                roll = Roll(film, preferences.getInt("frames", 0), if (preferences.getBoolean("armed", false)) Phase.ARMED else Phase.NEEDS_WIND).forAdvanceMode(autoAdvance)
                filmIso = preferences.getInt("grainIso", film.iso).coerceIn(25, 3200)
                libraryReady = true
                tiles = filmTiles
                connect()
            }
                .onFailure { notice = "胶卷资料读取失败：" + (it.message ?: "未知错误") }
        }
        if (!permitted && !preferences.getBoolean("asked", false)) permission()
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
        if (!libraryReady || !permitted || pipeline != null) return
        pipeline = CameraPipeline(this, this, preview, cubeLibrary::cube) { update ->
            camera = update
            if (update.exposureRange.supported) {
                val bounded = update.exposureRange.quantize(exposureBias)
                if (kotlin.math.abs(bounded-exposureBias) > .0001f) storeExposureBias(bounded)
            }
        }.also { cameraPipeline ->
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
    override fun onPause() {
        movie.stop(); volumeShutter.reset(); feedbackPreview?.cancel(); motion.stop(); horizonSensor.stop(); super.onPause() }
    override fun onDestroy() { pipeline?.close(); feedback.close(); super.onDestroy() }

    fun chooseLens(equivalent: Int) {
        if (exposureControlBusy) return
        if (camera.ready && camera.current == equivalent && camera.framingMm == null) return
        meteringSpot = null
        notice = null
        pipeline?.switchTo(equivalent)
        pipeline?.setMetering(meteringMode, null)
    }

    fun chooseFraming(mm: Int) {
        if (exposureControlBusy || camera.frontCamera) return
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
        if (exposureControlBusy || !camera.ready || !camera.exposureRange.supported) return
        val next = camera.exposureRange.quantize(value)
        if (kotlin.math.abs(next-exposureBias) < .0001f) return
        storeExposureBias(next)
        feedback.exposureDetent(exposureDesign.pitch,haptics,audio)
    }

    fun chooseMetering(mode: MeteringMode) {
        if (roll.phase == Phase.CAPTURING || mode == meteringMode) return
        meteringMode = mode
        preferences.edit().putString("meteringMode", mode.name).apply()
        pipeline?.setMetering(mode, meteringSpot.takeIf { mode == MeteringMode.SPOT })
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
        if (roll.phase == Phase.CAPTURING) return
        compatibleZoom = value
        meteringSpot = null
        preferences.edit().putBoolean("compatibleZoom", value).apply()
        pipeline?.setCompatibleZoom(value)
    }

    fun returnToPrimary() { if (roll.phase != Phase.CAPTURING && !deleteCubeBusy && !importingCubes) pipeline?.returnToPrimary() }

    fun rescanLenses() {
        if (roll.phase == Phase.CAPTURING || importingCubes || deleteCubeBusy) return
        meteringSpot = null
        pipeline?.rescanLenses()
    }

    fun focus(x: Float, y: Float) {
        if (!camera.ready || roll.phase == Phase.CAPTURING || preview.width <= 0 || preview.height <= 0) return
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
    fun hearShutter() { confirmMediaVolume(); feedback.exposed(shutter, haptics, true) }
    fun hearAdvance() {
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
    fun hearDial() { confirmMediaVolume(); feedback.detent(dial, haptics, true) }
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
    internal val canAdjustIso get() = !exposureControlBusy && picker == null && libraryReady
    internal val rollGrainAmount get() = if (roll.film.isCustomCube) cubeGrain else filmGrainAmount
    fun chooseIso(value: Int) {
        if (!canAdjustIso || value == filmIso || (value !in isoStops && value != roll.film.iso)) return
        filmIso = value
        val edit = preferences.edit().putInt("grainIso", value)
        // Leave imported LUTs clean until the user actually turns ISO. Respect explicit zero.
        if (roll.film.isCustomCube && cubeGrain == 0f && !preferences.contains("cubeGrain")) {
            cubeGrain = 1f
            edit.putFloat("cubeGrain", cubeGrain)
        }
        edit.apply()
        previewFilm()
        feedback.detent(dial, haptics, audio)
    }
    fun stepIso(direction: Int) = adjacentIso(filmIso, direction)?.let(::chooseIso)
    fun windTick() {
        if (picker == null && camera.ready && roll.phase == Phase.NEEDS_WIND) feedback.ratchet(advance, haptics, audio)
    }
    fun toggleAudio(value: Boolean) { audio = value; preferences.edit().putBoolean("audio", value).apply() }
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

    internal fun captureFrame(): FrameType = importFrame(roll.film)

    internal fun importFrame(film: Film): FrameType {
        return automaticFrame(filmEdges, film.type.contains("即显"), film.type.contains("数码"))
    }
    fun toggleHaptic(value: Boolean) { haptics = value; preferences.edit().putBoolean("haptics", value).apply() }
    fun toggleMotion(value: Boolean) {
        motionEnabled = value
        if (value) motion.start() else motion.stop()
        preferences.edit().putBoolean("motion", value).apply()
    }

    fun inspectFilm(film: Film) {
        if (!libraryReady || roll.phase == Phase.CAPTURING || deleteCubeBusy) return
        if (cubeInput(film)?.needsAdapter == true) { cubeInputHelp = film; return }
        picker = film
        previewFilm()
    }
    internal val labGrainLimit get() = if ((picker ?: roll.film).isCustomCube) 1f else 2f
    internal fun adjustLabGrain(value: Float) {
        if ((picker ?: roll.film).isCustomCube) changeCubeGrain(value) else changeFilmGrainAmount(value)
    }

    internal fun currentRender(): FilmRender {
        val selected = picker ?: roll.film
        val look = FilmRender(selected, if (selected == roll.film) filmIso else selected.iso,
            if (selected.isCustomCube) cubeStrength else 1f, if (selected.isCustomCube) cubeGrain else filmGrainAmount)
        return look.copy(finish = lab, grainSeed = frameSeed, edgeStyle = edgeStyle, instantFrame = selected.type.contains("即显"))
    }
    internal fun importRenderer() = LutRenderer(cubeLibrary::cube, { _, _ -> }, {})
    internal fun importLooks(): List<Film> = lookArrangement.sort(
        films.filterNot { cubeInput(it)?.needsAdapter == true }, Film::key)
    internal fun photosDeleted(uris: Set<Uri>) {
        if (movie.last in uris) movie.last = null
        if (saved?.uri in uris) saved = null
        if (albumStart in uris) albumStart = null
    }
    private fun previewFilm() { pipeline?.setFilm(movie.look ?: currentRender()) }
    fun changeFilmGrainAmount(value: Float) {
        if(roll.phase==Phase.CAPTURING || !value.isFinite())return
        filmGrainAmount=value.coerceIn(0f,2f)
        preferences.edit().putFloat("filmGrainAmount",filmGrainAmount).apply();previewFilm()
    }
    fun pickCubes() {
        if (!libraryReady || importingCubes || roll.phase == Phase.CAPTURING) return
        runCatching { cubePicker.launch(arrayOf("*/*")) }.onFailure {
            cubeImportReport = CubeImportReport(emptyList(), 0, 0, listOf("无法打开系统文件选择器"))
        }
    }
    fun importCubeFiles(uris: List<Uri>) {
        if (!libraryReady || importingCubes || roll.phase == Phase.CAPTURING || uris.isEmpty()) return
        importingCubes = true
        lifecycleScope.launch {
            try {
                val report = withContext(Dispatchers.IO) { cubeLibrary.importFiles(uris) }
                films = catalog + cubeLibrary.presets().map(CustomCube::film)
                cubeImportReport = report
                if (picker != null && roll.phase != Phase.CAPTURING) {
                    report.added.firstNotNullOfOrNull { key -> films.firstOrNull { it.key == key && cubeInput(it)?.needsAdapter != true } }
                        ?.let(::inspectFilm)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) {
                films = catalog + cubeLibrary.presets().map(CustomCube::film)
                cubeImportReport = CubeImportReport(emptyList(), 0, 0, listOf(error.message ?: "导入失败"))
            } finally { importingCubes = false }
        }
    }
    fun dismissCubeImport() { cubeImportReport = null }
    fun changeCubeStrength(value: Float) {
        if (!value.isFinite() || roll.phase == Phase.CAPTURING) return
        cubeStrength = value.coerceIn(0f, 1f)
        preferences.edit().putFloat("cubeStrength", cubeStrength).apply()
        previewFilm()
    }
    fun changeCubeGrain(value: Float) {
        if (!value.isFinite() || roll.phase == Phase.CAPTURING) return
        cubeGrain = value.coerceIn(0f, 1f)
        preferences.edit().putFloat("cubeGrain", cubeGrain).apply()
        previewFilm()
    }
    fun cancelPicker() { picker = null; previewFilm() }
    fun load() {
        val selected = picker ?: return
        if (deleteCubeBusy || roll.phase == Phase.CAPTURING || cubeInput(selected)?.needsAdapter == true) return
        if (selected != roll.film) {
            roll = Roll(selected).forAdvanceMode(autoAdvance)
            filmIso = selected.iso
            storeRoll()
        }
        cancelPicker()
        notice = null
    }
    fun toggleAutoAdvance(value: Boolean) {
        if (!libraryReady || roll.phase == Phase.CAPTURING || deleteCubeBusy) return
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
    fun requestCubeDelete(film: Film) = requestCubeDeletes(listOf(film))
    fun requestCubeDeletes(selected: List<Film>) {
        if (deleteCubeBusy || importingCubes || roll.phase == Phase.CAPTURING) return
        cubesToDelete = selected.distinctBy(Film::key).filter { cubeLibrary.find(it) != null }
    }
    fun cancelCubeDelete() { if (!deleteCubeBusy) cubesToDelete = emptyList() }
    fun confirmCubeDelete() {
        val selected = cubesToDelete
        if (selected.isEmpty() || deleteCubeBusy || importingCubes || roll.phase == Phase.CAPTURING) return
        deleteCubeBusy = true
        lifecycleScope.launch {
            try {
                val deleted = withContext(Dispatchers.IO) {
                    selected.mapNotNull { film ->
                        film.key.takeIf { runCatching { cubeLibrary.delete(it) }.getOrDefault(false) }
                    }.toSet()
                }
                if (deleted.isNotEmpty()) {
                    films = catalog + cubeLibrary.presets().map(CustomCube::film)
                    if (roll.film.key in deleted) {
                        roll = Roll(catalog.firstOrNull { it.key == Film.EKTAR.key } ?: Film.EKTAR).forAdvanceMode(autoAdvance)
                        filmIso = roll.film.iso
                        storeRoll()
                    }
                    if (picker?.key in deleted) picker = roll.film
                    if (cubeInputHelp?.key in deleted) cubeInputHelp = null
                    previewFilm()
                }
                notice = if (deleted.size == selected.size) "CUBE 已删除" else "部分 CUBE 未能删除，请重试"
            } finally {
                deleteCubeBusy = false
                cubesToDelete = emptyList()
            }
        }
    }
    fun wind() {
        if (picker != null || roll.phase != Phase.NEEDS_WIND || !camera.ready) return
        roll = roll.wind()
        storeRoll()
        feedback.wind(advance, haptics, audio)
        notice = null
    }
    fun shoot() {
        if (movie.enabled) { recordMovie(); return }
        if (deleteCubeBusy || importingCubes || picker != null || !camera.ready || roll.phase != Phase.ARMED) return
        roll = roll.press()
        val style = shutter
        val useHaptics = haptics
        val useAudio = audio
        notice = null
        val edge = if (captureFrame() == FrameType.FILM) FilmEdge(roll.film, roll.frames + 1, edgeStyle) else null
        val imprint = imprintStyle.takeIf { it != ImprintStyle.OFF }?.let { DateImprint(it, imprintTime, Instant.now(), ZoneId.systemDefault(), imprintBrightness, imprintOffsetX, imprintOffsetY) }
        val render = currentRender()
        val accepted = pipeline?.shoot(render, edge, imprint, {
            flash++
            feedback.exposed(style, useHaptics, useAudio)
        }, { result ->
            roll = roll.complete(result.isSuccess, autoAdvance)
            storeRoll()
            if (result.isSuccess && autoAdvance) feedback.wind(advance, haptics, audio)
            result.onSuccess {
                lookArrangement.used(render.film.key)
                saved = it
                frameSeed = LabFinish.freshSeed()
                previewFilm()
                notice = "${it.width} × ${it.height}"
            }.onFailure { error -> notice = when(error){is MaximumResolutionException -> "该镜头未返回最高分辨率，请重试";is HighResolutionCaptureException, is LensMismatch -> error.message;else -> "保存失败，可重拍"} }
        }) ?: false
        if (!accepted) roll = roll.complete(false)
    }

    var albumOpen by mutableStateOf(false)
        private set
    var albumStart by mutableStateOf<Uri?>(null)
        private set
    fun openLast() { albumStart = saved?.uri; albumOpen = true }
    fun closeAlbum() { albumOpen = false; albumStart = null }
    fun openSource(film: Film) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(film.source))) }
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
