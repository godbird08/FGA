package io.github.fate_grand_automata.ui.skill_maker

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONObject
import io.github.fate_grand_automata.ui.planner.AtlasImport
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class VisualSkillChoice(val id:Long,val number:Int,val name:String,val detail:String,val icon:String)
data class VisualServantChoice(val name:String,val portrait:String,val skills:List<VisualSkillChoice>)
object AtlasVisual {
    private fun trusted(raw:String,host:String):Boolean=runCatching{
        val u=URL(raw);u.protocol=="https"&&u.host==host&&u.port==-1&&u.userInfo==null
    }.getOrDefault(false)
    fun parse(raw:String):VisualServantChoice{
        require(raw.length<=12_000_000)
        val root=JSONObject(raw)
        require(root.getLong("id")>0&&root.optString("type") in listOf("normal","heroine"))
        val name=root.getString("name").take(100);require(name.isNotBlank())
        val asc=root.optJSONObject("extraAssets")?.optJSONObject("faces")?.optJSONObject("ascension")
        val face=asc?.optString("0")?.takeIf{it.isNotBlank()}?:asc?.optString("1").orEmpty()
        val a=root.getJSONArray("skills");require(a.length()<=100)
        val skills=(0 until a.length()).mapNotNull{i->
            val s=a.getJSONObject(i);val n=s.optInt("num")
            if(n !in 1..3)return@mapNotNull null
            val id=s.getLong("id");require(id>0)
            VisualSkillChoice(id,n,s.getString("name").take(100),s.optString("detail").take(500),s.optString("icon").takeIf{trusted(it,"static.atlasacademy.io")}.orEmpty())
        }.distinctBy{it.number to it.id}
        require((1..3).all{n->skills.any{it.number==n}}){"3つのスキル情報がありません"}
        return VisualServantChoice(name,face.takeIf{trusted(it,"static.atlasacademy.io")}.orEmpty(),skills)
    }
    private fun get(raw:String,host:String,limit:Int):ByteArray{
        require(trusted(raw,host))
        val c=URL(raw).openConnection() as HttpsURLConnection
        try{
            c.instanceFollowRedirects=false;c.connectTimeout=10000;c.readTimeout=15000
            require(c.responseCode==200){"HTTP "+c.responseCode}
            return c.inputStream.use{input->
                val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192)
                while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<=limit){"サイズ超過"};out.write(buf,0,n)}
                out.toByteArray()
            }
        }finally{c.disconnect()}
    }
    @Synchronized fun catalog(context:Context):List<AtlasImport.Entry>{
        val file=File(context.filesDir,"visual_servant_catalog_v1.json")
        if(file.isFile&&System.currentTimeMillis()-file.lastModified() in 0..604800000L&&file.length()<=12_000_000){
            runCatching{AtlasImport.catalog(file.readText(),false)}.getOrNull()?.let{return it}
        }
        val bytes=get(AtlasImport.SERVANTS,"api.atlasacademy.io",12_000_000)
        val parsed=AtlasImport.catalog(bytes.toString(Charsets.UTF_8),false)
        val tmp=File.createTempFile("catalog_",".tmp",context.filesDir)
        try{tmp.writeBytes(bytes);check(tmp.renameTo(file))}finally{tmp.delete()}
        return parsed
    }
    fun servant(number:Long):VisualServantChoice{
        require(number>0)
        return parse(get("https://api.atlasacademy.io/nice/JP/servant/"+number,"api.atlasacademy.io",12_000_000).toString(Charsets.UTF_8))
    }
    @Synchronized fun localAsset(context:Context,raw:String):String{
        if(raw.isBlank())return ""
        require(trusted(raw,"static.atlasacademy.io"))
        val dir=File(context.filesDir,"visual_assets_v1").apply{mkdirs()}
        val key=MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString(""){ "%02x".format(it.toInt() and 255) }
        val file=File(dir,key+".png")
        if(!file.isFile){
            val bytes=get(raw,"static.atlasacademy.io",2_000_000)
            val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
            require(opts.outWidth in 1..2048&&opts.outHeight in 1..2048){"画像形式未対応"}
            val existing=dir.listFiles()?.filter{it.isFile}.orEmpty()
            require(existing.size<2000&&existing.sumOf{it.length()}+bytes.size<=100_000_000L){"画像キャッシュ上限"}
            val tmp=File.createTempFile("visual_",".tmp",dir)
            try{tmp.writeBytes(bytes);check(tmp.renameTo(file))}finally{tmp.delete()}
        }
        return Uri.fromFile(file).toString()
    }
}
