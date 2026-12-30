package pe.todoenuno.recorder

import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sqrt

object SoundMath {
    /** dBFS relativo a la amplitud máxima PCM16, no dB SPL calibrados. */
    fun dbfs(samples:ShortArray,count:Int):Double {
        if(count<=0) return -90.0
        var sum=0.0
        for(i in 0 until count) {
            val v=samples[i].toDouble()/32768.0
            sum += v*v
        }
        val rms=sqrt(sum/count)
        return (20*log10(rms.coerceAtLeast(0.00001))).coerceIn(-90.0,0.0)
    }
}

data class PitchResult(val hz:Double,val note:String,val cents:Int)

object PitchMath {
    private val names=listOf("Do","Do♯","Re","Re♯","Mi","Fa","Fa♯","Sol","Sol♯","La","La♯","Si")
    fun note(hz:Double):PitchResult? {
        if(!hz.isFinite() || hz<50.0 || hz>2000.0)return null
        val midi=69.0+12.0*log2(hz/440.0)
        val nearest=midi.roundToInt()
        val cents=((midi-nearest)*100.0).roundToInt()
        return PitchResult(hz,names[nearest.mod(12)]+(nearest/12-1),cents)
    }

    /**
     * Basic normalized autocorrelation; monophonic sustained notes only.
     * Not an FFT spectrum or a professional tuner. DC removal and silence gating.
     */
    fun detect(samples:ShortArray,rate:Int):Double? {
        if(samples.size<2048)return null
        val n=samples.size
        val avg=samples.sumOf{it.toDouble()}/n
        val data=DoubleArray(n){(samples[it]-avg)/32768.0}
        val power=data.sumOf{it*it}/n
        if(power<0.00002)return null
        val minLag=(rate/1000).coerceAtLeast(1)
        val maxLag=(rate/65).coerceAtMost(n/3)
        val correlation=DoubleArray(maxLag+1)
        var bestLag=0;var best=0.0
        for(lag in minLag..maxLag) {
            var cross=0.0;var s1=0.0;var s2=0.0
            var i=0
            while(i<n-lag){
                val a=data[i];val b=data[i+lag]
                cross+=a*b;s1+=a*a;s2+=b*b
                i+=2
            }
            val corr=cross/sqrt(s1*s2+1e-12)
            correlation[lag]=corr
            if(corr>best){best=corr;bestLag=lag}
        }
        if(best<0.76 || bestLag==0)return null
        // Take the first strong periodic peak rather than the maximum peak,
        // which may be a multiple of the period (octave error).
        val threshold=maxOf(0.82,best*0.90)
        val fundamental=((minLag+1) until maxLag).firstOrNull { lag ->
            correlation[lag]>=threshold &&
            correlation[lag]>=correlation[lag-1] &&
            correlation[lag]>=correlation[lag+1]
        } ?:bestLag
        // Parabolic interpolation around the discrete correlation maximum.
        val left=correlation[(fundamental-1).coerceAtLeast(minLag)]
        val mid=correlation[fundamental]
        val right=correlation[(fundamental+1).coerceAtMost(maxLag)]
        val curvature=left-2.0*mid+right
        val correction=if(kotlin.math.abs(curvature)>1e-9)
            (0.5*(left-right)/curvature).coerceIn(-0.5,0.5) else 0.0
        return rate/(fundamental+correction)
    }
}
