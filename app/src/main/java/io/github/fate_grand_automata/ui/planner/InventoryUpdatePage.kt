package io.github.fate_grand_automata.ui.planner

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun InventoryUpdatePage(onDismiss:()->Unit){
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)}
    var servants by remember{mutableStateOf("")}
    var equipment by remember{mutableStateOf("")}
    var diff by remember{mutableStateOf<InventoryDiff?>(null)}
    var source by remember{mutableStateOf<Pair<String,String>?>(null)}
    var message by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=onDismiss,title={Text("所持データの差分更新")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("変更した騎・礼装だけを入力。? は既存値を維持します。新規の名前は正確に指定し、礼装は凸状態を区別した名前を使ってください。登録済みの他の行は保持します。")
            Text("サーヴァント：名前|Lv|宝具Lv|スキル1/2/3|魔力装填NP|追加情報（任意）")
            Text("追加情報：公開ID,コスト,ATKフォウ,HPフォウ,絆,アペンド5枠のLv(/区切り),強化スキルID3枠(/区切り),宝具ID。? は維持、追加情報内の - は不明に戻す。")
            OutlinedTextField(servants,{servants=it;diff=null},modifier=Modifier.fillMaxWidth(),minLines=3,label={Text("確認済みの変更のみ")})
            Text("礼装：名前（凸・Lv別）|初期NP|所持枚数|追加情報（任意）")
            Text("追加情報：公開ID,コスト,限界突破0〜4,Lv,ATK,HP。0枚で登録削除。異なるLv・凸のコピーは別名で管理。")
            OutlinedTextField(equipment,{equipment=it;diff=null},modifier=Modifier.fillMaxWidth(),minLines=2,label={Text("確認済みの変更のみ")})
            Button(onClick={
                diff=null
                val r=prefs.getString("roster","").orEmpty();val c=prefs.getString("ce","").orEmpty()
                source=r to c
                message=runCatching{diff=InventoryUpdate.preview(r,c,servants,equipment);if(diff!!.changes.isEmpty())"変更なし" else "更新内容を確認してください"}
                    .getOrElse{"入力エラー："+it.message.orEmpty()}
            }){Text("変更内容を確認")}
            Text(message)
            diff?.let{d->
                d.changes.forEach{Text(it)}
                if(d.changes.isNotEmpty()){
                    Text("更新後、古い火力下限を無効化します。追加情報は手動確認値のみ。自動認識は未検証です。")
                    Button(onClick={
                        val old=source
                        if(old==null||old.first!=prefs.getString("roster","").orEmpty()||old.second!=prefs.getString("ce","").orEmpty()){
                            message="元のデータが変更されました。再確認してください。";diff=null
                        }else{
                            message=if(prefs.edit().putString("roster",d.roster).putString("ce",d.ce).commit())"更新しました" else "保存失敗"
                            diff=null
                        }
                    }){Text("確認した変更を保存")}
                }
            }
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
