package io.github.fate_grand_automata.ui.planner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable
fun MysticCodeDialog(old:MysticCodeSpec?,onSave:(MysticCodeSpec?)->Unit,onDismiss:()->Unit){
    val context=LocalContext.current
    var codes by remember{mutableStateOf<List<org.json.JSONObject>>(emptyList())}
    var error by remember{mutableStateOf("")}
    var selected by remember{mutableStateOf(old?.id)}
    var level by remember{mutableStateOf((old?.level?:1).toString())}
    LaunchedEffect(Unit){
        try{codes=withContext(Dispatchers.IO){context.assets.open("planner_reference.json").bufferedReader().use{IntegratedAutoPlan.catalog(it.readText()).mysticCodes}}}
        catch(e:CancellationException){throw e}catch(e:Exception){error=e.message.orEmpty()}
    }
    val entry=codes.singleOrNull{it.optLong("id")==selected}
    val lv=level.toIntOrNull()
    AlertDialog(onDismissRequest=onDismiss,title={Text("使用する魔術礼装")},text={
        Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState())){
            Text("実際に所持する礼装とLvを選択。公開効果のうち即時NP・確定バフを試算します。交代・CT短縮は未対応。")
            if(error.isNotBlank())Text(error)
            codes.forEach{x->Row{RadioButton(selected==x.optLong("id"),onClick={selected=x.optLong("id")});Text(x.optString("name"),Modifier.padding(top=12.dp))}}
            OutlinedTextField(level,{level=it.take(2)},label={Text("魔術礼装Lv")},singleLine=true)
            TextButton(onClick={onSave(null)}){Text("魔術礼装なし")}
        }
    },confirmButton={TextButton(enabled=entry!=null&&lv!=null&&lv in 1..entry.optInt("maxLv",10),onClick={onSave(MysticCodeSpec(entry!!.getLong("id"),entry.getString("name"),lv!!))}){Text("指定")}},
        dismissButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
