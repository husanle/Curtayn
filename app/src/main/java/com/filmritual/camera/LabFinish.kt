package com.filmritual.camera

import kotlin.random.Random

enum class LabFault(val zh: String, val en: String) {
    LEAK("片边漏光", "Light leak"), UNEVEN("显影不匀", "Uneven development"),
    BUBBLES("底片气泡", "Air bells"), FOG("相纸起雾", "Fog"),
    WATER("干燥水痕", "Drying marks"), FLOW("片边流纹", "Edge streaks"),
    CONTACT("贴卷欠显", "Film contact"), SCRATCH("乳剂划痕", "Scratches")
}

enum class LabSide { AUTO, LEFT, RIGHT, TOP, BOTTOM }
enum class LabCount { AUTO, SINGLE, SEVERAL }
enum class LabLeak { AUTO, GLOW, CORNER, BAND }

data class LabSetting(
    val amount: Int = 58,
    val side: LabSide = LabSide.AUTO,
    val count: LabCount = LabCount.AUTO,
    val salt: Int = 0
)

// Immutable snapshots travel with a capture / import job. No entropy in the draw loop.
data class LabFinish(
    val automatic: Boolean = false,
    val manual: Map<LabFault, LabSetting> = emptyMap(),
    val intensity: Int = 58,
    val leak: LabLeak = LabLeak.AUTO,
    val pattern: Int = 0,
    val grainKey: Int = 0,
    val grainSize: Int = 100,
    val fixed: Int? = null
) {
    val active get() = if (automatic) intensity > 0 else manual.values.any { it.amount > 0 }
    fun base(frame: Int) = fixed ?: frame
    fun grain(frame: Int) = scramble(base(frame) xor grainKey)
    private fun faults(frame: Int) = scramble(base(frame) xor pattern xor 0x5ca1ab)
    fun reroll() = copy(pattern = freshSeed())
    fun reshuffleGrain() = copy(grainKey = freshSeed())
    fun clear() = copy(automatic = false, manual = emptyMap(), leak = LabLeak.AUTO)
    fun update(fault: LabFault, setting: LabSetting) =
        copy(automatic = false, manual = manual + (fault to setting))

    fun chosen(frame: Int): List<LabFault> {
        if (!automatic) return LabFault.entries.filter { manual.containsKey(it) }
        val rng = Random(faults(frame))
        val first = if (rng.nextFloat() < .24f) LabFault.LEAK else LabFault.entries.random(rng)
        return if (rng.nextFloat() < .24f) listOf(first, (LabFault.entries - first).random(rng)) else listOf(first)
    }

    // Three vec4s per mark. Centers use distance along and inward from a film edge.
    // Always visit the faults in a stable order and give each its own random stream.
    internal fun marks(frame: Int): FloatArray {
        if (!active) return FloatArray(0)
        val out = FloatArray(LabFault.entries.size * 3 * 12)
        var i = 0
        for (fault in chosen(frame)) {
            val setting = if (automatic) LabSetting(intensity) else manual.getValue(fault)
            if (setting.amount == 0) continue
            val rng = Random(scramble(faults(frame) xor setting.salt xor (fault.ordinal * 200003)))
            fun range(a: Float, b: Float) = a + (b - a) * rng.nextFloat()
            val n = when (setting.count) {
                LabCount.AUTO -> if (rng.nextFloat() < (if (fault == LabFault.BUBBLES) .72f else .27f)) rng.nextInt(2, 4) else 1
                LabCount.SINGLE -> 1
                LabCount.SEVERAL -> rng.nextInt(2, 4)
            }
            repeat(n) {
                val side = if (setting.side == LabSide.AUTO) rng.nextInt(4) else setting.side.ordinal - 1
                val type = if (fault == LabFault.LEAK) {
                    if (leak == LabLeak.AUTO || automatic) rng.nextInt(3) else leak.ordinal - 1
                } else fault.ordinal + 2
                var u = range(.05f, .95f)
                var v = range(.04f, if (setting.side == LabSide.AUTO) .78f else .36f)
                val (radius, depth) = when (type) {
                    0 -> { v = 0f; range(.19f,.56f) to range(.10f,.32f) }
                    1 -> { u = if (rng.nextBoolean()) 0f else 1f; v = 0f; range(.19f,.50f) to range(.15f,.44f) }
                    2 -> { v = range(.012f,.080f); range(.43f,1.12f) to range(.018f,.068f) }
                    3 -> range(.085f,.32f) to range(.31f,.81f)
                    4 -> range(.005f,.023f) to range(.81f,1.1f)
                    5 -> range(.32f,.74f) to range(.27f,.67f)
                    6 -> range(.024f,.079f) to range(.70f,1.24f)
                    7 -> { v = 0f; range(.07f,.26f) to range(.14f,.39f) }
                    8 -> { v = range(-.13f,-.04f); range(.19f,.40f) to range(.21f,.33f) }
                    else -> range(.12f,.62f) to range(.00045f,.0015f)
                }
                out[i++] = type.toFloat()
                out[i++] = side.toFloat()
                out[i++] = setting.amount * .01f * range(.8f,1.09f) * (if (n == 1) 1f else .83f)
                out[i++] = range(-1f,1f)
                out[i++] = u
                out[i++] = v
                out[i++] = radius
                out[i++] = depth
                out[i++] = range(0f,80f)
                out[i++] = range(0f,80f)
                out[i++] = range(0f,1f)
                out[i++] = range(-1f,1f)
            }
        }
        return out.copyOf(i)
    }

    fun encode(): String = listOf(if (automatic) 1 else 0, intensity, leak.ordinal, pattern, grainKey,
        grainSize, fixed ?: 0).joinToString(",") + "|" + manual.entries.joinToString("|") { (k,s) ->
        listOf(k.ordinal, s.amount, s.side.ordinal, s.count.ordinal, s.salt).joinToString(",")
    }

    companion object {
        fun freshSeed() = Random.nextInt(1, Int.MAX_VALUE)
        internal fun scramble(x: Int): Int {
            var n = x
            n = (n xor (n ushr 16)) * 0x7feb352d
            n = (n xor (n ushr 15)) * 0x846ca68b.toInt()
            return n xor (n ushr 16)
        }
        fun decode(value: String?): LabFinish = runCatching {
            val parts = value.orEmpty().trimEnd('|').split('|').map { line -> line.split(',').map(String::toInt) }
            val h = parts.first()
            val manual = parts.drop(1).associate {
                LabFault.entries[it[0]] to LabSetting(it[1].coerceIn(0,100), LabSide.entries[it[2]], LabCount.entries[it[3]], it[4])
            }
            LabFinish(h[0] == 1, manual, h[1].coerceIn(0,100), LabLeak.entries[h[2]], h[3], h[4],
                h[5].coerceIn(50,200), h[6].takeIf { it != 0 })
        }.getOrDefault(LabFinish())
    }
}
