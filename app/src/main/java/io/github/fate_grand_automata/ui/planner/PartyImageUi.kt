package io.github.fate_grand_automata.ui.planner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private object PartyImages {
    fun read(context:Context,uri:Uri):Bitmap {
        val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        requireNotNull(context.contentResolver.openInputStream(uri)).use{BitmapFactory.decodeStream(it,null,opts)}
        require(opts.outWidth in 96..16000 && opts.outHeight in 48..16000){"画像サイズが未対応"}
        require(opts.outWidth>opts.outHeight){"横長の編成画面を選択してください"}
        val sample=BitmapFactory.Options().apply{inSampleSize=1;while(opts.outWidth/inSampleSize>1600||opts.outHeight/inSampleSize>1200)inSampleSize*=2}
        val bmp=requireNotNull(requireNotNull(context.contentResolver.openInputStream(uri)).use{BitmapFactory.decodeStream(it,null,sample)})
        return try{Bitmap.createScaledBitmap(bmp,576,288,true).let{if(it===bmp)bmp.copy(Bitmap.Config.ARGB_8888,false) else it}}finally{bmp.recycle()}
    }
    fun signature(b:Bitmap):IntArray {
        val scaled=Bitmap.createScaledBitmap(b,PartyImageMatch.WIDTH,PartyImageMatch.HEIGHT,true)
        return try{IntArray(PartyImageMatch.SIZE).also{scaled.getPixels(it,0,PartyImageMatch.WIDTH,0,0,PartyImageMatch.WIDTH,PartyImageMatch.HEIGHT)}}finally{if(scaled!==b)scaled.recycle()}
    }
    fun directory(c:Context)=File(c.noBackupFilesDir,"party_reference_v1").apply{mkdirs()}
    fun entries(c:Context):List<File> = directory(c).listFiles()?.filter{it.isFile&&it.name.matches(Regex("party_[1-9][0-9]?\\.png"))}?.sortedBy{it.name}?:emptyList()
    fun save(c:Context,slot:Int,bitmap:Bitmap) {
        require(slot in 1..15)
        val target=File(directory(c),"party_$slot.png")
        val tmp=File.createTempFile("party_",".tmp",directory(c))
        try{tmp.outputStream().use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))};check(tmp.renameTo(target))}finally{tmp.delete()}
    }
    fun rank(c:Context,b:Bitmap):List<PartyImageMatch.Candidate>{
        val refs=entries(c).mapNotNull{f->BitmapFactory.decodeFile(f.absolutePath)?.let{bmp->try{f.nameWithoutExtension to signature(bmp)}finally{bmp.recycle()}}}.toMap()
        return PartyImageMatch.rank(signature(b),refs)
    }
}
@Composable
fun PartyImagePage(battleConfigs:List<io.github.fate_grand_automata.scripts.prefs.IBattleConfig>,onDismiss:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var bitmap by remember{mutableStateOf<Bitmap?>(null)}
    var slot by remember{mutableStateOf("1")}
    var message by remember{mutableStateOf("")}
    var ranked by remember{mutableStateOf(emptyList<PartyImageMatch.Candidate>())}
    var saved by remember{mutableStateOf(PartyImages.entries(context).map{it.nameWithoutExtension})}
    var confirmReplace by remember{mutableStateOf(false)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            busy=true;message="";ranked=emptyList();bitmap=null;confirmReplace=false
            scope.launch{
                try{
                    val b=withContext(Dispatchers.IO){PartyImages.read(context,uri)}
                    bitmap=b
                    ranked=withContext(Dispatchers.Default){PartyImages.rank(context,b)}
                    message=PartyImageMatch.likely(ranked)?.let{"類似候補："+it.name.removePrefix("party_")+"（必ず画像を確認）"}?:"一致候補なし、または複数候補で曖昧"
                }catch(e:CancellationException){throw e}catch(e:Exception){message="画像読込失敗："+e.message.orEmpty()}finally{busy=false}
            }
        }
    }
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("編成画面の画像登録・照合")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("FGOで編成画面を撮影し、同じ範囲・表示状態のスクリーンショットを選択します。登録済み編成の類似候補を表示します。未登録のサーヴァント名や礼装名は識別できません。")
            Button(enabled=!busy,onClick={picker.launch(arrayOf("image/*"))}){Text("編成スクリーンショットを選択")}
            bitmap?.let{b->Image(b.asImageBitmap(),"選択した編成",modifier=Modifier.fillMaxWidth())}
            Text(message)
            ranked.take(3).forEach{Text("候補スロット "+it.name.removePrefix("party_")+" / 画像差 "+String.format(java.util.Locale.ROOT,"%.1f%%",it.distance*100))}
            val likely=PartyImageMatch.likely(ranked)
            if(likely!=null){
                val recognizedSlot=likely.name.removePrefix("party_").toIntOrNull()
                if(recognizedSlot in 1..15){
                    Button(enabled=!busy,onClick={slot=recognizedSlot.toString()}){Text("候補スロットを確認欄に表示")}
                }
            }
            Text("登録済み："+saved.joinToString(", "){it.removePrefix("party_")})
            OutlinedTextField(slot,{slot=it;confirmReplace=false},label={Text("FGOの編成スロット（1〜15）")},singleLine=true,enabled=!busy)
            val matchingConfigs=battleConfigs.filter{it.party in 0..14 && it.party+1==slot.toIntOrNull()}
            Text("このスロットに指定された既存の戦闘設定（読み取り専用）")
            if(matchingConfigs.isEmpty())Text("該当なし。既存Battle Configsでパーティー番号を指定してください。")
            matchingConfigs.forEach{cfg->Text(cfg.name+" / "+(if(cfg.skillCommand.isBlank())"手順なし" else "手順登録済"))}
            val selected=bitmap
            Button(enabled=!busy&&selected!=null&&(slot.toIntOrNull()?:0) in 1..15,onClick={
                val b=selected?:return@Button
                val s=slot.toInt()
                if("party_$s" in saved && !confirmReplace){confirmReplace=true;message="既存画像があります。置換する場合はもう一度押してください。";return@Button}
                confirmReplace=false
                busy=true
                scope.launch{
                    try{
                        withContext(Dispatchers.IO){PartyImages.save(context,s,b)}
                        saved=PartyImages.entries(context).map{it.nameWithoutExtension}
                        message="スロット "+s+" の参照画像を端末に保存しました。既存画像は置換されます。"
                    }catch(e:CancellationException){throw e}catch(e:Exception){message="保存失敗："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text(if(confirmReplace)"既存画像を置換する" else "参照画像として登録")}
            Button(enabled=!busy&&(slot.toIntOrNull()?:0) in 1..15,onClick={
                val s=slot.toInt()
                val removed=File(PartyImages.directory(context),"party_$s.png").delete()
                saved=PartyImages.entries(context).map{it.nameWithoutExtension};ranked=emptyList()
                message=if(removed)"参照画像を削除しました" else "登録なし"
            }){Text("指定スロットの参照画像を削除")}
            Text("画像は端末内のバックアップ対象外フォルダに保存します。公開APIへの送信・自動選択・ゲーム操作は行いません。画像一致は保証されません。")
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}
