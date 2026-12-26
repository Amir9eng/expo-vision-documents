package expo.modules.visiondocuments

import android.content.Context
import android.net.Uri
import expo.modules.kotlin.exception.Exceptions
import expo.modules.kotlin.functions.Coroutine
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.records.Field
import expo.modules.kotlin.records.Record
import java.io.File

// Options from JS. Same fields as the iOS RecognizeOptions; see DocumentReader for what Android does with each.
class RecognizeOptions : Record {
  @Field val languages: List<String>? = null
  @Field val customWords: List<String> = emptyList()
  @Field val useLanguageCorrection: Boolean = true
  @Field val detectBarcodes: Boolean = true
}

class ExpoVisionDocumentsModule : Module() {
  override fun definition() = ModuleDefinition {
    Name("ExpoVisionDocuments")

    // ML Kit's models ship inside the app, so every supported Android version can read documents.
    Function("isAvailable") { true }

    // `Coroutine` lets the function suspend while ML Kit works, without blocking a thread.
    AsyncFunction("recognizeDocuments") Coroutine { uri: String, options: RecognizeOptions ->
      val context = appContext.reactContext ?: throw Exceptions.ReactContextLost()
      DocumentReader(context).read(imageUri(context, uri), options)
    }
  }
}

/** "file:///…/photo.jpg", "/…/photo.jpg" or "content://…" → a Uri ML Kit can open. */
internal fun imageUri(context: Context, uri: String): Uri {
  val parsed = when {
    uri.startsWith("/") -> Uri.fromFile(File(uri))
    uri.startsWith("file://") || uri.startsWith("content://") -> Uri.parse(uri)
    else -> throw InvalidImageUriException(uri)
  }
  // A content:// URI can only be checked by opening it; DocumentReader reports ERR_IMAGE_NOT_FOUND if that fails.
  if (parsed.scheme == "file" && !File(parsed.path ?: "").isFile) throw ImageNotFoundException(uri)
  return parsed
}
