package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ColorSpace
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.opengl.EGL14.*
import android.opengl.EGLSurface
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import java.nio.ByteBuffer
import java.util.concurrent.Executor
import kotlinx.coroutines.ensureActive
import kotlin.random.Random
import java.io.File
import android.graphics.RectF
import android.graphics.Canvas
import kotlin.math.floor
import kotlin.math.ceil

class LutRenderer(private val cubes: (Film) -> Cube, private val onError: (Int, Throwable) -> Unit, private val onFrame: (Int) -> Unit) {
    private val worker = HandlerThread("film-color").apply { start() }
    private val handler = Handler(worker.looper)
    private val executor = Executor { handler.post(it) }
    private val outputs = linkedMapOf<SurfaceOutput, Pair<Int, EGLSurface>>()
    private val textures = linkedMapOf<Film, Int>()
    private val inputMatrix = FloatArray(16)
    private val outputMatrix = FloatArray(16)
    private val identity = FloatArray(16).apply { android.opengl.Matrix.setIdentityM(this, 0) }
    private var gpu: Gpu? = null
    private var activeInput: SurfaceTexture? = null
    private var inputCount = 0
    private var closing = false
    @Volatile var film = FilmRender(Film.EKTAR, Film.EKTAR.iso)
    @Volatile internal var previewFraction = 1.0
    private val labUniforms = LabUniforms()
    private var grainSeed = Random.nextInt(1,Int.MAX_VALUE)
    @Volatile internal var onLuminance: ((Int, MeteringGrid) -> Unit)? = null
    private var meteredAt = 0L
    private var meterReadbackFailed = false
    private var meterInterval = 450L

    internal fun requestMeteringSample(mode: MeteringMode) {
        handler.post {
            meteredAt = 0L
            meterInterval = if (mode == MeteringMode.SPOT) 250L else 450L
        }
    }

    fun effect(session: Int, movie: Boolean = false): CameraEffect {
        val processor = object : SurfaceProcessor {
            override fun onInputSurface(request: SurfaceRequest) = input(request, session, movie)
            override fun onOutputSurface(output: SurfaceOutput) = output(output, session)
        }
        val targets = if (movie) CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE else CameraEffect.PREVIEW
        return object : CameraEffect(targets, executor, processor, { onError(session, it) }) {}
    }

    private fun input(request: SurfaceRequest, session: Int, movie: Boolean) {
        try {
            check(!closing)
            val current = gpu ?: Gpu().also { gpu = it }
            current.use(current.buffer)
            val oes = texture(GL_TEXTURE_EXTERNAL_OES)
            val input = SurfaceTexture(oes)
            val surface = Surface(input)
            input.setDefaultBufferSize(request.resolution.width, request.resolution.height)
            activeInput = input
            inputCount++
            input.setOnFrameAvailableListener({ source ->
                try {
                    current.use(current.buffer)
                    source.updateTexImage()
                    if (source === activeInput && !closing) {
                        source.getTransformMatrix(inputMatrix)
                        val selected = film
                        for ((output, binding) in outputs) {
                            if (binding.first != session) continue
                            val target = binding.second
                            output.updateTransformMatrix(outputMatrix, inputMatrix)
                            val fraction = previewFraction.toFloat()
                            if (fraction < 1f) {
                                val offset = (1f - fraction) * .5f
                                android.opengl.Matrix.translateM(outputMatrix, 0, offset, offset, 0f)
                                android.opengl.Matrix.scaleM(outputMatrix, 0, fraction, fraction, 1f)
                            }
                            current.use(target)
                            glViewport(0, 0, output.size.width, output.size.height)
                            draw(current, current.previewProgram, GL_TEXTURE_EXTERNAL_OES, oes, outputMatrix, selected,
                                minOf(output.size.width, output.size.height), seed=selected.grainSeed ?: grainSeed,
                                field=if (selected.finish.active || selected.movieEdges)
                                    LabSpace.preview(output.size.width, output.size.height) else null,
                                movieTick = if (movie) (source.timestamp / 41_666_667L).toInt() else 0)
                            if ((output.targets and CameraEffect.VIDEO_CAPTURE) != 0) {
                                android.opengl.EGLExt.eglPresentationTimeANDROID(current.display, target, source.timestamp)
                            }
                            check(eglSwapBuffers(current.display, target)) { "取景输出中断" }
                            onFrame(session)
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (onLuminance != null && !meterReadbackFailed && now - meteredAt >= meterInterval) {
                                meteredAt = now
                                val sampled = runCatching { sampleLuminance(current, oes, outputMatrix, selected, now) }
                                sampled.onSuccess { onLuminance?.invoke(session, it) }.onFailure {
                                    meterReadbackFailed = true
                                    glBindFramebuffer(GL_FRAMEBUFFER, 0)
                                    for (attempt in 0 until 8) { if (glGetError() == GL_NO_ERROR) break }
                                }
                            }
                        }
                    }
                } catch (error: Exception) {
                    source.setOnFrameAvailableListener(null)
                    onError(session, error)
                }
            }, handler)
            request.provideSurface(surface, executor) {
                if (input === activeInput) activeInput = null
                current.use(current.buffer)
                input.setOnFrameAvailableListener(null)
                surface.release()
                input.release()
                deleteTextures(oes)
                inputCount--
                finishClose()
            }
        } catch (error: Exception) {
            request.willNotProvideSurface()
            onError(session, error)
        }
    }

    private fun sampleLuminance(current: Gpu, input: Int, matrix: FloatArray, selected: FilmRender, now: Long): MeteringGrid {
        current.use(current.buffer)
        val readback = current.meterReadback ?: MeterReadback().also { current.meterReadback = it }
        try {
            glBindFramebuffer(GL_FRAMEBUFFER, readback.framebuffer)
            glViewport(0, 0, 32, 32)
            draw(current, current.previewProgram, GL_TEXTURE_EXTERNAL_OES, input, matrix, selected, 32, raw = true)
            readback.bytes.clear()
            glReadPixels(0, 0, 32, 32, GL_RGBA, GL_UNSIGNED_BYTE, readback.bytes)
            check(glGetError() == GL_NO_ERROR)
            val values = FloatArray(32 * 32) { index ->
                // OpenGL reads bottom-up; metering points use the displayed top-left origin.
                val offset = ((31 - index / 32) * 32 + index % 32) * 4
                val r = linearChannel(readback.bytes.get(offset).toInt() and 255)
                val g = linearChannel(readback.bytes.get(offset + 1).toInt() and 255)
                val b = linearChannel(readback.bytes.get(offset + 2).toInt() and 255)
                .2126f * r + .7152f * g + .0722f * b
            }
            return MeteringGrid(32, values, now)
        } finally { glBindFramebuffer(GL_FRAMEBUFFER, 0) }
    }

    private class MeterReadback {
        val bytes: ByteBuffer = ByteBuffer.allocateDirect(32 * 32 * 4)
        private val target = texture(GL_TEXTURE_2D).also {
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 32, 32, 0, GL_RGBA, GL_UNSIGNED_BYTE, null)
        }
        val framebuffer = IntArray(1).also { glGenFramebuffers(1, it, 0) }[0]
        init {
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0)
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE)
        }
    }

    private fun output(output: SurfaceOutput, session: Int) {
        if (closing) { output.close(); return }
        try {
            val current = gpu ?: Gpu().also { gpu = it }
            val surface = output.getSurface(executor) { remove(output); finishClose() }
            val eglSurface = eglCreateWindowSurface(current.display, current.config, surface, intArrayOf(EGL_NONE), 0)
            check(eglSurface != EGL_NO_SURFACE)
            outputs[output] = session to eglSurface
        } catch (error: Exception) {
            output.close()
            onError(session, error)
        }
    }

    fun render(jpeg: ByteArray, rotation: Int, selected: FilmRender, edge: FilmEdge?, imprint: DateImprint?, callback: (Result<Bitmap>) -> Unit) {
        executor.execute { callback(runCatching { renderJpeg(jpeg, rotation, selected, edge, imprint) }) }
    }

    internal fun renderToFile(jpeg: ByteArray, transform: PhotoTransform, selected: FilmRender, edge: FilmEdge?,
        imprint: DateImprint?, output: File, fraction: Double = 1.0, callback: (Result<EncodedPhoto>) -> Unit) {
        executor.execute {
            val result = runCatching { renderStream(jpeg, transform, selected, edge, imprint, output, fraction) }
            if(result.isSuccess && selected.grainSeed==null)grainSeed=(grainSeed+1).and(Int.MAX_VALUE)
            if (result.isFailure) output.delete()
            callback(result)
        }
    }

    internal fun renderImport(open: () -> PhotoPixels, look: FilmRender, edge: FilmEdge?, output: File,
        callback: (Result<EncodedPhoto>) -> Unit) {
        val posted = handler.post {
            val result = runCatching {
                check(!closing)
                open().use { renderPixels(it, it.transform, look, edge, null, output) }
            }
            if (result.isFailure) output.delete()
            callback(result)
        }
        if (!posted) callback(Result.failure(java.util.concurrent.CancellationException()))
    }

    /** Bound output storage independently of pixel count. No full-size output bitmap. */
    @Suppress("DEPRECATION")
    private fun renderStream(jpeg: ByteArray, transform: PhotoTransform, selected: FilmRender, edge: FilmEdge?,
        imprint: DateImprint?, output: File, fraction: Double): EncodedPhoto {
        val source = checkNotNull(BitmapRegionDecoder.newInstance(jpeg, 0, jpeg.size, false))
        return PhotoPixels(source, transform).use { renderPixels(it, transform, selected, edge, imprint, output, fraction) }
    }

    private fun renderPixels(decoder: PhotoPixels, transform: PhotoTransform, selected: FilmRender, edge: FilmEdge?,
        imprint: DateImprint?, output: File, fraction: Double = 1.0): EncodedPhoto {
        val current = gpu ?: Gpu().also { gpu = it }
        current.use(current.buffer)
        // Crop the oriented source once, before calculating the paper, edge and date positions.
        // Each output pixel samples one native pixel. No scaled bitmap or intermediate JPEG.
        val full = PhotoOrientation(decoder.width, decoder.height, transform.rotation)
        val window = nativeWindow(full.width, full.height, fraction)
        val strip = edge?.let { FilmStripLayout(window.width, window.height) }
        val instant = if (selected.instantFrame) InstantPrintLayout(window.width, window.height, selected.instantFormat, selected.instantRotation) else null
        val photoLeft = strip?.photoLeft ?: instant?.photoLeft ?: 0
        val photoTop = strip?.photoTop ?: instant?.photoTop ?: 0
        val outputWidth = strip?.width ?: instant?.width ?: window.width
        val outputHeight = strip?.height ?: instant?.height ?: window.height
        val photo = RectF(photoLeft.toFloat(), photoTop.toFloat(),
            (photoLeft + (instant?.photoWidth ?: window.width)).toFloat(),
            (photoTop + (instant?.photoHeight ?: window.height)).toFloat())
        val placement = transform.matrix(decoder.width, decoder.height).apply {
            postTranslate((photoLeft - window.left - (instant?.cropLeft ?: 0)).toFloat(),
                (photoTop - window.top - (instant?.cropTop ?: 0)).toFloat())
        }
        val field = LabSpace(android.graphics.Matrix(placement).apply {
            postTranslate(-photo.left, -photo.top)
        }, photo.width(), photo.height())
        val inverse = android.graphics.Matrix().also { check(placement.invert(it)) }
        val maxTexture = IntArray(1).also { glGetIntegerv(GL_MAX_TEXTURE_SIZE,it,0) }[0]
        val tile = minOf(1024,maxTexture).also { check(it>0) }
        val bytes = ByteBuffer.allocateDirect(minOf(tile,decoder.width)*minOf(tile,decoder.height)*4)
        val framebuffer = IntArray(1).also { glGenFramebuffers(1,it,0) }[0]
        glActiveTexture(GL_TEXTURE0)
        val input = texture(GL_TEXTURE_2D); val target = texture(GL_TEXTURE_2D)
        val options = BitmapFactory.Options().apply { inPreferredConfig=Bitmap.Config.ARGB_8888; inPreferredColorSpace=ColorSpace.get(ColorSpace.Named.SRGB) }
        val seed = selected.grainSeed ?: grainSeed
        val bandRows = outputBandRows(outputWidth, outputHeight)
        val band = Bitmap.createBitmap(outputWidth,bandRows,Bitmap.Config.ARGB_8888)
        try {
            StreamingJpeg(output,outputWidth,outputHeight).use { encoder ->
                for (bandTop in 0 until outputHeight step bandRows) {
                    band.eraseColor(android.graphics.Color.BLACK)
                    val rows = minOf(bandRows,outputHeight-bandTop)
                    val canvas = Canvas(band)
                    canvas.translate(0f,-bandTop.toFloat())
                    if (instant!=null) InstantPaperRenderer.draw(canvas,instant.frame,selected.instantFormat,selected.instantRotation,selected.printStock)
                    if (strip!=null) canvas.drawFilmStrip(strip,edge)
                    val area=RectF(0f,bandTop.toFloat(),outputWidth.toFloat(),(bandTop+rows).toFloat())
                    if (area.intersect(photo)) {
                        inverse.mapRect(area)
                        val left=floor(area.left).toInt().coerceIn(0,decoder.width)
                        val top=floor(area.top).toInt().coerceIn(0,decoder.height)
                        val right=ceil(area.right).toInt().coerceIn(left,decoder.width)
                        val bottom=ceil(area.bottom).toInt().coerceIn(top,decoder.height)
                        val saved=canvas.save();canvas.clipRect(photo);canvas.concat(placement)
                        for (y in top until bottom step tile) for(x in left until right step tile) {
                            val region=Rect(x,y,minOf(x+tile,right),minOf(y+tile,bottom))
                            val source=checkNotNull(decoder.decodeRegion(region,options))
                            try { glBindTexture(GL_TEXTURE_2D,input);GLUtils.texImage2D(GL_TEXTURE_2D,0,source,0) } finally {source.recycle()}
                            glBindTexture(GL_TEXTURE_2D,target)
                            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,region.width(),region.height(),0,GL_RGBA,GL_UNSIGNED_BYTE,null)
                            glBindFramebuffer(GL_FRAMEBUFFER,framebuffer)
                            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,target,0)
                            check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE)
                            glViewport(0,0,region.width(),region.height())
                            draw(current,current.stillProgram,GL_TEXTURE_2D,input,identity,selected,minOf(decoder.width,decoder.height),x,y,seed,field=field)
                            bytes.clear();glReadPixels(0,0,region.width(),region.height(),GL_RGBA,GL_UNSIGNED_BYTE,bytes)
                            check(glGetError()==GL_NO_ERROR) { "成片颜色处理失败" };bytes.rewind()
                            val result=Bitmap.createBitmap(region.width(),region.height(),Bitmap.Config.ARGB_8888)
                            try {result.copyPixelsFromBuffer(bytes);canvas.drawBitmap(result,x.toFloat(),y.toFloat(),null)}finally{result.recycle()}
                        }
                        canvas.restoreToCount(saved)
                    }
                    imprint?.let { canvas.drawFilmDateImprint(it,photo,if(instant!=null)selected.instantRotation else full.rotation) }
                    encoder.write(band,rows)
                }
                encoder.finish()
            }
        } finally {
            band.recycle();glBindFramebuffer(GL_FRAMEBUFFER,0);glDeleteFramebuffers(1,intArrayOf(framebuffer),0);deleteTextures(input,target)
        }
        return EncodedPhoto(output,outputWidth,outputHeight)
    }

    @Suppress("DEPRECATION")
    private fun renderJpeg(jpeg: ByteArray, rotation: Int, selected: FilmRender, edge: FilmEdge?, imprint: DateImprint?): Bitmap {
        val decoder = checkNotNull(BitmapRegionDecoder.newInstance(jpeg, 0, jpeg.size, false))
        try {
            return renderRegions(decoder, PhotoOrientation(decoder.width, decoder.height, rotation), selected, edge, imprint)
        } finally {
            decoder.recycle()
        }
    }

    private fun renderRegions(decoder: BitmapRegionDecoder, orientation: PhotoOrientation, selected: FilmRender, edge: FilmEdge?, imprint: DateImprint?): Bitmap {
        val current = checkNotNull(gpu)
        current.use(current.buffer)
        val width = decoder.width
        val height = decoder.height
        val seed = selected.grainSeed ?: grainSeed
        val max = IntArray(1).also { glGetIntegerv(GL_MAX_TEXTURE_SIZE, it, 0) }[0]
        val strip = edge?.let { FilmStripLayout(orientation.width, orientation.height) }
        val instant = if (selected.instantFrame) InstantPrintLayout(orientation.width, orientation.height, selected.instantFormat, selected.instantRotation) else null
        val photoLeft = strip?.photoLeft ?: instant?.photoLeft ?: 0
        val photoTop = strip?.photoTop ?: instant?.photoTop ?: 0
        val field = LabSpace(PhotoTransform(orientation.rotation).matrix(width,height).apply {
            postTranslate(-(instant?.cropLeft ?: 0).toFloat(), -(instant?.cropTop ?: 0).toFloat())
        }, (instant?.photoWidth ?: orientation.width).toFloat(), (instant?.photoHeight ?: orientation.height).toFloat())
        val tileSize = minOf(1024, max)
        check(tileSize > 0)
        val bytes = ByteBuffer.allocateDirect(minOf(tileSize, width) * minOf(tileSize, height) * 4)
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
        val final = Bitmap.createBitmap(strip?.width ?: instant?.width ?: orientation.width,
            strip?.height ?: instant?.height ?: orientation.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = android.graphics.Canvas(final)
            if (instant != null) InstantPaperRenderer.draw(canvas, instant.frame, selected.instantFormat, selected.instantRotation, selected.printStock)
            if (strip != null) canvas.drawFilmStrip(strip, edge)
            val canvasState = canvas.beginPhotoPlacement(orientation, instant, photoLeft, photoTop)
            glActiveTexture(GL_TEXTURE0)
            val framebuffer = IntArray(1).also { glGenFramebuffers(1, it, 0) }
            val input = texture(GL_TEXTURE_2D)
            val target = texture(GL_TEXTURE_2D)
            try {
                for (top in 0 until height step tileSize) for (left in 0 until width step tileSize) {
                    val tileWidth = minOf(tileSize, width - left)
                    val tileHeight = minOf(tileSize, height - top)
                    val region = Rect(left, top, left + tileWidth, top + tileHeight)
                    val source = checkNotNull(decoder.decodeRegion(region, options))
                    try {
                        glBindTexture(GL_TEXTURE_2D, input)
                        GLUtils.texImage2D(GL_TEXTURE_2D, 0, source, 0)
                    } finally {
                        source.recycle()
                    }
                    glBindTexture(GL_TEXTURE_2D, target)
                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, tileWidth, tileHeight, 0, GL_RGBA, GL_UNSIGNED_BYTE, null)
                    glBindFramebuffer(GL_FRAMEBUFFER, framebuffer[0])
                    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0)
                    check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE)
                    glViewport(0, 0, tileWidth, tileHeight)
                    draw(current, current.stillProgram, GL_TEXTURE_2D, input, identity, selected, minOf(width, height), left, top, seed, field=field)
                    bytes.clear()
                    glReadPixels(0, 0, tileWidth, tileHeight, GL_RGBA, GL_UNSIGNED_BYTE, bytes)
                    check(glGetError() == GL_NO_ERROR) { "成片颜色处理失败" }
                    bytes.rewind()
                    val result = Bitmap.createBitmap(tileWidth, tileHeight, Bitmap.Config.ARGB_8888)
                    try {
                        result.copyPixelsFromBuffer(bytes)
                        canvas.drawBitmap(result, left.toFloat(), top.toFloat(), null)
                    } finally {
                        result.recycle()
                    }
                }
            } finally {
                glBindFramebuffer(GL_FRAMEBUFFER, 0)
                glDeleteFramebuffers(1, framebuffer, 0)
                deleteTextures(input, target)
            }
            canvas.restoreToCount(canvasState)
            imprint?.let { stamp ->
                val left = photoLeft.toFloat()
                val top = photoTop.toFloat()
                canvas.drawFilmDateImprint(stamp, android.graphics.RectF(left, top,
                    left + (instant?.photoWidth ?: orientation.width), top + (instant?.photoHeight ?: orientation.height)),
                    if (instant != null) selected.instantRotation else orientation.rotation)
            }
            return final
        } catch (error: Throwable) {
            final.recycle()
            throw error
        }
    }

    private fun draw(current: Gpu, program: Int, target: Int, image: Int, matrix: FloatArray, selected: FilmRender,
        shortSide: Int, left: Int = 0, top: Int = 0, seed: Int = 0, raw: Boolean = false, field: LabSpace? = null, movieTick: Int = 0) {
        glUseProgram(program)
        glActiveTexture(GL_TEXTURE2)
        glBindTexture(GL_TEXTURE_2D, current.grainTexture)
        glActiveTexture(GL_TEXTURE1)
        val lutTexture = textures.getOrPut(selected.film) {
            val cube = cubes(selected.film)
            texture(GL_TEXTURE_3D).also {
                val data = ByteBuffer.allocateDirect(cube.rgb.size).apply { put(cube.rgb); rewind() }
                glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
                glTexImage3D(GL_TEXTURE_3D, 0, GL_RGB8, cube.size, cube.size, cube.size, 0, GL_RGB, GL_UNSIGNED_BYTE, data)
                glPixelStorei(GL_UNPACK_ALIGNMENT, 4)
            }
        }
        while (textures.size > 6) {
            val oldest = textures.keys.first()
            if (oldest == selected.film) break
            textures.remove(oldest)?.let { deleteTextures(it) }
        }
        glBindTexture(GL_TEXTURE_3D, lutTexture)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(target, image)
        glUniform1i(glGetUniformLocation(program, "cameraImage"), 0)
        glUniform1i(glGetUniformLocation(program, "meterOnly"), if (raw) 1 else 0)
        glUniform1i(glGetUniformLocation(program, "lutImage"), 1)
        glUniform1i(glGetUniformLocation(program, "grainImage"), 2)
        glUniform1f(glGetUniformLocation(program, "lookStrength"), selected.strength.coerceIn(0f, 1f))
        glUniformMatrix4fv(glGetUniformLocation(program, "transform"), 1, false, matrix, 0)
        val grain = selected.grain
        glUniform2f(glGetUniformLocation(program, "grain"), grain.strength,
            (grain.size * shortSide / 1080f).coerceAtLeast(.20f))
        glUniform2f(glGetUniformLocation(program,"grainProfile"),grain.clump,grain.chromatic)
        glUniform2f(glGetUniformLocation(program, "grainOrigin"), left.toFloat(), top.toFloat())
        labUniforms.bind(program,selected,seed,field)
        // The defects and rebate stay still during a take, while grain changes with frame time.
        glUniform1ui(glGetUniformLocation(program, "movieTick"), movieTick)
        glUniform1i(glGetUniformLocation(program, "rebateImage"), 3)
        val strip = !raw && selected.movieEdges && field != null && program == current.previewProgram
        glUniform1i(glGetUniformLocation(program, "withRebate"), if (strip) 1 else 0)
        if (strip) {
            glUniformMatrix3fv(glGetUniformLocation(program,"labSpace"), 1, false, field.columns, 0)
            current.bindRebate(selected.film, field.aspect)
        }
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Run the entire export on this renderer's own GL thread. The UI never queues bitmaps. */
    internal suspend fun exportMovie(context: android.content.Context, source: android.net.Uri, look: FilmRender,
        keepAudio: Boolean, progress: (Int) -> Unit): android.net.Uri {
        val job = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]!!
        return kotlin.coroutines.suspendCoroutine { done ->
            val accepted = handler.post {
                done.resumeWith(runCatching {
                    job.ensureActive()
                    check(!closing)
                    val current = gpu ?: Gpu().also { gpu = it }
                    current.use(current.buffer)
                    val oes = texture(GL_TEXTURE_EXTERNAL_OES)
                    val input = SurfaceTexture(oes)
                    val surface = Surface(input)
                    val frames = java.util.concurrent.Semaphore(0)
                    // The codec loop blocks this handler, so dispatch frame notifications separately.
                    input.setOnFrameAvailableListener({ frames.release() }, Handler(android.os.Looper.getMainLooper()))
                    var target = EGL_NO_SURFACE
                    try {
                        transcodeMovie(context, source, keepAudio, job, progress, surface,
                            attach = { encoder ->
                                target = eglCreateWindowSurface(current.display, current.config, encoder, intArrayOf(EGL_NONE), 0)
                                check(target != EGL_NO_SURFACE)
                                current.use(target)
                            },
                            drawFrame = { w, h, pts, rotation, turn ->
                                check(frames.tryAcquire(5, java.util.concurrent.TimeUnit.SECONDS)) { "Decoder stalled" }
                                input.updateTexImage()
                                input.getTransformMatrix(inputMatrix)
                                if (turn) {
                                    // Store a counter-clockwise frame and let the MP4 matrix undo the turn.
                                    android.opengl.Matrix.translateM(inputMatrix, 0, 0f, 1f, 0f)
                                    android.opengl.Matrix.rotateM(inputMatrix, 0, -90f, 0f, 0f, 1f)
                                }
                                glViewport(0, 0, w, h)
                                draw(current, current.previewProgram, GL_TEXTURE_EXTERNAL_OES, oes, inputMatrix,
                                    look, minOf(w, h), seed = look.grainSeed ?: grainSeed,
                                    field = if (look.finish.active || look.movieEdges) LabSpace.movie(w, h, rotation) else null,
                                    movieTick = (pts / 41_667L).toInt())
                                check(android.opengl.EGLExt.eglPresentationTimeANDROID(current.display, target, pts * 1000L))
                                check(eglSwapBuffers(current.display, target)) { "Video encoder unavailable" }
                            },
                            detach = {
                                current.use(current.buffer)
                                if (target != EGL_NO_SURFACE) eglDestroySurface(current.display, target)
                                target = EGL_NO_SURFACE
                            })
                    } finally {
                        input.setOnFrameAvailableListener(null)
                        surface.release()
                        input.release()
                        deleteTextures(oes)
                    }
                })
            }
            if (!accepted) done.resumeWith(Result.failure(java.util.concurrent.CancellationException()))
        }
    }

    fun close() = executor.execute {
        closing = true
        finishClose()
    }

    private fun remove(output: SurfaceOutput) {
        outputs.remove(output)?.let { binding ->
            gpu?.let { current -> current.use(current.buffer); eglDestroySurface(current.display, binding.second) }
        }
        output.close()
    }

    private fun finishClose() {
        if (!closing || inputCount > 0 || outputs.isNotEmpty()) return
        gpu?.close()
        worker.quitSafely()
    }

    private class Gpu {
        val display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
        val config = run {
            check(eglInitialize(display, IntArray(1), 0, IntArray(1), 0))
            val matches = arrayOfNulls<android.opengl.EGLConfig>(1)
            val size = IntArray(1)
            val attrs = intArrayOf(EGL_RENDERABLE_TYPE, 0x40, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT or EGL_WINDOW_BIT,
                EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8)
            fun choose(extra: IntArray) = eglChooseConfig(display, attrs + extra + EGL_NONE, 0, matches, 0, 1, size, 0) && size[0] > 0
            // EGL_RECORDABLE_ANDROID. Keep preview support on drivers lacking the attribute.
            check(choose(intArrayOf(0x3142, 1)) || choose(intArrayOf()))
            checkNotNull(matches[0])
        }
        private val context = eglCreateContext(display, config, EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE), 0)
        val buffer = eglCreatePbufferSurface(display, config, intArrayOf(EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE), 0)
        val previewProgram: Int
        val stillProgram: Int
        val grainTexture: Int
        private val plates = linkedMapOf<Pair<String, Int>, Int>()
        fun bindRebate(film: Film, aspect: Float) {
            glActiveTexture(GL_TEXTURE3)
            try {
                val key = film.key to (aspect * 1000).toInt()
                val plate = plates.getOrPut(key) {
                    if (plates.size >= 2) plates.remove(plates.keys.first())?.let { deleteTextures(it) }
                    val bitmap = movieStrip(film, aspect)
                    try {
                        texture(GL_TEXTURE_2D).also {
                            android.opengl.GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
                        }
                    } finally { bitmap.recycle() }
                }
                glBindTexture(GL_TEXTURE_2D, plate)
            } finally { glActiveTexture(GL_TEXTURE0) }
        }
        var meterReadback: MeterReadback? = null
        init {
            use(buffer)
            previewProgram = program("#extension GL_OES_EGL_image_external_essl3 : require\n", "samplerExternalOES")
            stillProgram = program("", "sampler2D")
            grainTexture = createGrainTexture()
        }
        fun use(surface: EGLSurface) { check(eglMakeCurrent(display, surface, surface, context)) { "无法启用 OpenGL ES 3" } }
        fun close() {
            eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
            eglDestroySurface(display, buffer)
            eglDestroyContext(display, context)
            eglReleaseThread()
        }
    }

    companion object {
        private fun texture(target: Int): Int {
            val id = IntArray(1)
            glGenTextures(1, id, 0)
            glBindTexture(target, id[0])
            glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
            glTexParameteri(target, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            glTexParameteri(target, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
            glTexParameteri(target, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
            if (target == GL_TEXTURE_3D) glTexParameteri(target, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE)
            return id[0]
        }

        private fun createGrainTexture(): Int {
            val data=ByteBuffer.allocateDirect(PoissonSites.table.size).apply { put(PoissonSites.table);rewind() }
            return texture(GL_TEXTURE_2D).also {
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST)
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST)
                glPixelStorei(GL_UNPACK_ALIGNMENT,1)
                glTexImage2D(GL_TEXTURE_2D,0,GL_R8,PoissonSites.quantiles,PoissonSites.rates,0,GL_RED,GL_UNSIGNED_BYTE,data)
                glPixelStorei(GL_UNPACK_ALIGNMENT,4)
            }
        }
        private fun deleteTextures(vararg ids: Int) = glDeleteTextures(ids.size, ids, 0)
        private fun shader(type: Int, source: String): Int = glCreateShader(type).also {
            glShaderSource(it, source)
            glCompileShader(it)
            val status = IntArray(1)
            glGetShaderiv(it, GL_COMPILE_STATUS, status, 0)
            check(status[0] != 0) { glGetShaderInfoLog(it) }
        }
        private fun program(extension: String, sampler: String): Int {
            val vertex = shader(GL_VERTEX_SHADER, """#version 300 es
                uniform mat4 transform;
                out vec2 uv;
                void main() {
                    vec2 point = vec2(gl_VertexID & 1, gl_VertexID >> 1);
                    uv = (transform * vec4(point, 0., 1.)).xy;
                    gl_Position = vec4(point*2.-1., 0., 1.);
                }
            """.trimIndent())
            val fragment = shader(GL_FRAGMENT_SHADER, """#version 300 es
                EXTENSIONprecision highp float;
                precision highp int;
                uniform SAMPLER cameraImage;
                uniform highp sampler3D lutImage;
                uniform highp sampler2D grainImage;
                uniform vec2 grain;
                uniform vec2 grainOrigin;
                uniform vec2 grainProfile;
                uniform highp uint grainSeed;
                uniform bool meterOnly;
                uniform bool withRebate;
                uniform highp sampler2D rebateImage;
                uniform highp uint movieTick;
                uniform float lookStrength;
                in vec2 uv;
                out vec4 pixel;
                uint mixBits(uint word) {
                    word^=word>>16u;word*=0x7feb352du;word^=word>>15u;word*=0x846ca68bu;return word^(word>>16u);
                }
                $labShader
                uint siteBits(ivec2 cell,uint salt) {
                    return mixBits(uint(cell.x)*0x9e3779b9u ^ uint(cell.y)*0x85ebca6bu ^ salt ^ grainSeed ^ mixBits(movieTick));
                }
                float poissonSite(ivec2 cell,uint salt,int row,float rate) {
                    uint bits=siteBits(cell,salt);
                    float count=texelFetch(grainImage,ivec2(int(bits&1023u),row),0).r*255.;
                    return (count-rate)*inversesqrt(rate);
                }
                float dyeCloud(vec2 position,uint salt,int row,float rate) {
                    // Independently jittered dye sites and a short optical Gaussian footprint.
                    // No smooth value-noise interpolation: that creates large, plastic-looking blobs.
                    ivec2 cell=ivec2(floor(position));
                    float sum=0.;float variance=0.;
                    for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++) {
                        ivec2 neighbour=cell+ivec2(x,y);
                        uint bits=siteBits(neighbour,salt^0x51ed270bu);
                        vec2 jitter=vec2(float(bits&65535u),float(bits>>16u))/65536.;
                        vec2 d=vec2(neighbour)+.5+(jitter-.5)*.8-position;
                        float weight=exp(-dot(d,d)*2.65);
                        sum+=weight*poissonSite(neighbour,salt,row,rate);variance+=weight*weight;
                    }
                    return sum*inversesqrt(max(variance,.001));
                }
                void main() {
                    vec3 incoming = texture(cameraImage, uv).rgb;
                    if (meterOnly) { pixel = vec4(incoming, 1.); return; }
                    if (withRebate) {
                        vec4 rail = texture(rebateImage, (labSpace * vec3(gl_FragCoord.xy, 1.)).xy);
                        if (rail.a > .5) { pixel = vec4(rail.rgb, 1.); return; }
                    }
                    float edge = float(textureSize(lutImage, 0).x);
                    vec3 coord = (clamp(incoming, 0., 1.)*(edge-1.)+.5)/edge;
                    vec3 color = mix(incoming, texture(lutImage, coord).rgb, lookStrength);
                    if(markCount>0) color=develop(color,(labSpace*vec3(gl_FragCoord.xy+grainOrigin,1.)).xy);
                    if(grain.x<=0.){pixel=vec4(color,1.);return;}
                    // Image-wide continuous coordinates: no repeating bitmap, no tile seams.
                    vec2 p=mat2(.957826,.287348,-.287348,.957826)*(gl_FragCoord.xy+grainOrigin)/(grain.y*grainScale);
                    float tone=dot(color,vec3(.2126,.7152,.0722));
                    int row=int(round(clamp(tone,0.,1.)*255.));
                    float rate=.25+7.75*float(row)/255.;
                    // Fine dye grains cluster around a coarser silver density field.
                    float cluster=dyeCloud(p*.3125+vec2(13.7,51.2),0x92b5a31du,row,rate);
                    float clump=.12+grainProfile.x*.52;
                    float fine=dyeCloud(p,0x68bc21ebu,row,rate);
                    float sharedGrain=(fine*clamp(1.+.18*cluster,.55,1.52)+clump*cluster)/sqrt(1.0324+clump*clump);
                    vec3 layers=vec3(poissonSite(ivec2(floor(p)),0x1234abe1u,row,rate),
                        poissonSite(ivec2(floor(p)),0x79a8bd31u,row,rate),poissonSite(ivec2(floor(p)),0x6ac69a47u,row,rate));
                    float chroma=grainProfile.y*.70;
                    vec3 fluctuation=mix(vec3(sharedGrain),layers,chroma)/sqrt((1.-chroma)*(1.-chroma)+chroma*chroma);
                    float envelope=(.68+.46*smoothstep(.01,.26,tone))*(1.-.41*smoothstep(.52,.98,tone));
                    float sigma=grain.x*envelope*sqrt(min(grain.y*grainScale,1.));
                    vec3 positive=clamp(color,vec3(.0001),vec3(.9999));
                    // Dye-density fluctuation is scanned back through a bounded response.
                    // The curvature correction keeps mean brightness stable as ISO changes.
                    vec3 density=log(positive/(1.-positive))+sigma*fluctuation-.5*sigma*sigma*(1.-2.*positive);
                    pixel=vec4(1./(1.+exp(-density)),1.);
                }
            """.trimIndent().replace("EXTENSION", extension).replace("SAMPLER", sampler))
            return glCreateProgram().also {
                glAttachShader(it, vertex)
                glAttachShader(it, fragment)
                glLinkProgram(it)
                glDeleteShader(vertex)
                glDeleteShader(fragment)
                val status = IntArray(1)
                glGetProgramiv(it, GL_LINK_STATUS, status, 0)
                check(status[0] != 0) { glGetProgramInfoLog(it) }
            }
        }
    }
}
