package com.filmritual.camera

import kotlin.math.exp

/** An inverse-CDF lookup for dye-site counts. It contains probabilities, not a repeating grain image. */
internal object PoissonSites {
    const val quantiles=1024
    const val rates=256
    fun rate(row: Int)=.25+7.75*row/(rates-1)
    fun count(lambda: Double, probability: Double): Int {
        require(lambda>0 && lambda.isFinite() && probability in 0.0..1.0)
        var k=0;var mass=exp(-lambda);var cumulative=mass
        while(cumulative<probability && k<63) {k++;mass*=lambda/k;cumulative+=mass}
        return k
    }
    val table: ByteArray by lazy {
        ByteArray(quantiles*rates).also { data ->
            for(row in 0 until rates)for(column in 0 until quantiles)
                data[row*quantiles+column]=count(rate(row),(column+.5)/quantiles).toByte()
        }
    }
}
