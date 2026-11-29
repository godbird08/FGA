package io.github.fate_grand_automata.ui.planner

import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/** Public data only. No account identifiers, owned inventory, game traffic or background requests. */
object QuestLookup {
    data class Hit(val id: Long, val phase: Int, val name: String, val spot: String,
        val war: String, val ap: Int?, val type: String, val afterClear: String, val closedAt: Long?)
    fun searchUrl(name: String): String {
        val q=name.trim()
        require(q.length in 1..100) { "クエスト名を1〜100文字で入力" }
        return "https://api.atlasacademy.io/basic/JP/quest/phase/search?name="+URLEncoder.encode(q,"UTF-8")
    }
    fun phaseUrl(id: Long, phase: Int, hash: String? = null): String {
        require(id>0 && phase in 1..999)
        return "https://api.atlasacademy.io/nice/JP/quest/$id/$phase"+(hash?.let{require(it.length in 1..200);"?hash="+URLEncoder.encode(it,"UTF-8")}?:"")
    }
    fun parseSearch(raw: String): List<Hit> {
        require(raw.length<=12_000_000)
        val a=JSONArray(raw)
        require(a.length()<=15000) { "検索結果が多すぎます" }
        return (0 until a.length()).map { i ->
            val x=a.getJSONObject(i)
            val h=Hit(x.getLong("id"),x.getInt("phase"),x.getString("name"),
                x.optString("spotName"),x.optString("warLongName"),
                x.optInt("consume",-1).takeIf { x.optString("consumeType")=="ap" && it>=0 },
                x.optString("type"),x.optString("afterClear"),x.optLong("closedAt",-1).takeIf { it>=0 })
            require(h.id>0 && h.phase in 1..999 && h.name.isNotBlank())
            h
        }.distinctBy { it.id to it.phase }
    }
    fun ranked(hits:List<Hit>,query:String,now:Long):List<Hit> = hits.sortedWith(compareBy<Hit>{it.closedAt?.let{t->t in 1..now}==true}.thenBy{it.afterClear !in setOf("repeatFirst","repeatLast","resetInterval")}.thenBy{it.name!=query.trim()}.thenByDescending{it.id}.thenByDescending{it.phase})
    fun parsePhase(raw:String,hit:Hit): AtlasImport.QuestPreview {
        val x=JSONObject(raw)
        require(x.getLong("id")==hit.id && x.getInt("phase")==hit.phase) { "選択したクエストと一致しません" }
        return AtlasImport.quest(raw)
    }
    private fun get(url:String):String {
        val target=URL(url)
        require(target.protocol=="https" && target.host=="api.atlasacademy.io" && target.port==-1)
        val c=target.openConnection() as HttpsURLConnection
        try {
            c.instanceFollowRedirects=false
            c.connectTimeout=10000; c.readTimeout=15000
            c.requestMethod="GET"
            c.setRequestProperty("Accept","application/json")
            require(c.responseCode==200) { "Atlas API HTTP "+c.responseCode }
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                val out=StringBuilder();val buf=CharArray(8192)
                while(true){
                    val n=r.read(buf);if(n<0)break
                    require(out.length+n<=12_000_000) { "応答サイズ超過" }
                    out.append(buf,0,n)
                }
                out.toString()
            }
        } finally { c.disconnect() }
    }
    fun search(name:String)=parseSearch(get(searchUrl(name)))
    fun latestWithEnemies()=parseSearch(get("https://api.atlasacademy.io/basic/JP/quest/phase/latestEnemyData"))
    fun phase(hit:Hit):AtlasImport.QuestPreview=parsePhase(phaseRaw(hit),hit)
    fun phaseRaw(hit:Hit):String{
        val raw=get(phaseUrl(hit.id,hit.phase))
        val root=JSONObject(raw)
        require(root.getLong("id")==hit.id && root.getInt("phase")==hit.phase)
        val hashes=root.optJSONArray("availableEnemyHashes")
        val stages=root.optJSONArray("stages")
        val missing=if(stages==null)true else stages.length()==0||(0 until stages.length()).any{(stages.getJSONObject(it).optJSONArray("enemies")?.length()?:0)==0}
        if(missing && hashes?.length()==1){
            val h=hashes.getString(0)
            val selected=get(phaseUrl(hit.id,hit.phase,h))
            require(JSONObject(selected).optString("enemyHash")==h){"敵構成の識別子が一致しません"}
            parsePhase(selected,hit)
            return selected
        }
        parsePhase(raw,hit)
        return raw
    }
}
