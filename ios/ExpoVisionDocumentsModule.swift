import ExpoModulesCore
import Foundation
import Vision

// Options from JS. A Record can also be an *argument*: Expo converts the JS object into it.
struct RecognizeOptions: Record {
  @Field var languages: [String]? = nil    // BCP-47, e.g. ["en-US", "fr-FR"]. nil = detect automatically
  @Field var customWords: [String] = []    // words Vision should prefer, e.g. product names
  @Field var useLanguageCorrection: Bool = true
  @Field var detectBarcodes: Bool = true
}

public class ExpoVisionDocumentsModule: Module {
  public func definition() -> ModuleDefinition {
    Name("ExpoVisionDocuments")

    // `#available` is a runtime check: the package installs on older iOS, but this API only exists on iOS 26+.
    Function("isAvailable") { () -> Bool in
      if #available(iOS 26.0, tvOS 26.0, *) { return true }
      return false
    }

    AsyncFunction("recognizeDocuments") { (uri: String, options: RecognizeOptions) async throws -> [DocumentRecord] in
      guard #available(iOS 26.0, tvOS 26.0, *) else { throw UnsupportedOSException() }
      let url = try fileURL(from: uri)
      return try await recognize(url: url, options: options)
    }
  }
}

/// "file:///…/photo.jpg" or "/…/photo.jpg" → a file URL that exists.
func fileURL(from uri: String) throws -> URL {
  let url: URL
  if uri.hasPrefix("/") {
    url = URL(fileURLWithPath: uri)
  } else if let parsed = URL(string: uri), parsed.isFileURL {
    url = parsed
  } else {
    throw InvalidImageUriException(uri)
  }
  guard FileManager.default.fileExists(atPath: url.path) else { throw ImageNotFoundException(uri) }
  return url
}

@available(iOS 26.0, tvOS 26.0, *)
func recognize(url: URL, options: RecognizeOptions) async throws -> [DocumentRecord] {
  // RecognizeDocumentsRequest is a struct: `var` so we can change its options.
  var request = RecognizeDocumentsRequest()
  if let languages = options.languages, !languages.isEmpty {
    request.textRecognitionOptions.automaticallyDetectLanguage = false
    request.textRecognitionOptions.recognitionLanguages = languages.map { Locale.Language(identifier: $0) }
  }
  request.textRecognitionOptions.customWords = options.customWords
  request.textRecognitionOptions.useLanguageCorrection = options.useLanguageCorrection
  request.barcodeDetectionOptions.enabled = options.detectBarcodes

  let observations: [DocumentObservation]
  do {
    // Runs on-device (Neural Engine / GPU). `perform(on: URL)` reads the file and handles EXIF orientation.
    observations = try await request.perform(on: url)
  } catch {
    throw RecognitionFailedException(error.localizedDescription)
  }
  return observations.map { DocumentRecord($0.document) }
}
