package io.github.fate_grand_automata.ui.planner

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/** Local OCR of an explicitly selected offline frame. Existing English model. */
object InventoryFrameOcr {
    @Synchronized fun read(context:Context,bitmap:Bitmap):String {
        val dir=File(context.filesDir,"inventory_ocr")
        val data=File(dir,"tessdata").apply{mkdirs()}
        val model=File(data,"eng.traineddata")
        if(!model.isFile||model.length()==0L){
            val tmp=File.createTempFile("eng",".tmp",data)
            try{
                context.assets.open("tessdata/eng.traineddata").use{input->tmp.outputStream().use{input.copyTo(it)}}
                check(tmp.renameTo(model))
            }finally{tmp.delete()}
        }
        val api=TessBaseAPI()
        try{
            api.init(dir.absolutePath,"eng")
            api.setImage(bitmap)
            val text=api.utF8Text.orEmpty().take(10_000).trim()
            api.clear()
            return text.ifEmpty{"数字・英字の読取候補なし"}
        }finally{api.recycle()}
    }
}
