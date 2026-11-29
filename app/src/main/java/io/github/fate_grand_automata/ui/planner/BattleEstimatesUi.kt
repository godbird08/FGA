package io.github.fate_grand_automata.ui.planner

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun RefundPage(onDismiss:()->Unit) {
    var card by remember{mutableStateOf(NpCard.ARTS)}
    var rate by remember{mutableStateOf("")}
    var cb by remember{mutableStateOf("0")}
    var ng by remember{mutableStateOf("0")}
    var enemies by remember{mutableStateOf("")}
    var result by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=onDismiss,title={Text("宝具NP回収試算")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("1ヒットの基礎NP率を％で入力。敵ごとの実効NP補正は確認済みの値を指定してください。")
            Row{NpCard.entries.forEach{c->TextButton(onClick={card=c;result=""}){Text(if(c==card)"● "+c.name else c.name)}}}
            OutlinedTextField(rate,{rate=it;result=""},label={Text("宝具基礎NP率（％）")},singleLine=true)
            OutlinedTextField(cb,{cb=it;result=""},label={Text("カード性能の実効補正（％）")},singleLine=true)
            OutlinedTextField(ng,{ng=it;result=""},label={Text("NP獲得量の実効補正（％）")},singleLine=true)
            Text("敵1体につき1行：ヒット数,オーバーキルヒット数,敵補正（倍率）")
            OutlinedTextField(enemies,{enemies=it;result=""},label={Text("敵別データ")},modifier=Modifier.fillMaxWidth(),minLines=3)
            Button(onClick={
                result=runCatching{
                    val r=NpRefund.estimate(RefundInput(card,rate.toDouble(),cb.toDouble(),ng.toDouble(),NpRefund.enemies(enemies)))
                    "オーバーキルなし："+r.noOverkill+"% / 指定条件："+r.withSpecifiedOverkill+"%"
                }.getOrElse{"入力エラー："+it.message.orEmpty()}
            }){Text("回収量を試算")}
            Text(result)
            Text("小数点処理は近似。敵の特殊耐性、宝具後の固定NP、パッシブ・ギミックは含めません。回収保証ではありません。")
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
@Composable
fun CeDamagePage(onDismiss:()->Unit) {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("local_ce_compare_v1",Context.MODE_PRIVATE)}
    val master=remember(context){context.getSharedPreferences("local_master_uniform_v1",Context.MODE_PRIVATE)}
    var card by remember{mutableStateOf(runCatching{NpCard.valueOf(prefs.getString("card","ARTS").orEmpty())}.getOrDefault(NpCard.ARTS))}
    var base by remember{mutableStateOf(prefs.getString("base","").orEmpty())}
    var ces by remember{mutableStateOf(prefs.getString("ces","").orEmpty())}
    var result by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=onDismiss,title={Text("礼装別の宝具火力比較")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row{NpCard.entries.forEach{c->TextButton(onClick={card=c;result=""}){Text(if(c==card)"● "+c.name else c.name)}}}
            Text("礼装効果を含まない共通条件を1行：ATK（フォウ込み）,宝具倍率%,クラス攻撃倍率,クラス相性,天地人,カードバフ%,攻撃バフ%,敵防御%,宝具バフ%,威力バフ%,特殊耐性%,宝具内蔵特攻倍率,固定ダメージ,敵HP")
            OutlinedTextField(base,{base=it;result=""},label={Text("共通条件（カンマ区切り）")},modifier=Modifier.fillMaxWidth(),minLines=2)
            Text("礼装1種につき1行：名前|追加ATK|カード性能%|攻撃力%|宝具威力%|威力アップ%|イベント威力アップ%（任意）。イベント特効は威力アップと同じ加算枠だと確認できた場合のみ最後の列に入力し、二重加算しないでください。")
            OutlinedTextField(ces,{ces=it;result=""},label={Text("比較礼装")},modifier=Modifier.fillMaxWidth(),minLines=3)
            Button(onClick={
                result=runCatching{
                    val f=base.split(',').map{it.trim()};require(f.size==14)
                    val input=DamageInput(f[0].toInt(),f[1].toDouble(),card,f[2].toDouble(),f[3].toDouble(),f[4].toDouble(),
                        f[5].toDouble(),f[6].toDouble(),f[7].toDouble(),f[8].toDouble(),f[9].toDouble(),f[10].toDouble(),f[11].toDouble(),f[12].toInt(),f[13].toInt())
                    val level=master.getString("level","1").orEmpty().toInt()
                    val r=CeDamageComparison.compare(input,CeDamageComparison.profiles(ces),level)
                    prefs.edit().putString("base",base).putString("ces",ces).putString("card",card.name).apply()
                    r.joinToString("\n"){it.name+"：最低 "+it.normal.low+" / 瞬間強化込み "+it.enhanced.low}
                }.getOrElse{"入力エラー："+it.message.orEmpty()}
            }){Text("火力を比較・保存")}
            Text(result)
            Text("単一敵に対する試算です。所持枚数・初期NP・条件付き効果・礼装の自動選択は別途確認が必要です。")
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}
