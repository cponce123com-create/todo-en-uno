package pe.todoenuno.location

import java.time.Instant
import java.time.LocalDate
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object GeoDistance {
    /** Spherical great-circle length, not walking/driving route length or terrain slope. */
    fun km(lat1:Double,lon1:Double,lat2:Double,lon2:Double):Double {
        require(lat1 in -90.0..90.0 && lat2 in -90.0..90.0)
        require(lon1 in -180.0..180.0 && lon2 in -180.0..180.0)
        val r=6371.0088
        val dLat=Math.toRadians(lat2-lat1)
        val dLon=Math.toRadians(lon2-lon1)
        val a=sin(dLat/2).pow(2.0)+cos(Math.toRadians(lat1))*cos(Math.toRadians(lat2))*sin(dLon/2).pow(2.0)
        return r*2*asin(sqrt(a.coerceIn(0.0,1.0)))
    }
}

/**
 * NOAA approximation for civil sunrise/sunset (atmospheric refraction 90.833°).
 * No network. Results near poles can be absent and elevations/weather are not modeled.
 */
object SunMath {
    fun utcMinutes(date:LocalDate, latitude:Double, longitude:Double, rising:Boolean):Double? {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
        val n=date.dayOfYear.toDouble()
        val lngHour=longitude/15.0
        val t=n+(((if(rising)6.0 else 18.0)-lngHour)/24.0)
        val m=(0.9856*t)-3.289
        val l=norm((m+1.916*sin(rad(m))+0.020*sin(2.0*rad(m))+282.634))
        var ra=norm(deg(atan(0.91764*tan(rad(l)))))
        ra+=floor(l/90.0)*90.0-floor(ra/90.0)*90.0
        ra/=15.0
        val sinDec=0.39782*sin(rad(l))
        val cosDec=cos(asin(sinDec))
        val cosH=(cos(rad(90.833))-(sinDec*sin(rad(latitude))))/(cosDec*cos(rad(latitude)))
        if(!cosH.isFinite() || cosH < -1.0 || cosH > 1.0) return null
        val h=if(rising)360.0-deg(acos(cosH)) else deg(acos(cosH))
        val local=h/15.0+ra-(0.06571*t)-6.622
        val utcMinutes=(local-lngHour)*60.0
        return ((utcMinutes%1440.0)+1440.0)%1440.0
    }
    private fun norm(x:Double):Double=((x%360.0)+360.0)%360.0
    private fun rad(x:Double)=Math.toRadians(x)
    private fun deg(x:Double)=Math.toDegrees(x)
    fun moonFraction(time:Instant):Double {
        val newMoon=Instant.parse("2000-01-06T18:14:00Z")
        val days=(time.epochSecond-newMoon.epochSecond)/86400.0
        return (((days/29.530588853)%1.0)+1.0)%1.0
    }
    fun moonLabel(fraction:Double):String=when {
        fraction < 0.035 || fraction>=0.965->"Luna nueva"
        fraction<0.22->"Creciente"
        fraction<0.285->"Cuarto creciente"
        fraction<0.465->"Gibosa creciente"
        fraction<0.535->"Luna llena"
        fraction<0.715->"Gibosa menguante"
        fraction<0.785->"Cuarto menguante"
        else->"Menguante"
    }
}
