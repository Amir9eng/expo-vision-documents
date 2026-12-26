package expo.modules.visiondocuments

import expo.modules.kotlin.exception.CodedException

// Same codes and messages as the iOS DocumentExceptions.swift, so JS handles errors the same way on both.

internal class InvalidImageUriException(uri: String) :
  CodedException(
    "ERR_INVALID_IMAGE_URI",
    "Not a local image file: '$uri'. Pass a file:// URI, a content:// URI or an absolute path " +
      "(for example the `uri` from expo-image-picker or expo-camera).",
    null
  )

internal class ImageNotFoundException(uri: String, cause: Throwable? = null) :
  CodedException("ERR_IMAGE_NOT_FOUND", "No file at '$uri'.", cause)

internal class RecognitionFailedException(cause: Throwable) :
  CodedException("ERR_RECOGNITION_FAILED", "ML Kit could not read the document: ${cause.message ?: cause}", cause)
