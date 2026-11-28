package io.github.fate_grand_automata.ui.planner

import android.graphics.Bitmap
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
        if(selected!=null){uri=selected;fraction=0f;duration=0;readAt(selected,0f)}
    }
    AlertDialog(onDismissRequest={if(!busy)onDismiss()},title={Text("所持一覧の録画から確認")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("自分で撮った録画を1つ選ぶと任意の時点を確認できます。ゲームを操作せず、画像は端末内のメモリに表示するだけです。数字・英字のOCRは試作です。日本語名・項目対応・所持データへの自動反映は未実装です。")
            Button(enabled=!busy,onClick={picker.launch(arrayOf("video/*"))}){Text("録画ファイルを選択")}
            if(duration>0){
                Text("位置 "+(duration*fraction/1000).toInt()+" / "+(duration/1000)+" 秒")
                Slider(value=fraction,onValueChange={fraction=it},enabled=!busy,onValueChangeFinished={uri?.let{readAt(it,fraction)}})
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    TextButton(enabled=!busy,onClick={fraction=(fraction-1f/12).coerceAtLeast(0f);uri?.let{readAt(it,fraction)}}){Text("前へ")}
                    TextButton(enabled=!busy,onClick={fraction=(fraction+1f/12).coerceAtMost(1f);uri?.let{readAt(it,fraction)}}){Text("次へ")}
                }
            }
            if(busy)Text("読込中")
            frame?.let{Image(it.asImageBitmap(),contentDescription="選択録画の確認画像",modifier=Modifier.fillMaxWidth().heightIn(max=260.dp),contentScale=ContentScale.Fit)}
            val selected=frame
            Button(enabled=!busy&&selected!=null,onClick={
                val image=selected?:return@Button
                busy=true;ocr=""
                scope.launch{
                    try{ocr=withContext(Dispatchers.IO){InventoryFrameOcr.read(context,image)}}
                    catch(e:CancellationException){throw e}catch(e:Exception){message="OCR失敗："+e.message.orEmpty()}finally{busy=false}
                }
            }){Text("この画像の数字・英字を読取")}
            if(ocr.isNotBlank()) {
                Text("読取候補（誤認識あり。項目・名前を自分で照合）")
                androidx.compose.foundation.text.selection.SelectionContainer{Text(ocr)}
            }
            Text(message)
        }
    },confirmButton={TextButton(enabled=!busy,onClick=onDismiss){Text("戻る")}})
}
