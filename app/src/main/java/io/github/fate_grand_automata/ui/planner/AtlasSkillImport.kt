package io.github.fate_grand_automata.ui.planner

import org.json.JSONObject

object AtlasSkillImport {
    data class Reference(val servant: String, val entries: List<String>)
    fun parse(text: String, level: Int, npLevel: Int): Reference {
        require(text.length <= 12_000_000 && level in 1..10 && npLevel in 1..5)
        val root = JSONObject(text)
        val name = root.getString("name")
        require(root.getLong("id") > 0 && name.isNotBlank())
        val lines = mutableListOf<String>()
        for (section in listOf("skills", "noblePhantasms")) {
            val list = root.getJSONArray(section)
            require(list.length() <= 100)
            for (i in 0 until list.length()) {
                val skill = list.getJSONObject(i)
                val id = skill.getLong("id")
                val number = skill.optInt("num", 0)
                val selectedLevel = if (section == "skills") level else npLevel
                lines += (if (section == "skills") "スキル $number" else "宝具") + "：" + skill.getString("name") + " (ID $id / Lv.$selectedLevel / 強化状態未照合)"
                val funcs = skill.getJSONArray("functions")
                require(funcs.length() <= 200)
                for (j in 0 until funcs.length()) {
                    val f = funcs.getJSONObject(j)
                    val v = f.optJSONArray("svals")?.optJSONObject(selectedLevel - 1)
                    val buffs = f.optJSONArray("buffs")
                    val types = (0 until (buffs?.length() ?: 0)).map { buffs!!.getJSONObject(it).getString("type") }
                    val extra = v?.keys()?.asSequence()?.toSet().orEmpty() - setOf("Rate", "Value", "Turn", "Count")
                    val conditions = listOf("functvals", "funcquestTvals", "funcGroup").any { (f.optJSONArray(it)?.length() ?: 0) > 0 }
                    fun number(key: String) = v?.takeIf { it.has(key) && !it.isNull(key) }?.getInt(key)
                    val e = SkillReference.inspect(RawSkillEffect(f.getString("funcType"),f.optString("funcTargetType"),f.optString("funcTargetTeam"),
                        number("Value"),number("Rate"),number("Turn"),number("Count"),types,extra,conditions))
                    lines += "  " + e.label + " " + (e.percent?.let { "$it%" } ?: "数値未対応") + " / " + e.target + (e.turns?.let { " / " + it + "T" } ?: "") + (if(e.review) " / 要確認" else " / 基本形式（実戦未検証）")
                }
            }
        }
        return Reference(name, lines)
    }
}
