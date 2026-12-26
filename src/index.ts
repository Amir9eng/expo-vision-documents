import NativeModule from './ExpoVisionDocumentsModule';
import { RecognizedDocument, RecognizeOptions } from './ExpoVisionDocuments.types';

export * from './ExpoVisionDocuments.types';

class VisionDocumentsUnavailableError extends Error {
  code = 'ERR_UNAVAILABLE' as const;
  constructor() {
    super('expo-vision-documents is only available on iOS and Android.');
  }
}

/** `true` on iOS 26 and newer and on Android. `false` on older iOS and web. */
export function isAvailable(): boolean {
  return NativeModule?.isAvailable() ?? false;
}

/**
 * Reads a document image on-device: text, title, paragraphs, tables, lists, barcodes and detected data.
 * @param uri A local image: `file://` URI or absolute path (e.g. from expo-image-picker or expo-camera).
 * @throws `ERR_UNSUPPORTED_OS`, `ERR_INVALID_IMAGE_URI`, `ERR_IMAGE_NOT_FOUND`, `ERR_RECOGNITION_FAILED`, `ERR_UNAVAILABLE`
 */
export async function recognizeDocuments(uri: string, options: RecognizeOptions = {}): Promise<RecognizedDocument[]> {
  if (!NativeModule) throw new VisionDocumentsUnavailableError();
  return NativeModule.recognizeDocuments(uri, options);
}

/** Convenience: the first document in the image, or `null` if none was found. */
export async function recognizeDocument(uri: string, options: RecognizeOptions = {}): Promise<RecognizedDocument | null> {
  const [first] = await recognizeDocuments(uri, options);
  return first ?? null;
}
