import ExpoModulesCore

// JS `error.code` comes from the class name: UnsupportedOSException → "ERR_UNSUPPORTED_OS".
// Write "Uri", not "URI": Expo would turn "URI" into "UR_I".
// `@unchecked Sendable` repeats the parent's promise (Swift 6.4 asks for it). Same pattern as expo-apple-weatherkit.

final class UnsupportedOSException: Exception, @unchecked Sendable {
  override var reason: String {
    "Document recognition needs iOS 26 or newer. Check isAvailable() before calling."
  }
}

final class InvalidImageUriException: GenericException<String>, @unchecked Sendable {
  override var reason: String {
    "Not a local image file: '\(param)'. Pass a file:// URI or an absolute path (for example the `uri` from expo-image-picker or expo-camera)."
  }
}

final class ImageNotFoundException: GenericException<String>, @unchecked Sendable {
  override var reason: String {
    "No file at '\(param)'."
  }
}

final class RecognitionFailedException: GenericException<String>, @unchecked Sendable {
  override var reason: String {
    "Vision could not read the document: \(param)"
  }
}
