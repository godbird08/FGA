package io.github.fate_grand_automata.ui.planner

import android.content.Context
import org.json.JSONObject
import java.io.File

data class CachedQuest(val id:Long,val phase:Int,val name:String,val savedAt:Long,val raw:String){
    fun preview():AtlasImport.QuestPreview{
        val root=JSONObject(raw)
        require(root.getLong("id")==id&&root.getInt("phase")==phase)
        return AtlasImport.quest(raw)
    }
}
object QuestCacheCodec{
    fun encode(value:CachedQuest):String{
        require(value.id>0&&value.phase in 1..999&&value.name.isNotBlank()&&value.savedAt>0)
        value.preview()
        return JSONObject().put("id",value.id).put("phase",value.phase).put("name",value.name)
            .put("at",value.savedAt).put("raw",value.raw).toString()
    }
    fun decode(raw:String):CachedQuest{
        require(raw.length<=24_000_000)
        val x=JSONObject(raw)
        val v=CachedQuest(x.getLong("id"),x.getInt("phase"),x.getString("name"),x.getLong("at"),x.getString("raw"))
        require(v.id>0&&v.phase in 1..999&&v.name.isNotBlank()&&v.savedAt>0)
        v.preview()
        return v
    }
}
/** Only validated public data. No player data, no background network. */
class QuestCache(context:Context){
    private val dir=File(context.noBackupFilesDir,"quest_cache_v1").apply{mkdirs()}
    private fun files()=dir.listFiles()?.filter{it.isFile&&it.name.matches(Regex("[0-9]+_[0-9]+[.]json"))}.orEmpty()
    private fun key(id:Long,phase:Int)=File(dir,id.toString()+"_"+phase+".json")
    @Synchronized fun save(hit:QuestLookup.Hit,raw:String){
        val data=QuestCacheCodec.encode(CachedQuest(hit.id,hit.phase,hit.name,System.currentTimeMillis(),raw))
        val bytes=data.toByteArray(Charsets.UTF_8)
        require(bytes.size<=16_000_000){"キャッシュ上限"}
        val tmp=File.createTempFile("quest_",".tmp",dir)
        try{
            tmp.writeBytes(bytes)
            check(tmp.renameTo(key(hit.id,hit.phase)))
        }finally{tmp.delete()}
        val retained=files().sortedByDescending{it.lastModified()}
        var size=0L
        retained.forEachIndexed{i,f->size+=f.length();if(i>=20||size>50_000_000L)f.delete()}
    }
    @Synchronized fun read(id:Long,phase:Int):CachedQuest?=runCatching{
        val f=key(id,phase);require(f.length() in 1L..16_000_000L)
        QuestCacheCodec.decode(f.readText()).also{require(it.id==id&&it.phase==phase)}
    }.getOrNull()
    @Synchronized fun recent():List<CachedQuest> = files().sortedByDescending{it.lastModified()}.take(20).mapNotNull{f->
        val parts=f.nameWithoutExtension.split('_')
        val id=parts[0].toLongOrNull()?:return@mapNotNull null
        val phase=parts[1].toIntOrNull()?:return@mapNotNull null
        read(id,phase)
    }
}
