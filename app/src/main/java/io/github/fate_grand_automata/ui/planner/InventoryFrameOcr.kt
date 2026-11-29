package io.github.fate_grand_automata.ui.planner
import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/** Offline OCR using bundled language data only. */
object InventoryFrameOcr {
    fun hasJapanese(context:Context):Boolean=context.assets.list("tessdata").orEmpty().contains("jpn.traineddata")
    @Synchronized fun <T> withEngine(context:Context,block:(TessBaseAPI)->T):T {
        val dir=File(context.filesDir,"inventory_ocr_v2")
        val data=File(dir,"tessdata").apply{mkdirs()}
        val languages=if(hasJapanese(context))listOf("jpn","eng") else listOf("eng")
        for(lang in languages){
            val model=File(data,lang+".traineddata")
            if(!model.isFile||model.length()==0L){
                val tmp=File.createTempFile(lang,".tmp",data)
                try{
                    context.assets.open("tessdata/"+lang+".traineddata").use{input->tmp.outputStream().use{input.copyTo(it)}}
                    check(tmp.renameTo(model))
                }finally{tmp.delete()}
            }
        }
        val api=TessBaseAPI()
        try{
            check(api.init(dir.absolutePath,languages.joinToString("+"))){"OCRモデルの初期化に失敗しました"}
            return block(api)
        }finally{api.recycle()}
    }
    fun recognize(api:TessBaseAPI,bitmap:Bitmap):String{
        try{api.setImage(bitmap);return api.utF8Text.orEmpty().take(10_000).trim()}
        finally{api.clear()}
    }
    fun read(context:Context,bitmap:Bitmap):String = withEngine(context){recognize(it,bitmap).ifEmpty{"読取候補なし"}}
}
