package io.github.fate_grand_automata.ui.planner

data class OwnedAttacker(val name: String, val level: Int, val np: Int, val skills: String,
    val self: Int?, val append: Int?, val target: Int?, val lowerDamage: List<Int?>, val party: Int? = null, val details:ServantDetails=ServantDetails(),val other:Int=0) {
    init {
        require(name.isNotBlank() && level in 1..120 && np in 1..5)
        require(skills.matches(Regex("(?:10|[1-9]|\\?)/(?:10|[1-9]|\\?)/(?:10|[1-9]|\\?)")))
        require(listOf(self, append, target, party).all { it == null || it in 0..100 })
        require(other in 0..100)
        require(lowerDamage.size == 3 && lowerDamage.all { it == null || it >= 0 })
    }
}
data class OwnedCe(val name: String, val initial: Int, val count: Int, val details:CeDetails=CeDetails(),val publicEffects:CeEffects?=null) {
    init { require(name.isNotBlank() && initial in 0..100 && count in 1..999) }
}
data class QuestWaves(val name: String, val hp: List<List<Int>>) {
    init { require(name.isNotBlank() && hp.size == 3 && hp.all { w -> w.size in 1..6 && w.all { it > 0 } }) }
}
data class PartyOption(val attackers: List<OwnedAttacker>, val ces: List<OwnedCe>,
    val np: NpCheckResult, val unknownDamage: Int, val minMargin: Long?)
data class SearchResult(val options: List<PartyOption>, val examined: Int, val truncated: Boolean)
object PartySearch {
    const val MAX_SERVANTS=500
    const val MAX_CE=1000
    private const val TOP_PAIRS=256
    private data class PairOption(val a:OwnedAttacker,val ce:OwnedCe,val margin:Long?,val np:Int,val drop:Int)
    fun search(roster: List<OwnedAttacker>, ce: List<OwnedCe>, quest: QuestWaves, budget: Int = 100_000, eventDrops: Map<String,Int> = emptyMap(), damageByEquip: Map<EquipDamageKey,Int> = emptyMap(), frontCost: ((List<OwnedAttacker>,List<OwnedCe>)->Boolean)? = null): SearchResult {
        require(roster.size in 3..MAX_SERVANTS && ce.size in 1..MAX_CE && budget in 1..100_000)
        require(roster.map { it.name }.distinct().size == roster.size && ce.map { it.name }.distinct().size == ce.size)
        if(ce.sumOf{it.count}<3)return SearchResult(emptyList(),0,false)
        val waves=quest.hp.map{it.maxOrNull()!!}
        val pc=compareBy<PairOption>{it.margin==null}.thenByDescending{it.drop}
            .thenByDescending{it.margin?:Long.MIN_VALUE}.thenByDescending{it.np}
            .thenBy{it.a.name}.thenBy{it.ce.name}
        val extra=roster.sortedByDescending{(it.party?:0)+(it.target?:0)+it.other}.take(3)
        var pruned=false
        val candidates=waves.mapIndexed{w,hp->
            val top=java.util.PriorityQueue<PairOption>(TOP_PAIRS,pc.reversed())
            val perAttacker=mutableListOf<PairOption>()
            var count=0
            for(a in roster){
                val own=(a.self?:0)+(a.append?:0)+(a.party?:0)+(a.target?:0)
                val optimistic=own+extra.filter{it.name!=a.name}.take(2).sumOf{(it.party?:0)+(it.target?:0)+it.other}
                var best:PairOption?=null
                for(c in ce){
                    if(c.initial+optimistic<100)continue
                    val low=damageByEquip[EquipDamageKey(a.name,c.name,w+1)]?:a.lowerDamage[w]
                    val margin=low?.toLong()?.minus(hp)
                    if(margin!=null&&margin<0)continue
                    val pair=PairOption(a,c,margin,c.initial+own,eventDrops[c.name]?:0)
                    count++
                    if(best==null||pc.compare(pair,best)<0)best=pair
                    if(top.size<TOP_PAIRS)top.add(pair)
                    else if(pc.compare(pair,top.peek())<0){top.poll();top.add(pair)}
                }
                best?.let{perAttacker+=it}
            }
            val leaders=perAttacker.sortedWith(pc)
            val keys=leaders.map{it.a.name to it.ce.name}.toHashSet()
            // Preserve distinct attackers early even when equal-score CE variants dominate.
            val retained=leaders+top.toList().filter{(it.a.name to it.ce.name) !in keys}.sortedWith(pc)
            if(retained.size<count)pruned=true
            retained
        }
        if(candidates.any{it.isEmpty()})return SearchResult(emptyList(),0,pruned)
        val options=mutableListOf<PartyOption>()
        val compare=compareBy<PartyOption>{it.unknownDamage}
            .thenByDescending{p->p.ces.sumOf{eventDrops[it.name]?:0}}
            .thenByDescending{it.minMargin?:Long.MIN_VALUE}.thenByDescending{it.np.totals.sum()}
        var examined=0;var truncated=pruned
        val (xs,ys,zs)=candidates
        // Diagonal traversal explores all three waves rather than exhausting the budget on one first attacker.
        outer@ for(sum in 0..xs.lastIndex+ys.lastIndex+zs.lastIndex){
            for(i in maxOf(0,sum-ys.lastIndex-zs.lastIndex)..minOf(xs.lastIndex,sum)){
                for(j in maxOf(0,sum-i-zs.lastIndex)..minOf(ys.lastIndex,sum-i)){
                    val k=sum-i-j
                    if(examined>=budget){truncated=true;break@outer}
                    examined++
                    val pairs=listOf(xs[i],ys[j],zs[k])
                    val party=pairs.map{it.a}
                    if(party.map{it.name}.distinct().size!=3)continue
                    val equips=pairs.map{it.ce}
                    if(equips.groupingBy{it.name}.eachCount().any{(name,n)->n>equips.first{it.name==name}.count})continue
                    if(frontCost?.invoke(party,equips)==false)continue
                    val np=NpCheck.calculate(party.mapIndexed{idx,s->NpInput(s.name,equips[idx].initial,s.self?:0,s.append?:0,s.target?:0,s.party?:0,s.other)})
                    if(!np.feasible)continue
                    val margins=pairs.map{it.margin}
                    val option=PartyOption(party,equips,np,margins.count{it==null},margins.filterNotNull().minOrNull())
                    options.add(option);options.sortWith(compare)
                    if(options.size>10)options.removeAt(options.lastIndex)
                }
            }
        }
        return SearchResult(options.toList(),examined,truncated)
    }
}
object PlannerText {
    private fun rows(text: String) = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith('#') }.toList()
    private fun fields(line: String, size: Int): List<String> = line.split('|').map { it.trim() }.also { require(it.size == size) { "列数: $line" } }
    private fun maybe(s: String) = if (s == "?") null else s.toInt()
    fun clearDamage(text: String): String = text.lineSequence().joinToString("\n") { line ->
        if (line.isBlank() || line.trimStart().startsWith('#')) line else {
            val f = line.split('|')
            if (f.size in 10..12) (f.take(7) + listOf("?", "?", "?") + f.drop(10)).joinToString("|") else line
        }
    }
    fun roster(text: String) = rows(text).map { line -> val f = line.split('|').map { it.trim() }; require(f.size in 10..12) { "所持アタッカーの列数: $line" }
        OwnedAttacker(f[0], f[1].toInt(), f[2].toInt(), f[3], maybe(f[4]),maybe(f[5]),maybe(f[6]),f.subList(7,10).map(::maybe),f.getOrNull(10)?.let(::maybe),f.getOrNull(11)?.let{InventoryDetails.servant(it)}?:ServantDetails()) }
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
                    require(f.size in 10..12)
                    f[4] = ref.self.toString()
                    f[6] = requireNotNull(ref.target).toString()
                    if (f.size == 10) f.add(ref.party.toString()) else f[10] = ref.party.toString()
                    f.joinToString("|")
                }
            }
        }.also { roster(it) }
    }
    fun ce(text: String) = rows(text).map { line -> val f=line.split('|').map{it.trim()};require(f.size in 3..4);OwnedCe(f[0],maybe(f[1])?:0,f[2].toInt(),f.getOrNull(3)?.let{InventoryDetails.ce(it)}?:CeDetails()) }
    fun formatRoster(a:OwnedAttacker):String{
        fun n(v:Int?)=v?.toString()?:"?"
        val base=listOf(a.name,a.level,a.np,a.skills,n(a.self),n(a.append),n(a.target),n(a.lowerDamage[0]),n(a.lowerDamage[1]),n(a.lowerDamage[2]),n(a.party)).joinToString("|")
        return if(a.details==ServantDetails())base else base+"|"+a.details.encode()
    }
    fun formatCe(a:OwnedCe):String{
        val base=a.name+"|"+a.initial+"|"+a.count
        return if(a.details==CeDetails())base else base+"|"+a.details.encode()
    }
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
        require(r.size in 3..PartySearch.MAX_SERVANTS && e.size in 1..PartySearch.MAX_CE)
        require(r.map { it.name }.distinct().size == r.size && e.map { it.name }.distinct().size == e.size)
        return b
    }
}
