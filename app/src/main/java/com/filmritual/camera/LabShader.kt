package com.filmritual.camera

import android.graphics.Matrix
import android.opengl.GLES30.*

/** Normalized coordinates of the exposed rectangle, excluding paper, sprockets and date. */
internal class LabSpace(matrix: Matrix, width: Float, height: Float) {
    val aspect = width / height
    val columns = FloatArray(9).let {
        Matrix(matrix).apply { postScale(1f / width, 1f / height) }.getValues(it)
        floatArrayOf(it[0], it[3], 0f, it[1], it[4], 0f, it[2], it[5], 1f)
    }
    companion object {
        // Decoder frames are unrotated. Compute display coordinates before muxer rotation.
        fun movie(w: Int, h: Int, rotation: Int): LabSpace {
            val transform = Matrix().apply {
                setScale(1f, -1f)
                postTranslate(0f, h.toFloat())
                postRotate(rotation.toFloat())
                when (rotation) {
                    90 -> postTranslate(h.toFloat(), 0f)
                    180 -> postTranslate(w.toFloat(), h.toFloat())
                    270 -> postTranslate(0f, w.toFloat())
                }
            }
            return if (rotation == 90 || rotation == 270) LabSpace(transform, h.toFloat(), w.toFloat())
                else LabSpace(transform, w.toFloat(), h.toFloat())
        }
        fun preview(w: Int, h: Int) = LabSpace(Matrix().apply {
            setScale(1f,-1f)
            postTranslate(0f,h.toFloat())
        }, w.toFloat(), h.toFloat())
    }
}

internal class LabUniforms {
    private var last: LabFinish? = null
    private var lastSeed = 0
    private var data = FloatArray(0)
    fun bind(program: Int, render: FilmRender, frame: Int, field: LabSpace?) {
        val lab = render.finish
        val base = lab.base(frame)
        val seed = lab.grain(frame)
        glUniform1ui(glGetUniformLocation(program, "grainSeed"), seed)
        val scale = lab.grainSize * .01f * (.93f + (seed and 255) * (.14f/255f))
        glUniform1f(glGetUniformLocation(program,"grainScale"), scale)
        val count = glGetUniformLocation(program,"markCount")
        if (field == null || !lab.active) {
            glUniform1i(count, 0)
            return
        }
        if (last != lab || lastSeed != base) {
            data = lab.marks(base)
            last = lab
            lastSeed = base
        }
        glUniform1i(count, data.size / 12)
        glUniform4fv(glGetUniformLocation(program,"marks[0]"), data.size / 4, data, 0)
        glUniform1f(glGetUniformLocation(program,"labAspect"), field.aspect)
        glUniform1i(glGetUniformLocation(program,"labMono"), if (render.film.monochrome) 1 else 0)
        glUniformMatrix3fv(glGetUniformLocation(program,"labSpace"), 1, false, field.columns, 0)
    }
}

// One exposure at a time. Variation is generated in film space, never in tile or clock space.
internal const val labShader = """
    uniform float grainScale;
    uniform mat3 labSpace;
    uniform float labAspect;
    uniform bool labMono;
    uniform int markCount;
    uniform vec4 marks[72];

    float stainHash(ivec2 cell) {
        return float(mixBits(uint(cell.x)*0x9e3779b9u ^ uint(cell.y)*0x85ebca6bu) & 65535u) / 32768. - 1.;
    }
    float stain(vec2 p) {
        ivec2 c=ivec2(floor(p));
        vec2 s=fract(p);
        s=s*s*(3.-2.*s);
        return mix(mix(stainHash(c),stainHash(c+ivec2(1,0)),s.x),
                   mix(stainHash(c+ivec2(0,1)),stainHash(c+ivec2(1,1)),s.x),s.y);
    }
    float bell(float d) { return exp(-d*d); }

    vec3 develop(vec3 rgb, vec2 film) {
        for(int i=0; i<markCount; ++i) {
            vec4 m=marks[i*3], bounds=marks[i*3+1], r=marks[i*3+2];
            int k=int(m.x);
            vec2 q=m.y<1.5 ? film.yx : film;
            if(m.y==1. || m.y==3.) q.y=1.-q.y;
            float aspect=m.y<1.5 ? 1./labAspect : labAspect;
            vec2 d=q-bounds.xy;
            vec2 p=d/bounds.zw;
            vec2 coord=q+r.xy;
            float a=m.z;
            float change=0.;
            if(k<3) {
                if(abs(p.x)>3. || p.y>6.) continue;
                // Light bleeds between windings. The red-sensitive layer spreads farther
                // than the hot core, with local variations in pressure along the rebate.
                float ripple=stain(coord*5.7)+.21*stain(coord*23.);
                float pressure=stain(vec2(q.x*8.,q.y*2.)+r.xy);
                float bend=m.w*p.x*(k==2 ? .09 : .25);
                float depth=p.y*(1.+.21*pressure)+bend+.115*ripple;
                float span=p.x*(1.+.13*ripple);
                float tail=exp(-1.04*abs(depth)-.83*span*span);
                float core=exp(-3.3*depth*depth-1.6*span*span);
                float lip=bell(8.*depth)*bell(1.38*span);
                if(k==2) {
                    core*=.74+.26*bell(10.*depth);
                    tail+=.32*exp(-q.y*10.-1.4*span*span);
                    lip+=.58*bell((depth-.51)*8.)*bell(span*1.63);
                }
                float hot=a*max(.35,1.+.13*ripple+.22*pressure);
                vec3 light=vec3(1.,.023+.14*r.z,.019)*tail*1.37 +
                    vec3(1.,.26+.56*r.z,.065+.058*r.w)*core*1.72 +
                    vec3(1.,.88,.5)*lip*(.48+.38*r.w);
                light*=1.-smoothstep(4.5,6.,p.y);
                if(r.z<.10) light=light.bgr*vec3(.85,1.18,.83);
                if(labMono) light=vec3(dot(light,vec3(.40,.49,.11)));
                rgb+= (1.-rgb)*(1.-exp(-light*hot));
                continue;
            } else if(k==3) {
                p.x+=.22*stain(coord*4.)+.39*m.w*p.y;
                change=(.10+.074*stain(coord*7.)+.026*stain(coord*32.))*exp(-dot(p,p));
                change*=r.w>.0 ? 1. : -1.;
            } else if(k==4 || k==6) {
                // Scale droplet radii in units of the shorter side.
                vec2 ring=d*max(vec2(1.),vec2(aspect,1./aspect))/bounds.z;
                ring.y/=bounds.w;
                if(dot(ring,ring)>2.25) continue;
                float edge=length(ring)+.11*stain(ring*2.7+r.xy)+.024*stain(ring*12.+r.xy);
                float rim=bell((edge-1.)*(k==4 ? 7. : 17.));
                float inside=1.-smoothstep(.77,1.03,edge);
                change=(k==4 ? .33*inside-.13*rim : .043*inside-.19*rim)
                    * (.84+.42*stain(ring*5.+r.xy)+.18*ring.y);
            } else if(k==5) {
                float haze=exp(-dot(p,p))*(.84+.28*stain(coord*6.)+.065*stain(coord*34.));
                vec3 fog=labMono ? vec3(.91) : vec3(.94,.88+.06*r.z,.84+.15*r.w);
                rgb=mix(rgb,fog,clamp(.39*a*haze,0.,.75));
                continue;
            } else if(k==7) {
                if(abs(p.x)>2.7 || p.y>2.7) continue;
                float x=q.x+.013*stain(coord*6.)+.04*m.w*q.y;
                float flow=stain(vec2(75.*x,4.*q.y)+r.xy)+.45*stain(vec2(167.*x,7.*q.y)+r.xy);
                change=(.12+.20*flow)*exp(-p.x*p.x-1.55*p.y*p.y);
            } else if(k==8) {
                float curl=length(p)+.048*stain(coord*14.)+.012*stain(coord*60.);
                change=.29*(1.-smoothstep(.83,1.07,curl))-.15*bell((curl-1.07)*16.);
            } else {
                if(abs(p.x)>1. || abs(d.y)>.055) continue;
                float line=d.y+.063*m.w*d.x+.002*stain(vec2(q.x*9.,0.)+r.xy);
                float wear=.66+.35*stain(vec2(q.x*162.,0.)+r.xy);
                change=(r.w<-.5 ? -.52 : .67)*wear*bell(line/bounds.w)*(1.-smoothstep(.55,1.,abs(p.x)));
            }
            float t=clamp(a*change,-1.,1.);
            rgb+=t*(t>0. ? 1.-rgb : rgb);
        }
        return clamp(rgb,0.,1.);
    }
"""
