package io.github.fate_grand_automata.ui.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FriendSupportDialog(previous:FriendSupportSpec?,onSave:(FriendSupportSpec?)->Unit,onDismiss:()->Unit){
    val context=LocalContext.current
    var catalog by remember{mutableStateOf<IntegratedAutoPlan.Catalog?>(null)}
    var error by remember{mutableStateOf("")}
    var query by remember{mutableStateOf(previous?.name.orEmpty())}
    var selected by remember{mutableStateOf(previous?.id)}
    var ids by remember{mutableStateOf<List<Long?>>(previous?.skillIds?:List(3){null})}
    var lv by remember{mutableStateOf(previous?.levels?.map{it.toString()}?:List(3){"10"})}
    var ce by remember{mutableStateOf(previous?.ce.orEmpty())}
    LaunchedEffect(Unit){
        try{catalog=withContext(Dispatchers.IO){context.assets.open("planner_reference.json").bufferedReader().use{IntegratedAutoPlan.catalog(it.readText())}}}
        catch(e:Exception){error="公開参照読込失敗: "+e.message.orEmpty()}
    }
    val chosen=catalog?.servants?.singleOrNull{it.optLong("id")==selected}
    val skillList=chosen?.optJSONArray("skills")
    val skills=List(skillList?.length()?:0){i->skillList!!.getJSONObject(i)}
    val valid=chosen!=null&&ids.all{it!=null}&&lv.all{(it.toIntOrNull()?:0) in 1..10}
    AlertDialog(onDismissRequest=onDismiss,title={Text("フレンド支援候補")},text={
        Column(Modifier.heightIn(max=500.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("公開データで試算する候補です。実際に借りられるか、強化状態・スキルLv・礼装はゲーム画面で確認してください。フレンドは支援役のみ、宝具・礼装効果は計算しません。")
            OutlinedTextField(query,{query=it;selected=null;ids=List(3){null}},label={Text("サーヴァント名")},singleLine=true)
            if(catalog==null&&error.isBlank())Text("公開参照読込中")
            if(chosen==null&&query.isNotBlank())catalog?.servants?.filter{it.optString("name").contains(query,true)}?.take(20)?.forEach{x->
                TextButton(onClick={
                    selected=x.optLong("id");query=x.optString("name")
                    val ar=x.optJSONArray("skills")
                    val all=List(ar?.length()?:0){i->ar!!.getJSONObject(i)}
                    ids=(1..3).map{n->all.filter{it.optInt("num")==n}.distinctBy{it.optLong("id")}.singleOrNull()?.optLong("id")}
                }){Text(x.optString("name")+" / "+x.optString("className"))}
            }
            if(chosen!=null){
                (1..3).forEach{n->
                    Text("スキル "+n+"（借りる個体の強化版を選択）")
                    skills.filter{it.optInt("num")==n}.distinctBy{it.optLong("id")}.forEach{s->
                        Row{
                            RadioButton(selected=ids[n-1]==s.optLong("id"),onClick={ids=ids.toMutableList().also{it[n-1]=s.optLong("id")}})
                            Column(Modifier.weight(1f)){Text(s.optString("name")+" / ID "+s.optLong("id"));Text(s.optString("detail").take(240),style=MaterialTheme.typography.bodySmall)}
                        }
                    }
                    OutlinedTextField(lv[n-1],{value->lv=lv.toMutableList().also{it[n-1]=value.take(2)}},label={Text("スキル "+n+" Lv（初期値10は仮定）")},singleLine=true)
                }
                OutlinedTextField(ce,{ce=it.take(300)},label={Text("礼装名（照合用・任意）")},singleLine=true)
            }
            Text(error)
            TextButton(onClick={onSave(null)}){Text("フレンド前衛候補を解除")}
        }
    },confirmButton={TextButton(enabled=valid,onClick={
        runCatching{
            val spec=FriendSupportSpec(chosen!!.optLong("id"),chosen.optString("name"),lv.map{it.toInt()},ids.filterNotNull(),ce)
            spec.asSupport(chosen)
            spec
        }.onSuccess{onSave(it)}.onFailure{error="計算対象外: "+it.message.orEmpty()}
    }){Text("この条件で探索")}},dismissButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
