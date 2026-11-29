package io.github.fate_grand_automata.ui.planner

/** Optional user-confirmed metadata; null is unknown, never guessed. */
data class ServantDetails(val id:Long?=null,val cost:Int?=null,val fouAtk:Int?=null,val fouHp:Int?=null,
    val bond:Int?=null,val appendLevels:List<Int?> = List(5){null},
    val skillIds:List<Long?> = List(3){null},val npId:Long?=null){
    init{
        require(id==null||id>0);require(cost==null||cost in 0..30)
        require(fouAtk==null||fouAtk in 0..3000);require(fouHp==null||fouHp in 0..3000)
        require(bond==null||bond in 0..20)
        require(appendLevels.size==5&&appendLevels.all{it==null||it in 0..10})
        require(skillIds.size==3&&skillIds.all{it==null||it>0});require(npId==null||npId>0)
    }
    fun encode()=listOf(id,cost,fouAtk,fouHp,bond,appendLevels.joinToString("/"){it?.toString()?:"?"},skillIds.joinToString("/"){it?.toString()?:"?"},npId).joinToString(","){it?.toString()?:"?"}
}
data class CeDetails(val id:Long?=null,val cost:Int?=null,val lb:Int?=null,val level:Int?=null,val atk:Int?=null,val hp:Int?=null){
    init{require(id==null||id>0);require(cost==null||cost in 0..30);require(lb==null||lb in 0..4)
        require(level==null||level in 1..100);require(atk==null||atk in 0..10000);require(hp==null||hp in 0..10000)}
    fun encode()=listOf(id,cost,lb,level,atk,hp).joinToString(","){it?.toString()?:"?"}
}
object InventoryDetails {
    private fun <T> patch(s:String,old:T?,parse:(String)->T):T?=when(s.trim()){"?"->old;"-"->null;else->parse(s.trim())}
    private fun int(s:String,old:Int?)=patch(s,old,String::toInt)
    private fun long(s:String,old:Long?)=patch(s,old,String::toLong)
    fun servant(raw:String,old:ServantDetails=ServantDetails()):ServantDetails{
        if(raw.trim()=="?")return old
        val f=raw.split(',');require(f.size==8){"騎の追加情報は8項目"}
        fun <T> many(s:String,previous:List<T?>,parse:(String,T?)->T?):List<T?>{
            if(s.trim()=="?")return previous
            if(s.trim()=="-")return List(previous.size){null}
            val a=s.split('/');require(a.size==previous.size)
            return a.mapIndexed{i,v->parse(v,previous[i])}
        }
        return ServantDetails(long(f[0],old.id),int(f[1],old.cost),int(f[2],old.fouAtk),int(f[3],old.fouHp),
            int(f[4],old.bond),many(f[5],old.appendLevels,::int),many(f[6],old.skillIds,::long),long(f[7],old.npId))
    }
    fun ce(raw:String,old:CeDetails=CeDetails()):CeDetails{
        if(raw.trim()=="?")return old
        val f=raw.split(',');require(f.size==6){"礼装の追加情報は6項目"}
        return CeDetails(long(f[0],old.id),int(f[1],old.cost),int(f[2],old.lb),int(f[3],old.level),int(f[4],old.atk),int(f[5],old.hp))
    }
}
