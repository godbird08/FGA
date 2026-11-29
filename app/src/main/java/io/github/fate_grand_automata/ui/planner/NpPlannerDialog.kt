package io.github.fate_grand_automata.ui.planner

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Reader

private fun readBounded(reader: Reader, limit: Int): String = reader.use {
    val out = StringBuilder()
    val buffer = CharArray(8192)
    while (true) {
        val n = it.read(buffer)
        if (n < 0) break
        require(out.length + n <= limit) { "ファイルサイズ上限超過" }
        out.append(buffer, 0, n)
    }
    out.toString().removePrefix("\uFEFF")
}

@Composable
fun NpPlannerDialog(onDismiss: () -> Unit, battleConfigs: () -> List<io.github.fate_grand_automata.scripts.prefs.IBattleConfig> = { emptyList() }) {
    var page by remember { mutableStateOf(0) }
    when (page) {
        1 -> PlannerNpPage { page = 0 }
        2 -> PlannerDamagePage { page = 0 }
        3 -> PlannerPartyPage { page = 0 }
        4 -> PlannerAtlasPage { page = 0 }
        5 -> QuestLookupPage { page = 0 }
        6 -> RepeatPlannerPage { page = 0 }
        7 -> RefundPage { page = 0 }
        8 -> CeDamagePage { page = 0 }
        9 -> PartyImagePage(battleConfigs=battleConfigs(),onDismiss={page=0})
        10 -> FarmingHistoryPage { page = 0 }
        11 -> CoreReadinessPage(battleConfigs()) { page = 0 }
        12 -> BondPlanningPage { page = 0 }
        13 -> EventEfficiencyPage { page = 0 }
        14 -> InventoryVideoPage { page = 0 }
        15 -> InventoryUpdatePage { page = 0 }
        16 -> PartySlotPlanPage { page = 0 }
        17 -> EventDamagePage { page = 0 }
        18 -> ExtendedTurnPage { page = 0 }
        19 -> IntegratedAutoPlanPage { page = 0 }
        else -> AlertDialog(onDismissRequest = onDismiss, title = { Text("周回編成プランナー（試作）") }, text = {
            Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("オフライン計算・公開データ参照。実際の撃破は保証しません。")
                Button(onClick = { page = 19 }) { Text("所持＋公開データから自動編成（基本3T）") }
                Button(onClick = { page = 11 }) { Text("基本周回・開始前チェック") }
                Button(onClick = { page = 9 }) { Text("編成画像の登録・照合") }
                Button(onClick = { page = 10 }) { Text("周回履歴") }
                Button(onClick = { page = 1 }) { Text("NP収支計算") }
                Button(onClick = { page = 2 }) { Text("宝具ダメージ試算") }
                Button(onClick = { page = 3 }) { Text("所持データから編成候補を計算") }
                Button(onClick = { page = 12 }) { Text("3T候補＋絆育成・後衛編成") }
                Button(onClick = { page = 16 }) { Text("PARTY 1〜15 の編成計画・照合") }
                Button(onClick = { page = 13 }) { Text("イベント周回効率の比較") }
                Button(onClick = { page = 17 }) { Text("イベント特効・礼装別火力の登録") }
                Button(onClick = { page = 14 }) { Text("所持一覧の録画・数字読取") }
                Button(onClick = { page = 15 }) { Text("所持データの差分更新") }
                Button(onClick = { page = 4 }) { Text("Atlas Academy 公開データ参照") }
                Button(onClick = { page = 5 }) { Text("初見クエスト検索") }
                Button(onClick = { page = 6 }) { Text("宝具連射・支援役の編成試算") }
                Button(onClick = { page = 18 }) { Text("3〜6ターンの撃破手順を試算") }
                Button(onClick = { page = 7 }) { Text("宝具NP回収試算") }
                Button(onClick = { page = 8 }) { Text("礼装別の宝具火力比較") }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } })
    }
}

@Composable
private fun PlannerNpPage(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("local_np_planner_v1", Context.MODE_PRIVATE) }
    val keys = listOf("name", "initial", "self", "append", "target")
    var fields by remember { mutableStateOf(List(15) { i -> prefs.getString((i/5).toString()+"_"+keys[i%5],"").orEmpty() }) }
    var result by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=onDismiss,title={Text("NP収支計算")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("前衛3騎、各1回の宝具。支援NPは自身を含む任意の前衛に1回付与可能な値のみ。交代・回収・火力は未対応。")
            fields.forEachIndexed { i,v ->
                OutlinedTextField(v,{next -> fields=fields.toMutableList().also { it[i]=next }; result=""},singleLine=true,
                    label={Text("前衛 "+(i/5+1)+" "+listOf("名前","礼装NP","自己NP","装填NP","単体支援NP")[i%5])},modifier=Modifier.fillMaxWidth())
            }
            Button(onClick={
                result = runCatching {
                    val input = List(3) { i -> val j=i*5; NpInput(fields[j].trim(),fields[j+1].toInt(),fields[j+2].toInt(),fields[j+3].toInt(),fields[j+4].toInt()) }
                    val r=NpCheck.calculate(input)
                    val editor=prefs.edit()
                    fields.forEachIndexed { i,v -> editor.putString((i/5).toString()+"_"+keys[i%5],v) }
                    editor.apply()
                    (if(r.feasible) "NP成立（入力条件付き）" else "NP不足") + "\n" +
                        r.totals.mapIndexed { i,n -> input[i].name+": "+n+"%" }.joinToString("\n") + "\n" +
                        r.targets.mapIndexedNotNull { i,t -> t?.let { input[i].name+" → "+input[it].name } }.joinToString("\n")
                }.getOrElse { "異なる3騎の名前と0〜100のNPを入力してください。" }
            }) { Text("計算・保存") }
            Text(result)
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}

@Composable
private fun PlannerDamagePage(onDismiss: () -> Unit) {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("local_np_damage_v3",Context.MODE_PRIVATE)}
    val labels=listOf("ATK（フォウ・礼装込み）","宝具倍率（%）","クラス攻撃補正（倍率）","クラス相性（倍率）","天地人（倍率）","カード性能アップ（%）","攻撃力アップ（%）","敵防御アップ（%）","宝具威力アップ（%）","威力アップ（%）","特殊耐性（%）","宝具内蔵特攻（倍率）","固定ダメージ","敵HP")
    var fields by remember { mutableStateOf(List(labels.size){i->prefs.getString("f"+i,"").orEmpty()}) }
    var card by remember { mutableStateOf(runCatching { NpCard.valueOf(prefs.getString("card","ARTS").orEmpty()) }.getOrDefault(NpCard.ARTS)) }
    var result by remember { mutableStateOf("") }
    val masterPrefs=remember(context){context.getSharedPreferences("local_master_uniform_v1",Context.MODE_PRIVATE)}
    var masterLevel by remember{mutableStateOf(masterPrefs.getString("level","1").orEmpty())}
    AlertDialog(onDismissRequest=onDismiss,title={Text("宝具ダメージ試算")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("効果なしは0、倍率なしは1。未確認値を推測せず入力してください。敵の特殊ギミックは未対応。")
            OutlinedTextField(masterLevel,{masterLevel=it;result=""},label={Text("魔術礼装・カルデア Lv（未確認時は1）")},singleLine=true)
            Text("下の攻撃力アップ欄には瞬間強化を含めないでください。通常火力と瞬間強化込みの火力を比較します。")
            Row { NpCard.entries.forEach { c-> TextButton(onClick={card=c;result=""}){Text(if(c==card) "● "+c.name else c.name)} } }
            fields.forEachIndexed {i,v -> OutlinedTextField(v,{next-> fields=fields.toMutableList().also{it[i]=next};result=""},label={Text(labels[i])},singleLine=true,modifier=Modifier.fillMaxWidth())}
            Button(onClick={
                result=runCatching {
                    val f=fields
                    val input=DamageInput(f[0].toInt(),f[1].toDouble(),card,f[2].toDouble(),f[3].toDouble(),f[4].toDouble(),f[5].toDouble(),f[6].toDouble(),f[7].toDouble(),f[8].toDouble(),f[9].toDouble(),f[10].toDouble(),f[11].toDouble(),f[12].toInt(),f[13].toInt())
                    val r=NpDamage.calculate(input)
                    val boosted=ChaldeaUniform.withInstantEnhancement(input,masterLevel.toInt())
                    masterPrefs.edit().putString("level",masterLevel).apply()
                    val editor=prefs.edit().putString("card",card.name)
                    fields.forEachIndexed{i,v->editor.putString("f"+i,v)}
                    editor.apply()
                    "最低："+r.low+" / 基準："+r.nominal+" / 最大："+r.high+"\nHPとの差："+r.estimatedMargin+"\n瞬間強化込み最低："+boosted.low+" / HPとの差："+boosted.estimatedMargin+"（試算・撃破保証なし）"
                }.getOrElse{"全項目に有効な数値を入力してください。"}
            }){Text("試算・保存")}
            Text(result)
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("戻る")}})
}

@Composable
private fun PlannerPartyPage(onDismiss: () -> Unit) {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)}
    val scope=rememberCoroutineScope()
    var roster by remember {mutableStateOf(prefs.getString("roster","").orEmpty())}
    var ce by remember {mutableStateOf(prefs.getString("ce","").orEmpty())}
    var quest by remember {mutableStateOf(prefs.getString("quest","").orEmpty())}
    var enemyReference by remember {mutableStateOf(prefs.getString("enemy_reference",null))}
    var result by remember {mutableStateOf<SearchResult?>(null)}
    var message by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var isQuest by remember {mutableStateOf(false)}
    var exportData by remember {mutableStateOf("")}
    val exporter=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->
        if(uri!=null){message=runCatching{requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).bufferedWriter(Charsets.UTF_8).use{it.write(exportData)};"バックアップを保存しました。"} .getOrElse{"保存失敗："+it.message.orEmpty()}}
        exportData=""
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            busy=true; result=null; message=""
            val q=isQuest
            scope.launch {
                try {
                    val raw=withContext(Dispatchers.IO){readBounded(requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader(Charsets.UTF_8),if(q)12_000_000 else 100_000)}
                    if(q){
                        val parsed=withContext(Dispatchers.Default){AtlasImport.quest(raw)}
                        roster=PlannerText.clearDamage(roster); quest=parsed.text; enemyReference=EnemyReferenceText.encode(parsed.enemies); message=parsed.warnings.joinToString("\n")
                    }else{
                        val b=PlannerBundleText.parse(raw)
                        roster=b.roster; ce=b.ce; quest=b.quest; enemyReference=null
                        prefs.edit().putString("roster",roster).putString("ce",ce).putString("quest",quest).putString("enemy_reference",enemyReference).apply()
                        message="所持データを端末に保存しました。"
                    }
                }catch(e:CancellationException){throw e}catch(e:Exception){message="取込エラー："+e.message.orEmpty()}finally{busy=false}
            }
        }
    }
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("編成候補（試作）")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("前衛3騎・各1回の全体宝具・交代なし。NP未確認は0。火力は全候補礼装・敵・支援条件で成立する保守的な下限のみ入力。実際の撃破は保証しません。")
            Text("1行1騎：名前|Lv|宝具Lv|スキル1/2/3|自己NP|魔力装填|単体付与NP|W1最低火力|W2最低火力|W3最低火力|全体付与NP（任意列）。未確認は ?。全体NPは自身を含む3騎への即時付与のみ。探索候補は負荷に応じて絞り込みます。")
            OutlinedTextField(roster,{roster=it;result=null},enabled=!busy,label={Text("所持アタッカー（3〜500騎）")},modifier=Modifier.fillMaxWidth(),minLines=3)
            Text("1行1種：礼装名（凸・Lv別）|初期NP|所持枚数。追加情報は差分更新ページから登録できます。")
            OutlinedTextField(ce,{if(ce!=it)roster=PlannerText.clearDamage(roster);ce=it;result=null},enabled=!busy,label={Text("所持礼装")},modifier=Modifier.fillMaxWidth(),minLines=2)
            Text("クエスト名、次の3行はWave別敵HPをカンマ区切り。礼装・クエスト変更時は火力下限を消去します。")
            OutlinedTextField(quest,{if(quest!=it){roster=PlannerText.clearDamage(roster);enemyReference=null};quest=it;result=null},enabled=!busy,label={Text("クエスト")},modifier=Modifier.fillMaxWidth(),minLines=4)
            Button(enabled=!busy,onClick={isQuest=false;picker.launch(arrayOf("*/*"))}){Text("所持データファイルを読込")}
            Button(enabled=!busy,onClick={
                runCatching{exportData=PlannerBundleText.encode(PlannerBundle(roster,ce,quest));exporter.launch("FGA-planner-backup.txt")}
                    .onFailure{message="バックアップ不可："+it.message.orEmpty()}
            }){Text("所持データをバックアップ")}
            Button(enabled=!busy,onClick={isQuest=true;picker.launch(arrayOf("*/*"))}){Text("Atlas クエストJSONを読込")}
            Button(enabled=!busy,onClick={
                message=runCatching{
                    PlannerBundleText.parse("[roster]\n"+roster+"\n[ce]\n"+ce+"\n[quest]\n"+quest)
                    prefs.edit().putString("roster",roster).putString("ce",ce).putString("quest",quest).putString("enemy_reference",enemyReference).apply()
                    "端末に保存しました。"
                }.getOrElse{"入力エラー："+it.message.orEmpty()}
            }){Text("所持データを保存")}
            Button(enabled=!busy,onClick={
                val r=roster;val c=ce;val q=quest;busy=true;message="";result=null
                scope.launch{
                    try{
                        result=withContext(Dispatchers.Default){PartySearch.search(PlannerText.roster(r),PlannerText.ce(c),PlannerText.quest(q))}
                        prefs.edit().putString("roster",r).putString("ce",c).putString("quest",q).putString("enemy_reference",enemyReference).apply()
                    }catch(e:CancellationException){throw e}catch(e:Exception){message="入力エラー："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text(if(busy)"計算中" else "候補を計算・保存")}
            Text(message)
            result?.let{r->
                Text("探索："+r.examined+"件"+(if(r.truncated)"（上限到達）" else ""))
                if(r.options.isEmpty())Text("候補なし")
                r.options.forEachIndexed{i,p->
                    Text("候補 "+(i+1)+" / 火力未確認 "+p.unknownDamage+" Wave")
                    p.attackers.forEachIndexed{j,a->Text("W"+(j+1)+" "+a.name+" / "+p.ces[j].name+" / NP "+p.np.totals[j]+"%")}
                    p.np.targets.forEachIndexed{j,t->if(t!=null)Text("単体NP："+p.attackers[j].name+" → "+p.attackers[t].name)}
                }
            }
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}

@Composable
private fun PlannerAtlasPage(onDismiss: () -> Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var mode by remember {mutableStateOf(0)}
    var busy by remember {mutableStateOf(false)}
    var message by remember {mutableStateOf("")}
    var entries by remember {mutableStateOf(emptyList<AtlasImport.Entry>())}
    var detail by remember {mutableStateOf<AtlasSkillImport.Reference?>(null)}
    var filter by remember {mutableStateOf("")}
    var id by remember {mutableStateOf("")}
    var sl by remember {mutableStateOf("10/10/10")}
    var nl by remember {mutableStateOf("1")}
    var detailRaw by remember {mutableStateOf("")}
    var selectedIds by remember {mutableStateOf("")}
    var chargeSummary by remember {mutableStateOf("")}
    var chargeReference by remember {mutableStateOf<ChargeReference?>(null)}
    fun open(url:String){runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{message="ブラウザを開けません。"}}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            val m=mode;val skill=sl;val np=nl.toIntOrNull();busy=true;message="";entries=emptyList();detail=null;detailRaw="";chargeSummary="";chargeReference=null;selectedIds=""
            scope.launch{
                try{
                    val raw=withContext(Dispatchers.IO){readBounded(requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader(Charsets.UTF_8),12_000_000)}
                    if(m==2){detail=withContext(Dispatchers.Default){AtlasSkillImport.parse(raw,AtlasSkillImport.parseLevels(skill),requireNotNull(np))};detailRaw=raw}
                    else entries=withContext(Dispatchers.Default){AtlasImport.catalog(raw,m==1)}
                    message="公開参照データ読込済（所持・強化状態未照合）"
                }catch(e:CancellationException){throw e}catch(e:Exception){message="読込失敗："+e.message.orEmpty()}finally{busy=false}
            }
        }
    }
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("Atlas Academy 公開データ")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("ブラウザでJSONを保存後、ファイルを読み込みます。アプリに通信権限は追加していません。")
            Button(enabled=!busy,onClick={open(AtlasImport.SERVANTS)}){Text("サーヴァントJSONを開く")}
            Button(enabled=!busy,onClick={open(AtlasImport.EQUIPMENT)}){Text("礼装JSONを開く")}
            Button(enabled=!busy,onClick={mode=0;picker.launch(arrayOf("*/*"))}){Text("サーヴァントJSON読込")}
            Button(enabled=!busy,onClick={mode=1;picker.launch(arrayOf("*/*"))}){Text("礼装JSON読込")}
            OutlinedTextField(id,{id=it},label={Text("詳細用ID／図鑑番号")},singleLine=true,enabled=!busy)
            Button(enabled=!busy&&(id.toLongOrNull()?:0)>0,onClick={open("https://api.atlasacademy.io/nice/JP/servant/"+id.toLong())}){Text("詳細JSONを開く")}
            OutlinedTextField(sl,{sl=it;chargeSummary="";chargeReference=null;detail=null},label={Text("スキルLv（例：9/9/6）")},singleLine=true,enabled=!busy)
            OutlinedTextField(nl,{nl=it},label={Text("宝具Lv 1〜5")},singleLine=true,enabled=!busy)
            Button(enabled=!busy,onClick={mode=2;picker.launch(arrayOf("*/*"))}){Text("詳細JSON読込")}
            Text(message)
            OutlinedTextField(filter,{filter=it},label={Text("名前・クラス・図鑑番号")},singleLine=true)
            val filtered=entries.filter{it.name.contains(filter,true)||it.category.contains(filter,true)||it.number.toString()==filter}
            Text("該当 "+filtered.size+"件（最大30件表示）")
            filtered.take(30).forEach{Text("No."+it.number+" "+it.name+" / "+it.category+" / ★"+it.rarity+" / ATK "+(it.maxAtk?:"不明"))}
            if(detailRaw.isNotEmpty()){
                Text("強化済みのスキルIDを下の公開データとゲーム画面で照合し、3つ指定してください。未対応効果は集計から除外します。")
                OutlinedTextField(selectedIds,{selectedIds=it;chargeSummary="";chargeReference=null},label={Text("スキル1/2/3のID（/区切り）")},singleLine=true,enabled=!busy)
                Button(enabled=!busy,onClick={
                    chargeReference=null
                    chargeSummary=runCatching{
                        val r=AtlasChargeReference.inspect(detailRaw,AtlasSkillImport.parseLevels(sl),selectedIds.split('/').map{it.trim().toLong()})
                        chargeReference=r
                        "自己NP "+r.self+"% / 全体NP "+r.party+"% / 単体NP "+(r.target?.let{"$it%"}?:"複数あり・要確認")+"\n参考値・強化状態と実戦条件の確認が必要\n"+r.omitted.joinToString("\n")
                    }.getOrElse{"集計エラー："+it.message.orEmpty()}
                }){Text("選択したスキルのNPを集計")}
                Text(chargeSummary)
                val confirmedRef=chargeReference
                if(confirmedRef != null && confirmedRef.canTransfer){
                    Text("ゲーム内の強化状態・対象を照合済みの場合のみ反映してください。同名かつ同スキルLvの所持データが必要です。魔力装填は変更しません。")
                    Button(enabled=!busy,onClick={
                        chargeSummary=runCatching{
                            val prefs=context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE)
                            val current=prefs.getString("roster","").orEmpty()
                            val updated=PlannerText.applyChargeReference(current,confirmedRef)
                            check(prefs.edit().putString("roster",updated).commit()){"端末内保存失敗"}
                            "所持データに反映しました。編成候補画面で再計算してください。"
                        }.getOrElse{"反映できません："+it.message.orEmpty()}
                    }){Text("確認済みNPを所持データに反映")}
                }
            }
            detail?.let{d->Text(d.servant);d.entries.take(150).forEach{Text(it)}}
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}
