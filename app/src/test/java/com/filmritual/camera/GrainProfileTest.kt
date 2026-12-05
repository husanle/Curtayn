package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class GrainProfileTest {
    @Test fun isoStopsIncreaseBothGrainSizeAndDensity() {
        val grains=listOf(100,400,800,1600,3200).map{Grain.at(it,false)}
        grains.zipWithNext().forEach{(a,b)->assertTrue(b.size>a.size);assertTrue(b.strength>a.strength*1.35f)}
        assertTrue(grains.last().size>grains.first().size*3)
    }
    @Test fun filmProfilesHaveDifferentClumpingAndZeroGrainStaysOff() {
        val fine=FilmRender(Film.EKTAR,400)
        val bw=FilmRender(Film.DELTA100.copy(key="trix-400"),400)
        assertTrue(bw.grain.clump>fine.grain.clump)
        assertEquals(0f,bw.grain.chromatic,0f)
        assertEquals(0f,FilmRender(Film.EKTAR,3200,grainAmount=0f).grain.strength,0f)
    }
}
