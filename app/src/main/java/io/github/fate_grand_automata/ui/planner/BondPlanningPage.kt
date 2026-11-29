package io.github.fate_grand_automata.ui.planner

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BondPlanningPage(onDismiss:()->Unit) {
    val context=LocalContext.current
    val source=remember(context){context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)}
    val prefs=remember(context){context.getSharedPreferences("local_bond_planner_v1",Context.MODE_PRIVATE)}
    val scope=rememberCoroutineScope()
    var total by remember{mutableStateOf(prefs.getString("cost","").orEmpty())}
    var members by remember{mutableStateOf(prefs.getString("members",null)?:runCatching{
        PlannerText.roster(source.getString("roster","").orEmpty()).joinToString("\n"){it.name+"|"+(it.details.cost?.toString()?:"")+"|0"}
    }.getOrDefault(""))}
    var ce by remember{mutableStateOf(prefs.getString("ce",null)?:runCatching{
        PlannerText.ce(source.getString("ce","").orEmpty()).joinToString("\n"){it.name+"|"+(it.details.cost?.toString()?:"")+"|0"}
    }.getOrDefault(""))}
    var eventName by remember{mutableStateOf(prefs.getString("event_name","").orEmpty())}
    var eventMode by remember{mutableStateOf(false)}
    var bonusFirst by remember{mutableStateOf(prefs.getBoolean("bonus_first",false))}
    var busy by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf("")}
    var candidates by remember{mutableStateOf(emptyList<SlotPlan>())}
    var slot by remember{mutableStateOf("10")}
    var pending by remember{mutableStateOf<SlotPlan?>(null)}
    val slotStore=remember(context){SlotPlanStore(context)}
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("3T候補＋絆育成・後衛編成")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("保存した所持・クエスト情報から前衛3騎の候補を探索。後衛は自前2騎＋フレンド1騎を想定。絆礼装・編成コストを考慮します。手動編成用でゲーム操作はしません。")
            Text("先に編成候補ページで所持データとクエストを保存してください。")
            OutlinedTextField(total,{total=it;result="";candidates=emptyList();pending=null},label={Text("編成コスト上限")},enabled=!busy,singleLine=true)
            Text("名前|コスト|育成優先度（0〜100）。前衛候補と後衛に入れたい騎を登録。コスト空欄は探索から除外します。")
            OutlinedTextField(members,{members=it;result="";candidates=emptyList();pending=null},enabled=!busy,label={Text("サーヴァント")},modifier=Modifier.fillMaxWidth(),minLines=3)
            TextButton(enabled=!busy,onClick={eventMode=!eventMode;result="";candidates=emptyList();pending=null}){Text(if(eventMode)"イベント報酬優先：ON" else "イベント報酬優先：OFF")}
            if(eventMode)OutlinedTextField(eventName,{eventName=it;result="";candidates=emptyList();pending=null},label={Text("イベント名・対象素材1種")},enabled=!busy,singleLine=true)
            Text("名前|コスト|絆ボーナス%|イベント素材1枠の加算数（任意、凸状態別）。所持礼装と同じ名前を使用。枚数は所持データから取得。イベント変更時は加算値を再確認。")
            OutlinedTextField(ce,{ce=it;result="";candidates=emptyList();pending=null},enabled=!busy,label={Text("礼装")},modifier=Modifier.fillMaxWidth(),minLines=3)
            TextButton(enabled=!busy,onClick={bonusFirst=!bonusFirst;result="";candidates=emptyList();pending=null}){Text(if(bonusFirst)"優先：絆ボーナス" else "優先：育成したい騎")}
            Button(enabled=!busy,onClick={
                val t=total;val m=members;val e=ce;val b=bonusFirst;val ev=eventMode;val en=eventName
                busy=true;result="";candidates=emptyList();pending=null
                scope.launch{
                    try{
                        val output=withContext(Dispatchers.Default){
                            val cap=t.toInt();require(cap in 1..200)
                            require(!ev||en.isNotBlank()){"イベント名と素材を指定してください"}
                            val owned=PlannerText.roster(source.getString("roster","").orEmpty())
                            val equips=PlannerText.ce(source.getString("ce","").orEmpty())
                            val quest=PlannerText.quest(source.getString("quest","").orEmpty())
                            val bm=BondPlanning.members(m);val be=BondPlanning.equipment(e,equips)
                            require(bm.map{it.name}.distinct().size==bm.size && be.map{it.name}.distinct().size==be.size)
                            val eligible=owned.filter{a->bm.any{it.name==a.name}}
                            val eligibleCe=equips.filter{a->be.any{it.name==a.name}}
                            require(eligible.size>=3&&eligibleCe.isNotEmpty()){"コスト確認済みの前衛候補3騎・礼装1種以上が必要です"}
                            val drops=if(ev)be.associate{it.name to it.eventDrop} else emptyMap()
                            val matrix=if(ev)EventDamageStore(context).readMatching(source.getString("roster","").orEmpty(),source.getString("ce","").orEmpty(),source.getString("quest","").orEmpty(),en) else emptyMap()
                            val costs=bm.associate{it.name to it.cost};val ceCosts=be.associate{it.name to it.cost}
                            val search=PartySearch.search(eligible,eligibleCe,quest,eventDrops=drops,damageByEquip=matrix,frontCost={a,c->a.sumOf{costs.getValue(it.name)}+c.sumOf{ceCosts.getValue(it.name)}<=cap})
                            val plans=search.options.mapNotNull{p->
                                val cost=p.attackers.sumOf{a->bm.first{it.name==a.name}.cost}+p.ces.sumOf{a->be.first{it.name==a.name}.cost}
                                if(cost>cap)null else BondPlanning.rear(p.attackers.map{it.name}.toSet(),p.ces.groupingBy{it.name}.eachCount(),bm,be,cap-cost,preferBondBonus=b,preferEvent=ev)?.let{Triple(p,it,cost)}
                            }.sortedWith(compareBy<Triple<PartyOption,BondRear,Int>>{it.first.unknownDamage}.thenByDescending{if(ev)it.second.eventDrop+it.first.ces.sumOf{ce->drops[ce.name]?:0} else 0}.thenByDescending{if(b)it.second.bonus else it.second.priority}.thenByDescending{if(b)it.second.priority else it.second.bonus})
                            val info="コスト未確認除外 "+(owned.size-eligible.size)+"騎 / "+(equips.size-eligibleCe.size)+"礼装\n探索 "+search.examined+"件 / 前衛上位10候補のみ評価 / 礼装別火力 "+matrix.size+"件反映"+(if(search.truncated)" / 探索上限到達" else "")+"\n"
                            val description=info+if(plans.isEmpty())"条件内の候補なし。3T不可とは断定できません。" else plans.take(5).mapIndexed{i,(p,r,c)->
                                "候補 "+(i+1)+" / 火力未確認 "+p.unknownDamage+" Wave\n"+
                                p.attackers.mapIndexed{w,a->"W"+(w+1)+" "+a.name+" / "+p.ces[w].name+" / NP "+p.np.totals[w]+"%"}.joinToString("\n")+
                                "\n後衛："+r.members.mapIndexed{j,a->a.name+" / "+(r.equipment.getOrNull(j)?.name?:"礼装なし")}.joinToString("、")+
                                "\nフレンド：後衛で別途選択\nコスト "+(r.cost+c)+"/"+cap+" / 後衛絆加算 +"+r.bonus+"%（フレンド除外）"+(if(ev)" / "+en+" 1ドロップ枠あたり +"+(r.eventDrop+p.ces.sumOf{drops[it.name]?:0})+"（フレンド除外）" else "")
                            }.joinToString("\n\n")
                            val options=plans.take(5).map{(p,r,c)->SlotPlan(quest.name,p.attackers.mapIndexed{j,a->SlotMember(a.name,p.ces[j].name)} + r.members.mapIndexed{j,a->SlotMember(a.name,r.equipment.getOrNull(j)?.name.orEmpty())}+SlotMember("フレンド（後衛）","要確認",true),p.unknownDamage,c+r.cost,if(ev)en else "",if(ev)r.eventDrop+p.ces.sumOf{drops[it.name]?:0}else 0,r.bonus, p.np.targets.mapIndexedNotNull{j,target->target?.let{p.attackers[j].name+" → "+p.attackers[it].name}},System.currentTimeMillis())}
                            description to options
                        }
                        result=output.first;candidates=output.second
                        prefs.edit().putString("cost",t).putString("members",m).putString("ce",e).putBoolean("bonus_first",b).putString("event_name",en).apply()
                    }catch(ex:CancellationException){throw ex}catch(ex:Exception){result="入力エラー："+ex.message.orEmpty()}finally{busy=false}
                }
            }){Text(if(busy)"探索中" else "編成を提案")}
            Text(result)
            if(candidates.isNotEmpty()){
                OutlinedTextField(slot,{slot=it;pending=null},label={Text("保存先 PARTY 1〜15")},singleLine=true,enabled=!busy)
                candidates.forEachIndexed{i,plan->
                    Button(enabled=!busy&&(slot.toIntOrNull()?:0) in 1..15,onClick={pending=plan}){Text("候補 "+(i+1)+" を保存先に割当")}
                }
                pending?.let{plan->
                    val number=slot.toIntOrNull()
                    if(number!=null&&number in 1..15){
                        Text(if(runCatching{slotStore.read(number)}.getOrNull()!=null)"既存のローカル計画を置換します。ゲーム内編成は変更しません。" else "このPARTY番号にローカル計画を保存します。")
                        plan.members.forEachIndexed{i,m->Text((i+1).toString()+" "+m.name+" / "+m.ce)}
                        Button(onClick={
                            result=runCatching{slotStore.save(number,plan); "PARTY "+number+" の計画を保存しました。照合画面で確認してください。"}.getOrElse{"保存失敗："+it.message.orEmpty()}
                            pending=null
                        }){Text("確認して計画を保存")}
                    }
                }
            }
            Text("候補は前衛3騎が各1回宝具を使うモデルのみ。宝具連射・交代・敵ギミック・実際の所要時間は未評価。イベント攻撃特効は別画面で確認済みの礼装別最低火力だけ反映します。後衛の優先度と絆ボーナスは入力値に依存します。")
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}
