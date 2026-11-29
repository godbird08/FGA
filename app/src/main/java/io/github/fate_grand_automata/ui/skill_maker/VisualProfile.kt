package io.github.fate_grand_automata.ui.skill_maker

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.fate_grand_automata.ui.planner.SlotPlanStore
import io.github.fate_grand_automata.ui.planner.PlannerText
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.*

/** Display-only annotations per existing battle config. No game input or network requests. */
data class VisualProfile(val name:String="",val detail:String="",val portrait:String="",val skills:List<String> = List(3){""},val effects:List<String> = List(3){""},val icons:List<String> = List(3){""},val npName:String="",val npDetail:String="",val npIcon:String=""){
    init { require(name.length<=100&&detail.length<=200&&skills.size==3&&effects.size==3&&skills.all{it.length<=100}&&effects.all{it.length<=500}); require(validVisualUri(portrait)&&icons.size==3&&icons.all(::validVisualUri)&&npName.length<=100&&npDetail.length<=500&&validVisualUri(npIcon)) }
}
private fun validVisualUri(value:String)=value.isEmpty()||value.startsWith("content://")||value.startsWith("file://")
class VisualProfileStore(context:Context){
    private val prefs=context.getSharedPreferences("local_skill_visual_v1",Context.MODE_PRIVATE)
    fun read(id:String):List<VisualProfile> = runCatching{
        val a=JSONArray(prefs.getString(id,"[]"))
        require(a.length()==3)
        List(3){i->val x=a.getJSONObject(i)
            VisualProfile(x.getString("name"),x.getString("detail"),x.getString("portrait"),List(3){j->x.getJSONArray("skills").getString(j)},List(3){j->x.getJSONArray("effects").getString(j)},List(3){j->x.optJSONArray("icons")?.optString(j).orEmpty()},x.optString("npName"),x.optString("npDetail"),x.optString("npIcon"))
        }
    }.getOrElse{List(3){VisualProfile()}}
    fun matching(name:String):List<VisualProfile> = if(name.isBlank())emptyList() else prefs.all.keys.flatMap{read(it)}.filter{it.name==name && (it.skills.any{v->v.isNotBlank()}||it.portrait.isNotBlank())}.map{it.copy(detail="")}.distinct()
    fun save(id:String,profiles:List<VisualProfile>){
        require(profiles.size==3)
        val a=JSONArray(profiles.map{p->JSONObject().put("name",p.name).put("detail",p.detail).put("portrait",p.portrait).put("skills",JSONArray(p.skills)).put("effects",JSONArray(p.effects)).put("icons",JSONArray(p.icons)).put("npName",p.npName).put("npDetail",p.npDetail).put("npIcon",p.npIcon)})
        check(prefs.edit().putString(id,a.toString()).commit())
    }
}
@Composable
fun VisualPortrait(p:VisualProfile){
    if(p.portrait.isNotBlank()){
        AsyncImage(model=Uri.parse(p.portrait),contentDescription=p.name,modifier=Modifier.size(38.dp),contentScale=ContentScale.Crop)
    }
}
@Composable
fun VisualProfileDialog(initial:List<VisualProfile>,party:Int,onSave:(List<VisualProfile>)->Unit,onClose:()->Unit){
    val context=LocalContext.current
    var profiles by remember{mutableStateOf(initial)}
    var selected by remember{mutableStateOf(0)}
    var message by remember{mutableStateOf("")}
    var publicLookup by remember{mutableStateOf(false)}
    var importing by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val profileStore=remember(context){VisualProfileStore(context)}
    val owned=remember(context){runCatching{PlannerText.roster(context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE).getString("roster","").orEmpty())}.getOrDefault(emptyList())}
    fun update(i:Int,p:VisualProfile){profiles=profiles.toMutableList().also{it[i]=p}}
    if(publicLookup) AtlasVisualDialog(profiles[selected],onApply={next->update(selected,next);publicLookup=false},onDismiss={publicLookup=false})
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            runCatching{
                context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                update(selected,profiles[selected].copy(portrait=uri.toString()))
                message=""
            }.onFailure{message="画像の参照を保存できませんでした"}
        }
    }
    AlertDialog(onDismissRequest={if(!importing)onClose()},title={Text("サーヴァント・スキル表示設定")},text={
        Column(Modifier.heightIn(max=300.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("任意の表示補助です。設定しなくても従来どおり使えます。初期前衛に対応。スキルの効果や対象は自分で確認してください。")
            if(party in 0..14)TextButton(onClick={
                val plan=runCatching{SlotPlanStore(context).read(party+1)}.getOrNull()
                if(plan==null)message="このPARTYの保存済み計画なし"
                else {
                    profiles=plan.members.take(3).mapIndexed{i,m->if(profiles[i].name==m.name)profiles[i].copy(detail=m.ce) else VisualProfile(name=m.name,detail=m.ce)}
                    message="計画から名前と礼装を読み込みました。実際の前衛と照合してください。"
                }
            }){Text("PARTY "+(party+1)+" の計画から名前を読込")}
            if(party in 0..14)Button(enabled=!importing,onClick={
                val plan=runCatching{SlotPlanStore(context).read(party+1)}.getOrNull()
                if(plan==null){message="保存済み計画なし";return@Button}
                val before=profiles
                importing=true
                scope.launch{
                    try{
                        profiles=withContext(Dispatchers.IO){
                            val c=PlanningVisualReference.catalog(context)
                            plan.members.take(3).mapIndexed{i,m->PlanningVisualReference.profile(context,c,m,owned.singleOrNull{it.name==m.name},before[i])}
                        }
                        message="公開情報をまとめて読み込みました。実際の編成・強化状態と照合して保存してください。"
                    }catch(e:CancellationException){throw e}catch(e:Exception){message="読込失敗："+e.message.orEmpty()}finally{importing=false}
                }
            }){Text(if(importing)"取得中" else "PARTY計画の画像・スキル・宝具を一括読込")}
            Text("画像読込時のみ公開画像URLに接続します。画像取得失敗時は名称を表示します。")
            Row{(0..2).forEach{i->TextButton(onClick={selected=i}){Text(if(selected==i)"● 前衛 "+(i+1) else "前衛 "+(i+1))}}}
            val p=profiles[selected]
            VisualPortrait(p)
            TextButton(onClick={publicLookup=true}){Text("名前・図鑑番号から画像・スキル取得")}
            owned.singleOrNull{it.name==p.name}?.let{a->
                TextButton(onClick={update(selected,p.copy(detail="Lv."+a.level+" / 宝具"+a.np+" / "+a.skills))}){Text("保存済み所持Lv・宝具・スキルLvを読込")}
            }
            val matches=remember(p.name){profileStore.matching(p.name)}
            if(matches.isNotEmpty())Text("他の戦闘設定の表示情報を再利用（強化状態を確認）")
            matches.take(10).forEachIndexed{i,old->
                TextButton(onClick={update(selected,old.copy(detail=p.detail));message="表示情報を再利用しました。保存前に強化状態を確認してください。"}){Text("候補 "+(i+1)+"："+old.skills.joinToString(" / "))}
            }
            TextButton(onClick={picker.launch(arrayOf("image/*"))}){Text("顔画像を選択")}
            TextButton(onClick={update(selected,p.copy(portrait=""))}){Text("画像を解除")}
            OutlinedTextField(p.name,{update(selected,if(it==p.name)p else VisualProfile(name=it.take(100)))},label={Text("名前")},singleLine=true)
            OutlinedTextField(p.detail,{update(selected,p.copy(detail=it.take(200)))},label={Text("Lv・宝具Lv・礼装など")})
            (0..2).forEach{i->
                OutlinedTextField(p.skills[i],{v->update(selected,p.copy(skills=p.skills.toMutableList().also{it[i]=v.take(100)}))},label={Text("スキル "+(i+1)+" の表示名")},singleLine=true)
                OutlinedTextField(p.effects[i],{v->update(selected,p.copy(effects=p.effects.toMutableList().also{it[i]=v.take(500)}))},label={Text("効果・NP・対象メモ")})
            }
            Text(message)
        }
    },confirmButton={TextButton(enabled=!importing,onClick={onSave(profiles)}){Text("表示だけ保存")}},dismissButton={TextButton(enabled=!importing,onClick=onClose){Text("戻る")}})
}
