import { NativeModule, requireOptionalNativeModule } from 'expo';

import { RecognizedDocument, RecognizeOptions } from './ExpoVisionDocuments.types';

// Mirrors the Swift `definition()`.
export declare class ExpoVisionDocumentsNativeModule extends NativeModule<{}> {
  isAvailable(): boolean;
  recognizeDocuments(uri: string, options: RecognizeOptions): Promise<RecognizedDocument[]>;
}

// `null` on Android and web, so importing the package never crashes there.
export default requireOptionalNativeModule<ExpoVisionDocumentsNativeModule>('ExpoVisionDocuments');
