package io.github.fate_grand_automata.ui.planner

data class OwnedAttacker(val name: String, val level: Int, val np: Int, val skills: String,
    val self: Int?, val append: Int?, val target: Int?, val lowerDamage: List<Int?>, val party: Int? = null) {
    init {
        require(name.isNotBlank() && level in 1..120 && np in 1..5)
        require(skills.matches(Regex("(?:10|[1-9]|\\?)/(?:10|[1-9]|\\?)/(?:10|[1-9]|\\?)")))
        require(listOf(self, append, target, party).all { it == null || it in 0..100 })
        require(lowerDamage.size == 3 && lowerDamage.all { it == null || it >= 0 })
    }
}
data class OwnedCe(val name: String, val initial: Int, val count: Int) {
    init { require(name.isNotBlank() && initial in 0..100 && count in 1..999) }
}
data class QuestWaves(val name: String, val hp: List<List<Int>>) {
    init { require(name.isNotBlank() && hp.size == 3 && hp.all { w -> w.size in 1..6 && w.all { it > 0 } }) }
}
data class PartyOption(val attackers: List<OwnedAttacker>, val ces: List<OwnedCe>,
    val np: NpCheckResult, val unknownDamage: Int, val minMargin: Long?)
data class SearchResult(val options: List<PartyOption>, val examined: Int, val truncated: Boolean)
object PartySearch {
    fun search(roster: List<OwnedAttacker>, ce: List<OwnedCe>, quest: QuestWaves, budget: Int = 100_000, eventDrops: Map<String,Int> = emptyMap(), damageByEquip: Map<EquipDamageKey,Int> = emptyMap(), frontCost: ((List<OwnedAttacker>,List<OwnedCe>)->Boolean)? = null): SearchResult {
        require(roster.size in 3..40 && ce.size in 1..30 && budget in 1..100_000)
        require(roster.map { it.name }.distinct().size == roster.size && ce.map { it.name }.distinct().size == ce.size)
        val waves = quest.hp.map { it.maxOrNull()!! }
        fun low(a:OwnedAttacker,c:OwnedCe,w:Int):Int? = damageByEquip[EquipDamageKey(a.name,c.name,w+1)] ?: a.lowerDamage[w]
        val candidates = waves.mapIndexed { i, hp -> roster.filter { a -> ce.any{c->low(a,c,i)?.let { it >= hp } != false} }
            .sortedWith(compareBy<OwnedAttacker> { it.lowerDamage[i] == null }.thenByDescending { it.lowerDamage[i] ?: 0 }) }
        val sortedCe = ce.sortedWith(compareByDescending<OwnedCe> { eventDrops[it.name] ?: 0 }.thenByDescending { it.initial })
        val options = mutableListOf<PartyOption>()
        val compare = compareBy<PartyOption> { it.unknownDamage }
            .thenByDescending { p -> p.ces.sumOf { eventDrops[it.name] ?: 0 } }
            .thenByDescending { it.minMargin ?: Long.MIN_VALUE }.thenByDescending { it.np.totals.sum() }
        if (ce.sumOf { it.count } < 3) return SearchResult(emptyList(), 0, false)
        var examined = 0
        var truncated = false
        outer@ for (a in candidates[0]) for (b in candidates[1]) for (c in candidates[2]) {
            if (a.name == b.name || a.name == c.name || b.name == c.name) continue
            val party = listOf(a,b,c)
            for (x in sortedCe) for (y in sortedCe) for (z in sortedCe) {
                if (examined >= budget) { truncated = true; break@outer }
                examined++
                val equips = listOf(x,y,z)
                if (equips.groupingBy { it.name }.eachCount().any { (name,n) -> n > ce.first { it.name == name }.count }) continue
                if (frontCost?.invoke(party,equips)==false) continue
                val margins = party.mapIndexed { i,s -> low(s,equips[i],i)?.toLong()?.minus(waves[i]) }
                if(margins.any{it!=null&&it<0})continue
                val input = party.mapIndexed { i,s -> NpInput(s.name, equips[i].initial, s.self ?: 0, s.append ?: 0, s.target ?: 0, s.party ?: 0) }
                val np = NpCheck.calculate(input)
                if (!np.feasible) continue
                val option = PartyOption(party, equips, np, margins.count { it == null }, margins.filterNotNull().minOrNull())
                options.add(option)
                options.sortWith(compare)
                if (options.size > 10) options.removeAt(options.lastIndex)
            }
        }
        return SearchResult(options.toList(), examined, truncated)
    }
}
object PlannerText {
    private fun rows(text: String) = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith('#') }.toList()
    private fun fields(line: String, size: Int): List<String> = line.split('|').map { it.trim() }.also { require(it.size == size) { "列数: $line" } }
    private fun maybe(s: String) = if (s == "?") null else s.toInt()
    fun clearDamage(text: String): String = text.lineSequence().joinToString("\n") { line ->
        if (line.isBlank() || line.trimStart().startsWith('#')) line else {
            val f = line.split('|')
            if (f.size in 10..11) (f.take(7) + listOf("?", "?", "?") + f.drop(10)).joinToString("|") else line
        }
    }
    fun roster(text: String) = rows(text).map { line -> val f = line.split('|').map { it.trim() }; require(f.size in 10..11) { "所持アタッカーの列数: $line" }
        OwnedAttacker(f[0], f[1].toInt(), f[2].toInt(), f[3], maybe(f[4]),maybe(f[5]),maybe(f[6]),f.subList(7,10).map(::maybe),f.getOrNull(10)?.let(::maybe)) }
    /** Apply an explicitly selected skill reference to a single exact-name roster entry.
     * No ownership or skill upgrade inference; invalidate existing cross-party damage assumptions. */
    fun applyChargeReference(text: String, ref: ChargeReference): String {
        require(ref.canTransfer) { "未対応効果・複数対象・範囲外の値があります" }
        val owned = roster(text)
        val matches = owned.filter { it.name == ref.name }
        require(matches.size == 1) { "同じ名前の所持データが1件必要です" }
        require(matches.single().skills == ref.levels.joinToString("/")) { "所持データとスキルLvが一致しません" }
        return clearDamage(text).lineSequence().joinToString("\n") { line ->
            if (line.isBlank() || line.trimStart().startsWith('#')) line else {
                val f = line.split('|').map { it.trim() }.toMutableList()
                if (f.first() != ref.name) line else {
                    require(f.size in 10..11)
                    f[4] = ref.self.toString()
                    f[6] = requireNotNull(ref.target).toString()
                    if (f.size == 10) f.add(ref.party.toString()) else f[10] = ref.party.toString()
                    f.joinToString("|")
                }
            }
        }.also { roster(it) }
    }
    fun ce(text: String) = rows(text).map { line -> val f = fields(line,3); OwnedCe(f[0],f[1].toInt(),f[2].toInt()) }
    fun quest(text: String): QuestWaves {
        val r = rows(text); require(r.size == 4) { "クエスト名と3 Waveが必要" }
        return QuestWaves(r[0],r.drop(1).map { line -> line.split(',').map { it.trim().toInt() } })
    }
}
data class PlannerBundle(val roster: String, val ce: String, val quest: String)
object PlannerBundleText {
    fun encode(bundle:PlannerBundle):String {
        val result="[roster]\n"+bundle.roster+"\n[ce]\n"+bundle.ce+"\n[quest]\n"+bundle.quest+"\n"
        parse(result)
        return result
    }
    fun parse(text: String): PlannerBundle {
        require(text.length <= 100_000) { "ファイルが大きすぎます" }
        val sections = linkedMapOf<String, MutableList<String>>()
        var current: MutableList<String>? = null
        for (line in text.removePrefix("\uFEFF").lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith('#')) continue
            if (trimmed in listOf("[roster]", "[ce]", "[quest]")) {
                require(!sections.containsKey(trimmed)) { "セクション重複" }
                current = mutableListOf(); sections[trimmed] = current
            } else { requireNotNull(current) { "セクションがありません" }.add(trimmed) }
        }
        require(sections.size == 3) { "roster・ce・questの3セクションが必要" }
        val b = PlannerBundle(sections.getValue("[roster]").joinToString("\n"), sections.getValue("[ce]").joinToString("\n"), sections.getValue("[quest]").joinToString("\n"))
        val r = PlannerText.roster(b.roster); val e = PlannerText.ce(b.ce); PlannerText.quest(b.quest)
        require(r.size in 3..40 && e.size in 1..30)
        require(r.map { it.name }.distinct().size == r.size && e.map { it.name }.distinct().size == e.size)
        return b
    }
}
