package io.github.fate_grand_automata.ui.skill_maker
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import io.github.fate_grand_automata.ui.planner.AtlasImport

@Composable
fun AtlasVisualDialog(previous:VisualProfile,onApply:(VisualProfile)->Unit,onDismiss:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var number by remember{mutableStateOf("")}
    var name by remember{mutableStateOf(previous.name)}
    var catalog by remember{mutableStateOf(emptyList<AtlasImport.Entry>())}
    var info by remember{mutableStateOf<VisualServantChoice?>(null)}
    var chosen by remember{mutableStateOf(mapOf<Int,Long>())}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("公開データから表示情報を取得")},text={
        Column(Modifier.heightIn(max=300.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("公開一覧を端末内で検索し、選んだ図鑑番号の詳細を取得します。所持一覧は送信しません。実際の強化状態は自動判定しません。")
            OutlinedTextField(name,{name=it},enabled=!busy,singleLine=true,label={Text("サーヴァント名（部分一致）")})
            Button(enabled=!busy,onClick={
                busy=true;message=""
                scope.launch{
                    try{catalog=withContext(Dispatchers.IO){AtlasVisual.catalog(context)};message="公開一覧 "+catalog.size+"件"}
                    catch(e:CancellationException){throw e}catch(e:Exception){message="一覧取得失敗："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text("公開一覧を読込・名前で検索")}
            if(name.isNotBlank())catalog.filter{it.name.contains(name.trim(),true)}.sortedBy{it.name!=name.trim()}.take(12).forEach{entry->
                TextButton(enabled=!busy,onClick={number=entry.number.toString();info=null;chosen=emptyMap()}){Text(entry.name+" / "+entry.category+" / No."+entry.number)}
            }
            OutlinedTextField(number,{number=it;info=null;chosen=emptyMap()},enabled=!busy,singleLine=true,label={Text("サーヴァント図鑑番号")})
            Button(enabled=!busy&&(number.toLongOrNull()?:0)>0,onClick={
                val n=number.toLong();busy=true;info=null;chosen=emptyMap();message=""
                scope.launch{
                    try{
                        val v=withContext(Dispatchers.IO){AtlasVisual.servant(n)}
                        info=v;chosen=v.skills.groupBy{it.number}.filterValues{it.size==1}.mapValues{it.value.single().id}
                    }catch(e:CancellationException){throw e}catch(e:Exception){message="取得失敗："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text("公開データ取得")}
            info?.let{v->
                Text(v.name)
                if(previous.name.isNotBlank()&&previous.name!=v.name)Text("現在の登録名と異なります。前衛を確認してください。")
                (1..3).forEach{n->
                    Text("スキル "+n)
                    v.skills.filter{it.number==n}.forEach{s->
                        Row{RadioButton(selected=chosen[n]==s.id,enabled=!busy,onClick={chosen=chosen+(n to s.id)});Column{Text(s.name+" / ID "+s.id);Text(s.detail.ifBlank{"効果詳細なし"})}}
                    }
                }
                Button(enabled=!busy&&chosen.size==3,onClick={
                    val skills=(1..3).map{n->v.skills.single{it.number==n&&it.id==chosen[n]}}
                    busy=true;message=""
                    scope.launch{
                        try{
                            val profile=withContext(Dispatchers.IO){
                                val face=runCatching{AtlasVisual.localAsset(context,v.portrait)}.getOrDefault("")
                                val icons=skills.map{runCatching{AtlasVisual.localAsset(context,it.icon)}.getOrDefault("")}
                                VisualProfile(v.name,if(previous.name==v.name)previous.detail else "",face.ifBlank{if(previous.name==v.name)previous.portrait else ""},skills.map{it.name},skills.map{it.detail},icons)
                            }
                            onApply(profile)
                        }catch(e:CancellationException){throw e}catch(e:Exception){message="反映失敗："+e.message.orEmpty()}finally{busy=false}
                    }
                }){Text("選択した表示情報を反映")}
            }
            if(busy)Text("取得中")
            Text(message)
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}
