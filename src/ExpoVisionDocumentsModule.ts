import { NativeModule, requireOptionalNativeModule } from 'expo';

import { RecognizedDocument, RecognizeOptions } from './ExpoVisionDocuments.types';

// Mirrors the Swift and Kotlin `definition()`.
export declare class ExpoVisionDocumentsNativeModule extends NativeModule<{}> {
  isAvailable(): boolean;
  recognizeDocuments(uri: string, options: RecognizeOptions): Promise<RecognizedDocument[]>;
}

// `null` on web, so importing the package never crashes there.
export default requireOptionalNativeModule<ExpoVisionDocumentsNativeModule>('ExpoVisionDocuments');
