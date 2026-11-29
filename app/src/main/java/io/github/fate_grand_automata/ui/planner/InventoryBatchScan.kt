package io.github.fate_grand_automata.ui.planner

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class InventoryScanHit(val millis:Long,val text:String)
data class InventoryScanResult(val duration:Long,val sampled:Int,val skipped:Int,val failed:Int,val hits:List<InventoryScanHit>)
object InventorySampleSchedule{
    /** At most 120 evenly spaced samples, about one per second for short recordings. */
    fun positions(duration:Long,maxSamples:Int=120):List<Long>{
        require(duration in 1..1_800_000&&maxSamples in 1..120)
        val count=minOf(maxSamples.toLong(),(duration+999)/1000).toInt()
        if(count==1)return listOf(0L)
        return List(count){i->(duration-1)*i/(count-1)}
    }
}
object InventoryBatchScan{
    /** User-selected file, no capture or input. Only one decoded frame at a time.
     * Never write recognized values into inventory without review. */
    suspend fun scan(context:Context,uri:Uri,progress:(Int,Int)->Unit):InventoryScanResult{
        val coroutine=currentCoroutineContext()
        val r=MediaMetadataRetriever()
        try{
            r.setDataSource(context,uri)
            val ms=requireNotNull(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)).toLong()
            val positions=InventorySampleSchedule.positions(ms)
            val width=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?:1280
            val height=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?:720
            require(width in 1..4096&&height in 1..4096)
            val scale=minOf(1.0,1600.0/maxOf(width,height))
            val w=(width*scale).toInt().coerceAtLeast(1);val h=(height*scale).toInt().coerceAtLeast(1)
            val hits=mutableListOf<InventoryScanHit>()
            var previous:IntArray?=null
            var skipped=0;var failed=0
            InventoryFrameOcr.withEngine(context){api->
                positions.forEachIndexed{i,at->
                    coroutine.ensureActive()
                    val frame=if(Build.VERSION.SDK_INT>=27)r.getScaledFrameAtTime(at*1000,MediaMetadataRetriever.OPTION_CLOSEST,w,h)
                        else r.getFrameAtTime(at*1000,MediaMetadataRetriever.OPTION_CLOSEST)
                    if(frame==null)failed++ else try{
                        val tiny=Bitmap.createScaledBitmap(frame,96,48,true)
                        val pixels=try{IntArray(96*48).also{tiny.getPixels(it,0,96,0,0,96,48)}}finally{if(tiny!==frame)tiny.recycle()}
                        // Always inspect changed frames; do not merge nearby values based on a fuzzy threshold.
                        if(previous?.contentEquals(pixels)==true)skipped++ else{
                            val text=InventoryFrameOcr.recognize(api,frame).take(1000)
                            if(text.any{it.isDigit()||it.code in 0x3040..0x30ff||it.code in 0x4e00..0x9fff})hits+=InventoryScanHit(at,text)
                        }
                        previous=pixels
                    }finally{frame.recycle()}
                    progress(i+1,positions.size)
                }
            }
            return InventoryScanResult(ms,positions.size,skipped,failed,hits)
        }finally{r.release()}
    }
}
