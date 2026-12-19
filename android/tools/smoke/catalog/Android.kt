package android.graphics
class Bitmap { enum class CompressFormat { JPEG }; fun compress(format:CompressFormat,quality:Int,out:java.io.OutputStream):Boolean=error("stub");fun recycle() {} }
object BitmapFactory { class Options { var inJustDecodeBounds=false; var outWidth=0;var outHeight=0;var inSampleSize=1 };fun decodeByteArray(bytes:ByteArray,offset:Int,length:Int,options:Options):Bitmap?=error("stub") }
