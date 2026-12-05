package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class PoissonSitesTest {
    @Test fun lookupPreservesExpectedSiteCountAndVarianceAcrossDensities() {
        for(row in listOf(0,32,128,255)) {
            val values=(0 until PoissonSites.quantiles).map { PoissonSites.table[row*PoissonSites.quantiles+it].toInt() and 255 }
            val mean=values.average();val variance=values.map{(it-mean)*(it-mean)}.average()
            assertEquals(PoissonSites.rate(row),mean,.008)
            assertEquals(PoissonSites.rate(row),variance,.05)
            assertTrue(values.zipWithNext().all { (a,b)->b>=a })
        }
    }
}
