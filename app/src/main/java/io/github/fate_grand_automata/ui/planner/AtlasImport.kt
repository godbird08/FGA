package io.github.fate_grand_automata.ui.planner

import org.json.JSONArray
import org.json.JSONObject

object AtlasImport {
    const val SERVANTS = "https://api.atlasacademy.io/export/JP/basic_servant.json"
    const val EQUIPMENT = "https://api.atlasacademy.io/export/JP/basic_equip.json"
    const val QUEST_PREFIX = "https://api.atlasacademy.io/nice/JP/quest/"
    data class Entry(val id: Long, val number: Int, val name: String, val category: String, val rarity: Int, val maxAtk: Int?)
    data class EnemyReference(val wave:Int,val name:String,val hp:Int,val clazz:String?,val attribute:String?,val traits:List<Int>?,val npRate:Double?=null)
    data class QuestPreview(val text: String, val warnings: List<String>,val enemies:List<EnemyReference> = emptyList())
    fun catalog(text: String, equipment: Boolean): List<Entry> {
        require(text.length <= 12_000_000)
        val root = JSONArray(text)
        require(root.length() in 1..15_000)
        val result = (0 until root.length()).mapNotNull { i ->
            val item = root.getJSONObject(i)
            val type = item.getString("type")
            if (if (equipment) type != "servantEquip" else type !in listOf("normal", "heroine")) return@mapNotNull null
            val id = item.getLong("id"); val no = item.getInt("collectionNo"); val name = item.getString("name")
            val rarity = item.getInt("rarity")
            require(id > 0 && no >= 0 && name.isNotBlank() && name.length <= 300 && rarity in 0..5)
            val atk = item.optInt("atkMax", -1).takeIf { it >= 0 }
            Entry(id,no,name,if (equipment) "礼装" else item.getString("className"),rarity,atk)
        }
        require(result.isNotEmpty() && result.map { it.id }.distinct().size == result.size) { "対象データなし、またはID重複" }
        return result.sortedBy { it.number }
    }
    fun quest(text: String): QuestPreview {
        require(text.length <= 12_000_000)
        val root = JSONObject(text)
        val name = root.getString("name").replace(Regex("[\\r\\n]+"), " ").trim()
        val id = root.getLong("id"); val phase = root.getInt("phase")
        require(name.isNotBlank() && name.length <= 300 && id > 0 && phase > 0)
        val stages = root.getJSONArray("stages"); require(stages.length() == 3) { "3 Waveのみ対応" }
        val warnings = mutableListOf("公開JSONの1構成のみ。敵変種・スクリプト・ブレイク・ギミック・特性は未検証。")
        if ((root.optJSONArray("availableEnemyHashes")?.length() ?: 0) > 1) warnings += "複数の敵構成あり：別構成を確認してください。"
        if ((root.optJSONArray("restrictions")?.length() ?: 0) > 0) warnings += "編成制限あり。"
        val details=mutableListOf<EnemyReference>()
        val waves = (0 until stages.length()).associate { i ->
            val stage = stages.getJSONObject(i); val wave = stage.getInt("wave")
            val enemies = stage.getJSONArray("enemies"); require(enemies.length()>0) { "Wave "+wave+" の敵データが公開APIにありません（別のPhase・クエストを選択）" }; require(enemies.length()<=6) { "敵数が未対応" }
            wave to (0 until enemies.length()).map { e ->
                val x=enemies.getJSONObject(e)
                val hp=x.getInt("hp");require(hp>0)
                val svt=x.optJSONObject("svt")
                fun field(key:String):String? = x.optString(key,"").takeIf{it.isNotBlank() && it!="null"}
                    ?: svt?.optString(key,"")?.takeIf{it.isNotBlank() && it!="null"}
                val traits=(x.optJSONArray("traits") ?: svt?.optJSONArray("traits"))?.let{arr ->
                    (0 until arr.length()).mapNotNull{j ->
                        val v=arr.opt(j)
                        when(v){is Number->v.toInt();is JSONObject->v.optInt("id",-1).takeIf{it>=0};else->null}
                    }.takeIf{it.size==arr.length()}
                }
                // Verified public NiceEnemy.serverMod.tdRate uses a 1000-point multiplier.
                val rawRate=x.optJSONObject("serverMod")?.opt("tdRate") as? Number
                val rate=rawRate?.toDouble()?.takeIf{it.isFinite()&&it in 0.0..5000.0&&it%1.0==0.0}?.div(1000.0)
                details+=EnemyReference(wave,field("name")?:"名称不明",hp,field("className"),field("attribute"),traits,rate)
                hp
            }
        }
        require(waves.keys == setOf(1,2,3)) { "Wave番号が不正" }
        val q = "$name [ID:$id Phase:$phase / 変種未確認]\n" + (1..3).joinToString("\n") { waves.getValue(it).joinToString(",") }
        PlannerText.quest(q)
        return QuestPreview(q,warnings,details.sortedBy{it.wave})
    }
}
