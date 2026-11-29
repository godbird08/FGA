package io.github.fate_grand_automata.ui.planner

import android.graphics.Bitmap
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

/** Read only a user-selected recording; no live capture, gestures, or image files. */
@Composable
fun InventoryVideoPage(onDismiss:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var uri by remember{mutableStateOf<Uri?>(null)}
    var duration by remember{mutableStateOf(0L)}
    var fraction by remember{mutableStateOf(0f)}
    var frame by remember{mutableStateOf<Bitmap?>(null)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var ocr by remember{mutableStateOf("")}
    val knownNames=remember(context){runCatching{PlannerText.roster(context.getSharedPreferences("local_party_search_v2",Context.MODE_PRIVATE).getString("roster","").orEmpty()).map{it.name}}.getOrDefault(emptyList())}
    val japanese=remember(context){InventoryFrameOcr.hasJapanese(context)}
    var scan by remember{mutableStateOf<InventoryScanResult?>(null)}
    var scanJob by remember{mutableStateOf<Job?>(null)}
    var scanProgress by remember{mutableStateOf(0 to 0)}
    fun readAt(target:Uri,position:Float){
        busy=true;frame=null;message="";ocr=""
        scope.launch{
            try{
                val data=withContext(Dispatchers.IO){
                    val r=MediaMetadataRetriever()
                    try{
                        r.setDataSource(context,target)
                        val ms=requireNotNull(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)).toLong()
                        require(ms in 1..1_800_000){"録画は30分以内にしてください"}
                        val at=(ms*position.coerceIn(0f,1f)).toLong().coerceIn(0,ms-1)
                        val width=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?:1280
                        val height=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?:720
                        require(width in 1..4096 && height in 1..4096)
                        val scale=minOf(1.0,1600.0/maxOf(width,height))
                        val w=(width*scale).toInt().coerceAtLeast(1)
                        val h=(height*scale).toInt().coerceAtLeast(1)
                        val b=if(Build.VERSION.SDK_INT>=27)r.getScaledFrameAtTime(at*1000,MediaMetadataRetriever.OPTION_CLOSEST,w,h)
                            else r.getFrameAtTime(at*1000,MediaMetadataRetriever.OPTION_CLOSEST)
                        ms to requireNotNull(b){"画像を読み込めません"}
                    }finally{r.release()}
                }
                duration=data.first;frame=data.second;message="録画内の画像を表示（未認識）"
            }catch(e:CancellationException){throw e}catch(e:Exception){message="読込失敗："+e.message.orEmpty()}finally{busy=false}
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){selected->
        if(selected!=null){uri=selected;fraction=0f;duration=0;scan=null;readAt(selected,0f)}
    }
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("所持一覧の録画から確認")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("自分で撮った録画を1つ選ぶと任意の時点を確認できます。ゲームを操作せず、画像は端末内のメモリに表示するだけです。文字認識は試作です。名前と明示ラベルが一致した場合だけ差分候補を提示します。自動保存は行いません。")
            Text(if(japanese)"日本語＋英字モデル同梱" else "英字のみ（日本語モデルなし）")
            Button(enabled=!busy,onClick={picker.launch(arrayOf("video/*"))}){Text("録画ファイルを選択")}
            if(duration>0){
                Text("位置 "+(duration*fraction/1000).toInt()+" / "+(duration/1000)+" 秒")
                Slider(value=fraction,onValueChange={fraction=it},enabled=!busy,onValueChangeFinished={uri?.let{readAt(it,fraction)}})
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    TextButton(enabled=!busy,onClick={fraction=(fraction-1f/12).coerceAtLeast(0f);uri?.let{readAt(it,fraction)}}){Text("前へ")}
                    TextButton(enabled=!busy,onClick={fraction=(fraction+1f/12).coerceAtMost(1f);uri?.let{readAt(it,fraction)}}){Text("次へ")}
                }
            }
            Button(enabled=!busy&&uri!=null,onClick={
                val target=uri?:return@Button
                busy=true;scan=null;scanProgress=0 to 0;message=""
                scanJob=scope.launch{
                    val updates=Channel<Pair<Int,Int>>(Channel.CONFLATED)
                    val collector=launch{updates.receiveAsFlow().collect{scanProgress=it}}
                    try{
                        scan=withContext(Dispatchers.IO){InventoryBatchScan.scan(context,target){done,total->updates.trySend(done to total)}}
                        message="一括読取終了。文字候補を画像と照合してください。"
                    }catch(e:CancellationException){message="読取を中止しました";throw e}
                    catch(e:Exception){message="一括読取失敗："+e.message.orEmpty()}
                    finally{updates.close();collector.cancel();busy=false;scanJob=null}
                }
            }){Text("録画全体から文字候補を抽出（最大120コマ）")}
            if(scanJob!=null){
                Text("処理 "+scanProgress.first+" / "+scanProgress.second)
                TextButton(onClick={scanJob?.cancel()}){Text("一括読取を中止")}
            }else if(busy)Text("読込中")
            scan?.let{s->
                Text("抽出 "+s.hits.size+"件 / サンプル "+s.sampled+" / 類似フレーム省略 "+s.skipped+" / 取得失敗 "+s.failed)
                Text("サンプル間の画面は未確認。全所持情報の取得を保証しません。")
                s.hits.forEach{hit->
                    TextButton(enabled=!busy,onClick={
                        fraction=(hit.millis.toDouble()/s.duration).toFloat()
                        uri?.let{readAt(it,fraction)}
                    }){Text((hit.millis/1000).toString()+"秒の画像を確認")}
                    androidx.compose.foundation.text.selection.SelectionContainer{Text(hit.text)}
                    InventoryOcrCandidate.servant(hit.text,knownNames)?.let{c->
                        Text("差分候補（未確認）："+c.patch())
                        TextButton(onClick={
                            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("所持差分候補",c.patch()))
                            message="候補をコピーしました"
                        }){Text("差分候補をコピー")}
                    }
                }
            }
            frame?.let{Image(it.asImageBitmap(),contentDescription="選択録画の確認画像",modifier=Modifier.fillMaxWidth().heightIn(max=260.dp),contentScale=ContentScale.Fit)}
            val selected=frame
            Button(enabled=!busy&&selected!=null,onClick={
                val image=selected?:return@Button
                busy=true;ocr=""
                scope.launch{
                    try{ocr=withContext(Dispatchers.IO){InventoryFrameOcr.read(context,image)}}
                    catch(e:CancellationException){throw e}catch(e:Exception){message="OCR失敗："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text("この画像の文字を読取")}
            if(ocr.isNotBlank()) {
                Text("読取候補（誤認識あり。項目・名前を自分で照合）")
                androidx.compose.foundation.text.selection.SelectionContainer{Text(ocr)}
                val candidate=InventoryOcrCandidate.servant(ocr,knownNames)
                candidate?.let{c->
                    Text("差分候補（未確認）："+c.patch())
                    TextButton(onClick={
                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("所持差分候補",c.patch()))
                        message="候補をコピーしました。差分更新で画像と照合してから保存してください。"
                    }){Text("差分候補をコピー")}
                }
            }
            Text(message)
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}
