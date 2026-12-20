import { Asset } from 'expo-asset';
import * as ImagePicker from 'expo-image-picker';
import * as VisionDocuments from 'expo-vision-documents';
import type { Box, DetectedData, RecognizedDocument } from 'expo-vision-documents';
import { useState } from 'react';
import { ActivityIndicator, Image, Pressable, SafeAreaView, ScrollView, Text, View } from 'react-native';

type Picked = { uri: string; width: number; height: number };

export default function App() {
  const [image, setImage] = useState<Picked | null>(null);
  const [doc, setDoc] = useState<RecognizedDocument | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [ms, setMs] = useState<number | null>(null);

  async function read(picked: Picked) {
    setImage(picked);
    setDoc(null);
    setError(null);
    setLoading(true);
    const start = Date.now();
    try {
      const result = await VisionDocuments.recognizeDocument(picked.uri);
      setDoc(result);
      if (!result) setError('No document found in this image.');
    } catch (e: any) {
      setError(`${e.code ?? 'ERROR'}\n${e.message}`);
    } finally {
      setMs(Date.now() - start);
      setLoading(false);
    }
  }

  async function useSample() {
    // Bundled image → a local file:// URI the native module can read.
    const [asset] = await Asset.loadAsync(require('./assets/sample-invoice.png'));
    await read({ uri: asset.localUri!, width: asset.width ?? 1000, height: asset.height ?? 880 });
  }

  async function pick(camera: boolean) {
    const options: ImagePicker.ImagePickerOptions = { mediaTypes: ['images'], quality: 1 };
    const result = camera
      ? await ImagePicker.launchCameraAsync(options)
      : await ImagePicker.launchImageLibraryAsync(options);
    if (result.canceled) return;
    const a = result.assets[0];
    await read({ uri: a.uri, width: a.width, height: a.height });
  }

  async function badUri() {
    await read({ uri: 'file:///does/not/exist.png', width: 1, height: 1 });
  }

  return (
    <SafeAreaView style={s.screen}>
      <ScrollView contentContainerStyle={{ padding: 20 }}>
        <Text style={s.title}>expo-vision-documents</Text>
        <Text style={s.muted}>isAvailable(): {String(VisionDocuments.isAvailable())}</Text>

        <View style={s.row}>
          <Chip label="Sample invoice" onPress={useSample} />
          <Chip label="Photo library" onPress={() => pick(false)} />
          <Chip label="Camera" onPress={() => pick(true)} />
          <Chip label="Missing file" onPress={badUri} />
        </View>

        {image && image.width > 1 && <Preview image={image} doc={doc} />}
        {loading && <ActivityIndicator style={{ marginTop: 20 }} />}
        {ms !== null && !loading && <Text style={[s.muted, { marginTop: 8 }]}>Read in {ms} ms, on-device</Text>}

        {error && (
          <View style={[s.card, s.errorCard]}>
            <Text style={s.errorText}>{error}</Text>
          </View>
        )}

        {doc && <DocumentView doc={doc} />}
      </ScrollView>
    </SafeAreaView>
  );
}

function Preview({ image, doc }: { image: Picked; doc: RecognizedDocument | null }) {
  const [width, setWidth] = useState(0);
  const height = width * (image.height / image.width);
  return (
    <View style={s.preview} onLayout={(e) => setWidth(e.nativeEvent.layout.width)}>
      <Image source={{ uri: image.uri }} style={{ width, height }} />
      {doc?.tables.map((t, i) => <Outline key={`t${i}`} box={t.box} w={width} h={height} color="#f05138" />)}
      {doc?.lists.map((l, i) => <Outline key={`l${i}`} box={l.box} w={width} h={height} color="#2563eb" />)}
      {doc?.detectedData.map((d, i) => <Outline key={`d${i}`} box={d.box} w={width} h={height} color="#16a34a" />)}
    </View>
  );
}

function Outline({ box, w, h, color }: { box: Box; w: number; h: number; color: string }) {
  return (
    <View
      pointerEvents="none"
      style={{
        position: 'absolute',
        left: box.x * w,
        top: box.y * h,
        width: box.width * w,
        height: box.height * h,
        borderWidth: 2,
        borderColor: color,
        borderRadius: 3,
      }}
    />
  );
}

function DocumentView({ doc }: { doc: RecognizedDocument }) {
  return (
    <>
      <View style={s.card}>
        <Text style={s.label}>Title</Text>
        <Text style={s.big}>{doc.title ?? '—'}</Text>
        <Text style={s.muted}>
          {doc.paragraphs.length} paragraphs · {doc.tables.length} tables · {doc.lists.length} lists ·{' '}
          {doc.detectedData.length} detected · {doc.barcodes.length} barcodes
        </Text>
      </View>

      {doc.tables.map((t, i) => (
        <View key={i} style={s.card}>
          <Text style={[s.label, { color: '#f05138' }]}>Table {i + 1}</Text>
          {t.rows.map((row, r) => (
            <View key={r} style={[s.tr, r === 0 && s.th]}>
              {row.map((cell, c) => (
                <Text key={c} style={[s.td, r === 0 && { fontWeight: '600' }]}>
                  {cell}
                </Text>
              ))}
            </View>
          ))}
        </View>
      ))}

      {doc.lists.map((l, i) => (
        <View key={i} style={s.card}>
          <Text style={[s.label, { color: '#2563eb' }]}>List {i + 1}</Text>
          {l.items.map((item, j) => (
            <Text key={j} style={{ marginBottom: 4 }}>
              {item.marker} {item.text} <Text style={s.small}>({item.markerType ?? 'none'})</Text>
            </Text>
          ))}
        </View>
      ))}

      {doc.detectedData.length > 0 && (
        <View style={s.card}>
          <Text style={[s.label, { color: '#16a34a' }]}>Detected data</Text>
          {doc.detectedData.map((d, i) => (
            <View key={i} style={s.detected}>
              <Text style={s.type}>{d.type}</Text>
              <Text style={{ flex: 1 }}>{describe(d)}</Text>
            </View>
          ))}
        </View>
      )}

      <View style={s.card}>
        <Text style={s.label}>Full text</Text>
        <Text style={s.mono}>{doc.text}</Text>
      </View>
    </>
  );
}

// `switch` on `type` narrows the union, so each case sees only its own fields.
function describe(d: DetectedData): string {
  switch (d.type) {
    case 'moneyAmount':
      return `${d.currency} ${d.amount.toFixed(2)}`;
    case 'calendarEvent':
      return [d.startDate, d.endDate].filter((x) => x != null).map((x) => new Date(x!).toDateString()).join(' → ');
    case 'phoneNumber':
      return d.phoneNumber;
    case 'emailAddress':
      return d.email;
    case 'link':
      return d.url;
    case 'postalAddress':
      return d.fullAddress;
    case 'measurement':
      return `${d.value} (${d.text ?? ''})`;
    case 'flightNumber':
      return `${d.airlineCode} ${d.flightNumber}`;
    case 'shipmentTrackingNumber':
      return `${d.carrier} ${d.trackingNumber}`;
    case 'paymentIdentifier':
      return d.identifier;
    default:
      return d.text ?? '';
  }
}

function Chip({ label, onPress }: { label: string; onPress: () => void }) {
  return (
    <Pressable style={s.chip} onPress={onPress}>
      <Text>{label}</Text>
    </Pressable>
  );
}

const s = {
  screen: { flex: 1, backgroundColor: '#f2f3f7' },
  title: { fontSize: 26, fontWeight: '700' as const, marginBottom: 4 },
  muted: { color: '#6b7280' },
  small: { fontSize: 12, color: '#6b7280' },
  row: { flexDirection: 'row' as const, flexWrap: 'wrap' as const, gap: 8, marginTop: 16 },
  chip: { paddingHorizontal: 14, paddingVertical: 8, borderRadius: 20, backgroundColor: '#fff' },
  preview: { marginTop: 16, backgroundColor: '#fff', borderRadius: 12, overflow: 'hidden' as const },
  card: { marginTop: 16, backgroundColor: '#fff', borderRadius: 16, padding: 16 },
  errorCard: { backgroundColor: '#fdecec' },
  errorText: { color: '#b42318', fontFamily: 'Menlo' },
  label: { fontSize: 13, fontWeight: '700' as const, textTransform: 'uppercase' as const, marginBottom: 8, color: '#374151' },
  big: { fontSize: 22, fontWeight: '600' as const, marginBottom: 6 },
  tr: { flexDirection: 'row' as const, borderBottomWidth: 1, borderColor: '#e5e7eb', paddingVertical: 6 },
  th: { backgroundColor: '#f9fafb' },
  td: { flex: 1, fontSize: 13 },
  detected: { flexDirection: 'row' as const, gap: 10, paddingVertical: 5 },
  type: { width: 120, fontSize: 12, color: '#16a34a', fontFamily: 'Menlo' },
  mono: { fontFamily: 'Menlo', fontSize: 11, color: '#374151' },
};
