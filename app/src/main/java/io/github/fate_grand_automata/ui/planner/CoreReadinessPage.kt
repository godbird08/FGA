package io.github.fate_grand_automata.ui.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig

@Composable
fun CoreReadinessPage(configs:List<IBattleConfig>,onDismiss:()->Unit){
    var selected by remember{mutableStateOf<String?>(null)}
    var checked by remember{mutableStateOf(emptySet<Int>())}
    val cfg=configs.firstOrNull{it.id==selected}
    val items=listOf(
        "FGO上のクエストが正しい",
        "前衛・後衛・礼装・魔術礼装が予定と一致",
        "フレンドの位置・強化版・スキルLv・礼装が予定と一致",
        "周回上限を1周に設定（検証時）",
        "AP回復と自動撤退を無効にした（検証時）",
        "スキル・対象・宝具の順番を確認"
    )
    AlertDialog(onDismissRequest=onDismiss,title={Text("基本周回・開始前チェック")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("既存の戦闘設定を読み取ります。ゲームを操作したり設定を変更したりしません。")
            if(configs.isEmpty())Text("既存戦闘設定なし。Battle Configsで作成してください。")
            configs.forEach{c->
                Row{
                    RadioButton(selected=selected==c.id,onClick={selected=c.id;checked=emptySet()})
                    Column{Text(c.name);Text("編成 "+(if(c.party in 0..14)(c.party+1).toString() else "未固定")+" / "+(if(c.skillCommand.isBlank())"手順なし" else "手順あり"))}
                }
            }
            cfg?.let{c->
                Text("保存済みコマンド："+c.skillCommand.ifBlank{"未登録"})
                if(c.party !in 0..14)Text("パーティー番号を固定してください。")
                if(c.skillCommand.isBlank())Text("戦闘手順を登録してください。")
                items.forEachIndexed{j,text->
                    Row{Checkbox(checked=j in checked,onCheckedChange={v->checked=if(v)checked+j else checked-j});Text(text)}
                }
                Text(if(c.party in 0..14 && c.skillCommand.isNotBlank() && checked.size==items.size)
                    "確認項目はすべてチェック済み。実際の安全性・編成・戦闘成功は未検証です。"
                    else "未確認項目があります。")
            }
            Text("1周→5周→30周の順に検証。周回上限は毎セッション再確認してください。")
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("閉じる")}})
}
